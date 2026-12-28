package com.shinmanager.app.feature.files.domain

import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkManifestEditorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fixture = javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()

    private fun sourceApk(): File = File(tmp.newFolder(), "source.apk").also { file ->
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(fixture)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(ByteArray(256) { it.toByte() })
            zip.closeEntry()
        }
    }

    @Test
    fun editsManifestFieldsAndPublishesSignedApkWithoutChangingSource() {
        val source = sourceApk()
        val before = source.readBytes()
        val out = tmp.newFolder("out")
        val key = SelfSignedCertificate.generate("Manifest editor")

        val result = ApkManifestEditor.edit(
            ApkManifestEditRequest(
                source = source,
                outDir = out,
                appLabel = "Edited label",
                versionName = "9.8.7",
                debuggable = true,
                allowBackup = false,
                usesCleartextTraffic = false,
            ),
            key,
        )

        assertTrue(result.toString(), result is ApkManifestEditResult.Ok)
        result as ApkManifestEditResult.Ok
        val verified = ApkVerifier.Builder(result.file).build().verify()
        assertTrue(verified.errors.toString(), verified.isVerified)
        ZipFile(result.file).use { zip ->
            val doc = AxmlDocument.parse(zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes())
            val manifest = doc.nodes.filterIsInstance<AxmlNode.Start>().first { doc.elementName(it.element) == "manifest" }.element
            val app = doc.nodes.filterIsInstance<AxmlNode.Start>().first { doc.elementName(it.element) == "application" }.element
            assertEquals("9.8.7", doc.stringValue(doc.findAttribute(manifest, "versionName")!!))
            assertEquals("Edited label", doc.stringValue(doc.findAttribute(app, "label")!!))
            assertEquals(true, doc.findAttribute(app, "debuggable")!!.data == -1)
            assertEquals(false, doc.findAttribute(app, "allowBackup")!!.data == -1)
            assertEquals(false, doc.findAttribute(app, "usesCleartextTraffic")!!.data == -1)
        }
        assertEquals("source.apk", source.name)
        assertTrue(before.contentEquals(source.readBytes()))
    }

    @Test
    fun inspectPreservesPlatformCleartextDefaultWhenAttributeIsAbsent() {
        val source = sourceApk()
        val doc = AxmlDocument.parse(fixture)
        val sdk = doc.nodes.filterIsInstance<AxmlNode.Start>()
            .firstOrNull { doc.elementName(it.element) == "uses-sdk" }?.element
        val targetSdk = sdk?.let { doc.findAttribute(it, "targetSdkVersion")?.data }
        val expectedDefault = targetSdk == null || targetSdk <= 27

        val info = ApkManifestEditor.inspect(source)

        assertEquals(expectedDefault, info?.usesCleartextTraffic)
    }

    @Test
    fun rejectsSplitApkBecauseEditingOnePartWouldBreakTheSet() {
        val source = sourceApk()
        val doc = AxmlDocument.parse(fixture)
        val root = doc.nodes.filterIsInstance<AxmlNode.Start>().first { doc.elementName(it.element) == "manifest" }.element
        val split = doc.addString("config.arm64_v8a")
        root.attributes += AxmlAttribute(-1, doc.addString("split"), split, AxmlDocument.TYPE_STRING, split)
        ZipOutputStream(FileOutputStream(source, false)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(doc.toBytes())
            zip.closeEntry()
        }

        val result = ApkManifestEditor.edit(
            ApkManifestEditRequest(source, tmp.newFolder("out"), appLabel = "Edited"),
            SelfSignedCertificate.generate("Manifest editor"),
        )

        assertEquals(ApkManifestEditProblem.SPLIT_APK, (result as ApkManifestEditResult.Failed).problem)
    }
}
