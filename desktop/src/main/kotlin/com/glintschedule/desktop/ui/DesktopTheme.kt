package com.glintschedule.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.data.DesktopGlassStyle
import com.glintschedule.desktop.data.DesktopWindowEffect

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
    canvas = Color(0xFFF1F5FC),
    card = Color(0xFFFFFFFF),
    subtle = Color(0xFFE7EEF8),
    border = Color(0xFFD6E1F0),
    textPrimary = Color(0xFF132035),
    textSecondary = Color(0xFF475872),
    textMuted = Color(0xFF7B8CA6),
    accent = Color(0xFF2563EB),
    accentSoft = Color(0xFFE1ECFF),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626)
)

private val DarkPalette = DesktopPalette(
    isDark = true,
    canvas = Color(0xFF0C121E),
    card = Color(0xFF151E2E),
    subtle = Color(0xFF1E2A3F),
    border = Color(0xFF2A3952),
    textPrimary = Color(0xFFE8EEF8),
    textSecondary = Color(0xFF9FB0CA),
    textMuted = Color(0xFF6B7F9E),
    accent = Color(0xFF60A5FA),
    accentSoft = Color(0xFF1B345E),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171)
)

val LocalDesktopColors = staticCompositionLocalOf { LightPalette }
val LocalDesktopWindowEffect = staticCompositionLocalOf { DesktopWindowEffect.LIQUID_GLASS }
val LocalDesktopGlassStyle = staticCompositionLocalOf { DesktopGlassStyle.STANDARD_LIQUID }

@Composable
fun DesktopTheme(
    dark: Boolean,
    windowEffect: DesktopWindowEffect = DesktopWindowEffect.LIQUID_GLASS,
    glassStyle: DesktopGlassStyle = DesktopGlassStyle.STANDARD_LIQUID,
    content: @Composable () -> Unit
) {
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
    CompositionLocalProvider(
        LocalDesktopColors provides palette,
        LocalDesktopWindowEffect provides windowEffect,
        LocalDesktopGlassStyle provides glassStyle
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

fun desktopGlassRimBrush(isDark: Boolean, style: DesktopGlassStyle): Brush = when (style) {
    DesktopGlassStyle.PRISM_RAINBOW -> Brush.linearGradient(
        listOf(
            Color(0xFF38BDF8).copy(alpha = if (isDark) 0.65f else 0.72f),
            Color(0xFFE879F9).copy(alpha = if (isDark) 0.56f else 0.54f),
            Color(0xFFFBBF24).copy(alpha = if (isDark) 0.60f else 0.60f),
            Color(0xFF60A5FA).copy(alpha = if (isDark) 0.66f else 0.68f)
        )
    )
    DesktopGlassStyle.CLEAR_DROPLET -> Brush.linearGradient(
        if (isDark) listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.26f))
        else listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.40f), Color(0xFF93C5FD).copy(alpha = 0.60f))
    )
    DesktopGlassStyle.FROSTED_JELLY -> Brush.linearGradient(
        if (isDark) listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))
        else listOf(Color.White.copy(alpha = 0.78f), Color(0xFFCFD9E8).copy(alpha = 0.52f))
    )
    DesktopGlassStyle.STANDARD_LIQUID -> Brush.linearGradient(
        if (isDark) listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.16f))
        else listOf(Color.White.copy(alpha = 0.94f), Color.White.copy(alpha = 0.36f), Color(0xFFB5C7DF).copy(alpha = 0.56f))
    )
}

fun desktopGlassSheenBrush(isDark: Boolean): Brush = Brush.verticalGradient(
    if (isDark) listOf(Color.White.copy(alpha = 0.07f), Color.Transparent)
    else listOf(Color.White.copy(alpha = 0.44f), Color.Transparent)
)

/**
 * Static zero-CPU ambient light mesh rendered behind Liquid Glass cards & floating sidebar.
 */
