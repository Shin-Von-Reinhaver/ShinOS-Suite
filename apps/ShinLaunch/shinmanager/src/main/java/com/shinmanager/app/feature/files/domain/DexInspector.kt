package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

data class DexMetadata(
    val version: String,
    val fileSize: Long,
    val checksum: String,
    val stringCount: Int,
    val typeCount: Int,
    val protoCount: Int,
    val fieldCount: Int,
    val methodCount: Int,
    val classCount: Int,
    val strings: List<String>,
)

object DexInspector {
    private const val HEADER_SIZE = 0x70
    private const val MAX_STRINGS = 1000
    private const val MAX_STRING_LENGTH = 512
    private const val MAX_DECLARED_STRING_LENGTH = 10_000_000L

    fun inspect(file: File): DexMetadata? {
        if (!file.isFile || file.length() < HEADER_SIZE) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(8)
                raf.readFully(magic)
                if (magic[0] != 'd'.code.toByte() || magic[1] != 'e'.code.toByte() ||
                    magic[2] != 'x'.code.toByte() || magic[3] != 10.toByte() ||
                    String(magic, 4, 3, Charsets.US_ASCII) !in setOf("035", "037", "038", "039", "040", "041") ||
                    magic[7] != 0.toByte()
                ) return null

                val version = String(magic, 4, 3, Charsets.US_ASCII)
                val checksum = readUInt(raf, 8).toString(16).padStart(8, '0')
                val declaredSize = readUInt(raf, 32)
                val headerSize = readUInt(raf, 36)
                val endian = readUInt(raf, 40)
                if (declaredSize < HEADER_SIZE || declaredSize > file.length() ||
                    headerSize != HEADER_SIZE.toLong() || endian != 0x12345678L
                ) return null

                val stringCount = readUInt(raf, 56).toIntBounded() ?: return null
                val stringOffset = readUInt(raf, 60)
                val typeCount = readUInt(raf, 64).toIntBounded() ?: return null
                val protoCount = readUInt(raf, 72).toIntBounded() ?: return null
                val fieldCount = readUInt(raf, 80).toIntBounded() ?: return null
                val methodCount = readUInt(raf, 88).toIntBounded() ?: return null
                val classCount = readUInt(raf, 96).toIntBounded() ?: return null
                if (!rangeValid(stringOffset, stringCount.toLong(), 4, declaredSize)) return null

                val strings = ArrayList<String>(minOf(stringCount, MAX_STRINGS))
                for (index in 0 until minOf(stringCount, MAX_STRINGS)) {
                    raf.seek(stringOffset + index * 4L)
                    val dataOffset = readUInt(raf, raf.filePointer)
                    if (dataOffset < HEADER_SIZE || dataOffset >= declaredSize) return null
                    raf.seek(dataOffset)
                    val utf16Length = readUleb128(raf) ?: return null
                    if (utf16Length > MAX_DECLARED_STRING_LENGTH) return null
                    strings += readModifiedUtf8(raf, utf16Length, declaredSize) ?: return null
                }

                DexMetadata(
                    version = version,
                    fileSize = declaredSize,
                    checksum = checksum,
                    stringCount = stringCount,
                    typeCount = typeCount,
                    protoCount = protoCount,
                    fieldCount = fieldCount,
                    methodCount = methodCount,
                    classCount = classCount,
                    strings = strings,
                )
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun readModifiedUtf8(
        file: RandomAccessFile,
        utf16Length: Long,
        limit: Long,
    ): String? {
        val result = StringBuilder(minOf(utf16Length, MAX_STRING_LENGTH.toLong()).toInt())
        val displayLength = minOf(utf16Length, MAX_STRING_LENGTH.toLong()).toInt()
        repeat(displayLength) {
            if (file.filePointer >= limit) return null
            val first = file.read()
            if (first < 0) return null
            val codeUnit = when {
                first in 0x01..0x7f -> first
                first in 0xc0..0xdf -> {
                    if (file.filePointer >= limit) return null
                    val second = file.read()
                    if (second !in 0x80..0xbf) return null
                    val decoded = ((first and 0x1f) shl 6) or (second and 0x3f)
                    if (decoded == 0) {
                        if (first != 0xc0 || second != 0x80) return null
                    } else if (decoded < 0x80) {
                        return null
                    }
                    decoded
                }
                first in 0xe0..0xef -> {
                    if (file.filePointer >= limit) return null
                    val second = file.read()
                    if (file.filePointer >= limit) return null
                    val third = file.read()
                    if (second !in 0x80..0xbf || third !in 0x80..0xbf) return null
                    val decoded = ((first and 0x0f) shl 12) or ((second and 0x3f) shl 6) or (third and 0x3f)
                    if (decoded < 0x800) return null
                    decoded
                }
                else -> return null
            }
            result.append(codeUnit.toChar())
        }
        if (utf16Length <= MAX_STRING_LENGTH) {
            if (file.filePointer >= limit || file.read() != 0) return null
        }
        return result.toString()
    }

    private fun readUInt(file: RandomAccessFile, offset: Long): Long {
        file.seek(offset)
        val b0 = file.readUnsignedByte().toLong()
        val b1 = file.readUnsignedByte().toLong()
        val b2 = file.readUnsignedByte().toLong()
        val b3 = file.readUnsignedByte().toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun readUleb128(file: RandomAccessFile): Long? {
        var result = 0L
        var shift = 0
        repeat(5) {
            val byte = file.read()
            if (byte < 0) return null
            if (shift == 28 && (byte and 0xf0) != 0) return null
            result = result or ((byte and 0x7f).toLong() shl shift)
            if ((byte and 0x80) == 0) return result
            shift += 7
        }
        return null
    }

    private fun Long.toIntBounded(): Int? = if (this > 10_000_000L) null else toInt()

    private fun rangeValid(offset: Long, count: Long, itemSize: Int, limit: Long): Boolean {
        if (count == 0L) return offset == 0L || (offset >= HEADER_SIZE && offset <= limit)
        return offset >= HEADER_SIZE && offset <= limit && count <= (limit - offset) / itemSize
    }
}
