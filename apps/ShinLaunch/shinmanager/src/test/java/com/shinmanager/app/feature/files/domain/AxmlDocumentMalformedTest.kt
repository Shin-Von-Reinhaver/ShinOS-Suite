package com.shinmanager.app.feature.files.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.fail
import org.junit.Test

class AxmlDocumentMalformedTest {

    @Test
    fun rejectsStringPoolChunkShorterThanItsHeader() {
        val bytes = xml(byteArrayOf(
            0x01, 0x00, 0x08, 0x00, 0x08, 0x00, 0x00, 0x00,
        ))
        assertMalformed(bytes)
    }

    @Test
    fun rejectsTruncatedStartElementChunk() {
        val bytes = xml(byteArrayOf(
            0x02, 0x01, 0x10, 0x00, 0x08, 0x00, 0x00, 0x00,
        ))
        assertMalformed(bytes)
    }

    @Test
    fun rejectsTruncatedEndElementChunk() {
        val bytes = xml(byteArrayOf(
            0x03, 0x01, 0x10, 0x00, 0x08, 0x00, 0x00, 0x00,
        ))
        assertMalformed(bytes)
    }

    @Test
    fun rejectsStringPoolOffsetTableOutsideChunk() {
        val pool = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001); putShort(28); putInt(32)
            putInt(1); putInt(0); putInt(0)
            putInt(32); putInt(0)
        }.array()
        val bytes = xml(pool)
        assertMalformed(bytes)
    }

    @Test
    fun rejectsStringLengthThatRunsPastChunk() {
        val pool = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001); putShort(28); putInt(36)
            putInt(1); putInt(0); putInt(0x100)
            putInt(32); putInt(0)
            putInt(0)
            put(0x7f); put(0x7f)
        }.array()
        val bytes = xml(pool)
        assertMalformed(bytes)
    }

    @Test
    fun rejectsUtf16StringLengthThatOverflowsByteCount() {
        val pool = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001); putShort(28); putInt(36)
            putInt(1); putInt(0); putInt(0)
            putInt(32); putInt(0)
            putInt(0)
            putShort(0x8000.toShort())
            putShort(0x4000)
        }.array()
        assertMalformed(xml(pool))
    }

    private fun assertMalformed(bytes: ByteArray) {
        try {
            AxmlDocument.parse(bytes)
            fail("AXML rusak harus ditolak dengan AxmlException")
        } catch (_: AxmlException) {
            // expected
        }
    }

    private fun xml(chunk: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + chunk.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0003); putShort(8); putInt(8 + chunk.size)
            put(chunk)
        }.array()
}
