package com.glintschedule.app.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.abs
import kotlin.math.roundToInt

val LocalBackdropLayer = compositionLocalOf<GraphicsLayer?> { null }
val LocalDockVisible = compositionLocalOf { true }

/** Shared diagonal Fresnel / prism rim highlight used across Liquid Glass cards, pills, FABs & dialogs. */
fun liquidGlassRimBrush(
    isDark: Boolean,
    style: LiquidGlassStyle = LiquidGlassStyle.STANDARD_LIQUID
): Brush = when (style) {
    LiquidGlassStyle.PRISM_RAINBOW -> Brush.linearGradient(
        listOf(
            Color(0xFF38BDF8).copy(alpha = if (isDark) 0.72f else 0.75f),
            Color(0xFFE879F9).copy(alpha = if (isDark) 0.62f else 0.58f),
            Color(0xFFFBBF24).copy(alpha = if (isDark) 0.68f else 0.66f),
            Color(0xFF60A5FA).copy(alpha = if (isDark) 0.72f else 0.72f)
        )
    )
    LiquidGlassStyle.CLEAR_DROPLET -> Brush.linearGradient(
        if (isDark) listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.28f)
        ) else listOf(
            Color.White.copy(alpha = 0.98f),
            Color.White.copy(alpha = 0.42f),
            Color(0xFF93C5FD).copy(alpha = 0.62f)
        )
    )
    LiquidGlassStyle.FROSTED_JELLY -> Brush.linearGradient(
        if (isDark) listOf(
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.06f)
        ) else listOf(
            Color.White.copy(alpha = 0.76f),
            Color(0xFFD0DAE8).copy(alpha = 0.50f)
        )
    )
    LiquidGlassStyle.STANDARD_LIQUID -> Brush.linearGradient(
        if (isDark) listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.16f)
        ) else listOf(
            Color.White.copy(alpha = 0.94f),
            Color.White.copy(alpha = 0.34f),
            Color(0xFFB5C7DF).copy(alpha = 0.56f)
        )
    )
}

/** Delicate top-edge dome sheen brush adding subtle glass thickness without reducing contrast. */
fun liquidGlassTopSheenBrush(isDark: Boolean): Brush = Brush.verticalGradient(
    if (isDark) listOf(
        Color.White.copy(alpha = 0.08f),
        Color.Transparent
    ) else listOf(
        Color.White.copy(alpha = 0.42f),
        Color.Transparent
    )
)

/**
 * Refractive Liquid Glass squircle FAB surface that samples the live backdrop on API 33+
 * and gracefully falls back to Haze blur + crystal accent gradient on older Android versions.
 */
@Composable
fun LiquidGlassFabLens(
    accentColor: Color,
    isDark: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val backdropLayer = LocalBackdropLayer.current
    val hazeState = LocalHazeState.current
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val density = LocalDensity.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val blurPx = with(density) { glassStyle.blurDp.dp.toPx() }
    val rimBrush = remember(isDark, glassStyle) {
        if (glassStyle == LiquidGlassStyle.PRISM_RAINBOW) liquidGlassRimBrush(isDark, glassStyle)
        else Brush.linearGradient(
            if (isDark) listOf(
                Color.White.copy(alpha = 0.52f),
                Color.White.copy(alpha = 0.14f),
                accentColor.copy(alpha = 0.45f)
            ) else listOf(
                Color.White.copy(alpha = 0.92f),
                Color.White.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.68f)
            )
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = accentColor.copy(alpha = if (isDark) 0.50f else 0.36f),
                spotColor = accentColor.copy(alpha = if (isDark) 0.50f else 0.36f)
            )
            .clip(shape)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdropLayer != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = RenderEffect.createBlurEffect(
                            blurPx, blurPx, Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
            ) {
                if (bounds.width > 0f && bounds.height > 0f &&
                    backdropLayer.size.width > 0 && backdropLayer.size.height > 0
                ) {
                    translate(left = -bounds.left, top = -bounds.top) {
                        drawLayer(backdropLayer)
                    }
                }
            }
        } else if (hazeState != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeEffect(
                        state = hazeState,
                        style = HazeStyle(
                            backgroundColor = accentColor,
                            tint = HazeTint(accentColor.copy(alpha = 0.62f)),
                            blurRadius = 16.dp,
                            noiseFactor = 0.03f
                        )
                    )
            )
        }

        // Translucent crystal accent tint + top specular dome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = if (isDark) 0.72f else 0.78f),
                            accentColor.copy(alpha = if (isDark) 0.56f else 0.64f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.Transparent
                        )
                    )
                )
                .border(1.1.dp, rimBrush, shape)
        )
        content()
    }
}

