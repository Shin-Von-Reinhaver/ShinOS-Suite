package id.shinlaunch.ui

import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.shinlaunch.domain.IconShape
import id.shinlaunch.domain.LauncherSettings
import id.shinlaunch.domain.MotionStyle
import id.shinlaunch.domain.ThemeMode
import kotlin.math.roundToInt

/**
 * ShinOS visual system.
 *
 * Centralizes design decisions while keeping user-configurable launcher settings,
 * wallpaper contrast, animation preferences and icon geometry intact.
 */
object ShinPalette {
    val Canvas = Color(0xFF04060C)
    val Surface = Color(0xFF0C1120)
    val SurfaceElevated = Color(0xFF141C30)
    val SurfaceHighest = Color(0xFF1D2842)
    val ElectricCyan = Color(0xFF55E6FF)
    val NeonViolet = Color(0xFF9B7CFF)
    val TextPrimary = Color(0xFFF4F7FF)
    val TextSecondary = Color(0xFFAAB7CC)
    val Outline = Color(0xFF2B3A52)
    val Error = Color(0xFFFF7185)
    val Success = Color(0xFF65E6B1)
}

object ShinMetrics {
    val Space1 = 4.dp
    val Space2 = 8.dp
    val Space3 = 12.dp
    val Space4 = 16.dp
    val Space5 = 20.dp
    val Space6 = 24.dp
    val Space8 = 32.dp
    val CardRadius = 24.dp
    val ControlRadius = 16.dp
    val MinimumTouchTarget = 48.dp
}

/** Gaya turunan dari pengaturan yang dipakai di seluruh UI. */
class ShinStyle(
    val settings: LauncherSettings,
    val cardColor: Color,
    val cardShape: Shape,
    val textOnWallpaper: Color,
    val reduceMotion: Boolean,
    val dark: Boolean,
) {
    /** Durasi animasi mengikuti kecepatan pengaturan; 0 bila Reduce Motion aktif. */
    fun ms(base: Int): Int = if (reduceMotion) 0 else (base / settings.animationSpeed).roundToInt()

    fun iconShape(): Shape = when (settings.iconShape) {
        IconShape.CIRCLE -> CircleShape
        IconShape.SQUIRCLE -> RoundedCornerShape(30)
        IconShape.ROUNDED -> RoundedCornerShape(22)
        IconShape.SQUARE -> RoundedCornerShape(6.dp)
    }

    /** Permukaan transparan untuk elemen yang melayang di atas wallpaper. */
    fun glass(alpha: Float = 0.82f): Color =
        (if (dark) ShinPalette.SurfaceElevated else Color.White).copy(alpha = alpha)
}

/** Tepi neon gradasi; kembali ke garis tipis biasa bila glow 0. */
@Composable
fun Modifier.shinEdge(shape: Shape): Modifier {
    val glow = LocalShin.current.settings.glowStrength
    val colors = MaterialTheme.colorScheme
    val outline = colors.outlineVariant.copy(alpha = 0.72f)
    if (glow <= 0f) return border(1.dp, outline, shape)
    return border(
        width = 1.dp + (glow * 0.75f).dp,
        brush = Brush.linearGradient(
            listOf(colors.primary.copy(alpha = glow), outline, colors.secondary.copy(alpha = glow)),
        ),
        shape = shape,
    )
}

val LocalShin = staticCompositionLocalOf<ShinStyle> { error("ShinStyle belum disediakan") }

private val ShinTypography = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val ShinShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun ShinTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val ctx = LocalContext.current
    val accent = Color(settings.accentColor)
    val onAccent = if (accent.luminance() > 0.5f) Color(0xFF071018) else Color(0xFF061018)

    val baseScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.20f),
            onPrimaryContainer = ShinPalette.TextPrimary,
            secondary = ShinPalette.NeonViolet,
            onSecondary = Color(0xFF100B20),
            secondaryContainer = ShinPalette.NeonViolet.copy(alpha = 0.20f),
            onSecondaryContainer = ShinPalette.TextPrimary,
            tertiary = ShinPalette.ElectricCyan,
            onTertiary = Color(0xFF061018),
            background = ShinPalette.Canvas,
            onBackground = ShinPalette.TextPrimary,
            surface = ShinPalette.Surface,
            onSurface = ShinPalette.TextPrimary,
            surfaceVariant = ShinPalette.SurfaceElevated,
            onSurfaceVariant = ShinPalette.TextSecondary,
            surfaceTint = accent,
            surfaceContainerLow = ShinPalette.Surface,
            surfaceContainer = ShinPalette.SurfaceElevated,
            surfaceContainerHigh = ShinPalette.SurfaceHighest,
            outline = ShinPalette.Outline,
            outlineVariant = ShinPalette.Outline.copy(alpha = 0.62f),
            error = ShinPalette.Error,
            onError = Color(0xFF24050B),
        )
        else -> lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF111827),
            secondary = Color(0xFF6750A4),
            onSecondary = Color.White,
            tertiary = Color(0xFF006B78),
            onTertiary = Color.White,
            background = Color(0xFFF5F7FC),
            onBackground = Color(0xFF111827),
            surface = Color.White,
            onSurface = Color(0xFF111827),
            surfaceVariant = Color(0xFFE9EEF6),
            onSurfaceVariant = Color(0xFF4D5A6D),
            outline = Color(0xFF8793A5),
            outlineVariant = Color(0xFFD7DFEA),
            error = Color(0xFFB3261E),
        )
    }

    val scheme = if (dark && settings.amoled) {
        baseScheme.copy(background = Color.Black, surface = Color.Black)
    } else {
        baseScheme
    }

    // Dibaca saat tema dikomposisi; cukup untuk gaya Adaptif tanpa receiver tambahan.
    val saveBattery = settings.motionStyle == MotionStyle.ADAPTIVE &&
        ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

    val systemScaleZero = runCatching {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val radius = settings.cornerRadiusDp.dp
    val style = ShinStyle(
        settings = settings,
        cardColor = scheme.surface.copy(alpha = settings.cardOpacity),
        cardShape = RoundedCornerShape(radius),
        textOnWallpaper = if (settings.customTextColor != 0L) Color(settings.customTextColor) else Color.White,
        reduceMotion = settings.reduceMotion || systemScaleZero || saveBattery,
        dark = dark,
    )

    MaterialTheme(colorScheme = scheme, typography = ShinTypography, shapes = ShinShapes.copy(
                medium = RoundedCornerShape(settings.cornerRadiusDp.dp),
                large = RoundedCornerShape(settings.cornerRadiusDp.dp),
            )) {
        CompositionLocalProvider(
            LocalShin provides style,
            LocalContentColor provides scheme.onBackground,
            content = content,
        )
    }
}
