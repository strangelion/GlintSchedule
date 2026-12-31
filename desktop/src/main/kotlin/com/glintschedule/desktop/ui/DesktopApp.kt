package com.glintschedule.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.data.DesktopDataStore
import com.glintschedule.desktop.data.DesktopMemoryItem
import com.glintschedule.desktop.data.DesktopSessionState
import com.glintschedule.desktop.data.DesktopSettings
import com.glintschedule.sync.GlintSyncSnapshot
import kotlinx.coroutines.launch

private enum class DesktopTab(val label: String, val icon: ImageVector) {
    SCHEDULE("课表", Icons.Rounded.CalendarMonth),
    TASKS("清单", Icons.Rounded.Checklist),
    SYNC("同步", Icons.Rounded.Sync),
    AI("AI 助手", Icons.Rounded.AutoAwesome),
    SETTINGS("设置", Icons.Rounded.Settings)
}

@Composable
fun DesktopApp(dataStore: DesktopDataStore = remember { DesktopDataStore() }) {
    var settings by remember { mutableStateOf(dataStore.loadSettings()) }
    var snapshot by remember { mutableStateOf(dataStore.loadSnapshot(settings)) }
    var memories by remember { mutableStateOf(dataStore.loadMemories()) }
    var session by remember { mutableStateOf(dataStore.loadSession()) }
    var activeTab by remember { mutableStateOf(DesktopTab.SCHEDULE) }
    var aiPrefill by remember { mutableStateOf<String?>(null) }

    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

    DesktopTheme(dark = settings.darkTheme) {
        val c = LocalDesktopColors.current
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHost) },
            containerColor = c.canvas
        ) { pad ->
            Row(modifier = Modifier.fillMaxSize().padding(pad)) {
                // Left NavigationRail
                Column(
                    modifier = Modifier
                        .width(86.dp)
                        .fillMaxHeight()
                        .background(c.card)
                        .padding(vertical = 18.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("琉课", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.accent)
                    Text("Desktop", fontSize = 9.5.sp, color = c.textMuted)
                    Spacer(Modifier.height(14.dp))
                    DesktopTab.entries.forEach { tab ->
                        val active = activeTab == tab
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) c.accentSoft else c.card)
                                .clickable { activeTab = tab }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) c.accent else c.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = tab.label,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) c.accent else c.textSecondary
                            )
                        }
                    }
                }

                // Active Content Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        DesktopTab.SCHEDULE -> DesktopScheduleView(
                            snapshot = snapshot,
                            onUpdateSnapshot = ::updateSnapshot,
                            onNotify = ::notify
                        )
                        DesktopTab.TASKS -> DesktopTasksView(
                            snapshot = snapshot,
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
                            onUpdateSettings = ::updateSettings,
                            onUpdateSnapshot = ::updateSnapshot,
                            onNotify = ::notify
                        )
                        DesktopTab.AI -> DesktopAiView(
                            snapshot = snapshot,
                            settings = settings,
                            memories = memories,
                            session = session,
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
}
