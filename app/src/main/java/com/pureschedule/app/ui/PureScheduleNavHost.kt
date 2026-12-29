package com.pureschedule.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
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
import com.pureschedule.app.data.prefs.ThemePrefs
import com.pureschedule.app.ui.automation.AutomationScreen
import com.pureschedule.app.ui.editor.BatchEditScreen
import com.pureschedule.app.ui.editor.CourseEditorScreen
import com.pureschedule.app.ui.importer.PortalImportActivity
import com.pureschedule.app.ui.schedule.ExceptionManagerScreen
import com.pureschedule.app.ui.schedule.MainViewModel
import com.pureschedule.app.ui.schedule.ScheduleScreen
import com.pureschedule.app.ui.settings.AppearanceSettingsScreen
import com.pureschedule.app.ui.settings.ImportBackupSettingsScreen
import com.pureschedule.app.ui.settings.IslandReminderSettingsScreen
import com.pureschedule.app.ui.settings.PermissionDoctorScreen
import com.pureschedule.app.ui.settings.SectionTimeEditorScreen
import com.pureschedule.app.ui.settings.SemesterManageSettingsScreen
import com.pureschedule.app.ui.settings.SettingsScreen
import com.pureschedule.app.ui.tasks.TasksScreen
import com.pureschedule.app.ui.theme.LocalBackdropLayer
import com.pureschedule.app.ui.theme.LocalDockVisible
import com.pureschedule.app.ui.theme.LocalHazeState
import com.pureschedule.app.ui.theme.LocalPureColors
import com.pureschedule.app.ui.theme.PureBottomDock
import com.pureschedule.app.ui.theme.PureDockItem
import com.pureschedule.app.ui.theme.PureGlassBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val bottomTabs = listOf(
    PureDockItem("schedule", "课表", Icons.Rounded.CalendarMonth),
    PureDockItem("tasks", "待办", Icons.Rounded.CheckCircle),
    PureDockItem("automation", "自动化", Icons.Rounded.AutoAwesome),
    PureDockItem("settings", "设置", Icons.Rounded.Settings)
)

@Composable
fun PureScheduleNavHost(viewModel: MainViewModel) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var pendingImportPayload by remember { mutableStateOf<Pair<String, String>?>(null) }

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
    val autoHideDock by ThemePrefs.autoHideDock.collectAsStateWithLifecycle()
    var dockVisible by remember { mutableStateOf(true) }
    var scrollAccum by remember { mutableFloatStateOf(0f) }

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

    val effectiveDockVisible = !autoHideDock || dockVisible
    val hazeState = remember { HazeState() }
    val backdropLayer = rememberGraphicsLayer()

    CompositionLocalProvider(
        LocalHazeState provides hazeState,
        LocalBackdropLayer provides backdropLayer,
        LocalDockVisible provides effectiveDockVisible
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(dockScrollConnection)
                    .then(
                        if (liquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Modifier.drawWithContent {
                                backdropLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(backdropLayer)
                            }
                        } else Modifier
                    )
                    .hazeSource(state = hazeState)
                    .then(
                        if (showBottomBar && !liquidGlass && effectiveDockVisible) {
                            Modifier.navigationBarsPadding().padding(bottom = 58.dp)
                        } else Modifier
                    )
            ) {
                PureGlassBackdrop(enabled = liquidGlass)
                NavHost(navController = navController, startDestination = "schedule") {
                    composable("schedule") {
                        ScheduleScreen(
                            state = state,
                            onAddCourse = { day, sec ->
                                navController.navigate("editor?courseId=-1&day=${day ?: -1}&sec=${sec ?: -1}")
                            },
                            onEditCourse = { id ->
                                navController.navigate("editor?courseId=$id&day=-1&sec=-1")
                            },
                            onDeleteCourse = { id -> viewModel.deleteCourses(listOf(id)) },
                            onQuickCancelSession = viewModel::quickCancelSession,
                            onQuickMoveSession = viewModel::quickMoveSession,
                            onToggleTask = { viewModel.toggleTaskCompleted(it) },
                            onOpenPortalImport = {
                                portalLauncher.launch(Intent(context, PortalImportActivity::class.java))
                            },
                            onOpenExceptionManager = { navController.navigate("exceptions") },
                            onLaunchApp = { pkg ->
                                if (!viewModel.container.automationExecutor.launchOrUnfreezeApp(pkg)) {
                                    Toast.makeText(context, "未找到该应用或雹未能解冻启动", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    composable("tasks") {
                        TasksScreen(
                            state = state,
                            onAddTask = viewModel::addTask,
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
                            onEditCourse = { id -> navController.navigate("editor?courseId=$id&day=-1&sec=-1") }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            state = state,
                            onOpenAppearance = { navController.navigate("settings_appearance") },
                            onOpenIsland = { navController.navigate("settings_island") },
                            onOpenImportBackup = { navController.navigate("settings_import") },
                            onOpenSemesterManage = { navController.navigate("settings_semester") },
                            onOpenPermissionDoctor = { navController.navigate("permissions") }
                        )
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
                        route = "editor?courseId={courseId}&day={day}&sec={sec}",
                        arguments = listOf(
                            navArgument("courseId") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("day") { type = NavType.IntType; defaultValue = -1 },
                            navArgument("sec") { type = NavType.IntType; defaultValue = -1 }
                        )
                    ) { entry ->
                        val courseId = entry.arguments?.getLong("courseId") ?: -1L
                        val day = entry.arguments?.getInt("day")?.takeIf { it in 1..7 }
                        val sec = entry.arguments?.getInt("sec")?.takeIf { it >= 1 }
                        val existing = state.courses.firstOrNull { it.course.id == courseId }
                        CourseEditorScreen(
                            existingCourse = existing,
                            initialDayOfWeek = day,
                            initialStartSection = sec,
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
                            onSaveDaySwap = viewModel::saveDaySwap,
                            onDeleteDaySwap = viewModel::deleteDaySwap,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("permissions") {
                        PermissionDoctorScreen(onBack = { navController.popBackStack() })
                    }
                }
            }

            if (showBottomBar) {
                AnimatedVisibility(
                    visible = effectiveDockVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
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
