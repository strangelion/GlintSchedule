package com.glintschedule.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncConflictEngine
import com.glintschedule.sync.SyncCourse
import com.glintschedule.sync.SyncDaySwap
import com.glintschedule.sync.SyncKeyGenerator
import com.glintschedule.sync.SyncSession
import com.glintschedule.sync.SyncWeekMask
import java.time.LocalDate

@Composable
fun DesktopScheduleView(
    snapshot: GlintSyncSnapshot,
    shortcutEvent: DesktopShortcutEvent? = null,
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onAddTaskForCourse: (String) -> Unit = {},
    onAskAiForCourse: (String) -> Unit = {},
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val density = LocalDensity.current
    val realCurrentWeek = remember(snapshot.semester.startDateEpochDay) {
        SyncWeekMask.currentWeekNumber(snapshot.semester.startDateEpochDay).coerceIn(1, snapshot.semester.totalWeeks.coerceAtLeast(1))
    }
    var viewWeek by remember(realCurrentWeek) { mutableStateOf(realCurrentWeek) }
    var selectedCourse by remember { mutableStateOf<SyncCourse?>(null) }
    var menuCellKey by remember { mutableStateOf<String?>(null) }
    var dragRange by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val nameFocus = remember { FocusRequester() }
    val totalWeeks = snapshot.semester.totalWeeks.coerceAtLeast(1)

    LaunchedEffect(shortcutEvent?.seq) {
        val ev = shortcutEvent ?: return@LaunchedEffect
        when (ev.action) {
            DesktopShortcutAction.PREV_WEEK -> viewWeek = (viewWeek - 1).coerceAtLeast(1)
            DesktopShortcutAction.NEXT_WEEK -> viewWeek = (viewWeek + 1).coerceAtMost(totalWeeks)
            DesktopShortcutAction.JUMP_TODAY -> viewWeek = realCurrentWeek
            DesktopShortcutAction.NEW_ITEM -> {
                selectedCourse = null
                runCatching { nameFocus.requestFocus() }
            }
            DesktopShortcutAction.ESCAPE -> {
                selectedCourse = null
                menuCellKey = null
            }
            else -> Unit
        }
    }

    var formName by remember { mutableStateOf("") }
    var formTeacher by remember { mutableStateOf("") }
    var formLocation by remember { mutableStateOf("") }
    var formDay by remember { mutableStateOf("1") }
    var formStartSec by remember { mutableStateOf("1") }
    var formEndSec by remember { mutableStateOf("2") }
    var formStartWeek by remember { mutableStateOf("1") }
    var formEndWeek by remember { mutableStateOf("16") }
    var formHolidayDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var formHolidayLabel by remember { mutableStateOf("放假") }

    val collisions = remember(snapshot.courses) { SyncConflictEngine.detectScheduleCollisions(snapshot.courses) }
    val days = if (snapshot.semester.showWeekends) (1..7).toList() else (1..5).toList()
    val maxSection = remember(snapshot.sectionTimes) { snapshot.sectionTimes.maxOfOrNull { it.sectionNumber } ?: 12 }
    val timeMap = remember(snapshot.sectionTimes) { snapshot.sectionTimes.associateBy { it.sectionNumber } }
    val swapByDate = remember(snapshot.daySwaps) { snapshot.daySwaps.associateBy { it.dateEpochDay } }

    fun loadCourseToForm(course: SyncCourse) {
        selectedCourse = course
        formName = course.name
        formTeacher = course.teacher
        formLocation = course.location
        val s = course.sessions.firstOrNull()
        if (s != null) {
            formDay = s.dayOfWeek.toString()
            formStartSec = s.startSection.toString()
            formEndSec = s.endSection.toString()
        }
    }

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Left: Weekly Timetable Grid
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("第 $viewWeek 周课表", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Text("${snapshot.semester.semesterName} · 共 ${snapshot.courses.size} 门课程", fontSize = 12.sp, color = c.textSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DesktopIconButton(
                        icon = DesktopGlintIcons.ChevronLeft,
                        contentDescription = "上一周",
                        onClick = { viewWeek = (viewWeek - 1).coerceAtLeast(1) }
                    )
                    DesktopPill(
                        label = "第 $viewWeek / ${snapshot.semester.totalWeeks} 周",
                        selected = viewWeek == realCurrentWeek,
                        onClick = { viewWeek = realCurrentWeek }
                    )
                    DesktopIconButton(
                        icon = DesktopGlintIcons.ChevronRight,
                        contentDescription = "下一周",
                        onClick = { viewWeek = (viewWeek + 1).coerceAtMost(snapshot.semester.totalWeeks.coerceAtLeast(1)) }
                    )
                    if (viewWeek != realCurrentWeek) {
                        DesktopGhostButton(text = "回到本周", onClick = { viewWeek = realCurrentWeek })
                    }
                }
            }

            if (collisions.isNotEmpty()) {
                DesktopCard(
                    backgroundColor = c.danger.copy(alpha = 0.08f),
                    borderColor = c.danger.copy(alpha = 0.45f),
                    cornerRadius = 12.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(DesktopGlintIcons.Warning, null, tint = c.danger, modifier = Modifier.size(16.dp))
                            Text(
                                text = "检测到 ${collisions.size} 处排课时间冲突",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.danger
                            )
                        }
                        collisions.take(3).forEach { col ->
                            Text(
                                text = "• ${col.courseAName} ↔ ${col.courseBName}：${SyncWeekMask.weekdayLabel(col.dayOfWeek)} ${col.overlapSections} (${col.overlapWeeks})",
                                fontSize = 11.5.sp,
                                color = c.textPrimary
                            )
                        }
                    }
                }
            }

            DesktopCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(totalWeeks) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isShiftPressed) {
                                    val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                    val amt = if (kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)) delta.x else delta.y
                                    if (amt > 0.2f) {
                                        viewWeek = (viewWeek + 1).coerceAtMost(totalWeeks)
                                        event.changes.forEach { it.consume() }
                                    } else if (amt < -0.2f) {
                                        viewWeek = (viewWeek - 1).coerceAtLeast(1)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth().background(c.subtle.copy(alpha = 0.65f)).padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(60.dp), contentAlignment = Alignment.Center) {
                            Text("节次", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                        }
                        days.forEach { d ->
                            val date = SyncWeekMask.dateForWeekAndDay(snapshot.semester.startDateEpochDay, viewWeek, d)
                            val swap = swapByDate[date.toEpochDay()]
                            val isToday = date == LocalDate.now()
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isToday) c.accent else Color.Transparent)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = SyncWeekMask.weekdayLabel(d),
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isToday) Color.White else c.textPrimary
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("${date.monthValue}/${date.dayOfMonth}")
                                        if (swap != null) append(if (swap.mode == "HOLIDAY") " 假" else " 调")
                                    },
                                    fontSize = 10.sp,
                                    color = if (swap != null) c.warning else if (isToday) c.accent else c.textMuted
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = c.border.copy(alpha = 0.65f), thickness = 0.8.dp)

                    val gridScrollState = rememberScrollState()
                    val rowHeight = 58.dp
                    val totalGridHeight = rowHeight * maxSection
                    val rowHeightPx = with(density) { rowHeight.toPx() }.coerceAtLeast(1f)
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(gridScrollState)
                                .padding(end = 8.dp)
                        ) {
                            // Left section time column
                            Column(modifier = Modifier.width(60.dp).height(totalGridHeight)) {
                                for (sec in 1..maxSection) {
                                    val t = timeMap[sec]
                                    Column(
                                        modifier = Modifier.fillMaxWidth().height(rowHeight),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("$sec", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                        if (t != null) {
                                            Text(SyncWeekMask.formatMinute(t.startMinuteOfDay), fontSize = 9.5.sp, color = c.textMuted)
                                        }
                                    }
                                }
                            }

                            // Per-day columns: empty cells with long-press drag-to-create + spanning course cards
                            days.forEach { d ->
                                val date = SyncWeekMask.dateForWeekAndDay(snapshot.semester.startDateEpochDay, viewWeek, d)
                                val swap = swapByDate[date.toEpochDay()]
                                val isToday = date == LocalDate.now()
                                val effectiveDay = when {
                                    swap?.mode == "HOLIDAY" -> -1
                                    swap?.mode == "USE_WEEKDAY" -> swap.sourceDayOfWeek ?: d
                                    else -> d
                                }
                                val daySessions = remember(snapshot.courses, effectiveDay, viewWeek) {
                                    if (effectiveDay < 0) emptyList() else snapshot.courses.flatMap { course ->
                                        if (course.isUnscheduled) emptyList()
                                        else course.sessions
                                            .filter { it.dayOfWeek == effectiveDay && SyncWeekMask.isActiveInWeek(it.weeksMask, viewWeek) }
                                            .map { course to it }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).height(totalGridHeight)) {
                                    // Background empty-slot grid with anchor locked at down.position.y (t = 0ms)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(d, maxSection) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    val cellH = (size.height.toFloat() / maxSection.coerceAtLeast(1)).coerceAtLeast(1f)
                                                    fun secAt(y: Float): Int =
                                                        kotlin.math.floor(y / cellH).toInt().coerceIn(0, maxSection - 1) + 1

                                                    val anchorSec = secAt(down.position.y)
                                                    if (currentEvent.buttons.isSecondaryPressed) {
                                                        down.consume()
                                                        menuCellKey = "$d-$anchorSec"
                                                        return@awaitEachGesture
                                                    }

                                                    val slop = viewConfiguration.touchSlop
                                                    var endedEarly = false
                                                    var movedPastSlop = false
                                                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                        while (true) {
                                                            val ev = awaitPointerEvent()
                                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                            if (!ch.pressed) {
                                                                endedEarly = true
                                                                ch.consume()
                                                                break
                                                            }
                                                            if ((ch.position - down.position).getDistance() > slop) {
                                                                movedPastSlop = true
                                                                break
                                                            }
                                                        }
                                                    }

                                                    if (endedEarly) {
                                                        selectedCourse = null
                                                        formDay = d.toString()
                                                        formStartSec = anchorSec.toString()
                                                        formEndSec = (anchorSec + 1).coerceAtMost(maxSection).toString()
                                                        runCatching { nameFocus.requestFocus() }
                                                        return@awaitEachGesture
                                                    }
                                                    if (movedPastSlop) {
                                                        return@awaitEachGesture
                                                    }

                                                    // Long-press activated — anchor strictly remains anchorSec from t=0ms
                                                    var curSec = anchorSec
                                                    var dragMoved = false
                                                    dragRange = Triple(d, anchorSec, anchorSec)
                                                    while (true) {
                                                        val ev = awaitPointerEvent()
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        ch.consume()
                                                        if (!ch.pressed) break
                                                        val nextSec = secAt(ch.position.y)
                                                        if (nextSec != anchorSec || kotlin.math.abs(ch.position.y - down.position.y) > 8f) {
                                                            dragMoved = true
                                                        }
                                                        if (nextSec != curSec) {
                                                            curSec = nextSec
                                                            dragRange = Triple(d, anchorSec, curSec)
                                                        }
                                                    }
                                                    dragRange = null
                                                    if (dragMoved || curSec != anchorSec) {
                                                        val s = minOf(anchorSec, curSec)
                                                        val e = maxOf(anchorSec, curSec)
                                                        selectedCourse = null
                                                        formDay = d.toString()
                                                        formStartSec = s.toString()
                                                        formEndSec = e.toString()
                                                        runCatching { nameFocus.requestFocus() }
                                                        onNotify("已选定 ${SyncWeekMask.weekdayLabel(d)} 第${s}-${e}节，输入课程名即可添加")
                                                    } else {
                                                        menuCellKey = "$d-$anchorSec"
                                                    }
                                                }
                                            }
                                    ) {
                                        for (sec in 1..maxSection) {
                                            val cellKey = "$d-$sec"
                                            val interactionSource = remember(cellKey) { MutableInteractionSource() }
                                            val hovered by interactionSource.collectIsHoveredAsState()
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(rowHeight)
                                                    .hoverable(interactionSource)
                                                    .background(
                                                        when {
                                                            hovered -> c.accent.copy(alpha = if (c.isDark) 0.12f else 0.08f)
                                                            isToday -> c.accent.copy(alpha = 0.04f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .border(0.35.dp, c.border.copy(alpha = 0.45f))
                                            ) {
                                                DropdownMenu(
                                                    expanded = menuCellKey == cellKey,
                                                    onDismissRequest = { menuCellKey = null }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("在此节次添加课程") },
                                                        leadingIcon = { Icon(DesktopGlintIcons.Plus, null, modifier = Modifier.size(16.dp)) },
                                                        onClick = {
                                                            menuCellKey = null
                                                            selectedCourse = null
                                                            formDay = d.toString()
                                                            formStartSec = sec.toString()
                                                            formEndSec = (sec + 1).coerceAtMost(maxSection).toString()
                                                            runCatching { nameFocus.requestFocus() }
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("将此日设为放假停课") },
                                                        leadingIcon = { Icon(DesktopGlintIcons.Warning, null, modifier = Modifier.size(16.dp)) },
                                                        onClick = {
                                                            menuCellKey = null
                                                            val rest = snapshot.daySwaps.filterNot { it.dateEpochDay == date.toEpochDay() }
                                                            onUpdateSnapshot(
                                                                snapshot.copy(
                                                                    daySwaps = (rest + SyncDaySwap(date.toEpochDay(), "HOLIDAY", label = "放假")).sortedBy { it.dateEpochDay },
                                                                    exportedAtMillis = System.currentTimeMillis()
                                                                )
                                                            )
                                                            onNotify("已将 $date 设为放假停课")
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Foreground spanning course cards
                                    daySessions.forEachIndexed { idx, (course, s) ->
                                        val start = s.startSection.coerceIn(1, maxSection)
                                        val end = s.endSection.coerceIn(start, maxSection)
                                        val span = end - start + 1
                                        val overlaps = daySessions.count { (_, other) ->
                                            other !== s && other.startSection <= end && other.endSection >= start
                                        } > 0
                                        val cardKey = "card-$d-${course.syncKey}-${s.startSection}-${s.endSection}-$idx"
                                        val base = parseHexColor(course.colorHex)
                                        val cardShape = RoundedCornerShape(9.dp)
                                        val topOffset = rowHeight * (start - 1) + 2.5.dp
                                        val cardHeight = (rowHeight * span - 5.dp).coerceAtLeast(28.dp)
                                        val cardInteraction = remember(cardKey) { MutableInteractionSource() }
                                        val cardHovered by cardInteraction.collectIsHoveredAsState()

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(cardHeight)
                                                .offset(y = topOffset)
                                                .padding(horizontal = 2.5.dp)
                                                .hoverable(cardInteraction)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(cardShape)
                                                    .background(
                                                        base.copy(
                                                            alpha = if (c.isDark) {
                                                                if (cardHovered) 0.42f else 0.30f
                                                            } else {
                                                                if (cardHovered) 0.24f else 0.16f
                                                            }
                                                        )
                                                    )
                                                    .border(
                                                        width = if (overlaps) 1.3.dp else if (cardHovered) 1.2.dp else 0.8.dp,
                                                        color = if (overlaps) c.danger else base.copy(alpha = if (cardHovered) 0.85f else 0.48f),
                                                        shape = cardShape
                                                    )
                                                    .desktopContextTrigger(
                                                        onClick = {
                                                            loadCourseToForm(course)
                                                            runCatching { nameFocus.requestFocus() }
                                                        },
                                                        onContextMenu = { menuCellKey = cardKey }
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(if (overlaps) c.danger else base)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = course.name,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = c.textPrimary,
                                                        maxLines = if (span >= 2) 3 else 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val loc = s.locationOverride?.takeIf { it.isNotBlank() } ?: course.location
                                                    if (loc.isNotBlank()) {
                                                        Text(
                                                            text = "@$loc",
                                                            fontSize = 9.5.sp,
                                                            color = c.textSecondary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = menuCellKey == cardKey,
                                                onDismissRequest = { menuCellKey = null }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("编辑课程") },
                                                    leadingIcon = { Icon(DesktopGlintIcons.Edit, null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        menuCellKey = null
                                                        loadCourseToForm(course)
                                                        runCatching { nameFocus.requestFocus() }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("为该课添加待办") },
                                                    leadingIcon = { Icon(DesktopGlintIcons.Tasks, null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        menuCellKey = null
                                                        onAddTaskForCourse(course.name)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("让 AI 协助规划") },
                                                    leadingIcon = { Icon(DesktopGlintIcons.Sparkles, null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        menuCellKey = null
                                                        onAskAiForCourse("帮我规划课程「${course.name}」的预习/复习与作业安排，并检查是否有冲突。")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("删除该课程", color = c.danger) },
                                                    leadingIcon = { Icon(DesktopGlintIcons.Trash, null, tint = c.danger, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        menuCellKey = null
                                                        onUpdateSnapshot(
                                                            snapshot.copy(
                                                                courses = snapshot.courses.filterNot { it.name == course.name },
                                                                exportedAtMillis = System.currentTimeMillis()
                                                            )
                                                        )
                                                        onNotify("已删除课程「${course.name}」")
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    // Live drag-to-create selection preview (e.g. 2-6 节)
                                    dragRange?.takeIf { it.first == d }?.let { sel ->
                                        val s = minOf(sel.second, sel.third).coerceIn(1, maxSection)
                                        val e = maxOf(sel.second, sel.third).coerceIn(s, maxSection)
                                        val span = e - s + 1
                                        val topOffset = rowHeight * (s - 1) + 2.dp
                                        val boxHeight = (rowHeight * span - 4.dp).coerceAtLeast(28.dp)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(boxHeight)
                                                .offset(y = topOffset)
                                                .padding(horizontal = 2.5.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(c.accent.copy(alpha = 0.22f))
                                                .border(1.8.dp, c.accent, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (s == e) "第${s}节\n松手创建" else "第${s}-${e}节\n松手创建",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = c.accent,
                                                textAlign = TextAlign.Center,
                                                lineHeight = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        VerticalScrollbar(
                            adapter = rememberScrollbarAdapter(gridScrollState),
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        )
                    }
                }
            }
        }

        // Right: Inspector Pane
        DesktopCard(modifier = Modifier.width(310.dp).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedCourse != null) "编辑课程" else "新增课程",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                    if (selectedCourse != null) {
                        DesktopIconButton(
                            icon = DesktopGlintIcons.Close,
                            contentDescription = "取消编辑",
                            onClick = {
                                selectedCourse = null
                                formName = ""; formTeacher = ""; formLocation = ""
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = formName,
                    onValueChange = { formName = it },
                    label = { Text("课程名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(nameFocus)
                )
                OutlinedTextField(
                    value = formTeacher,
                    onValueChange = { formTeacher = it },
                    label = { Text("教师") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formLocation,
                    onValueChange = { formLocation = it },
                    label = { Text("教室地点") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = formDay,
                        onValueChange = { formDay = it.filter(Char::isDigit).take(1) },
                        label = { Text("星期") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formStartSec,
                        onValueChange = { formStartSec = it.filter(Char::isDigit).take(2) },
                        label = { Text("起始节") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formEndSec,
                        onValueChange = { formEndSec = it.filter(Char::isDigit).take(2) },
                        label = { Text("结束节") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = formStartWeek,
                        onValueChange = { formStartWeek = it.filter(Char::isDigit).take(2) },
                        label = { Text("起始周") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formEndWeek,
                        onValueChange = { formEndWeek = it.filter(Char::isDigit).take(2) },
                        label = { Text("结束周") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopPrimaryButton(
                        text = if (selectedCourse != null) "保存更新" else "添加课程",
                        icon = if (selectedCourse != null) DesktopGlintIcons.Check else DesktopGlintIcons.Plus,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val name = formName.trim()
                            if (name.isEmpty()) {
                                onNotify("请填写课程名称")
                                return@DesktopPrimaryButton
                            }
                            val d = formDay.toIntOrNull()?.coerceIn(1, 7) ?: 1
                            val ss = formStartSec.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            val es = (formEndSec.toIntOrNull() ?: ss).coerceAtLeast(ss)
                            val sw = formStartWeek.toIntOrNull()?.coerceIn(1, 40) ?: 1
                            val ew = (formEndWeek.toIntOrNull() ?: 16).coerceIn(sw, 40)
                            val session = SyncSession(d, ss, es, weeksMask = SyncWeekMask.fromRange(sw, ew))
                            val palette = listOf("#5B8FB9", "#65A88D", "#E09F5A", "#9E7BB5", "#D97B7B", "#52A8A8")
                            val prev = selectedCourse
                            val nextCourse = (prev ?: SyncCourse(
                                syncKey = SyncKeyGenerator.courseKey(name, formTeacher),
                                name = name,
                                colorHex = palette[snapshot.courses.size % palette.size]
                            )).copy(
                                syncKey = SyncKeyGenerator.courseKey(name, formTeacher),
                                name = name,
                                teacher = formTeacher.trim(),
                                location = formLocation.trim(),
                                isUnscheduled = false,
                                sessions = if (prev != null) (prev.sessions.drop(1) + session).distinct() else listOf(session)
                            )
                            val rest = snapshot.courses.filterNot {
                                SyncKeyGenerator.normalize(it.name) == SyncKeyGenerator.normalize(prev?.name ?: name)
                            }
                            val updatedCourses = rest + nextCourse
                            onUpdateSnapshot(snapshot.copy(courses = updatedCourses, exportedAtMillis = System.currentTimeMillis()))
                            val colCount = SyncConflictEngine.detectScheduleCollisions(updatedCourses).size
                            onNotify(if (colCount > 0) "已保存「$name」（当前有 $colCount 处时间冲突）" else "已保存课程「$name」")
                            selectedCourse = null
                            formName = ""; formTeacher = ""; formLocation = ""
                        }
                    )

                    if (selectedCourse != null) {
                        DesktopGhostButton(
                            text = "删除",
                            icon = DesktopGlintIcons.Trash,
                            tint = c.danger,
                            onClick = {
                                val target = selectedCourse!!
                                onUpdateSnapshot(
                                    snapshot.copy(
                                        courses = snapshot.courses.filterNot { it.name == target.name },
                                        exportedAtMillis = System.currentTimeMillis()
                                    )
                                )
                                selectedCourse = null
                                formName = ""; formTeacher = ""; formLocation = ""
                                onNotify("已删除课程「${target.name}」")
                            }
                        )
                    }
                }

                HorizontalDivider(color = c.border.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 4.dp))
                Text("快速放假设置", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                OutlinedTextField(
                    value = formHolidayDate,
                    onValueChange = { formHolidayDate = it },
                    label = { Text("日期 (YYYY-MM-DD)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formHolidayLabel,
                    onValueChange = { formHolidayLabel = it },
                    label = { Text("备注") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopGhostButton(
                        text = "设为放假",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            runCatching { LocalDate.parse(formHolidayDate.trim()) }.onSuccess { dt ->
                                val rest = snapshot.daySwaps.filterNot { it.dateEpochDay == dt.toEpochDay() }
                                onUpdateSnapshot(
                                    snapshot.copy(
                                        daySwaps = (rest + SyncDaySwap(dt.toEpochDay(), "HOLIDAY", label = formHolidayLabel.ifBlank { "放假" })).sortedBy { it.dateEpochDay },
                                        exportedAtMillis = System.currentTimeMillis()
                                    )
                                )
                                onNotify("已设置 $dt 放假停课")
                            }.onFailure { onNotify("日期格式应为 YYYY-MM-DD") }
                        }
                    )
                    DesktopGhostButton(
                        text = "清除",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            runCatching { LocalDate.parse(formHolidayDate.trim()) }.onSuccess { dt ->
                                val rest = snapshot.daySwaps.filterNot { it.dateEpochDay == dt.toEpochDay() }
                                onUpdateSnapshot(snapshot.copy(daySwaps = rest, exportedAtMillis = System.currentTimeMillis()))
                                onNotify("已清除 $dt 放假/调休")
                            }
                        }
                    )
                }
            }
        }
    }
}
