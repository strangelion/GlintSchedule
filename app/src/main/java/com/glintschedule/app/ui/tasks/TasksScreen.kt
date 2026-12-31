package com.glintschedule.app.ui.tasks

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalDockVisible
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.ui.theme.PureSegmentedControl
import com.glintschedule.app.ui.theme.PureSquircleFab
import com.glintschedule.app.util.TaskPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private fun taskWeekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> ""
}

@Composable
fun TasksScreen(
    state: AppUiState,
    onOpenQuickComposer: (courseId: Long?, launchCameraFirst: Boolean) -> Unit,
    onEditTask: (CourseTaskEntity) -> Unit,
    onCapturePhotoForTask: (CourseTaskEntity) -> Unit,
    onAskAiWithTask: (photoPath: String?, title: String, courseName: String) -> Unit,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onDeleteTask: (CourseTaskEntity) -> Unit,
    onDeleteCompleted: () -> Unit
) {
    val colors = LocalPureColors.current
    val dockVisible = LocalDockVisible.current
    val fabBottomPad by animateDpAsState(
        targetValue = if (dockVisible) 92.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "tasks_fab_pad"
    )
    val tabs = listOf("全部", "课前", "课后", "已完成")
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    var viewingPhotoTask by remember { mutableStateOf<CourseTaskEntity?>(null) }
    var actionSheetTask by remember { mutableStateOf<CourseTaskEntity?>(null) }
    var revealedTaskId by remember { mutableStateOf<Long?>(null) }

    val reminderFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm") }
    val hmFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val mdFmt = remember { DateTimeFormatter.ofPattern("MM/dd") }
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.tasks.size, state.courses.size, state.exceptions.size, state.daySwaps.size) {
        LocalDateTime.now()
    }

    LaunchedEffect(pagerState.currentPage) {
        revealedTaskId = null
    }

    val courseNameMap = remember(state.courses) {
        state.courses.associate { it.course.id to it.course.name }
    }

    val nextPreClassBadgeMap = remember(
        state.tasks,
        state.courses,
        state.semesterConfig,
        state.sectionTimes,
        state.exceptions,
        state.daySwaps,
        now
    ) {
        val map = mutableMapOf<Long, String>()
        val today = now.toLocalDate()
        for (task in state.tasks) {
            if (task.completed || !task.remindBeforeNextClass) continue
            val cid = task.courseId ?: continue
            val targetStart = task.targetDateEpochDay?.let { epoch ->
                val targetDate = LocalDate.ofEpochDay(epoch)
                if (targetDate.isAfter(today)) targetDate.atStartOfDay() else now
            } ?: now
            val occ = ScheduleCalculator.findUpcomingCourseOccurrences(
                courseId = cid,
                after = targetStart,
                config = state.semesterConfig,
                coursesWithSessions = state.courses,
                sectionTimes = state.sectionTimes,
                exceptions = state.exceptions,
                daySwaps = state.daySwaps,
                maxDays = 45,
                limit = 1
            ).firstOrNull()
            if (occ != null) {
                val rdt = occ.reminderDateTime
                val daysAway = ChronoUnit.DAYS.between(today, rdt.toLocalDate())
                val dayPart = if (daysAway in 0..6) taskWeekdayLabel(rdt.dayOfWeek.value) else rdt.format(mdFmt)
                map[task.id] = "课前 $dayPart ${rdt.format(hmFmt)}"
            }
        }
        map
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PureHeaderBar(
                title = "清单与作业",
                subtitle = "右滑完成 · 左滑编辑/删除 · 长按更多操作",
                actions = {
                    if (state.tasks.any { it.completed }) {
                        PureIconActionButton(
                            icon = GlintIcons.Sweep,
                            contentDescription = "清理已完成",
                            onClick = onDeleteCompleted
                        )
                    }
                }
            )

            AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PureSegmentedControl(
                        items = tabs,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { page ->
                        val pageTasks = remember(state.tasks, page) {
                            when (page) {
                                1 -> state.tasks.filter { !it.completed && it.triggerPhase == TaskTriggerPhase.PRE_CLASS.name }
                                2 -> state.tasks.filter { !it.completed && it.triggerPhase == TaskTriggerPhase.POST_CLASS.name }
                                3 -> state.tasks.filter { it.completed }
                                else -> state.tasks.filter { !it.completed }
                            }
                        }
                        if (pageTasks.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("暂无待办事项", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "可从桌面长按图标、灵动岛通知栏或右下角「+」速记作业与拍板书，支持下节课前提醒和定时提醒。",
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 96.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(pageTasks, key = { it.id }) { task ->
                                    val phaseLabel = runCatching { TaskTriggerPhase.valueOf(task.triggerPhase).label }.getOrDefault("待办")
                                    val courseName = task.courseId?.let { courseNameMap[it] } ?: "通用课程"
                                    val preClassBadge = nextPreClassBadgeMap[task.id]
                                        ?: if (!task.completed && task.courseId != null && task.remindBeforeNextClass) "下节课提醒" else null
                                    val customReminderLabel = task.customReminderAtMillis
                                        ?.takeIf { !task.completed }
                                        ?.let { ms ->
                                            val label = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().format(reminderFmt)
                                            "定时 $label"
                                        }

                                    SwipeableTaskCard(
                                        task = task,
                                        phaseLabel = phaseLabel,
                                        courseName = courseName,
                                        preClassBadge = preClassBadge,
                                        customReminderLabel = customReminderLabel,
                                        isRevealed = revealedTaskId == task.id,
                                        onRevealChange = { reveal ->
                                            revealedTaskId = if (reveal) task.id else if (revealedTaskId == task.id) null else revealedTaskId
                                        },
                                        onToggleTask = {
                                            revealedTaskId = null
                                            onToggleTask(task)
                                        },
                                        onEditTask = {
                                            revealedTaskId = null
                                            onEditTask(task)
                                        },
                                        onDeleteTask = {
                                            revealedTaskId = null
                                            onDeleteTask(task)
                                        },
                                        onLongPress = {
                                            revealedTaskId = null
                                            actionSheetTask = task
                                        },
                                        onViewPhoto = {
                                            revealedTaskId = null
                                            viewingPhotoTask = task
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        PureSquircleFab(
            icon = GlintIcons.Plus,
            contentDescription = "新增作业/待办",
            onClick = { onOpenQuickComposer(null, false) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomPad)
        )
    }

    actionSheetTask?.let { task ->
        val cName = task.courseId?.let { courseNameMap[it] }.orEmpty()
        TaskActionBottomSheet(
            task = task,
            courseName = cName.ifBlank { "通用课程" },
            onDismiss = { actionSheetTask = null },
            onToggleComplete = {
                actionSheetTask = null
                onToggleTask(task)
            },
            onEdit = {
                actionSheetTask = null
                onEditTask(task)
            },
            onCapturePhoto = {
                actionSheetTask = null
                onCapturePhotoForTask(task)
            },
            onViewPhoto = {
                actionSheetTask = null
                viewingPhotoTask = task
            },
            onAskAi = {
                actionSheetTask = null
                onAskAiWithTask(task.photoPath, task.title, cName)
            },
            onDelete = {
                actionSheetTask = null
                onDeleteTask(task)
            }
        )
    }

    viewingPhotoTask?.let { task ->
        val path = task.photoPath
        if (!path.isNullOrBlank()) {
            val cName = task.courseId?.let { courseNameMap[it] }.orEmpty()
            TaskPhotoViewerDialog(
                photoPath = path,
                title = task.title,
                onDismiss = { viewingPhotoTask = null },
                onAskAi = { onAskAiWithTask(path, task.title, cName) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableTaskCard(
    task: CourseTaskEntity,
    phaseLabel: String,
    courseName: String,
    preClassBadge: String?,
    customReminderLabel: String?,
    isRevealed: Boolean,
    onRevealChange: (Boolean) -> Unit,
    onToggleTask: () -> Unit,
    onEditTask: () -> Unit,
    onDeleteTask: () -> Unit,
    onLongPress: () -> Unit,
    onViewPhoto: () -> Unit
) {
    val colors = LocalPureColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val completeThresholdPx = with(density) { 76.dp.toPx() }
    val revealWidthPx = with(density) { 144.dp.toPx() }
    val revealTriggerPx = with(density) { 56.dp.toPx() }
    val offsetX = remember(task.id) { Animatable(0f) }
    var crossedRightHaptic by remember(task.id) { mutableStateOf(false) }
    var crossedDeepDeleteHaptic by remember(task.id) { mutableStateOf(false) }

    val photoPath = task.photoPath
    val thumb by produceState<ImageBitmap?>(initialValue = null, photoPath) {
        value = if (!photoPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                TaskPhotoStore.decodeThumbnail(photoPath, 200)?.asImageBitmap()
            }
        } else null
    }

    LaunchedEffect(isRevealed) {
        if (!isRevealed && offsetX.value < 0f) {
            offsetX.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 460f))
        }
    }

    val shape = RoundedCornerShape(14.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
    ) {
        val cardWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val deepDeletePx = cardWidthPx * 0.55f
        val curOffset = offsetX.value
        val isDeepDelete = curOffset <= -deepDeletePx

        // Gap-clipped action reveal (HyperOS / iOS Liquid Glass style) so action pills
        // never draw underneath or bleed through the translucent glass task card.
        if (curOffset > 1f) {
            val revealedDp = (with(density) { curOffset.toDp() } - 6.dp).coerceAtLeast(0.dp)
            if (revealedDp > 2.dp) {
                val completeColor = if (task.completed) colors.accent else Color(0xFF16A34A)
                val ready = curOffset >= completeThresholdPx
                Box(
                    modifier = Modifier
                        .matchParentSize(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier
                            .width(revealedDp)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(completeColor.copy(alpha = if (ready) 0.96f else 0.78f))
                            .padding(horizontal = if (revealedDp >= 52.dp) 12.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (task.completed) GlintIcons.Refresh else GlintIcons.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        if (revealedDp >= 52.dp) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (task.completed) "恢复" else "完成",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        } else if (curOffset < -1f) {
            val revealedDp = (with(density) { (-curOffset).toDp() } - 6.dp).coerceAtLeast(0.dp)
            if (revealedDp > 2.dp) {
                Box(
                    modifier = Modifier.matchParentSize(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (isDeepDelete) {
                        Row(
                            modifier = Modifier
                                .width(revealedDp)
                                .fillMaxHeight()
                                .clip(shape)
                                .background(Color(0xFFDC2626))
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(GlintIcons.Trash, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("松手删除", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    } else {
                        val showLabels = revealedDp >= 84.dp
                        Row(
                            modifier = Modifier
                                .width(revealedDp)
                                .fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(shape)
                                    .background(Color(0xFF2563EB))
                                    .clickable {
                                        scope.launch {
                                            offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 460f))
                                        }
                                        onEditTask()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(GlintIcons.Edit, contentDescription = "编辑", tint = Color.White, modifier = Modifier.size(17.dp))
                                    if (showLabels) {
                                        Text("编辑", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(shape)
                                    .background(Color(0xFFDC2626))
                                    .clickable { onDeleteTask() },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(GlintIcons.Trash, contentDescription = "删除", tint = Color.White, modifier = Modifier.size(17.dp))
                                    if (showLabels) {
                                        Text("删除", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Foreground draggable & long-pressable card
        val draggableState = rememberDraggableState { delta ->
            val next = (offsetX.value + delta).coerceIn(-cardWidthPx * 0.82f, completeThresholdPx * 1.45f)
            scope.launch { offsetX.snapTo(next) }
            if (next > 0f && !isRevealed) {
                if (next >= completeThresholdPx && !crossedRightHaptic) {
                    crossedRightHaptic = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else if (next < completeThresholdPx) {
                    crossedRightHaptic = false
                }
            }
            if (next < 0f) {
                if (next <= -deepDeletePx && !crossedDeepDeleteHaptic) {
                    crossedDeepDeleteHaptic = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } else if (next > -deepDeletePx) {
                    crossedDeepDeleteHaptic = false
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        crossedRightHaptic = false
                        crossedDeepDeleteHaptic = false
                        if (!isRevealed) onRevealChange(false)
                    },
                    onDragStopped = {
                        val end = offsetX.value
                        when {
                            end >= completeThresholdPx -> {
                                onToggleTask()
                                offsetX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
                            }
                            end <= -deepDeletePx -> {
                                onDeleteTask()
                                offsetX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
                            }
                            end <= -revealTriggerPx -> {
                                onRevealChange(true)
                                offsetX.animateTo(-revealWidthPx, spring(dampingRatio = 0.82f, stiffness = 440f))
                            }
                            else -> {
                                onRevealChange(false)
                                offsetX.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 460f))
                            }
                        }
                    }
                )
        ) {
            PureCard(cornerRadius = 14.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (offsetX.value < -10f) {
                                    onRevealChange(false)
                                    scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 460f)) }
                                } else {
                                    onEditTask()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress()
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleTask) {
                        Icon(
                            imageVector = if (task.completed) GlintIcons.CheckBoxChecked else GlintIcons.CheckBoxEmpty,
                            contentDescription = if (task.completed) "标为未完成" else "标为已完成",
                            tint = if (task.completed) colors.accent else colors.textMuted
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Text(
                            text = task.title,
                            fontWeight = FontWeight.Medium,
                            color = if (task.completed) colors.textMuted else colors.textPrimary,
                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(phaseLabel, fontSize = 10.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
                            }
                            if (preClassBadge != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(colors.cardSubtle)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(preClassBadge, fontSize = 9.5.sp, color = colors.textSecondary, maxLines = 1)
                                }
                            }
                            if (customReminderLabel != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(colors.warning.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(customReminderLabel, fontSize = 9.5.sp, color = colors.warning, maxLines = 1)
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = courseName + if (task.isRecurring) " · 每次提醒" else "",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!photoPath.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardSubtle)
                                .clickable { onViewPhoto() }
                        ) {
                            thumb?.let { bmp ->
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "查看板书照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskActionBottomSheet(
    task: CourseTaskEntity,
    courseName: String,
    onDismiss: () -> Unit,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onCapturePhoto: () -> Unit,
    onViewPhoto: () -> Unit,
    onAskAi: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalPureColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                Text(
                    text = task.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(text = courseName, fontSize = 12.sp, color = colors.textMuted)
            }
            HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.65f))
            Spacer(Modifier.height(4.dp))

            TaskSheetActionRow(
                icon = if (task.completed) GlintIcons.Refresh else GlintIcons.CheckCircle,
                label = if (task.completed) "恢复未完成" else "标记已完成",
                tint = if (task.completed) colors.accent else Color(0xFF16A34A),
                onClick = onToggleComplete
            )
            TaskSheetActionRow(
                icon = GlintIcons.Edit,
                label = "编辑内容与提醒时间",
                tint = colors.textPrimary,
                onClick = onEdit
            )
            TaskSheetActionRow(
                icon = GlintIcons.Camera,
                label = if (task.photoPath.isNullOrBlank()) "拍摄板书照片" else "更换板书照片",
                tint = colors.textPrimary,
                onClick = onCapturePhoto
            )
            if (!task.photoPath.isNullOrBlank()) {
                TaskSheetActionRow(
                    icon = GlintIcons.ImageFrame,
                    label = "查看板书照片",
                    tint = colors.textPrimary,
                    onClick = onViewPhoto
                )
            }
            TaskSheetActionRow(
                icon = GlintIcons.Sparkles,
                label = "发给 AI 看图/整理",
                tint = colors.accent,
                onClick = onAskAi
            )
            HorizontalDivider(
                thickness = 0.6.dp,
                color = colors.border.copy(alpha = 0.55f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            TaskSheetActionRow(
                icon = GlintIcons.Trash,
                label = "删除该条待办",
                tint = Color(0xFFDC2626),
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun TaskSheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = tint)
    }
}
