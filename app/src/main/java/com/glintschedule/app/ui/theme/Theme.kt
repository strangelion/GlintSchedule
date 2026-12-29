package com.glintschedule.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.glintschedule.app.data.prefs.AppThemeMode
import com.glintschedule.app.data.prefs.SystemUiStyle
import com.glintschedule.app.data.prefs.ThemePrefs

/**
 * Custom non-Google minimalist palette:
 * - Porcelain Light (极简瓷白)
 * - Obsidian Dark (曜石暗黑)
 */
data class PureColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardSubtle: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val warning: Color,
    val cardRadius: Dp = 18.dp
)

private val PorcelainLight = PureColors(
    isDark = false,
    canvas = Color(0xFFF4F6F9),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFF8FAFC),
    border = Color(0xFFE6EBF2),
    accent = Color(0xFF1D63ED),
    accentSoft = Color(0xFFEEF4FF),
    textPrimary = Color(0xFF141923),
    textSecondary = Color(0xFF667385),
    textMuted = Color(0xFF94A0B2),
    danger = Color(0xFFE04848),
    dangerSoft = Color(0xFFFEEFEF),
    success = Color(0xFF1D9A6C),
    warning = Color(0xFFD9822B)
)

private val ObsidianDark = PureColors(
    isDark = true,
    canvas = Color(0xFF0C0F14),
    card = Color(0xFF151A22),
    cardSubtle = Color(0xFF1B222C),
    border = Color(0xFF242D3A),
    accent = Color(0xFF4D8BFF),
    accentSoft = Color(0xFF1A2842),
    textPrimary = Color(0xFFF0F4F8),
    textSecondary = Color(0xFF8B98AA),
    textMuted = Color(0xFF5D6A7B),
    danger = Color(0xFFFF6B6B),
    dangerSoft = Color(0xFF2E1A1E),
    success = Color(0xFF34C38F),
    warning = Color(0xFFF0A64D)
)

private val HyperOsLight = PorcelainLight.copy(
    canvas = Color(0xFFF7F7F7),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFF2F4F7),
    border = Color(0xFFE8ECF0),
    accent = Color(0xFF3482FF),
    accentSoft = Color(0xFFEBF3FF),
    cardRadius = 22.dp
)

private val HyperOsDark = ObsidianDark.copy(
    canvas = Color(0xFF000000),
    card = Color(0xFF18181A),
    cardSubtle = Color(0xFF222226),
    border = Color(0xFF2C2C32),
    accent = Color(0xFF4B91FF),
    accentSoft = Color(0xFF1A2842),
    cardRadius = 22.dp
)

private val ColorOsLight = PorcelainLight.copy(
    canvas = Color(0xFFF5F7FA),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFEEF3F8),
    border = Color(0xFFE2E9F0),
    accent = Color(0xFF0A7CFF),
    accentSoft = Color(0xFFE8F3FF),
    success = Color(0xFF00B578),
    cardRadius = 20.dp
)

private val ColorOsDark = ObsidianDark.copy(
    canvas = Color(0xFF0A0D12),
    card = Color(0xFF151A22),
    cardSubtle = Color(0xFF1D2430),
    border = Color(0xFF263040),
    accent = Color(0xFF3B9BFF),
    accentSoft = Color(0xFF17273E),
    success = Color(0xFF1ED094),
    cardRadius = 20.dp
)

private val OriginOsLight = PorcelainLight.copy(
    canvas = Color(0xFFF5F6FA),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFEFF1F7),
    border = Color(0xFFE4E7F0),
    accent = Color(0xFF415FFF),
    accentSoft = Color(0xFFECEFFF),
    cardRadius = 18.dp
)

private val OriginOsDark = ObsidianDark.copy(
    canvas = Color(0xFF0B0D14),
    card = Color(0xFF151824),
    cardSubtle = Color(0xFF1D2130),
    border = Color(0xFF292E42),
    accent = Color(0xFF647DFF),
    accentSoft = Color(0xFF1B2140),
    cardRadius = 18.dp
)

private val OneUiLight = PorcelainLight.copy(
    canvas = Color(0xFFF6F6F8),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFEFEFF3),
    border = Color(0xFFE5E5EA),
    accent = Color(0xFF0381FE),
    accentSoft = Color(0xFFE8F3FF),
    cardRadius = 26.dp
)

