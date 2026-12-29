package com.glintschedule.app.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.DaySwapMode
import com.glintschedule.app.ui.theme.GlintCalendarDialog
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.GlintTimePickerDialog
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSegmentedControl
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.util.WeekMaskUtils
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private data class DaySwapGroup(val swaps: List<DaySwapEntity>) {
    val first: DaySwapEntity get() = swaps.first()
    val last: DaySwapEntity get() = swaps.last()
    val isRange: Boolean get() = swaps.size > 1
}

private fun groupDaySwaps(swaps: List<DaySwapEntity>): List<DaySwapGroup> {
    if (swaps.isEmpty()) return emptyList()
    val sorted = swaps.sortedBy { it.dateEpochDay }
    val groups = mutableListOf<DaySwapGroup>()
    var buffer = mutableListOf<DaySwapEntity>()
    for (item in sorted) {
        val prev = buffer.lastOrNull()
        val canMerge = prev != null &&
            prev.mode == DaySwapMode.HOLIDAY.name &&
            item.mode == DaySwapMode.HOLIDAY.name &&
            prev.label == item.label &&
            item.dateEpochDay == prev.dateEpochDay + 1L
        if (canMerge) {
            buffer.add(item)
        } else {
            if (buffer.isNotEmpty()) groups.add(DaySwapGroup(buffer))
            buffer = mutableListOf(item)
        }
    }
    if (buffer.isNotEmpty()) groups.add(DaySwapGroup(buffer))
    return groups
}