private const val CAPSULE_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float isDark;
uniform float refractMul;
uniform float dispMul;
uniform float tintMix;
uniform float sheenMul;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 safeNormal(float2 p, float2 b, float r) {
    float eps = 1.5;
    float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 0.0001 ? g / len : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 safeRes = max(resolution, float2(2.0));
    float2 halfSize = safeRes * 0.5;
    float2 p = fragCoord - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float dist = sdRoundedBox(p, halfSize, radius);

    float bezel = min(safeRes.x, safeRes.y) * 0.24;
    float edgeT = clamp(1.0 + dist / max(bezel, 1.0), 0.0, 1.0);
    float curve = pow(max(edgeT, 0.0), 2.0);
    float2 n = safeNormal(p, halfSize, radius);

    float refractPx = curve * 14.0 * refractMul;
    float dispPx = curve * 2.2 * dispMul;
    float2 minC = float2(1.0);
    float2 maxC = max(safeRes - float2(1.0), float2(1.0));

    float2 baseCoord = fragCoord - n * refractPx;
    float2 rCoord = clamp(baseCoord - n * dispPx, minC, maxC);
    float2 gCoord = clamp(baseCoord, minC, maxC);
    float2 bCoord = clamp(baseCoord + n * dispPx, minC, maxC);

    half r = content.eval(rCoord).r;
    half g = content.eval(gCoord).g;
    half b = content.eval(bCoord).b;
    half3 refracted = half3(r, g, b);

    half3 tintColor = isDark > 0.5 ? half3(0.08, 0.11, 0.16) : half3(0.985, 0.992, 1.0);
    half3 color = mix(refracted, tintColor, half(clamp(tintMix, 0.0, 0.9)));

    float2 lightDir = normalize(float2(-0.62, -0.78));
    float rim = smoothstep(-2.6, 0.0, dist);
    float fTop = pow(max(dot(n, lightDir), 0.0), 2.0);
    float fBot = pow(max(dot(n, -lightDir), 0.0), 3.0);
    float sheen = pow(max(edgeT, 0.0), 4.0) * (0.14 + 0.26 * fTop + 0.16 * fBot);
    half3 specColor = isDark > 0.5 ? half3(0.75, 0.86, 1.0) : half3(1.0, 1.0, 1.0);
    color = color + specColor * half((sheen + rim * (isDark > 0.5 ? 0.18 : 0.34)) * sheenMul);

    return half4(clamp(color, half3(0.0), half3(1.0)), 1.0);
}
"""

private const val DROPLET_LENS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float strength;
uniform float isDark;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 safeNormal(float2 p, float2 b, float r) {
    float eps = 1.5;
    float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 0.0001 ? g / len : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 safeRes = max(resolution, float2(2.0));
    float2 halfSize = safeRes * 0.5;
    float2 p = fragCoord - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float dist = sdRoundedBox(p, halfSize, radius);

    float s = clamp(strength, 0.0, 1.0);
    float bezel = min(safeRes.x, safeRes.y) * mix(0.20, 0.34, s);
    float edgeT = clamp(1.0 + dist / max(bezel, 1.0), 0.0, 1.0);
    float edgeCurve = pow(max(edgeT, 0.0), 2.2);
    float2 n = safeNormal(p, halfSize, radius);

    float zoom = 1.0 - (0.012 + 0.068 * s);
    float2 centerCoord = halfSize + p * zoom;

    float refractPx = edgeCurve * (4.0 + 20.0 * s);
    float dispPx = edgeCurve * (1.2 + 4.4 * s);
    float2 minC = float2(1.0);
    float2 maxC = max(safeRes - float2(1.0), float2(1.0));

    float2 sampleBase = centerCoord - n * refractPx;
    float2 rCoord = clamp(sampleBase - n * dispPx, minC, maxC);
    float2 gCoord = clamp(sampleBase, minC, maxC);
    float2 bCoord = clamp(sampleBase + n * dispPx, minC, maxC);

    half r = content.eval(rCoord).r;
    half g = content.eval(gCoord).g;
    half b = content.eval(bCoord).b;
    half3 refracted = half3(r, g, b);

    half3 glassTint = isDark > 0.5 ? half3(0.88, 0.94, 1.0) : half3(1.0, 1.0, 1.0);
    float restOpacity = isDark > 0.5 ? 0.14 : 0.16;
    float pressOpacity = isDark > 0.5 ? 0.06 : 0.07;
    half3 color = mix(refracted, glassTint, half(mix(restOpacity, pressOpacity, s)));

    // Crisp crescent specular highlights on top-left and bottom-right curved edges
    float2 lightDir = normalize(float2(-0.58, -0.81));
    float topCrescent = pow(max(dot(n, lightDir), 0.0), 2.4);
    float botCrescent = pow(max(dot(n, -lightDir), 0.0), 3.0);
    float edgeBand = pow(max(edgeT, 0.0), 3.2);
    float outerRim = smoothstep(-2.4, 0.0, dist);
    float topGlint = edgeBand * topCrescent * (0.28 + 0.34 * s);
    float botGlint = edgeBand * botCrescent * (0.16 + 0.24 * s);
    float centerDome = (1.0 - edgeT) * (0.04 + 0.03 * s);
    float rimGlow = outerRim * (0.22 + 0.24 * s);

    half3 specColor = isDark > 0.5 ? half3(0.82, 0.92, 1.0) : half3(1.0, 1.0, 1.0);
    color = color + specColor * half(topGlint + botGlint + centerDome + rimGlow);

    return half4(clamp(color, half3(0.0), half3(1.0)), 1.0);
}
"""

