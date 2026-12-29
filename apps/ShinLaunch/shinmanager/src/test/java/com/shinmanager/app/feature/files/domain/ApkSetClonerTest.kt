package com.shinmanager.app.feature.files.domain

import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkSetClonerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val baseManifest = javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()

    private fun manifest(splitName: String? = null): ByteArray {
        val doc = AxmlDocument.parse(baseManifest)
        if (splitName != null) {
            val root = doc.nodes.filterIsInstance<AxmlNode.Start>()
                .first { doc.elementName(it.element) == "manifest" }.element
            val value = doc.addString(splitName)
            root.attributes += AxmlAttribute(-1, doc.addString("split"), value, AxmlDocument.TYPE_STRING, value)
        }
        return doc.toBytes()
    }

    private fun apk(name: String, splitName: String? = null): File =
        File(tmp.newFolder(), name).also { file ->
            ZipOutputStream(FileOutputStream(file)).use { zip ->
                zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zip.write(manifest(splitName))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("assets/$name.txt"))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }

    @Test
    fun clonesBaseAndEverySplitWithOnePackageAndSigningIdentity() {
        val base = apk("base.apk")
        val config = apk("config.apk", "config.arm64_v8a")
        val feature = apk("feature.apk", "feature_camera")
        val key = SelfSignedCertificate.generate("Split clone")
        val out = tmp.newFolder("output")

        val result = ApkSetCloner.clone(
            CloneSetRequest(listOf(feature, base, config), out, "com.clone.shin", "Shin Clone"),
            key,
        )

        assertTrue(result.toString(), result is CloneSetCloneResult.Ok)
        result as CloneSetCloneResult.Ok
        assertEquals(3, result.files.size)
        assertEquals(setOf("base.apk", "split_config.arm64_v8a.apk", "split_feature_camera.apk"), result.files.map { it.name }.toSet())
        val certificates = result.files.map { file ->
            val verified = ApkVerifier.Builder(file).build().verify()
            assertTrue(verified.errors.toString(), verified.isVerified)
            assertArrayEquals(key.certificate.encoded, verified.signerCertificates.single().encoded)
            ZipFile(file).use { zip ->
                val doc = AxmlDocument.parse(zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes())
                assertEquals("com.clone.shin", ManifestCloner.readPackage(doc))
            }
            verified.signerCertificates.single().encoded
        }
        certificates.drop(1).forEach { assertArrayEquals(certificates.first(), it) }
        assertTrue(File(result.directory, "base.apk").isFile)
    }

    @Test
    fun rejectsOversizedSetBeforeOpeningApkFilesOrPublishingOutput() {
        val notOpened = File(tmp.newFolder(), "not-opened.apk")
        val out = tmp.newFolder("oversized-output")
        val result = ApkSetCloner.clone(
            CloneSetRequest(
                List(ApkSetInspector.MAX_APK_FILES + 1) { notOpened },
                out,
                "com.clone.shin",
                null,
            ),
            SelfSignedCertificate.generate("Split clone"),
        )
        assertEquals(CloneSetCloneResult.Failed(ApkSetCloneProblem.TOO_MANY_APKS), result)
        assertEquals(emptyList<File>(), out.listFiles()!!.toList())
    }

    @Test
    fun refusesIncompleteSetBeforePublishingAnyOutput() {
        val split = apk("config.apk", "config.arm64_v8a")
        val out = tmp.newFolder("output")
        val key = SelfSignedCertificate.generate("Split clone")

        val result = ApkSetCloner.clone(
            CloneSetRequest(listOf(split), out, "com.clone.shin", null),
            key,
        )

        assertEquals(CloneSetCloneResult.Failed(ApkSetCloneProblem.MISSING_BASE), result)
        assertEquals(emptyList<File>(), out.listFiles()!!.toList())
    }

    @Test
    fun preservesSourceApkBytes() {
        val base = apk("base.apk")
        val split = apk("config.apk", "config.arm64_v8a")
        val before = listOf(base.readBytes(), split.readBytes())

        ApkSetCloner.clone(
            CloneSetRequest(listOf(base, split), tmp.newFolder("output"), "com.clone.shin", null),
            SelfSignedCertificate.generate("Split clone"),
        )

        assertArrayEquals(before[0], base.readBytes())
        assertArrayEquals(before[1], split.readBytes())
    }
}
