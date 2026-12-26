package com.shinmanager.app.feature.files.domain

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AxmlException(message: String) : Exception(message)

class AxmlAttribute(
    var namespace: Int,
    var name: Int,
    var rawValue: Int,
    var dataType: Int,
    var data: Int,
)

class AxmlElement(
    var lineNumber: Int,
    var comment: Int,
    var namespace: Int,
    var name: Int,
    val attributes: MutableList<AxmlAttribute>,
    var idIndex: Int,
    var classIndex: Int,
    var styleIndex: Int,
)

sealed interface AxmlNode {
    /** Chunk yang tidak diubah (namespace, CDATA, dll.), disimpan apa adanya. */
    class Raw(val bytes: ByteArray) : AxmlNode
    class Start(val element: AxmlElement) : AxmlNode
    class End(val lineNumber: Int, val comment: Int, val namespace: Int, val name: Int) : AxmlNode
}

/**
 * Pembaca/penulis AndroidManifest.xml biner (AXML) yang minimal: cukup untuk mengubah nilai atribut,
 * menghapus atribut, dan menambah string. String lama tidak pernah diubah (hanya string baru ditambahkan di
 * akhir pool), sehingga semua indeks yang sudah ada tetap valid dan peta resource ID tidak bergeser.
 * Pool dengan style span (jarang pada manifest) ditolak.
 */
