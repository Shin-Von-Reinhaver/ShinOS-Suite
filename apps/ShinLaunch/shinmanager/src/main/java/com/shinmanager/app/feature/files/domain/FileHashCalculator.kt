package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.MessageDigest

data class FileHashes(
    val md5: String,
    val sha1: String,
    val sha256: String,
    val sha512: String,
)

enum class FileHashProblem { INVALID_FILE, IO_ERROR, FILE_CHANGED, CANCELLED }

sealed interface FileHashResult {
    data class Ok(val hashes: FileHashes, val bytesRead: Long) : FileHashResult
    data class Failed(val problem: FileHashProblem) : FileHashResult
}

/** Streams multiple standard digests in one pass and detects source changes during calculation. */
object FileHashCalculator {
    private const val BUFFER_SIZE = 128 * 1024

    fun calculate(file: File, shouldContinue: () -> Boolean = { true }): FileHashResult {
        if (!file.isFile || Files.isSymbolicLink(file.toPath())) {
            return FileHashResult.Failed(FileHashProblem.INVALID_FILE)
        }
        val originalLength = file.length()
        val originalModified = file.lastModified()
        var total = 0L
        return try {
            val digests = listOf("MD5", "SHA-1", "SHA-256", "SHA-512")
                .associateWith { algorithm -> MessageDigest.getInstance(algorithm) }
            FileInputStream(file).buffered(BUFFER_SIZE).use { input ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    if (!shouldContinue()) return FileHashResult.Failed(FileHashProblem.CANCELLED)
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    digests.values.forEach { it.update(buffer, 0, count) }
                }
            }
            if (file.length() != originalLength || file.lastModified() != originalModified) {
                return FileHashResult.Failed(FileHashProblem.FILE_CHANGED)
            }
            fun digest(name: String) = digests.getValue(name).digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            FileHashResult.Ok(
                FileHashes(
                    md5 = digest("MD5"),
                    sha1 = digest("SHA-1"),
                    sha256 = digest("SHA-256"),
                    sha512 = digest("SHA-512"),
                ),
                total,
            )
        } catch (_: IOException) {
            FileHashResult.Failed(FileHashProblem.IO_ERROR)
        } catch (_: GeneralSecurityException) {
            FileHashResult.Failed(FileHashProblem.IO_ERROR)
        } catch (_: SecurityException) {
            FileHashResult.Failed(FileHashProblem.IO_ERROR)
        }
    }
}
