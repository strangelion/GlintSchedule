package com.glintschedule.app.ui.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.GlintInlineDateTimeRow
import com.glintschedule.app.ui.theme.GlintPillChip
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
        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp, 14.dp, 14.dp, 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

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
        // Thumb-zone bottom action bar for effortless one-handed use
        HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.6f))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card.copy(alpha = 0.96f))
                .navigationBarsPadding()
        ) {
            AdaptiveCenteredColumn(maxWidth = 720.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddSwapDialog = true },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(GlintIcons.EventOff, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("放假 / 调休", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                    Button(
                        onClick = { showAddExtraDialog = true },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(GlintIcons.Plus, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("加课 / 考试", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showAddSwapDialog) {
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        )
        val blockDismissScroll = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    Offset(0f, available.y.coerceAtLeast(0f))
                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                    Velocity(0f, available.y.coerceAtLeast(0f))
            }
        }
        val modePager = rememberPagerState(initialPage = 0, pageCount = { 2 })
        val scope = rememberCoroutineScope()
        val mode = if (modePager.currentPage == 0) DaySwapMode.HOLIDAY else DaySwapMode.USE_WEEKDAY
        var startDate by remember { mutableStateOf(today) }
        var endDate by remember { mutableStateOf(today) }
        var expandedSlot by remember { mutableStateOf<String?>("start") }
        var sourceDay by remember { mutableIntStateOf(1) }
        var label by remember { mutableStateOf("") }
        val dayCount = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0L).toInt() + 1

        fun submitSwap() {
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

        ModalBottomSheet(
            onDismissRequest = { showAddSwapDialog = false },
            sheetState = sheetState,
            dragHandle = null,
            containerColor = colors.canvas,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(blockDismissScroll)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (mode == DaySwapMode.HOLIDAY) "添加放假停课" else "添加调休补课",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaySwapMode.entries.forEachIndexed { idx, m ->
                        GlintPillChip(
                            text = m.label,
                            active = modePager.currentPage == idx,
                            onClick = {
                                expandedSlot = "start"
                                scope.launch { modePager.animateScrollToPage(idx) }
                            }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text("左右划切换", fontSize = 11.sp, color = colors.textMuted, modifier = Modifier.align(Alignment.CenterVertically))
                }

                HorizontalPager(
                    state = modePager,
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) { page ->
                    PureCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (page == 0) {
                                GlintInlineDateTimeRow(
                                    label = "开始",
                                    date = startDate,
                                    dateExpanded = expandedSlot == "start",
                                    onToggleDate = { expandedSlot = if (expandedSlot == "start") null else "start" },
                                    onSelectDate = { picked ->
                                        startDate = picked
                                        if (endDate.isBefore(picked)) endDate = picked
                                    }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                                GlintInlineDateTimeRow(
                                    label = "结束",
                                    date = endDate,
                                    dateExpanded = expandedSlot == "end",
                                    onToggleDate = { expandedSlot = if (expandedSlot == "end") null else "end" },
                                    onSelectDate = { picked ->
                                        endDate = if (picked.isBefore(startDate)) startDate else picked
                                    }
                                )
                                Text(
                                    text = if (dayCount > 60) "单次最多支持 60 天（当前 $dayCount 天，将截断为前 60 天）" else "将停课共 $dayCount 天",
                                    fontSize = 11.5.sp,
                                    color = colors.accent,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                GlintInlineDateTimeRow(
                                    label = "调休日期",
                                    date = startDate,
                                    dateExpanded = expandedSlot == "start",
                                    onToggleDate = { expandedSlot = if (expandedSlot == "start") null else "start" },
                                    onSelectDate = { startDate = it }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                                Text("按哪一天的课表上课：", fontSize = 12.5.sp, color = colors.textSecondary)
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
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    placeholder = { Text("说明（如：国庆放假 / 补周四课）") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Thumb-zone bottom confirm/cancel bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddSwapDialog = false },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text("取消", fontSize = 14.sp, color = colors.textSecondary)
                    }
                    Button(
                        onClick = { submitSwap() },
                        modifier = Modifier.weight(1.4f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(GlintIcons.Check, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (mode == DaySwapMode.HOLIDAY) "保存放假" else "保存调休", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showAddExtraDialog) {
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        )
        val blockDismissScroll = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    Offset(0f, available.y.coerceAtLeast(0f))
                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                    Velocity(0f, available.y.coerceAtLeast(0f))
            }
        }
        val typePager = rememberPagerState(initialPage = 0, pageCount = { 2 })
        val scope = rememberCoroutineScope()
        val type = if (typePager.currentPage == 0) CourseExceptionType.EXAM else CourseExceptionType.EXTRA
        var title by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var pickedDate by remember { mutableStateOf(today) }
        var useExactTime by remember { mutableStateOf(true) }
        var startMinute by remember { mutableIntStateOf(9 * 60) }
        var endMinute by remember { mutableIntStateOf(11 * 60) }
        var expandedSlot by remember { mutableStateOf<String?>("start_time") }
        var startSec by remember { mutableIntStateOf(1) }
        var endSec by remember { mutableIntStateOf(2) }
        val canSave = title.isNotBlank()

        LaunchedEffect(typePager.currentPage) {
            useExactTime = typePager.currentPage == 0
            expandedSlot = if (useExactTime) "start_time" else "date"
        }

        fun submitExtra() {
            if (!canSave) return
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
        }

        ModalBottomSheet(
            onDismissRequest = { showAddExtraDialog = false },
            sheetState = sheetState,
            dragHandle = null,
            containerColor = colors.canvas,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(blockDismissScroll)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (type == CourseExceptionType.EXAM) "添加考试" else "添加临时加课",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlintPillChip(
                        text = "考试",
                        active = typePager.currentPage == 0,
                        onClick = { scope.launch { typePager.animateScrollToPage(0) } }
                    )
                    GlintPillChip(
                        text = "临时加课",
                        active = typePager.currentPage == 1,
                        onClick = { scope.launch { typePager.animateScrollToPage(1) } }
                    )
                    Spacer(Modifier.weight(1f))
                    Text("左右划切换", fontSize = 11.sp, color = colors.textMuted, modifier = Modifier.align(Alignment.CenterVertically))
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text(if (type == CourseExceptionType.EXAM) "名称 *（如：高数期末考试）" else "名称 *（如：实验补课）") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalPager(
                    state = typePager,
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) { _ ->
                    PureCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PureSegmentedControl(
                                items = listOf("精确时间", "按节次"),
                                selectedIndex = if (useExactTime) 0 else 1,
                                onSelect = {
                                    useExactTime = it == 0
                                    expandedSlot = if (useExactTime) "start_time" else "date"
                                }
                            )
                            HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                            if (useExactTime) {
                                GlintInlineDateTimeRow(
                                    label = "开始",
                                    date = pickedDate,
                                    dateExpanded = expandedSlot == "date",
                                    onToggleDate = { expandedSlot = if (expandedSlot == "date") null else "date" },
                                    onSelectDate = { pickedDate = it },
                                    showTime = true,
                                    hour = startMinute / 60,
                                    minute = startMinute % 60,
                                    timeExpanded = expandedSlot == "start_time",
                                    onToggleTime = { expandedSlot = if (expandedSlot == "start_time") null else "start_time" },
                                    onTimeChange = { h, m ->
                                        val picked = h * 60 + m
                                        val prevDur = (endMinute - startMinute).coerceAtLeast(30)
                                        startMinute = picked
                                        if (endMinute <= picked + 10) {
                                            endMinute = (picked + prevDur).coerceAtMost(23 * 60 + 59)
                                        }
                                    }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                                GlintInlineDateTimeRow(
                                    label = "结束",
                                    date = pickedDate,
                                    dateExpanded = false,
                                    onToggleDate = { expandedSlot = if (expandedSlot == "date") null else "date" },
                                    onSelectDate = { pickedDate = it },
                                    showTime = true,
                                    hour = endMinute / 60,
                                    minute = endMinute % 60,
                                    timeExpanded = expandedSlot == "end_time",
                                    onToggleTime = { expandedSlot = if (expandedSlot == "end_time") null else "end_time" },
                                    onTimeChange = { h, m ->
                                        endMinute = (h * 60 + m).coerceAtLeast(startMinute + 15)
                                    }
                                )
                                Text(
                                    "点击日期或时间胶囊原地展开调整 · 严格按精确时间提醒",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            } else {
                                GlintInlineDateTimeRow(
                                    label = "日期",
                                    date = pickedDate,
                                    dateExpanded = expandedSlot == "date",
                                    onToggleDate = { expandedSlot = if (expandedSlot == "date") null else "date" },
                                    onSelectDate = { pickedDate = it }
                                )
                                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text("第", fontSize = 13.sp, color = colors.textSecondary)
                                    TextButton(onClick = { if (startSec > 1) startSec-- }) { Text("-") }
                                    Text("$startSec", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.accent)
                                    TextButton(onClick = { if (startSec < 12) { startSec++; if (endSec < startSec) endSec = startSec } }) { Text("+") }
                                    Text("至", fontSize = 13.sp, color = colors.textSecondary)
                                    TextButton(onClick = { if (endSec > startSec) endSec-- }) { Text("-") }
                                    Text("$endSec", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.accent)
                                    TextButton(onClick = { if (endSec < 12) endSec++ }) { Text("+") }
                                    Text("节", fontSize = 13.sp, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    placeholder = { Text("教室 / 考场与座位号") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Thumb-zone bottom confirm/cancel bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddExtraDialog = false },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text("取消", fontSize = 14.sp, color = colors.textSecondary)
                    }
                    Button(
                        onClick = { submitExtra() },
                        enabled = canSave,
                        modifier = Modifier.weight(1.4f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(GlintIcons.Check, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (type == CourseExceptionType.EXAM) "保存考试" else "保存加课", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