private val OneUiDark = ObsidianDark.copy(
    canvas = Color(0xFF000000),
    card = Color(0xFF171719),
    cardSubtle = Color(0xFF212124),
    border = Color(0xFF2D2D32),
    accent = Color(0xFF3E9BFF),
    accentSoft = Color(0xFF16273B),
    cardRadius = 26.dp
)

private val IosLight = PorcelainLight.copy(
    canvas = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFEFEFF4),
    border = Color(0xFFE5E5EA),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0xFFE5F1FF),
    cardRadius = 16.dp
)

private val IosDark = ObsidianDark.copy(
    canvas = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    cardSubtle = Color(0xFF2C2C2E),
    border = Color(0xFF38383A),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0xFF152942),
    cardRadius = 16.dp
)

private fun paletteFor(style: SystemUiStyle, useDark: Boolean): PureColors = when (style) {
    SystemUiStyle.GLINT -> if (useDark) ObsidianDark else PorcelainLight
    SystemUiStyle.HYPEROS -> if (useDark) HyperOsDark else HyperOsLight
    SystemUiStyle.COLOROS -> if (useDark) ColorOsDark else ColorOsLight
    SystemUiStyle.ORIGINOS -> if (useDark) OriginOsDark else OriginOsLight
    SystemUiStyle.ONEUI -> if (useDark) OneUiDark else OneUiLight
    SystemUiStyle.IOS -> if (useDark) IosDark else IosLight
}

val LocalPureColors = staticCompositionLocalOf { PorcelainLight }

private fun PureColors.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = accentSoft,
        onPrimaryContainer = accent,
        secondary = accent,
        secondaryContainer = cardSubtle,
        onSecondaryContainer = textPrimary,
        tertiaryContainer = Color(0xFF2C2618),
        onTertiaryContainer = Color(0xFFF5C97B),
        background = canvas,
        onBackground = textPrimary,
        surface = card,
        onSurface = textPrimary,
        surfaceVariant = cardSubtle,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = Color(0xFF1A212E),
        surfaceContainerHighest = cardSubtle,
        outline = Color(0xFF334155),
        outlineVariant = border,
        error = danger,
        errorContainer = dangerSoft,
        onErrorContainer = danger
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = accentSoft,
        onPrimaryContainer = accent,
        secondary = accent,
        secondaryContainer = cardSubtle,
        onSecondaryContainer = textPrimary,
        tertiaryContainer = Color(0xFFFFF4DC),
        onTertiaryContainer = Color(0xFF9A6408),
        background = canvas,
        onBackground = textPrimary,
        surface = card,
        onSurface = textPrimary,
        surfaceVariant = cardSubtle,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAFBFD),
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = Color(0xFFF1F5F9),
        outline = Color(0xFFCBD5E1),
        outlineVariant = border,
        error = danger,
        errorContainer = dangerSoft,
        onErrorContainer = danger
    )
}

/** Refined calm hues tailored for translucent course blocks with crisp left stripes */
val CourseColorPalette = listOf(
    "#2563EB", "#0D9488", "#D97706", "#7C3AED",
    "#E11D48", "#0284C7", "#4F46E5", "#16A34A",
    "#C026D3", "#EA580C", "#475569", "#059669"
)

fun parseCourseColor(hex: String, fallback: Color = Color(0xFF2563EB)): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

@Composable
fun GlintScheduleTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val systemStyle by ThemePrefs.systemStyle.collectAsState()
    val accentOverrideHex by ThemePrefs.accentColorHex.collectAsState()
    val canvasOverrideHex by ThemePrefs.customCanvasHex.collectAsState()
    val baseColors = paletteFor(systemStyle, useDark)
    val customAccent = accentOverrideHex?.let { hex ->
        runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
    }
    val customCanvas = canvasOverrideHex?.let { hex ->
        runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
    }
    val pureColors = baseColors.copy(
        accent = customAccent ?: baseColors.accent,
        accentSoft = customAccent?.copy(alpha = if (useDark) 0.22f else 0.12f) ?: baseColors.accentSoft,
        canvas = customCanvas ?: baseColors.canvas
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(LocalPureColors provides pureColors) {
        MaterialTheme(
            colorScheme = pureColors.toMaterialColorScheme(),
            content = content
        )
    }
}
