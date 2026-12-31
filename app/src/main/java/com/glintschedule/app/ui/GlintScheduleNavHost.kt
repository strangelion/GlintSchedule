package com.glintschedule.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.glintschedule.app.ShortcutLaunchRequest
import com.glintschedule.app.data.prefs.MotionPreset
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.ui.ai.AiAssistantScreen
import com.glintschedule.app.ui.ai.AiPhotoHandoff
import com.glintschedule.app.ui.ai.AiSettingsScreen
import com.glintschedule.app.ui.automation.AutomationScreen
import com.glintschedule.app.ui.editor.BatchEditScreen
import com.glintschedule.app.ui.editor.CourseEditorScreen
import com.glintschedule.app.ui.importer.PortalImportActivity
import com.glintschedule.app.ui.mcp.McpServerScreen
import com.glintschedule.app.ui.schedule.ExceptionManagerScreen
import com.glintschedule.app.ui.schedule.MainViewModel
import com.glintschedule.app.ui.schedule.ScheduleScreen
import com.glintschedule.app.ui.settings.AppearanceSettingsScreen
import com.glintschedule.app.ui.settings.ImportBackupSettingsScreen
import com.glintschedule.app.ui.settings.IslandReminderSettingsScreen
import com.glintschedule.app.ui.settings.PermissionDoctorScreen
import com.glintschedule.app.ui.settings.SectionTimeEditorScreen
import com.glintschedule.app.ui.settings.SemesterManageSettingsScreen
import com.glintschedule.app.ui.settings.SettingsScreen
import com.glintschedule.app.ui.tasks.QuickHomeworkComposerSheet
import com.glintschedule.app.ui.tasks.TasksScreen
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalBackdropLayer
import com.glintschedule.app.ui.theme.LocalDockVisible
import com.glintschedule.app.ui.theme.LocalHazeState
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.LocalWindowLayoutClass
import com.glintschedule.app.ui.theme.LocalWindowLayoutInfo
import com.glintschedule.app.ui.theme.PureBottomDock
import com.glintschedule.app.ui.theme.PureDockItem
import com.glintschedule.app.ui.theme.PureGlassBackdrop
import com.glintschedule.app.ui.theme.PureNavigationRail
import com.glintschedule.app.ui.theme.WindowLayoutClass
import com.glintschedule.app.ui.theme.WindowLayoutInfo
import com.glintschedule.app.util.AppShortcutHelper
import com.glintschedule.app.util.ClassRelation
import com.glintschedule.app.util.TaskPhotoStore
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val bottomTabs = listOf(
    PureDockItem("schedule", "课表", GlintIcons.Schedule),
    PureDockItem("tasks", "待办", GlintIcons.Tasks),
    PureDockItem("automation", "自动化", GlintIcons.Automation),
    PureDockItem("settings", "设置", GlintIcons.Settings)
)

private val topLevelTabOrder = mapOf(
    "schedule" to 0,
    "tasks" to 1,
    "automation" to 2,
    "settings" to 3
)

