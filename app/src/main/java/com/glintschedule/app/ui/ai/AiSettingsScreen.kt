package com.glintschedule.app.ui.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.ai.AiApiClient
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiProviderType
import com.glintschedule.app.control.DeviceScreenshotReader
import com.glintschedule.app.control.GlintAccessibilityRuntime
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureColors
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSectionTitle
import com.glintschedule.app.ui.theme.PureSegmentedControl
import kotlinx.coroutines.launch

@Composable
fun AiSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val scope = rememberCoroutineScope()

    val provider by AiMcpPrefs.providerType.collectAsState()
    val baseUrl by AiMcpPrefs.baseUrl.collectAsState()
    val apiKey by AiMcpPrefs.apiKey.collectAsState()
    val modelId by AiMcpPrefs.modelId.collectAsState()
    val cachedModels by AiMcpPrefs.cachedModels.collectAsState()
    val confirmAllWrites by AiMcpPrefs.confirmAllWrites.collectAsState()
    val autoCompact by AiMcpPrefs.aiAutoCompact.collectAsState()
    val memoryOnDemand by AiMcpPrefs.aiMemoryOnDemand.collectAsState()
    val customInstructions by AiMcpPrefs.aiCustomInstructions.collectAsState()
    val allowReadShots by AiMcpPrefs.aiAllowReadScreenshots.collectAsState()
    val allowDevControl by AiMcpPrefs.aiAllowDeviceControl.collectAsState()
    val allowScreenControl by AiMcpPrefs.aiAllowScreenControl.collectAsState()
    val a11yConnected by GlintAccessibilityRuntime.connected.collectAsState()
    val a11yStopped by GlintAccessibilityRuntime.emergencyStopped.collectAsState()

    var showKeyPlain by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var fetchingModels by remember { mutableStateOf(false) }
    var fetchMsg by remember { mutableStateOf<String?>(null) }
    var testingConn by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(true) }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AiMcpPrefs.setAiAllowReadScreenshots(context, granted)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.accent
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
    ) {
        PureHeaderBar(
            title = "AI 助手设置",
            subtitle = "${provider.code}${modelId.ifBlank { "未选模型" }} · ${if (apiKey.isBlank()) "未配置 Key" else "已配置"}",
            onBack = onBack
        )

        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("接口与模型")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("快捷预设", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetBadge("OpenAI", colors) {
                            AiMcpPrefs.setProviderType(context, AiProviderType.OPENAI)
                            AiMcpPrefs.setBaseUrl(context, "https://api.openai.com/v1")
                            AiMcpPrefs.setModelId(context, "gpt-4o-mini")
                        }
                        PresetBadge("DeepSeek", colors) {
                            AiMcpPrefs.setProviderType(context, AiProviderType.OPENAI)
                            AiMcpPrefs.setBaseUrl(context, "https://api.deepseek.com/v1")
                            AiMcpPrefs.setModelId(context, "deepseek-chat")
                        }
                        PresetBadge("Anthropic", colors) {
                            AiMcpPrefs.setProviderType(context, AiProviderType.ANTHROPIC)
                            AiMcpPrefs.setBaseUrl(context, "https://api.anthropic.com/v1")
                            AiMcpPrefs.setModelId(context, "claude-3-5-sonnet-latest")
                        }
                    }

                    PureSegmentedControl(
                        items = AiProviderType.entries.map { it.label },
                        selectedIndex = AiProviderType.entries.indexOf(provider),
                        onSelect = { idx -> AiMcpPrefs.setProviderType(context, AiProviderType.entries[idx]) }
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { AiMcpPrefs.setBaseUrl(context, it) },
                        label = { Text("Base URL（支持中转站/自建）", fontSize = 12.sp) },
                        placeholder = { Text(provider.defaultBaseUrl, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { AiMcpPrefs.setApiKey(context, it) },
                        label = { Text("API Key（仅存本机，绝不暴露给 MCP）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Text(
                                if (showKeyPlain) "隐藏" else "显示",
                                fontSize = 11.5.sp,
                                color = colors.accent,
                                modifier = Modifier
                                    .clickable { showKeyPlain = !showKeyPlain }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { AiMcpPrefs.setModelId(context, it) },
                        label = { Text("模型 ID", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!fetchingModels) {
                                    fetchingModels = true
                                    fetchMsg = null
                                    scope.launch {
                                        val res = AiApiClient.fetchModels(provider, baseUrl, apiKey)
                                        fetchingModels = false
                                        res.onSuccess { list ->
                                            AiMcpPrefs.setCachedModels(context, list)
                                            if (modelId.isBlank() && list.isNotEmpty()) {
                                                AiMcpPrefs.setModelId(context, list.first())
                                            }
                                            fetchMsg = "已获取 ${list.size} 个模型"
                                        }.onFailure { err ->
                                            fetchMsg = err.message ?: "拉取模型失败"
                                        }
                                    }
                                }
                            },
                            enabled = !fetchingModels,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            if (fetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(GlintIcons.Refresh, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("拉取模型", fontSize = 12.5.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (!testingConn) {
                                    testingConn = true
                                    testMsg = null
                                    scope.launch {
                                        val res = AiApiClient.testConnection(provider, baseUrl, apiKey, modelId)
                                        testingConn = false
                                        res.onSuccess { msg ->
                                            testOk = true
                                            testMsg = msg
                                        }.onFailure { err ->
                                            testOk = false
                                            testMsg = err.message ?: "连接失败"
                                        }
                                    }
                                }
                            },
                            enabled = !testingConn,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            if (testingConn) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text("测试连接", fontSize = 12.5.sp, color = colors.accent)
                            }
                        }
                    }

                    fetchMsg?.let { Text(it, fontSize = 11.5.sp, color = colors.textSecondary) }
                    testMsg?.let { Text(it, fontSize = 11.5.sp, color = if (testOk) colors.success else colors.danger) }

                    if (baseUrl.contains("deepseek", ignoreCase = true) || modelId.contains("deepseek", ignoreCase = true)) {
                        Text(
                            "提示：DeepSeek 官方模型支持多轮对话、并行工具修改与推理记忆（deepseek-reasoner）；如需上传或读取课表截图，请切换至支持视觉的模型（如 gpt-4o / gemini / claude / qwen-vl）。",
                            fontSize = 11.sp,
                            lineHeight = 15.5.sp,
                            color = colors.textSecondary
                        )
                    }

                    if (cachedModels.isNotEmpty()) {
                        if (cachedModels.size > 10) {
                            OutlinedTextField(
                                value = modelSearch,
                                onValueChange = { modelSearch = it },
                                placeholder = { Text("筛选模型（共 ${cachedModels.size} 个）", fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = fieldColors
                            )
                        }
                        val shown = cachedModels.filter {
                            modelSearch.isBlank() || it.contains(modelSearch, ignoreCase = true)
                        }.take(30)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            shown.forEach { m ->
                                val selected = m == modelId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.accent else colors.cardSubtle)
                                        .border(0.8.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(10.dp))
                                        .clickable { AiMcpPrefs.setModelId(context, m) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        m,
                                        fontSize = 11.5.sp,
                                        color = if (selected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PureSectionTitle("记忆、上下文与安全确认")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwitchRow(
                        title = "记忆按需读取（省 Token）",
                        subtitle = "开启时仅常驻置顶核心项与标签索引，其余由 AI 按需检索与自主合并压缩",
                        checked = memoryOnDemand,
                        onCheckedChange = { AiMcpPrefs.setAiMemoryOnDemand(context, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    SwitchRow(
                        title = "长对话自动压缩上下文",
                        subtitle = "自动剥离旧截图 Base64，超长对话滚动生成摘要，保持 KV 前缀缓存稳定",
                        checked = autoCompact,
                        onCheckedChange = { AiMcpPrefs.setAiAutoCompact(context, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    SwitchRow(
                        title = "所有修改操作均需我手动确认",
                        subtitle = "关闭时仅删除/屏幕操控等高风险操作弹出确认卡片",
                        checked = confirmAllWrites,
                        onCheckedChange = { AiMcpPrefs.setConfirmAllWrites(context, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    OutlinedTextField(
                        value = customInstructions,
                        onValueChange = { AiMcpPrefs.setAiCustomInstructions(context, it) },
                        label = { Text("自定义 Agent 规则（类似 AGENTS.md）", fontSize = 12.sp) },
                        placeholder = { Text("如：回答尽量简短；排课优先避开早八", fontSize = 11.5.sp) },
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )
                }
            }

            PureSectionTitle("手机能力与权限（默认全关）")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwitchRow(
                        title = "允许读取手机最近截屏",
                        subtitle = "仅读取 Screenshots/截屏相册，内存压缩不产生临时文件；局域网 MCP 禁止访问",
                        checked = allowReadShots,
                        onCheckedChange = { enable ->
                            if (enable && !DeviceScreenshotReader.hasPermission(context)) {
                                mediaPermLauncher.launch(DeviceScreenshotReader.requiredPermission())
                            } else {
                                AiMcpPrefs.setAiAllowReadScreenshots(context, enable)
                            }
                        }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    SwitchRow(
                        title = "允许系统级手机控制",
                        subtitle = "静音/勿扰/亮度/闹钟/打开与雹解冻应用；局域网 MCP 禁止调用",
                        checked = allowDevControl,
                        onCheckedChange = { AiMcpPrefs.setAiAllowDeviceControl(context, it) }
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    SwitchRow(
                        title = "允许无障碍屏幕操控（实验性）",
                        subtitle = "内置呼吸流光边框、点击水波纹、滑动光轨与顶部急停胶囊，及支付/银行硬黑名单",
                        checked = allowScreenControl,
                        onCheckedChange = { enable ->
                            AiMcpPrefs.setAiAllowScreenControl(context, enable)
                            if (enable && a11yStopped) GlintAccessibilityRuntime.clearEmergencyStop()
                        }
                    )

                    if (allowScreenControl) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { GlintAccessibilityRuntime.openAccessibilitySettings(context) },
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    if (a11yConnected) "无障碍已连接" else "去开启无障碍",
                                    fontSize = 12.sp,
                                    color = if (a11yConnected) colors.success else colors.accent
                                )
                            }
                            if (a11yConnected) {
                                OutlinedButton(
                                    onClick = {
                                        if (a11yStopped) GlintAccessibilityRuntime.clearEmergencyStop()
                                        else GlintAccessibilityRuntime.emergencyStop()
                                    },
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        if (a11yStopped) "恢复操控" else "紧急停止",
                                        fontSize = 12.sp,
                                        color = if (a11yStopped) colors.accent else colors.danger
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft)
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Icon(GlintIcons.Lock, null, tint = colors.accent, modifier = Modifier.size(15.dp).padding(top = 1.dp))
                            Text(
                                "所有会话与草稿本均统一存放在应用私有目录 filesDir/ai_agent/，记忆与密钥保存在 MODE_PRIVATE 偏好存储，绝不在外部存储创建临时文件。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun PresetBadge(label: String, colors: PureColors, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accentSoft)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, fontSize = 12.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
    }
}
