package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

data class CloneSetRequest(
    val sources: List<File>,
    val outDir: File,
    val newPackage: String,
    val newLabel: String?,
)

enum class ApkSetCloneProblem {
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
    SAME_PACKAGE,
    IO_ERROR,
    SIGN_FAILED,
}

sealed interface CloneSetCloneResult {
    data class Ok(
        val directory: File,
        val files: List<File>,
        val oldPackage: String,
        val newPackage: String,
        val changedAttributes: Int,
    ) : CloneSetCloneResult

    data class Failed(
        val problem: ApkSetCloneProblem,
        val detail: String? = null,
    ) : CloneSetCloneResult
}

/**
 * Clones a structurally consistent base + split APK set as one publishable directory.
 * Split dependency completeness is not resolved here; PackageInstaller remains the final compatibility check.
 * Every output APK receives the same local signing identity. Source APKs are read-only.
 *
 * The returned directory is an export artifact; installation must pass all files to one
 * PackageInstaller.Session. Opening only base.apk with ACTION_VIEW is not a valid split install.
 */
object ApkSetCloner {
    fun clone(request: CloneSetRequest, key: SigningKey): CloneSetCloneResult {
        if (!PackageNames.isValid(request.newPackage)) {
            return CloneSetCloneResult.Failed(ApkSetCloneProblem.INVALID_PACKAGE)
        }
        val inspected = ApkSetInspector.inspect(request.sources)
        val set = when (inspected) {
            is ApkSetInspection.Valid -> inspected.apkSet
            is ApkSetInspection.Invalid -> return CloneSetCloneResult.Failed(inspected.problem.toCloneProblem())
        }
        if (set.packageName == request.newPackage) {
            return CloneSetCloneResult.Failed(ApkSetCloneProblem.SAME_PACKAGE)
        }
        if (!request.outDir.isDirectory || Files.isSymbolicLink(request.outDir.toPath())) {
            return CloneSetCloneResult.Failed(ApkSetCloneProblem.IO_ERROR, "Folder output tidak tersedia")
        }

        var staging: File? = null
        try {
            staging = Files.createTempDirectory(request.outDir.toPath(), ".shinmanager-apkset-").toFile()
            val outputEntries = listOf(set.base) + set.splits
            var changedAttributes = 0
            val outputFiles = ArrayList<File>(outputEntries.size)

            for (entry in outputEntries) {
                val manifest = readManifest(entry.file)
                    ?: return CloneSetCloneResult.Failed(ApkSetCloneProblem.MALFORMED_MANIFEST)
                val transformed = try {
                    ManifestCloner.transform(
                        manifest,
                        request.newPackage,
                        request.newLabel?.takeIf { it.isNotBlank() },
                    )
                } catch (error: AxmlException) {
                    return CloneSetCloneResult.Failed(ApkSetCloneProblem.MALFORMED_MANIFEST, error.message)
                }
                if (transformed.oldPackage != set.packageName) {
                    return CloneSetCloneResult.Failed(ApkSetCloneProblem.PACKAGE_MISMATCH)
                }
                changedAttributes += transformed.changedAttributes

                val outputName = entry.splitName?.let { "split_$it.apk" } ?: "base.apk"
                val repacked = File(staging, ".$outputName.repack")
                val signed = File(staging, ".$outputName.signed")
                try {
                    ApkRepack.repack(entry.file, manifest.toBytes(), repacked)
                    try {
                        ApkSigning.sign(repacked, signed, key)
                    } catch (error: Exception) {
                        return CloneSetCloneResult.Failed(
                            ApkSetCloneProblem.SIGN_FAILED,
                            error.message ?: error.javaClass.simpleName,
                        )
                    }
                    val published = File(staging, outputName)
                    Files.move(signed.toPath(), published.toPath())
                    outputFiles += published
                } finally {
                    repacked.delete()
                    signed.delete()
                }
            }

            val finalDirectory = publishDirectory(staging, request.outDir, request.newPackage)
                ?: return CloneSetCloneResult.Failed(
                    ApkSetCloneProblem.IO_ERROR,
                    "Tidak dapat memublikasikan satu set APK tanpa menimpa hasil lain",
                )
            staging = null
            val finalFiles = outputFiles.map { File(finalDirectory, it.name) }
            return CloneSetCloneResult.Ok(
                directory = finalDirectory,
                files = finalFiles,
                oldPackage = set.packageName,
                newPackage = request.newPackage,
                changedAttributes = changedAttributes,
            )
        } catch (error: IOException) {
            return CloneSetCloneResult.Failed(ApkSetCloneProblem.IO_ERROR, error.message)
        } catch (error: SecurityException) {
            return CloneSetCloneResult.Failed(ApkSetCloneProblem.IO_ERROR, error.message)
        } finally {
            staging?.deleteRecursively()
        }
    }

    private fun readManifest(apk: File): AxmlDocument? = try {
        java.util.zip.ZipFile(apk).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return null
            zip.getInputStream(entry).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 4 * 1024 * 1024) return null
                    output.write(buffer, 0, count)
                }
                AxmlDocument.parse(output.toByteArray())
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: AxmlException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun publishDirectory(staging: File, outDir: File, packageName: String): File? {
        repeat(100_000) {
            val target = FileOperations.uniqueTarget(outDir, "$packageName.apkset", true) ?: return null
            try {
                // Same-volume directory rename publishes the complete set without replacing an existing target.
                return Files.move(staging.toPath(), target.toPath()).toFile()
            } catch (_: FileAlreadyExistsException) {
                // Another operation claimed this name after uniqueTarget checked it.
            }
        }
        return null
    }

    private fun ApkSetProblem.toCloneProblem(): ApkSetCloneProblem = when (this) {
        ApkSetProblem.EMPTY_SET -> ApkSetCloneProblem.EMPTY_SET
        ApkSetProblem.TOO_MANY_APKS -> ApkSetCloneProblem.TOO_MANY_APKS
        ApkSetProblem.TOO_MANY_APKS -> ApkSetCloneProblem.TOO_MANY_APKS
        ApkSetProblem.INVALID_APK -> ApkSetCloneProblem.INVALID_APK
        ApkSetProblem.MISSING_MANIFEST -> ApkSetCloneProblem.MISSING_MANIFEST
        ApkSetProblem.MALFORMED_MANIFEST -> ApkSetCloneProblem.MALFORMED_MANIFEST
        ApkSetProblem.INVALID_PACKAGE -> ApkSetCloneProblem.INVALID_PACKAGE
        ApkSetProblem.MISSING_BASE -> ApkSetCloneProblem.MISSING_BASE
        ApkSetProblem.MULTIPLE_BASES -> ApkSetCloneProblem.MULTIPLE_BASES
        ApkSetProblem.DUPLICATE_SPLIT -> ApkSetCloneProblem.DUPLICATE_SPLIT
        ApkSetProblem.PACKAGE_MISMATCH -> ApkSetCloneProblem.PACKAGE_MISMATCH
        ApkSetProblem.VERSION_MISMATCH -> ApkSetCloneProblem.VERSION_MISMATCH
        ApkSetProblem.MISSING_SPLIT_DEPENDENCY -> ApkSetCloneProblem.MISSING_SPLIT_DEPENDENCY
        ApkSetProblem.INVALID_SPLIT_DEPENDENCY -> ApkSetCloneProblem.INVALID_SPLIT_DEPENDENCY
        ApkSetProblem.SPLIT_DEPENDENCY_CYCLE -> ApkSetCloneProblem.SPLIT_DEPENDENCY_CYCLE
        ApkSetProblem.IO_ERROR -> ApkSetCloneProblem.IO_ERROR
    }
}
