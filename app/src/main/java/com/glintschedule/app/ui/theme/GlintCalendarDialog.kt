package com.glintschedule.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.util.WeekMaskUtils
import java.time.LocalDate
import java.time.YearMonth

/**
 * Custom GlintSchedule-styled Compose calendar picker replacing native android.app.DatePickerDialog.
 * Supports Monday-first grid, quick Today jump, and inline year/month selector.
 */
@Composable
fun GlintCalendarDialog(
    initialDate: LocalDate,
    title: String = "选择日期",
    subtitle: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val colors = LocalPureColors.current
    val glass by ThemePrefs.liquidGlass.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val today = remember { LocalDate.now() }
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    var displayMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var showMonthPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            shape = RoundedCornerShape(24.dp),
            color = if (glass) colors.card.copy(alpha = if (colors.isDark) 0.90f else 0.94f) else colors.card,
            border = if (glass) androidx.compose.foundation.BorderStroke(1.1.dp, liquidGlassRimBrush(colors.isDark, glassStyle))
                else androidx.compose.foundation.BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .then(if (glass) Modifier.background(liquidGlassTopSheenBrush(colors.isDark)) else Modifier)
                    .padding(18.dp)
            ) {
                // Header
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 ${WeekMaskUtils.dayOfWeekLabel(selectedDate.dayOfWeek.value)}",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                Spacer(Modifier.height(14.dp))

                // Month navigation bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardSubtle)
                            .clickable { showMonthPicker = !showMonthPicker }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${displayMonth.year}年${displayMonth.monthValue}月",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showMonthPicker) GlintIcons.ChevronUp else GlintIcons.ChevronDown,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentSoft)
                            .clickable {
                                selectedDate = today
                                displayMonth = YearMonth.from(today)
                                showMonthPicker = false
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "今天",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    SmallNavIconButton(
                        icon = GlintIcons.ChevronLeft,
                        contentDescription = "上个月",
                        onClick = {
                            displayMonth = if (showMonthPicker) displayMonth.minusYears(1) else displayMonth.minusMonths(1)
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    SmallNavIconButton(
                        icon = GlintIcons.ChevronRight,
                        contentDescription = "下个月",
                        onClick = {
                            displayMonth = if (showMonthPicker) displayMonth.plusYears(1) else displayMonth.plusMonths(1)
                        }
                    )
                }

                Spacer(Modifier.height(12.dp))

                if (showMonthPicker) {
                    // Quick year header + 3x4 month grid
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${displayMonth.year} 年",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent
                        )
                    }
                    val months = (1..12).chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        months.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { m ->
                                    val isCur = displayMonth.monthValue == m
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isCur) colors.accent else colors.cardSubtle)
                                            .clickable {
                                                displayMonth = YearMonth.of(displayMonth.year, m)
                                                showMonthPicker = false
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${m}月",
                                            fontSize = 13.sp,
                                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCur) Color.White else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    // Monday-first weekday labels
                    val weekdayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdayLabels.forEach { label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    // 6x7 day grid
                    val firstOfMonth = displayMonth.atDay(1)
                    val leadingOffset = firstOfMonth.dayOfWeek.value - 1 // Monday=0 .. Sunday=6
                    val gridStart = firstOfMonth.minusDays(leadingOffset.toLong())
                    val weeks = (0 until 42).map { gridStart.plusDays(it.toLong()) }.chunked(7)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        weeks.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { date ->
                                    val inMonth = date.month == displayMonth.month && date.year == displayMonth.year
                                    val isSelected = date == selectedDate
                                    val isToday = date == today
                                    val shape = RoundedCornerShape(10.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(shape)
                                            .background(
                                                when {
                                                    isSelected -> colors.accent
                                                    isToday -> colors.accentSoft
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(1.2.dp, colors.accent, shape)
                                                } else Modifier
                                            )
                                            .clickable {
                                                selectedDate = date
                                                if (!inMonth) displayMonth = YearMonth.from(date)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> Color.White
                                                isToday -> colors.accent
                                                inMonth -> colors.textPrimary
                                                else -> colors.textMuted.copy(alpha = 0.35f)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Footer actions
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
                            .clickable { onConfirm(selectedDate) }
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
private fun SmallNavIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.cardSubtle)
            .border(0.8.dp, colors.border, RoundedCornerShape(9.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
    }
}
