package com.shinmanager.app.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext

private val FuturisticDark = darkColorScheme(
    primary = Color(0xFF55E6FF),
    onPrimary = Color(0xFF061018),
    secondary = Color(0xFF9B7CFF),
    background = Color(0xFF080B12),
    onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF192235),
    onSurfaceVariant = Color(0xFFAAB7CC),
    primaryContainer = Color(0xFF004F5A),
    onPrimaryContainer = Color(0xFFA5F2FF),
    secondaryContainer = Color(0xFF24365F),
    onSecondaryContainer = Color(0xFFDCE4FF),
    surfaceContainerLowest = Color(0xFF080D1A),
    surfaceContainerLow = Color(0xFF0F1628),
    surfaceContainer = Color(0xFF151E36),
    surfaceContainerHigh = Color(0xFF192235),
    surfaceContainerHighest = Color(0xFF243154),
    outline = Color(0xFF6F7C9C),
    outlineVariant = Color(0xFF2B3A52),
)

private val MinimalistLight = lightColorScheme(
    primary = Color(0xFF00677A),
    onPrimary = Color.White,
    secondary = Color(0xFF5E35B1),
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF1A1C1E),
    surface = Color.White,
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE8EBF2),
    onSurfaceVariant = Color(0xFF444A55),
    primaryContainer = Color(0xFFC4ECF5),
    onPrimaryContainer = Color(0xFF001F26),
    secondaryContainer = Color(0xFFDCE7F5),
    onSecondaryContainer = Color(0xFF101C2B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F6F9),
    surfaceContainer = Color(0xFFEEF1F6),
    surfaceContainerHigh = Color(0xFFE8EBF2),
    surfaceContainerHighest = Color(0xFFE2E6EE),
    outline = Color(0xFF737A86),
    outlineVariant = Color(0xFFC3C8D2),
)

// Tahap 1: Glass baru berupa palet semi-gelap. Efek blur/transparansi nyata belum ada (lihat docs/feature-parity-matrix.md).
private val GlassDark = darkColorScheme(
    primary = Color(0xFF9BE7FF),
    onPrimary = Color(0xFF003543),
    secondary = Color(0xFFC3B1FF),
    background = Color(0xFF101827),
    onBackground = Color(0xFFEAF0FF),
    surface = Color(0xCC1B2740),
    onSurface = Color(0xFFEAF0FF),
    surfaceVariant = Color(0x992A3A5E),
    onSurfaceVariant = Color(0xFFC6D0EA),
    primaryContainer = Color(0xFF1F4F63),
    onPrimaryContainer = Color(0xFFCDF1FF),
    secondaryContainer = Color(0xFF33406A),
    onSecondaryContainer = Color(0xFFE2E0FF),
    surfaceContainerLowest = Color(0xFF0C1320),
    surfaceContainerLow = Color(0xFF162036),
    surfaceContainer = Color(0xFF1B2740),
    surfaceContainerHigh = Color(0xFF233253),
    surfaceContainerHighest = Color(0xFF2B3C61),
    outline = Color(0xFF8290B0),
    outlineVariant = Color(0xFF34456B),
)

private val AmoledBlack = darkColorScheme(
    primary = Color(0xFF55E6FF),
    onPrimary = Color(0xFF061018),
    secondary = Color(0xFF9B7CFF),
    background = Color.Black,
    onBackground = Color(0xFFE6E6E6),
    surface = Color.Black,
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF14181F),
    onSurfaceVariant = Color(0xFFB0B6C2),
    primaryContainer = Color(0xFF004F5A),
    onPrimaryContainer = Color(0xFFA5F2FF),
    secondaryContainer = Color(0xFF1B2433),
    onSecondaryContainer = Color(0xFFDCE4FF),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF080A0D),
    surfaceContainer = Color(0xFF0E1116),
    surfaceContainerHigh = Color(0xFF14181F),
    surfaceContainerHighest = Color(0xFF1B2029),
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFF252B35),
)

private val ShinShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun ShinManagerTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors: ColorScheme = when (mode) {
        ThemeMode.FUTURISTIC_DARK -> FuturisticDark
        ThemeMode.MINIMALIST_LIGHT -> MinimalistLight
        ThemeMode.GLASS -> GlassDark
        ThemeMode.AMOLED -> AmoledBlack
        ThemeMode.DYNAMIC ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (dark) FuturisticDark else MinimalistLight
            }
    }
    MaterialTheme(colorScheme = colors, shapes = ShinShapes, content = content)
}
