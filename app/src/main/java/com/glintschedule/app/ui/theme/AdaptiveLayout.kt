package com.glintschedule.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode

enum class WindowLayoutClass {
    COMPACT,  // < 600.dp (phones portrait)
    MEDIUM,   // 600..839.dp (foldables, small tablets, phones landscape)
    EXPANDED; // >= 840.dp (tablets landscape, desktop windows)

    companion object {
        fun fromWidth(width: Dp): WindowLayoutClass = when {
            width >= 840.dp -> EXPANDED
            width >= 600.dp -> MEDIUM
            else -> COMPACT
        }
    }
}

data class WindowLayoutInfo(
    val layoutClass: WindowLayoutClass,
    val isShortLandscape: Boolean,
    val useSideRail: Boolean,
    val useTwoPane: Boolean
) {
    companion object {
        fun fromSize(width: Dp, height: Dp): WindowLayoutInfo = WindowLayoutInfo(
            layoutClass = WindowLayoutClass.fromWidth(width),
            isShortLandscape = width >= 600.dp && height < 500.dp,
            useSideRail = width >= 720.dp,
            useTwoPane = width >= 900.dp && height >= 520.dp
        )
    }
}

val LocalWindowLayoutClass = compositionLocalOf { WindowLayoutClass.COMPACT }
val LocalWindowLayoutInfo = compositionLocalOf {
    WindowLayoutInfo(WindowLayoutClass.COMPACT, isShortLandscape = false, useSideRail = false, useTwoPane = false)
}

/**
 * Centers content with a comfortable reading width on tablets & wide screens
 * while occupying full width on phones.
 */
@Composable
fun AdaptiveCenteredColumn(
    maxWidth: Dp = 720.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth),
            content = content
        )
    }
}

/**
 * Floating vertical glass NavigationRail shown on wide screens (phone landscape & tablets).
 * Automatically tightens spacing when compact=true (short phone landscape).
 */
@Composable
fun PureNavigationRail(
    items: List<PureDockItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = LocalPureColors.current
    val effect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val glass = effect != WindowEffectMode.NONE
    val shape = RoundedCornerShape(if (compact) 22.dp else 26.dp)
    val railBg = if (glass) {
        if (colors.isDark) Color(0xFF141B27).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.80f)
    } else colors.card

    Box(
        modifier = modifier
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 10.dp, top = if (compact) 8.dp else 12.dp, bottom = if (compact) 8.dp else 12.dp)
            .width(if (compact) 70.dp else 80.dp)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 10.dp else 6.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.36f else 0.08f)
                )
                .clip(shape)
                .background(railBg)
                .then(if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark)) else Modifier)
                .border(
                    width = 1.dp,
                    brush = if (glass) liquidGlassRimBrush(colors.isDark, glassStyle)
                    else SolidColor(colors.border),
                    shape = shape
                )
                .padding(vertical = if (compact) 8.dp else 12.dp, horizontal = if (compact) 5.dp else 6.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEach { item ->
                val active = selectedRoute == item.route
                val tint by animateColorAsState(
                    targetValue = if (active) colors.accent else colors.textSecondary,
                    label = "rail_tint_${item.route}"
                )
                val pillBg by animateColorAsState(
                    targetValue = if (active) colors.accentSoft else Color.Transparent,
                    label = "rail_bg_${item.route}"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 46.dp else 58.dp)
                        .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
                        .background(pillBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(item.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = tint,
                        modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                    )
                    Text(
                        text = item.label,
                        fontSize = if (compact) 10.sp else 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = tint,
                        maxLines = 1,
                        modifier = Modifier.padding(top = if (compact) 2.dp else 3.dp)
                    )
                }
            }
        }
    }
}
