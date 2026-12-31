package com.glintschedule.app.ui.ai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glintschedule.app.ai.AiChatSession
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiMemoryItem
import com.glintschedule.app.control.GlintAccessibilityRuntime
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AiAssistantScreen(
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    vm: AiAssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val ui by vm.uiState.collectAsState()

    val provider by AiMcpPrefs.providerType.collectAsState()
    val apiKey by AiMcpPrefs.apiKey.collectAsState()
    val modelId by AiMcpPrefs.modelId.collectAsState()
    val allowScreenControl by AiMcpPrefs.aiAllowScreenControl.collectAsState()
    val a11yConnected by GlintAccessibilityRuntime.connected.collectAsState()
    val a11yStopped by GlintAccessibilityRuntime.emergencyStopped.collectAsState()
    val sessions by AiMcpPrefs.aiSessions.collectAsState()
    val memories by AiMcpPrefs.aiMemories.collectAsState()

    var showMemoryDialog by remember { mutableStateOf(false) }
    var showSessionsDialog by remember { mutableStateOf(false) }
    var showScratchpadDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var rewindCandidateId by remember { mutableStateOf<Long?>(null) }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) vm.attachImage(uri)
    }

    LaunchedEffect(Unit) {
        com.glintschedule.app.ui.ai.AiPhotoHandoff.consume()?.let { (path, prompt) ->
            if (!path.isNullOrBlank()) {
                vm.attachLocalPhotoFile(path)
            }
            if (prompt.isNotBlank() && inputText.isBlank()) {
                inputText = prompt
            }
        }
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
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        GlintIcons.Settings,
                        contentDescription = "AI 设置",
                        tint = if (apiKey.isBlank()) colors.accent else colors.textSecondary,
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

        // Compact Agent Harness toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarChip("会话 (${sessions.size})", false) { showSessionsDialog = true }
            ToolbarChip(if (ui.planModeOnly) "规划模式·开" else "规划模式", ui.planModeOnly) { vm.togglePlanMode() }
            ToolbarChip("记忆 (${memories.size})", false) { showMemoryDialog = true }
            ToolbarChip(
                text = if (ui.compacting) "压缩中..." else if (ui.hasSummary) "已压缩" else "压缩",
                active = ui.hasSummary,
                enabled = !ui.compacting && !ui.loading && ui.messages.size >= 4
            ) { vm.compactNow() }
            ToolbarChip(if (ui.scratchpad.isNotBlank()) "草稿本•" else "草稿本", ui.scratchpad.isNotBlank()) {
                showScratchpadDialog = true
            }
            if (a11yConnected && allowScreenControl && !a11yStopped) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.dangerSoft)
                        .border(0.7.dp, colors.danger.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable { GlintAccessibilityRuntime.emergencyStop() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("急停", fontSize = 11.5.sp, color = colors.danger, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (apiKey.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft)
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "尚未配置 API Key（支持 OpenAI / DeepSeek / Anthropic）",
                    fontSize = 12.sp,
                    color = colors.accent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text("去设置 ›", fontSize = 12.sp, color = colors.accent, fontWeight = FontWeight.Bold)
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
                            if (apiKey.isBlank()) onOpenSettings()
                            else vm.sendMessage(prompt)
                        },
                        onPickImage = { imagePicker.launch("image/*") }
                    )
                }
            }

            items(ui.messages, key = { it.id }) { bubble ->
                AiBubbleView(
                    bubble = bubble,
                    onRewind = if (bubble.isUser && !ui.loading && !ui.compacting) {
                        { rewindCandidateId = bubble.id }
                    } else null
                )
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

            if (inputText.startsWith("/")) {
                val cmds = listOf(
                    "/new" to "新对话",
                    "/plan" to "规划模式",
                    "/compact" to "压缩(可加重点)",
                    "/rewind" to "回溯上轮",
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
                    placeholder = { Text("发指令、输 / 看命令或传截图…", fontSize = 13.sp, color = colors.textMuted) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent
                    )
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
                                        trimmed.equals("/rewind", ignoreCase = true) ||
                                        trimmed.equals("/compact", ignoreCase = true) ||
                                        trimmed.startsWith("/compact ", ignoreCase = true) -> {
                                        inputText = ""; vm.handleUserInput(trimmed)
                                    }
                                    apiKey.isBlank() -> onOpenSettings()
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

    if (showScratchpadDialog) {
        var spDraft by remember(ui.scratchpad) { mutableStateOf(ui.scratchpad) }
        AlertDialog(
            onDismissRequest = { showScratchpadDialog = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("工作草稿本 (SCRATCHPAD)", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "类似 Pi 的外部草稿本，跨长对话压缩无损保留，仅存于应用私有目录。",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                    OutlinedTextField(
                        value = spDraft,
                        onValueChange = { spDraft = it.take(1200) },
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text("为空，AI 可在多步任务中自动写入", fontSize = 12.sp) }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.updateScratchpadManual(""); showScratchpadDialog = false }) {
                    Text("清空", color = colors.danger)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.updateScratchpadManual(spDraft); showScratchpadDialog = false }) {
                    Text("保存", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    rewindCandidateId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { rewindCandidateId = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("回溯到此检查点？", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Text(
                    "将回退该条消息及之后的对话上下文（不会撤销已写入课表的修改），方便重新换方向提问。",
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            },
            dismissButton = {
                TextButton(onClick = { rewindCandidateId = null }) { Text("取消", color = colors.textSecondary) }
            },
            confirmButton = {
                TextButton(onClick = { vm.rewindToUserBubble(targetId); rewindCandidateId = null }) {
                    Text("确认回溯", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            }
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
                    Text("请选择要清除的范围（不影响课程与待办）：", fontSize = 12.5.sp, color = colors.textSecondary)
                    OutlinedButton(
                        onClick = { vm.clearChat(clearSummary = true); showClearDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("仅清空当前对话与摘要", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = { vm.clearAllSessions(); showClearDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("清空全部历史会话（${sessions.size} 个）", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = { vm.clearAllMemories(); showClearDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("仅清空全部本地记忆（${memories.size} 条）", fontSize = 13.sp, color = colors.textPrimary) }
                    OutlinedButton(
                        onClick = { vm.resetAll(); showClearDialog = false },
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
private fun ToolbarChip(
    text: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colors.accentSoft else colors.card)
            .border(0.7.dp, if (active) colors.accent.copy(alpha = 0.6f) else colors.border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            fontSize = 11.5.sp,
            color = when {
                !enabled -> colors.textMuted
                active -> colors.accent
                else -> colors.textPrimary
            },
            fontWeight = FontWeight.Medium
        )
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
                    "置顶项（≤3 条）常驻提示词，其余默认由 AI 按需检索、自主合并压缩或删除。切勿存放密钥。",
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
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { if (draft.isNotBlank()) { onAdd(draft); draft = "" } },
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
        "帮我美化一下类 CSS 样式表并同步配色"
    )
    PureCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GlintIcons.Sparkles, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                Text("琉课 AI 智能管家", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
            }
            Text(
                "支持多轮对话、Markdown 表格/代码块、并行批量修改、类 CSS 换肤、规划模式与按需记忆；点击右上角齿轮进入独立设置页。",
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
private fun AiBubbleView(
    bubble: AiChatBubble,
    onRewind: (() -> Unit)? = null
) {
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
            if (bubble.isUser && onRewind != null) {
                Text(
                    "回溯",
                    fontSize = 10.sp,
                    color = colors.textMuted,
                    modifier = Modifier.clickable { onRewind() }.padding(horizontal = 6.dp, vertical = 1.dp)
                )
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
