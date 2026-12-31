package com.glintschedule.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.data.DesktopSettings
import com.glintschedule.desktop.sync.DesktopSyncClient
import com.glintschedule.sync.ConflictChoice
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncConflictEngine
import com.glintschedule.sync.SyncDiffReport
import com.glintschedule.sync.SyncMergeStrategy
import com.glintschedule.sync.SyncWeekMask
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun DesktopSyncView(
    snapshot: GlintSyncSnapshot,
    settings: DesktopSettings,
    shortcutEvent: DesktopShortcutEvent? = null,
    onUpdateSettings: (DesktopSettings) -> Unit,
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var remoteSnapshot by remember { mutableStateOf<GlintSyncSnapshot?>(null) }
    var diffReport by remember { mutableStateOf<SyncDiffReport?>(null) }
    val choices = remember { mutableStateMapOf<String, ConflictChoice>() }
    var statusText by remember { mutableStateOf("尚未拉取对端快照") }

    fun loadRemoteForDiff(remote: GlintSyncSnapshot, sourceLabel: String) {
        remoteSnapshot = remote
        val report = SyncConflictEngine.analyze(snapshot, remote)
        diffReport = report
        choices.clear()
        report.conflicts.forEach { choices[it.id] = it.defaultChoice }
        statusText = "已从 $sourceLabel 拉取：${report.summary}"
        onNotify(statusText)
    }

    fun triggerLanPull() {
        if (busy) return
        busy = true
        scope.launch {
            val res = DesktopSyncClient.pullFromPhone(
                settings.phoneSyncUrl, settings.phoneSyncToken, settings.deviceId, settings.deviceName
            )
            busy = false
            res.onSuccess { loadRemoteForDiff(it, "手机端") }
                .onFailure {
                    statusText = "连接失败：${it.message}"
                    onNotify(statusText)
                }
        }
    }

    LaunchedEffect(shortcutEvent?.seq) {
        if (shortcutEvent?.action == DesktopShortcutAction.REFRESH_SYNC) {
            triggerLanPull()
        }
    }

    fun applyMerged(pushBackToPhone: Boolean) {
        val remote = remoteSnapshot ?: return
        val merged = SyncConflictEngine.merge(
            local = snapshot,
            remote = remote,
            strategy = SyncMergeStrategy.SMART_MERGE,
            choices = choices.toMap(),
            deviceId = settings.deviceId,
            deviceName = settings.deviceName
        )
        onUpdateSnapshot(merged)
        if (pushBackToPhone) {
            busy = true
            scope.launch {
                val res = DesktopSyncClient.pushToPhone(
                    settings.phoneSyncUrl, settings.phoneSyncToken, settings.deviceId, settings.deviceName, merged
                )
                busy = false
                val msg = res.getOrElse { "回写失败：${it.message}" }
                statusText = msg
                onNotify(msg)
            }
        } else {
            remoteSnapshot = null
            diffReport = null
            statusText = "已将合并结果保存至电脑端（${merged.courses.size} 门课、${merged.tasks.size} 条待办）"
            onNotify(statusText)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("跨端共享与冲突检查", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
            Text("支持局域网/IPv6 与手机端琉课直连同步，也支持共享 JSON / 旧备份导入导出，合并前逐项审查差异与排课冲突", fontSize = 12.sp, color = c.textSecondary)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DesktopCard(modifier = Modifier.weight(1.2f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(DesktopGlintIcons.Sync, null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text("局域网 / IPv6 直连手机", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    }
                    OutlinedTextField(
                        value = settings.phoneSyncUrl,
                        onValueChange = { onUpdateSettings(settings.copy(phoneSyncUrl = it)) },
                        label = { Text("手机 MCP/同步地址（IPv4 或 [IPv6]）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.phoneSyncToken,
                        onValueChange = { onUpdateSettings(settings.copy(phoneSyncToken = it)) },
                        label = { Text("Bearer Token") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopPrimaryButton(
                            text = if (busy) "正在同步..." else "拉取并检测冲突",
                            icon = DesktopGlintIcons.Download,
                            enabled = !busy,
                            onClick = { triggerLanPull() }
                        )
                        DesktopGhostButton(
                            text = "合并并回写手机",
                            icon = DesktopGlintIcons.Upload,
                            enabled = !busy && remoteSnapshot != null,
                            onClick = { applyMerged(pushBackToPhone = true) }
                        )
                    }
                }
            }

            DesktopCard(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(DesktopGlintIcons.Folder, null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text("共享文件同步（网盘/U盘/备份）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    }
                    Text("兼容 v2 跨端同步快照（.glintsync.json）以及手机端旧版 JSON 备份。", fontSize = 12.sp, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopGhostButton(
                            text = "导入/对比文件",
                            icon = DesktopGlintIcons.Download,
                            onClick = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "选择要导入/对比的同步文件"
                                    fileFilter = FileNameExtensionFilter("JSON 备份与同步快照", "json")
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    val file = chooser.selectedFile
                                    scope.launch {
                                        DesktopSyncClient.importFromFile(file)
                                            .onSuccess { loadRemoteForDiff(it, file.name) }
                                            .onFailure { onNotify("读取失败：${it.message}") }
                                    }
                                }
                            }
                        )
                        DesktopGhostButton(
                            text = "导出快照",
                            icon = DesktopGlintIcons.Upload,
                            onClick = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "导出同步快照"
                                    selectedFile = File("glint-schedule.glintsync.json")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    val file = chooser.selectedFile
                                    scope.launch {
                                        DesktopSyncClient.exportToFile(file, snapshot)
                                            .onSuccess { onNotify("已导出到 ${file.absolutePath}") }
                                            .onFailure { onNotify("导出失败：${it.message}") }
                                    }
                                }
                            }
                        )
                    }
                    Text("状态：$statusText", fontSize = 11.5.sp, color = c.accent)
                }
            }
        }

        diffReport?.let { report ->
            DesktopCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("冲突与差异审查", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(report.summary, fontSize = 12.sp, color = c.textSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DesktopGhostButton(text = "放弃", icon = DesktopGlintIcons.Close, onClick = { remoteSnapshot = null; diffReport = null })
                            DesktopPrimaryButton(text = "应用到本机", icon = DesktopGlintIcons.Check, onClick = { applyMerged(pushBackToPhone = false) })
                        }
                    }

                    if (report.mergedCollisions.isNotEmpty()) {
                        DesktopCard(
                            backgroundColor = c.danger.copy(alpha = 0.08f),
                            borderColor = c.danger.copy(alpha = 0.45f),
                            cornerRadius = 12.dp
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(DesktopGlintIcons.Warning, null, tint = c.danger, modifier = Modifier.size(16.dp))
                                    Text("合并后排课时间冲突（建议处理后再回写）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.danger)
                                }
                                report.mergedCollisions.forEach { col ->
                                    Text(
                                        "• ${col.courseAName} ↔ ${col.courseBName}：${SyncWeekMask.weekdayLabel(col.dayOfWeek)} ${col.overlapSections} (${col.overlapWeeks})",
                                        fontSize = 12.sp,
                                        color = c.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (report.conflicts.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(DesktopGlintIcons.Check, null, tint = c.success, modifier = Modifier.size(16.dp))
                            Text("两端数据完全一致，无需解决冲突。", fontSize = 13.sp, color = c.success)
                        }
                    } else {
                        report.conflicts.forEach { item ->
                            val selected = choices[item.id] ?: item.defaultChoice
                            HorizontalDivider(color = c.border.copy(alpha = 0.6f))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("[${item.kind.label}]", fontSize = 11.sp, color = c.accent, fontWeight = FontWeight.SemiBold)
                                    Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                }
                                Text("本机：${item.localSummary}", fontSize = 11.5.sp, color = c.textSecondary)
                                Text("对端：${item.remoteSummary}", fontSize = 11.5.sp, color = c.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ConflictChoice.entries.forEach { ch ->
                                        DesktopPill(
                                            label = ch.label,
                                            selected = selected == ch,
                                            onClick = { choices[item.id] = ch }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
