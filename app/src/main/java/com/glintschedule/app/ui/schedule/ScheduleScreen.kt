package com.glintschedule.app.ui.schedule

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.prefs.AppThemeMode
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WallpaperType
import com.glintschedule.app.data.prefs.WindowEffectMode
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.CourseCardStyle
import com.glintschedule.app.ui.theme.GlintCalendarDialog
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalWindowLayoutClass
import com.glintschedule.app.ui.theme.LocalWindowLayoutInfo
import com.glintschedule.app.ui.theme.OverlapDisplayMode
import com.glintschedule.app.ui.theme.WindowLayoutClass
import com.glintschedule.app.ui.theme.liquidGlassRimBrush
import com.glintschedule.app.ui.theme.LocalDockVisible
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.ui.theme.PureLabeledActionButton
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.ui.theme.PureSquircleFab
import com.glintschedule.app.ui.theme.parseCourseColor
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    state: AppUiState,
    forceTodayTrigger: Int = 0,
    onAddCourse: (dayOfWeek: Int?, startSection: Int?, endSection: Int?) -> Unit,
    onEditCourse: (courseId: Long) -> Unit,
    onDeleteCourse: (courseId: Long) -> Unit,
    onQuickCancelSession: (ResolvedClassInstance) -> Unit,
    onQuickMoveSession: (ResolvedClassInstance, LocalDate, Int, Int, String) -> Unit,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onOpenPortalImport: () -> Unit,
    onOpenExceptionManager: () -> Unit,
    onOpenSectionTimes: () -> Unit,
    onOpenAppearance: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onQuickAddHomework: (courseId: Long?, launchCameraFirst: Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val layoutInfo = LocalWindowLayoutInfo.current
    val useSideRail = layoutInfo.useSideRail
    val useTwoPane = layoutInfo.useTwoPane
    var showSidePane by remember { mutableStateOf(true) }
    val windowEffect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val hasSeenHomeGuide by ThemePrefs.hasSeenHomeGuide.collectAsState()
    val sheetBg = if (windowEffect != WindowEffectMode.NONE) {
        colors.card.copy(alpha = if (colors.isDark) 0.90f else 0.93f)
    } else colors.card
    val totalWeeks = state.semesterConfig.totalWeeks.coerceIn(1, 30)
    val initialPage = (state.currentWeek - 1).coerceIn(0, totalWeeks - 1)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { totalWeeks })
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.currentWeek, totalWeeks) {
        val targetPage = (state.currentWeek - 1).coerceIn(0, totalWeeks - 1)
        if (pagerState.currentPage != targetPage) {
            pagerState.scrollToPage(targetPage)
        }
    }

    var todayMode by remember { mutableStateOf(false) }
    val activeTwoPane = useTwoPane && showSidePane && !todayMode
    LaunchedEffect(forceTodayTrigger) {
        if (forceTodayTrigger > 0) todayMode = true
    }
    var showWeekPicker by remember { mutableStateOf(false) }
    var selectedInstance by remember { mutableStateOf<ResolvedClassInstance?>(null) }
    var selectedOverlapCluster by remember { mutableStateOf<List<ResolvedClassInstance>?>(null) }
    var confirmDeleteCourseId by remember { mutableStateOf<Long?>(null) }
    var movingInstance by remember { mutableStateOf<ResolvedClassInstance?>(null) }
    var unscheduledExpanded by remember { mutableStateOf(false) }

    val unscheduledCourses = remember(state.courses) {
        state.courses.filter { it.course.isUnscheduled }
    }

    val displayedWeek = pagerState.currentPage + 1
    val inSemester = state.currentWeek in 1..totalWeeks
    val isViewingCurrentWeek = !inSemester || displayedWeek == state.currentWeek
    val today = LocalDate.now()
    val semesterStatusText = remember(state.semesterConfig.startDateEpochDay, totalWeeks, today) {
        WeekMaskUtils.formatSemesterStatus(state.semesterConfig.startDateEpochDay, totalWeeks, today)
    }
    val dockVisible = LocalDockVisible.current
    val fabBottomPad by animateDpAsState(
        targetValue = if (dockVisible) 96.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "fab_bottom_pad"
    )
    val wallpaperType by ThemePrefs.wallpaperType.collectAsState()
    val wallpaperPath by ThemePrefs.wallpaperPath.collectAsState()
    val videoWallpaperPath by ThemePrefs.videoWallpaperPath.collectAsState()
    val wallpaperVersion by ThemePrefs.wallpaperVersion.collectAsState()
    val wallpaperDimAlpha by ThemePrefs.wallpaperDimAlpha.collectAsState()
    val wallpaperBitmap = remember(wallpaperType, wallpaperPath, wallpaperVersion) {
        if (wallpaperType == WallpaperType.IMAGE) {
            wallpaperPath?.let { path ->
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
        } else null
    }
    val hasActiveWallpaper = (wallpaperType == WallpaperType.IMAGE && wallpaperBitmap != null) ||
        (wallpaperType == WallpaperType.VIDEO && !videoWallpaperPath.isNullOrBlank())

    Box(modifier = Modifier.fillMaxSize()) {
        if (!todayMode && wallpaperType == WallpaperType.VIDEO && !videoWallpaperPath.isNullOrBlank()) {
            VideoWallpaperLayer(
                videoPath = videoWallpaperPath!!,
                reloadKey = wallpaperVersion,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas.copy(alpha = wallpaperDimAlpha))
            )
        } else if (!todayMode && wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas.copy(alpha = wallpaperDimAlpha))
            )
        }
        Column(modifier = Modifier.fillMaxSize()) {
            PureHeaderBar(
                title = if (todayMode) "今日日程" else "第 $displayedWeek 周",
                titleContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = if (!todayMode) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showWeekPicker = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            } else Modifier
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (todayMode) "今日日程" else "第 $displayedWeek 周",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (!todayMode) {
                                    Spacer(Modifier.width(3.dp))
                                    Icon(
                                        imageVector = GlintIcons.ChevronDown,
                                        contentDescription = "快速切换周次",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (inSemester) {
                                    "${today.monthValue}月${today.dayOfMonth}日 ${WeekMaskUtils.dayOfWeekLabel(today.dayOfWeek.value)}"
                                } else {
                                    "${today.monthValue}月${today.dayOfMonth}日 · $semesterStatusText"
                                },
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        if (!todayMode && !isViewingCurrentWeek) {
                            Spacer(Modifier.width(6.dp))
                            PureSelectablePill(
                                label = "回本周",
                                selected = true,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage((state.currentWeek - 1).coerceIn(0, totalWeeks - 1))
                                    }
                                }
                            )
                        }
                    }
                },
                actions = {
                    PureLabeledActionButton(
                        icon = GlintIcons.Swap,
                        label = if (useSideRail) "调课调休" else "调休",
                        horizontal = useSideRail,
                        onClick = onOpenExceptionManager
                    )
                    PureLabeledActionButton(
                        icon = GlintIcons.Import,
                        label = if (useSideRail) "教务导入" else "导入",
                        horizontal = useSideRail,
                        onClick = onOpenPortalImport
                    )
                    if (useTwoPane && !todayMode) {
                        PureLabeledActionButton(
                            icon = GlintIcons.DayView,
                            label = if (showSidePane) "隐藏侧栏" else "今日侧栏",
                            horizontal = true,
                            onClick = { showSidePane = !showSidePane }
                        )
                    } else {
                        PureLabeledActionButton(
                            icon = if (todayMode) GlintIcons.WeekView else GlintIcons.DayView,
                            label = when {
                                todayMode && useSideRail -> "周课表"
                                todayMode -> "周视图"
                                useSideRail -> "今日日程"
                                else -> "日视图"
                            },
                            horizontal = useSideRail,
                            onClick = { todayMode = !todayMode }
                        )
                    }
                }
            )

            if (unscheduledCourses.isNotEmpty()) {
                UnscheduledCoursesBanner(
                    courses = unscheduledCourses,
                    expanded = unscheduledExpanded,
                    onToggleExpand = { unscheduledExpanded = !unscheduledExpanded },
                    onEdit = onEditCourse
                )
            }

            if (todayMode) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AdaptiveCenteredColumn(maxWidth = 760.dp, modifier = Modifier.fillMaxSize()) {
                        TodayAgendaView(
                            state = state,
                            onSelectInstance = { selectedInstance = it },
                            onToggleTask = onToggleTask,
                            onLaunchApp = onLaunchApp,
                            onAddCourse = { onAddCourse(null, null, null) },
                            onOpenPortalImport = onOpenPortalImport
                        )
                    }
                    PureSquircleFab(
                        icon = GlintIcons.Plus,
                        contentDescription = "添加课程",
                        onClick = { onAddCourse(null, null, null) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = fabBottomPad)
                    )
                }
            } else if (useSideRail) {
                // Wide screen (phone landscape or tablet): rounded timetable card with optional right detail pane
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val gridShape = RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(gridShape)
                            .border(0.8.dp, colors.border.copy(alpha = 0.55f), gridShape)
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            val weekNum = pageIndex + 1
                            WeeklyTimetableGrid(
                                weekNumber = weekNum,
                                state = state,
                                hasWallpaper = hasActiveWallpaper,
                                onCourseClick = { selectedInstance = it },
                                onOverlapClusterClick = { selectedOverlapCluster = it },
                                onEmptyCellClick = { day, section, endSection -> onAddCourse(day, section, endSection) },
                                onJumpToWeek = { targetWeek ->
                                    scope.launch {
                                        pagerState.animateScrollToPage((targetWeek - 1).coerceIn(0, totalWeeks - 1))
                                    }
                                }
                            )
                        }
                        PureSquircleFab(
                            icon = GlintIcons.Plus,
                            contentDescription = "添加课程",
                            onClick = { onAddCourse(null, null, null) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = 14.dp)
                        )
                    }
                    if (activeTwoPane) {
                        ExpandedSideDetailPane(
                            state = state,
                            selectedInstance = selectedInstance,
                            onClearSelection = { selectedInstance = null },
                            onSelectInstance = { selectedInstance = it },
                            onToggleTask = onToggleTask,
                            onLaunchApp = onLaunchApp,
                            onQuickCancel = { inst ->
                                onQuickCancelSession(inst)
                                selectedInstance = null
                            },
                            onQuickMove = { inst ->
                                selectedInstance = null
                                movingInstance = inst
                            },
                            onEdit = { inst ->
                                selectedInstance = null
                                if (inst.course.id > 0L) onEditCourse(inst.course.id)
                                else onOpenExceptionManager()
                            },
                            onQuickAddHomework = { inst, cameraFirst ->
                                selectedInstance = null
                                onQuickAddHomework(inst.course.id.takeIf { it > 0L }, cameraFirst)
                            },
                            onDelete = { inst ->
                                val id = inst.course.id
                                selectedInstance = null
                                if (id > 0L) confirmDeleteCourseId = id
                                else onQuickCancelSession(inst)
                            },
                            modifier = Modifier
                                .width(296.dp)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        val weekNum = pageIndex + 1
                        WeeklyTimetableGrid(
                            weekNumber = weekNum,
                            state = state,
                            hasWallpaper = hasActiveWallpaper,
                            onCourseClick = { selectedInstance = it },
                            onOverlapClusterClick = { selectedOverlapCluster = it },
                            onEmptyCellClick = { day, section, endSection -> onAddCourse(day, section, endSection) },
                            onJumpToWeek = { targetWeek ->
                                scope.launch {
                                    pagerState.animateScrollToPage((targetWeek - 1).coerceIn(0, totalWeeks - 1))
                                }
                            }
                        )
                    }
                    PureSquircleFab(
                        icon = GlintIcons.Plus,
                        contentDescription = "添加课程",
                        onClick = { onAddCourse(null, null, null) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = fabBottomPad)
                    )
                }
            }
        }

        if (!hasSeenHomeGuide) {
            ScheduleOnboardingOverlay(
                onDismiss = { ThemePrefs.setHasSeenHomeGuide(context, true) }
            )
        }
    }

    if (showWeekPicker) {
        val weekSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWeekPicker = false },
            sheetState = weekSheetState,
            containerColor = if (windowEffect != WindowEffectMode.NONE) colors.canvas.copy(alpha = if (colors.isDark) 0.92f else 0.95f) else colors.canvas
        ) {
            WeekQuickSwitchSheet(
                displayedWeek = displayedWeek,
                currentWeek = state.currentWeek,
                totalWeeks = totalWeeks,
                state = state,
                onSelectWeek = { target ->
                    showWeekPicker = false
                    scope.launch {
                        pagerState.animateScrollToPage((target - 1).coerceIn(0, totalWeeks - 1))
                    }
                },
                onOpenSectionTimes = {
                    showWeekPicker = false
                    onOpenSectionTimes()
                },
                onOpenAppearance = {
                    showWeekPicker = false
                    onOpenAppearance()
                },
                onOpenExceptions = {
                    showWeekPicker = false
                    onOpenExceptionManager()
                },
                onToggleDarkMode = {
                    val next = if (colors.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK
                    ThemePrefs.setMode(context, next)
                }
            )
        }
    }

    selectedOverlapCluster?.let { cluster ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        ModalBottomSheet(
            onDismissRequest = { selectedOverlapCluster = null },
            sheetState = sheetState,
            containerColor = sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "该时段有 ${cluster.size} 门重叠课程",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                cluster.forEach { inst ->
                    val dotColor = if (inst.isNonCurrentWeek) colors.textMuted else parseCourseColor(inst.course.colorHex)
                    PureCard(
                        cornerRadius = 14.dp,
                        onClick = {
                            selectedOverlapCluster = null
                            selectedInstance = inst
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(dotColor)
                            )
                            Spacer(Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = inst.course.name,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = if (inst.isNonCurrentWeek) colors.textMuted else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    inst.badgeText?.let { b ->
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(if (inst.isNonCurrentWeek) colors.cardSubtle else colors.accentSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = b,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (inst.isNonCurrentWeek) colors.textMuted else colors.accent
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                val meta = listOfNotNull(
                                    "第${inst.session.startSection}-${inst.session.endSection}节 ${inst.startDateTime.format(fmt)}-${inst.endDateTime.format(fmt)}",
                                    inst.effectiveLocation.takeIf { it.isNotBlank() },
                                    inst.effectiveTeacher.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                Text(meta, fontSize = 11.5.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedInstance?.let { inst ->
        if (!activeTwoPane) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val relatedTasks = state.tasks.filter { it.courseId == inst.course.id && !it.completed }
        ModalBottomSheet(
            onDismissRequest = { selectedInstance = null },
            sheetState = sheetState,
            containerColor = sheetBg
        ) {
            CourseDetailSheetContent(
                instance = inst,
                relatedTasks = relatedTasks,
                onToggleTask = onToggleTask,
                onLaunchApp = { pkg ->
                    onLaunchApp(pkg)
                    selectedInstance = null
                },
                onQuickCancel = {
                    onQuickCancelSession(inst)
                    selectedInstance = null
                },
                onQuickMove = {
                    selectedInstance = null
                    movingInstance = inst
                },
                onEdit = {
                    selectedInstance = null
                    if (inst.course.id > 0L) onEditCourse(inst.course.id)
                    else onOpenExceptionManager()
                },
                onQuickAddHomework = { cameraFirst ->
                    selectedInstance = null
                    onQuickAddHomework(inst.course.id.takeIf { it > 0L }, cameraFirst)
                },
                onDelete = {
                    val id = inst.course.id
                    selectedInstance = null
                    if (id > 0L) confirmDeleteCourseId = id
                    else onQuickCancelSession(inst)
                }
            )
        }
        }
    }

    confirmDeleteCourseId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmDeleteCourseId = null },
            title = { Text("确认删除整门课程？") },
            text = { Text("将删除该课程及全部时间段安排。如果只是本周不上，建议返回选择「本次停课」。") },
            dismissButton = { TextButton(onClick = { confirmDeleteCourseId = null }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCourse(id)
                    confirmDeleteCourseId = null
                }) { Text("删除") }
            }
        )
    }

    movingInstance?.let { inst ->
        var targetDate by remember { mutableStateOf(inst.date) }
        var showMoveDatePicker by remember { mutableStateOf(false) }
        var startSec by remember { mutableIntStateOf(inst.session.startSection) }
        var endSec by remember { mutableIntStateOf(inst.session.endSection) }
        var newLoc by remember { mutableStateOf(inst.effectiveLocation) }

        AlertDialog(
            onDismissRequest = { movingInstance = null },
            title = { Text("临时调课：${inst.course.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("原日期：${inst.date}（仅影响本周这一次）", fontSize = 12.sp, color = colors.textSecondary)
                    OutlinedButton(onClick = { showMoveDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("新日期：$targetDate（点击选择）")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("第")
                        TextButton(onClick = { if (startSec > 1) startSec-- }) { Text("-") }
                        Text("$startSec")
                        TextButton(onClick = { if (startSec < 12) { startSec++; if (endSec < startSec) endSec = startSec } }) { Text("+") }
                        Text("至")
                        TextButton(onClick = { if (endSec > startSec) endSec-- }) { Text("-") }
                        Text("$endSec")
                        TextButton(onClick = { if (endSec < 12) endSec++ }) { Text("+") }
                        Text("节")
                    }
                    OutlinedTextField(newLoc, { newLoc = it }, label = { Text("新教室") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = { TextButton(onClick = { movingInstance = null }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    onQuickMoveSession(inst, targetDate, startSec, endSec, newLoc)
                    movingInstance = null
                }) { Text("确认调课") }
            }
        )
        if (showMoveDatePicker) {
            GlintCalendarDialog(
                initialDate = targetDate,
                title = "选择临时调课新日期",
                onDismiss = { showMoveDatePicker = false },
                onConfirm = {
                    targetDate = it
                    showMoveDatePicker = false
                }
            )
        }
    }
}

@Composable
private fun UnscheduledCoursesBanner(
    courses: List<CourseWithSessions>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val colors = LocalPureColors.current
    PureCard(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        cornerRadius = 12.dp,
        backgroundColor = colors.accentSoft,
        borderColor = colors.accent.copy(alpha = 0.25f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "未排时间课程（网课 / 实践）· ${courses.size} 门",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accent
            )
            Icon(
                if (expanded) GlintIcons.ChevronUp else GlintIcons.ChevronDown,
                null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                courses.forEach { cws ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEdit(cws.course.id) }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(parseCourseColor(cws.course.colorHex)))
                        Spacer(Modifier.width(8.dp))
                        Text(cws.course.name, modifier = Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        val meta = listOfNotNull(
                            cws.course.teacher.takeIf { it.isNotBlank() },
                            cws.course.credits.takeIf { it > 0f }?.let { "${it}学分" }
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, fontSize = 11.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyTimetableGrid(
    weekNumber: Int,
    state: AppUiState,
    hasWallpaper: Boolean,
    onCourseClick: (ResolvedClassInstance) -> Unit,
    onOverlapClusterClick: (List<ResolvedClassInstance>) -> Unit,
    onEmptyCellClick: (dayOfWeek: Int, startSection: Int, endSection: Int?) -> Unit,
    onJumpToWeek: (Int) -> Unit
) {
    val colors = LocalPureColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var dragRange by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    val rowHeightPref by ThemePrefs.rowHeightDp.collectAsState()
    val cornerRadiusPref by ThemePrefs.cardCornerRadiusDp.collectAsState()
    val cardStyle by ThemePrefs.cardStyle.collectAsState()
    val overlapMode by ThemePrefs.overlapMode.collectAsState()
    val cardOpacity by ThemePrefs.cardOpacity.collectAsState()
    val cardGapDp by ThemePrefs.cardGapDp.collectAsState()
    val fontScale by ThemePrefs.fontScale.collectAsState()
    val showGridLines by ThemePrefs.showGridLines.collectAsState()
    val showCardStripe by ThemePrefs.showCardStripe.collectAsState()
    val showTeacherOnCard by ThemePrefs.showTeacherOnCard.collectAsState()
    val showLocationOnCard by ThemePrefs.showLocationOnCard.collectAsState()
    val showNonCurrentWeek by ThemePrefs.showNonCurrentWeek.collectAsState()
    val showSaturday by ThemePrefs.showSaturday.collectAsState()
    val showSunday by ThemePrefs.showSunday.collectAsState()
    val autoHideEmptyWeekend by ThemePrefs.autoHideEmptyWeekend.collectAsState()
    val showSectionTime by ThemePrefs.showSectionTime.collectAsState()
    val headerFontSizeSp by ThemePrefs.headerFontSizeSp.collectAsState()
    val nonCurrentWeekOpacity by ThemePrefs.nonCurrentWeekOpacity.collectAsState()
    val cardTextCenterH by ThemePrefs.cardTextCenterH.collectAsState()
    val cardTextCenterV by ThemePrefs.cardTextCenterV.collectAsState()
    val showTimeOnCard by ThemePrefs.showTimeOnCard.collectAsState()
    val showLocationAtPrefix by ThemePrefs.showLocationAtPrefix.collectAsState()
    val showNoteOnCard by ThemePrefs.showNoteOnCard.collectAsState()
    val dashedCardBorder by ThemePrefs.dashedCardBorder.collectAsState()
    val cardBorderUseCourseColor by ThemePrefs.cardBorderUseCourseColor.collectAsState()
    val dockVisible = LocalDockVisible.current
    val hintBottomPad by animateDpAsState(
        targetValue = if (dockVisible) 96.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "hint_bottom_pad"
    )
    val sectionTimes = state.sectionTimes
    val maxSection = (sectionTimes.maxOfOrNull { it.sectionNumber } ?: 12).coerceAtLeast(8)
    val totalWeeks = state.semesterConfig.totalWeeks.coerceIn(1, 30)
    val weekMap = remember(
        weekNumber, state.semesterConfig, state.courses, state.sectionTimes,
        state.exceptions, state.daySwaps, showNonCurrentWeek
    ) {
        ScheduleCalculator.getClassesForWeek(
            weekNumber, state.semesterConfig, state.courses, state.sectionTimes,
            state.exceptions, state.daySwaps, includeNonCurrentWeek = showNonCurrentWeek
        )
    }
    val occupiedDays = remember(weekMap) {
        weekMap.filterValues { list -> list.any { !it.isNonCurrentWeek } }.keys
    }
    val days = remember(showSaturday, showSunday, autoHideEmptyWeekend, occupiedDays) {
        resolveVisibleWeekDays(showSaturday, showSunday, autoHideEmptyWeekend, occupiedDays)
    }
    val isWeekEmpty = weekMap.values.all { list -> list.none { !it.isNonCurrentWeek } }
    val nearestActiveWeek = remember(isWeekEmpty, weekNumber, state.courses, totalWeeks) {
        if (!isWeekEmpty) null
        else {
            val sessions = state.courses.filter { !it.course.isUnscheduled }.flatMap { it.sessions }
            if (sessions.isEmpty()) null
            else {
                val activeWeeks = (1..totalWeeks).filter { w ->
                    sessions.any { WeekMaskUtils.isActiveInWeek(it.weeksMask, w) }
                }
                activeWeeks.minByOrNull { kotlin.math.abs(it - weekNumber) }
            }
        }
    }
    val today = LocalDate.now()
    val rowHeight = rowHeightPref.dp
    val timeColWidth = if (showSectionTime) 42.dp else 28.dp
    val stripBg = if (hasWallpaper) colors.card.copy(alpha = 0.68f) else colors.card
    val gridLineColor = if (showGridLines) colors.border.copy(alpha = if (hasWallpaper) 0.25f else 0.42f) else Color.Transparent

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(if (hasWallpaper) Color.Transparent else colors.canvas)) {
        // Weekday header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(stripBg)
                .padding(vertical = 7.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val monDate = WeekMaskUtils.dateForWeekAndDay(state.semesterConfig.startDateEpochDay, weekNumber, 1)
            Text(
                text = "${monDate.monthValue}月",
                modifier = Modifier.width(timeColWidth),
                textAlign = TextAlign.Center,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMuted
            )
            days.forEach { day ->
                val date = WeekMaskUtils.dateForWeekAndDay(state.semesterConfig.startDateEpochDay, weekNumber, day)
                val isToday = date == today
                val isHoliday = state.daySwaps.any { it.dateEpochDay == date.toEpochDay() && it.mode == "HOLIDAY" }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isToday) colors.accent else Color.Transparent)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = WeekMaskUtils.dayOfWeekShortLabel(day) + if (isHoliday) "休" else "",
                        fontSize = headerFontSizeSp.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isToday) Color.White else colors.textPrimary
                    )
                    Text(
                        text = "${date.dayOfMonth}",
                        fontSize = (headerFontSizeSp - 1).coerceAtLeast(8).sp,
                        color = if (isToday) Color.White.copy(alpha = 0.85f) else colors.textMuted
                    )
                }
            }
        }

        val scrollState = rememberScrollState()
        val totalHeight = rowHeight * maxSection
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = if (dockVisible) 84.dp else 14.dp)
        ) {
            // Time rail
            Column(modifier = Modifier.width(timeColWidth).background(stripBg)) {
                val timeMap = sectionTimes.associateBy { it.sectionNumber }
                for (sec in 1..maxSection) {
                    val slot = timeMap[sec]
                    Column(
                        modifier = Modifier
                            .height(rowHeight)
                            .fillMaxWidth()
                            .border(0.3.dp, gridLineColor),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "$sec",
                            style = TextStyle(
                                fontSize = 11.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                        if (showSectionTime && slot != null) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = WeekMaskUtils.formatMinuteOfDay(slot.startMinuteOfDay),
                                style = TextStyle(
                                    fontSize = 8.5.sp,
                                    lineHeight = 10.sp,
                                    color = colors.textMuted,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                            Text(
                                text = WeekMaskUtils.formatMinuteOfDay(slot.endMinuteOfDay),
                                style = TextStyle(
                                    fontSize = 8.5.sp,
                                    lineHeight = 10.sp,
                                    color = colors.textMuted.copy(alpha = 0.72f),
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }
            }

            // Day columns with side-by-side overlapping course layout + anchor-locked long-press drag-to-create
            days.forEach { day ->
                val dayClasses = weekMap[day].orEmpty()
                val placed = remember(dayClasses) { computeOverlapLanes(dayClasses) }
                BoxWithConstraints(modifier = Modifier.weight(1f).height(totalHeight)) {
                    val colWidth = maxWidth
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(day, maxSection) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val cellH = (size.height.toFloat() / maxSection.coerceAtLeast(1)).coerceAtLeast(1f)
                                    fun secAt(y: Float): Int =
                                        kotlin.math.floor(y / cellH).toInt().coerceIn(0, maxSection - 1) + 1

                                    val anchorSec = secAt(down.position.y)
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
                                        onEmptyCellClick(day, anchorSec, null)
                                        return@awaitEachGesture
                                    }
                                    if (movedPastSlop) {
                                        return@awaitEachGesture
                                    }

                                    var curSec = anchorSec
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragRange = Triple(day, anchorSec, anchorSec)
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        ch.consume()
                                        if (!ch.pressed) break
                                        val nextSec = secAt(ch.position.y)
                                        if (nextSec != curSec) {
                                            curSec = nextSec
                                            dragRange = Triple(day, anchorSec, curSec)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    dragRange = null
                                    onEmptyCellClick(day, minOf(anchorSec, curSec), maxOf(anchorSec, curSec))
                                }
                            }
                    ) {
                        for (sec in 1..maxSection) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                                    .border(0.3.dp, gridLineColor)
                            )
                        }
                    }

                    if (overlapMode == OverlapDisplayMode.STACKED) {
                        val clusters = remember(dayClasses) { computeOverlapClusters(dayClasses) }
                        clusters.forEach { cluster ->
                            val start = cluster.startSection.coerceIn(1, maxSection)
                            val end = cluster.endSection.coerceIn(start, maxSection)
                            val span = end - start + 1
                            val gap = cardGapDp.dp
                            val topOffset = rowHeight * (start - 1) + gap
                            val cardHeight = (rowHeight * span - gap * 2).coerceAtLeast(24.dp)
                            val inst = cluster.primary
                            val isOffWeek = inst.isNonCurrentWeek
                            val hasCustomRule = !isOffWeek && inst.course.overrideAutomation
                            val hasTask = !isOffWeek && state.tasks.any { it.courseId == inst.course.id && !it.completed }

                            val timeHintFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
                            val clockRange = "${inst.startDateTime.format(timeHintFmt)}-${inst.endDateTime.format(timeHintFmt)}"
                            val formattedLoc = if (showLocationOnCard && inst.effectiveLocation.isNotBlank()) {
                                if (showLocationAtPrefix) "@${inst.effectiveLocation}" else inst.effectiveLocation
                            } else ""
                            val cardTimeLabel = if (showTimeOnCard || inst.isCustomClockTime) clockRange else ""
                            val cardNoteLabel = if (showNoteOnCard) inst.course.note else ""

                            if (cluster.all.size == 1) {
                                CourseGridCard(
                                    name = inst.course.name,
                                    location = formattedLoc,
                                    teacher = if (showTeacherOnCard) inst.effectiveTeacher else "",
                                    timeLabel = cardTimeLabel,
                                    noteText = cardNoteLabel,
                                    badgeText = inst.badgeText,
                                    baseColor = if (isOffWeek) colors.textMuted else parseCourseColor(inst.course.colorHex),
                                    style = cardStyle,
                                    cornerRadiusDp = cornerRadiusPref,
                                    opacity = if (isOffWeek) nonCurrentWeekOpacity else cardOpacity,
                                    fontScale = fontScale,
                                    showStripe = showCardStripe,
                                    centerH = cardTextCenterH,
                                    centerV = cardTextCenterV,
                                    dashedBorder = dashedCardBorder,
                                    borderUseCourseColor = cardBorderUseCourseColor,
                                    isOffWeek = isOffWeek,
                                    hasDot = hasCustomRule || hasTask,
                                    dotColor = if (hasCustomRule) colors.warning else parseCourseColor(inst.course.colorHex),
                                    maxNameLines = if (span >= 2) 4 else 2,
                                    modifier = Modifier
                                        .width(colWidth)
                                        .height(cardHeight)
                                        .offset(x = 0.dp, y = topOffset)
                                        .padding(horizontal = gap * 0.7f)
                                        .clickable { onCourseClick(inst) }
                                )
                            } else {
                                val secondColor = cluster.all.getOrNull(1)?.let {
                                    if (it.isNonCurrentWeek) colors.textMuted else parseCourseColor(it.course.colorHex)
                                } ?: colors.accent
                                val shape = RoundedCornerShape(cornerRadiusPref.dp)
                                Box(
                                    modifier = Modifier
                                        .width(colWidth)
                                        .height(cardHeight)
                                        .offset(x = 0.dp, y = topOffset)
                                        .padding(horizontal = gap * 0.7f)
                                        .clickable { onOverlapClusterClick(cluster.all) }
                                ) {
                                    // Subtle back-layer card peeking underneath to hint stacked courses
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(start = 2.5.dp, top = 2.5.dp)
                                            .clip(shape)
                                            .background(secondColor.copy(alpha = if (colors.isDark) 0.34f else 0.26f))
                                    )
                                    CourseGridCard(
                                        name = inst.course.name,
                                        location = formattedLoc,
                                        teacher = if (showTeacherOnCard) inst.effectiveTeacher else "",
                                        timeLabel = cardTimeLabel,
                                        noteText = cardNoteLabel,
                                        badgeText = inst.badgeText,
                                        baseColor = if (isOffWeek) colors.textMuted else parseCourseColor(inst.course.colorHex),
                                        style = cardStyle,
                                        cornerRadiusDp = cornerRadiusPref,
                                        opacity = if (isOffWeek) nonCurrentWeekOpacity else cardOpacity,
                                        fontScale = fontScale,
                                        showStripe = showCardStripe,
                                        centerH = cardTextCenterH,
                                        centerV = cardTextCenterV,
                                        dashedBorder = dashedCardBorder,
                                        borderUseCourseColor = cardBorderUseCourseColor,
                                        isOffWeek = isOffWeek,
                                        hasDot = false,
                                        maxNameLines = if (span >= 2) 4 else 2,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(end = 2.5.dp, bottom = 2.5.dp)
                                    )
                                    // Compact overlap count pill "+N"
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 3.dp, end = 5.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.accent)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "+${cluster.all.size - 1}",
                                            style = TextStyle(
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                lineHeight = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        placed.forEach { slot ->
                            val inst = slot.instance
                            val start = inst.session.startSection.coerceIn(1, maxSection)
                            val end = inst.session.endSection.coerceIn(start, maxSection)
                            val span = end - start + 1
                            val gap = cardGapDp.dp
                            val topOffset = rowHeight * (start - 1) + gap
                            val cardHeight = (rowHeight * span - gap * 2).coerceAtLeast(24.dp)
                            val laneWidth = colWidth / slot.laneCount
                            val leftOffset = laneWidth * slot.laneIndex
                            val isOffWeek = inst.isNonCurrentWeek
                            val hasCustomRule = !isOffWeek && inst.course.overrideAutomation
                            val hasTask = !isOffWeek && state.tasks.any { it.courseId == inst.course.id && !it.completed }

                            val timeHintFmt2 = remember { DateTimeFormatter.ofPattern("HH:mm") }
                            val sideLoc = if (showLocationOnCard && inst.effectiveLocation.isNotBlank()) {
                                if (showLocationAtPrefix) "@${inst.effectiveLocation}" else inst.effectiveLocation
                            } else ""
                            val sideTime = if (showTimeOnCard || inst.isCustomClockTime) {
                                "${inst.startDateTime.format(timeHintFmt2)}-${inst.endDateTime.format(timeHintFmt2)}"
                            } else ""
                            CourseGridCard(
                                name = inst.course.name,
                                location = sideLoc,
                                teacher = if (showTeacherOnCard) inst.effectiveTeacher else "",
                                timeLabel = sideTime,
                                noteText = if (showNoteOnCard) inst.course.note else "",
                                badgeText = inst.badgeText,
                                baseColor = if (isOffWeek) colors.textMuted else parseCourseColor(inst.course.colorHex),
                                style = cardStyle,
                                cornerRadiusDp = cornerRadiusPref,
                                opacity = if (isOffWeek) nonCurrentWeekOpacity else cardOpacity,
                                fontScale = fontScale * (if (slot.laneCount > 1) 0.88f else 1f),
                                showStripe = showCardStripe,
                                centerH = cardTextCenterH,
                                centerV = cardTextCenterV,
                                dashedBorder = dashedCardBorder,
                                borderUseCourseColor = cardBorderUseCourseColor,
                                isOffWeek = isOffWeek,
                                hasDot = hasCustomRule || hasTask,
                                dotColor = if (hasCustomRule) colors.warning else parseCourseColor(inst.course.colorHex),
                                maxNameLines = if (span >= 2) 4 else 2,
                                modifier = Modifier
                                    .width(laneWidth)
                                    .height(cardHeight)
                                    .offset(x = leftOffset, y = topOffset)
                                    .padding(horizontal = gap * 0.7f)
                                    .clickable { onCourseClick(inst) }
                            )
                        }
                    }

                    // Live long-press drag-to-create selection preview (e.g. 2-6 节)
                    dragRange?.takeIf { it.first == day }?.let { sel ->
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
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accent.copy(alpha = 0.22f))
                                .border(1.8.dp, colors.accent, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (s == e) "第${s}节\n松手创建" else "第${s}-${e}节\n松手创建",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accent,
                                textAlign = TextAlign.Center,
                                lineHeight = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (nearestActiveWeek != null && nearestActiveWeek != weekNumber) {
        PureCard(
            onClick = { onJumpToWeek(nearestActiveWeek) },
            cornerRadius = 18.dp,
            backgroundColor = colors.accentSoft,
            borderColor = colors.accent.copy(alpha = 0.35f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp)
                .padding(bottom = hintBottomPad)
                .width(260.dp)
        ) {
            Text(
                text = "第 $weekNumber 周暂无课程 · 点击跳至第 $nearestActiveWeek 周",
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
    }
}

private data class PlacedClassSlot(
    val instance: ResolvedClassInstance,
    val laneIndex: Int,
    val laneCount: Int
)

private data class StackedClassCluster(
    val primary: ResolvedClassInstance,
    val all: List<ResolvedClassInstance>,
    val startSection: Int,
    val endSection: Int
)

private fun computeOverlapClusters(classes: List<ResolvedClassInstance>): List<StackedClassCluster> {
    if (classes.isEmpty()) return emptyList()
    val sorted = classes.sortedWith(compareBy({ it.session.startSection }, { -it.session.endSection }))
    val groups = mutableListOf<MutableList<ResolvedClassInstance>>()
    var cur = mutableListOf<ResolvedClassInstance>()
    var clusterEnd = -1
    for (inst in sorted) {
        if (cur.isEmpty() || inst.session.startSection <= clusterEnd) {
            cur.add(inst)
            clusterEnd = maxOf(clusterEnd, inst.session.endSection)
        } else {
            groups.add(cur)
            cur = mutableListOf(inst)
            clusterEnd = inst.session.endSection
        }
    }
    if (cur.isNotEmpty()) groups.add(cur)
    return groups.map { group ->
        val ordered = group.sortedWith(
            compareBy<ResolvedClassInstance>({ it.isNonCurrentWeek }, { it.session.startSection }, { -it.session.endSection })
        )
        StackedClassCluster(
            primary = ordered.first(),
            all = ordered,
            startSection = ordered.minOf { it.session.startSection },
            endSection = ordered.maxOf { it.session.endSection }
        )
    }
}

internal fun resolveVisibleWeekDays(
    showSaturday: Boolean,
    showSunday: Boolean,
    autoHideEmptyWeekend: Boolean,
    occupiedDays: Set<Int>
): List<Int> {
    val result = mutableListOf(1, 2, 3, 4, 5)
    if (showSaturday && (!autoHideEmptyWeekend || 6 in occupiedDays)) result.add(6)
    if (showSunday && (!autoHideEmptyWeekend || 7 in occupiedDays)) result.add(7)
    return result
}

/**
 * Refined, customizable timetable course card supporting 4 distinct visual styles:
 * GLASS (琉璃磨砂), SOFT (柔彩渐变), SOLID (鲜明纯色), OUTLINE (极简线框).
 */
@Composable
fun CourseGridCard(
    name: String,
    location: String,
    teacher: String,
    badgeText: String?,
    baseColor: Color,
    style: CourseCardStyle,
    cornerRadiusDp: Int,
    opacity: Float,
    fontScale: Float,
    showStripe: Boolean,
    modifier: Modifier = Modifier,
    timeLabel: String = "",
    noteText: String = "",
    centerH: Boolean = false,
    centerV: Boolean = false,
    dashedBorder: Boolean = false,
    borderUseCourseColor: Boolean = true,
    isOffWeek: Boolean = false,
    hasDot: Boolean = false,
    dotColor: Color = baseColor,
    maxNameLines: Int = 4
) {
    val colors = LocalPureColors.current
    val windowEffect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    val op = opacity.coerceIn(0.25f, 1.0f)

    val bgBrush: Brush = when {
        isOffWeek -> Brush.verticalGradient(
            listOf(
                colors.textMuted.copy(alpha = (if (colors.isDark) 0.16f else 0.10f) * op),
                colors.textMuted.copy(alpha = (if (colors.isDark) 0.10f else 0.06f) * op)
            )
        )
        style == CourseCardStyle.GLASS -> Brush.verticalGradient(
            if (colors.isDark) listOf(
                lerp(Color(0xFF161D28), baseColor, 0.30f).copy(alpha = 0.80f * op),
                lerp(Color(0xFF111722), baseColor, 0.22f).copy(alpha = 0.68f * op)
            ) else listOf(
                lerp(Color.White, baseColor, 0.20f).copy(alpha = 0.86f * op),
                lerp(Color.White, baseColor, 0.30f).copy(alpha = 0.80f * op)
            )
        )
        style == CourseCardStyle.SOFT -> Brush.linearGradient(
            if (colors.isDark) listOf(
                lerp(Color(0xFF171E29), baseColor, 0.26f).copy(alpha = 0.88f * op),
                lerp(Color(0xFF141A24), baseColor, 0.18f).copy(alpha = 0.84f * op)
            ) else listOf(
                lerp(Color.White, baseColor, 0.15f).copy(alpha = 0.94f * op),
                lerp(Color.White, baseColor, 0.24f).copy(alpha = 0.90f * op)
            )
        )
        style == CourseCardStyle.SOLID -> Brush.verticalGradient(
            listOf(
                baseColor.copy(alpha = 0.96f * op),
                lerp(baseColor, Color.Black, 0.14f).copy(alpha = 0.90f * op)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                (if (colors.isDark) Color(0xFF121822) else Color.White).copy(alpha = 0.28f * op),
                baseColor.copy(alpha = 0.08f * op)
            )
        )
    }

    val borderWidth = when {
        isOffWeek -> 0.6.dp
        style == CourseCardStyle.GLASS && windowEffect == WindowEffectMode.LIQUID_GLASS && glassStyle == LiquidGlassStyle.PRISM_RAINBOW -> 1.15.dp
        style == CourseCardStyle.OUTLINE -> 1.dp
        style == CourseCardStyle.SOFT -> 0.5.dp
        else -> 0.75.dp
    }
    val borderBrush: Brush = when {
        isOffWeek -> Brush.linearGradient(listOf(colors.border.copy(alpha = 0.55f), colors.border.copy(alpha = 0.35f)))
        !borderUseCourseColor -> Brush.linearGradient(
            listOf(colors.border.copy(alpha = if (colors.isDark) 0.7f else 0.9f), colors.border.copy(alpha = 0.45f))
        )
        style == CourseCardStyle.GLASS && windowEffect == WindowEffectMode.LIQUID_GLASS -> {
            liquidGlassRimBrush(colors.isDark, glassStyle)
        }
        style == CourseCardStyle.GLASS -> Brush.linearGradient(
            if (colors.isDark) listOf(Color.White.copy(alpha = 0.28f), baseColor.copy(alpha = 0.24f))
            else listOf(Color.White.copy(alpha = 0.85f), baseColor.copy(alpha = 0.25f))
        )
        style == CourseCardStyle.SOFT -> Brush.linearGradient(
            listOf(baseColor.copy(alpha = 0.24f), baseColor.copy(alpha = 0.12f))
        )
        style == CourseCardStyle.SOLID -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.24f), baseColor.copy(alpha = 0.12f))
        )
        else -> Brush.linearGradient(
            listOf(baseColor.copy(alpha = 0.62f), baseColor.copy(alpha = 0.44f))
        )
    }

    val titleColor = when {
        isOffWeek -> colors.textMuted.copy(alpha = 0.72f)
        style == CourseCardStyle.SOLID -> Color.White
        colors.isDark -> Color(0xFFF3F7FC)
        else -> lerp(baseColor, Color.Black, 0.30f)
    }
    val subColor = when {
        isOffWeek -> colors.textMuted.copy(alpha = 0.56f)
        style == CourseCardStyle.SOLID -> Color.White.copy(alpha = 0.88f)
        colors.isDark -> Color(0xFFCFD8E4)
        else -> lerp(baseColor, Color.Black, 0.12f).copy(alpha = 0.76f)
    }

    val renderStripe = showStripe && style != CourseCardStyle.SOLID && style != CourseCardStyle.OUTLINE
    val footerParts = listOfNotNull(
        timeLabel.takeIf { it.isNotBlank() },
        location.takeIf { it.isNotBlank() },
        teacher.takeIf { it.isNotBlank() },
        noteText.takeIf { it.isNotBlank() }
    )
    val footerText = footerParts.joinToString("\n")
    val hAlign = if (centerH) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centerH) TextAlign.Center else TextAlign.Start
    val dashedStrokeColor = when {
        isOffWeek -> colors.textMuted.copy(alpha = 0.5f)
        !borderUseCourseColor -> colors.border
        else -> baseColor.copy(alpha = 0.65f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .then(
                if (dashedBorder) {
                    Modifier.drawBehind {
                        val strokePx = borderWidth.toPx()
                        val rPx = cornerRadiusDp.dp.toPx()
                        drawRoundRect(
                            color = dashedStrokeColor,
                            cornerRadius = CornerRadius(rPx, rPx),
                            style = Stroke(
                                width = strokePx,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                            )
                        )
                    }
                } else {
                    Modifier.border(borderWidth, borderBrush, shape)
                }
            )
    ) {
        if (renderStripe) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            if (isOffWeek) listOf(
                                colors.textMuted.copy(alpha = 0.42f),
                                colors.textMuted.copy(alpha = 0.28f)
                            ) else listOf(
                                baseColor.copy(alpha = 0.88f),
                                baseColor.copy(alpha = 0.62f)
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (renderStripe) 7.dp else 5.5.dp,
                    end = 5.dp,
                    top = 5.dp,
                    bottom = 5.dp
                ),
            horizontalAlignment = hAlign,
            verticalArrangement = if (centerV) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = hAlign) {
                badgeText?.let { badge ->
                    Text(
                        text = badge,
                        textAlign = textAlign,
                        style = TextStyle(
                            color = if (style == CourseCardStyle.SOLID && !isOffWeek) Color.White.copy(alpha = 0.92f) else if (isOffWeek) colors.textMuted else lerp(baseColor, Color.Black, 0.18f),
                            fontSize = (7.8f * fontScale).sp,
                            lineHeight = (9.2f * fontScale).sp,
                            fontWeight = FontWeight.Bold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                    Spacer(Modifier.height(1.dp))
                }
                Text(
                    text = name,
                    textAlign = textAlign,
                    style = TextStyle(
                        color = titleColor,
                        fontSize = (10.2f * fontScale).sp,
                        lineHeight = (12.2f * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = maxNameLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (footerText.isNotBlank()) {
                if (centerV) Spacer(Modifier.height(2.dp))
                Text(
                    text = footerText,
                    textAlign = textAlign,
                    style = TextStyle(
                        color = subColor,
                        fontSize = (8.1f * fontScale).sp,
                        lineHeight = (9.8f * fontScale).sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (hasDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (style == CourseCardStyle.SOLID) Color.White else dotColor)
            )
        }
    }
}

/**
 * Splits overlapping class instances on the same day into equal side-by-side lanes
 * (matching Apple Calendar / New URP behavior) so overlapping courses never obscure each other.
 */
private fun computeOverlapLanes(classes: List<ResolvedClassInstance>): List<PlacedClassSlot> {
    if (classes.isEmpty()) return emptyList()
    val sorted = classes.sortedWith(compareBy({ it.session.startSection }, { -it.session.endSection }))
    val clusters = mutableListOf<MutableList<ResolvedClassInstance>>()
    var currentCluster = mutableListOf<ResolvedClassInstance>()
    var clusterEnd = -1

    for (inst in sorted) {
        if (currentCluster.isEmpty() || inst.session.startSection <= clusterEnd) {
            currentCluster.add(inst)
            clusterEnd = maxOf(clusterEnd, inst.session.endSection)
        } else {
            clusters.add(currentCluster)
            currentCluster = mutableListOf(inst)
            clusterEnd = inst.session.endSection
        }
    }
    if (currentCluster.isNotEmpty()) clusters.add(currentCluster)

    val out = mutableListOf<PlacedClassSlot>()
    for (cluster in clusters) {
        val laneEnds = mutableListOf<Int>()
        val assigned = mutableListOf<Pair<ResolvedClassInstance, Int>>()
        for (inst in cluster) {
            var placedLane = laneEnds.indexOfFirst { it < inst.session.startSection }
            if (placedLane == -1) {
                placedLane = laneEnds.size
                laneEnds.add(inst.session.endSection)
            } else {
                laneEnds[placedLane] = inst.session.endSection
            }
            assigned.add(inst to placedLane)
        }
        val count = laneEnds.size.coerceAtLeast(1)
        for ((inst, lane) in assigned) {
            out.add(PlacedClassSlot(inst, lane, count))
        }
    }
    return out
}

@Composable
private fun TodayAgendaView(
    state: AppUiState,
    onSelectInstance: (ResolvedClassInstance) -> Unit,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onLaunchApp: (String) -> Unit,
    onAddCourse: () -> Unit,
    onOpenPortalImport: () -> Unit
) {
    val colors = LocalPureColors.current
    val today = LocalDate.now()
    val now = LocalDateTime.now()
    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    val classes = remember(state.semesterConfig, state.courses, state.sectionTimes, state.exceptions, state.daySwaps) {
        ScheduleCalculator.getClassesForDate(
            today, state.semesterConfig, state.courses, state.sectionTimes, state.exceptions, state.daySwaps
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (classes.isEmpty()) {
            item {
                PureCard(modifier = Modifier.padding(top = 24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("今天没有课程安排", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "点击下方按钮手动添加课程或搜索学校一键导入",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onOpenPortalImport, shape = RoundedCornerShape(10.dp)) { Text("搜学校导入") }
                            Button(onClick = onAddCourse, shape = RoundedCornerShape(10.dp)) { Text("添加课程") }
                        }
                    }
                }
            }
        } else {
            items(classes, key = { it.instanceKey }) { inst ->
                val baseColor = parseCourseColor(inst.course.colorHex)
                val statusLabel = when {
                    now.isAfter(inst.endDateTime) -> "已结束"
                    !now.isBefore(inst.startDateTime) -> "上课中"
                    else -> "待上课"
                }
                val isOngoing = statusLabel == "上课中"
                val courseTasks = state.tasks.filter { it.courseId == inst.course.id && !it.completed }

                PureCard(
                    onClick = { onSelectInstance(inst) },
                    borderColor = if (isOngoing) colors.accent else colors.border
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                        Box(modifier = Modifier.width(4.dp).height(58.dp).clip(RoundedCornerShape(4.dp)).background(baseColor))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    inst.badgeText?.let { b ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(colors.accentSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) { Text(b, fontSize = 10.sp, color = colors.accent, fontWeight = FontWeight.SemiBold) }
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(inst.course.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (isOngoing) colors.accent else colors.cardSubtle)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = statusLabel,
                                        fontSize = 11.sp,
                                        color = if (isOngoing) Color.White else colors.textSecondary
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (inst.isCustomClockTime) {
                                    "${inst.startDateTime.format(fmt)}-${inst.endDateTime.format(fmt)} · 自定义时段"
                                } else {
                                    "${inst.startDateTime.format(fmt)}-${inst.endDateTime.format(fmt)} · 第${inst.session.startSection}-${inst.session.endSection}节"
                                },
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                            if (inst.effectiveLocation.isNotBlank() || inst.effectiveTeacher.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    listOfNotNull(
                                        inst.effectiveLocation.takeIf { it.isNotBlank() },
                                        inst.effectiveTeacher.takeIf { it.isNotBlank() }
                                    ).joinToString(" · "),
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                            }
                            if (courseTasks.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                courseTasks.take(3).forEach { task ->
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onToggleTask(task) }) {
                                        Checkbox(checked = task.completed, onCheckedChange = { onToggleTask(task) }, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(task.title, fontSize = 12.sp, color = colors.textPrimary, maxLines = 1)
                                    }
                                }
                            }
                            inst.preConfig.targetAppPackage?.takeIf { it.isNotBlank() }?.let { pkg ->
                                Spacer(Modifier.height(4.dp))
                                TextButton(onClick = { onLaunchApp(pkg) }, contentPadding = PaddingValues(0.dp)) {
                                    Icon(GlintIcons.ExternalLink, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("打开${inst.preConfig.targetAppLabel ?: "关联应用"}", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseDetailSheetContent(
    instance: ResolvedClassInstance,
    relatedTasks: List<CourseTaskEntity>,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onLaunchApp: (String) -> Unit,
    onQuickCancel: () -> Unit,
    onQuickMove: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onQuickAddHomework: (launchCameraFirst: Boolean) -> Unit = {}
) {
    val colors = LocalPureColors.current
    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(parseCourseColor(instance.course.colorHex)))
            Spacer(Modifier.width(10.dp))
            Text(instance.course.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            instance.badgeText?.let { b ->
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.accentSoft)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text(b, fontSize = 11.sp, color = colors.accent) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(GlintIcons.Clock, null, modifier = Modifier.size(17.dp), tint = colors.textSecondary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (instance.isCustomClockTime) {
                    "${instance.date} ${WeekMaskUtils.dayOfWeekLabel(instance.session.dayOfWeek)} ${instance.startDateTime.format(fmt)}-${instance.endDateTime.format(fmt)}（自定义时段）"
                } else {
                    "${instance.date} ${WeekMaskUtils.dayOfWeekLabel(instance.session.dayOfWeek)} 第${instance.session.startSection}-${instance.session.endSection}节 (${instance.startDateTime.format(fmt)}-${instance.endDateTime.format(fmt)})"
                },
                fontSize = 13.sp,
                color = colors.textPrimary
            )
        }
        if (instance.effectiveLocation.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(GlintIcons.Location, null, modifier = Modifier.size(17.dp), tint = colors.textSecondary)
                Spacer(Modifier.width(8.dp))
                Text(instance.effectiveLocation, fontSize = 13.sp, color = colors.textPrimary)
            }
        }
        if (instance.effectiveTeacher.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(GlintIcons.Person, null, modifier = Modifier.size(17.dp), tint = colors.textSecondary)
                Spacer(Modifier.width(8.dp))
                Text(instance.effectiveTeacher, fontSize = 13.sp, color = colors.textPrimary)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(GlintIcons.Automation, null, modifier = Modifier.size(17.dp), tint = colors.accent)
            Spacer(Modifier.width(8.dp))
            val ruleTag = if (instance.course.overrideAutomation) "独立规则" else "跟随全局"
            Text(
                "$ruleTag · 提前${instance.effectiveLeadMinutes}分钟 · ${instance.preConfig.audioAction.label}",
                fontSize = 13.sp,
                color = colors.accent
            )
        }
        if (relatedTasks.isNotEmpty()) {
            Text("关联待办", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.textPrimary)
            relatedTasks.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onToggleTask(t) }) {
                    Checkbox(checked = t.completed, onCheckedChange = { onToggleTask(t) }, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    val phase = runCatching { TaskTriggerPhase.valueOf(t.triggerPhase).label }.getOrDefault("待办")
                    Text("[$phase] ${t.title}", fontSize = 13.sp, color = colors.textPrimary)
                }
            }
        }
        instance.preConfig.targetAppPackage?.takeIf { it.isNotBlank() }?.let { pkg ->
            OutlinedButton(onClick = { onLaunchApp(pkg) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(11.dp)) {
                Icon(GlintIcons.ExternalLink, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("打开/解冻应用：${instance.preConfig.targetAppLabel ?: pkg}")
            }
        }
        if (instance.course.id > 0L) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onQuickAddHomework(false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Icon(GlintIcons.Tasks, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("记作业", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { onQuickAddHomework(true) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Icon(GlintIcons.Camera, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("拍板书", fontSize = 13.sp)
                }
            }
        }
        if (instance.exceptionId == null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onQuickCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(11.dp)) {
                    Icon(GlintIcons.EventOff, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("本次停课")
                }
                OutlinedButton(onClick = onQuickMove, modifier = Modifier.weight(1f), shape = RoundedCornerShape(11.dp)) {
                    Icon(GlintIcons.Swap, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("临时调课")
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f), shape = RoundedCornerShape(11.dp)) {
                Icon(GlintIcons.Trash, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (instance.exceptionId == null) "删除课程" else "移除安排")
            }
            Button(onClick = onEdit, modifier = Modifier.weight(1f), shape = RoundedCornerShape(11.dp)) {
                Icon(GlintIcons.Edit, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("编辑/自动化")
            }
        }
    }
}

@Composable
private fun WeekQuickSwitchSheet(
    displayedWeek: Int,
    currentWeek: Int,
    totalWeeks: Int,
    state: AppUiState,
    onSelectWeek: (Int) -> Unit,
    onOpenSectionTimes: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenExceptions: () -> Unit,
    onToggleDarkMode: () -> Unit
) {
    val colors = LocalPureColors.current
    var previewWeek by remember(displayedWeek) { mutableIntStateOf(displayedWeek.coerceIn(1, totalWeeks)) }
    var trackWidthPx by remember { mutableIntStateOf(1) }

    val weekCounts = remember(state.courses, state.exceptions, state.daySwaps, state.semesterConfig, totalWeeks) {
        (1..totalWeeks).associateWith { w ->
            ScheduleCalculator.getClassesForWeek(
                w, state.semesterConfig, state.courses, state.sectionTimes, state.exceptions, state.daySwaps
            ).values.sumOf { it.size }
        }
    }

    fun weekFromX(x: Float): Int {
        if (totalWeeks <= 1 || trackWidthPx <= 0) return 1
        val frac = (x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
        return (1 + Math.round(frac * (totalWeeks - 1))).coerceIn(1, totalWeeks)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Thick rounded week scrubber + quick 5-col grid
        PureCard(cornerRadius = 20.dp) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "第 $previewWeek 周",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (previewWeek == currentWeek && currentWeek in 1..totalWeeks) colors.accentSoft else colors.cardSubtle)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (previewWeek == currentWeek && currentWeek in 1..totalWeeks) {
                                "本周 · ${weekCounts[previewWeek] ?: 0}节"
                            } else {
                                "共 ${weekCounts[previewWeek] ?: 0} 节"
                            },
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (previewWeek == currentWeek && currentWeek in 1..totalWeeks) colors.accent else colors.textSecondary
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (currentWeek in 1..totalWeeks && (previewWeek != currentWeek || displayedWeek != currentWeek)) {
                        Text(
                            text = "回到本周",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectWeek(currentWeek) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    } else {
                        Text(
                            text = if (currentWeek in 1..totalWeeks) {
                                "共 $totalWeeks 周"
                            } else {
                                WeekMaskUtils.formatSemesterStatus(state.semesterConfig.startDateEpochDay, totalWeeks)
                            },
                            fontSize = 11.5.sp,
                            color = colors.textMuted
                        )
                    }
                }

                // Thick rounded scrubber track (drag or tap anywhere)
                val progress = if (totalWeeks > 1) (previewWeek - 1).toFloat() / (totalWeeks - 1).toFloat() else 1f
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                        .pointerInput(totalWeeks) {
                            detectTapGestures { offset ->
                                val w = weekFromX(offset.x)
                                previewWeek = w
                                onSelectWeek(w)
                            }
                        }
                        .pointerInput(totalWeeks) {
                            detectHorizontalDragGestures(
                                onDragEnd = { onSelectWeek(previewWeek) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    previewWeek = weekFromX(change.position.x)
                                }
                            )
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    val trackShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(trackShape)
                            .background(colors.accentSoft)
                    ) {
                        val filledFrac = progress.coerceIn(0.06f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(filledFrac)
                                .clip(trackShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.accent.copy(alpha = 0.85f), colors.accent)
                                    )
                                )
                        )
                    }
                    // Crisp vertical capsule thumb
                    val thumbOffset = ((maxWidth - 10.dp) * progress).coerceIn(0.dp, maxWidth - 10.dp)
                    Box(
                        modifier = Modifier
                            .offset(x = thumbOffset)
                            .width(10.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.card)
                            .border(2.dp, colors.accent, RoundedCornerShape(5.dp))
                    )
                }

                // 5-column week pill grid
                val rows = (1..totalWeeks).chunked(5)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            row.forEach { w ->
                                val cnt = weekCounts[w] ?: 0
                                val isSel = w == displayedWeek
                                val isCur = w == currentWeek
                                val tileShape = RoundedCornerShape(12.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .clip(tileShape)
                                        .background(
                                            when {
                                                isSel -> colors.accent
                                                isCur -> colors.accentSoft
                                                else -> colors.cardSubtle
                                            }
                                        )
                                        .then(
                                            if (isCur && !isSel) Modifier.border(1.2.dp, colors.accent, tileShape)
                                            else Modifier
                                        )
                                        .clickable { onSelectWeek(w) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "第${w}周",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel || isCur) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                isSel -> Color.White
                                                isCur -> colors.accent
                                                cnt == 0 -> colors.textMuted
                                                else -> colors.textPrimary
                                            }
                                        )
                                        Text(
                                            text = when {
                                                isCur -> if (cnt > 0) "本周·${cnt}" else "本周"
                                                cnt > 0 -> "${cnt}节"
                                                else -> "无课"
                                            },
                                            fontSize = 9.5.sp,
                                            color = when {
                                                isSel -> Color.White.copy(alpha = 0.85f)
                                                isCur -> colors.accent.copy(alpha = 0.85f)
                                                else -> colors.textMuted
                                            }
                                        )
                                    }
                                }
                            }
                            repeat(5 - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Card 2: 4-column thin-line quick tools grid
        PureCard(cornerRadius = 20.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                WeekQuickToolTile(GlintIcons.Clock, "上课时间", onOpenSectionTimes, Modifier.weight(1f))
                WeekQuickToolTile(GlintIcons.Settings, "课表外观", onOpenAppearance, Modifier.weight(1f))
                WeekQuickToolTile(GlintIcons.Swap, "调课调休", onOpenExceptions, Modifier.weight(1f))
                WeekQuickToolTile(
                    GlintIcons.Moon,
                    if (colors.isDark) "浅色模式" else "暗黑模式",
                    onToggleDarkMode,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WeekQuickToolTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(colors.cardSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
        }
        Text(label, fontSize = 11.5.sp, color = colors.textSecondary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ExpandedSideDetailPane(
    state: AppUiState,
    selectedInstance: ResolvedClassInstance?,
    onClearSelection: () -> Unit,
    onSelectInstance: (ResolvedClassInstance) -> Unit,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onLaunchApp: (String) -> Unit,
    onQuickCancel: (ResolvedClassInstance) -> Unit,
    onQuickMove: (ResolvedClassInstance) -> Unit,
    onEdit: (ResolvedClassInstance) -> Unit,
    onDelete: (ResolvedClassInstance) -> Unit,
    onQuickAddHomework: (ResolvedClassInstance, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    PureCard(cornerRadius = 22.dp, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            if (selectedInstance != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("课程详情", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                    TextButton(onClick = onClearSelection) {
                        Text("返回今日", fontSize = 12.sp, color = colors.accent)
                    }
                }
                val relatedTasks = state.tasks.filter { it.courseId == selectedInstance.course.id && !it.completed }
                CourseDetailSheetContent(
                    instance = selectedInstance,
                    relatedTasks = relatedTasks,
                    onToggleTask = onToggleTask,
                    onLaunchApp = onLaunchApp,
                    onQuickCancel = { onQuickCancel(selectedInstance) },
                    onQuickMove = { onQuickMove(selectedInstance) },
                    onEdit = { onEdit(selectedInstance) },
                    onQuickAddHomework = { cameraFirst -> onQuickAddHomework(selectedInstance, cameraFirst) },
                    onDelete = { onDelete(selectedInstance) }
                )
            } else {
                val today = remember { LocalDate.now() }
                val todayClasses = remember(
                    today, state.semesterConfig, state.courses, state.sectionTimes, state.exceptions, state.daySwaps
                ) {
                    ScheduleCalculator.getClassesForDate(
                        today, state.semesterConfig, state.courses, state.sectionTimes, state.exceptions, state.daySwaps
                    )
                }
                val fmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("今日安排", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        text = "${today.monthValue}月${today.dayOfMonth}日 ${WeekMaskUtils.dayOfWeekLabel(today.dayOfWeek.value)} · ${todayClasses.size} 节课",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                    if (todayClasses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardSubtle)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("今天没有课程，点击左侧任意课程查看详情", fontSize = 12.5.sp, color = colors.textMuted, textAlign = TextAlign.Center)
                        }
                    } else {
                        todayClasses.forEach { inst ->
                            val c = parseCourseColor(inst.course.colorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardSubtle)
                                    .clickable { onSelectInstance(inst) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(c)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(inst.course.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(
                                            "${inst.startDateTime.format(fmt)}-${inst.endDateTime.format(fmt)}",
                                            inst.effectiveLocation.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    val pendingTasks = state.tasks.filter { !it.completed }.take(5)
                    if (pendingTasks.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("待办 (${pendingTasks.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        pendingTasks.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleTask(task) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = GlintIcons.CheckBoxEmpty,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(task.title, fontSize = 12.5.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleOnboardingOverlay(onDismiss: () -> Unit) {
    val colors = LocalPureColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        PureCard(
            cornerRadius = 26.dp,
            backgroundColor = colors.card,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(GlintIcons.Sparkles, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text("欢迎使用琉课", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("30 秒了解主界面常用操作", fontSize = 12.sp, color = colors.textSecondary)
                    }
                }

                OnboardingTipRow(
                    step = "1",
                    title = "左上角「第 X 周 ▾」",
                    desc = "点击弹出快捷面板：滑块切周、改上课时间、调外观与暗黑模式。"
                )
                OnboardingTipRow(
                    step = "2",
                    title = "右上角「调休 / 导入 / 日视图」",
                    desc = "管理放假时间段与精确时间考试、232+ 高校一键导入、切换今日日程。"
                )
                OnboardingTipRow(
                    step = "3",
                    title = "课表网格手势",
                    desc = "左右滑动切换周次，点空白格子直接加课，点课程卡片停课、调课或记作业。"
                )

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("知道了，开始使用", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = "以后可随时在「设置 → 主页操作指引」重新查看",
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun OnboardingTipRow(step: String, title: String, desc: String) {
    val colors = LocalPureColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(step, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(desc, fontSize = 12.sp, lineHeight = 17.sp, color = colors.textSecondary)
        }
    }
}