@Composable
fun DesktopGlassBackdrop(modifier: Modifier = Modifier) {
    val c = LocalDesktopColors.current
    val effect = LocalDesktopWindowEffect.current
    val alphaScale = when (effect) {
        DesktopWindowEffect.NONE -> 0f
        DesktopWindowEffect.MICA -> 0.55f
        DesktopWindowEffect.MICA_ALT -> 1.15f
        DesktopWindowEffect.ACRYLIC -> 0.85f
        DesktopWindowEffect.LIQUID_GLASS -> 1.0f
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        if (alphaScale > 0f) {
            val orb1Color = Color(0xFF3B82F6)
            val orb1Alpha = ((if (c.isDark) 0.24f else 0.18f) * alphaScale).coerceAtMost(0.45f)
            val orb2Color = if (effect == DesktopWindowEffect.MICA_ALT) Color(0xFFA855F7) else Color(0xFF06B6D4)
            val orb2Alpha = ((if (c.isDark) 0.20f else 0.16f) * alphaScale).coerceAtMost(0.42f)
            val orb3Color = Color(0xFF8B5CF6)
            val orb3Alpha = ((if (c.isDark) 0.18f else 0.13f) * alphaScale).coerceAtMost(0.40f)

            Box(
                modifier = Modifier
                    .size(540.dp)
                    .offset(x = (-140).dp, y = (-120).dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            0f to orb1Color.copy(alpha = orb1Alpha),
                            0.35f to orb1Color.copy(alpha = orb1Alpha * 0.55f),
                            0.7f to orb1Color.copy(alpha = orb1Alpha * 0.16f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(520.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 150.dp, y = 20.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            0f to orb2Color.copy(alpha = orb2Alpha),
                            0.35f to orb2Color.copy(alpha = orb2Alpha * 0.55f),
                            0.7f to orb2Color.copy(alpha = orb2Alpha * 0.16f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(560.dp)
                    .align(Alignment.BottomCenter)
                    .offset(x = (-90).dp, y = 180.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            0f to orb3Color.copy(alpha = orb3Alpha),
                            0.35f to orb3Color.copy(alpha = orb3Alpha * 0.55f),
                            0.7f to orb3Color.copy(alpha = orb3Alpha * 0.16f),
                            1f to Color.Transparent
                        )
                    )
            )
        }
    }
}

@Composable
fun DesktopCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDesktopColors.current
    val effect = LocalDesktopWindowEffect.current
    val glassStyle = LocalDesktopGlassStyle.current
    val glass = effect != DesktopWindowEffect.NONE
    val shape = RoundedCornerShape(cornerRadius)

    val fill = backgroundColor ?: when (effect) {
        DesktopWindowEffect.NONE -> c.card
        DesktopWindowEffect.ACRYLIC -> if (c.isDark) Color(0xFF161F2E).copy(alpha = 0.68f) else Color.White.copy(alpha = 0.72f)
        DesktopWindowEffect.MICA -> if (c.isDark) Color(0xFF181D27).copy(alpha = 0.88f) else Color(0xFFFCFDFF).copy(alpha = 0.90f)
        DesktopWindowEffect.MICA_ALT -> if (c.isDark) Color(0xFF1E1A30).copy(alpha = 0.78f) else Color(0xFFF9F7FF).copy(alpha = 0.84f)
        DesktopWindowEffect.LIQUID_GLASS -> {
            val a = when (glassStyle) {
                DesktopGlassStyle.CLEAR_DROPLET -> if (c.isDark) 0.56f else 0.64f
                DesktopGlassStyle.STANDARD_LIQUID -> if (c.isDark) 0.72f else 0.78f
                DesktopGlassStyle.FROSTED_JELLY -> if (c.isDark) 0.84f else 0.88f
                DesktopGlassStyle.PRISM_RAINBOW -> if (c.isDark) 0.64f else 0.70f
            }
            if (c.isDark) Color(0xFF161F2E).copy(alpha = a) else Color.White.copy(alpha = a)
        }
    }

    val stroke = when {
        borderColor != null -> BorderStroke(1.dp, borderColor)
        effect == DesktopWindowEffect.LIQUID_GLASS -> BorderStroke(1.dp, desktopGlassRimBrush(c.isDark, glassStyle))
        glass -> BorderStroke(0.9.dp, desktopGlassRimBrush(c.isDark, DesktopGlassStyle.STANDARD_LIQUID))
        else -> BorderStroke(1.dp, c.border)
    }

    Surface(
        modifier = modifier.then(
            if (glass && backgroundColor == null) Modifier.shadow(
                elevation = if (c.isDark) 10.dp else 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (c.isDark) 0.34f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (c.isDark) 0.28f else 0.06f)
            ) else Modifier
        ),
        shape = shape,
        color = fill,
        border = stroke
    ) {
        Column(
            modifier = if (glass && backgroundColor == null) Modifier.background(desktopGlassSheenBrush(c.isDark)) else Modifier,
            content = content
        )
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
    val effect = LocalDesktopWindowEffect.current
    val glassStyle = LocalDesktopGlassStyle.current
    val glass = effect != DesktopWindowEffect.NONE
    val accent = accentOverride ?: c.accent
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = if (c.isDark) 0.22f else 0.14f) else c.subtle.copy(alpha = if (glass) 0.68f else 1f))
            .border(
                width = 1.dp,
                brush = if (selected) SolidColor(accent) else if (glass) desktopGlassRimBrush(c.isDark, glassStyle) else SolidColor(c.border),
                shape = shape
            )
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

@Composable
fun DesktopPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color? = null
) {
    val c = LocalDesktopColors.current
    val bg = containerColor ?: c.accent
    val shape = RoundedCornerShape(11.dp)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.48f)
            .clip(shape)
            .background(Brush.linearGradient(listOf(bg, bg.copy(alpha = 0.88f))))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
