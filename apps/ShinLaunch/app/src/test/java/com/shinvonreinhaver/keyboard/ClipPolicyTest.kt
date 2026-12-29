package com.shinvonreinhaver.keyboard

import com.shinvonreinhaver.keyboard.data.ClipItem
import com.shinvonreinhaver.keyboard.data.ClipPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipPolicyTest {
    @Test
    fun expiresOnlyItemsOlderThanTheRetentionCutoff() {
        val now = 1_000_000L
        assertFalse(ClipPolicy.isExpired(ClipItem("boundary", false, 940_000L), now, 1))
        assertTrue(ClipPolicy.isExpired(ClipItem("old", false, 939_999L), now, 1))
    }

    @Test
    fun pinnedAndFutureDatedItemsAreNotExpired() {
        val now = 1_000_000L
        assertFalse(ClipPolicy.isExpired(ClipItem("pinned", true, 1L), now, 1))
        assertFalse(ClipPolicy.isExpired(ClipItem("future", false, now + 1L), now, 1))
    }

    @Test
    fun zeroOrNegativeRetentionDisablesExpiry() {
        val item = ClipItem("old", false, 1L)
        assertFalse(ClipPolicy.isExpired(item, 1_000_000L, 0))
        assertFalse(ClipPolicy.isExpired(item, 1_000_000L, -1))
    }

    @Test
    fun extremeImportedTimestampCannotOverflowAgeCalculation() {
        assertTrue(ClipPolicy.isExpired(ClipItem("old", false, Long.MIN_VALUE), 1_000_000L, 1))
    }
}
