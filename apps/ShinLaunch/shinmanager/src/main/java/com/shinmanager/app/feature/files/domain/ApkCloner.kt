package com.shinmanager.app.feature.files.domain

import com.android.apksig.ApkSigner
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.io.ByteArrayOutputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

enum class CloneProblem {
    NOT_AN_APK,
    NO_MANIFEST,
    MALFORMED_MANIFEST,
    SPLIT_APK,
    INVALID_PACKAGE,
    SAME_PACKAGE,
    IO_ERROR,
    SIGN_FAILED,
    MANIFEST_TOO_LARGE,
}

data class ApkInfo(val packageName: String, val isSplit: Boolean)

data class CloneRequest(
    val source: File,
    val outDir: File,
    val newPackage: String,
    val newLabel: String?,
)

sealed interface CloneResult {
    data class Ok(val file: File, val oldPackage: String, val newPackage: String, val changedAttributes: Int) : CloneResult
    data class Failed(val problem: CloneProblem, val detail: String? = null) : CloneResult
}

object ApkSigning {
    /** Menandatangani dengan APK Signature Scheme v2 (perangkat ini minSdk 26, jadi v1 tidak diperlukan). */
    fun sign(input: File, output: File, key: SigningKey) {
        val config = ApkSigner.SignerConfig.Builder("shinmanager-clone", key.privateKey, listOf(key.certificate)).build()
        ApkSigner.Builder(listOf(config))
            .setInputApk(input)
            .setOutputApk(output)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(false)
            .build()
            .sign()
    }
}

/**
 * Kloning APK offline: ubah manifest (package, authority, permission, label), tulis ulang APK, tandatangani
 * dengan kunci klon milik perangkat. Hanya mendukung APK tunggal (bukan split/App Bundle). Sumber tidak diubah.
 * Hasil bisa gagal berjalan bila aplikasi memeriksa nama paket/tanda tangannya sendiri atau memakai layanan
 * yang terikat paket (mis. login Google); ini batas pendekatan, bukan galat.
 */
object ApkCloner {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024

    private class ManifestTooLargeException : IOException("AndroidManifest.xml melebihi batas 4 MiB")

    private fun readManifestBytes(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_MANIFEST_BYTES) throw ManifestTooLargeException()
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    fun inspect(source: File): ApkInfo? {
        val doc = readManifest(source) ?: return null
        val pkg = ManifestCloner.readPackage(doc) ?: return null
        return ApkInfo(pkg, ManifestCloner.hasSplitAttribute(doc))
    }

    fun clone(request: CloneRequest, key: SigningKey): CloneResult {
        if (!PackageNames.isValid(request.newPackage)) return CloneResult.Failed(CloneProblem.INVALID_PACKAGE)

        val manifestBytes = try {
            ZipFile(request.source).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml") ?: return CloneResult.Failed(CloneProblem.NO_MANIFEST)
                zip.getInputStream(entry).use(::readManifestBytes)
            }
        } catch (e: ZipException) {
            return CloneResult.Failed(CloneProblem.NOT_AN_APK)
        } catch (e: ManifestTooLargeException) {
            return CloneResult.Failed(CloneProblem.MANIFEST_TOO_LARGE, e.message)
        } catch (e: IOException) {
            return CloneResult.Failed(CloneProblem.IO_ERROR, e.message)
        }

        val doc = try {
            AxmlDocument.parse(manifestBytes)
        } catch (e: AxmlException) {
            return CloneResult.Failed(CloneProblem.MALFORMED_MANIFEST, e.message)
        }
        if (ManifestCloner.hasSplitAttribute(doc)) return CloneResult.Failed(CloneProblem.SPLIT_APK)
        val oldPackage = ManifestCloner.readPackage(doc) ?: return CloneResult.Failed(CloneProblem.MALFORMED_MANIFEST)
        if (oldPackage == request.newPackage) return CloneResult.Failed(CloneProblem.SAME_PACKAGE)

        val transformed = try {
            ManifestCloner.transform(doc, request.newPackage, request.newLabel?.takeIf { it.isNotBlank() })
        } catch (e: AxmlException) {
            return CloneResult.Failed(CloneProblem.MALFORMED_MANIFEST, e.message)
        }

        var repacked: File? = null
        var signed: File? = null
        try {
            val repackedFile = Files.createTempFile(request.outDir.toPath(), ".shinmanager-clone-", ".repack").toFile()
            repacked = repackedFile
            val signedFile = Files.createTempFile(request.outDir.toPath(), ".shinmanager-clone-", ".shinpart").toFile()
            signed = signedFile
            ApkRepack.repack(request.source, doc.toBytes(), repackedFile)
            try {
                ApkSigning.sign(repackedFile, signedFile, key)
            } catch (e: Exception) {
                return CloneResult.Failed(CloneProblem.SIGN_FAILED, e.message ?: e.javaClass.simpleName)
            }

            // Pick the final name only after signing, then publish without REPLACE_EXISTING.
            // If another clone wins the same name between selection and publication, choose again.
            repeat(100_000) {
                val target = FileOperations.uniqueTarget(request.outDir, "${request.newPackage}.apk", false)
                    ?: return CloneResult.Failed(CloneProblem.IO_ERROR)
                try {
                    Files.move(signedFile.toPath(), target.toPath())
                    return CloneResult.Ok(
                        target,
                        transformed.oldPackage,
                        request.newPackage,
                        transformed.changedAttributes,
                    )
                } catch (_: FileAlreadyExistsException) {
                    // A concurrent clone created this target; retry with the next available name.
                }
            }
            return CloneResult.Failed(CloneProblem.IO_ERROR, "Tidak dapat menentukan nama output yang bebas")
        } catch (e: IOException) {
            return CloneResult.Failed(CloneProblem.IO_ERROR, e.message)
        } catch (e: SecurityException) {
            return CloneResult.Failed(CloneProblem.IO_ERROR, e.message)
        } finally {
            repacked?.delete()
            signed?.delete()
        }
    }

    private fun readManifest(source: File): AxmlDocument? = try {
        ZipFile(source).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return null
            AxmlDocument.parse(zip.getInputStream(entry).use(::readManifestBytes))
        }
    } catch (e: ZipException) {
        null
    } catch (e: IOException) {
        null
    } catch (e: AxmlException) {
        null
    }
}