fun DesktopGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tint: Color? = null
) {
    val c = LocalDesktopColors.current
    val effect = LocalDesktopWindowEffect.current
    val glassStyle = LocalDesktopGlassStyle.current
    val glass = effect != DesktopWindowEffect.NONE
    val fg = tint ?: c.textPrimary
    val shape = RoundedCornerShape(11.dp)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(if (glass) c.card.copy(alpha = if (c.isDark) 0.56f else 0.72f) else c.card)
            .border(
                width = 1.dp,
                brush = if (tint != null) SolidColor(tint.copy(alpha = 0.45f)) else if (glass) desktopGlassRimBrush(c.isDark, glassStyle) else SolidColor(c.border),
                shape = shape
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text = text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
fun DesktopIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val c = LocalDesktopColors.current
    val effect = LocalDesktopWindowEffect.current
    val glassStyle = LocalDesktopGlassStyle.current
    val glass = effect != DesktopWindowEffect.NONE
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(shape)
            .background(if (glass) c.card.copy(alpha = if (c.isDark) 0.54f else 0.70f) else c.card)
            .border(
                width = 0.9.dp,
                brush = if (glass) desktopGlassRimBrush(c.isDark, glassStyle) else SolidColor(c.border),
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint ?: c.textPrimary, modifier = Modifier.size(17.dp))
    }
}

@Composable
fun DesktopSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalDesktopColors.current
    val effect = LocalDesktopWindowEffect.current
    val glassStyle = LocalDesktopGlassStyle.current
    val glass = effect != DesktopWindowEffect.NONE
    val count = items.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    val trackShape = RoundedCornerShape(12.dp)
    val pillShape = RoundedCornerShape(9.dp)

    BoxWithConstraints(
        modifier = modifier
            .clip(trackShape)
            .background(c.subtle.copy(alpha = if (glass) 0.70f else 1f))
            .then(if (glass) Modifier.border(0.8.dp, desktopGlassRimBrush(c.isDark, glassStyle), trackShape) else Modifier)
            .padding(3.dp)
    ) {
        val segWidth = maxWidth / count
        val pillOffset by animateDpAsState(
            targetValue = segWidth * safeIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f)
        )
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segWidth)
                .height(30.dp)
                .clip(pillShape)
                .background(if (glass) (if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.90f)) else c.card)
                .border(0.7.dp, if (glass) desktopGlassRimBrush(c.isDark, glassStyle) else SolidColor(c.border), pillShape)
        )
        Row {
            items.forEachIndexed { idx, label ->
                val active = idx == safeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) c.textPrimary else c.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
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
