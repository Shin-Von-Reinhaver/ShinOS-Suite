package com.shinmanager.app.feature.files

import android.net.Uri
import java.security.MessageDigest

/** Hashes a SAF document as a stream. Files larger than the default 32 MiB are skipped. */
fun SafStorageRepository.sha256(
    uri: Uri,
    maxBytes: Long = 32L * 1024 * 1024,
): SafResult<String> {
    if (maxBytes < 1) return SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        openInput(uri).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                total += count
                if (total > maxBytes) return SafResult.Failure(SafFailure.UNSUPPORTED_OPERATION)
                digest.update(buffer, 0, count)
            }
        }
        SafResult.Success(digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) })
    } catch (error: SecurityException) {
        SafResult.Failure(SafFailure.ACCESS_REVOKED, error)
    } catch (error: Exception) {
        SafResult.Failure(SafFailure.IO_ERROR, error)
    }
}

internal fun sha256Hex(content: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it.toInt() and 0xff) }
