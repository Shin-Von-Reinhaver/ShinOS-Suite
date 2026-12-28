package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ViewerSupportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun fileKindByExtension() {
        assertEquals(FileKind.TEXT, FileKind.of("catatan.TXT"))
        assertEquals(FileKind.TEXT, FileKind.of(".gitignore"))
        assertEquals(FileKind.IMAGE, FileKind.of("foto.JPG"))
        assertEquals(FileKind.ARCHIVE, FileKind.of("data.zip"))
        assertEquals(FileKind.PDF, FileKind.of("Dokumen.PDF"))
        assertEquals(FileKind.OTHER, FileKind.of("tanpa-ekstensi"))
        assertEquals(FileKind.OTHER, FileKind.of("aneh.xyz"))
    }

    @Test
    fun hexLineMatchesClassicLayout() {
        val bytes = "Hello, ShinManager!".toByteArray()
        val lines = HexDump.format(bytes, bytes.size, 0)
        assertEquals(2, lines.size)
        assertEquals(
            "00000000  48 65 6c 6c 6f 2c 20 53  68 69 6e 4d 61 6e 61 67  |Hello, ShinManag|",
            lines[0],
        )
        assertEquals(true, lines[1].startsWith("00000010  65 72 21"))
        assertEquals(true, lines[1].endsWith("|er!|"))
    }

    @Test
    fun hexPadsShortLinesAndMasksNonPrintable() {
        val line = HexDump.format(byteArrayOf(0x41, 0x00, 0xFF.toByte()), 3, 0x100).single()
        assertEquals(8 + 2 + 48 + 2 + 5, line.length)
        assertEquals(true, line.startsWith("00000100  41 00 ff"))
        assertEquals(true, line.endsWith("|A..|"))
    }

    @Test
    fun hexRespectsLengthAndOffset() {
        val lines = HexDump.format(ByteArray(40) { it.toByte() }, 20, 4096)
        assertEquals(2, lines.size)
        assertEquals(true, lines[0].startsWith("00001000"))
        assertEquals(true, lines[1].startsWith("00001010"))
    }

    @Test
    fun readPageReadsRequestedRangeOnly() {
        val f = File(tmp.root, "data.bin").also { it.writeBytes(ByteArray(10_000) { (it % 251).toByte() }) }

        val (buffer, count) = HexDump.readPage(f, offset = 9_990, length = 100)!!

        assertEquals(10, count)
        assertEquals((9_990 % 251).toByte(), buffer[0])
        assertNull(HexDump.readPage(File(tmp.root, "gaib"), 0))
        assertNotNull(HexDump.readPage(f, 0, 16))
    }

    @Test
    fun hexReaderRejectsInvalidOrUnboundedRanges() {
        val file = File(tmp.root, "range.bin").also { it.writeBytes(ByteArray(64)) }

        assertNull(HexDump.readPage(file, offset = -1))
        assertNull(HexDump.readPage(file, offset = 0, length = 0))
        assertNull(HexDump.readPage(file, offset = 0, length = -1))
        assertNull(HexDump.readPage(file, offset = 0, length = HexDump.PAGE_BYTES + 1))
    }

    @Test
    fun imageSampleSizeIsPowerOfTwoWithinBudget() {
        assertEquals(1, ImageSampling.sampleSize(100, 100, 4_000_000))
        assertEquals(2, ImageSampling.sampleSize(4000, 3000, 4_000_000))
        assertEquals(4, ImageSampling.sampleSize(8000, 6000, 4_000_000))
        assertEquals(1, ImageSampling.sampleSize(0, 0, 4_000_000))
    }
}
