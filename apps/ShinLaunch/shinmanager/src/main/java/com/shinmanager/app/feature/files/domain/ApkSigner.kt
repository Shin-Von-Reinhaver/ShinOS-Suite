package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.zip.ZipException
import java.util.zip.ZipFile

data class ApkSignRequest(val source: File, val outDir: File)

enum class ApkSignProblem { NOT_APK, MISSING_MANIFEST, MALFORMED_MANIFEST, IO_ERROR, SIGN_FAILED }

sealed interface ApkSignResult {
    data class Ok(val file: File, val packageName: String) : ApkSignResult
    data class Failed(val problem: ApkSignProblem, val detail: String? = null) : ApkSignResult
}

/** Re-signs an APK with the local key without changing its manifest or DEX/resource payloads. */
object ApkSigner {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024

    fun sign(request: ApkSignRequest, key: SigningKey): ApkSignResult {
        if (!request.source.isFile || !request.source.extension.equals("apk", true)) {
            return ApkSignResult.Failed(ApkSignProblem.NOT_APK)
        }
        if (!request.outDir.isDirectory) return ApkSignResult.Failed(ApkSignProblem.IO_ERROR)
        val manifest = try {
            ZipFile(request.source).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml")
                    ?: return ApkSignResult.Failed(ApkSignProblem.MISSING_MANIFEST)
                zip.getInputStream(entry).use(::readBounded)
            }
        } catch (_: ZipException) {
            return ApkSignResult.Failed(ApkSignProblem.NOT_APK)
        } catch (error: IOException) {
            return ApkSignResult.Failed(ApkSignProblem.IO_ERROR, error.message)
        }
        val packageName = try {
            val doc = AxmlDocument.parse(manifest)
            doc.findAttribute(
                doc.nodes.filterIsInstance<AxmlNode.Start>().first { doc.elementName(it.element) == "manifest" }.element,
                "package",
                android = false,
            )?.let(doc::stringValue)?.takeIf(PackageNames::isValid)
        } catch (_: Exception) {
            null
        } ?: return ApkSignResult.Failed(ApkSignProblem.MALFORMED_MANIFEST)

        var repacked: File? = null
        var signed: File? = null
        try {
            repacked = Files.createTempFile(request.outDir.toPath(), ".shinmanager-sign-", ".repack").toFile()
            signed = Files.createTempFile(request.outDir.toPath(), ".shinmanager-sign-", ".signed").toFile()
            ApkRepack.repack(request.source, manifest, repacked)
            try {
                ApkSigning.sign(repacked, signed, key)
            } catch (error: Exception) {
                return ApkSignResult.Failed(ApkSignProblem.SIGN_FAILED, error.message ?: error.javaClass.simpleName)
            }
            repeat(100_000) {
                val target = FileOperations.uniqueTarget(
                    request.outDir,
                    "${request.source.nameWithoutExtension}.signed.apk",
                    false,
                ) ?: return ApkSignResult.Failed(ApkSignProblem.IO_ERROR)
                try {
                    Files.move(signed.toPath(), target.toPath())
                    return ApkSignResult.Ok(target, packageName)
                } catch (_: FileAlreadyExistsException) {
                    // Never replace an existing signed output.
                }
            }
            return ApkSignResult.Failed(ApkSignProblem.IO_ERROR)
        } catch (error: IOException) {
            return ApkSignResult.Failed(ApkSignProblem.IO_ERROR, error.message)
        } catch (error: SecurityException) {
            return ApkSignResult.Failed(ApkSignProblem.IO_ERROR, error.message)
        } finally {
            repacked?.delete()
            signed?.delete()
        }
    }

    private fun readBounded(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_MANIFEST_BYTES) throw IOException("Manifest exceeds 4 MiB")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
