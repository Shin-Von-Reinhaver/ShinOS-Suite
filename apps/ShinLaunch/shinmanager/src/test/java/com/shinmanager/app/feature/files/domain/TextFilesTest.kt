package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextFilesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun fileWith(bytes: ByteArray): File = tmp.newFile().also { it.writeBytes(bytes) }

    private fun loadOk(file: File): TextDocument = (TextFiles.load(file) as TextLoad.Ok).doc

    private fun save(file: File, doc: TextDocument, text: String, force: Boolean = false): SaveResult =
        TextFiles.save(file, text, doc.encoding, doc.lineEnding, doc.loadedModified, doc.loadedSize, force)

    @Test
    fun utf8RoundTripKeepsUnicode() {
        val f = fileWith("héllo ✓\nbaris dua".toByteArray())
        val doc = loadOk(f)
        assertEquals(TextEncoding.UTF8, doc.encoding)
        assertEquals(LineEnding.LF, doc.lineEnding)
        assertEquals("héllo ✓\nbaris dua", doc.text)

        val result = save(f, doc, "héllo ✓\nbaris tiga") as SaveResult.Ok
        assertEquals("héllo ✓\nbaris tiga", f.readText())
        assertEquals("héllo ✓\nbaris tiga", result.doc.text)
    }

    @Test
    fun crlfIsDetectedNormalizedAndRestored() {
        val f = fileWith("a\r\nb\r\nc".toByteArray())
        val doc = loadOk(f)
        assertEquals(LineEnding.CRLF, doc.lineEnding)
        assertEquals("a\nb\nc", doc.text)

        save(f, doc, "a\nb\nc\nd")
        assertArrayEquals("a\r\nb\r\nc\r\nd".toByteArray(), f.readBytes())
    }

    @Test
    fun oldMacCrIsDetected() {
        val doc = loadOk(fileWith("a\rb\rc".toByteArray()))
        assertEquals(LineEnding.CR, doc.lineEnding)
        assertEquals("a\nb\nc", doc.text)
    }

    @Test
    fun bomsAreDetectedAndPreservedOnSave() {
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hai".toByteArray()
        val f1 = fileWith(utf8Bom)
        val d1 = loadOk(f1)
        assertEquals(TextEncoding.UTF8_BOM, d1.encoding)
        assertEquals("hai", d1.text)
        save(f1, d1, "halo")
        assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "halo".toByteArray(), f1.readBytes())

        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "hi".toByteArray(Charsets.UTF_16LE)
        val d2 = loadOk(fileWith(utf16))
        assertEquals(TextEncoding.UTF16LE, d2.encoding)
        assertEquals("hi", d2.text)
    }

    @Test
    fun invalidUtf8FallsBackToLatin1AndRoundTripsTheByte() {
        val f = fileWith(byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte()))
        val doc = loadOk(f)
        assertEquals(TextEncoding.LATIN1, doc.encoding)
        assertEquals("café", doc.text)

        save(f, doc, "café!")
        assertArrayEquals(byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte(), '!'.code.toByte()), f.readBytes())
    }

    @Test
    fun unmappableCharactersAreRefusedAndFileStaysIntact() {
        val original = byteArrayOf('a'.code.toByte(), 0xE9.toByte())
        val f = fileWith(original)
        val doc = loadOk(f)

        val result = save(f, doc, "a✓")

        assertEquals(SaveResult.Failed(SaveProblem.UNMAPPABLE), result)
        assertArrayEquals(original, f.readBytes())
    }

    @Test
    fun binaryFilesAreRejected() {
        val f = fileWith(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x01))
        assertEquals(TextLoad.Failed(TextProblem.BINARY, 7), TextFiles.load(f))
    }

    @Test
    fun oversizedFilesAreRejectedWithSize() {
        val f = fileWith("x".repeat(100).toByteArray())
        assertEquals(TextLoad.Failed(TextProblem.TOO_LARGE, 100), TextFiles.load(f, maxBytes = 50))
    }

    @Test
    fun missingFileIsReported() {
        assertEquals(TextLoad.Failed(TextProblem.NOT_FOUND), TextFiles.load(File(tmp.root, "gaib.txt")))
    }

    @Test
    fun emptyFileLoadsAsEmptyUtf8() {
        val doc = loadOk(fileWith(ByteArray(0)))
        assertEquals("", doc.text)
        assertEquals(TextEncoding.UTF8, doc.encoding)
    }

    @Test
    fun externalChangeCausesConflictUnlessForced() {
        val f = fileWith("asli".toByteArray())
        val doc = loadOk(f)
        f.writeText("diubah orang lain, lebih panjang")

        assertEquals(SaveResult.Failed(SaveProblem.CONFLICT), save(f, doc, "suntingan saya"))
        assertEquals("diubah orang lain, lebih panjang", f.readText())

        assertTrue(save(f, doc, "suntingan saya", force = true) is SaveResult.Ok)
        assertEquals("suntingan saya", f.readText())
    }

    @Test
    fun savingDoesNotOverwriteAnExistingPredictableTemporaryFile() {
        val dir = tmp.newFolder()
        val f = File(dir, "a.txt").also { it.writeText("x") }
        val reserved = File(dir, ".a.txt.shinpart").also { it.writeText("data milik operasi lain") }
        val doc = loadOk(f)

        val result = save(f, doc, "hasil")

        assertTrue(result is SaveResult.Ok)
        assertEquals("hasil", f.readText())
        assertEquals("data milik operasi lain", reserved.readText())
    }

    @Test
    fun savingLeavesNoTemporaryFile() {
        val dir = tmp.newFolder()
        val f = File(dir, "a.txt").also { it.writeText("x") }
        val doc = loadOk(f)
        save(f, doc, "y")
        assertEquals(listOf("a.txt"), dir.list()!!.toList())
    }

    @Test
    fun savedDocumentCanBeSavedAgainWithoutConflict() {
        val f = fileWith("satu".toByteArray())
        val first = (save(f, loadOk(f), "dua") as SaveResult.Ok).doc
        assertTrue(save(f, first, "tiga") is SaveResult.Ok)
        assertEquals("tiga", f.readText())
    }
}
