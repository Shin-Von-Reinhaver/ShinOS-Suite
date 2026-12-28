package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class TextEncoding(val label: String) {
    UTF8("UTF-8"),
    UTF8_BOM("UTF-8 (BOM)"),
    UTF16LE("UTF-16 LE"),
    UTF16BE("UTF-16 BE"),
    LATIN1("ISO-8859-1"),
}

enum class LineEnding(val label: String, val sequence: String) {
    LF("LF", "\n"),
    CRLF("CRLF", "\r\n"),
    CR("CR", "\r"),
}

/** [text] selalu memakai "\n"; akhir baris asli disimpan di [lineEnding] dan dikembalikan saat menyimpan. */
data class TextDocument(
    val text: String,
    val encoding: TextEncoding,
    val lineEnding: LineEnding,
    val loadedModified: Long,
    val loadedSize: Long,
)

enum class TextProblem { TOO_LARGE, BINARY, UNREADABLE, NOT_FOUND }

sealed interface TextLoad {
    data class Ok(val doc: TextDocument) : TextLoad
    data class Failed(val problem: TextProblem, val sizeBytes: Long = 0) : TextLoad
}

enum class SaveProblem { CONFLICT, READ_ONLY, UNMAPPABLE, IO_ERROR }

sealed interface SaveResult {
    data class Ok(val doc: TextDocument) : SaveResult
    data class Failed(val problem: SaveProblem) : SaveResult
}

/**
 * Membaca/menulis file teks tanpa merusak aslinya:
 * - encoding terdeteksi (BOM, UTF-8 ketat, fallback ISO-8859-1) dan dipertahankan saat menyimpan;
 * - akhir baris (LF/CRLF/CR) dipertahankan;
 * - file biner dan file di atas batas ukuran ditolak, bukan dibuka setengah rusak;
 * - penyimpanan lewat berkas sementara lalu rename, jadi tidak pernah ada file setengah tertulis;
 * - bila file berubah di disk sejak dibuka, penyimpanan ditolak kecuali dipaksa.
 */
object TextFiles {
    const val DEFAULT_MAX_BYTES: Long = 1L * 1024 * 1024
    private const val SNIFF_BYTES = 8192

    fun load(file: File, maxBytes: Long = DEFAULT_MAX_BYTES): TextLoad {
        if (!file.isFile) return TextLoad.Failed(TextProblem.NOT_FOUND)
        val size = file.length()
        if (size > maxBytes) return TextLoad.Failed(TextProblem.TOO_LARGE, size)
        val modified = file.lastModified()
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            return TextLoad.Failed(TextProblem.UNREADABLE)
        }
        val detected = detect(bytes) ?: return TextLoad.Failed(TextProblem.BINARY, size)
        val (encoding, bomLength) = detected
        val raw = String(bytes, bomLength, bytes.size - bomLength, charsetOf(encoding))
        return TextLoad.Ok(
            TextDocument(
                text = normalize(raw),
                encoding = encoding,
                lineEnding = detectLineEnding(raw),
                loadedModified = modified,
                loadedSize = bytes.size.toLong(),
            ),
        )
    }

    fun save(
        file: File,
        text: String,
        encoding: TextEncoding,
        lineEnding: LineEnding,
        expectedModified: Long,
        expectedSize: Long,
        force: Boolean = false,
    ): SaveResult {
        if (file.exists()) {
            if (!file.canWrite()) return SaveResult.Failed(SaveProblem.READ_ONLY)
            if (!force && (file.lastModified() != expectedModified || file.length() != expectedSize)) {
                return SaveResult.Failed(SaveProblem.CONFLICT)
            }
        }
        val normalized = normalize(text)
        val bytes = encode(normalized.replace("\n", lineEnding.sequence), encoding)
            ?: return SaveResult.Failed(SaveProblem.UNMAPPABLE)
        val parent = file.parentFile ?: return SaveResult.Failed(SaveProblem.IO_ERROR)
        val tmp = try {
            Files.createTempFile(
                parent.toPath(),
                ".${file.name.take(32)}.",
                ".shinpart",
            ).toFile()
        } catch (e: IOException) {
            return SaveResult.Failed(SaveProblem.IO_ERROR)
        }
        try {
            FileOutputStream(tmp).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (e: IOException) {
            return SaveResult.Failed(SaveProblem.IO_ERROR)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        return SaveResult.Ok(
            TextDocument(normalized, encoding, lineEnding, file.lastModified(), file.length()),
        )
    }

    // ---- internal ----

    private fun detect(bytes: ByteArray): Pair<TextEncoding, Int>? {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return TextEncoding.UTF8_BOM to 3
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return TextEncoding.UTF16LE to 2
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return TextEncoding.UTF16BE to 2
        val sniff = minOf(bytes.size, SNIFF_BYTES)
        var control = 0
        for (i in 0 until sniff) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return null
            if (b < 0x09 || (b in 0x0E..0x1F)) control++
        }
        if (sniff > 0 && control * 10 > sniff) return null
        return (if (isStrictUtf8(bytes)) TextEncoding.UTF8 else TextEncoding.LATIN1) to 0
    }

    private fun isStrictUtf8(bytes: ByteArray): Boolean = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
        true
    } catch (e: CharacterCodingException) {
        false
    }

    private fun charsetOf(encoding: TextEncoding): Charset = when (encoding) {
        TextEncoding.UTF8, TextEncoding.UTF8_BOM -> Charsets.UTF_8
        TextEncoding.UTF16LE -> Charsets.UTF_16LE
        TextEncoding.UTF16BE -> Charsets.UTF_16BE
        TextEncoding.LATIN1 -> Charsets.ISO_8859_1
    }

    private fun encode(text: String, encoding: TextEncoding): ByteArray? = when (encoding) {
        TextEncoding.UTF8 -> text.toByteArray(Charsets.UTF_8)
        TextEncoding.UTF8_BOM -> byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)
        TextEncoding.UTF16LE -> byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        TextEncoding.UTF16BE -> byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
        TextEncoding.LATIN1 ->
            if (Charsets.ISO_8859_1.newEncoder().canEncode(text)) text.toByteArray(Charsets.ISO_8859_1) else null
    }

    private fun normalize(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n')

    private fun detectLineEnding(raw: String): LineEnding {
        var crlf = 0
        var lf = 0
        var cr = 0
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\r') {
                if (i + 1 < raw.length && raw[i + 1] == '\n') {
                    crlf++
                    i++
                } else {
                    cr++
                }
            } else if (c == '\n') {
                lf++
            }
            i++
        }
        return when {
            crlf > 0 && crlf >= lf && crlf >= cr -> LineEnding.CRLF
            cr > lf && cr > crlf -> LineEnding.CR
            else -> LineEnding.LF
        }
    }
}
