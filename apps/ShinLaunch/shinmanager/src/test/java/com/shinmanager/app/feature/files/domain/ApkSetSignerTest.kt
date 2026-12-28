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

class ApkSetSignerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fixture = javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()

    private fun apk(name: String, split: String? = null): File {
        val doc = AxmlDocument.parse(fixture)
        if (split != null) {
            val root = doc.nodes.filterIsInstance<AxmlNode.Start>().first { doc.elementName(it.element) == "manifest" }.element
            val value = doc.addString(split)
            root.attributes += AxmlAttribute(-1, doc.addString("split"), value, AxmlDocument.TYPE_STRING, value)
        }
        return File(tmp.newFolder(), name).also { file ->
            ZipOutputStream(FileOutputStream(file)).use { zip ->
                zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zip.write(doc.toBytes())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("classes.dex"))
                zip.write(ByteArray(128) { it.toByte() })
                zip.closeEntry()
            }
        }
    }

    @Test
    fun signsEverySplitWithSameCertificateAndPreservesPackage() {
        val base = apk("base.apk")
        val split = apk("config.apk", "config.arm64_v8a")
        val before = listOf(base.readBytes(), split.readBytes())
        val key = SelfSignedCertificate.generate("APK set signer")

        val result = ApkSetSigner.sign(listOf(split, base), tmp.newFolder("out"), key)

        assertTrue(result.toString(), result is ApkSetSignResult.Ok)
        result as ApkSetSignResult.Ok
        assertEquals(2, result.files.size)
        val signatures = result.files.map { file ->
            val verified = ApkVerifier.Builder(file).build().verify()
            assertTrue(verified.errors.toString(), verified.isVerified)
            ZipFile(file).use { zip ->
                val doc = AxmlDocument.parse(zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes())
                assertEquals("com.shinmanager.app", ManifestCloner.readPackage(doc))
            }
            verified.signerCertificates.single().encoded
        }
        assertArrayEquals(signatures[0], signatures[1])
        assertArrayEquals(before[0], base.readBytes())
        assertArrayEquals(before[1], split.readBytes())
    }
}
