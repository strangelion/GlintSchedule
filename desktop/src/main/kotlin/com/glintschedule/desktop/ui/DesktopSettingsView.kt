package com.glintschedule.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.ai.AiReviewPolicy
import com.glintschedule.desktop.ai.DesktopAiClient
import com.glintschedule.desktop.data.DesktopAiProvider
import com.glintschedule.desktop.data.DesktopDataStore
import com.glintschedule.desktop.data.DesktopGlassStyle
import com.glintschedule.desktop.data.DesktopSettings
import com.glintschedule.desktop.data.DesktopWindowEffect
import com.glintschedule.sync.GlintSyncSnapshot
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.time.LocalDate
import javax.swing.JFileChooser

@Composable
fun DesktopSettingsView(
    snapshot: GlintSyncSnapshot,
    settings: DesktopSettings,
    dataStore: DesktopDataStore,
    onUpdateSettings: (DesktopSettings) -> Unit,
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val scope = rememberCoroutineScope()

    var semName by remember(snapshot.semester.semesterName) { mutableStateOf(snapshot.semester.semesterName) }
    var semStart by remember(snapshot.semester.startDateEpochDay) {
        mutableStateOf(LocalDate.ofEpochDay(snapshot.semester.startDateEpochDay).toString())
    }
    var semWeeks by remember(snapshot.semester.totalWeeks) { mutableStateOf(snapshot.semester.totalWeeks.toString()) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchingModels by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("设置", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)

        // Appearance, Glass Effects & Semester
        DesktopCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("外观、液态玻璃与学期", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("深色外观", fontSize = 13.5.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.darkTheme,
                        onCheckedChange = { onUpdateSettings(settings.copy(darkTheme = it)) }
                    )
                }
                Text("窗口效果", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = c.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopWindowEffect.entries.forEach { eff ->
                        DesktopPill(
                            label = eff.label,
                            selected = settings.windowEffect == eff,
                            onClick = { onUpdateSettings(settings.copy(windowEffect = eff)) }
                        )
                    }
                }
                if (settings.windowEffect == DesktopWindowEffect.LIQUID_GLASS) {
                    Text("液态玻璃风格", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopGlassStyle.entries.forEach { st ->
                            DesktopPill(
                                label = st.label,
                                selected = settings.glassStyle == st,
                                onClick = { onUpdateSettings(settings.copy(glassStyle = st)) }
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("课表显示周末", fontSize = 13.5.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = snapshot.semester.showWeekends,
                        onCheckedChange = {
                            onUpdateSnapshot(snapshot.copy(semester = snapshot.semester.copy(showWeekends = it)))
                        }
                    )
                }
                HorizontalDivider(color = c.border.copy(alpha = 0.6f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = semName,
                        onValueChange = { semName = it },
                        label = { Text("学期名称") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = semStart,
                        onValueChange = { semStart = it },
                        label = { Text("开学日期 (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = semWeeks,
                        onValueChange = { semWeeks = it.filter(Char::isDigit).take(2) },
                        label = { Text("总周数") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.6f)
                    )
                }
                DesktopPrimaryButton(
                    text = "保存学期配置",
                    icon = DesktopGlintIcons.Check,
                    onClick = {
                        val startEpoch = runCatching { LocalDate.parse(semStart.trim()).toEpochDay() }.getOrElse {
                            onNotify("开学日期格式应为 YYYY-MM-DD")
                            return@DesktopPrimaryButton
                        }
                        onUpdateSnapshot(
                            snapshot.copy(
                                semester = snapshot.semester.copy(
                                    semesterName = semName.ifBlank { "默认学期" },
                                    startDateEpochDay = startEpoch,
                                    totalWeeks = (semWeeks.toIntOrNull() ?: 20).coerceIn(1, 40)
                                ),
                                exportedAtMillis = System.currentTimeMillis()
                            )
                        )
                        onNotify("已保存学期配置")
                    }
                )
            }
        }

        // AI API & Harness Settings
        DesktopCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("AI 接口与工具审查", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopAiProvider.entries.forEach { p ->
                        DesktopPill(
                            label = p.label,
                            selected = settings.aiProvider == p,
                            onClick = {
                                onUpdateSettings(settings.copy(aiProvider = p, aiBaseUrl = p.defaultBaseUrl))
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = settings.aiBaseUrl,
                    onValueChange = { onUpdateSettings(settings.copy(aiBaseUrl = it)) },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = settings.aiApiKey,
                    onValueChange = { onUpdateSettings(settings.copy(aiApiKey = it)) },
                    label = { Text("API Key（仅保存在本地私有目录）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = settings.aiModel,
                        onValueChange = { onUpdateSettings(settings.copy(aiModel = it)) },
                        label = { Text("模型名称") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    DesktopGhostButton(
                        text = if (fetchingModels) "获取中..." else "拉取模型",
                        icon = DesktopGlintIcons.Refresh,
                        enabled = !fetchingModels && settings.aiApiKey.isNotBlank(),
                        onClick = {
                            fetchingModels = true
                            scope.launch {
                                val res = DesktopAiClient.fetchModels(settings.aiProvider, settings.aiBaseUrl, settings.aiApiKey)
                                fetchingModels = false
                                res.onSuccess { list ->
                                    fetchedModels = list
                                    onNotify("已获取 ${list.size} 个模型")
                                }.onFailure { onNotify("获取模型失败：${it.message}") }
                            }
                        }
                    )
                }
                if (fetchedModels.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        fetchedModels.take(6).forEach { m ->
                            DesktopPill(
                                label = m,
                                selected = settings.aiModel == m,
                                onClick = { onUpdateSettings(settings.copy(aiModel = m)) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = settings.agentWorkspaceDir,
                        onValueChange = { onUpdateSettings(settings.copy(agentWorkspaceDir = it)) },
                        label = { Text("AI 文件与命令工作区目录") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    DesktopGhostButton(
                        text = "选择目录",
                        icon = DesktopGlintIcons.Folder,
                        onClick = {
                            val chooser = JFileChooser().apply {
                                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                            }
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                onUpdateSettings(settings.copy(agentWorkspaceDir = chooser.selectedFile.absolutePath))
                            }
                        }
                    )
                }
                Text("默认审查策略", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = c.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiReviewPolicy.entries.forEach { policy ->
                        DesktopPill(
                            label = policy.label,
                            selected = settings.reviewPolicy == policy,
                            accentOverride = if (policy == AiReviewPolicy.NONE_UNRESTRICTED) c.danger else null,
                            onClick = { onUpdateSettings(settings.copy(reviewPolicy = policy)) }
                        )
                    }
                }
            }
        }

        // Data Dir & License
        DesktopCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("本地私有数据与开源许可", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    Text("数据目录：${dataStore.baseDir.absolutePath} · GNU AGPL-3.0", fontSize = 11.5.sp, color = c.textSecondary)
                }
                DesktopGhostButton(
                    text = "打开数据目录",
                    icon = DesktopGlintIcons.Folder,
                    onClick = {
                        runCatching {
                            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dataStore.baseDir)
                        }.onFailure { onNotify("无法打开目录：${it.message}") }
                    }
                )
            }
        }
    }
}
