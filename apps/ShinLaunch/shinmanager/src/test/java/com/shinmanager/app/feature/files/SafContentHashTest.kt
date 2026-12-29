package com.shinmanager.app.feature.files

import org.junit.Assert.assertEquals
import org.junit.Test

class SafContentHashTest {

    @Test fun hashByteBudgetRejectsOverflowAndOverLimitReads() {
        assertEquals(10L, nextHashByteCount(7L, 3, 10L))
        assertEquals(null, nextHashByteCount(8L, 3, 10L))
        assertEquals(null, nextHashByteCount(Long.MAX_VALUE - 1L, 2, Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, nextHashByteCount(Long.MAX_VALUE - 1L, 1, Long.MAX_VALUE))
        assertEquals(null, nextHashByteCount(-1L, 1, 10L))
    }

    @Test fun computesKnownSha256Digest() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Hex("abc".toByteArray()),
        )
    }
}
