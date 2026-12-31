package com.glintschedule.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.desktop.ai.AiReviewPolicy
import com.glintschedule.desktop.ai.DesktopAgentTools
import com.glintschedule.desktop.ai.DesktopAiClient
import com.glintschedule.desktop.ai.DesktopContextCompactor
import com.glintschedule.desktop.ai.DesktopToolCall
import com.glintschedule.desktop.ai.DesktopToolResult
import com.glintschedule.desktop.ai.DesktopToolRiskClassifier
import com.glintschedule.desktop.ai.DesktopWireMessage
import com.glintschedule.desktop.ai.ToolRiskAssessment
import com.glintschedule.desktop.ai.ToolRiskLevel
import com.glintschedule.desktop.data.DesktopChatMessage
import com.glintschedule.desktop.data.DesktopMemoryItem
import com.glintschedule.desktop.data.DesktopSessionState
import com.glintschedule.desktop.data.DesktopSettings
import com.glintschedule.sync.GlintSyncSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File

private data class PendingDesktopApproval(
    val call: DesktopToolCall,
    val assessment: ToolRiskAssessment,
    val decision: CompletableDeferred<Boolean>
)

@Composable
fun DesktopAiView(
    snapshot: GlintSyncSnapshot,
    settings: DesktopSettings,
    memories: List<DesktopMemoryItem>,
    session: DesktopSessionState,
    shortcutEvent: DesktopShortcutEvent? = null,
    prefilledPrompt: String?,
    onPrefilledConsumed: () -> Unit,
    onUpdateSettings: (DesktopSettings) -> Unit,
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onUpdateMemories: (List<DesktopMemoryItem>) -> Unit,
    onUpdateSession: (DesktopSessionState) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val wireJson = remember { Json { ignoreUnknownKeys = true; prettyPrint = true } }

    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showMemoryDrawer by remember { mutableStateOf(false) }
    var showUnrestrictedWarning by remember { mutableStateOf(false) }
    var pendingApproval by remember { mutableStateOf<PendingDesktopApproval?>(null) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var contextMenuMsgId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefilledPrompt) {
        if (!prefilledPrompt.isNullOrBlank()) {
            input = prefilledPrompt
            onPrefilledConsumed()
        }
    }

    LaunchedEffect(session.messages.size, pendingApproval) {
        if (session.messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem((session.messages.size - 1).coerceAtLeast(0)) }
        }
    }

    LaunchedEffect(shortcutEvent?.seq) {
        val ev = shortcutEvent ?: return@LaunchedEffect
        when (ev.action) {
            DesktopShortcutAction.CLEAR_CHAT -> {
                onUpdateSession(DesktopSessionState())
                historyCursor = -1
                onNotify("已清空对话 (Ctrl+K)")
            }
            DesktopShortcutAction.TOGGLE_MEMORY -> showMemoryDrawer = !showMemoryDrawer
            DesktopShortcutAction.APPROVE_PENDING -> pendingApproval?.decision?.complete(true)
            DesktopShortcutAction.ESCAPE -> pendingApproval?.decision?.complete(false)
            else -> Unit
        }
    }

    fun buildSystemPrompt(): String {
        val memText = if (memories.isEmpty()) "（暂无记忆）"
        else memories.take(20).joinToString("\n") { "- [${it.id}] (${it.tag}) ${it.content}" }
        val summaryBlock = if (session.rollingSummary.isBlank()) "" else "\n## 历史对话摘要\n${session.rollingSummary}\n"
        return """
            你是琉课（GlintSchedule）桌面端原生 AI 助手，支持工具调用、长期记忆与上下文压缩。
            你可以协助用户管理课表、检查排课冲突、管理待办与调休、读写工作区文件、搜索目录及执行本地命令。
            当前工作区目录：${settings.agentWorkspaceDir}
            当前审查策略：${settings.reviewPolicy.label}（${settings.reviewPolicy.desc}）
            ## 长期记忆
            $memText
            $summaryBlock
            请简洁、准确、用中文回复；执行工具后向用户清晰汇总结果。
        """.trimIndent()
    }

    fun toWireMessages(msgs: List<DesktopChatMessage>): List<DesktopWireMessage> = msgs.mapNotNull { m ->
        when (m.role) {
            "user" -> DesktopWireMessage(role = "user", text = m.text)
            "assistant" -> {
                val tcs = m.toolCallsJson?.let { raw ->
                    runCatching {
                        val arr = wireJson.decodeFromString<List<Map<String, String>>>(raw)
                        arr.map {
                            DesktopToolCall(
                                id = it["id"].orEmpty(),
                                name = it["name"].orEmpty(),
                                arguments = runCatching { wireJson.parseToJsonElement(it["args"].orEmpty()) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
                            )
                        }
                    }.getOrDefault(emptyList())
                }.orEmpty()
                DesktopWireMessage(role = "assistant", text = m.text, toolCalls = tcs, reasoningContent = m.reasoningContent)
            }
            "tool" -> DesktopWireMessage(role = "tool", text = m.text, toolCallId = m.toolCallId, toolName = m.toolName)
            else -> null
        }
    }

    val estimatedTokens = remember(session, memories, settings.agentWorkspaceDir) {
        DesktopContextCompactor.estimateTokens(buildSystemPrompt(), session.rollingSummary, toWireMessages(session.messages))
    }

    fun compactNow(currentSession: DesktopSessionState): DesktopSessionState {
        val wires = toWireMessages(currentSession.messages)
        val (dropped, _) = DesktopContextCompactor.splitSafe(wires, keepRecent = 6)
        if (dropped.isEmpty()) return currentSession
        val nextSummary = DesktopContextCompactor.fallbackSummary(currentSession.rollingSummary, dropped)
        val keepCount = (wires.size - dropped.size).coerceAtLeast(1)
        return DesktopSessionState(
            rollingSummary = nextSummary,
            messages = currentSession.messages.takeLast(keepCount)
        )
    }

    fun runAgentLoop(userPrompt: String) {
        if (userPrompt.isBlank() || busy) return
        if (settings.aiApiKey.isBlank()) {
            onNotify("请先在「设置」中配置 AI API Key")
            return
        }
        busy = true
        input = ""
        scope.launch {
            var curSession = session.copy(
                messages = session.messages + DesktopChatMessage(role = "user", text = userPrompt.trim())
            )
            onUpdateSession(curSession)

            val toolsEngine = DesktopAgentTools(
                getSnapshot = { snapshot },
                updateSnapshot = onUpdateSnapshot,
                getMemories = { memories },
                updateMemories = onUpdateMemories,
                getWorkspaceDir = { File(settings.agentWorkspaceDir.ifBlank { System.getProperty("user.home") }) },
                getSyncStatusSummary = { "当前电脑端：${snapshot.courses.size} 门课程、${snapshot.tasks.size} 条待办、${snapshot.daySwaps.size} 天调休" }
            )
            val toolsJson = DesktopAgentTools.buildOpenAiToolsJson()

            try {
                repeat(8) {
                    val turnRes = DesktopAiClient.sendTurn(
                        provider = settings.aiProvider,
                        baseUrl = settings.aiBaseUrl,
                        apiKey = settings.aiApiKey,
                        model = settings.aiModel,
                        systemPrompt = buildSystemPrompt(),
                        messages = toWireMessages(curSession.messages),
                        toolsJson = toolsJson
                    )
                    val turn = turnRes.getOrElse { ex ->
                        curSession = curSession.copy(
                            messages = curSession.messages + DesktopChatMessage(
                                role = "assistant",
                                text = "调用失败：${ex.message}",
                                traceOk = false
                            )
                        )
                        onUpdateSession(curSession)
                        return@launch
                    }

                    val serializedCalls = if (turn.toolCalls.isEmpty()) null else {
                        wireJson.encodeToString(turn.toolCalls.map {
                            mapOf("id" to it.id, "name" to it.name, "args" to it.arguments.toString())
                        })
                    }
                    curSession = curSession.copy(
                        messages = curSession.messages + DesktopChatMessage(
                            role = "assistant",
                            text = turn.text,
                            toolCallsJson = serializedCalls,
                            reasoningContent = turn.reasoningContent
                        )
                    )
                    onUpdateSession(curSession)

                    if (turn.toolCalls.isEmpty()) return@launch

                    var shouldCompactAfter = false
                    for (tc in turn.toolCalls) {
                        val ws = File(settings.agentWorkspaceDir.ifBlank { System.getProperty("user.home") })
                        val assessment = DesktopToolRiskClassifier.classify(tc.name, tc.arguments, settings.reviewPolicy, ws)
                        val approved = if (assessment.requiresApproval) {
                            val deferred = CompletableDeferred<Boolean>()
                            pendingApproval = PendingDesktopApproval(tc, assessment, deferred)
                            val decision = deferred.await()
                            pendingApproval = null
                            decision
                        } else true

                        val result = if (approved) {
                            toolsEngine.execute(tc.name, tc.arguments)
                        } else {
                            DesktopToolResult(false, "用户已拒绝执行", "操作被用户拒绝（${assessment.reason}）")
                        }
                        if (result.compactRequested) shouldCompactAfter = true

                        curSession = curSession.copy(
                            messages = curSession.messages + DesktopChatMessage(
                                role = "tool",
                                text = "${result.summary}\n${result.output}",
                                toolCallId = tc.id,
                                toolName = tc.name,
                                traceOk = result.ok
                            )
                        )
                        onUpdateSession(curSession)
                    }

                    if (shouldCompactAfter) {
                        curSession = compactNow(curSession)
                        onUpdateSession(curSession)
                    }
                }
            } finally {
                pendingApproval = null
                busy = false
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(DesktopGlintIcons.Sparkles, null, tint = c.accent, modifier = Modifier.size(20.dp))
                        Text("AI 助手", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        if (settings.reviewPolicy == AiReviewPolicy.NONE_UNRESTRICTED) {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(c.danger).padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(DesktopGlintIcons.Warning, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                Text("无审查模式", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }
                    Text("${settings.aiModel} · ~$estimatedTokens tokens · 记忆 ${memories.size} 条", fontSize = 11.5.sp, color = c.textSecondary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AiReviewPolicy.entries.forEach { policy ->
                        DesktopPill(
                            label = policy.label,
                            selected = settings.reviewPolicy == policy,
                            accentOverride = if (policy == AiReviewPolicy.NONE_UNRESTRICTED) c.danger else null,
                            onClick = {
                                if (policy == AiReviewPolicy.NONE_UNRESTRICTED && settings.reviewPolicy != policy) {
                                    showUnrestrictedWarning = true
                                } else {
                                    onUpdateSettings(settings.copy(reviewPolicy = policy))
                                }
                            }
                        )
                    }
                    DesktopIconButton(
                        icon = DesktopGlintIcons.Compact,
                        contentDescription = "压缩上下文",
                        onClick = {
                            onUpdateSession(compactNow(session))
                            onNotify("已压缩较早对话上下文")
                        }
                    )
                    DesktopIconButton(
                        icon = DesktopGlintIcons.Memory,
                        contentDescription = "切换记忆抽屉",
                        tint = if (showMemoryDrawer) c.accent else c.textPrimary,
                        onClick = { showMemoryDrawer = !showMemoryDrawer }
                    )
                    DesktopIconButton(
                        icon = DesktopGlintIcons.Trash,
                        contentDescription = "清空对话",
                        tint = c.textSecondary,
                        onClick = {
                            onUpdateSession(DesktopSessionState())
                            onNotify("已清空对话")
                        }
                    )
                }
            }

            DesktopCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (session.messages.isEmpty()) {
                        item {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("琉课 AI 助手", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                Text("• 管理课表 / 待办 / 放假调休与排课冲突检查", fontSize = 12.5.sp, color = c.textSecondary)
                                Text("• 读写与搜索工作区文件、调用系统打开文件/链接、执行终端命令", fontSize = 12.5.sp, color = c.textSecondary)
                                Text("• 顶部可切换审查策略；Enter 发送，Shift+Enter 换行，长按或右键消息可复制", fontSize = 12.5.sp, color = c.textSecondary)
                            }
                        }
                    }

                    if (session.rollingSummary.isNotBlank()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.subtle.copy(alpha = 0.72f))
                                    .padding(10.dp)
                            ) {
                                Text("历史摘要：\n${session.rollingSummary}", fontSize = 11.5.sp, color = c.textSecondary)
                            }
                        }
                    }

                    items(session.messages, key = { it.id }) { msg ->
                        when (msg.role) {
                            "user" -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp))
                                            .background(c.accent)
                                            .desktopContextTrigger(
                                                onClick = {},
                                                onContextMenu = { contextMenuMsgId = msg.id }
                                            )
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(msg.text, color = Color.White, fontSize = 13.5.sp)
                                    }
                                    DropdownMenu(
                                        expanded = contextMenuMsgId == msg.id,
                                        onDismissRequest = { contextMenuMsgId = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("复制内容") },
                                            leadingIcon = { Icon(DesktopGlintIcons.Copy, null, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                clipboard.setText(AnnotatedString(msg.text))
                                                contextMenuMsgId = null
                                                onNotify("已复制到剪贴板")
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("填入输入框") },
                                            leadingIcon = { Icon(DesktopGlintIcons.Edit, null, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                input = msg.text
                                                contextMenuMsgId = null
                                            }
                                        )
                                    }
                                }
                            }
                            "tool" -> Row(modifier = Modifier.fillMaxWidth()) {
                                val badgeColor = if (msg.traceOk) c.success else c.danger
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(badgeColor.copy(alpha = 0.08f))
                                        .border(0.8.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "工具 ${msg.toolName.orEmpty()} · ${if (msg.traceOk) "成功" else "拦截/失败"}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor
                                    )
                                    Text(
                                        text = msg.text.take(600),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.textSecondary
                                    )
                                }
                            }
                            else -> if (msg.text.isNotBlank()) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp))
                                                .background(c.subtle.copy(alpha = 0.78f))
                                                .desktopContextTrigger(
                                                    onClick = {},
                                                    onContextMenu = { contextMenuMsgId = msg.id }
                                                )
                                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Text(msg.text, color = c.textPrimary, fontSize = 13.5.sp)
                                        }
                                        DropdownMenu(
                                            expanded = contextMenuMsgId == msg.id,
                                            onDismissRequest = { contextMenuMsgId = null }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("复制内容") },
                                                leadingIcon = { Icon(DesktopGlintIcons.Copy, null, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(msg.text))
                                                    contextMenuMsgId = null
                                                    onNotify("已复制到剪贴板")
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("填入输入框") },
                                                leadingIcon = { Icon(DesktopGlintIcons.Edit, null, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    input = msg.text
                                                    contextMenuMsgId = null
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (busy && pendingApproval == null) {
                        item {
                            Text("正在思考与执行工具...", fontSize = 12.sp, color = c.accent, modifier = Modifier.padding(4.dp))
                        }
                    }
                }
            }

            pendingApproval?.let { req ->
                val riskColor = when (req.assessment.level) {
                    ToolRiskLevel.HIGH_RISK -> c.danger
                    ToolRiskLevel.MODERATE_OS -> c.warning
                    else -> c.accent
                }
                DesktopCard(
                    backgroundColor = riskColor.copy(alpha = 0.08f),
                    borderColor = riskColor,
                    cornerRadius = 14.dp
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(DesktopGlintIcons.Shield, null, tint = riskColor, modifier = Modifier.size(18.dp))
                            Text("[${req.assessment.level.label}]", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = riskColor)
                            Text("请求执行：${req.call.name}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        }
                        Text("原因：${req.assessment.reason}", fontSize = 12.sp, color = c.textSecondary)
                        Text(
                            text = req.call.arguments.toString().take(500),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.textPrimary,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.card).padding(8.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DesktopPrimaryButton(
                                text = "允许执行",
                                icon = DesktopGlintIcons.Check,
                                containerColor = riskColor,
                                onClick = { req.decision.complete(true) }
                            )
                            DesktopGhostButton(
                                text = "拒绝",
                                icon = DesktopGlintIcons.Close,
                                onClick = { req.decision.complete(false) }
                            )
                        }
                    }
                }
            }

            val userHistory = remember(session.messages) {
                session.messages.filter { it.role == "user" }.map { it.text }.reversed()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        if (it.isEmpty()) historyCursor = -1
                    },
                    placeholder = { Text("输入指令（Enter 发送 · Shift+Enter 换行 · ↑/↓ 回溯历史）...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                ev.key == Key.Enter && !ev.isShiftPressed -> {
                                    if (!busy && input.isNotBlank()) {
                                        historyCursor = -1
                                        runAgentLoop(input)
                                    }
                                    true
                                }
                                ev.key == Key.DirectionUp && (input.isEmpty() || historyCursor >= 0) && userHistory.isNotEmpty() -> {
                                    val next = (historyCursor + 1).coerceAtMost(userHistory.lastIndex)
                                    historyCursor = next
                                    input = userHistory[next]
                                    true
                                }
                                ev.key == Key.DirectionDown && historyCursor >= 0 -> {
                                    val next = historyCursor - 1
                                    historyCursor = next
                                    input = if (next >= 0) userHistory[next] else ""
                                    true
                                }
                                else -> false
                            }
                        }
                )
                DesktopPrimaryButton(
                    text = "发送",
                    icon = DesktopGlintIcons.Send,
                    enabled = !busy && input.isNotBlank(),
                    modifier = Modifier.height(48.dp),
                    onClick = {
                        historyCursor = -1
                        runAgentLoop(input)
                    }
                )
            }
        }

        if (showMemoryDrawer) {
            DesktopCard(modifier = Modifier.width(270.dp).fillMaxHeight()) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(DesktopGlintIcons.Memory, null, tint = c.accent, modifier = Modifier.size(17.dp))
                        Text("长期记忆 (${memories.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    HorizontalDivider(color = c.border.copy(alpha = 0.6f))
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(memories, key = { it.id }) { m ->
                            DesktopCard(cornerRadius = 10.dp, backgroundColor = c.subtle.copy(alpha = 0.68f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(9.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("[${m.tag}] ${m.content}", fontSize = 12.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
                                    DesktopIconButton(
                                        icon = DesktopGlintIcons.Trash,
                                        contentDescription = "删除记忆",
                                        tint = c.danger,
                                        modifier = Modifier.size(26.dp),
                                        onClick = { onUpdateMemories(memories.filterNot { it.id == m.id }) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnrestrictedWarning) {
        AlertDialog(
            onDismissRequest = { showUnrestrictedWarning = false },
            title = { Text("确认开启「无审查模式」？") },
            text = { Text("开启后 AI 可以跳过全部本地确认，直接读写任意路径文件或执行终端命令。请仅在你完全信任当前提示词与模型时使用。") },
            dismissButton = {
                TextButton(onClick = { showUnrestrictedWarning = false }) { Text("取消") }
            },
            confirmButton = {
                DesktopPrimaryButton(
                    text = "我已知晓风险，开启",
                    containerColor = c.danger,
                    onClick = {
                        showUnrestrictedWarning = false
                        onUpdateSettings(settings.copy(reviewPolicy = AiReviewPolicy.NONE_UNRESTRICTED))
                    }
                )
            }
        )
    }
}
