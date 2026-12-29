package com.glintschedule.app.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private fun hexToHsv(hex: String): FloatArray {
    val hsv = FloatArray(3)
    val parsed = runCatching { AndroidColor.parseColor(hex) }.getOrDefault(AndroidColor.parseColor("#2563EB"))
    AndroidColor.colorToHSV(parsed, hsv)
    return hsv
}

private fun hsvToHex(hue: Float, sat: Float, value: Float): String {
    val argb = AndroidColor.HSVToColor(floatArrayOf(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f)))
    return String.format("#%06X", 0xFFFFFF and argb)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PureColorWheelPicker(
    selectedHex: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    quickSwatches: List<String> = CourseColorPalette
) {
    val initialHsv = remember(selectedHex) { hexToHsv(selectedHex) }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember { mutableStateOf(ThemeCssCodec.normalizeHex(selectedHex) ?: "#2563EB") }

    val previewColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, brightness)))
    val brightBarEndColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, 1f)))

    fun emitHsv(h: Float, s: Float, v: Float) {
        hue = h
        sat = s
        brightness = v
        val hex = hsvToHex(h, s, v)
        hexInput = hex
        onColorSelected(hex)
    }

    val wheelBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000)
            )
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Circular Hue-Saturation Color Wheel
        Canvas(
            modifier = Modifier
                .size(184.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun updateFrom(pos: Offset) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val maxR = min(cx, cy)
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val dist = hypot(dx, dy)
                            val s = (dist / maxR).coerceIn(0f, 1f)
                            var deg = (atan2(dy, dx) * 180.0 / PI).toFloat()
                            if (deg < 0f) deg += 360f
                            emitHsv(deg, s, brightness)
                        }
                        updateFrom(down.position)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            updateFrom(change.position)
                            change.consume()
                        }
                    }
                }
        ) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(brush = wheelBrush, radius = radius, center = center)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.08f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            val rad = hue * PI / 180.0
            val thumbOffset = Offset(
                x = center.x + (cos(rad) * sat * radius).toFloat(),
                y = center.y + (sin(rad) * sat * radius).toFloat()
            )
            drawCircle(color = Color.White, radius = 9.dp.toPx(), center = thumbOffset)
            drawCircle(color = previewColor, radius = 6.dp.toPx(), center = thumbOffset)
        }

        // Brightness slider bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun updateVal(x: Float) {
                            val v = (x / size.width.toFloat()).coerceIn(0.05f, 1f)
                            emitHsv(hue, sat, v)
                        }
                        updateVal(down.position.x)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            updateVal(change.position.x)
                            change.consume()
                        }
                    }
                }
        ) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color.Black, brightBarEndColor)),
                cornerRadius = CornerRadius(13.dp.toPx(), 13.dp.toPx())
            )
            val tx = (brightness * size.width).coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())
            val ty = size.height / 2f
            drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(tx, ty))
            drawCircle(color = previewColor, radius = 7.dp.toPx(), center = Offset(tx, ty))
        }

        // Swatch + Hex input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(previewColor)
                    .border(1.dp, Color.Black.copy(alpha = 0.12f), RoundedCornerShape(11.dp))
            )
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw
                    val norm = ThemeCssCodec.normalizeHex(raw)
                    if (norm != null) {
                        val hsv = hexToHsv(norm)
                        hue = hsv[0]
                        sat = hsv[1]
                        brightness = hsv[2]
                        onColorSelected(norm)
                    }
                },
                label = { Text("色值 (HEX)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        // Quick preset swatches
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickSwatches.forEach { hex ->
                val isSelected = hex.equals(hexInput, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(parseCourseColor(hex))
                        .border(
                            width = if (isSelected) 2.5.dp else 0.5.dp,
                            color = if (isSelected) LocalPureColors.current.textPrimary else Color.Black.copy(alpha = 0.1f),
                            shape = CircleShape
                        )
                        .clickable {
                            val hsv = hexToHsv(hex)
                            emitHsv(hsv[0], hsv[1], hsv[2])
                        }
                )
            }
        }
    }
}

@Composable
fun PureColorWheelDialog(
    title: String,
    initialHex: String,
    quickSwatches: List<String> = CourseColorPalette,
    onDismiss: () -> Unit,
    onResetDefault: (() -> Unit)? = null,
    onConfirm: (String) -> Unit
) {
    var currentHex by remember { mutableStateOf(ThemeCssCodec.normalizeHex(initialHex) ?: "#2563EB") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            PureColorWheelPicker(
                selectedHex = currentHex,
                onColorSelected = { currentHex = it },
                quickSwatches = quickSwatches
            )
        },
        dismissButton = {
            Row {
                if (onResetDefault != null) {
                    TextButton(onClick = {
                        onResetDefault()
                        onDismiss()
                    }) { Text("恢复默认") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(currentHex)
                onDismiss()
            }) { Text("应用", fontWeight = FontWeight.Bold) }
        }
    )
}
