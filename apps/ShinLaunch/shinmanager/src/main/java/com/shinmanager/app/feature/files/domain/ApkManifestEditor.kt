package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.zip.ZipException
import java.util.zip.ZipFile

data class ApkManifestInfo(
    val packageName: String,
    val appLabel: String?,
    val versionName: String?,
    val debuggable: Boolean?,
    val allowBackup: Boolean?,
    val usesCleartextTraffic: Boolean?,
)

data class ApkManifestEditRequest(
    val source: File,
    val outDir: File,
    val appLabel: String? = null,
    val versionName: String? = null,
    val debuggable: Boolean? = null,
    val allowBackup: Boolean? = null,
    val usesCleartextTraffic: Boolean? = null,
)

enum class ApkManifestEditProblem {
    NOT_AN_APK,
    MISSING_MANIFEST,
    MALFORMED_MANIFEST,
    SPLIT_APK,
    INVALID_VALUE,
    IO_ERROR,
    SIGN_FAILED,
}

sealed interface ApkManifestEditResult {
    data class Ok(val file: File, val packageName: String, val changedAttributes: Int) : ApkManifestEditResult
    data class Failed(val problem: ApkManifestEditProblem, val detail: String? = null) : ApkManifestEditResult
}

/** Offline editor for a safe, explicit subset of AndroidManifest.xml attributes. */
object ApkManifestEditor {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
    private const val TYPE_INT_BOOLEAN = 0x12

