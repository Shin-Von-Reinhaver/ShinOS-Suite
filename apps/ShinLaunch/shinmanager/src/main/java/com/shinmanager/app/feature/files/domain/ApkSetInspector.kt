package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.ArrayDeque
import java.util.zip.ZipException
import java.util.zip.ZipFile

enum class ApkSetProblem {
    EMPTY_SET,
    TOO_MANY_APKS,
    INVALID_APK,
    MISSING_MANIFEST,
    MALFORMED_MANIFEST,
    INVALID_PACKAGE,
    MISSING_BASE,
    MULTIPLE_BASES,
    DUPLICATE_SPLIT,
    PACKAGE_MISMATCH,
    VERSION_MISMATCH,
    MISSING_SPLIT_DEPENDENCY,
    INVALID_SPLIT_DEPENDENCY,
    SPLIT_DEPENDENCY_CYCLE,
    IO_ERROR,
}

data class ApkSetEntry(
    val file: File,
    val splitName: String?,
)

data class ApkSet(
    val packageName: String,
    val base: ApkSetEntry,
    val splits: List<ApkSetEntry>,
) {
    val files: List<File> get() = listOf(base.file) + splits.map { it.file }
}

sealed interface ApkSetInspection {
    data class Valid(val apkSet: ApkSet) : ApkSetInspection
    data class Invalid(val problem: ApkSetProblem, val file: File? = null) : ApkSetInspection
}

/**
 * Validates APK identity and the feature/configuration split dependency graph.
 * This is a conservative preflight, not a replacement for PackageInstaller compatibility checks.
 */
