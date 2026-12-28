package com.shinmanager.app.feature.files.domain

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec

class SigningKey(val privateKey: PrivateKey, val certificate: X509Certificate)

/** Sertifikat X.509 bertanda tangan sendiri (RSA 2048, SHA-256) dibangun dengan DER manual; tanpa dependensi tambahan. */
object SelfSignedCertificate {
    private val SHA256_WITH_RSA_OID = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
    private val COMMON_NAME_OID = byteArrayOf(0x55, 0x04, 0x03)

    fun generate(commonName: String): SigningKey {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        return SigningKey(pair.private, build(commonName, pair))
    }

    fun build(commonName: String, pair: KeyPair, nowMillis: Long = System.currentTimeMillis()): X509Certificate {
        val algorithm = der(0x30, der(0x06, SHA256_WITH_RSA_OID), der(0x05, ByteArray(0)))
        val name = der(0x30, der(0x31, der(0x30, der(0x06, COMMON_NAME_OID), der(0x0C, commonName.toByteArray(Charsets.UTF_8)))))
        val serial = ByteArray(16).also { SecureRandom().nextBytes(it) }.also { it[0] = (it[0].toInt() and 0x7F or 0x01).toByte() }
        val notBefore = utcTime(nowMillis - 24L * 3600 * 1000)
        val tbs = der(
            0x30,
            der(0xA0, der(0x02, byteArrayOf(2))), // versi v3
            der(0x02, serial),
            algorithm,
            name,
            der(0x30, der(0x17, notBefore), der(0x17, "491231235959Z".toByteArray())),
            name,
            pair.public.encoded,
        )
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(pair.private)
        signer.update(tbs)
        val signature = signer.sign()
        val certBytes = der(0x30, tbs, algorithm, der(0x03, byteArrayOf(0) + signature))
        return CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
    }

    private fun utcTime(millis: Long): ByteArray {
        val format = java.text.SimpleDateFormat("yyMMddHHmmss'Z'", java.util.Locale.US)
        format.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return format.format(java.util.Date(millis)).toByteArray()
    }

    private fun der(tag: Int, vararg parts: ByteArray): ByteArray {
        val content = ByteArrayOutputStream()
        parts.forEach { content.write(it) }
        val body = content.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(tag)
        when {
            body.size < 0x80 -> out.write(body.size)
            body.size < 0x100 -> { out.write(0x81); out.write(body.size) }
            body.size < 0x10000 -> { out.write(0x82); out.write(body.size shr 8); out.write(body.size and 0xFF) }
            else -> throw IllegalArgumentException("DER terlalu besar")
        }
        out.write(body)
        return out.toByteArray()
    }
}

/**
 * Identitas signing klon disimpan sebagai satu bundle privat. Publikasi memakai file sementara pada direktori
 * yang sama dan atomic move; lock JVM + file lock mencegah dua proses membuat identitas berbeda.
 *
 * Format lama dua file dimigrasikan hanya setelah pasangan kunci diverifikasi. Data rusak selalu gagal tertutup:
 * identitas signing tidak pernah dibuat ulang diam-diam karena itu akan memutus kemampuan update APK klon lama.
 */
class CloneKeyStore(private val dir: File) {
    private val bundleFile get() = File(dir, BUNDLE_NAME)
    private val legacyKeyFile get() = File(dir, LEGACY_KEY_NAME)
    private val legacyCertFile get() = File(dir, LEGACY_CERT_NAME)
    private val lockFile get() = File(dir, LOCK_NAME)

    fun hasStoredKey(): Boolean =
        bundleFile.isFile || (legacyKeyFile.isFile && legacyCertFile.isFile)

