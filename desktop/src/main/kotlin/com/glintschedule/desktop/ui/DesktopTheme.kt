package com.glintschedule.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class DesktopPalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val subtle: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

private val LightPalette = DesktopPalette(
    isDark = false,
    canvas = Color(0xFFF3F6FB),
    card = Color(0xFFFFFFFF),
    subtle = Color(0xFFE9EFF8),
    border = Color(0xFFD8E2F0),
    textPrimary = Color(0xFF142033),
    textSecondary = Color(0xFF475872),
    textMuted = Color(0xFF7B8CA6),
    accent = Color(0xFF2563EB),
    accentSoft = Color(0xFFE3EDFF),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626)
)

private val DarkPalette = DesktopPalette(
    isDark = true,
    canvas = Color(0xFF0E1420),
    card = Color(0xFF161F2E),
    subtle = Color(0xFF1F2B3F),
    border = Color(0xFF2B3952),
    textPrimary = Color(0xFFE8EEF8),
    textSecondary = Color(0xFF9FB0CA),
    textMuted = Color(0xFF6B7F9E),
    accent = Color(0xFF60A5FA),
    accentSoft = Color(0xFF1C355E),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171)
)

val LocalDesktopColors = staticCompositionLocalOf { LightPalette }

@Composable
fun DesktopTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.canvas,
            surface = palette.card,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.canvas,
            surface = palette.card,
            error = palette.danger
        )
    }
    CompositionLocalProvider(LocalDesktopColors provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
fun DesktopCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDesktopColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor ?: c.card,
        border = BorderStroke(1.dp, borderColor ?: c.border)
    ) {
        Column(content = content)
    }
}

@Composable
fun DesktopPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentOverride: Color? = null
) {
    val c = LocalDesktopColors.current
    val accent = accentOverride ?: c.accent
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else c.subtle)
            .border(1.dp, if (selected) accent else c.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else c.textSecondary,
            maxLines = 1
        )
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF5B8FB9)): Color {
    return runCatching {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLong(16)
        when (clean.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    }.getOrDefault(fallback)
}