@Composable
fun LiquidGlassBottomDock(
    items: List<PureDockItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
    backdropLayer: GraphicsLayer? = LocalBackdropLayer.current
) {
    val windowEffect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    if (windowEffect == WindowEffectMode.LIQUID_GLASS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdropLayer != null) {
        val shadersAvailable = remember {
            runCatching {
                RuntimeShader(CAPSULE_GLASS_AGSL)
                RuntimeShader(DROPLET_LENS_AGSL)
                true
            }.getOrDefault(false)
        }
        if (shadersAvailable) {
            AgslLiquidGlassDock(
                items = items,
                selectedRoute = selectedRoute,
                onSelect = onSelect,
                backdropLayer = backdropLayer,
                glassStyle = glassStyle,
                modifier = modifier
            )
            return
        }
    }

    HazeFallbackCapsuleDock(
        items = items,
        selectedRoute = selectedRoute,
        onSelect = onSelect,
        hazeState = hazeState,
        windowEffect = windowEffect,
        glassStyle = glassStyle,
        modifier = modifier
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslLiquidGlassDock(
    items: List<PureDockItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    backdropLayer: GraphicsLayer,
    glassStyle: LiquidGlassStyle,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isDarkFloat = if (colors.isDark) 1f else 0f

    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val capsuleShader = remember { RuntimeShader(CAPSULE_GLASS_AGSL) }
    val dropletShader = remember { RuntimeShader(DROPLET_LENS_AGSL) }
    val dockCompositeLayer = rememberGraphicsLayer()

    var outerBounds by remember { mutableStateOf(Rect.Zero) }
    var isInteracting by remember { mutableStateOf(false) }
    var dragCenterX by remember { mutableFloatStateOf(0f) }
    var dragStretch by remember { mutableFloatStateOf(0f) }
    var activeVisualIndex by remember(selectedIndex) { mutableIntStateOf(selectedIndex) }

    val capsuleSidePadDp = 8.dp
    val capsuleHeightDp = 64.dp
    val outerHeightDp = 80.dp
    val capsuleSidePadPx = with(density) { capsuleSidePadDp.toPx() }
    val capsuleTopOffsetPx = with(density) { ((outerHeightDp - capsuleHeightDp) / 2).toPx() }
    val capsuleBlurPx = with(density) { glassStyle.blurDp.dp.toPx() }

    val capsuleShape = RoundedCornerShape(32.dp)
    val capsuleRimBrush = remember(colors.isDark, glassStyle) { liquidGlassRimBrush(colors.isDark, glassStyle) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(outerHeightDp)
                .onGloballyPositioned { outerBounds = it.boundsInRoot() }
                .pointerInput(items, selectedIndex, outerBounds.width) {
                    val count = items.size.coerceAtLeast(1)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val capsuleW = (size.width - 2f * capsuleSidePadPx).coerceAtLeast(1f)
                        val tabW = capsuleW / count
                        fun indexForX(x: Float): Int =
                            (((x - capsuleSidePadPx) / tabW).toInt()).coerceIn(0, count - 1)

                        var currentIdx = indexForX(down.position.x)
                        var lastX = down.position.x
                        isInteracting = true
                        dragCenterX = down.position.x.coerceIn(
                            capsuleSidePadPx + tabW * 0.35f,
                            size.width - capsuleSidePadPx - tabW * 0.35f
                        )
                        dragStretch = 0f
                        activeVisualIndex = currentIdx
                        down.consume()

                        var pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val dx = change.position.x - lastX
                            lastX = change.position.x
                            dragStretch = (dragStretch * 0.65f + (abs(dx) * 0.45f).coerceAtMost(8f))
                            dragCenterX = change.position.x.coerceIn(
                                capsuleSidePadPx + tabW * 0.2f,
                                size.width - capsuleSidePadPx - tabW * 0.2f
                            )
                            val newIdx = indexForX(change.position.x)
                            if (newIdx != currentIdx) {
                                currentIdx = newIdx
                                activeVisualIndex = newIdx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            change.consume()
                        }

                        isInteracting = false
                        dragStretch = 0f
                        val targetItem = items.getOrNull(currentIdx)
                        if (targetItem != null && targetItem.route != selectedRoute) {
                            onSelect(targetItem.route)
                        }
                    }
                }
        ) {
            val count = items.size.coerceAtLeast(1)
            val outerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val outerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val capsuleWidthPx = (outerWidthPx - 2f * capsuleSidePadPx).coerceAtLeast(1f)
            val tabWidthPx = capsuleWidthPx / count
            val tabWidthDp = with(density) { tabWidthPx.toDp() }

            val restCenterX = capsuleSidePadPx + tabWidthPx * (selectedIndex + 0.5f)
            val targetCenterX = if (isInteracting) dragCenterX else restCenterX
            val animatedCenterX by animateFloatAsState(
                targetValue = targetCenterX,
                animationSpec = if (isInteracting) {
                    spring(dampingRatio = 0.85f, stiffness = 900f)
                } else {
                    spring(dampingRatio = 0.62f, stiffness = 380f)
                },
                label = "droplet_center_x"
            )
            val animatedStrength by animateFloatAsState(
                targetValue = if (isInteracting) 1.0f else 0.42f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                label = "droplet_strength"
            )
            val stretchDp = with(density) { dragStretch.toDp() }
            val dropletWidthDp by animateDpAsState(
                targetValue = if (isInteracting) tabWidthDp + 14.dp + stretchDp else (tabWidthDp - 6.dp).coerceAtLeast(48.dp),
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
                label = "droplet_width"
            )
            val dropletHeightDp by animateDpAsState(
                targetValue = if (isInteracting) 72.dp else 58.dp,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
                label = "droplet_height"
            )
            val dropletWidthPx = with(density) { dropletWidthDp.toPx() }.coerceAtLeast(2f)
            val dropletHeightPx = with(density) { dropletHeightDp.toPx() }.coerceAtLeast(2f)
            val dropletLeftPx = (animatedCenterX - dropletWidthPx * 0.5f)
                .coerceIn(0f, (outerWidthPx - dropletWidthPx).coerceAtLeast(0f))
            val dropletTopPx = ((outerHeightPx - dropletHeightPx) * 0.5f)
                .coerceIn(0f, (outerHeightPx - dropletHeightPx).coerceAtLeast(0f))

            // 1. Composite layer containing live unblurred margins + blurred refracted capsule + icons/labels
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        dockCompositeLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(dockCompositeLayer)
                    }
            ) {
                // Full 80dp unblurred backdrop so top/bottom/side bulge regions sample real page content
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (outerBounds.width > 0f && outerBounds.height > 0f &&
                        backdropLayer.size.width > 0 && backdropLayer.size.height > 0
                    ) {
                        translate(left = -outerBounds.left, top = -outerBounds.top) {
                            drawLayer(backdropLayer)
                        }
                    }
                }

                // Centered 64dp floating frosted & edge-refracted capsule
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = capsuleSidePadDp)
                        .height(capsuleHeightDp)
                        .shadow(
                            elevation = 14.dp,
                            shape = capsuleShape,
                            ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.48f else 0.14f),
                            spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.48f else 0.14f)
                        )
                        .clip(capsuleShape)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val w = size.width.coerceAtLeast(2f)
                                val h = size.height.coerceAtLeast(2f)
                                capsuleShader.setFloatUniform("resolution", w, h)
                                capsuleShader.setFloatUniform("isDark", isDarkFloat)
                                capsuleShader.setFloatUniform("refractMul", glassStyle.refractMul)
                                capsuleShader.setFloatUniform("dispMul", glassStyle.dispMul)
                                capsuleShader.setFloatUniform("tintMix", if (colors.isDark) glassStyle.tintDark else glassStyle.tintLight)
                                capsuleShader.setFloatUniform("sheenMul", glassStyle.sheenMul)
                                val blurFx = RenderEffect.createBlurEffect(
                                    capsuleBlurPx,
                                    capsuleBlurPx,
                                    Shader.TileMode.CLAMP
                                )
                                val shaderFx = RenderEffect.createRuntimeShaderEffect(capsuleShader, "content")
                                renderEffect = RenderEffect.createChainEffect(shaderFx, blurFx)
                                    .asComposeRenderEffect()
                            }
                    ) {
                        if (outerBounds.width > 0f && outerBounds.height > 0f &&
                            backdropLayer.size.width > 0 && backdropLayer.size.height > 0
                        ) {
                            translate(
                                left = -(outerBounds.left + capsuleSidePadPx),
                                top = -(outerBounds.top + capsuleTopOffsetPx)
                            ) {
                                drawLayer(backdropLayer)
                            }
                        }
                    }

                    // Delicate hairline specular rim
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(0.9.dp, capsuleRimBrush, capsuleShape)
                    )
                }

                // Navigation icons & labels inside capsule (captured into dockCompositeLayer so droplet refracts them)
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = capsuleSidePadDp)
                        .height(capsuleHeightDp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { idx, item ->
                        val active = if (isInteracting) idx == activeVisualIndex else item.route == selectedRoute
                        val tint = if (active) colors.accent else colors.textPrimary.copy(alpha = 0.68f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = item.label,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = tint
                            )
                        }
                    }
                }
            }

            // 2. Interactive Liquid Droplet Lens layered ABOVE dockCompositeLayer
            val dropletShape = RoundedCornerShape(50)
            val dropletRimBrush = Brush.linearGradient(
                if (colors.isDark) listOf(
                    Color.White.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.28f)
                ) else listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.80f)
                )
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(dropletLeftPx.roundToInt(), dropletTopPx.roundToInt()) }
                    .size(width = dropletWidthDp, height = dropletHeightDp)
                    .shadow(
                        elevation = if (isInteracting) 14.dp else 4.dp,
                        shape = dropletShape,
                        ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.44f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.44f else 0.14f)
                    )
                    .clip(dropletShape)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val w = size.width.coerceAtLeast(2f)
                            val h = size.height.coerceAtLeast(2f)
                            dropletShader.setFloatUniform("resolution", w, h)
                            dropletShader.setFloatUniform("strength", animatedStrength)
                            dropletShader.setFloatUniform("isDark", isDarkFloat)
                            renderEffect = RenderEffect.createRuntimeShaderEffect(dropletShader, "content")
                                .asComposeRenderEffect()
                        }
                ) {
                    if (dockCompositeLayer.size.width > 0 && dockCompositeLayer.size.height > 0) {
                        translate(left = -dropletLeftPx, top = -dropletTopPx) {
                            drawLayer(dockCompositeLayer)
                        }
                    }
                }

                // Hairline crystal highlight ring
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(0.9.dp, dropletRimBrush, dropletShape)
                )
            }
        }
    }
}

