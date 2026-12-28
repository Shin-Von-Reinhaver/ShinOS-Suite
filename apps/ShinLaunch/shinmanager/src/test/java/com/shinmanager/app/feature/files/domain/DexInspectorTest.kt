package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DexInspectorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun writeInt(file: RandomAccessFile, offset: Long, value: Long) {
        file.seek(offset)
        repeat(4) { index -> file.write((value ushr (index * 8)).toInt() and 0xff) }
    }

    private fun validDex(): File {
        val file = tmp.newFile("classes.dex")
        RandomAccessFile(file, "rw").use { dex ->
            dex.setLength(123)
            dex.seek(0)
            dex.write(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), 10, '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
            writeInt(dex, 32, 123)
            writeInt(dex, 36, 0x70)
            writeInt(dex, 40, 0x12345678)
            writeInt(dex, 56, 1)
            writeInt(dex, 60, 112)
            writeInt(dex, 112, 116)
            dex.seek(116)
            dex.write(5)
            dex.write("hello".toByteArray())
            dex.write(0)
        }
        return file
    }

    @Test
    fun readsDexHeaderAndStringPool() {
        val metadata = DexInspector.inspect(validDex())

        assertNotNull(metadata)
        assertEquals("035", metadata!!.version)
        assertEquals(1, metadata.stringCount)
        assertEquals(listOf("hello"), metadata.strings)
    }


    @Test
    fun acceptsValidDexWithEmptyStringPool() {
        val file = tmp.newFile("empty-strings.dex")
        RandomAccessFile(file, "rw").use { dex ->
            dex.setLength(112)
            dex.seek(0)
            dex.write(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), 10, '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
            writeInt(dex, 32, 112)
            writeInt(dex, 36, 0x70)
            writeInt(dex, 40, 0x12345678)
            writeInt(dex, 56, 0)
            writeInt(dex, 60, 0)
        }

        val metadata = DexInspector.inspect(file)

        assertNotNull(metadata)
        assertEquals(0, metadata!!.stringCount)
        assertEquals(emptyList<String>(), metadata.strings)
    }

    @Test
    fun decodesModifiedUtf8NullCharacter() {
        val file = tmp.newFile("mutf8.dex")
        RandomAccessFile(file, "rw").use { dex ->
            dex.setLength(120)
            dex.seek(0)
            dex.write(byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), 10, '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0))
            writeInt(dex, 32, 120)
            writeInt(dex, 36, 0x70)
            writeInt(dex, 40, 0x12345678)
            writeInt(dex, 56, 1)
            writeInt(dex, 60, 112)
            writeInt(dex, 112, 116)
            dex.seek(116)
            dex.write(1)
            dex.write(0xc0)
            dex.write(0x80)
            dex.write(0)
        }

        val metadata = DexInspector.inspect(file)

        assertNotNull(metadata)
        assertEquals(listOf("\u0000"), metadata!!.strings)
    }

    @Test
    fun rejectsInvalidDexHeader() {
        val file = tmp.newFile("bad.dex").apply { writeBytes(ByteArray(128)) }
        assertNull(DexInspector.inspect(file))
    }
}