    @Throws(IOException::class)
    fun loadOrCreate(): SigningKey = synchronized(processLock) {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Tidak dapat membuat direktori kunci klon")
        }
        java.nio.channels.FileChannel.open(
            lockFile.toPath(),
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
        ).use { channel ->
            channel.lock().use {
                when {
                    bundleFile.exists() -> readBundle()
                    legacyKeyFile.exists() || legacyCertFile.exists() -> migrateLegacy()
                    else -> SelfSignedCertificate.generate("ShinManager Clone").also(::writeBundle)
                }
            }
        }
    }

    private fun migrateLegacy(): SigningKey {
        if (!legacyKeyFile.isFile || !legacyCertFile.isFile) {
            throw IOException("Pasangan kunci signing lama tidak lengkap; data dipertahankan")
        }
        val key = decodeKey(legacyKeyFile.readBytes())
        val cert = decodeCertificate(legacyCertFile.readBytes())
        val signingKey = SigningKey(key, cert)
        validate(signingKey)
        writeBundle(signingKey)
        // Bundle telah dipublikasikan. Penghapusan legacy hanya pembersihan; kegagalan tidak membatalkan migrasi.
        legacyKeyFile.delete()
        legacyCertFile.delete()
        return signingKey
    }

    private fun readBundle(): SigningKey {
        try {
            DataInputStream(BufferedInputStream(bundleFile.inputStream())).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                    throw IOException("Format bundle kunci signing tidak dikenal")
                }
                val keyLength = input.readInt()
                if (keyLength !in 1..MAX_COMPONENT_BYTES) throw IOException("Ukuran private key tidak valid")
                val keyBytes = ByteArray(keyLength)
                input.readFully(keyBytes)
                val certLength = input.readInt()
                if (certLength !in 1..MAX_COMPONENT_BYTES) throw IOException("Ukuran sertifikat tidak valid")
                val certBytes = ByteArray(certLength)
                input.readFully(certBytes)
                if (input.read() != -1) throw IOException("Data tambahan pada bundle kunci signing")
                return SigningKey(decodeKey(keyBytes), decodeCertificate(certBytes)).also(::validate)
            }
        } catch (error: GeneralSecurityException) {
            throw IOException("Bundle kunci signing rusak atau tidak valid", error)
        } catch (error: IllegalArgumentException) {
            throw IOException("Bundle kunci signing rusak atau tidak valid", error)
        }
    }

    private fun writeBundle(key: SigningKey) {
        validate(key)
        val temp = Files.createTempFile(dir.toPath(), ".clone-signing-", ".tmp").toFile()
        try {
            FileOutputStream(temp).use { file ->
                DataOutputStream(BufferedOutputStream(file)).use { output ->
                    output.writeInt(MAGIC)
                    output.writeInt(VERSION)
                    val privateBytes = key.privateKey.encoded
                    val certBytes = key.certificate.encoded
                    output.writeInt(privateBytes.size)
                    output.write(privateBytes)
                    output.writeInt(certBytes.size)
                    output.write(certBytes)
                    output.flush()
                    file.fd.sync()
                }
            }
            try {
                Files.move(temp.toPath(), bundleFile.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), bundleFile.toPath())
            }
        } finally {
            Files.deleteIfExists(temp.toPath())
        }
    }

    private fun decodeKey(bytes: ByteArray): PrivateKey =
        KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes))

    private fun decodeCertificate(bytes: ByteArray): X509Certificate =
        CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate

    private fun validate(key: SigningKey) {
        try {
            if (!key.privateKey.algorithm.equals("RSA", ignoreCase = true) ||
                !key.certificate.publicKey.algorithm.equals("RSA", ignoreCase = true)
            ) {
                throw IOException("Algoritma kunci signing bukan RSA")
            }
            key.certificate.verify(key.certificate.publicKey)
            val challenge = "ShinManager clone signing key validation".toByteArray(Charsets.UTF_8)
            val signer = Signature.getInstance("SHA256withRSA")
            signer.initSign(key.privateKey)
            signer.update(challenge)
            val signature = signer.sign()
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(key.certificate.publicKey)
            verifier.update(challenge)
            if (!verifier.verify(signature)) throw IOException("Private key tidak cocok dengan sertifikat")
        } catch (error: GeneralSecurityException) {
            throw IOException("Pasangan kunci signing tidak valid", error)
        }
    }

    private companion object {
        const val BUNDLE_NAME = "clone-signing.bundle"
        const val LEGACY_KEY_NAME = "clone-signing.pk8"
        const val LEGACY_CERT_NAME = "clone-signing.crt"
        const val LOCK_NAME = ".clone-signing.lock"
        const val MAGIC = 0x53484B53
        const val VERSION = 1
        const val MAX_COMPONENT_BYTES = 64 * 1024
        val processLock = Any()
    }
}
