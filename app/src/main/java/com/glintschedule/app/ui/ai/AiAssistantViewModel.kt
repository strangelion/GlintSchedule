package com.glintschedule.app.ui.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.ai.AiApiClient
import com.glintschedule.app.ai.AiChatSession
import com.glintschedule.app.ai.AiContextCompactor
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiProviderType
import com.glintschedule.app.ai.AiRole
import com.glintschedule.app.ai.AiToolCall
import com.glintschedule.app.ai.AiWireMessage
import com.glintschedule.app.ai.EncodedImageAttachment
import com.glintschedule.app.ai.GlintToolSchemas
import com.glintschedule.app.ai.ImageAttachmentEncoder
import com.glintschedule.app.ai.StoredAiBubble
import com.glintschedule.app.ai.StoredToolChip
import com.glintschedule.app.ai.StoredWireMessage
import com.glintschedule.app.ai.ToolCaller
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class AiToolChip(
    val name: String,
    val summary: String,
    val ok: Boolean
)

data class PendingToolConfirm(
    val call: AiToolCall,
    val readableSummary: String,
    val isDestructive: Boolean
)

data class AiChatBubble(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val reasoning: String? = null,
    val imageBytes: ByteArray? = null,
    val toolChips: List<AiToolChip> = emptyList(),
    val isError: Boolean = false,
    val isSystemNote: Boolean = false
)

data class AiAssistantUiState(
    val sessionId: String = "",
    val sessionTitle: String = "新对话",
    val messages: List<AiChatBubble> = emptyList(),
    val pendingImage: EncodedImageAttachment? = null,
    val loading: Boolean = false,
    val loadingStatus: String? = null,
    val fetchingModels: Boolean = false,
    val modelFetchMessage: String? = null,
    val testingConnection: Boolean = false,
    val testConnectionMessage: String? = null,
    val testConnectionOk: Boolean = true,
    val compacting: Boolean = false,
    val hasSummary: Boolean = false,
    val planModeOnly: Boolean = false,
    val estimatedTokens: Int = 0,
    val pendingConfirm: PendingToolConfirm? = null
)

class AiAssistantViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val MAX_TOOL_TURNS = 6
        private val wireJson = Json { ignoreUnknownKeys = true }
    }

    private val app = application as GlintScheduleApp
    private val toolEngine = app.container.toolEngine
    private val nextId = AtomicLong(1L)

    private var currentSessionId: String = newSessionId()
    private var currentSessionTitle: String = "新对话"
    private var wireHistory = mutableListOf<AiWireMessage>()
    private var rollingSummary: String = ""
    private var pendingCallsQueue: List<AiToolCall> = emptyList()
    private var remainingTurns: Int = 0
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow(AiAssistantUiState(sessionId = currentSessionId))
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    init {
        val latest = AiMcpPrefs.aiSessions.value.firstOrNull()
        if (latest != null) {
            restoreSession(latest)
        }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadingStatus = "正在压缩截图...")
            val res = ImageAttachmentEncoder.encodeFromUri(app, uri)
            res.onSuccess { encoded ->
                _uiState.value = _uiState.value.copy(pendingImage = encoded, loadingStatus = null)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(loadingStatus = null)
                appendErrorBubble(err.message ?: "读取截图失败")
            }
        }
    }

    fun clearPendingImage() {
        _uiState.value = _uiState.value.copy(pendingImage = null)
    }

    fun togglePlanMode() {
        val next = !_uiState.value.planModeOnly
        _uiState.value = _uiState.value.copy(planModeOnly = next)
        appendSystemNote(
            if (next) "已进入「规划模式 (Plan)」：AI 仅可查询与制定方案，不会修改课表或设置"
            else "已切回「执行模式」：AI 可按权限调用全部工具"
        )
    }

    fun fetchModels() {
        val provider = AiMcpPrefs.providerType.value
        val baseUrl = AiMcpPrefs.baseUrl.value
        val apiKey = AiMcpPrefs.apiKey.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(fetchingModels = true, modelFetchMessage = null)
            val result = AiApiClient.fetchModels(provider, baseUrl, apiKey)
            result.onSuccess { models ->
                AiMcpPrefs.setCachedModels(app, models)
                if (AiMcpPrefs.modelId.value.isBlank() && models.isNotEmpty()) {
                    AiMcpPrefs.setModelId(app, models.first())
                }
                _uiState.value = _uiState.value.copy(
                    fetchingModels = false,
                    modelFetchMessage = "已获取 ${models.size} 个模型"
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    fetchingModels = false,
                    modelFetchMessage = err.message ?: "获取模型失败"
                )
            }
        }
    }

    fun testConnection() {
        val provider = AiMcpPrefs.providerType.value
        val baseUrl = AiMcpPrefs.baseUrl.value
        val apiKey = AiMcpPrefs.apiKey.value
        val model = AiMcpPrefs.modelId.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(testingConnection = true, testConnectionMessage = null)
            val result = AiApiClient.testConnection(provider, baseUrl, apiKey, model)
            result.onSuccess { msg ->
                _uiState.value = _uiState.value.copy(
                    testingConnection = false,
                    testConnectionMessage = msg,
                    testConnectionOk = true
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    testingConnection = false,
                    testConnectionMessage = err.message ?: "连接失败",
                    testConnectionOk = false
                )
            }
        }
    }

    /** Handles Pi-style slash commands before falling back to normal sendMessage. */
    fun handleUserInput(rawText: String) {
        val trimmed = rawText.trim()
        when {
            trimmed.equals("/new", ignoreCase = true) -> {
                newSession()
                return
            }
            trimmed.equals("/compact", ignoreCase = true) -> {
                compactNow()
                return
            }
            trimmed.equals("/plan", ignoreCase = true) -> {
                togglePlanMode()
                return
            }
            trimmed.equals("/today", ignoreCase = true) -> {
                sendMessage("帮我查询今天和明天的课程安排与未完成待办，用表格清晰展示。")
                return
            }
            trimmed.equals("/css", ignoreCase = true) -> {
                sendMessage("读取我当前的类 CSS 样式表（get_app_settings），帮我看看当前参数并给出 2 套美观改进方案。")
                return
            }
            else -> sendMessage(rawText)
        }
    }

    fun sendMessage(rawText: String) {
        if (_uiState.value.loading || _uiState.value.compacting || _uiState.value.pendingConfirm != null) return
        val text = rawText.trim()
        val img = _uiState.value.pendingImage
        if (text.isEmpty() && img == null) return

        val displayText = text.ifEmpty { "请识别这张截图中的课程/考试/调休信息并帮我处理。" }
        if (currentSessionTitle == "新对话" && _uiState.value.messages.none { it.isUser }) {
            currentSessionTitle = displayText.replace('\n', ' ').take(20)
        }

        _uiState.value = _uiState.value.copy(
            sessionTitle = currentSessionTitle,
            messages = _uiState.value.messages + AiChatBubble(
                id = nextId.getAndIncrement(),
                isUser = true,
                text = displayText,
                imageBytes = img?.jpegBytes
            ),
            pendingImage = null
        )

        wireHistory.add(
            AiWireMessage(
                role = AiRole.USER,
                text = displayText,
                imageBase64Jpeg = img?.base64Jpeg
            )
        )
        wireHistory = AiContextCompactor.stripOldImages(wireHistory, keepLatestImages = 1).toMutableList()
        refreshTokenEstimate()
        persistCurrentSession()

        remainingTurns = MAX_TOOL_TURNS
        pendingCallsQueue = emptyList()
        runAssistantTurn()
    }

    fun compactNow() {
        if (_uiState.value.loading || _uiState.value.compacting || wireHistory.size < 4) return
        activeJob = viewModelScope.launch {
            val compacted = performCompaction(manual = true)
            if (compacted) {
                appendSystemNote("已压缩历史对话，保留近期关键上下文与摘要（约 ${_uiState.value.estimatedTokens} tok）")
                persistCurrentSession()
            } else {
                appendSystemNote("当前对话较短，无需压缩")
            }
        }
    }

    fun newSession() {
        cancelActive()
        if (_uiState.value.messages.isNotEmpty()) persistCurrentSession()
        currentSessionId = newSessionId()
        currentSessionTitle = "新对话"
        wireHistory.clear()
        rollingSummary = ""
        _uiState.value = AiAssistantUiState(
            sessionId = currentSessionId,
            sessionTitle = currentSessionTitle,
            planModeOnly = _uiState.value.planModeOnly
        )
        refreshTokenEstimate()
    }

    fun switchSession(sessionId: String) {
        if (sessionId == currentSessionId) return
        cancelActive()
        if (_uiState.value.messages.isNotEmpty()) persistCurrentSession()
        val target = AiMcpPrefs.aiSessions.value.firstOrNull { it.id == sessionId } ?: return
        restoreSession(target)
    }

    fun deleteSession(sessionId: String) {
        AiMcpPrefs.deleteSession(app, sessionId)
        if (sessionId == currentSessionId) {
            val fallback = AiMcpPrefs.aiSessions.value.firstOrNull()
            if (fallback != null) restoreSession(fallback) else newSession()
        }
    }

    fun clearAllSessions() {
        AiMcpPrefs.clearAllSessions(app)
        currentSessionId = newSessionId()
        currentSessionTitle = "新对话"
        wireHistory.clear()
        rollingSummary = ""
        _uiState.value = AiAssistantUiState(
            sessionId = currentSessionId,
            sessionTitle = currentSessionTitle,
            planModeOnly = _uiState.value.planModeOnly
        )
        refreshTokenEstimate()
    }

    fun resolvePendingConfirm(allow: Boolean) {
        val pending = _uiState.value.pendingConfirm ?: return
        _uiState.value = _uiState.value.copy(pendingConfirm = null)
        activeJob = viewModelScope.launch {
            if (allow) {
                executeSingleToolCall(pending.call)
            } else {
                val deniedText = buildJsonObject {
                    put("ok", false)
                    put("summary", "用户拒绝执行此操作")
                }.toString()
                wireHistory.add(
                    AiWireMessage(
                        role = AiRole.TOOL,
                        text = deniedText,
                        toolCallId = pending.call.id,
                        toolName = pending.call.name
                    )
                )
                appendToolChipsBubble(
                    listOf(AiToolChip(pending.call.name, "已拒绝：${pending.readableSummary}", ok = false))
                )
            }
            drainPendingToolCalls()
        }
    }

    fun cancelActive() {
        activeJob?.cancel()
        activeJob = null
        pendingCallsQueue = emptyList()
        _uiState.value = _uiState.value.copy(
            loading = false,
            compacting = false,
            loadingStatus = null,
            pendingConfirm = null
        )
    }

    fun clearChat(clearSummary: Boolean = true) {
        cancelActive()
        wireHistory.clear()
        if (clearSummary) rollingSummary = ""
        currentSessionTitle = "新对话"
        _uiState.value = _uiState.value.copy(
            sessionTitle = currentSessionTitle,
            messages = emptyList(),
            pendingImage = null,
            hasSummary = rollingSummary.isNotBlank(),
            pendingConfirm = null
        )
        AiMcpPrefs.deleteSession(app, currentSessionId)
        refreshTokenEstimate()
    }

    fun clearAllMemories() {
        AiMcpPrefs.clearAllMemories(app)
        refreshTokenEstimate()
    }

    fun resetAll() {
        clearAllSessions()
        AiMcpPrefs.clearAllMemories(app)
        refreshTokenEstimate()
    }

    private fun runAssistantTurn() {
        activeJob = viewModelScope.launch {
            val curTokens = AiContextCompactor.estimateTokens(buildSystemPrompt(), rollingSummary, wireHistory)
            if (AiContextCompactor.shouldAutoCompact(AiMcpPrefs.aiAutoCompact.value, wireHistory.size, curTokens)) {
                val didCompact = performCompaction(manual = false)
                if (didCompact) {
                    appendSystemNote("长对话已自动压缩为摘要，节省 Token 与流量")
                }
            }

            val provider = AiMcpPrefs.providerType.value
            val baseUrl = AiMcpPrefs.baseUrl.value
            val apiKey = AiMcpPrefs.apiKey.value
            val model = AiMcpPrefs.modelId.value
            val readOnly = _uiState.value.planModeOnly
            val tools = when (provider) {
                AiProviderType.OPENAI -> GlintToolSchemas.toOpenAiToolsJson(readOnlyOnly = readOnly)
                AiProviderType.ANTHROPIC -> GlintToolSchemas.toAnthropicToolsJson(readOnlyOnly = readOnly)
            }

            _uiState.value = _uiState.value.copy(
                loading = true,
                loadingStatus = if (readOnly) "AI 规划中 (${provider.code}$model)..." else "AI 思考中 (${provider.code}$model)..."
            )

            val result = AiApiClient.sendChatTurn(
                provider = provider,
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                systemPrompt = buildSystemPrompt(),
                messages = wireHistory.toList(),
                tools = tools
            )

            result.onSuccess { turn ->
                wireHistory.add(
                    AiWireMessage(
                        role = AiRole.ASSISTANT,
                        text = turn.text,
                        toolCalls = turn.toolCalls,
                        reasoningContent = turn.reasoningContent
                    )
                )
                refreshTokenEstimate()
                if (turn.text.isNotBlank() || !turn.reasoningContent.isNullOrBlank()) {
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + AiChatBubble(
                            id = nextId.getAndIncrement(),
                            isUser = false,
                            text = turn.text,
                            reasoning = turn.reasoningContent?.takeIf { it.isNotBlank() }
                        )
                    )
                }

                if (turn.toolCalls.isEmpty()) {
                    _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                    persistCurrentSession()
                    return@onSuccess
                }

                if (remainingTurns <= 0) {
                    appendErrorBubble("已达到单轮工具调用上限（${MAX_TOOL_TURNS}次），请继续发送指令。")
                    _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                    persistCurrentSession()
                    return@onSuccess
                }
                remainingTurns--
                pendingCallsQueue = turn.toolCalls
                drainPendingToolCalls()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                appendErrorBubble(err.message ?: "请求失败")
                persistCurrentSession()
            }
        }
    }

    private suspend fun performCompaction(manual: Boolean): Boolean {
        val (dropped, kept) = AiContextCompactor.splitForCompaction(
            messages = wireHistory,
            keepRecentCount = if (manual) 4 else AiContextCompactor.DEFAULT_KEEP_RECENT
        )
        if (dropped.isEmpty()) return false

        _uiState.value = _uiState.value.copy(compacting = true, loadingStatus = "正在压缩历史上下文...")
        val transcript = AiContextCompactor.formatMessagesForSummary(dropped)
        val provider = AiMcpPrefs.providerType.value
        val apiKey = AiMcpPrefs.apiKey.value
        val baseUrl = AiMcpPrefs.baseUrl.value
        val model = AiMcpPrefs.modelId.value

        val newSummary = if (apiKey.isNotBlank() && model.isNotBlank()) {
            val prompt = buildString {
                if (rollingSummary.isNotBlank()) appendLine("旧摘要：\n$rollingSummary\n")
                appendLine("请将以下历史对话压缩为不超过 300 字的中文要点摘要，保留已修改的课程/日期/设置结果与用户偏好，不要客套：")
                append(transcript)
            }
            val sumRes = AiApiClient.sendChatTurn(
                provider = provider,
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                systemPrompt = "你是对话摘要器，只输出简洁要点摘要，不调用任何工具。",
                messages = listOf(AiWireMessage(AiRole.USER, text = prompt)),
                tools = buildJsonArray { }
            )
            sumRes.getOrNull()?.text?.take(AiContextCompactor.DEFAULT_MAX_SUMMARY_CHARS)
                ?.takeIf { it.isNotBlank() }
                ?: AiContextCompactor.buildFallbackSummary(rollingSummary, dropped)
        } else {
            AiContextCompactor.buildFallbackSummary(rollingSummary, dropped)
        }

        rollingSummary = newSummary
        wireHistory = AiContextCompactor.stripOldImages(kept, keepLatestImages = 1).toMutableList()
        _uiState.value = _uiState.value.copy(
            compacting = false,
            loadingStatus = null,
            hasSummary = rollingSummary.isNotBlank()
        )
        refreshTokenEstimate()
        return true
    }

    private suspend fun drainPendingToolCalls() {
        val confirmAllWrites = AiMcpPrefs.confirmAllWrites.value
        val planMode = _uiState.value.planModeOnly
        val chips = mutableListOf<AiToolChip>()

        while (pendingCallsQueue.isNotEmpty()) {
            val call = pendingCallsQueue.first()
            pendingCallsQueue = pendingCallsQueue.drop(1)

            val spec = GlintToolSchemas.specByName(call.name)
            val isMemoryRead = call.name == "manage_memory" &&
                call.arguments["action"]?.let { it.toString().trim('"').lowercase() } in setOf("recall", "list")

            // Enforce Plan (read-only) mode guard
            if (planMode && spec?.isWrite == true && !isMemoryRead) {
                val blocked = buildJsonObject {
                    put("ok", false)
                    put("summary", "当前处于规划模式 (Plan)，已拦截写入操作，请仅输出建议方案。")
                }.toString()
                wireHistory.add(AiWireMessage(AiRole.TOOL, blocked, toolCallId = call.id, toolName = call.name))
                chips.add(AiToolChip(call.name, "规划模式已拦截写入", ok = false))
                continue
            }

            val needsConfirm = !isMemoryRead && spec != null && (spec.isDestructive || (confirmAllWrites && spec.isWrite))
            if (needsConfirm) {
                if (chips.isNotEmpty()) appendToolChipsBubble(chips.toList())
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    loadingStatus = null,
                    pendingConfirm = PendingToolConfirm(
                        call = call,
                        readableSummary = toolEngine.summarizeCallForConfirm(call.name, call.arguments),
                        isDestructive = spec?.isDestructive == true
                    )
                )
                persistCurrentSession()
                return
            }

            _uiState.value = _uiState.value.copy(loading = true, loadingStatus = "正在执行 ${call.name}...")
            val chip = executeSingleToolCall(call)
            chips.add(chip)
        }

        if (chips.isNotEmpty()) appendToolChipsBubble(chips)
        persistCurrentSession()
        runAssistantTurn()
    }

    private suspend fun executeSingleToolCall(call: AiToolCall): AiToolChip {
        val res = toolEngine.execute(
            toolName = call.name,
            args = call.arguments,
            caller = ToolCaller.IN_APP_AI,
            mcpAllowWrite = true,
            mcpAllowDelete = true
        )
        val rawPayload = buildJsonObject {
            put("ok", res.ok)
            put("summary", res.summary)
            put("data", res.dataJson)
        }.toString()
        val payload = AiContextCompactor.truncateToolPayload(rawPayload)
        wireHistory.add(
            AiWireMessage(
                role = AiRole.TOOL,
                text = payload,
                toolCallId = call.id,
                toolName = call.name
            )
        )
        refreshTokenEstimate()
        return AiToolChip(name = call.name, summary = res.summary, ok = res.ok)
    }

    private fun restoreSession(session: AiChatSession) {
        currentSessionId = session.id
        currentSessionTitle = session.title
        rollingSummary = session.rollingSummary
        val bubbles = session.bubbles.map { sb ->
            AiChatBubble(
                id = sb.id,
                isUser = sb.isUser,
                text = sb.text,
                reasoning = sb.reasoning,
                toolChips = sb.toolChips.map { AiToolChip(it.name, it.summary, it.ok) },
                isError = sb.isError,
                isSystemNote = sb.isSystemNote
            )
        }
        val maxId = bubbles.maxOfOrNull { it.id } ?: 0L
        nextId.set(maxId + 1L)
        wireHistory = session.wireMessages.map { sw ->
            val role = runCatching { AiRole.valueOf(sw.role) }.getOrDefault(AiRole.USER)
            val calls = sw.toolCallsJson?.let { raw ->
                runCatching {
                    wireJson.parseToJsonElement(raw).jsonArray.mapNotNull { elem ->
                        val o = elem.jsonObject
                        val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val args = o["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                        AiToolCall(id, name, args)
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
            AiWireMessage(
                role = role,
                text = sw.text,
                toolCalls = calls,
                toolCallId = sw.toolCallId,
                toolName = sw.toolName,
                reasoningContent = sw.reasoningContent
            )
        }.toMutableList()
        _uiState.value = _uiState.value.copy(
            sessionId = currentSessionId,
            sessionTitle = currentSessionTitle,
            messages = bubbles,
            hasSummary = rollingSummary.isNotBlank(),
            pendingConfirm = null,
            pendingImage = null
        )
        refreshTokenEstimate()
    }

    private fun persistCurrentSession() {
        val uiMsgs = _uiState.value.messages
        if (uiMsgs.isEmpty()) return
        val storedBubbles = uiMsgs.takeLast(80).map { b ->
            StoredAiBubble(
                id = b.id,
                isUser = b.isUser,
                text = b.text,
                reasoning = b.reasoning,
                toolChips = b.toolChips.map { StoredToolChip(it.name, it.summary, it.ok) },
                isError = b.isError,
                isSystemNote = b.isSystemNote
            )
        }
        val storedWire = wireHistory.takeLast(60).map { wm ->
            val tcJson = if (wm.toolCalls.isEmpty()) null else buildJsonArray {
                wm.toolCalls.forEach { tc ->
                    add(buildJsonObject {
                        put("id", tc.id)
                        put("name", tc.name)
                        put("arguments", tc.arguments)
                    })
                }
            }.toString()
            StoredWireMessage(
                role = wm.role.name,
                text = wm.text,
                toolCallsJson = tcJson,
                toolCallId = wm.toolCallId,
                toolName = wm.toolName,
                reasoningContent = wm.reasoningContent
            )
        }
        AiMcpPrefs.saveSession(
            app,
            AiChatSession(
                id = currentSessionId,
                title = currentSessionTitle.ifBlank { "新对话" },
                updatedAtMs = System.currentTimeMillis(),
                rollingSummary = rollingSummary,
                bubbles = storedBubbles,
                wireMessages = storedWire
            )
        )
    }

    private fun refreshTokenEstimate() {
        val est = AiContextCompactor.estimateTokens(buildSystemPrompt(), rollingSummary, wireHistory)
        _uiState.value = _uiState.value.copy(estimatedTokens = est)
    }

    private fun appendToolChipsBubble(chips: List<AiToolChip>) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + AiChatBubble(
                id = nextId.getAndIncrement(),
                isUser = false,
                text = "",
                toolChips = chips
            )
        )
    }

    private fun appendSystemNote(note: String) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + AiChatBubble(
                id = nextId.getAndIncrement(),
                isUser = false,
                text = note,
                isSystemNote = true
            )
        )
    }

    private fun appendErrorBubble(message: String) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + AiChatBubble(
                id = nextId.getAndIncrement(),
                isUser = false,
                text = message,
                isError = true
            )
        )
    }

    private fun newSessionId(): String = "sess_${UUID.randomUUID().toString().replace("-", "").take(10)}"

    private fun buildSystemPrompt(): String {
        val today = LocalDate.now()
        val memories = AiMcpPrefs.aiMemories.value
        val onDemand = AiMcpPrefs.aiMemoryOnDemand.value
        val customRules = AiMcpPrefs.aiCustomInstructions.value.trim()
        return buildString {
            appendLine("你是「琉课 GlintSchedule」的内置 AI 课表与自动化管家。")
            appendLine("今天日期是 $today（星期${today.dayOfWeek.value}）。")
            appendLine("你可以直接调用工具查询和修改用户的课程表、未排时间课程、放假日期段、调休补课、停课/调课/加课/精准时间考试、待办/作业、学期配置、作息时间、全局及单课程自动化（提醒/静音/亮度/雹冻结解冻/广播）、全部应用外观设置（含直接编写/导入 `:root { --var: val; }` 类 CSS 样式表 `themeCss`、修改 `paletteHexes` 并一键同步到所有课程），以及自主管理本机记忆（save_memory / manage_memory）。")
            appendLine("工作准则：")
            appendLine("1. 回答准确简洁，优先用中文交流，支持 Markdown 表格、列表与代码块；修改前如需要 ID 或课程信息请先调用查询工具，一条指令包含多个修改时可以一次并行调用多个工具。")
            appendLine("2. 用户上传课表或通知截图时，仔细识别课程名、教师、地点、星期、节次、周次（单双周）、考试日期与精准时间，再调用对应写入工具。")
            appendLine("3. 记忆自主管理：当用户表达值得长期保留的偏好时可调用 `save_memory`（加简短 tags，仅极核心项设 `pinned=true`）；发现记忆重复、过时或条目较多时，主动调用 `manage_memory(action='compact' / 'update' / 'delete')` 合并精简。")
            appendLine("4. 绝对不要编造或询问用户保存密钥到课表或记忆里。")
            appendLine("5. 执行完工具后用简洁中文总结已完成的变化。")
            if (_uiState.value.planModeOnly) {
                appendLine()
                appendLine("【当前为规划模式 Plan Mode】：只能查询与分析，禁止执行任何写入或删除，请用清晰的步骤列出建议方案，等待用户切回执行模式后再修改。")
            }
            if (customRules.isNotEmpty()) {
                appendLine()
                appendLine("<custom_instructions>")
                appendLine(customRules)
                appendLine("</custom_instructions>")
            }
            if (memories.isNotEmpty()) {
                if (onDemand) {
                    val pinned = memories.filter { it.pinned }.take(AiMcpPrefs.MAX_PINNED_MEMORIES)
                    val nonPinned = memories.filterNot { it in pinned }
                    if (pinned.isNotEmpty()) {
                        appendLine()
                        appendLine("<pinned_memory>")
                        pinned.forEach { m -> appendLine("- [${m.id}] ${m.content}") }
                        appendLine("</pinned_memory>")
                    }
                    if (nonPinned.isNotEmpty()) {
                        val allTags = nonPinned.flatMap { it.tags }.distinct().take(12)
                        val tagHint = if (allTags.isNotEmpty()) "，标签：${allTags.joinToString(" ") { "#$it" }}" else ""
                        appendLine()
                        appendLine("<memory_index>")
                        appendLine("本机另有 ${nonPinned.size} 条非置顶记忆$tagHint。如当前问题涉及用户偏好或历史背景，请按需调用 `manage_memory(action='recall', query/tag)` 读取；无需时不必读取。")
                        appendLine("</memory_index>")
                    }
                } else {
                    appendLine()
                    appendLine("<user_memory>")
                    memories.forEach { m ->
                        val tagText = if (m.tags.isNotEmpty()) " [${m.tags.joinToString(",")}]" else ""
                        appendLine("- [${m.id}]$tagText ${m.content}")
                    }
                    appendLine("</user_memory>")
                }
            }
            if (rollingSummary.isNotBlank()) {
                appendLine()
                appendLine("<conversation_summary>")
                appendLine(rollingSummary)
                appendLine("</conversation_summary>")
            }
        }.trim()
    }
}
