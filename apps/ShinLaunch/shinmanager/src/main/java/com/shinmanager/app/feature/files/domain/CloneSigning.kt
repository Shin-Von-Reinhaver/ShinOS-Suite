package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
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
 * Kunci penanda tangan klon: dibuat sekali lalu dipakai ulang (jadi klon bisa diperbarui). Disimpan di folder
 * privat aplikasi; tidak pernah keluar dari perangkat. Kunci ini TIDAK sama dengan kunci rilis ShinManager.
 */
class CloneKeyStore(private val dir: File) {
    private val keyFile get() = File(dir, "clone-signing.pk8")
    private val certFile get() = File(dir, "clone-signing.crt")

    fun loadOrCreate(): SigningKey {
        load()?.let { return it }
        val created = SelfSignedCertificate.generate("ShinManager Clone")
        dir.mkdirs()
        // Tulis sertifikat dulu, kunci terakhir: pasangan hanya dianggap ada bila keduanya lengkap.
        certFile.writeBytes(created.certificate.encoded)
        keyFile.writeBytes(created.privateKey.encoded)
        return created
    }

    private fun load(): SigningKey? {
        if (!keyFile.isFile || !certFile.isFile) return null
        return try {
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate
            SigningKey(key, cert)
        } catch (e: java.security.GeneralSecurityException) {
            null
        } catch (e: IOException) {
            null
        }
    }
}
