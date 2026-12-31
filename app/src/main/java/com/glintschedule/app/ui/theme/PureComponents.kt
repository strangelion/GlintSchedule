package com.glintschedule.app.ui.theme

import android.os.Build
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val LocalHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Static zero-CPU ambient light mesh rendered behind Liquid Glass cards & floating capsule dock.
 * No animation loops -> 0% idle battery drain.
 */
@Composable
fun PureGlassBackdrop(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val effect by ThemePrefs.windowEffect.collectAsState()
    val alphaScale = when {
        !enabled || effect == WindowEffectMode.NONE -> 0f
        effect == WindowEffectMode.MICA -> 0.55f
        effect == WindowEffectMode.MICA_ALT -> 1.2f
        effect == WindowEffectMode.ACRYLIC -> 0.88f
        else -> 1.0f
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        if (alphaScale > 0f) {
            val orb1Color = Color(0xFF3B82F6)
            val orb1Alpha = ((if (colors.isDark) 0.22f else 0.16f) * alphaScale).coerceAtMost(0.45f)
            val orb2Color = if (effect == WindowEffectMode.MICA_ALT) Color(0xFFA855F7) else Color(0xFF06B6D4)
            val orb2Alpha = ((if (colors.isDark) 0.18f else 0.14f) * alphaScale).coerceAtMost(0.42f)
            val orb3Color = Color(0xFF8B5CF6)
            val orb3Alpha = ((if (colors.isDark) 0.18f else 0.11f) * alphaScale).coerceAtMost(0.40f)

            Box(
                modifier = Modifier
                    .size(340.dp)
                    .offset(x = (-90).dp, y = (-70).dp)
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
                    .size(360.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 120.dp, y = 90.dp)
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
                    .size(360.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-70).dp, y = 110.dp)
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
fun PureCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    cornerRadius: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPureColors.current
    val effect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val glass = effect != WindowEffectMode.NONE
    val shape = RoundedCornerShape(cornerRadius ?: colors.cardRadius)

    val fill = backgroundColor ?: when (effect) {
        WindowEffectMode.NONE -> colors.card
        WindowEffectMode.ACRYLIC -> if (colors.isDark) Color(0xFF171E2A).copy(alpha = 0.66f) else Color.White.copy(alpha = 0.70f)
        WindowEffectMode.MICA -> if (colors.isDark) Color(0xFF191D26).copy(alpha = 0.86f) else Color(0xFFFCFDFF).copy(alpha = 0.88f)
        WindowEffectMode.MICA_ALT -> if (colors.isDark) Color(0xFF1E1A2E).copy(alpha = 0.78f) else Color(0xFFF9F7FF).copy(alpha = 0.82f)
        WindowEffectMode.LIQUID_GLASS -> {
            val alpha = when (glassStyle) {
                LiquidGlassStyle.CLEAR_DROPLET -> if (colors.isDark) 0.56f else 0.62f
                LiquidGlassStyle.STANDARD_LIQUID -> if (colors.isDark) 0.72f else 0.76f
                LiquidGlassStyle.FROSTED_JELLY -> if (colors.isDark) 0.82f else 0.86f
                LiquidGlassStyle.PRISM_RAINBOW -> if (colors.isDark) 0.62f else 0.68f
            }
            if (colors.isDark) Color(0xFF171E2A).copy(alpha = alpha) else Color.White.copy(alpha = alpha)
        }
    }

    val borderStroke = when {
        borderColor != null -> BorderStroke(1.dp, borderColor)
        effect == WindowEffectMode.LIQUID_GLASS -> BorderStroke(width = 1.dp, brush = liquidGlassRimBrush(colors.isDark, glassStyle))
        glass -> BorderStroke(width = 0.9.dp, brush = liquidGlassRimBrush(colors.isDark, LiquidGlassStyle.STANDARD_LIQUID))
        else -> BorderStroke(1.dp, colors.border)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable { onClick() } else Modifier),
        shape = shape,
        color = fill,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark)) else Modifier,
            content = content
        )
    }
}

@Composable
fun PureSectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textSecondary,
        letterSpacing = 0.3.sp,
        modifier = modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
fun PureHeaderBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    titleContent: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalPureColors.current
    val effect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val glass = effect != WindowEffectMode.NONE
    val hazeState = LocalHazeState.current
    val blurDp = when (effect) {
        WindowEffectMode.ACRYLIC -> 22.dp
        WindowEffectMode.MICA -> 14.dp
        WindowEffectMode.MICA_ALT -> 18.dp
        WindowEffectMode.LIQUID_GLASS -> glassStyle.blurDp.dp.coerceAtLeast(10.dp)
        WindowEffectMode.NONE -> 0.dp
    }
    val tintColor = when (effect) {
        WindowEffectMode.MICA_ALT -> if (colors.isDark) Color(0xFF1D1830).copy(alpha = 0.72f) else Color(0xFFF6F4FF).copy(alpha = 0.74f)
        WindowEffectMode.MICA -> colors.canvas.copy(alpha = 0.84f)
        WindowEffectMode.ACRYLIC -> colors.canvas.copy(alpha = 0.56f)
        else -> colors.canvas.copy(alpha = 0.65f)
    }
    val bgMod = if (glass && hazeState != null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = colors.canvas,
                tint = HazeTint(tintColor),
                blurRadius = blurDp,
                noiseFactor = 0.03f
            )
        )
    } else {
        Modifier.background(if (glass) tintColor else colors.canvas)
    }

    val isShortLandscape = LocalWindowLayoutInfo.current.isShortLandscape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(bgMod)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isShortLandscape) 46.dp else 54.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                PureIconActionButton(
                    icon = GlintIcons.Back,
                    contentDescription = "返回",
                    onClick = onBack
                )
                Spacer(Modifier.width(10.dp))
            }
            if (titleContent != null) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    content = titleContent
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
        HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = if (glass) 0.45f else 0.7f))
    }
}

