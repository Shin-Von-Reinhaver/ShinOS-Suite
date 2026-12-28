package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.CopyOption
import java.nio.file.Files
import java.nio.file.StandardCopyOption

enum class HexEditProblem { INVALID_HEX, OUT_OF_BOUNDS, IO_ERROR, CONFLICT }

sealed interface HexEditResult {
    data class Ok(val bytesWritten: Int) : HexEditResult
    data class Failed(val problem: HexEditProblem) : HexEditResult
}

/** Atomic in-place binary patcher. It never changes file length or follows a symlink. */
object HexEditor {
    private const val MAX_PATCH_BYTES = 4096

    fun patch(file: File, offset: Long, hex: String): HexEditResult {
        val bytes = parseHex(hex) ?: return HexEditResult.Failed(HexEditProblem.INVALID_HEX)
        if (offset < 0 || bytes.isEmpty()) return HexEditResult.Failed(HexEditProblem.INVALID_HEX)
        if (!file.isFile || Files.isSymbolicLink(file.toPath())) {
            return HexEditResult.Failed(HexEditProblem.IO_ERROR)
        }
        val originalLength = file.length()
        val originalModified = file.lastModified()
        if (offset > originalLength || bytes.size.toLong() > originalLength - offset) {
            return HexEditResult.Failed(HexEditProblem.OUT_OF_BOUNDS)
        }
        val parent = file.parentFile ?: return HexEditResult.Failed(HexEditProblem.IO_ERROR)
        var temporary: File? = null
        return try {
            temporary = Files.createTempFile(parent.toPath(), ".${file.name.take(32)}.", ".shinpart").toFile()
            Files.copy(file.toPath(), temporary.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
            RandomAccessFile(temporary, "rw").use { raf ->
                raf.seek(offset)
                raf.write(bytes)
                raf.fd.sync()
            }
            if (file.length() != originalLength || file.lastModified() != originalModified ||
                Files.isSymbolicLink(file.toPath())
            ) {
                return HexEditResult.Failed(HexEditProblem.CONFLICT)
            }
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            temporary = null
            HexEditResult.Ok(bytes.size)
        } catch (_: IOException) {
            HexEditResult.Failed(HexEditProblem.IO_ERROR)
        } catch (_: SecurityException) {
            HexEditResult.Failed(HexEditProblem.IO_ERROR)
        } finally {
            temporary?.delete()
        }
    }

    private fun parseHex(input: String): ByteArray? {
        val normalized = input.filterNot(Char::isWhitespace)
        if (normalized.isEmpty() || normalized.length % 2 != 0 || normalized.length / 2 > MAX_PATCH_BYTES) return null
        if (normalized.any { it.digitToIntOrNull(16) == null }) return null
        return ByteArray(normalized.length / 2) { index ->
            normalized.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
