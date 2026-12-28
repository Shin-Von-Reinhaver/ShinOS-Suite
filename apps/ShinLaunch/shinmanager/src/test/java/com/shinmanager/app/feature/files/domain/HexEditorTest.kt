package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HexEditorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun patchesOnlyRequestedBytesAndPreservesFileLength() {
        val file = tmp.newFile("sample.bin").apply { writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5)) }

        val result = HexEditor.patch(file, 2, "ff a0 7e")

        assertEquals(HexEditResult.Ok(3), result)
        assertArrayEquals(byteArrayOf(0, 1, 0xff.toByte(), 0xa0.toByte(), 0x7e, 5), file.readBytes())
    }

    @Test
    fun rejectsOutOfBoundsAndInvalidHexWithoutChangingSource() {
        val file = tmp.newFile("sample.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val before = file.readBytes()

        assertEquals(HexEditResult.Failed(HexEditProblem.OUT_OF_BOUNDS), HexEditor.patch(file, 2, "ff 00"))
        assertEquals(HexEditResult.Failed(HexEditProblem.INVALID_HEX), HexEditor.patch(file, 0, "0xz"))
        assertArrayEquals(before, file.readBytes())
    }
}
