package com.shinmanager.app.feature.files.domain

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Menulis ulang APK dengan manifest baru: tanda tangan lama (META-INF) dibuang, entri STORED dipertahankan
 * dan disejajarkan (4 byte; 16 KB untuk .so) seperti zipalign, supaya resources.arsc dan library native
 * tetap bisa dipakai langsung oleh Android. Isi lain (dex, resource, aset) disalin apa adanya.
 */
object ApkRepack {
    private const val FIXED_TIME = 315532800000L // 1980-01-01, dalam rentang DOS sehingga tidak ada extra field waktu
    private const val SO_ALIGNMENT = 16 * 1024
    private const val DEFAULT_ALIGNMENT = 4

    fun isOldSignature(name: String): Boolean {
        if (name == "stamp-cert-sha256") return true
        if (!name.startsWith("META-INF/")) return false
        val rest = name.removePrefix("META-INF/")
        if (rest.contains('/')) return false
        val upper = rest.uppercase()
        return upper == "MANIFEST.MF" || upper.endsWith(".SF") || upper.endsWith(".RSA") ||
            upper.endsWith(".DSA") || upper.endsWith(".EC")
    }

    fun repack(source: File, manifestBytes: ByteArray, out: File) {
        try {
            ZipFile(source).use { zip ->
                val counting = CountingOutputStream(BufferedOutputStream(FileOutputStream(out)))
                ZipOutputStream(counting).use { zos ->
                    val budget = ApkRepackBudget()
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        budget.enterEntry()
                        val name = entry.name
                        if (isOldSignature(name)) continue
                        val replacement = if (name == "AndroidManifest.xml") manifestBytes else null
                        writeEntry(zip, entry, replacement, zos, counting, budget)
                    }
                }
            }
        } catch (error: Exception) {
            out.delete()
            throw error
        }
    }

    // ---- internal ----

    private fun writeEntry(
        zip: ZipFile,
        entry: ZipEntry,
        replacement: ByteArray?,
        zos: ZipOutputStream,
        counting: CountingOutputStream,
        budget: ApkRepackBudget,
    ) {
        val ze = ZipEntry(entry.name)
        ze.time = FIXED_TIME
        if (entry.isDirectory) {
            zos.putNextEntry(ze)
            zos.closeEntry()
            return
        }
        val stored = replacement == null && entry.method == ZipEntry.STORED
        if (stored) {
            ze.method = ZipEntry.STORED
            ze.size = entry.size
            ze.compressedSize = entry.size
            ze.crc = entry.crc
            val align = if (entry.name.endsWith(".so")) SO_ALIGNMENT else DEFAULT_ALIGNMENT
            val dataOffset = counting.count + 30 + entry.name.toByteArray(Charsets.UTF_8).size
            val pad = paddingFor(dataOffset, align)
            if (pad > 0) ze.extra = alignmentExtra(pad)
        } else {
            ze.method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(ze)
        val copied = if (replacement != null) {
            budget.addBytes(replacement.size.toLong())
            zos.write(replacement)
            EntryDigest(replacement.size.toLong(), crc(replacement))
        } else {
            zip.getInputStream(entry).use { input -> copyBounded(input, zos, budget) }
        }
        if (copied.bytes != entry.size && replacement == null) {
            throw IOException("ZIP entry size mismatch: ${entry.name}")
        }
        if (replacement == null && copied.crc != entry.crc) {
            throw IOException("ZIP entry CRC mismatch: ${entry.name}")
        }
        zos.closeEntry()
    }

    private data class EntryDigest(val bytes: Long, val crc: Long)

    private fun copyBounded(input: InputStream, output: OutputStream, budget: ApkRepackBudget): EntryDigest {
        val checksum = CRC32()
        var copied = 0L
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            budget.addBytes(count.toLong())
            checksum.update(buffer, 0, count)
            output.write(buffer, 0, count)
            copied += count.toLong()
        }
        return EntryDigest(copied, checksum.value)
    }

    /** Padding agar offset data kelipatan [align]; extra field minimal 4 byte (id + panjang), jadi 1..3 dinaikkan. */
    fun paddingFor(offset: Long, align: Int): Int {
        var pad = ((align - (offset % align)) % align).toInt()
        if (pad in 1..3) pad += align
        return pad
    }

    private fun alignmentExtra(pad: Int): ByteArray {
        val extra = ByteArray(pad)
        extra[0] = 0x35
        extra[1] = 0xD9.toByte() // id 0xD935 (dipakai zipalign)
        val dataLen = pad - 4
        extra[2] = (dataLen and 0xFF).toByte()
        extra[3] = ((dataLen shr 8) and 0xFF).toByte()
        return extra
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

    /** Dipakai pengujian: CRC32 sebuah array. */
    fun crc(bytes: ByteArray): Long = CRC32().also { it.update(bytes) }.value
}

/** Limits work and expanded data while rewriting untrusted APK ZIP entries. */
internal class ApkRepackBudget(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
        require(maxBytes >= 0L) { "maxBytes must not be negative" }
    }

    var entries: Int = 0
        private set
    var bytes: Long = 0
        private set

    fun enterEntry() {
        if (entries >= maxEntries) throw IOException("APK contains more than $maxEntries ZIP entries")
        entries++
    }

    fun addBytes(count: Long) {
        if (count < 0 || count > maxBytes - bytes) {
            throw IOException("APK expanded data exceeds $maxBytes bytes")
        }
        bytes += count
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 100_000
        const val DEFAULT_MAX_BYTES = 4_294_967_295L
    }
}