private fun formatExceptionTime(exc: CourseExceptionEntity): String {
    return if (exc.targetStartMinuteOfDay != null && exc.targetEndMinuteOfDay != null) {
        "${WeekMaskUtils.formatMinuteOfDay(exc.targetStartMinuteOfDay)}-${WeekMaskUtils.formatMinuteOfDay(exc.targetEndMinuteOfDay)}"
    } else {
        "第${exc.targetStartSection ?: 1}-${exc.targetEndSection ?: 2}节"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExceptionManagerScreen(
    state: AppUiState,
    onSaveException: (CourseExceptionEntity) -> Unit,
    onDeleteException: (CourseExceptionEntity) -> Unit,
    onSaveDaySwaps: (List<DaySwapEntity>) -> Unit,
    onDeleteDaySwaps: (List<DaySwapEntity>) -> Unit,
    onBack: () -> Unit
) {
    val today = LocalDate.now()
    val colors = LocalPureColors.current
    var showAddSwapDialog by remember { mutableStateOf(false) }
    var showAddExtraDialog by remember { mutableStateOf(false) }

    val exams = state.exceptions.filter {
        it.type == CourseExceptionType.EXAM.name && it.targetDateEpochDay != null
    }.sortedBy { it.targetDateEpochDay }

    val otherExceptions = state.exceptions.filter { it.type != CourseExceptionType.EXAM.name }
    val swapGroups = remember(state.daySwaps) { groupDaySwaps(state.daySwaps) }

    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(title = "调课 · 调休 · 考试管理", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showAddSwapDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(GlintIcons.EventOff, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("放假/调休", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { showAddExtraDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(GlintIcons.Plus, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("加课/考试", fontSize = 13.sp)
                    }
                }
            }

            // Exam Countdowns
            item {
                Text("考试倒计时 (${exams.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
            if (exams.isEmpty()) {
                item {
                    Text(
                        "暂无考试安排，点击上方「加课/考试」可设置精确起止时间并自动生成提醒。",
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }
            } else {
                items(exams, key = { "exam_${it.id}" }) { exc ->
                    val date = LocalDate.ofEpochDay(exc.targetDateEpochDay!!)
                    val daysLeft = ChronoUnit.DAYS.between(today, date)
                    val timeText = formatExceptionTime(exc)
                    PureCard(
                        backgroundColor = colors.dangerSoft,
                        borderColor = colors.danger.copy(alpha = 0.28f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(GlintIcons.ExamDoc, null, tint = colors.danger, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exc.titleOverride ?: "考试", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text(
                                    "$date · $timeText ${exc.locationOverride.orEmpty()}".trim(),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.danger)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = when {
                                        daysLeft > 0 -> "剩${daysLeft}天"
                                        daysLeft == 0L -> "今天"
                                        else -> "已结束"
                                    },
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(onClick = { onDeleteException(exc) }) {
                                Icon(GlintIcons.Trash, contentDescription = "删除", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Holiday ranges / Day Swaps
            item {
                Spacer(Modifier.height(4.dp))
                Text("节假日放假与调休 (${swapGroups.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
            if (swapGroups.isEmpty()) {
                item {
                    Text("尚未设置放假时间段或调休日期。", fontSize = 12.sp, color = colors.textMuted)
                }
            } else {
                items(swapGroups, key = { "swap_${it.first.dateEpochDay}_${it.swaps.size}" }) { group ->
                    val firstDate = LocalDate.ofEpochDay(group.first.dateEpochDay)
                    val lastDate = LocalDate.ofEpochDay(group.last.dateEpochDay)
                    val dateTitle = if (group.isRange) "$firstDate 至 $lastDate" else "$firstDate"
                    val desc = if (group.first.mode == DaySwapMode.HOLIDAY.name) {
                        "全天放假停课" + if (group.first.label.isNotBlank()) " · ${group.first.label}" else ""
                    } else {
                        "调休补课：按${WeekMaskUtils.dayOfWeekLabel(group.first.sourceDayOfWeek ?: 1)}课表上课" +
                            if (group.first.label.isNotBlank()) " · ${group.first.label}" else ""
                    }
                    PureCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(dateTitle, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = colors.textPrimary)
                                    if (group.isRange) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.accentSoft)
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text("共${group.swaps.size}天", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(desc, fontSize = 11.5.sp, color = colors.accent)
                            }
                            IconButton(onClick = { onDeleteDaySwaps(group.swaps) }) {
                                Icon(GlintIcons.Trash, contentDescription = "删除", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Single-occurrence exceptions
            item {
                Spacer(Modifier.height(4.dp))
                Text("临时停课 / 调课 / 加课记录 (${otherExceptions.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
            if (otherExceptions.isEmpty()) {
                item {
                    Text("可以在课表中点开任意课程选择「本次停课」或「临时调课」。", fontSize = 12.sp, color = colors.textMuted)
                }
            } else {
                items(otherExceptions, key = { "exc_${it.id}" }) { exc ->
                    val typeLabel = runCatching { CourseExceptionType.valueOf(exc.type).label }.getOrDefault(exc.type)
                    val orig = exc.originalDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() }
                    val targ = exc.targetDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() }
                    val timeText = formatExceptionTime(exc)
                    PureCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("[$typeLabel] ${exc.titleOverride.orEmpty()}", fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                Text(
                                    listOfNotNull(
                                        orig?.let { "原:$it" },
                                        targ?.let { "新:$it $timeText" },
                                        exc.locationOverride?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                    ).joinToString(" · "),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteException(exc) }) {
                                Icon(GlintIcons.Trash, contentDescription = "撤销", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSwapDialog) {
        var startDate by remember { mutableStateOf(today) }
        var endDate by remember { mutableStateOf(today) }
        var pickStart by remember { mutableStateOf(false) }
        var pickEnd by remember { mutableStateOf(false) }
        var mode by remember { mutableStateOf(DaySwapMode.HOLIDAY) }
        var sourceDay by remember { mutableIntStateOf(1) }
        var label by remember { mutableStateOf("") }

        val dayCount = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0L).toInt() + 1

        AlertDialog(
            onDismissRequest = { showAddSwapDialog = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(24.dp),
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("添加放假 / 调休", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DaySwapMode.entries.forEach { m ->
                            PureSelectablePill(selected = mode == m, onClick = { mode = m }, label = m.label)
                        }
                    }
                    if (mode == DaySwapMode.HOLIDAY) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pickStart = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("起：$startDate", fontSize = 11.5.sp, color = colors.textPrimary)
                            }
                            OutlinedButton(
                                onClick = { pickEnd = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("止：$endDate", fontSize = 11.5.sp, color = colors.textPrimary)
                            }
                        }
                        Text(
                            text = if (dayCount > 60) "单次最多支持 60 天（当前 $dayCount 天，将截断为前 60 天）" else "将停课共 $dayCount 天",
                            fontSize = 11.5.sp,
                            color = colors.accent,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        OutlinedButton(
                            onClick = { pickStart = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Text("调休日期：$startDate（点击修改）", fontSize = 12.5.sp, color = colors.textPrimary)
                        }
                        Text("按哪一天的课表上课：", fontSize = 12.sp, color = colors.textSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (d in 1..7) {
                                PureSelectablePill(
                                    selected = sourceDay == d,
                                    onClick = { sourceDay = d },
                                    label = WeekMaskUtils.dayOfWeekShortLabel(d)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        label,
                        { label = it },
                        label = { Text("说明（如：国庆放假 / 补周四课）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showAddSwapDialog = false }) { Text("取消", color = colors.textSecondary) } },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent)
                        .clickable {
                            val trimmed = label.trim()
                            val swaps = if (mode == DaySwapMode.HOLIDAY) {
                                val span = dayCount.coerceIn(1, 60)
                                (0 until span).map { offset ->
                                    DaySwapEntity(
                                        dateEpochDay = startDate.plusDays(offset.toLong()).toEpochDay(),
                                        mode = DaySwapMode.HOLIDAY.name,
                                        sourceDayOfWeek = null,
                                        label = trimmed
                                    )
                                }
                            } else {
                                listOf(
                                    DaySwapEntity(
                                        dateEpochDay = startDate.toEpochDay(),
                                        mode = DaySwapMode.USE_WEEKDAY.name,
                                        sourceDayOfWeek = sourceDay,
                                        label = trimmed
                                    )
                                )
                            }
                            onSaveDaySwaps(swaps)
                            showAddSwapDialog = false
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text("保存", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        )
        if (pickStart) {
            GlintCalendarDialog(
                initialDate = startDate,
                title = if (mode == DaySwapMode.HOLIDAY) "选择放假开始日期" else "选择调休日期",
                onDismiss = { pickStart = false },
                onConfirm = { picked ->
                    startDate = picked
                    if (endDate.isBefore(picked)) endDate = picked
                    pickStart = false
                }
            )
        }
        if (pickEnd) {
            GlintCalendarDialog(
                initialDate = if (endDate.isBefore(startDate)) startDate else endDate,
                title = "选择放假结束日期",
                subtitle = "包含开始与结束当天（单次最多 60 天）",
                onDismiss = { pickEnd = false },
                onConfirm = { picked ->
                    endDate = if (picked.isBefore(startDate)) startDate else picked
                    pickEnd = false
                }
            )
        }
    }

    if (showAddExtraDialog) {
        var type by remember { mutableStateOf(CourseExceptionType.EXAM) }
        var title by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var pickedDate by remember { mutableStateOf(today) }
        var showDatePicker by remember { mutableStateOf(false) }
        var useExactTime by remember { mutableStateOf(true) } // Exams default to exact clock time
        var startMinute by remember { mutableIntStateOf(9 * 60) }
        var endMinute by remember { mutableIntStateOf(11 * 60) }
        var pickStartTime by remember { mutableStateOf(false) }
        var pickEndTime by remember { mutableStateOf(false) }
        var startSec by remember { mutableIntStateOf(1) }
        var endSec by remember { mutableIntStateOf(2) }

        AlertDialog(
            onDismissRequest = { showAddExtraDialog = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(24.dp),
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("添加临时加课 / 考试", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PureSelectablePill(
                            selected = type == CourseExceptionType.EXAM,
                            onClick = { type = CourseExceptionType.EXAM; useExactTime = true },
                            label = "考试"
                        )
                        PureSelectablePill(
                            selected = type == CourseExceptionType.EXTRA,
                            onClick = { type = CourseExceptionType.EXTRA; useExactTime = false },
                            label = "临时加课"
                        )
                    }
                    OutlinedTextField(
                        title,
                        { title = it },
                        label = { Text("名称 *（如：高数期末考试）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        location,
                        { location = it },
                        label = { Text("教室 / 考场与座位号") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text("日期：$pickedDate（点击修改）", fontSize = 12.5.sp, color = colors.textPrimary)
                    }
                    PureSegmentedControl(
                        items = listOf("精确时间", "按节次"),
                        selectedIndex = if (useExactTime) 0 else 1,
                        onSelect = { useExactTime = it == 0 }
                    )
                    if (useExactTime) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pickStartTime = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(WeekMaskUtils.formatMinuteOfDay(startMinute), fontWeight = FontWeight.SemiBold, color = colors.accent)
                            }
                            Text("—", color = colors.textMuted)
                            OutlinedButton(
                                onClick = { pickEndTime = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(WeekMaskUtils.formatMinuteOfDay(endMinute), fontWeight = FontWeight.SemiBold, color = colors.accent)
                            }
                        }
                        Text(
                            "将在课表对应时段显示，并严格按该精确时间提醒",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("第", fontSize = 12.5.sp)
                            TextButton(onClick = { if (startSec > 1) startSec-- }) { Text("-") }
                            Text("$startSec", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            TextButton(onClick = { if (startSec < 12) { startSec++; if (endSec < startSec) endSec = startSec } }) { Text("+") }
                            Text("至", fontSize = 12.5.sp)
                            TextButton(onClick = { if (endSec > startSec) endSec-- }) { Text("-") }
                            Text("$endSec", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            TextButton(onClick = { if (endSec < 12) endSec++ }) { Text("+") }
                            Text("节", fontSize = 12.5.sp)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddExtraDialog = false }) { Text("取消", color = colors.textSecondary) } },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    onSaveException(
                        CourseExceptionEntity(
                            type = type.name,
                            targetDateEpochDay = pickedDate.toEpochDay(),
                            targetStartSection = if (useExactTime) null else startSec,
                            targetEndSection = if (useExactTime) null else maxOf(startSec, endSec),
                            targetStartMinuteOfDay = if (useExactTime) startMinute else null,
                            targetEndMinuteOfDay = if (useExactTime) maxOf(startMinute + 15, endMinute) else null,
                            titleOverride = title.trim(),
                            locationOverride = location.trim().takeIf { it.isNotEmpty() }
                        )
                    )
                    showAddExtraDialog = false
                }) { Text("保存", fontWeight = FontWeight.SemiBold) }
            }
        )
        if (showDatePicker) {
            GlintCalendarDialog(
                initialDate = pickedDate,
                title = "选择${if (type == CourseExceptionType.EXAM) "考试" else "加课"}日期",
                onDismiss = { showDatePicker = false },
                onConfirm = {
                    pickedDate = it
                    showDatePicker = false
                }
            )
        }
        if (pickStartTime) {
            GlintTimePickerDialog(
                initialHour = startMinute / 60,
                initialMinute = startMinute % 60,
                title = "选择开始时间",
                onDismiss = { pickStartTime = false },
                onConfirm = { h, m ->
                    val picked = h * 60 + m
                    val prevDur = (endMinute - startMinute).coerceAtLeast(30)
                    startMinute = picked
                    if (endMinute <= picked + 10) {
                        endMinute = (picked + prevDur).coerceAtMost(23 * 60 + 59)
                    }
                    pickStartTime = false
                }
            )
        }
        if (pickEndTime) {
            GlintTimePickerDialog(
                initialHour = endMinute / 60,
                initialMinute = endMinute % 60,
                title = "选择结束时间",
                subtitle = "不能早于开始时间 15 分钟",
                onDismiss = { pickEndTime = false },
                onConfirm = { h, m ->
                    endMinute = (h * 60 + m).coerceAtLeast(startMinute + 15)
                    pickEndTime = false
                }
            )
        }
    }
}
