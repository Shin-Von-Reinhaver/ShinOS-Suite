package com.shinmanager.app.feature.files.domain

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ApkRepackBudgetTest {

    @Test
    fun rejectsInvalidBudgetConfiguration() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            ApkRepackBudget(maxEntries = 0)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            ApkRepackBudget(maxBytes = -1)
        }
    }

    @Test
    fun acceptsEntryAndExpandedByteLimitsExactly() {
        val budget = ApkRepackBudget(maxEntries = 2, maxBytes = 5)

        budget.enterEntry()
        budget.enterEntry()
        budget.addBytes(2)
        budget.addBytes(3)

        assertEquals(2, budget.entries)
        assertEquals(5L, budget.bytes)
    }

    @Test
    fun rejectsEntryBeyondConfiguredLimit() {
        val budget = ApkRepackBudget(maxEntries = 1)

        budget.enterEntry()
        assertRejected { budget.enterEntry() }
        assertEquals(1, budget.entries)
    }

    @Test
    fun rejectsExpandedBytesBeyondConfiguredLimitWithoutOverflow() {
        val budget = ApkRepackBudget(maxBytes = 5)

        budget.addBytes(4)
        assertRejected { budget.addBytes(2) }
        assertEquals(4L, budget.bytes)
    }

    @Test
    fun rejectsNegativeByteAccounting() {
        val budget = ApkRepackBudget(maxBytes = 5)

        assertRejected { budget.addBytes(-1) }
        assertEquals(0L, budget.bytes)
    }

    private fun assertRejected(block: () -> Unit) {
        try {
            block()
            fail("Batas APK harus menolak input berlebih")
        } catch (_: IOException) {
            // expected
        }
    }
}