@Composable
fun PureIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = LocalPureColors.current.textPrimary,
    containerColor: Color? = null
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val hazeState = LocalHazeState.current
    val shape = RoundedCornerShape(11.dp)
    val bg = containerColor ?: if (glass) colors.card.copy(alpha = if (colors.isDark) 0.56f else 0.68f) else colors.card
    val rimBrush = if (glass) liquidGlassRimBrush(colors.isDark, glassStyle) else Brush.linearGradient(listOf(colors.border, colors.border))
    val hazeMod = if (glass && hazeState != null && containerColor == null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = colors.canvas,
                tint = HazeTint(bg),
                blurRadius = 14.dp,
                noiseFactor = 0.02f
            )
        )
    } else Modifier.background(bg)

    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(shape)
            .then(hazeMod)
            .then(if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark)) else Modifier)
            .border(if (glass) 0.9.dp else 1.dp, rimBrush, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun PureSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val count = items.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    val trackShape = RoundedCornerShape(13.dp)
    val pillShape = RoundedCornerShape(10.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(
                if (colors.isDark) colors.cardSubtle.copy(alpha = if (glass) 0.65f else 1f)
                else Color(0xFFE7EDF5).copy(alpha = if (glass) 0.66f else 1f)
            )
            .then(
                if (glass) Modifier.border(0.7.dp, liquidGlassRimBrush(colors.isDark, glassStyle), trackShape)
                else Modifier
            )
            .padding(3.dp)
    ) {
        val segWidth = maxWidth / count
        val pillOffset by animateDpAsState(
            targetValue = segWidth * safeIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            label = "segmented_glass_pill"
        )
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segWidth)
                .height(30.dp)
                .clip(pillShape)
                .background(
                    if (glass) {
                        if (colors.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.88f)
                    } else colors.card
                )
                .then(
                    if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark))
                    else Modifier
                )
                .border(
                    width = 0.7.dp,
                    brush = if (glass) liquidGlassRimBrush(colors.isDark, glassStyle)
                    else Brush.linearGradient(listOf(colors.border, colors.border)),
                    shape = pillShape
                )
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { idx, label ->
                val selected = idx == safeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(pillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun PureSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.accentSoft else colors.cardSubtle.copy(alpha = 0.85f))
            .border(1.dp, if (selected) colors.accent else colors.border, shape)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.accent else colors.textSecondary,
            maxLines = 1
        )
    }
}

data class PureDockItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Real Liquid Glass floating capsule bottom bar powered by Chris Banes' Haze live backdrop blur,
 * featuring a crystalline specular refraction rim and a spring-animated sliding active pill.
 */
@Composable
fun PureBottomDock(
    items: List<PureDockItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()

    if (glass) {
        LiquidGlassBottomDock(
            items = items,
            selectedRoute = selectedRoute,
            onSelect = onSelect,
            modifier = modifier,
            hazeState = hazeState,
            backdropLayer = LocalBackdropLayer.current
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(colors.card)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 0.8.dp, color = colors.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.route == selectedRoute
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clickable { onSelect(item.route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (selected) colors.accent else colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.accent else colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PureLabeledActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    tint: Color? = null
) {
    val colors = LocalPureColors.current
    val fg = tint ?: colors.textPrimary
    val shape = RoundedCornerShape(12.dp)
    if (horizontal) {
        Row(
            modifier = modifier
                .clip(shape)
                .background(colors.cardSubtle.copy(alpha = 0.72f))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = fg,
                maxLines = 1
            )
        }
    } else {
        Column(
            modifier = modifier
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(1.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PureSquircleFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()
    val shape = RoundedCornerShape(18.dp)
    if (glass) {
        LiquidGlassFabLens(
            accentColor = colors.accent,
            isDark = colors.isDark,
            shape = shape,
            onClick = onClick,
            modifier = modifier.size(50.dp)
        ) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    } else {
        Box(
            modifier = modifier
                .size(48.dp)
                .shadow(8.dp, RoundedCornerShape(16.dp), ambientColor = colors.accent.copy(alpha = 0.35f), spotColor = colors.accent.copy(alpha = 0.35f))
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(colors.accent, colors.accent.copy(alpha = 0.86f))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}
