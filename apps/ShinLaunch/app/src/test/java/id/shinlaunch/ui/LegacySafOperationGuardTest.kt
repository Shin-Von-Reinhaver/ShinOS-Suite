package id.shinlaunch.ui

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LegacySafOperationGuardTest {
    @Test fun countsEntriesAndBytesWithinConfiguredLimits() {
        val guard = LegacySafOperationGuard(maxEntries = 2, maxDepth = 1, maxBytes = 5)
        guard.enter(0)
        guard.enter(1)
        guard.addBytes(3)
        guard.addBytes(2)
        assertEquals(2, guard.entries)
        assertEquals(5L, guard.bytes)
    }

    @Test fun rejectsEntryCountAndDepthOverflow() {
        val entryGuard = LegacySafOperationGuard(maxEntries = 1)
        entryGuard.enter(0)
        assertThrows(IOException::class.java) { entryGuard.enter(0) }

        val depthGuard = LegacySafOperationGuard(maxDepth = 1)
        assertThrows(IOException::class.java) { depthGuard.enter(2) }
        assertThrows(IOException::class.java) { depthGuard.enter(-1) }
    }

    @Test fun rejectsByteBudgetOverflowWithoutChangingCounter() {
        val guard = LegacySafOperationGuard(maxBytes = Int.MAX_VALUE.toLong())
        guard.addBytes(Int.MAX_VALUE)
        assertThrows(IOException::class.java) {
            guard.addBytes(Int.MAX_VALUE)
        }
        assertEquals(Int.MAX_VALUE.toLong(), guard.bytes)
    }

    @Test fun rejectsInvalidLimits() {
        assertThrows(IllegalArgumentException::class.java) { LegacySafOperationGuard(maxEntries = 0) }
        assertThrows(IllegalArgumentException::class.java) { LegacySafOperationGuard(maxDepth = -1) }
        assertThrows(IllegalArgumentException::class.java) { LegacySafOperationGuard(maxBytes = -1) }
    }
}
