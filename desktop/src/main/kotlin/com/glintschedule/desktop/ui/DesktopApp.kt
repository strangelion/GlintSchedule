package com.glintschedule.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.data.DesktopDataStore
import com.glintschedule.desktop.data.DesktopMemoryItem
import com.glintschedule.desktop.data.DesktopSessionState
import com.glintschedule.desktop.data.DesktopSettings
import com.glintschedule.desktop.data.DesktopWindowEffect
import com.glintschedule.sync.GlintSyncSnapshot
import kotlinx.coroutines.launch

private enum class DesktopTab(val label: String, val icon: ImageVector) {
    SCHEDULE("课表", DesktopGlintIcons.Schedule),
    TASKS("清单", DesktopGlintIcons.Tasks),
    SYNC("同步", DesktopGlintIcons.Sync),
    AI("AI 助手", DesktopGlintIcons.Sparkles),
    SETTINGS("设置", DesktopGlintIcons.Settings)
}

@Composable
fun DesktopApp(
    dataStore: DesktopDataStore = remember { DesktopDataStore() },
    shortcutEvent: DesktopShortcutEvent? = null
) {
    var settings by remember { mutableStateOf(dataStore.loadSettings()) }
    var snapshot by remember { mutableStateOf(dataStore.loadSnapshot(settings)) }
    var memories by remember { mutableStateOf(dataStore.loadMemories()) }
    var session by remember { mutableStateOf(dataStore.loadSession()) }
    var activeTab by remember { mutableStateOf(DesktopTab.SCHEDULE) }
    var aiPrefill by remember { mutableStateOf<String?>(null) }
    var taskPrefillCourse by remember { mutableStateOf<String?>(null) }
    var showShortcutHelp by remember { mutableStateOf(false) }

    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val brandPainter = remember { GlintBrandIconPainter() }

    fun notify(msg: String) {
        scope.launch { snackbarHost.showSnackbar(msg) }
    }

    fun updateSettings(next: DesktopSettings) {
        settings = next
        dataStore.saveSettings(next)
    }

    fun updateSnapshot(next: GlintSyncSnapshot) {
        snapshot = next
        dataStore.saveSnapshot(next)
    }

    fun updateMemories(next: List<DesktopMemoryItem>) {
        memories = next
        dataStore.saveMemories(next)
    }

    fun updateSession(next: DesktopSessionState) {
        session = next
        dataStore.saveSession(next)
    }

    LaunchedEffect(shortcutEvent?.seq) {
        val ev = shortcutEvent ?: return@LaunchedEffect
        when (ev.action) {
            DesktopShortcutAction.TAB_1 -> activeTab = DesktopTab.SCHEDULE
            DesktopShortcutAction.TAB_2 -> activeTab = DesktopTab.TASKS
            DesktopShortcutAction.TAB_3 -> activeTab = DesktopTab.SYNC
            DesktopShortcutAction.TAB_4 -> activeTab = DesktopTab.AI
            DesktopShortcutAction.TAB_5, DesktopShortcutAction.OPEN_SETTINGS -> activeTab = DesktopTab.SETTINGS
            DesktopShortcutAction.TOGGLE_THEME -> updateSettings(settings.copy(darkTheme = !settings.darkTheme))
            DesktopShortcutAction.TOGGLE_HELP -> showShortcutHelp = !showShortcutHelp
            DesktopShortcutAction.ESCAPE -> if (showShortcutHelp) showShortcutHelp = false
            else -> Unit
        }
    }

    DesktopTheme(
        dark = settings.darkTheme,
        windowEffect = settings.windowEffect,
        glassStyle = settings.glassStyle
    ) {
        val c = LocalDesktopColors.current
        val glass = settings.windowEffect != DesktopWindowEffect.NONE
        val railShape = RoundedCornerShape(22.dp)
        val railBg = if (glass) {
            if (c.isDark) Color(0xFF141D2D).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.74f)
        } else c.card

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHost) },
            containerColor = Color.Transparent
        ) { pad ->
            Box(modifier = Modifier.fillMaxSize().padding(pad)) {
                DesktopGlassBackdrop()
                Row(modifier = Modifier.fillMaxSize()) {
                    // Floating Glass NavigationRail
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .fillMaxHeight()
                                .shadow(
                                    elevation = if (glass) (if (c.isDark) 12.dp else 8.dp) else 2.dp,
                                    shape = railShape,
                                    ambientColor = Color.Black.copy(alpha = if (c.isDark) 0.40f else 0.10f),
                                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.34f else 0.08f)
                                )
                                .clip(railShape)
                                .background(railBg)
                                .then(if (glass) Modifier.background(desktopGlassSheenBrush(c.isDark)) else Modifier)
                                .border(
                                    width = 1.dp,
                                    brush = if (glass) desktopGlassRimBrush(c.isDark, settings.glassStyle) else SolidColor(c.border),
                                    shape = railShape
                                )
                                .padding(vertical = 16.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = brandPainter,
                                contentDescription = "琉课图标",
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.height(5.dp))
                            Text("琉课", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text("Desktop", fontSize = 9.sp, color = c.textMuted)
                            Spacer(Modifier.height(16.dp))

                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                DesktopTab.entries.forEach { tab ->
                                    val active = activeTab == tab
                                    val tint by animateColorAsState(if (active) c.accent else c.textSecondary)
                                    val pillBg by animateColorAsState(
                                        if (active) c.accentSoft.copy(alpha = if (glass) 0.85f else 1f) else Color.Transparent
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(pillBg)
                                            .then(
                                                if (active && glass) Modifier.border(0.7.dp, c.accent.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                                                else Modifier
                                            )
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) { activeTab = tab }
                                            .padding(vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = tint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = tint
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f))
                            DesktopIconButton(
                                icon = DesktopGlintIcons.Help,
                                contentDescription = "快捷键与鼠标操作 (F1)",
                                tint = c.textSecondary,
                                onClick = { showShortcutHelp = true }
                            )
                            Spacer(Modifier.height(8.dp))
                            DesktopIconButton(
                                icon = if (settings.darkTheme) DesktopGlintIcons.Sun else DesktopGlintIcons.Moon,
                                contentDescription = "切换深浅外观 (Ctrl+D)",
                                tint = c.textSecondary,
                                onClick = { updateSettings(settings.copy(darkTheme = !settings.darkTheme)) }
                            )
                        }
                    }

                    // Active Content Area
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (activeTab) {
                            DesktopTab.SCHEDULE -> DesktopScheduleView(
                                snapshot = snapshot,
                                shortcutEvent = shortcutEvent,
                                onUpdateSnapshot = ::updateSnapshot,
                                onAddTaskForCourse = { cName ->
                                    taskPrefillCourse = cName
                                    activeTab = DesktopTab.TASKS
                                },
                                onAskAiForCourse = { prompt ->
                                    aiPrefill = prompt
                                    activeTab = DesktopTab.AI
                                },
                                onNotify = ::notify
                            )
                            DesktopTab.TASKS -> DesktopTasksView(
                                snapshot = snapshot,
                                shortcutEvent = shortcutEvent,
                                prefilledCourseName = taskPrefillCourse,
                                onPrefilledCourseConsumed = { taskPrefillCourse = null },
                                onUpdateSnapshot = ::updateSnapshot,
                                onSendToAi = { prompt ->
                                    aiPrefill = prompt
                                    activeTab = DesktopTab.AI
                                },
                                onNotify = ::notify
                            )
                            DesktopTab.SYNC -> DesktopSyncView(
                                snapshot = snapshot,
                                settings = settings,
                                shortcutEvent = shortcutEvent,
                                onUpdateSettings = ::updateSettings,
                                onUpdateSnapshot = ::updateSnapshot,
                                onNotify = ::notify
                            )
                            DesktopTab.AI -> DesktopAiView(
                                snapshot = snapshot,
                                settings = settings,
                                memories = memories,
                                session = session,
                                shortcutEvent = shortcutEvent,
                                prefilledPrompt = aiPrefill,
                                onPrefilledConsumed = { aiPrefill = null },
                                onUpdateSettings = ::updateSettings,
                                onUpdateSnapshot = ::updateSnapshot,
                                onUpdateMemories = ::updateMemories,
                                onUpdateSession = ::updateSession,
                                onNotify = ::notify
                            )
                            DesktopTab.SETTINGS -> DesktopSettingsView(
                                snapshot = snapshot,
                                settings = settings,
                                dataStore = dataStore,
                                onUpdateSettings = ::updateSettings,
                                onUpdateSnapshot = ::updateSnapshot,
                                onNotify = ::notify
                            )
                        }
                    }
                }
            }
        }

        if (showShortcutHelp) {
            DesktopShortcutHelpDialog(onDismiss = { showShortcutHelp = false })
        }
    }
}
