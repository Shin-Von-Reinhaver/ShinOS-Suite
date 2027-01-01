package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageRangeTest {
    @Test
    fun parsesListsAndRanges() {
        assertEquals(listOf(5, 1, 2, 3), PageRange.parse("5, 1-3, 2", 5))
    }

    @Test
    fun rejectsInvalidInput() {
        listOf("", "0", "6", "3-1", "1-2-3", "a", "1,").forEach { assertNull(it, PageRange.parse(it, 5)) }
    }
}
