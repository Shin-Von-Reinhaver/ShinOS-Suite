package id.shinlaunch

import id.shinlaunch.domain.LauncherSettings
import id.shinlaunch.domain.MotionStyle
import id.shinlaunch.domain.SettingsCodec
import id.shinlaunch.domain.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CyberThemeTest {
    private fun preset(name: String) = ThemePresets.all.first { it.name == name }

    @Test
    fun presetsApplyAmoledAndDynamicFlags() {
        val cyan = ThemePresets.apply(LauncherSettings(), preset("AMOLED Cyan"))
        assertTrue(cyan.amoled)
        assertEquals(0.8f, cyan.glowStrength, 0f)
        assertFalse(cyan.dynamicColor)
        val dynamic = ThemePresets.apply(cyan, preset("Wallpaper Dinamis"))
        assertTrue(dynamic.dynamicColor)
        assertFalse(dynamic.amoled)
        assertFalse(ThemePresets.resetTheme(cyan).amoled)
    }

    @Test
    fun motionAndAmoledSurviveCodecRoundTrip() {
        val s = LauncherSettings(motionStyle = MotionStyle.CYBERPUNK, amoled = true)
        assertEquals(s, SettingsCodec.fromMap(SettingsCodec.toMap(s)))
    }
}
