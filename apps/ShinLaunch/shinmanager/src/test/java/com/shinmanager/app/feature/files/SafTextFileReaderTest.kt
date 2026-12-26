package com.shinmanager.app.feature.files

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class SafTextFileReaderTest {

    @Test
    fun readsUtf8WithinByteLimit() {
        val bytes = "Halo 世界".toByteArray(Charsets.UTF_8)

        assertEquals("Halo 世界", readUtf8Bounded(ByteArrayInputStream(bytes), bytes.size))
    }

    @Test
    fun rejectsWhenActualStreamBytesExceedLimit() {
        val input = ByteArrayInputStream(ByteArray(6) { 'x'.code.toByte() })

        try {
            readUtf8Bounded(input, maxBytes = 5)
            fail("Pembacaan harus berhenti ketika melewati batas")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun acceptsEmptyInputAtZeroByteLimit() {
        assertEquals("", readUtf8Bounded(ByteArrayInputStream(byteArrayOf()), maxBytes = 0))
    }

    @Test
    fun rejectsNegativeLimit() {
        try {
            readUtf8Bounded(ByteArrayInputStream(byteArrayOf()), maxBytes = -1)
            fail("Batas negatif tidak valid")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
