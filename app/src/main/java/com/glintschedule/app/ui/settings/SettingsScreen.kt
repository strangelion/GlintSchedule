package com.glintschedule.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.BuildConfig
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.McpWriteMode
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.SystemUiStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode
import com.glintschedule.app.engine.DynamicIslandAdapter
import com.glintschedule.app.mcp.McpServerRuntime
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSectionTitle
import com.glintschedule.app.util.AppUpdateChecker
import com.glintschedule.app.util.UpdateCheckResult
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    state: AppUiState,
    onOpenAppearance: () -> Unit,
    onOpenIsland: () -> Unit,
    onOpenImportBackup: () -> Unit,
    onOpenSemesterManage: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenMcpServer: () -> Unit,
    onOpenPermissionDoctor: () -> Unit,
    onOpenGuide: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val scope = rememberCoroutineScope()

    val themeMode by ThemePrefs.mode.collectAsState()
    val systemStyle by ThemePrefs.systemStyle.collectAsState()
    val windowEffect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val autoHideDock by ThemePrefs.autoHideDock.collectAsState()
    val wallpaperPath by ThemePrefs.wallpaperPath.collectAsState()
    val islandMode by ThemePrefs.islandMode.collectAsState()
    val aiProvider by AiMcpPrefs.providerType.collectAsState()
    val aiModel by AiMcpPrefs.modelId.collectAsState()
    val aiKey by AiMcpPrefs.apiKey.collectAsState()
    val mcpRuntime by McpServerRuntime.state.collectAsState()
    val mcpWriteMode by AiMcpPrefs.mcpWriteMode.collectAsState()
    val mcpIpv6 by AiMcpPrefs.mcpEnableIpv6.collectAsState()

    val aiSummary = if (aiKey.isBlank()) "支持 o/ 与 a/ API · 截图识图 · 全控课程与设置"
    else "${aiProvider.code}$aiModel · 已就绪"
    val mcpSummary = if (mcpRuntime.running) {
        "运行中 (:${mcpRuntime.port}) · ${if (mcpIpv6) "IPv4+IPv6" else "IPv4"} · ${mcpWriteMode.label}"
    } else {
        "已停止 · IPv4+IPv6 · 本机同意与设备指纹"
    }

    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    val appearanceSummary = buildList {
        if (systemStyle != SystemUiStyle.GLINT) add(systemStyle.label)
        add(themeMode.label)
        if (windowEffect == WindowEffectMode.LIQUID_GLASS) add("液态玻璃·${glassStyle.label}")
        else if (windowEffect != WindowEffectMode.NONE) add(windowEffect.label)
        if (wallpaperPath != null) add("已设壁纸")
        if (autoHideDock) add("底栏自动隐藏")
    }.joinToString(" · ")

    val islandSummary = "${DynamicIslandAdapter.detectBrand().label} · ${islandMode.label}"

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "未找到可打开链接的应用", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(
            title = "设置",
            subtitle = "${WeekMaskUtils.formatSemesterStatus(state.semesterConfig.startDateEpochDay, state.semesterConfig.totalWeeks)} · 共 ${state.courses.size} 门课"
        )

        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("外观与提醒")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Palette,
                    title = "外观与课表视效",
                    subtitle = appearanceSummary,
                    onClick = onOpenAppearance
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Bell,
                    title = "灵动岛与通知提醒",
                    subtitle = islandSummary,
                    onClick = onOpenIsland
                )
            }

            PureSectionTitle("课表与学期")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Import,
                    title = "课表导入与备份",
                    subtitle = "教务导入 · AI 截图转课表 · WakeUp · 日历",
                    onClick = onOpenImportBackup
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Calendar,
                    title = "学期与排课管理",
                    subtitle = "开学日期 · 作息时间 · 调课调休 · 批量与清空",
                    onClick = onOpenSemesterManage
                )
            }

            PureSectionTitle("AI 与局域网 MCP")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Sparkles,
                    title = "AI 课表助手",
                    subtitle = aiSummary,
                    onClick = onOpenAiAssistant
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Server,
                    title = "局域网 MCP 服务",
                    subtitle = mcpSummary,
                    onClick = onOpenMcpServer
                )
            }

            PureSectionTitle("系统与更新")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Shield,
                    title = "权限与防杀后台体检",
                    subtitle = "通知 · 精准闹钟 · 勿扰 · 多冻结工具 · 自启动",
                    onClick = onOpenPermissionDoctor
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Sparkles,
                    title = "主页操作指引",
                    subtitle = "重新查看周次切换、导入调休与格子操作说明",
                    onClick = {
                        ThemePrefs.setHasSeenHomeGuide(context, false)
                        onOpenGuide()
                    }
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Update,
                    title = if (checkingUpdate) "正在检查更新..." else "检查更新",
                    subtitle = "当前版本 v${BuildConfig.VERSION_NAME}",
                    onClick = {
                        if (!checkingUpdate) {
                            checkingUpdate = true
                            scope.launch {
                                val res = AppUpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
                                checkingUpdate = false
                                updateResult = res
                            }
                        }
                    }
                )
            }

            Text(
                text = "琉课 v${BuildConfig.VERSION_NAME} · GNU AGPL-3.0 开源",
                fontSize = 11.sp,
                color = colors.textMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
        }
    }

    updateResult?.let { result ->
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> {
                AlertDialog(
                    onDismissRequest = { updateResult = null },
                    containerColor = colors.card,
                    shape = RoundedCornerShape(24.dp),
                    titleContentColor = colors.textPrimary,
                    textContentColor = colors.textSecondary,
                    title = { Text("发现新版本 ${result.latestVersion}", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = result.releaseTitle,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = result.releaseNotes.take(900),
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = colors.textSecondary
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            val url = result.releasePageUrl
                            updateResult = null
                            openUrl(url)
                        }) { Text("查看发布页", color = colors.textSecondary) }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val url = result.downloadUrl
                            updateResult = null
                            openUrl(url)
                        }) { Text("下载 APK", fontWeight = FontWeight.SemiBold) }
                    }
                )
            }
            is UpdateCheckResult.UpToDate -> {
                AlertDialog(
                    onDismissRequest = { updateResult = null },
                    title = { Text("已是最新版本") },
                    text = { Text("当前琉课 v${result.currentVersion} 已是最新发布版本。") },
                    confirmButton = { TextButton(onClick = { updateResult = null }) { Text("知道了") } }
                )
            }
            is UpdateCheckResult.NoReleaseYet -> {
                AlertDialog(
                    onDismissRequest = { updateResult = null },
                    title = { Text("暂无已发布版本") },
                    text = { Text("远程仓库目前还没有发布正式 Release，发布后即可在此一键检测更新。") },
                    dismissButton = { TextButton(onClick = { updateResult = null }) { Text("关闭") } },
                    confirmButton = {
                        TextButton(onClick = {
                            val url = result.repoUrl
                            updateResult = null
                            openUrl(url)
                        }) { Text("打开发布页") }
                    }
                )
            }
            is UpdateCheckResult.Error -> {
                AlertDialog(
                    onDismissRequest = { updateResult = null },
                    title = { Text("检查更新失败") },
                    text = { Text(result.message) },
                    confirmButton = { TextButton(onClick = { updateResult = null }) { Text("确定") } }
                )
            }
        }
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        thickness = 0.7.dp,
        color = LocalPureColors.current.border,
        modifier = Modifier.padding(start = 52.dp)
    )
}

@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = colors.textSecondary)
        }
        Icon(GlintIcons.ChevronRight, null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
    }
}
