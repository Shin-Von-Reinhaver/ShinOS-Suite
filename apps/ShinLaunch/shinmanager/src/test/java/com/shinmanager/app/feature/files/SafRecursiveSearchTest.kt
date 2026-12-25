package com.shinmanager.app.feature.files

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafRecursiveSearchTest {
    @Test fun matchesNamesWithoutCaseSensitivity() {
        assertTrue(matchesSafSearchName("Annual_Report.PDF", "report"))
        assertTrue(matchesSafSearchName("Photos", "PHO"))
    }

    @Test fun rejectsBlankAndTooShortQueries() {
        assertFalse(matchesSafSearchName("document.txt", ""))
        assertFalse(matchesSafSearchName("document.txt", " "))
        assertFalse(matchesSafSearchName("document.txt", "d"))
    }

    @Test fun doesNotMatchUnrelatedNames() {
        assertFalse(matchesSafSearchName("notes.txt", "image"))
    }
}
