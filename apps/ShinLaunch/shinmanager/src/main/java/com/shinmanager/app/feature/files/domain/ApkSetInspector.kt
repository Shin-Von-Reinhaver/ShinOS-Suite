package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile

enum class ApkSetProblem {
    EMPTY_SET,
    INVALID_APK,
    MISSING_MANIFEST,
    MALFORMED_MANIFEST,
    INVALID_PACKAGE,
    MISSING_BASE,
    MULTIPLE_BASES,
    DUPLICATE_SPLIT,
    PACKAGE_MISMATCH,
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
 * Memvalidasi struktur satu set APK sebelum proses transformasi multi-APK.
 *
 * Pemeriksa ini sengaja hanya mengidentifikasi base dan split serta memastikan identitas paket konsisten.
 * Ia tidak menganggap set valid berarti seluruh dependency feature/config split sudah lengkap; resolusi
 * dependency dan instalasi atomik menjadi tanggung jawab tahap pipeline berikutnya.
 */
object ApkSetInspector {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
    private val SAFE_SPLIT_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,199}$")

    private data class ParsedApk(
        val file: File,
        val packageName: String,
        val splitName: String?,
    )

    fun inspect(files: List<File>): ApkSetInspection {
        if (files.isEmpty()) return ApkSetInspection.Invalid(ApkSetProblem.EMPTY_SET)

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
                    splitName.isNullOrBlank() ||
                        !SAFE_SPLIT_NAME.matches(splitName)
                )
            ) {
                return ApkSetInspection.Invalid(ApkSetProblem.MALFORMED_MANIFEST, file)
            }
            parsed += ParsedApk(file, packageName, splitName)
        }

        val packageName = parsed.first().packageName
        if (parsed.any { it.packageName != packageName }) {
            return ApkSetInspection.Invalid(ApkSetProblem.PACKAGE_MISMATCH)
        }

        val bases = parsed.filter { it.splitName == null }
        if (bases.isEmpty()) return ApkSetInspection.Invalid(ApkSetProblem.MISSING_BASE)
        if (bases.size > 1) return ApkSetInspection.Invalid(ApkSetProblem.MULTIPLE_BASES)

        val splits = parsed.filter { it.splitName != null }
        val duplicate = splits.groupBy { it.splitName }.values.firstOrNull { it.size > 1 }
        if (duplicate != null) return ApkSetInspection.Invalid(ApkSetProblem.DUPLICATE_SPLIT, duplicate.last().file)

        return ApkSetInspection.Valid(
            ApkSet(
                packageName = packageName,
                base = ApkSetEntry(bases.single().file, null),
                splits = splits.sortedBy { it.splitName }.map { ApkSetEntry(it.file, it.splitName) },
            ),
        )
    }
}