class AxmlDocument(
    val utf8: Boolean,
    val strings: MutableList<String>,
    private val resourceMap: ByteArray?,
    val nodes: MutableList<AxmlNode>,
) {
    fun str(index: Int): String? = if (index >= 0 && index < strings.size) strings[index] else null

    /** Memakai string yang sama bila sudah ada; bila belum, ditambahkan di akhir pool. */
    fun addString(value: String): Int {
        val existing = strings.indexOf(value)
        if (existing >= 0) return existing
        strings += value
        return strings.size - 1
    }

    fun elementName(e: AxmlElement): String? = str(e.name)

    fun attrName(a: AxmlAttribute): String? = str(a.name)

    fun isAndroid(a: AxmlAttribute): Boolean = str(a.namespace) == ANDROID_NS

    /** Nilai atribut bertipe string (literal), atau null bila bukan string. */
    fun stringValue(a: AxmlAttribute): String? =
        if (a.dataType == TYPE_STRING) (str(a.data) ?: str(a.rawValue)) else null

    fun setString(a: AxmlAttribute, value: String) {
        val index = addString(value)
        a.rawValue = index
        a.dataType = TYPE_STRING
        a.data = index
    }

    fun findAttribute(e: AxmlElement, name: String, android: Boolean = true): AxmlAttribute? =
        e.attributes.firstOrNull { attrName(it) == name && (isAndroid(it) == android) }

    fun toBytes(): ByteArray {
        val pool = serializePool()
        val body = ByteArrayOutputStream()
        body.write(pool)
        resourceMap?.let { body.write(it) }
        for (node in nodes) body.write(serializeNode(node))
        val bodyBytes = body.toByteArray()
        val out = le(8 + bodyBytes.size)
        out.putShort(CHUNK_XML.toShort()).putShort(8).putInt(8 + bodyBytes.size)
        return out.array().copyOf(8) + bodyBytes
    }

    // ---- serialisasi ----

    private fun serializePool(): ByteArray {
        val encoded = strings.map { if (utf8) encodeUtf8(it) else encodeUtf16(it) }
        val offsets = IntArray(encoded.size)
        var cursor = 0
        for (i in encoded.indices) {
            offsets[i] = cursor
            cursor += encoded[i].size
        }
        val padded = (cursor + 3) and 3.inv()
        val stringsStart = 28 + 4 * strings.size
        val size = stringsStart + padded
        val buffer = le(size)
        buffer.putShort(CHUNK_STRING_POOL.toShort()).putShort(28).putInt(size)
        buffer.putInt(strings.size).putInt(0).putInt(if (utf8) FLAG_UTF8 else 0)
        buffer.putInt(stringsStart).putInt(0)
        for (o in offsets) buffer.putInt(o)
        for (e in encoded) buffer.put(e)
        return buffer.array()
    }

    private fun serializeNode(node: AxmlNode): ByteArray = when (node) {
        is AxmlNode.Raw -> node.bytes
        is AxmlNode.End -> {
            val b = le(24)
            b.putShort(CHUNK_END_ELEMENT.toShort()).putShort(16).putInt(24)
            b.putInt(node.lineNumber).putInt(node.comment).putInt(node.namespace).putInt(node.name)
            b.array()
        }
        is AxmlNode.Start -> {
            val e = node.element
            val size = 36 + 20 * e.attributes.size
            val b = le(size)
            b.putShort(CHUNK_START_ELEMENT.toShort()).putShort(16).putInt(size)
            b.putInt(e.lineNumber).putInt(e.comment).putInt(e.namespace).putInt(e.name)
            b.putShort(20).putShort(20).putShort(e.attributes.size.toShort())
            b.putShort(e.idIndex.toShort()).putShort(e.classIndex.toShort()).putShort(e.styleIndex.toShort())
            for (a in e.attributes) {
                b.putInt(a.namespace).putInt(a.name).putInt(a.rawValue)
                b.putShort(8).put(0).put(a.dataType.toByte()).putInt(a.data)
            }
            b.array()
        }
    }

    private fun encodeUtf8(s: String): ByteArray {
        val bytes = s.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        writeLen8(out, s.length)
        writeLen8(out, bytes.size)
        out.write(bytes)
        out.write(0)
        return out.toByteArray()
    }

    private fun writeLen8(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write((len shr 8) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len)
        }
    }

    private fun encodeUtf16(s: String): ByteArray {
        val chars = s.toByteArray(Charsets.UTF_16LE)
        val out = ByteArrayOutputStream()
        if (s.length > 0x7FFF) {
            val hi = (s.length shr 16) or 0x8000
            out.write(hi and 0xFF); out.write(hi shr 8)
            out.write(s.length and 0xFF); out.write((s.length shr 8) and 0xFF)
        } else {
            out.write(s.length and 0xFF); out.write(s.length shr 8)
        }
        out.write(chars)
        out.write(0); out.write(0)
        return out.toByteArray()
    }

    companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        const val TYPE_STRING = 0x03
        private const val CHUNK_XML = 0x0003
        private const val CHUNK_STRING_POOL = 0x0001
        private const val CHUNK_RESOURCE_MAP = 0x0180
        private const val CHUNK_START_ELEMENT = 0x0102
        private const val CHUNK_END_ELEMENT = 0x0103
        private const val FLAG_UTF8 = 0x100

        private fun le(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

        fun parse(data: ByteArray): AxmlDocument = try {
            parseUnchecked(data)
        } catch (e: AxmlException) {
            throw e
        } catch (e: RuntimeException) {
            // ByteBuffer underflow/index errors from malformed chunks must be a controlled parse failure.
            throw AxmlException("struktur AXML tidak valid")
        }

        private fun parseUnchecked(data: ByteArray): AxmlDocument {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            if (data.size < 8 || (buf.getShort(0).toInt() and 0xFFFF) != CHUNK_XML) throw AxmlException("bukan XML biner")
            val total = buf.getInt(4)
            if (total != data.size) throw AxmlException("ukuran berkas tidak cocok")

            var utf8 = false
            var strings: MutableList<String>? = null
            var resourceMap: ByteArray? = null
            val nodes = ArrayList<AxmlNode>()
            var pos = 8
            while (pos < data.size) {
                if (pos + 8 > data.size) throw AxmlException("chunk terpotong")
                val type = buf.getShort(pos).toInt() and 0xFFFF
                val headerSize = buf.getShort(pos + 2).toInt() and 0xFFFF
                val size = buf.getInt(pos + 4)
                if (size < 8 || size.toLong() > data.size.toLong() - pos) throw AxmlException("ukuran chunk tidak valid")
                when (type) {
                    CHUNK_STRING_POOL -> {
                        val (list, isUtf8) = parsePool(buf, pos, size)
                        strings = list
                        utf8 = isUtf8
                    }
                    CHUNK_RESOURCE_MAP -> resourceMap = data.copyOfRange(pos, pos + size)
                    CHUNK_START_ELEMENT -> nodes += AxmlNode.Start(parseStart(buf, pos, size))
                    CHUNK_END_ELEMENT -> {
                        if (size < 24) throw AxmlException("chunk akhir elemen terlalu pendek")
                        nodes += AxmlNode.End(
                            buf.getInt(pos + 8), buf.getInt(pos + 12), buf.getInt(pos + 16), buf.getInt(pos + 20),
                        )
                    }
                    else -> nodes += AxmlNode.Raw(data.copyOfRange(pos, pos + size))
                }
                pos += size
            }
            return AxmlDocument(utf8, strings ?: throw AxmlException("string pool tidak ada"), resourceMap, nodes)
        }

        private fun parsePool(buf: ByteBuffer, start: Int, size: Int): Pair<MutableList<String>, Boolean> {
            val count = buf.getInt(start + 8)
            val styleCount = buf.getInt(start + 12)
            val flags = buf.getInt(start + 16)
            val stringsStart = buf.getInt(start + 20)
            if (styleCount != 0) throw AxmlException("string pool dengan style tidak didukung")
            if (count < 0 || count > 200_000) throw AxmlException("jumlah string tidak wajar")
            val utf8 = (flags and FLAG_UTF8) != 0
            val headerSize = buf.getShort(start + 2).toInt() and 0xFFFF
            val offsetsEnd = headerSize.toLong() + 4L * count
            if (headerSize < 28 || offsetsEnd > size || stringsStart < offsetsEnd || stringsStart > size) {
                throw AxmlException("header atau tabel offset string tidak valid")
            }
            val list = ArrayList<String>(count)
            for (i in 0 until count) {
                val offset = buf.getInt(start + headerSize + 4 * i)
                val stringStart = start.toLong() + stringsStart + offset.toLong()
                val chunkEnd = start.toLong() + size
                if (stringStart < start.toLong() + stringsStart || stringStart >= chunkEnd) {
                    throw AxmlException("offset string di luar chunk")
                }
                val p = stringStart.toInt()
                list += if (utf8) readUtf8(buf, p, chunkEnd.toInt()) else readUtf16(buf, p, chunkEnd.toInt())
            }
            return list to utf8
        }

        private fun readLen8(buf: ByteBuffer, p: Int, end: Int): Pair<Int, Int> {
            if (p < 0 || p >= end) throw AxmlException("panjang string UTF-8 terpotong")
            val first = buf.get(p).toInt() and 0xFF
            if (first and 0x80 == 0) return first to 1
            if (p.toLong() + 2 > end) throw AxmlException("panjang string UTF-8 terpotong")
            return (((first and 0x7F) shl 8) or (buf.get(p + 1).toInt() and 0xFF)) to 2
        }

        private fun readUtf8(buf: ByteBuffer, start: Int, end: Int): String {
            val (_, n1) = readLen8(buf, start, end)
            val (byteLen, n2) = readLen8(buf, start + n1, end)
            val payloadStart = start.toLong() + n1 + n2
            val terminator = payloadStart + byteLen
            if (byteLen < 0 || terminator >= end || buf.get(terminator.toInt()).toInt() != 0) {
                throw AxmlException("isi string UTF-8 di luar chunk")
            }
            val bytes = ByteArray(byteLen)
            for (i in 0 until byteLen) bytes[i] = buf.get(payloadStart.toInt() + i)
            return String(bytes, Charsets.UTF_8)
        }

        private fun readUtf16(buf: ByteBuffer, start: Int, end: Int): String {
            if (start.toLong() + 2 > end) throw AxmlException("panjang string UTF-16 terpotong")
            val first = buf.getShort(start).toInt() and 0xFFFF
            var p = start + 2
            val length = if (first and 0x8000 != 0) {
                if (p.toLong() + 2 > end) throw AxmlException("panjang string UTF-16 terpotong")
                (((first and 0x7FFF).toLong() shl 16) or (buf.getShort(p).toInt() and 0xFFFF).toLong())
                    .also { p += 2 }
            } else {
                first.toLong()
            }
            val byteLength = length * 2L
            val terminator = p.toLong() + byteLength
            if (byteLength > Int.MAX_VALUE || terminator + 2 > end ||
                buf.getShort(terminator.toInt()).toInt() != 0
            ) {
                throw AxmlException("isi string UTF-16 di luar chunk")
            }
            val bytes = ByteArray(byteLength.toInt())
            for (i in bytes.indices) bytes[i] = buf.get(p + i)
            return String(bytes, Charsets.UTF_16LE)
        }

        private fun parseStart(buf: ByteBuffer, start: Int, size: Int): AxmlElement {
            if (size < 36) throw AxmlException("chunk elemen terlalu pendek")
            val line = buf.getInt(start + 8)
            val comment = buf.getInt(start + 12)
            val ns = buf.getInt(start + 16)
            val name = buf.getInt(start + 20)
            val attrStart = buf.getShort(start + 24).toInt() and 0xFFFF
            val attrSize = buf.getShort(start + 26).toInt() and 0xFFFF
            val attrCount = buf.getShort(start + 28).toInt() and 0xFFFF
            val idIndex = buf.getShort(start + 30).toInt() and 0xFFFF
            val classIndex = buf.getShort(start + 32).toInt() and 0xFFFF
            val styleIndex = buf.getShort(start + 34).toInt() and 0xFFFF
            if (attrSize != 20 || attrStart < 20 || 16L + attrStart + attrSize.toLong() * attrCount > size) {
                throw AxmlException("rentang atribut tidak valid")
            }
            val attrs = ArrayList<AxmlAttribute>(attrCount)
            for (i in 0 until attrCount) {
                val base = start + 16 + attrStart + attrSize * i
                if (base + attrSize > start + size) throw AxmlException("atribut di luar chunk")
                attrs += AxmlAttribute(
                    namespace = buf.getInt(base),
                    name = buf.getInt(base + 4),
                    rawValue = buf.getInt(base + 8),
                    dataType = buf.get(base + 15).toInt() and 0xFF,
                    data = buf.getInt(base + 16),
                )
            }
            return AxmlElement(line, comment, ns, name, attrs, idIndex, classIndex, styleIndex)
        }
    }
}
