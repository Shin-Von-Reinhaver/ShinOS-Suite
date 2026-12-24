package com.shinmanager.app.core

import com.shinmanager.app.core.designsystem.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {

    @Test
    fun nullFallsBackToDefault() {
        assertEquals(ThemeMode.DEFAULT, ThemeMode.fromName(null))
    }

    @Test
    fun unknownValueFallsBackToDefault() {
        assertEquals(ThemeMode.DEFAULT, ThemeMode.fromName("NOT_A_THEME"))
    }

    @Test
    fun knownValueRoundTrips() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromName(it.name)) }
    }
}