@Composable
private fun HazeFallbackCapsuleDock(
    items: List<PureDockItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    hazeState: HazeState?,
    windowEffect: WindowEffectMode = WindowEffectMode.ACRYLIC,
    glassStyle: LiquidGlassStyle = LiquidGlassStyle.STANDARD_LIQUID,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val capsuleShape = RoundedCornerShape(32.dp)
    val rimBrush = liquidGlassRimBrush(colors.isDark, glassStyle)
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val (blurDp, tintAlpha) = when (windowEffect) {
        WindowEffectMode.ACRYLIC -> 24.dp to (if (colors.isDark) 0.54f else 0.58f)
        WindowEffectMode.MICA -> 18.dp to (if (colors.isDark) 0.84f else 0.86f)
        WindowEffectMode.MICA_ALT -> 22.dp to (if (colors.isDark) 0.74f else 0.78f)
        else -> glassStyle.blurDp.dp to (if (colors.isDark) glassStyle.tintDark else glassStyle.tintLight)
    }
    val tintBase = when (windowEffect) {
        WindowEffectMode.MICA_ALT -> if (colors.isDark) Color(0xFF1D1830) else Color(0xFFEFF0FA)
        else -> if (colors.isDark) Color(0xFF161E2B) else Color.White
    }
    val blurMod = if (hazeState != null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = if (colors.isDark) Color(0xFF0E131B) else Color(0xFFF6F9FD),
                tint = HazeTint(tintBase.copy(alpha = tintAlpha)),
                blurRadius = blurDp,
                noiseFactor = if (windowEffect == WindowEffectMode.ACRYLIC) 0.05f else 0.03f
            )
        )
    } else {
        Modifier.background(tintBase.copy(alpha = tintAlpha.coerceAtLeast(0.76f)))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.14f)
                )
                .clip(capsuleShape)
                .then(blurMod)
                .border(1.2.dp, rimBrush, capsuleShape)
                .padding(5.dp)
        ) {
            val tabWidth = maxWidth / items.size.coerceAtLeast(1)
            val pillOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 420f
                ),
                label = "capsule_pill_slide"
            )
            val pillShape = RoundedCornerShape(27.dp)
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(
                        if (colors.isDark) Color.White.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.82f)
                    )
                    .border(
                        0.8.dp,
                        if (colors.isDark) Color.White.copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.95f),
                        pillShape
                    )
            )

            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                items.forEach { item ->
                    val selected = item.route == selectedRoute
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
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
                            tint = if (selected) colors.accent else colors.textPrimary.copy(alpha = 0.62f),
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.accent else colors.textPrimary.copy(alpha = 0.62f)
                        )
                    }
                }
            }
        }
    }
}
