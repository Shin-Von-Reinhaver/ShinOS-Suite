package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.zip.ZipFile

enum class ApkSetSignProblem {
    INVALID_SET,
    INVALID_OUTPUT,
    IO_ERROR,
    SIGN_FAILED,
}

sealed interface ApkSetSignResult {
    data class Ok(val directory: File, val files: List<File>, val packageName: String) : ApkSetSignResult
    data class Failed(val problem: ApkSetSignProblem, val detail: String? = null) : ApkSetSignResult
}

/** Re-signs a structurally consistent base/split set without changing package metadata or payload entries.
 * Feature/config split dependency completeness is not verified by this structural signer.
 */
object ApkSetSigner {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024

    fun sign(sources: List<File>, outDir: File, key: SigningKey): ApkSetSignResult {
        val inspection = ApkSetInspector.inspect(sources)
        val set = (inspection as? ApkSetInspection.Valid)?.apkSet
            ?: return ApkSetSignResult.Failed(ApkSetSignProblem.INVALID_SET)
        if (!outDir.isDirectory || Files.isSymbolicLink(outDir.toPath())) {
            return ApkSetSignResult.Failed(ApkSetSignProblem.INVALID_OUTPUT)
        }
        var staging: File? = null
        try {
            staging = Files.createTempDirectory(outDir.toPath(), ".shinmanager-signed-set-").toFile()
            val entries = listOf(set.base) + set.splits
            val outputs = ArrayList<File>(entries.size)
            for (entry in entries) {
                val manifest = readManifest(entry.file)
                    ?: return ApkSetSignResult.Failed(ApkSetSignProblem.INVALID_SET)
                val repacked = File(staging, ".${entry.file.name}.repack")
                val signed = File(staging, ".${entry.file.name}.signed")
                try {
                    ApkRepack.repack(entry.file, manifest, repacked)
                    try {
                        ApkSigning.sign(repacked, signed, key)
                    } catch (error: Exception) {
                        return ApkSetSignResult.Failed(
                            ApkSetSignProblem.SIGN_FAILED,
                            error.message ?: error.javaClass.simpleName,
                        )
                    }
                    val name = entry.splitName?.let { "split_$it.apk" } ?: "base.apk"
                    val published = File(staging, name)
                    Files.move(signed.toPath(), published.toPath())
                    outputs += published
                } finally {
                    repacked.delete()
                    signed.delete()
                }
            }
            val target = publishDirectory(staging, outDir, set.packageName)
                ?: return ApkSetSignResult.Failed(ApkSetSignProblem.IO_ERROR)
            staging = null
            return ApkSetSignResult.Ok(target, outputs.map { File(target, it.name) }, set.packageName)
        } catch (error: IOException) {
            return ApkSetSignResult.Failed(ApkSetSignProblem.IO_ERROR, error.message)
        } catch (error: SecurityException) {
            return ApkSetSignResult.Failed(ApkSetSignProblem.IO_ERROR, error.message)
        } finally {
            staging?.deleteRecursively()
        }
    }

    private fun readManifest(apk: File): ByteArray? = try {
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return null
            zip.getInputStream(entry).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_MANIFEST_BYTES) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        }
    } catch (_: IOException) {
        null
    }

    private fun publishDirectory(staging: File, outDir: File, packageName: String): File? {
        repeat(100_000) {
            val target = FileOperations.uniqueTarget(outDir, "$packageName.signed.apkset", true) ?: return null
            try {
                return Files.move(staging.toPath(), target.toPath()).toFile()
            } catch (_: FileAlreadyExistsException) {
                // Do not overwrite a previously signed set.
            }
        }
        return null
    }
}
