package com.shinmanager.app.feature.files.domain

import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.concurrent.Executors
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkClonerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val manifest: ByteArray =
        javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()

    private lateinit var key: SigningKey
    private lateinit var apk: File
    private val dex = ByteArray(5000) { (it * 7).toByte() }
    private val arsc = ByteArray(3001) { (it % 13).toByte() }
    private val so = ByteArray(777) { (it % 5).toByte() }

    @Before
    fun setUp() {
        key = SelfSignedCertificate.generate("Tes Klon")
        apk = File(tmp.newFolder("src"), "asli.apk")
        writeApk(apk, manifest)
    }

    private fun writeApk(file: File, manifestBytes: ByteArray) {
        ZipOutputStream(FileOutputStream(file)).use { z ->
            fun stored(name: String, data: ByteArray) {
                val e = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong(); compressedSize = data.size.toLong()
                    crc = CRC32().also { it.update(data) }.value
                }
                z.putNextEntry(e); z.write(data); z.closeEntry()
            }
            fun deflated(name: String, data: ByteArray) {
                z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry()
            }
            deflated("AndroidManifest.xml", manifestBytes)
            deflated("classes.dex", dex)
            stored("resources.arsc", arsc)
            stored("lib/arm64-v8a/libx.so", so)
            deflated("assets/a.txt", "halo".toByteArray())
            deflated("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".toByteArray())
            deflated("META-INF/CERT.SF", "usang".toByteArray())
            deflated("META-INF/CERT.RSA", "usang".toByteArray())
            deflated("META-INF/services/x.Y", "tetap".toByteArray())
        }
    }

    private fun request(pkg: String = "com.klon.shin", label: String? = "Klon Shin", source: File = apk) =
        CloneRequest(source, tmp.newFolder(), pkg, label)

    @Test
    fun cloneProducesVerifiedApkSignedWithTheCloneKey() {
        val req = request()
        val result = ApkCloner.clone(req, key) as CloneResult.Ok

        assertEquals("com.klon.shin.apk", result.file.name)
        assertEquals("com.shinmanager.app", result.oldPackage)

        val verified = ApkVerifier.Builder(result.file).build().verify()
        assertTrue(verified.errors.toString(), verified.isVerified)
        assertTrue(verified.isVerifiedUsingV2Scheme)
        assertArrayEquals(key.certificate.encoded, verified.signerCertificates.single().encoded)
        assertEquals(emptyList<String>(), req.outDir.list()!!.filter { it.startsWith(".") })
    }

    @Test
    fun cloneChangesOnlyManifestAndDropsOldSignatures() {
        val result = ApkCloner.clone(request(), key) as CloneResult.Ok

        ZipFile(result.file).use { z ->
            val names = z.entries().toList().map { it.name }
            assertFalse(names.any { it == "META-INF/MANIFEST.MF" || it.endsWith(".SF") || it.endsWith(".RSA") })
            assertTrue("META-INF/services/x.Y" in names)
            assertArrayEquals(dex, z.getInputStream(z.getEntry("classes.dex")).readBytes())
            assertArrayEquals(arsc, z.getInputStream(z.getEntry("resources.arsc")).readBytes())
            assertArrayEquals(so, z.getInputStream(z.getEntry("lib/arm64-v8a/libx.so")).readBytes())

            val doc = AxmlDocument.parse(z.getInputStream(z.getEntry("AndroidManifest.xml")).readBytes())
            assertEquals("com.klon.shin", ManifestCloner.readPackage(doc))
        }
        assertEquals(ApkInfo("com.klon.shin", false), ApkCloner.inspect(result.file))
        assertEquals(ApkInfo("com.shinmanager.app", false), ApkCloner.inspect(apk))
    }

    @Test
    fun storedEntriesStayStoredAndAligned() {
        val result = ApkCloner.clone(request(), key) as CloneResult.Ok
        val bytes = result.file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        // EOCD -> central directory
        var eocd = bytes.size - 22
        while (buf.getInt(eocd) != 0x06054b50) eocd--
        val count = buf.getShort(eocd + 10).toInt()
        var p = buf.getInt(eocd + 16)
        val storedNames = mutableListOf<String>()
        repeat(count) {
            val method = buf.getShort(p + 10).toInt()
            val nameLen = buf.getShort(p + 28).toInt() and 0xFFFF
            val extraLen = buf.getShort(p + 30).toInt() and 0xFFFF
            val commentLen = buf.getShort(p + 32).toInt() and 0xFFFF
            val local = buf.getInt(p + 42)
            val name = String(bytes, p + 46, nameLen, Charsets.UTF_8)
            if (method == 0) {
                val lName = buf.getShort(local + 26).toInt() and 0xFFFF
                val lExtra = buf.getShort(local + 28).toInt() and 0xFFFF
                val dataOffset = local + 30 + lName + lExtra
                val align = if (name.endsWith(".so")) 16384 else 4
                assertEquals("$name tidak sejajar", 0, dataOffset % align)
                storedNames += name
            }
            p += 46 + nameLen + extraLen + commentLen
        }
        assertTrue(storedNames.containsAll(listOf("resources.arsc", "lib/arm64-v8a/libx.so")))
    }

    @Test
    fun invalidAndSamePackagesAreRejected() {
        assertEquals(CloneResult.Failed(CloneProblem.INVALID_PACKAGE), ApkCloner.clone(request("tanpa-titik"), key))
        assertEquals(CloneResult.Failed(CloneProblem.INVALID_PACKAGE), ApkCloner.clone(request("1com.x"), key))
        assertEquals(CloneResult.Failed(CloneProblem.SAME_PACKAGE), ApkCloner.clone(request("com.shinmanager.app"), key))
    }

    @Test
    fun nonApkAndMissingManifestAreReported() {
        val text = File(tmp.newFolder(), "x.apk").also { it.writeText("bukan zip") }
        assertEquals(CloneResult.Failed(CloneProblem.NOT_AN_APK), ApkCloner.clone(request(source = text), key))

        val empty = File(tmp.newFolder(), "kosong.apk")
        ZipOutputStream(FileOutputStream(empty)).use { z -> z.putNextEntry(ZipEntry("a.txt")); z.write(1); z.closeEntry() }
        assertEquals(CloneResult.Failed(CloneProblem.NO_MANIFEST), ApkCloner.clone(request(source = empty), key))
        assertNull(ApkCloner.inspect(empty))
    }

    @Test
    fun oversizedManifestIsRejectedBeforeParsing() {
        val oversized = File(tmp.newFolder(), "oversized.apk")
        ZipOutputStream(FileOutputStream(oversized)).use { z ->
            z.putNextEntry(ZipEntry("AndroidManifest.xml"))
            z.write(ByteArray(4 * 1024 * 1024 + 1))
            z.closeEntry()
        }

        assertNull(ApkCloner.inspect(oversized))
        assertEquals(
            CloneResult.Failed(CloneProblem.MANIFEST_TOO_LARGE, "AndroidManifest.xml melebihi batas 4 MiB"),
            ApkCloner.clone(request(source = oversized), key),
        )
    }

    @Test
    fun splitApksAreRefused() {
        val doc = AxmlDocument.parse(manifest)
        val root = (doc.nodes.first { it is AxmlNode.Start } as AxmlNode.Start).element
        root.attributes += AxmlAttribute(-1, doc.addString("split"), -1, AxmlDocument.TYPE_STRING, doc.addString("config.arm64"))
        val splitApk = File(tmp.newFolder(), "split.apk")
        writeApk(splitApk, doc.toBytes())

        assertEquals(CloneResult.Failed(CloneProblem.SPLIT_APK), ApkCloner.clone(request(source = splitApk), key))
        assertEquals(true, ApkCloner.inspect(splitApk)?.isSplit)
    }

    @Test
    fun existingOutputIsNeverOverwritten() {
        val req = request()
        File(req.outDir, "com.klon.shin.apk").writeText("sudah ada")

        val result = ApkCloner.clone(req, key) as CloneResult.Ok

        assertEquals("com.klon.shin (1).apk", result.file.name)
        assertEquals("sudah ada", File(req.outDir, "com.klon.shin.apk").readText())
    }

    @Test
    fun cloneUsesUniqueTemporaryFilesAndPreservesPredictableStaleFiles() {
        val req = request()
        val staleRepack = File(req.outDir, ".com.klon.shin.apk.repack").apply { writeText("stale repack") }
        val staleSigned = File(req.outDir, ".com.klon.shin.apk.shinpart").apply { writeText("stale signed") }

        val result = ApkCloner.clone(req, key)

        assertTrue(result is CloneResult.Ok)
        assertEquals("stale repack", staleRepack.readText())
        assertEquals("stale signed", staleSigned.readText())
        assertEquals(
            setOf(staleRepack.name, staleSigned.name),
            req.outDir.list()!!.filter { it.startsWith(".") }.toSet(),
        )
    }

    @Test
    fun sourceApkIsNotModified() {
        val before = apk.readBytes()
        ApkCloner.clone(request(), key)
        assertArrayEquals(before, apk.readBytes())
    }

    @Test
    fun signingKeyIsReusedAcrossRuns() {
        val dir = tmp.newFolder()
        val first = CloneKeyStore(dir).loadOrCreate()
        val second = CloneKeyStore(dir).loadOrCreate()
        assertArrayEquals(first.certificate.encoded, second.certificate.encoded)
        assertNotNull(second.privateKey)
        first.certificate.verify(first.certificate.publicKey)
    }

    @Test
    fun cloneSigningKeyIsStoredAsOneBundleAndReused() {
        val dir = tmp.newFolder()
        val first = CloneKeyStore(dir).loadOrCreate()

        assertTrue(File(dir, "clone-signing.bundle").isFile)
        assertFalse(File(dir, "clone-signing.pk8").exists())
        assertFalse(File(dir, "clone-signing.crt").exists())

        val second = CloneKeyStore(dir).loadOrCreate()
        assertArrayEquals(first.certificate.encoded, second.certificate.encoded)
    }

    @Test
    fun legacySigningPairIsMigratedWithoutChangingIdentity() {
        val dir = tmp.newFolder()
        val legacy = SelfSignedCertificate.generate("Legacy clone")
        File(dir, "clone-signing.pk8").writeBytes(legacy.privateKey.encoded)
        File(dir, "clone-signing.crt").writeBytes(legacy.certificate.encoded)

        val migrated = CloneKeyStore(dir).loadOrCreate()

        assertArrayEquals(legacy.certificate.encoded, migrated.certificate.encoded)
        assertTrue(File(dir, "clone-signing.bundle").isFile)
        assertFalse(File(dir, "clone-signing.pk8").exists())
        assertFalse(File(dir, "clone-signing.crt").exists())
    }

    @Test
    fun mismatchedLegacySigningPairIsRejectedAndPreserved() {
        val dir = tmp.newFolder()
        val first = SelfSignedCertificate.generate("Legacy one")
        val second = SelfSignedCertificate.generate("Legacy two")
        val keyFile = File(dir, "clone-signing.pk8").apply { writeBytes(first.privateKey.encoded) }
        val certFile = File(dir, "clone-signing.crt").apply { writeBytes(second.certificate.encoded) }

        val result = runCatching { CloneKeyStore(dir).loadOrCreate() }

        assertTrue(result.isFailure)
        assertTrue(keyFile.isFile)
        assertTrue(certFile.isFile)
        assertFalse(File(dir, "clone-signing.bundle").exists())
    }

    @Test
    fun corruptBundleIsNotSilentlyReplaced() {
        val dir = tmp.newFolder()
        val bundle = File(dir, "clone-signing.bundle").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val result = runCatching { CloneKeyStore(dir).loadOrCreate() }

        assertTrue(result.isFailure)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), bundle.readBytes())
    }

    @Test
    fun concurrentFirstLoadsShareOneSigningIdentity() {
        val dir = tmp.newFolder()
        val pool = Executors.newFixedThreadPool(6)
        try {
            val results = (1..6).map {
                pool.submit<ByteArray> { CloneKeyStore(dir).loadOrCreate().certificate.encoded }
            }.map { it.get() }

            results.drop(1).forEach { assertArrayEquals(results.first(), it) }
        } finally {
            pool.shutdownNow()
        }
    }
}
