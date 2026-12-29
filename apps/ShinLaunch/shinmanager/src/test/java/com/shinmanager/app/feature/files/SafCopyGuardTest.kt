package com.shinmanager.app.feature.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SafCopyGuardTest {
    @Test fun countsEntriesAndBytesWithinLimits() {
        val guard = SafCopyGuard(maxEntries = 2, maxDepth = 1, maxBytes = 5)
        guard.enter(0)
        guard.enter(1)
        guard.addBytes(3)
        guard.addBytes(2)
        assertEquals(2, guard.entries)
        assertEquals(5L, guard.bytes)
    }

    @Test fun rejectsExcessiveEntryCount() {
        val guard = SafCopyGuard(maxEntries = 1)
        guard.enter(0)
        assertThrows(java.io.IOException::class.java) { guard.enter(0) }
    }

    @Test fun rejectsInvalidLimits() {
        assertThrows(IllegalArgumentException::class.java) { SafCopyGuard(maxEntries = 0) }
        assertThrows(IllegalArgumentException::class.java) { SafCopyGuard(maxDepth = -1) }
        assertThrows(IllegalArgumentException::class.java) { SafCopyGuard(maxBytes = -1) }
    }

    @Test fun rejectsNegativeAndExcessiveDepth() {
        val depthGuard = SafCopyGuard(maxDepth = 1)
        assertThrows(java.io.IOException::class.java) { depthGuard.enter(-1) }
        assertThrows(java.io.IOException::class.java) { depthGuard.enter(2) }
    }

    @Test fun rejectsExcessiveDepthAndByteCount() {
        val depthGuard = SafCopyGuard(maxDepth = 1)
        assertThrows(java.io.IOException::class.java) { depthGuard.enter(2) }
        val byteGuard = SafCopyGuard(maxBytes = 4)
        assertThrows(java.io.IOException::class.java) { byteGuard.addBytes(5) }
    }
}