object ApkSetInspector {
    const val MAX_APK_FILES = 512
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
    private const val TYPE_INT_BOOLEAN = 0x12
    private val SAFE_SPLIT_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,199}$")

    private data class ParsedApk(
        val file: File,
        val packageName: String,
        val splitName: String?,
        val versionCode: Long?,
        val isFeatureSplit: Boolean,
        val configForSplit: String?,
        val usesSplits: Set<String>,
    )

    fun inspect(files: List<File>): ApkSetInspection {
        if (files.isEmpty()) return ApkSetInspection.Invalid(ApkSetProblem.EMPTY_SET)
        if (files.size > MAX_APK_FILES) return ApkSetInspection.Invalid(ApkSetProblem.TOO_MANY_APKS)

        val parsed = ArrayList<ParsedApk>(files.size)
        for (file in files) {
            if (!file.isFile) return ApkSetInspection.Invalid(ApkSetProblem.INVALID_APK, file)
            val manifestBytes = try {
                ZipFile(file).use { zip ->
                    val entry = zip.getEntry("AndroidManifest.xml")
                        ?: return ApkSetInspection.Invalid(ApkSetProblem.MISSING_MANIFEST, file)
                    zip.getInputStream(entry).use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count.toLong()
                            if (total > MAX_MANIFEST_BYTES.toLong()) {
                                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
                            }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                }
            } catch (_: ZipException) {
                return ApkSetInspection.Invalid(ApkSetProblem.INVALID_APK, file)
            } catch (_: IOException) {
                return ApkSetInspection.Invalid(ApkSetProblem.IO_ERROR, file)
            } catch (_: SecurityException) {
                return ApkSetInspection.Invalid(ApkSetProblem.IO_ERROR, file)
            }

            val doc = try {
                AxmlDocument.parse(manifestBytes)
            } catch (_: AxmlException) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            } catch (_: RuntimeException) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            }

            val manifest = doc.nodes.filterIsInstance<AxmlNode.Start>()
                .firstOrNull { doc.elementName(it.element) == "manifest" }?.element
                ?: return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            val packageName = doc.findAttribute(manifest, "package", android = false)
                ?.let(doc::stringValue)
                ?: return ApkSetInspection.Invalid(ApkSetProblem.INVALID_PACKAGE, file)
            if (!PackageNames.isValid(packageName)) {
                return ApkSetInspection.Invalid(ApkSetProblem.INVALID_PACKAGE, file)
            }

            val splitAttribute = doc.findAttribute(manifest, "split", android = false)
            val splitName = splitAttribute?.let(doc::stringValue)
            if (splitAttribute != null && (
                    splitName.isNullOrBlank() || !SAFE_SPLIT_NAME.matches(splitName)
                )
            ) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            }

            val versionCodeAttribute = doc.findAttribute(manifest, "versionCode")
            val versionCodeMajorAttribute = doc.findAttribute(manifest, "versionCodeMajor")
            if (listOfNotNull(versionCodeAttribute, versionCodeMajorAttribute).any {
                    it.dataType != 0x10 && it.dataType != 0x11
                }
            ) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            }
            val versionCode = versionCodeAttribute?.data?.toLong()
            val versionCodeMajor = versionCodeMajorAttribute?.data?.toLong()
            val combinedVersion = when {
                versionCode == null && versionCodeMajor == null -> null
                versionCode == null -> return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
                else -> ((versionCodeMajor ?: 0L) shl 32) or (versionCode and 0xffffffffL)
            }

            val featureAttribute = doc.findAttribute(manifest, "isFeatureSplit")
            if (featureAttribute != null && featureAttribute.dataType != TYPE_INT_BOOLEAN) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            }
            val isFeatureSplit = featureAttribute?.data?.let { it != 0 } ?: false
            val configForSplit = doc.findAttribute(manifest, "configForSplit")
                ?.let(doc::stringValue)
            if (configForSplit != null && !SAFE_SPLIT_NAME.matches(configForSplit)) {
                return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, file)
            }

            val usesSplits = LinkedHashSet<String>()
            for (node in doc.nodes.filterIsInstance<AxmlNode.Start>()) {
                if (doc.elementName(node.element) != "uses-split") continue
                val dependency = doc.findAttribute(node.element, "name")
                    ?.let(doc::stringValue)
                    ?.takeIf { it.isNotBlank() && SAFE_SPLIT_NAME.matches(it) }
                    ?: return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, file)
                if (!usesSplits.add(dependency)) {
                    return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, file)
                }
            }

            parsed += ParsedApk(
                file = file,
                packageName = packageName,
                splitName = splitName,
                versionCode = combinedVersion,
                isFeatureSplit = isFeatureSplit,
                configForSplit = configForSplit,
                usesSplits = usesSplits,
            )
        }

        val packageName = parsed.first().packageName
        if (parsed.any { it.packageName != packageName }) {
            return ApkSetInspection.Invalid(ApkSetProblem.PACKAGE_MISMATCH)
        }

        val bases = parsed.filter { it.splitName == null }
        if (bases.isEmpty()) return ApkSetInspection.Invalid(ApkSetProblem.MISSING_BASE)
        if (bases.size > 1) return ApkSetInspection.Invalid(ApkSetProblem.MULTIPLE_BASES)
        val base = bases.single()
        if (base.isFeatureSplit || base.configForSplit != null || base.usesSplits.isNotEmpty()) {
            return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, base.file)
        }

        val versionCodes = parsed.mapNotNull { it.versionCode }.distinct()
        if (versionCodes.size > 1) return ApkSetInspection.Invalid(ApkSetProblem.VERSION_MISMATCH)
        if (parsed.any { it.versionCode == null } && versionCodes.isNotEmpty()) {
            return ApkSetInspection.Invalid(ApkSetProblem.VERSION_MISMATCH)
        }

        val splits = parsed.filter { it.splitName != null }
        val byName = splits.associateBy { it.splitName!! }
        if (byName.size != splits.size) {
            val duplicate = splits.groupBy { it.splitName }.values.first { it.size > 1 }
            return ApkSetInspection.Invalid(ApkSetProblem.DUPLICATE_SPLIT, duplicate.last().file)
        }

        for (split in splits) {
            val name = split.splitName!!
            val configTarget = split.configForSplit
            if (configTarget != null) {
                val target = byName[configTarget]
                    ?: return ApkSetInspection.Invalid(ApkSetProblem.MISSING_SPLIT_DEPENDENCY, split.file)
                if (!target.isFeatureSplit || target.splitName == name || split.isFeatureSplit) {
                    return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, split.file)
                }
            }
            for (dependency in split.usesSplits) {
                val target = byName[dependency]
                    ?: return ApkSetInspection.Invalid(ApkSetProblem.MISSING_SPLIT_DEPENDENCY, split.file)
                if (!target.isFeatureSplit || target.splitName == name || !split.isFeatureSplit) {
                    return ApkSetInspection.Invalid(ApkSetProblem.INVALID_SPLIT_DEPENDENCY, split.file)
                }
            }
        }

        if (hasDependencyCycle(splits, byName)) {
            return ApkSetInspection.Invalid(ApkSetProblem.SPLIT_DEPENDENCY_CYCLE)
        }

        return ApkSetInspection.Valid(
            ApkSet(
                packageName = packageName,
                base = ApkSetEntry(base.file, null),
                splits = splits.sortedBy { it.splitName }.map { ApkSetEntry(it.file, it.splitName) },
            ),
        )
    }

    private data class DependencyFrame(
        val name: String,
        val dependencies: List<String>,
        var nextDependency: Int = 0,
    )

    private fun hasDependencyCycle(
        splits: List<ParsedApk>,
        byName: Map<String, ParsedApk>,
    ): Boolean {
        val state = HashMap<String, Int>(splits.size)
        for (split in splits) {
            val start = split.splitName ?: continue
            if (state[start] == 2) continue

            val first = byName[start] ?: continue
            state[start] = 1
            val stack = ArrayDeque<DependencyFrame>()
            stack.addLast(first.toFrame())

            while (stack.isNotEmpty()) {
                val frame = stack.peekLast()
                if (frame.nextDependency >= frame.dependencies.size) {
                    state[frame.name] = 2
                    stack.removeLast()
                    continue
                }

                val dependency = frame.dependencies[frame.nextDependency++]
                when (state[dependency]) {
                    1 -> return true
                    2 -> Unit
                    else -> {
                        val target = byName[dependency] ?: continue
                        state[dependency] = 1
                        stack.addLast(target.toFrame())
                    }
                }
            }
        }
        return false
    }

    private fun ParsedApk.toFrame(): DependencyFrame = DependencyFrame(
        name = requireNotNull(splitName),
        dependencies = buildList {
            configForSplit?.let(::add)
            addAll(usesSplits)
        },
    )
}
