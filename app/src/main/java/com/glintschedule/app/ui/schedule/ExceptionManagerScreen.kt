package com.glintschedule.app.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.glintschedule.app.ui.theme.GlintCalendarDialog
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSelectablePill
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.DaySwapMode
import com.glintschedule.app.util.WeekMaskUtils
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExceptionManagerScreen(
    state: AppUiState,
    onSaveException: (CourseExceptionEntity) -> Unit,
    onDeleteException: (CourseExceptionEntity) -> Unit,
    onSaveDaySwap: (DaySwapEntity) -> Unit,
    onDeleteDaySwap: (DaySwapEntity) -> Unit,
    onBack: () -> Unit
) {
    val today = LocalDate.now()
    var showAddSwapDialog by remember { mutableStateOf(false) }
    var showAddExtraDialog by remember { mutableStateOf(false) }

    val exams = state.exceptions.filter {
        it.type == CourseExceptionType.EXAM.name && it.targetDateEpochDay != null
    }.sortedBy { it.targetDateEpochDay }

    val otherExceptions = state.exceptions.filter { it.type != CourseExceptionType.EXAM.name }

    val colors = LocalPureColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(title = "调课 · 调休 · 考试管理", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAddSwapDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(GlintIcons.EventOff, null)
                        Spacer(Modifier.width(4.dp))
                        Text("放假/调休")
                    }
                    OutlinedButton(onClick = { showAddExtraDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(GlintIcons.Plus, null)
                        Spacer(Modifier.width(4.dp))
                        Text("加课/考试")
                    }
                }
            }

            // Exam Countdowns
            item {
                Text("考试倒计时 (${exams.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (exams.isEmpty()) {
                item {
                    Text("暂无考试安排，点击右上“加课/考试”即可添加并自动生成提醒。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(exams, key = { "exam_${it.id}" }) { exc ->
                    val date = LocalDate.ofEpochDay(exc.targetDateEpochDay!!)
                    val daysLeft = ChronoUnit.DAYS.between(today, date)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(GlintIcons.ExamDoc, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exc.titleOverride ?: "考试", fontWeight = FontWeight.Bold)
                                Text(
                                    "$date · 第${exc.targetStartSection ?: 1}-${exc.targetEndSection ?: 2}节 ${exc.locationOverride.orEmpty()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.error
                            ) {
                                Text(
                                    text = when {
                                        daysLeft > 0 -> "剩${daysLeft}天"
                                        daysLeft == 0L -> "今天"
                                        else -> "已结束"
                                    },
                                    color = MaterialTheme.colorScheme.onError,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteException(exc) }) {
                                Icon(GlintIcons.Trash, contentDescription = "删除")
                            }
                        }
                    }
                }
            }

            // Holiday / Day Swaps
            item {
                Spacer(Modifier.height(4.dp))
                Text("节假日放假与调休 (${state.daySwaps.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (state.daySwaps.isEmpty()) {
                item {
                    Text("尚未设置放假或调休日期。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(state.daySwaps, key = { "swap_${it.dateEpochDay}" }) { swap ->
                    val date = LocalDate.ofEpochDay(swap.dateEpochDay)
                    val desc = if (swap.mode == DaySwapMode.HOLIDAY.name) {
                        "全天放假停课"
                    } else {
                        "调休补课：按${WeekMaskUtils.dayOfWeekLabel(swap.sourceDayOfWeek ?: 1)}课表上课"
                    }
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$date ${swap.label.ifBlank { "" }}".trim(), fontWeight = FontWeight.SemiBold)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onDeleteDaySwap(swap) }) {
                                Icon(GlintIcons.Trash, contentDescription = "删除")
                            }
                        }
                    }
                }
            }

            // Single-occurrence exceptions
            item {
                Spacer(Modifier.height(4.dp))
                Text("临时停课 / 调课 / 加课记录 (${otherExceptions.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (otherExceptions.isEmpty()) {
                item {
                    Text("可以在课表中点开任意课程选择“本次停课”或“临时调课”。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(otherExceptions, key = { "exc_${it.id}" }) { exc ->
                    val typeLabel = runCatching { CourseExceptionType.valueOf(exc.type).label }.getOrDefault(exc.type)
                    val orig = exc.originalDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() }
                    val targ = exc.targetDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() }
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("[$typeLabel] ${exc.titleOverride.orEmpty()}", fontWeight = FontWeight.SemiBold)
                                Text(
                                    listOfNotNull(
                                        orig?.let { "原:$it" },
                                        targ?.let { "新:$it 第${exc.targetStartSection ?: 1}-${exc.targetEndSection ?: 2}节" },
                                        exc.locationOverride?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteException(exc) }) {
                                Icon(GlintIcons.Trash, contentDescription = "撤销")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSwapDialog) {
        var pickedDate by remember { mutableStateOf(today) }
        var showDatePicker by remember { mutableStateOf(false) }
        var mode by remember { mutableStateOf(DaySwapMode.HOLIDAY) }
        var sourceDay by remember { mutableIntStateOf(1) }
        var label by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddSwapDialog = false },
            title = { Text("添加放假 / 调休") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("日期：$pickedDate（点击修改）")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DaySwapMode.entries.forEach { m ->
                            PureSelectablePill(selected = mode == m, onClick = { mode = m }, label = m.label)
                        }
                    }
                    if (mode == DaySwapMode.USE_WEEKDAY) {
                        Text("按哪一天的课表上课：", style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (d in 1..7) {
                                PureSelectablePill(
                                    selected = sourceDay == d,
                                    onClick = { sourceDay = d },
                                    label = WeekMaskUtils.dayOfWeekShortLabel(d)
                                )
                            }
                        }
                    }
                    OutlinedTextField(label, { label = it }, label = { Text("说明（如：国庆放假 / 补周四课）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = { TextButton(onClick = { showAddSwapDialog = false }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    onSaveDaySwap(
                        DaySwapEntity(
                            dateEpochDay = pickedDate.toEpochDay(),
                            mode = mode.name,
                            sourceDayOfWeek = if (mode == DaySwapMode.USE_WEEKDAY) sourceDay else null,
                            label = label.trim()
                        )
                    )
                    showAddSwapDialog = false
                }) { Text("保存") }
            }
        )
        if (showDatePicker) {
            GlintCalendarDialog(
                initialDate = pickedDate,
                title = "选择放假 / 调休日期",
                onDismiss = { showDatePicker = false },
                onConfirm = {
                    pickedDate = it
                    showDatePicker = false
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
        var startSec by remember { mutableIntStateOf(1) }
        var endSec by remember { mutableIntStateOf(2) }

        AlertDialog(
            onDismissRequest = { showAddExtraDialog = false },
            title = { Text("添加临时加课 / 考试") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PureSelectablePill(selected = type == CourseExceptionType.EXAM, onClick = { type = CourseExceptionType.EXAM }, label = "考试")
                        PureSelectablePill(selected = type == CourseExceptionType.EXTRA, onClick = { type = CourseExceptionType.EXTRA }, label = "临时加课")
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("名称 *（如：高数期末考试）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("教室 / 考场与座位号") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("日期：$pickedDate（点击修改）")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("第")
                        OutlinedButton(onClick = { if (startSec > 1) startSec-- }) { Text("-") }
                        Text("$startSec")
                        OutlinedButton(onClick = { if (startSec < 12) { startSec++; if (endSec < startSec) endSec = startSec } }) { Text("+") }
                        Text("至")
                        OutlinedButton(onClick = { if (endSec > startSec) endSec-- }) { Text("-") }
                        Text("$endSec")
                        OutlinedButton(onClick = { if (endSec < 12) endSec++ }) { Text("+") }
                        Text("节")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddExtraDialog = false }) { Text("取消") } },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    onSaveException(
                        CourseExceptionEntity(
                            type = type.name,
                            targetDateEpochDay = pickedDate.toEpochDay(),
                            targetStartSection = startSec,
                            targetEndSection = maxOf(startSec, endSec),
                            titleOverride = title.trim(),
                            locationOverride = location.trim().takeIf { it.isNotEmpty() }
                        )
                    )
                    showAddExtraDialog = false
                }) { Text("保存") }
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
    }
}
