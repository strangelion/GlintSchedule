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
import androidx.core.view.WindowCompat
import com.glintschedule.app.data.prefs.AppThemeMode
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
    val warning: Color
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
        outline = border,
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
        outline = border,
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
    val accentOverrideHex by ThemePrefs.accentColorHex.collectAsState()
    val canvasOverrideHex by ThemePrefs.customCanvasHex.collectAsState()
    val baseColors = if (useDark) ObsidianDark else PorcelainLight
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
