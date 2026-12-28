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

class ApkSignerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun signsApkAndPreservesManifestAndSource() {
        val manifest = javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()
        val source = File(tmp.newFolder(), "unsigned.apk")
        ZipOutputStream(FileOutputStream(source)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifest)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(ByteArray(256) { it.toByte() })
            zip.closeEntry()
        }
        val before = source.readBytes()
        val output = tmp.newFolder("out")

        val result = ApkSigner.sign(
            ApkSignRequest(source, output),
            SelfSignedCertificate.generate("APK signer"),
        )

        assertTrue(result.toString(), result is ApkSignResult.Ok)
        result as ApkSignResult.Ok
        val verification = ApkVerifier.Builder(result.file).build().verify()
        assertTrue(verification.errors.toString(), verification.isVerified)
        ZipFile(result.file).use { zip ->
            assertTrue(zip.getEntry("AndroidManifest.xml") != null)
            assertTrue(zip.getEntry("classes.dex") != null)
            val outputManifest = zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes()
            assertEquals(AxmlDocument.parse(manifest).toBytes().toList(), AxmlDocument.parse(outputManifest).toBytes().toList())
        }
        assertTrue(before.contentEquals(source.readBytes()))
    }
}
