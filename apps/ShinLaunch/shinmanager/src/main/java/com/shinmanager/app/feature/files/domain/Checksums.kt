package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32

enum class ChecksumAlgorithm(val label: String) {
    MD5("MD5"),
    SHA1("SHA-1"),
    SHA256("SHA-256"),
    SHA512("SHA-512"),
    CRC32("CRC32"),
}

/**
 * Hash/checksum satu kali baca (streaming, tanpa memuat file ke RAM).
 * Mengembalikan null bila dibatalkan lewat [shouldContinue] atau file tidak bisa dibaca.
 * Catatan: hash yang cocok bukan bukti autentisitas tanpa referensi tepercaya.
 */
object Checksums {
    private const val BUFFER_SIZE = 64 * 1024

    fun compute(file: File, shouldContinue: () -> Boolean = { true }): Map<ChecksumAlgorithm, String>? {
        val digests = linkedMapOf(
            ChecksumAlgorithm.MD5 to MessageDigest.getInstance("MD5"),
            ChecksumAlgorithm.SHA1 to MessageDigest.getInstance("SHA-1"),
            ChecksumAlgorithm.SHA256 to MessageDigest.getInstance("SHA-256"),
            ChecksumAlgorithm.SHA512 to MessageDigest.getInstance("SHA-512"),
        )
        val crc = CRC32()
        val buffer = ByteArray(BUFFER_SIZE)
        try {
            file.inputStream().use { input ->
                while (true) {
                    if (!shouldContinue()) return null
                    val read = input.read(buffer)
                    if (read < 0) break
                    digests.values.forEach { it.update(buffer, 0, read) }
                    crc.update(buffer, 0, read)
                }
            }
        } catch (e: IOException) {
            return null
        }
        val result = LinkedHashMap<ChecksumAlgorithm, String>()
        digests.forEach { (algorithm, digest) -> result[algorithm] = hex(digest.digest()) }
        result[ChecksumAlgorithm.CRC32] = "%08x".format(crc.value)
        return result
    }

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

data class FolderStats(val totalBytes: Long, val files: Int, val folders: Int)

/** Ukuran rekursif folder tanpa mengikuti symlink. Null bila dibatalkan. */
object FolderStatsCalculator {
    fun compute(dir: File, shouldContinue: () -> Boolean = { true }): FolderStats? {
        // Do not let a symlink supplied as the root bypass the no-follow traversal policy.
        if (Files.isSymbolicLink(dir.toPath()) || !dir.isDirectory) return null
        var bytes = 0L
        var files = 0
        var folders = 0
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty()) {
            if (!shouldContinue()) return null
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                when {
                    Files.isSymbolicLink(child.toPath()) -> files++
                    child.isDirectory -> {
                        folders++
                        stack.addLast(child)
                    }
                    else -> {
                        files++
                        val size = child.length().coerceAtLeast(0L)
                        bytes = if (Long.MAX_VALUE - bytes < size) Long.MAX_VALUE else bytes + size
                    }
                }
            }
        }
        return FolderStats(bytes, files, folders)
    }
}

object SelectionLogic {
    fun selectAll(entries: List<FileEntry>): Set<String> = entries.mapTo(HashSet()) { it.path }

    fun invert(entries: List<FileEntry>, selected: Set<String>): Set<String> =
        entries.map { it.path }.filterTo(HashSet()) { it !in selected }
}
