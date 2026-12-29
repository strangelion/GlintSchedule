package com.glintschedule.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glintschedule.app.data.prefs.ThemePrefs

/**
 * Custom GlintSchedule-styled Compose time picker replacing native android.app.TimePickerDialog.
 * Matches GlintCalendarDialog's Porcelain/Obsidian visual language with fast hour/minute grids
 * and 1-minute fine tuning.
 */
@Composable
fun GlintTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String = "选择时间",
    subtitle: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    var hour by remember(initialHour) { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember(initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var editingHour by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = if (glass) colors.card.copy(alpha = if (colors.isDark) 0.90f else 0.94f) else colors.card,
            border = if (glass) BorderStroke(1.1.dp, liquidGlassRimBrush(colors.isDark, glassStyle))
                else BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .then(if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark)) else Modifier)
                    .padding(18.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Digital readout capsules (Hour : Minute)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeSegmentCapsule(
                        value = String.format("%02d", hour),
                        label = "时",
                        active = editingHour,
                        onClick = { editingHour = true }
                    )
                    Text(
                        text = ":",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    TimeSegmentCapsule(
                        value = String.format("%02d", minute),
                        label = "分",
                        active = !editingHour,
                        onClick = { editingHour = false }
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Mode toggle hint + fine-adjust pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingHour) "选择小时" else "选择分钟",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FineStepPill(
                            label = if (editingHour) "-1 时" else "-1 分",
                            onClick = {
                                if (editingHour) hour = (hour + 23) % 24
                                else minute = (minute + 59) % 60
                            }
                        )
                        FineStepPill(
                            label = if (editingHour) "+1 时" else "+1 分",
                            onClick = {
                                if (editingHour) hour = (hour + 1) % 24
                                else minute = (minute + 1) % 60
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (editingHour) {
                    // 4x6 grid for 00..23
                    val rows = (0..23).chunked(6)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                row.forEach { h ->
                                    val selected = h == hour
                                    val isClassHour = h in 7..22
                                    val shape = RoundedCornerShape(10.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(shape)
                                            .background(
                                                when {
                                                    selected -> colors.accent
                                                    isClassHour -> colors.cardSubtle
                                                    else -> colors.cardSubtle.copy(alpha = 0.45f)
                                                }
                                            )
                                            .then(
                                                if (!selected) Modifier.border(0.7.dp, colors.border, shape)
                                                else Modifier
                                            )
                                            .clickable {
                                                hour = h
                                                editingHour = false
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = String.format("%02d", h),
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                selected -> Color.White
                                                isClassHour -> colors.textPrimary
                                                else -> colors.textMuted
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 3x4 grid for 5-minute intervals (00..55)
                    val rows = (0..55 step 5).toList().chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { m ->
                                    val selected = m == minute
                                    val shape = RoundedCornerShape(12.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(shape)
                                            .background(if (selected) colors.accent else colors.cardSubtle)
                                            .then(
                                                if (!selected) Modifier.border(0.7.dp, colors.border, shape)
                                                else Modifier
                                            )
                                            .clickable { minute = m },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = String.format("%02d", m),
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = colors.textSecondary, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accent)
                            .clickable { onConfirm(hour, minute) }
                            .padding(horizontal = 20.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "确定",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeSegmentCapsule(
    value: String,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .width(92.dp)
            .clip(shape)
            .background(if (active) colors.accentSoft else colors.cardSubtle)
            .border(
                width = if (active) 1.5.dp else 0.8.dp,
                color = if (active) colors.accent else colors.border,
                shape = shape
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) colors.accent else colors.textPrimary
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = if (active) colors.accent.copy(alpha = 0.85f) else colors.textMuted
        )
    }
}

@Composable
private fun FineStepPill(label: String, onClick: () -> Unit) {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(colors.cardSubtle)
            .border(0.7.dp, colors.border, shape)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
    }
}
