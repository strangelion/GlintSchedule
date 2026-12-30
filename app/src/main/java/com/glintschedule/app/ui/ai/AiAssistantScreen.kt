package com.glintschedule.app.ui.ai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glintschedule.app.ai.AiChatSession
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiMemoryItem
import com.glintschedule.app.ai.AiProviderType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSegmentedControl
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    vm: AiAssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val ui by vm.uiState.collectAsState()

    val provider by AiMcpPrefs.providerType.collectAsState()
    val baseUrl by AiMcpPrefs.baseUrl.collectAsState()
    val apiKey by AiMcpPrefs.apiKey.collectAsState()
    val modelId by AiMcpPrefs.modelId.collectAsState()
    val cachedModels by AiMcpPrefs.cachedModels.collectAsState()
    val confirmAllWrites by AiMcpPrefs.confirmAllWrites.collectAsState()
    val autoCompact by AiMcpPrefs.aiAutoCompact.collectAsState()
    val memoryOnDemand by AiMcpPrefs.aiMemoryOnDemand.collectAsState()
    val customInstructions by AiMcpPrefs.aiCustomInstructions.collectAsState()
    val sessions by AiMcpPrefs.aiSessions.collectAsState()
    val memories by AiMcpPrefs.aiMemories.collectAsState()

    var showConfig by remember { mutableStateOf(apiKey.isBlank()) }
    var showKeyPlain by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showSessionsDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) vm.attachImage(uri)
    }

    LaunchedEffect(ui.messages.size, ui.pendingConfirm, ui.loading) {
        if (ui.messages.isNotEmpty() || ui.pendingConfirm != null) {
            val target = (ui.messages.size + if (ui.pendingConfirm != null) 1 else 0 - 1).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    val tokenLabel = if (ui.estimatedTokens >= 1000) {
        "~${((ui.estimatedTokens / 100.0).roundToInt() / 10.0)}k tok"
    } else if (ui.estimatedTokens > 0) {
        "~${ui.estimatedTokens} tok"
    } else {
        if (apiKey.isBlank()) "未配置 Key" else "已就绪"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
            .navigationBarsPadding()
    ) {
        PureHeaderBar(
            title = "AI 课表助手",
            subtitle = "${provider.code}${modelId.ifBlank { "未选模型" }} · $tokenLabel",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showConfig = !showConfig }) {
                    Icon(
                        GlintIcons.Settings,
                        contentDescription = "API 配置",
                        tint = if (showConfig) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { showClearDialog = true }) {
                    Icon(
                        GlintIcons.Sweep,
                        contentDescription = "清除对话或记忆",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        // Compact Agent Harness toolbar: Sessions, Plan Mode, Memory, Compact
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.card)
                    .border(0.7.dp, colors.border, RoundedCornerShape(10.dp))
                    .clickable { showSessionsDialog = true }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    "会话 (${sessions.size})",
                    fontSize = 11.5.sp,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (ui.planModeOnly) colors.accentSoft else colors.card)
                    .border(0.7.dp, if (ui.planModeOnly) colors.accent else colors.border, RoundedCornerShape(10.dp))
                    .clickable { vm.togglePlanMode() }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    if (ui.planModeOnly) "规划模式·开" else "规划模式",
                    fontSize = 11.5.sp,
                    color = if (ui.planModeOnly) colors.accent else colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.card)
                    .border(0.7.dp, colors.border, RoundedCornerShape(10.dp))
                    .clickable { showMemoryDialog = true }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    "记忆 (${memories.size})",
                    fontSize = 11.5.sp,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (ui.hasSummary) colors.accentSoft else colors.card)
                    .border(0.7.dp, if (ui.hasSummary) colors.accent.copy(alpha = 0.4f) else colors.border, RoundedCornerShape(10.dp))
                    .clickable(enabled = !ui.compacting && !ui.loading && ui.messages.size >= 4) { vm.compactNow() }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    if (ui.compacting) "压缩中..." else if (ui.hasSummary) "已压缩" else "压缩",
                    fontSize = 11.5.sp,
                    color = if (ui.hasSummary) colors.accent else colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        AnimatedVisibility(visible = showConfig) {
            PureCard(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text("快捷预设", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetChip("OpenAI") {
                            AiMcpPrefs.setProviderType(context, AiProviderType.OPENAI)
                            AiMcpPrefs.setBaseUrl(context, "https://api.openai.com/v1")
                            AiMcpPrefs.setModelId(context, "gpt-4o-mini")
                        }
                        PresetChip("DeepSeek") {
                            AiMcpPrefs.setProviderType(context, AiProviderType.OPENAI)
                            AiMcpPrefs.setBaseUrl(context, "https://api.deepseek.com/v1")
                            AiMcpPrefs.setModelId(context, "deepseek-chat")
                        }
                        PresetChip("Anthropic") {
                            AiMcpPrefs.setProviderType(context, AiProviderType.ANTHROPIC)
                            AiMcpPrefs.setBaseUrl(context, "https://api.anthropic.com/v1")
                            AiMcpPrefs.setModelId(context, "claude-3-5-sonnet-latest")
                        }
                    }

                    PureSegmentedControl(
                        items = AiProviderType.entries.map { it.label },
                        selectedIndex = AiProviderType.entries.indexOf(provider),
                        onSelect = { idx ->
                            AiMcpPrefs.setProviderType(context, AiProviderType.entries[idx])
                        }
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { AiMcpPrefs.setBaseUrl(context, it) },
                        label = { Text("Base URL（支持中转站/自建）", fontSize = 12.sp) },
                        placeholder = { Text(provider.defaultBaseUrl, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = aiFieldColors(colors)
                    )

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { AiMcpPrefs.setApiKey(context, it) },
                        label = { Text("API Key（仅存本机，绝不上传或暴露给 MCP）", fontSize = 12.sp) },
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
                        colors = aiFieldColors(colors)
                    )

                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { AiMcpPrefs.setModelId(context, it) },
                        label = { Text("模型 ID", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = aiFieldColors(colors)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { vm.fetchModels() },
                            enabled = !ui.fetchingModels,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            if (ui.fetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(GlintIcons.Refresh, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("拉取模型", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = { vm.testConnection() },
                            enabled = !ui.testingConnection,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            if (ui.testingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text("测试连接", fontSize = 12.sp, color = colors.accent)
                            }
                        }
                    }

                    ui.modelFetchMessage?.let { msg ->
                        Text(msg, fontSize = 11.5.sp, color = colors.textSecondary)
                    }
                    ui.testConnectionMessage?.let { msg ->
                        Text(
                            msg,
                            fontSize = 11.5.sp,
                            color = if (ui.testConnectionOk) colors.success else colors.danger
                        )
                    }

                    if (baseUrl.contains("deepseek", ignoreCase = true) || modelId.contains("deepseek", ignoreCase = true)) {
                        Text(
                            "提示：DeepSeek 官方模型支持多轮对话、并行工具修改与推理记忆（deepseek-reasoner）；如需上传课表截图，请切换至支持视觉的模型（如 gpt-4o / gemini / claude / qwen-vl）。",
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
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
                                colors = aiFieldColors(colors)
                            )
                        }
                        val shown = cachedModels.filter {
                            modelSearch.isBlank() || it.contains(modelSearch, ignoreCase = true)
                        }.take(24)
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
                                        fontSize = 11.sp,
                                        color = if (selected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    SwitchRow(
                        title = "记忆按需读取（省 Token）",
                        subtitle = "开启时仅常驻置顶核心项与标签索引，其余由 AI 按需检索与自主合并压缩；关闭则全量注入",
                        checked = memoryOnDemand,
                        onCheckedChange = { AiMcpPrefs.setAiMemoryOnDemand(context, it) }
                    )

                    SwitchRow(
                        title = "长对话自动压缩上下文",
                        subtitle = "自动剥离旧截图 Base64，超长对话滚动生成摘要，防止 Token 暴涨",
                        checked = autoCompact,
                        onCheckedChange = { AiMcpPrefs.setAiAutoCompact(context, it) }
                    )

                    SwitchRow(
                        title = "所有修改操作均需我手动确认",
                        subtitle = "关闭时仅删除/清除异动等高风险操作弹出确认卡片",
                        checked = confirmAllWrites,
                        onCheckedChange = { AiMcpPrefs.setConfirmAllWrites(context, it) }
                    )

                    OutlinedTextField(
                        value = customInstructions,
                        onValueChange = { AiMcpPrefs.setAiCustomInstructions(context, it) },
                        label = { Text("自定义 Agent 规则（类似 AGENTS.md）", fontSize = 12.sp) },
                        placeholder = { Text("如：回答尽量简短；排课优先避开早八", fontSize = 11.5.sp) },
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = aiFieldColors(colors)
                    )
                }
            }
        }

        // Chat stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            if (ui.messages.isEmpty()) {
                item {
                    AiEmptyState(
                        onPickPrompt = { prompt ->
                            if (apiKey.isBlank()) showConfig = true
                            else vm.sendMessage(prompt)
                        },
                        onPickImage = { imagePicker.launch("image/*") }
                    )
                }
            }

            items(ui.messages, key = { it.id }) { bubble ->
                AiBubbleView(bubble = bubble)
            }

            ui.pendingConfirm?.let { pending ->
                item {
                    ConfirmToolCard(
                        pending = pending,
                        onAllow = { vm.resolvePendingConfirm(true) },
                        onDeny = { vm.resolvePendingConfirm(false) }
                    )
                }
            }

            if (ui.loading || ui.compacting || ui.loadingStatus != null) {
                item {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.card)
                            .border(0.8.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.8.dp,
                            color = colors.accent
                        )
                        Text(
                            ui.loadingStatus ?: "处理中...",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }

        // Input dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card)
                .border(0.6.dp, colors.border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ui.pendingImage?.let { img ->
                val bmp = remember(img.jpegBytes) {
                    BitmapFactory.decodeByteArray(img.jpegBytes, 0, img.jpegBytes.size)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardSubtle)
                        .padding(6.dp)
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "已选截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("已附加截图", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("${img.width}×${img.height} · ${(img.jpegBytes.size / 1024)} KB", fontSize = 11.sp, color = colors.textSecondary)
                    }
                    IconButton(onClick = { vm.clearPendingImage() }, modifier = Modifier.size(28.dp)) {
                        Icon(GlintIcons.Close, "移除图片", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Slash command quick-complete bar when typing "/"
            if (inputText.startsWith("/")) {
                val cmds = listOf(
                    "/new" to "新对话",
                    "/plan" to "规划模式",
                    "/compact" to "压缩",
                    "/memory" to "记忆",
                    "/today" to "今日课表",
                    "/css" to "样式表",
                    "/clear" to "清除"
                ).filter { it.first.startsWith(inputText.trim(), ignoreCase = true) || inputText.trim() == "/" }
                if (cmds.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        cmds.forEach { (cmd, label) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.accentSoft)
                                    .clickable {
                                        inputText = ""
                                        when (cmd) {
                                            "/memory" -> showMemoryDialog = true
                                            "/clear" -> showClearDialog = true
                                            else -> vm.handleUserInput(cmd)
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text("$cmd · $label", fontSize = 11.sp, color = colors.accent, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.cardSubtle)
                ) {
                    Icon(
                        GlintIcons.ImageFrame,
                        contentDescription = "上传截图",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("发指令、输 / 看快捷命令或传截图…", fontSize = 13.sp, color = colors.textMuted) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    colors = aiFieldColors(colors)
                )

                val isBusy = ui.loading || ui.compacting
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isBusy) colors.danger else colors.accent)
                        .clickable {
                            if (isBusy) {
                                vm.cancelActive()
                            } else {
                                val trimmed = inputText.trim()
                                when {
                                    trimmed.equals("/memory", ignoreCase = true) -> {
                                        inputText = ""; showMemoryDialog = true
                                    }
                                    trimmed.equals("/clear", ignoreCase = true) -> {
                                        inputText = ""; showClearDialog = true
                                    }
                                    trimmed.equals("/new", ignoreCase = true) ||
                                        trimmed.equals("/plan", ignoreCase = true) ||
                                        trimmed.equals("/compact", ignoreCase = true) -> {
                                        inputText = ""; vm.handleUserInput(trimmed)
                                    }
                                    apiKey.isBlank() -> showConfig = true
                                    else -> {
                                        val toSend = inputText
                                        inputText = ""
                                        vm.handleUserInput(toSend)
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isBusy) GlintIcons.Close else GlintIcons.Send,
                        contentDescription = if (isBusy) "停止" else "发送",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }

    if (showMemoryDialog) {
        MemoryManagerDialog(
            memories = memories,
            onAdd = { AiMcpPrefs.addMemory(context, it) },
            onTogglePin = { m -> AiMcpPrefs.updateMemory(context, m.id, pinned = !m.pinned) },
            onDelete = { AiMcpPrefs.deleteMemory(context, it) },
            onClearAll = { vm.clearAllMemories() },
            onDismiss = { showMemoryDialog = false }
        )
    }

    if (showSessionsDialog) {
        SessionListDialog(
            sessions = sessions,
            currentSessionId = ui.sessionId,
            onNew = { vm.newSession(); showSessionsDialog = false },
            onSelect = { id -> vm.switchSession(id); showSessionsDialog = false },
            onDelete = { id -> vm.deleteSession(id) },
            onDismiss = { showSessionsDialog = false }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("清除数据", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "请选择要清除的范围（不会影响课表课程与待办）：",
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            vm.clearChat(clearSummary = true)
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("仅清空当前对话与摘要", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = {
                            vm.clearAllSessions()
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("清空全部历史会话（${sessions.size} 个）", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = {
                            vm.clearAllMemories()
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("仅清空全部本地记忆（${memories.size} 条）", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = {
                            vm.resetAll()
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("全部重置（会话 + 记忆）", fontSize = 13.sp, color = colors.danger) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    val colors = LocalPureColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accentSoft)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.5.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MemoryManagerDialog(
    memories: List<AiMemoryItem>,
    onAdd: (String) -> Unit,
    onTogglePin: (AiMemoryItem) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPureColors.current
    var draft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("本地 AI 记忆 (${memories.size}/30)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                if (memories.isNotEmpty()) {
                    Text(
                        "清空",
                        fontSize = 12.sp,
                        color = colors.danger,
                        modifier = Modifier.clickable { onClearAll() }.padding(4.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "置顶项（最多 3 条）常驻提示词，其余默认由 AI 按需检索、自主合并压缩或删除。切勿存放密钥。",
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("例如：周三下午不排课", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        colors = aiFieldColors(colors)
                    )
                    OutlinedButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onAdd(draft)
                                draft = ""
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) { Text("添加", fontSize = 12.sp) }
                }
                if (memories.isEmpty()) {
                    Text("暂无记忆。你可以手动添加，或在聊天里说「记住我……」。", fontSize = 12.sp, color = colors.textMuted)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        memories.forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (m.pinned) colors.accentSoft else colors.cardSubtle)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(m.content, fontSize = 12.sp, color = colors.textPrimary)
                                    if (m.tags.isNotEmpty() || m.pinned) {
                                        val meta = buildList {
                                            if (m.pinned) add("置顶")
                                            m.tags.forEach { add("#$it") }
                                        }.joinToString(" · ")
                                        Text(meta, fontSize = 10.sp, color = colors.accent)
                                    }
                                }
                                Text(
                                    if (m.pinned) "取消" else "置顶",
                                    fontSize = 10.5.sp,
                                    color = colors.accent,
                                    modifier = Modifier.clickable { onTogglePin(m) }.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                Icon(
                                    GlintIcons.Close,
                                    contentDescription = "删除记忆",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp).clickable { onDelete(m.id) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成", color = colors.accent, fontWeight = FontWeight.SemiBold) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiEmptyState(
    onPickPrompt: (String) -> Unit,
    onPickImage: () -> Unit
) {
    val colors = LocalPureColors.current
    val suggestions = listOf(
        "看看今天和明天有什么课",
        "设置国庆 10月1日-7日 放假，10月10日补周三课",
        "切换为小米风格并开启流光棱镜液态玻璃",
        "记住我喜欢莫兰迪柔和配色，并把课前提醒改成提前20分钟静音"
    )
    PureCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GlintIcons.Sparkles, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                Text("支持 o/ (含 DeepSeek) 与 a/ API", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
            }
            Text(
                "支持正常多轮对话、一次性并行执行多项修改、本地记忆与长对话自动压缩；也可以直接上传课表或考试截图识别录入。",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { s ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft)
                            .clickable { onPickPrompt(s) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(s, fontSize = 11.5.sp, color = colors.accent, fontWeight = FontWeight.Medium)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardSubtle)
                        .border(0.8.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable { onPickImage() }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("上传课表/考试截图", fontSize = 11.5.sp, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun AiBubbleView(bubble: AiChatBubble) {
    val colors = LocalPureColors.current
    if (bubble.isSystemNote) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                bubble.text,
                fontSize = 11.sp,
                color = colors.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.cardSubtle)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (bubble.isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (bubble.toolChips.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bubble.toolChips.forEach { chip ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chip.ok) colors.success.copy(alpha = 0.12f) else colors.dangerSoft)
                            .border(
                                0.6.dp,
                                if (chip.ok) colors.success.copy(alpha = 0.4f) else colors.danger.copy(alpha = 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            chip.name,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (chip.ok) colors.success else colors.danger
                        )
                        Text(
                            chip.summary,
                            fontSize = 11.sp,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (bubble.text.isNotBlank() || bubble.imageBytes != null || !bubble.reasoning.isNullOrBlank()) {
            var showReasoning by remember(bubble.id) { mutableStateOf(false) }
            val bg = when {
                bubble.isUser -> colors.accent
                bubble.isError -> colors.dangerSoft
                else -> colors.card
            }
            val fg = when {
                bubble.isUser -> Color.White
                bubble.isError -> colors.danger
                else -> colors.textPrimary
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .then(
                        if (!bubble.isUser) Modifier.border(0.7.dp, if (bubble.isError) colors.danger.copy(alpha = 0.3f) else colors.border, RoundedCornerShape(16.dp))
                        else Modifier
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bubble.imageBytes?.let { bytes ->
                    val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "用户截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
                if (!bubble.reasoning.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardSubtle)
                            .clickable { showReasoning = !showReasoning }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (showReasoning) "思考过程 ▴" else "思考过程 ▾",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        if (showReasoning) {
                            Text(
                                bubble.reasoning,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                if (bubble.text.isNotBlank()) {
                    if (!bubble.isUser && !bubble.isError) {
                        GlintMarkdownText(markdown = bubble.text, textColor = fg)
                    } else {
                        Text(bubble.text, color = fg, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmToolCard(
    pending: PendingToolConfirm,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    val colors = LocalPureColors.current
    PureCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (pending.isDestructive) colors.danger.copy(alpha = 0.55f) else colors.accent.copy(alpha = 0.45f),
                    RoundedCornerShape(colors.cardRadius)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    GlintIcons.Shield,
                    null,
                    tint = if (pending.isDestructive) colors.danger else colors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    if (pending.isDestructive) "高风险操作确认" else "修改操作确认",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (pending.isDestructive) colors.danger else colors.textPrimary
                )
            }
            Text(pending.readableSummary, fontSize = 13.sp, color = colors.textPrimary, fontWeight = FontWeight.Medium)
            Text("工具：${pending.call.name}", fontSize = 11.sp, color = colors.textSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("拒绝", fontSize = 12.5.sp, color = colors.textSecondary) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pending.isDestructive) colors.danger else colors.accent)
                        .clickable { onAllow() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("允许执行", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SessionListDialog(
    sessions: List<AiChatSession>,
    currentSessionId: String,
    onNew: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPureColors.current
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("历史会话 (${sessions.size}/10)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(
                    "+ 新建",
                    fontSize = 12.5.sp,
                    color = colors.accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onNew() }.padding(4.dp)
                )
            }
        },
        text = {
            if (sessions.isEmpty()) {
                Text("暂无已保存会话，发送第一条消息后会自动保存。", fontSize = 12.sp, color = colors.textSecondary)
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sessions.forEach { s ->
                        val active = s.id == currentSessionId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) colors.accentSoft else colors.cardSubtle)
                                .clickable { onSelect(s.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    s.title,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) colors.accent else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${fmt.format(Date(s.updatedAtMs))} · ${s.bubbles.size} 条消息",
                                    fontSize = 10.5.sp,
                                    color = colors.textMuted
                                )
                            }
                            Icon(
                                GlintIcons.Close,
                                contentDescription = "删除会话",
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp).clickable { onDelete(s.id) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = colors.accent) }
        }
    )
}

@Composable
private fun aiFieldColors(colors: com.glintschedule.app.ui.theme.PureColors) =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.accent
    )
