package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Jenis file untuk menentukan urutan pilihan "Buka". Berdasarkan ekstensi saja; tidak ada yang dieksekusi. */
enum class FileKind {
    TEXT,
    IMAGE,
    ARCHIVE,
    PDF,
    AUDIO,
    VIDEO,
    DATABASE,
    DEX,
    OTHER,
    ;

    companion object {
        private val text = setOf(
            "txt", "md", "log", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "kts", "java", "py", "sh",
            "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "csv", "tsv", "gradle", "sql", "c", "h",
            "cpp", "hpp", "rs", "go", "php", "rb", "swift", "tex", "srt", "gitignore", "env",
        )
        private val image = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif")
        private val audio = setOf("mp3", "wav", "ogg", "flac", "m4a", "aac", "opus", "amr")
        private val video = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "ts", "m4v")
        private val database = setOf("db", "sqlite", "sqlite3", "db3")
        private val archive = setOf("zip", "jar", "apk", "7z", "rar", "tar", "gz")

        fun of(fileName: String): FileKind {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                in text -> TEXT
                in image -> IMAGE
                in archive -> ARCHIVE
                in audio -> AUDIO
                in video -> VIDEO
                in database -> DATABASE
                "dex" -> DEX
                "pdf" -> PDF
                else -> OTHER
            }
        }
    }
}

/** Dump hex gaya klasik: offset, 16 byte hex (dua kelompok 8), kolom ASCII. */
object HexDump {
    const val PAGE_BYTES = 4096
    private const val LINE_BYTES = 16
    private const val HEX_WIDTH = 48

    fun format(bytes: ByteArray, length: Int, startOffset: Long): List<String> {
        val lines = ArrayList<String>()
        var pos = 0
        while (pos < length) {
            val n = minOf(LINE_BYTES, length - pos)
            val hex = StringBuilder()
            val ascii = StringBuilder()
            for (i in 0 until n) {
                if (i == 8) hex.append(' ')
                if (i > 0) hex.append(' ')
                val b = bytes[pos + i].toInt() and 0xFF
                hex.append("%02x".format(b))
                ascii.append(if (b in 0x20..0x7E) b.toChar() else '.')
            }
            lines += "%08x  %s  |%s|".format(startOffset + pos, hex.toString().padEnd(HEX_WIDTH), ascii)
            pos += n
        }
        return lines
    }

    /** Membaca satu halaman tanpa memuat seluruh file. Null bila gagal. */
    fun readPage(file: File, offset: Long, length: Int = PAGE_BYTES): Pair<ByteArray, Int>? {
        if (offset < 0 || length !in 1..PAGE_BYTES) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(offset)
                val buffer = ByteArray(length)
                var total = 0
                while (total < length) {
                    val n = raf.read(buffer, total, length - total)
                    if (n < 0) break
                    total += n
                }
                buffer to total
            }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }
}

object ImageSampling {
    /** Faktor inSampleSize (pangkat 2) terkecil agar jumlah piksel hasil tidak melebihi [maxPixels]. */
    fun sampleSize(width: Int, height: Int, maxPixels: Int): Int {
        if (width <= 0 || height <= 0 || maxPixels <= 0) return 1
        var sample = 1
        while ((width / sample).toLong() * (height / sample).toLong() > maxPixels) sample *= 2
        return sample
    }
}