@Composable
fun GlintScheduleNavHost(
    viewModel: MainViewModel,
    shortcutRequest: ShortcutLaunchRequest? = null,
    onShortcutConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var pendingImportPayload by remember { mutableStateOf<Pair<String, String>?>(null) }
    var forceTodayTrigger by remember { mutableStateOf(0) }

    // Global Quick Homework / Instant Blackboard Photo Composer state
    var quickComposerVisible by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<com.glintschedule.app.data.db.CourseTaskEntity?>(null) }
    var quickCourseId by remember { mutableStateOf<Long?>(null) }
    var quickCourseBadge by remember { mutableStateOf<String?>(null) }
    var quickPhotoPath by remember { mutableStateOf<String?>(null) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }

    fun deleteTempPhotoIfNotOriginal(path: String?) {
        if (!path.isNullOrBlank() && path != editingTask?.photoPath) {
            TaskPhotoStore.deletePhoto(context, path)
        }
    }

    fun resolveLiveMatch() = AppShortcutHelper.resolveRelevantClass(
        ScheduleCalculator.getClassesForDate(
            LocalDate.now(),
            state.semesterConfig,
            state.courses,
            state.sectionTimes,
            state.exceptions,
            state.daySwaps
        ),
        LocalDateTime.now()
    )

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { saved ->
        val file = pendingCaptureFile
        pendingCaptureFile = null
        if (saved && file != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { TaskPhotoStore.compressCapturedFile(file) }
                if (ok) {
                    val prev = quickPhotoPath
                    if (prev != null && prev != file.absolutePath) {
                        deleteTempPhotoIfNotOriginal(prev)
                    }
                    quickPhotoPath = file.absolutePath
                    quickComposerVisible = true
                } else {
                    Toast.makeText(context, "未获取到照片，请重试", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            file?.let { runCatching { it.delete() } }
        }
    }

    val galleryHomeworkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) { TaskPhotoStore.copyFromGalleryUri(context, uri) }
                if (path != null) {
                    val prev = quickPhotoPath
                    if (prev != null && prev != path) deleteTempPhotoIfNotOriginal(prev)
                    quickPhotoPath = path
                } else {
                    Toast.makeText(context, "图片读取失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun launchHomeworkCamera() {
        runCatching {
            val (file, uri) = TaskPhotoStore.createCaptureTarget(context)
            pendingCaptureFile = file
            cameraLauncher.launch(uri)
        }.onFailure {
            pendingCaptureFile = null
            Toast.makeText(context, "无法调用系统相机", Toast.LENGTH_SHORT).show()
        }
    }

    fun openQuickHomeworkComposer(courseId: Long?, launchCameraFirst: Boolean, badgeOverride: String? = null) {
        editingTask = null
        val targetId = courseId?.takeIf { it > 0L }
        val badge = badgeOverride ?: if (targetId != null) {
            val name = state.courses.firstOrNull { it.course.id == targetId }?.course?.name
            name?.let { "已关联课程：$it" }
        } else null
        quickCourseId = targetId
        quickCourseBadge = badge
        quickPhotoPath = null
        if (launchCameraFirst) {
            launchHomeworkCamera()
        } else {
            quickComposerVisible = true
        }
    }

    fun openEditTaskComposer(task: com.glintschedule.app.data.db.CourseTaskEntity, launchCameraFirst: Boolean = false) {
        editingTask = task
        quickCourseId = task.courseId
        quickCourseBadge = task.courseId?.let { cid ->
            state.courses.firstOrNull { it.course.id == cid }?.course?.name?.let { "正在编辑 · $it" }
        }
        quickPhotoPath = task.photoPath
        if (launchCameraFirst) {
            launchHomeworkCamera()
        } else {
            quickComposerVisible = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val portalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val json = result.data?.getStringExtra(PortalImportActivity.EXTRA_IMPORT_RESULT_JSON)
            val replace = result.data?.getBooleanExtra(PortalImportActivity.EXTRA_REPLACE_EXISTING, false) ?: false
            if (!json.isNullOrBlank()) {
                viewModel.importFromPortalResultJson(json, replace)
            }
        }
    }

    LaunchedEffect(shortcutRequest?.triggerId) {
        val req = shortcutRequest ?: return@LaunchedEffect
        when (req.action) {
            AppShortcutHelper.ACTION_TODAY -> {
                forceTodayTrigger++
                navController.navigate("schedule") {
                    popUpTo("schedule") { saveState = true }
                    launchSingleTop = true
                }
            }
            AppShortcutHelper.ACTION_ADD_COURSE -> {
                navController.navigate("editor?courseId=-1&day=-1&sec=-1&endSec=-1") { launchSingleTop = true }
            }
            AppShortcutHelper.ACTION_IMPORT -> {
                portalLauncher.launch(Intent(context, PortalImportActivity::class.java))
            }
            AppShortcutHelper.ACTION_EXCEPTIONS -> {
                navController.navigate("exceptions") { launchSingleTop = true }
            }
            AppShortcutHelper.ACTION_TASKS -> {
                navController.navigate("tasks") {
                    popUpTo("schedule") { saveState = true }
                    launchSingleTop = true
                }
            }
            AppShortcutHelper.ACTION_QUICK_HOMEWORK -> {
                val live = resolveLiveMatch()
                val cid = req.courseId ?: live?.instance?.course?.id?.takeIf { it > 0L }
                val cName = req.courseName ?: live?.instance?.course?.name
                val badge = when {
                    cName == null -> null
                    live?.relation == ClassRelation.ONGOING -> "正在上课：$cName"
                    live?.relation == ClassRelation.JUST_ENDED -> "刚刚下课：$cName"
                    else -> "已关联：$cName"
                }
                openQuickHomeworkComposer(cid, launchCameraFirst = false, badgeOverride = badge)
            }
            AppShortcutHelper.ACTION_SNAP_HOMEWORK_PHOTO -> {
                val live = resolveLiveMatch()
                val cid = req.courseId ?: live?.instance?.course?.id?.takeIf { it > 0L }
                val cName = req.courseName ?: live?.instance?.course?.name
                val badge = when {
                    cName == null -> null
                    live?.relation == ClassRelation.ONGOING -> "正在上课：$cName"
                    live?.relation == ClassRelation.JUST_ENDED -> "刚刚下课：$cName"
                    else -> "已关联：$cName"
                }
                openQuickHomeworkComposer(cid, launchCameraFirst = true, badgeOverride = badge)
            }
        }
        onShortcutConsumed()
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (!text.isNullOrBlank()) pendingImportPayload = "json" to text
            }
        }
    }

    val importIcsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (!text.isNullOrBlank()) pendingImportPayload = "ics" to text
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildExportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                }
                Toast.makeText(context, "已导出 JSON 备份", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ics = viewModel.buildExportIcs()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(ics) }
                }
                Toast.makeText(context, "已导出 .ics 日历", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = bottomTabs.any { it.route == currentRoute }

    val liquidGlass by ThemePrefs.liquidGlass.collectAsStateWithLifecycle()
    val windowEffect by ThemePrefs.windowEffect.collectAsStateWithLifecycle()
    val autoHideDock by ThemePrefs.autoHideDock.collectAsStateWithLifecycle()
    val motionPreset by ThemePrefs.motionPreset.collectAsStateWithLifecycle()
    val predictiveBack by ThemePrefs.predictiveBack.collectAsStateWithLifecycle()
    var dockVisible by remember { mutableStateOf(true) }
    var scrollAccum by remember { mutableFloatStateOf(0f) }

    // When predictive back toggle is off on nested routes, handle back directly without predictive preview
    BackHandler(enabled = !predictiveBack && currentRoute != null && !showBottomBar) {
        navController.popBackStack()
    }

    LaunchedEffect(currentRoute, autoHideDock) {
        dockVisible = true
        scrollAccum = 0f
    }

    val dockScrollConnection = remember(autoHideDock, showBottomBar) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!autoHideDock || !showBottomBar) return Offset.Zero
                val dy = consumed.y
                if (dy == 0f) return Offset.Zero
                if ((scrollAccum > 0f && dy < 0f) || (scrollAccum < 0f && dy > 0f)) {
                    scrollAccum = 0f
                }
                scrollAccum += dy
                if (scrollAccum < -24f && dockVisible) {
                    dockVisible = false
                    scrollAccum = 0f
                } else if (scrollAccum > 24f && !dockVisible) {
                    dockVisible = true
                    scrollAccum = 0f
                }
                return Offset.Zero
            }
        }
    }

    val hazeState = remember { HazeState() }
    val backdropLayer = rememberGraphicsLayer()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layoutInfo = WindowLayoutInfo.fromSize(maxWidth, maxHeight)
        val layoutClass = layoutInfo.layoutClass
        val useSideRail = layoutInfo.useSideRail && showBottomBar
        val effectiveDockVisible = if (useSideRail) false else (!autoHideDock || dockVisible)

        CompositionLocalProvider(
            LocalHazeState provides hazeState,
            LocalBackdropLayer provides backdropLayer,
            LocalDockVisible provides effectiveDockVisible,
            LocalWindowLayoutClass provides layoutClass,
            LocalWindowLayoutInfo provides layoutInfo
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val recordBackdrop = windowEffect == WindowEffectMode.LIQUID_GLASS &&
                    showBottomBar &&
                    !useSideRail &&
                    effectiveDockVisible &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                // Record BOTH ambient backdrop AND NavHost content only when AGSL Liquid Glass dock is visible
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (recordBackdrop) {
                                Modifier.drawWithContent {
                                    backdropLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(backdropLayer)
                                }
                            } else Modifier
                        )
                        .hazeSource(state = hazeState)
                ) {
                    PureGlassBackdrop(enabled = liquidGlass)
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useSideRail) {
                            PureNavigationRail(
                                items = bottomTabs,
                                selectedRoute = currentRoute,
                                compact = layoutInfo.isShortLandscape,
                                onSelect = { route ->
                                    if (currentRoute != route) {
                                        navController.navigate(route) {
                                            popUpTo("schedule") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .nestedScroll(dockScrollConnection)
                                .then(
                                    if (showBottomBar && !useSideRail && !liquidGlass && effectiveDockVisible) {
                                        Modifier.navigationBarsPadding().padding(bottom = 58.dp)
                                    } else Modifier
                                )
                        ) {
                            NavHost(
                    navController = navController,
                    startDestination = "schedule",
                    enterTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val fromIdx = topLevelTabOrder[from]
                        val toIdx = topLevelTabOrder[to]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            if (layoutInfo.useSideRail) {
                                // Side NavigationRail switches vertically (top-to-bottom order)
                                if (motionPreset == MotionPreset.REDUCED) EnterTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    slideInVertically(tween(230, easing = FastOutSlowInEasing)) { dir * it / 10 } +
                                        fadeIn(tween(220))
                                }
                            } else {
                                // Bottom dock switches horizontally matching tab order
                                if (motionPreset == MotionPreset.REDUCED) EnterTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * it / 4 } +
                                        fadeIn(tween(210))
                                }
                            }
                        } else navEnterTransition(motionPreset)
                    },
                    exitTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val fromIdx = topLevelTabOrder[from]
                        val toIdx = topLevelTabOrder[to]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            if (layoutInfo.useSideRail) {
                                if (motionPreset == MotionPreset.REDUCED) ExitTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) -1 else 1
                                    slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { dir * it / 12 } +
                                        fadeOut(tween(160))
                                }
                            } else {
                                if (motionPreset == MotionPreset.REDUCED) ExitTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) -1 else 1
                                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { dir * it / 5 } +
                                        fadeOut(tween(160))
                                }
                            }
                        } else navExitTransition(motionPreset)
                    },
                    popEnterTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val fromIdx = topLevelTabOrder[from]
                        val toIdx = topLevelTabOrder[to]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            if (layoutInfo.useSideRail) {
                                if (motionPreset == MotionPreset.REDUCED) EnterTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    slideInVertically(tween(230, easing = FastOutSlowInEasing)) { dir * it / 10 } +
                                        fadeIn(tween(220))
                                }
                            } else {
                                if (motionPreset == MotionPreset.REDUCED) EnterTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * it / 4 } +
                                        fadeIn(tween(210))
                                }
                            }
                        } else navPopEnterTransition(motionPreset)
                    },
                    popExitTransition = {
                        val from = initialState.destination.route
                        val to = targetState.destination.route
                        val fromIdx = topLevelTabOrder[from]
                        val toIdx = topLevelTabOrder[to]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            if (layoutInfo.useSideRail) {
                                if (motionPreset == MotionPreset.REDUCED) ExitTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) -1 else 1
                                    slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { dir * it / 12 } +
                                        fadeOut(tween(160))
                                }
                            } else {
                                if (motionPreset == MotionPreset.REDUCED) ExitTransition.None
                                else {
                                    val dir = if (toIdx > fromIdx) -1 else 1
                                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { dir * it / 5 } +
                                        fadeOut(tween(160))
                                }
                            }
                        } else navPopExitTransition(motionPreset)
                    }
                ) {
                    composable("schedule") {
                        ScheduleScreen(
                            state = state,
                            forceTodayTrigger = forceTodayTrigger,
                            onAddCourse = { day, sec, endSec ->
                                navController.navigate("editor?courseId=-1&day=${day ?: -1}&sec=${sec ?: -1}&endSec=${endSec ?: -1}")
                            },
                            onEditCourse = { id ->
                                navController.navigate("editor?courseId=$id&day=-1&sec=-1&endSec=-1")
                            },
                            onDeleteCourse = { id -> viewModel.deleteCourses(listOf(id)) },
                            onQuickCancelSession = viewModel::quickCancelSession,
                            onQuickMoveSession = viewModel::quickMoveSession,
                            onToggleTask = { viewModel.toggleTaskCompleted(it) },
                            onOpenPortalImport = {
                                portalLauncher.launch(Intent(context, PortalImportActivity::class.java))
                            },
                            onOpenExceptionManager = { navController.navigate("exceptions") },
                            onOpenSectionTimes = { navController.navigate("section_times") },
                            onOpenAppearance = { navController.navigate("settings_appearance") },
                            onLaunchApp = { pkg ->
                                if (!viewModel.container.automationExecutor.launchOrUnfreezeApp(pkg)) {
                                    Toast.makeText(context, "未找到该应用或冻结工具未能解冻启动", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onQuickAddHomework = { cid, cameraFirst ->
                                openQuickHomeworkComposer(cid, launchCameraFirst = cameraFirst)
                            }
                        )
                    }
                    composable("tasks") {
                        TasksScreen(
                            state = state,
                            onOpenQuickComposer = { cid, cameraFirst ->
                                openQuickHomeworkComposer(cid, launchCameraFirst = cameraFirst)
                            },
                            onEditTask = { task ->
                                openEditTaskComposer(task, launchCameraFirst = false)
                            },
                            onCapturePhotoForTask = { task ->
                                openEditTaskComposer(task, launchCameraFirst = true)
                            },
                            onAskAiWithTask = { path, title, cName ->
                                val hint = when {
                                    !path.isNullOrBlank() && cName.isNotBlank() ->
                                        "这是「$cName」的待办「$title」板书/作业照片，请帮我识别内容并整理要点。"
                                    !path.isNullOrBlank() ->
                                        "这是待办「$title」的板书/作业照片，请帮我识别内容并整理要点。"
                                    cName.isNotBlank() ->
                                        "关于「$cName」的待办「$title」，请帮我拆解执行步骤并给出复习/完成建议。"
                                    else ->
                                        "关于待办「$title」，请帮我拆解步骤并给出完成建议。"
                                }
                                AiPhotoHandoff.offer(path, hint)
                                navController.navigate("ai_assistant") { launchSingleTop = true }
                            },
                            onToggleTask = viewModel::toggleTaskCompleted,
                            onDeleteTask = viewModel::deleteTask,
                            onDeleteCompleted = viewModel::deleteCompletedTasks
                        )
                    }
                    composable("automation") {
                        AutomationScreen(
                            state = state,
                            onSaveSemesterConfig = viewModel::saveSemesterConfig,
                            onTestPreClass = viewModel::testPreClassAutomation,
                            onTestPostClass = viewModel::testPostClassAutomation,
                            onOpenPermissionDoctor = { navController.navigate("permissions") },
                            onEditCourse = { id -> navController.navigate("editor?courseId=$id&day=-1&sec=-1&endSec=-1") }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            state = state,
                            onOpenAppearance = { navController.navigate("settings_appearance") },
                            onOpenIsland = { navController.navigate("settings_island") },
                            onOpenImportBackup = { navController.navigate("settings_import") },
                            onOpenSemesterManage = { navController.navigate("settings_semester") },
                            onOpenAiAssistant = { navController.navigate("ai_assistant") },
                            onOpenMcpServer = { navController.navigate("mcp_server") },
                            onOpenPermissionDoctor = { navController.navigate("permissions") },
                            onOpenGuide = {
                                navController.navigate("schedule") {
                                    popUpTo("schedule") { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                    composable("ai_assistant") {
                        AiAssistantScreen(
                            onOpenSettings = { navController.navigate("ai_settings") },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("ai_settings") {
                        AiSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    composable("mcp_server") {
                        McpServerScreen(onBack = { navController.popBackStack() })
                    }
                    composable("settings_appearance") {
                        AppearanceSettingsScreen(
                            onApplyPaletteToCourses = viewModel::applyPaletteToAllCourses,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("settings_island") {
                        IslandReminderSettingsScreen(
                            state = state,
                            onSaveSemesterConfig = viewModel::saveSemesterConfig,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("settings_import") {
                        ImportBackupSettingsScreen(
                            onOpenPortalImport = {
                                portalLauncher.launch(Intent(context, PortalImportActivity::class.java))
                            },
                            onOpenAiAssistant = { navController.navigate("ai_assistant") },
                            onImportAiJson = viewModel::importFromAiJson,
                            onImportJsonOrWakeUp = { importJsonLauncher.launch(arrayOf("*/*")) },
                            onImportIcs = { importIcsLauncher.launch(arrayOf("text/calendar", "*/*")) },
                            onExportJson = { exportJsonLauncher.launch("glintschedule_backup.json") },
                            onExportIcs = { exportIcsLauncher.launch("glintschedule.ics") },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("settings_semester") {
                        SemesterManageSettingsScreen(
                            state = state,
                            onSaveSemesterConfig = viewModel::saveSemesterConfig,
                            onOpenSectionTimes = { navController.navigate("section_times") },
                            onOpenBatchEdit = { navController.navigate("batch_edit") },
                            onOpenExceptions = { navController.navigate("exceptions") },
                            onClearAllCourses = viewModel::clearAllCourses,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = "editor?courseId={courseId}&day={day}&sec={sec}&endSec={endSec}",
                        arguments = listOf(
                            navArgument("courseId") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("day") { type = NavType.IntType; defaultValue = -1 },
                            navArgument("sec") { type = NavType.IntType; defaultValue = -1 },
                            navArgument("endSec") { type = NavType.IntType; defaultValue = -1 }
                        )
                    ) { entry ->
                        val courseId = entry.arguments?.getLong("courseId") ?: -1L
                        val day = entry.arguments?.getInt("day")?.takeIf { it in 1..7 }
                        val sec = entry.arguments?.getInt("sec")?.takeIf { it >= 1 }
                        val endSec = entry.arguments?.getInt("endSec")?.takeIf { it >= 1 }
                        val existing = state.courses.firstOrNull { it.course.id == courseId }
                        CourseEditorScreen(
                            existingCourse = existing,
                            initialDayOfWeek = day,
                            initialStartSection = sec,
                            initialEndSection = endSec,
                            appState = state,
                            onSave = { entity, sessions ->
                                viewModel.saveCourse(entity, sessions) { navController.popBackStack() }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("batch_edit") {
                        BatchEditScreen(
                            courses = state.courses,
                            onDelete = viewModel::deleteCourses,
                            onShiftWeeks = viewModel::batchShiftWeeks,
                            onUpdateColor = viewModel::batchUpdateColor,
                            onToggleOverride = viewModel::batchUpdateOverride,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("section_times") {
                        SectionTimeEditorScreen(
                            initialTimes = state.sectionTimes,
                            onSave = viewModel::saveSectionTimes,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("exceptions") {
                        ExceptionManagerScreen(
                            state = state,
                            onSaveException = viewModel::saveException,
                            onDeleteException = viewModel::deleteException,
                            onSaveDaySwaps = viewModel::saveDaySwaps,
                            onDeleteDaySwaps = viewModel::deleteDaySwaps,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("permissions") {
                        PermissionDoctorScreen(onBack = { navController.popBackStack() })
                    }
                }
                }
                }
            }

            if (showBottomBar && !useSideRail) {
                val dockEnter = when (motionPreset) {
                    MotionPreset.REDUCED -> EnterTransition.None
                    MotionPreset.SNAPPY -> slideInVertically(tween(140)) { it } + fadeIn(tween(140))
                    else -> slideInVertically(spring(dampingRatio = 0.82f, stiffness = 380f)) { it } + fadeIn(tween(220))
                }
                val dockExit = when (motionPreset) {
                    MotionPreset.REDUCED -> ExitTransition.None
                    MotionPreset.SNAPPY -> slideOutVertically(tween(120)) { it } + fadeOut(tween(120))
                    else -> slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180))
                }
                AnimatedVisibility(
                    visible = effectiveDockVisible,
                    enter = dockEnter,
                    exit = dockExit,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Box(
                        modifier = if (layoutClass == WindowLayoutClass.MEDIUM) {
                            Modifier.widthIn(max = 460.dp)
                        } else Modifier
                    ) {
                        PureBottomDock(
                            items = bottomTabs,
                            selectedRoute = currentRoute,
                            onSelect = { route ->
                                if (currentRoute != route) {
                                    navController.navigate(route) {
                                        popUpTo("schedule") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            hazeState = hazeState
                        )
                    }
                }

                // Subtle restore handle when auto-hidden so user can tap or swipe up anytime
                if (autoHideDock && !effectiveDockVisible) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .width(120.dp)
                            .height(28.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { dockVisible = true }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -6f) dockVisible = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.textMuted.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
    }

    if (quickComposerVisible) {
        val currentEditing = editingTask
        QuickHomeworkComposerSheet(
            courses = state.courses,
            semesterConfig = state.semesterConfig,
            sectionTimes = state.sectionTimes,
            exceptions = state.exceptions,
            daySwaps = state.daySwaps,
            initialCourseId = quickCourseId,
            initialCourseBadge = quickCourseBadge,
            photoPath = quickPhotoPath,
            editingTask = currentEditing,
            onCapturePhoto = { launchHomeworkCamera() },
            onPickGalleryPhoto = { galleryHomeworkLauncher.launch("image/*") },
            onRemovePhoto = {
                deleteTempPhotoIfNotOriginal(quickPhotoPath)
                quickPhotoPath = null
            },
            onAskAiWithPhoto = { path, cName ->
                deleteTempPhotoIfNotOriginal(quickPhotoPath)
                quickPhotoPath = null
                editingTask = null
                quickComposerVisible = false
                val hint = if (cName.isNotBlank()) "这是「$cName」的板书/作业照片，请帮我识别并整理成待办作业。"
                else "请帮我识别这张板书/作业照片并整理成待办事项。"
                AiPhotoHandoff.offer(path, hint)
                navController.navigate("ai_assistant") { launchSingleTop = true }
            },
            onDismiss = {
                deleteTempPhotoIfNotOriginal(quickPhotoPath)
                quickPhotoPath = null
                editingTask = null
                quickComposerVisible = false
            },
            onSave = { cid, title, phase, recurring, path, remindNext, customMs, targetDay ->
                if (currentEditing != null) {
                    val oldPath = currentEditing.photoPath
                    if (!oldPath.isNullOrBlank() && oldPath != path) {
                        TaskPhotoStore.deletePhoto(context, oldPath)
                    }
                    viewModel.updateTask(
                        currentEditing.copy(
                            courseId = cid,
                            title = title,
                            triggerPhase = phase.name,
                            isRecurring = recurring,
                            photoPath = path,
                            remindBeforeNextClass = remindNext,
                            customReminderAtMillis = customMs,
                            targetDateEpochDay = targetDay
                        )
                    )
                } else {
                    viewModel.addTask(
                        courseId = cid,
                        title = title,
                        phase = phase,
                        isRecurring = recurring,
                        photoPath = path,
                        remindBeforeNextClass = remindNext,
                        customReminderAtMillis = customMs,
                        targetDateEpochDay = targetDay
                    )
                }
                quickPhotoPath = null
                editingTask = null
                quickComposerVisible = false
            }
        )
    }

    pendingImportPayload?.let { (type, content) ->
        AlertDialog(
            onDismissRequest = { pendingImportPayload = null },
            title = { Text("选择导入方式") },
            text = { Text("请选择将导入的课程“合并追加”到现有课表，还是“清空覆盖”原有课表？") },
            dismissButton = {
                TextButton(onClick = {
                    pendingImportPayload = null
                    if (type == "json") viewModel.importFromJsonOrWakeUp(content, replaceExisting = false)
                    else viewModel.importFromIcs(content, replaceExisting = false)
                }) { Text("合并追加") }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImportPayload = null
                    if (type == "json") viewModel.importFromJsonOrWakeUp(content, replaceExisting = true)
                    else viewModel.importFromIcs(content, replaceExisting = true)
                }) { Text("清空并覆盖") }
            }
        )
    }
}

private fun navEnterTransition(preset: MotionPreset): EnterTransition = when (preset) {
    MotionPreset.SPRING_FLUID -> slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 360f)) { it / 3 } +
        scaleIn(spring(dampingRatio = 0.86f, stiffness = 360f), initialScale = 0.96f) +
        fadeIn(tween(220))
    MotionPreset.COLOROS_AQUA -> slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 4 } +
        scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.95f) +
        fadeIn(tween(300, easing = FastOutSlowInEasing))
    MotionPreset.SCALE_FADE -> scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.92f) + fadeIn(tween(240))
    MotionPreset.SHARED_AXIS -> slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(240))
    MotionPreset.SNAPPY -> slideInHorizontally(tween(150, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(150))
    MotionPreset.REDUCED -> EnterTransition.None
}

private fun navExitTransition(preset: MotionPreset): ExitTransition = when (preset) {
    MotionPreset.SPRING_FLUID -> slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 5 } +
        scaleOut(tween(260), targetScale = 0.96f) +
        fadeOut(tween(200))
    MotionPreset.COLOROS_AQUA -> slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 6 } +
        scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.96f) +
        fadeOut(tween(240))
    MotionPreset.SCALE_FADE -> scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = 1.04f) + fadeOut(tween(200))
    MotionPreset.SHARED_AXIS -> slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(200))
    MotionPreset.SNAPPY -> slideOutHorizontally(tween(130, easing = FastOutSlowInEasing)) { -it / 8 } + fadeOut(tween(130))
    MotionPreset.REDUCED -> ExitTransition.None
}

private fun navPopEnterTransition(preset: MotionPreset): EnterTransition = when (preset) {
    MotionPreset.SPRING_FLUID -> slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 360f)) { -it / 5 } +
        scaleIn(spring(dampingRatio = 0.88f, stiffness = 360f), initialScale = 0.95f) +
        fadeIn(tween(200))
    MotionPreset.COLOROS_AQUA -> slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it / 6 } +
        scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.96f) +
        fadeIn(tween(260))
    MotionPreset.SCALE_FADE -> scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 1.04f) + fadeIn(tween(220))
    MotionPreset.SHARED_AXIS -> slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(220))
    MotionPreset.SNAPPY -> slideInHorizontally(tween(140, easing = FastOutSlowInEasing)) { -it / 8 } + fadeIn(tween(140))
    MotionPreset.REDUCED -> EnterTransition.None
}

private fun navPopExitTransition(preset: MotionPreset): ExitTransition = when (preset) {
    MotionPreset.SPRING_FLUID -> slideOutHorizontally(spring(dampingRatio = 0.86f, stiffness = 360f)) { it / 3 } +
        scaleOut(tween(220), targetScale = 0.94f) +
        fadeOut(tween(200))
    MotionPreset.COLOROS_AQUA -> slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 4 } +
        scaleOut(tween(320, easing = FastOutSlowInEasing), targetScale = 0.95f) +
        fadeOut(tween(240))
    MotionPreset.SCALE_FADE -> scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = 0.92f) + fadeOut(tween(200))
    MotionPreset.SHARED_AXIS -> slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(200))
    MotionPreset.SNAPPY -> slideOutHorizontally(tween(130, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(120))
    MotionPreset.REDUCED -> ExitTransition.None
}