    fun inspect(source: File): ApkManifestInfo? {
        if (!source.isFile) return null
        return try {
            val bytes = ZipFile(source).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml") ?: return null
                zip.getInputStream(entry).use(::readBoundedManifest)
            }
            val doc = AxmlDocument.parse(bytes)
            val manifest = doc.nodes.filterIsInstance<AxmlNode.Start>()
                .firstOrNull { doc.elementName(it.element) == "manifest" }?.element ?: return null
            if (doc.findAttribute(manifest, "split", android = false) != null) return null
            val packageName = doc.findAttribute(manifest, "package", android = false)
                ?.let(doc::stringValue)?.takeIf(PackageNames::isValid) ?: return null
            val application = doc.nodes.filterIsInstance<AxmlNode.Start>()
                .firstOrNull { doc.elementName(it.element) == "application" }?.element ?: return null
            val targetSdk = doc.nodes.filterIsInstance<AxmlNode.Start>()
                .firstOrNull { doc.elementName(it.element) == "uses-sdk" }?.element
                ?.let { doc.findAttribute(it, "targetSdkVersion")?.data }
            val defaultCleartext = targetSdk == null || targetSdk <= 27
            fun bool(name: String): Boolean? = doc.findAttribute(application, name)?.let {
                if (it.dataType == TYPE_INT_BOOLEAN) it.data != 0 else null
            }
            ApkManifestInfo(
                packageName = packageName,
                appLabel = doc.findAttribute(application, "label")?.let(doc::stringValue),
                versionName = doc.findAttribute(manifest, "versionName")?.let(doc::stringValue),
                debuggable = bool("debuggable"),
                allowBackup = bool("allowBackup"),
                usesCleartextTraffic = bool("usesCleartextTraffic") ?: defaultCleartext,
            )
        } catch (_: IOException) {
            null
        } catch (_: AxmlException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    fun edit(request: ApkManifestEditRequest, key: SigningKey): ApkManifestEditResult {
        if (!valid(request.appLabel, 128) || !valid(request.versionName, 128)) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.INVALID_VALUE)
        }
        if (!request.outDir.isDirectory || !request.source.isFile) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR)
        }
        val manifestBytes = try {
            ZipFile(request.source).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml")
                    ?: return ApkManifestEditResult.Failed(ApkManifestEditProblem.MISSING_MANIFEST)
                zip.getInputStream(entry).use(::readBoundedManifest)
            }
        } catch (_: ZipException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.NOT_AN_APK)
        } catch (error: ManifestLimitException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.MALFORMED_MANIFEST, error.message)
        } catch (error: IOException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR, error.message)
        }

        val doc = try {
            AxmlDocument.parse(manifestBytes)
        } catch (error: AxmlException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.MALFORMED_MANIFEST, error.message)
        }
        val manifest = doc.nodes.filterIsInstance<AxmlNode.Start>()
            .firstOrNull { doc.elementName(it.element) == "manifest" }?.element
            ?: return ApkManifestEditResult.Failed(ApkManifestEditProblem.MALFORMED_MANIFEST)
        if (doc.findAttribute(manifest, "split", android = false) != null) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.SPLIT_APK)
        }
        val packageName = doc.findAttribute(manifest, "package", android = false)
            ?.let(doc::stringValue)
            ?.takeIf(PackageNames::isValid)
            ?: return ApkManifestEditResult.Failed(ApkManifestEditProblem.MALFORMED_MANIFEST)
        val application = doc.nodes.filterIsInstance<AxmlNode.Start>()
            .firstOrNull { doc.elementName(it.element) == "application" }?.element
            ?: return ApkManifestEditResult.Failed(ApkManifestEditProblem.MALFORMED_MANIFEST)
        val targetSdk = doc.nodes.filterIsInstance<AxmlNode.Start>()
            .firstOrNull { doc.elementName(it.element) == "uses-sdk" }?.element
            ?.let { doc.findAttribute(it, "targetSdkVersion")?.data }
        val defaultCleartext = targetSdk == null || targetSdk <= 27

        var changed = 0
        fun setString(element: AxmlElement, name: String, value: String?) {
            if (value == null) return
            val attr = doc.findAttribute(element, name) ?: AxmlAttribute(
                namespace = doc.addString(AxmlDocument.ANDROID_NS),
                name = doc.addString(name),
                rawValue = -1,
                dataType = AxmlDocument.TYPE_STRING,
                data = -1,
            ).also { element.attributes += it }
            if (doc.stringValue(attr) != value) {
                doc.setString(attr, value)
                changed++
            }
        }
        fun setBoolean(name: String, value: Boolean?, defaultValue: Boolean) {
            if (value == null) return
            var attr = doc.findAttribute(application, name)
            if (attr == null && value == defaultValue) return
            val created = attr == null
            if (attr == null) {
                attr = AxmlAttribute(
                    namespace = doc.addString(AxmlDocument.ANDROID_NS),
                    name = doc.addString(name),
                    rawValue = -1,
                    dataType = TYPE_INT_BOOLEAN,
                    data = 0,
                ).also { application.attributes += it }
            }
            val data = if (value) -1 else 0
            if (created || attr.dataType != TYPE_INT_BOOLEAN || attr.data != data) {
                attr.rawValue = -1
                attr.dataType = TYPE_INT_BOOLEAN
                attr.data = data
                changed++
            }
        }

        setString(application, "label", request.appLabel)
        setString(manifest, "versionName", request.versionName)
        setBoolean("debuggable", request.debuggable, defaultValue = false)
        setBoolean("allowBackup", request.allowBackup, defaultValue = true)
        setBoolean("usesCleartextTraffic", request.usesCleartextTraffic, defaultValue = defaultCleartext)

        var repacked: File? = null
        var signed: File? = null
        try {
            repacked = Files.createTempFile(request.outDir.toPath(), ".shinmanager-edit-", ".repack").toFile()
            signed = Files.createTempFile(request.outDir.toPath(), ".shinmanager-edit-", ".signed").toFile()
            ApkRepack.repack(request.source, doc.toBytes(), repacked)
            try {
                ApkSigning.sign(repacked, signed, key)
            } catch (error: Exception) {
                return ApkManifestEditResult.Failed(
                    ApkManifestEditProblem.SIGN_FAILED,
                    error.message ?: error.javaClass.simpleName,
                )
            }
            repeat(100_000) {
                val target = FileOperations.uniqueTarget(
                    request.outDir,
                    "${request.source.nameWithoutExtension}.edited.apk",
                    false,
                ) ?: return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR)
                try {
                    Files.move(signed.toPath(), target.toPath())
                    return ApkManifestEditResult.Ok(target, packageName, changed)
                } catch (_: FileAlreadyExistsException) {
                    // Another edit published the same target concurrently; select a new name.
                }
            }
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR)
        } catch (error: IOException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR, error.message)
        } catch (error: SecurityException) {
            return ApkManifestEditResult.Failed(ApkManifestEditProblem.IO_ERROR, error.message)
        } finally {
            repacked?.delete()
            signed?.delete()
        }
    }

    private fun valid(value: String?, maxLength: Int): Boolean =
        value == null || (value.length <= maxLength && value.none { it == '\u0000' })

    private class ManifestLimitException : IOException("AndroidManifest.xml exceeds 4 MiB")

    private fun readBoundedManifest(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_MANIFEST_BYTES) throw ManifestLimitException()
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
