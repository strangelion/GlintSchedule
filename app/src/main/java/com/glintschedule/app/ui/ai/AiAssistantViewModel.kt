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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/** One-shot handoff carrier for jumping from a homework task/photo into AI Assistant. */
object AiPhotoHandoff {
    @Volatile var photoPath: String? = null
    @Volatile var suggestedPrompt: String? = null

    fun offer(path: String?, prompt: String) {
        photoPath = path
        suggestedPrompt = prompt
    }

    fun consume(): Pair<String?, String>? {
        val p = photoPath
        val prompt = suggestedPrompt.orEmpty()
        if (p.isNullOrBlank() && prompt.isBlank()) return null
        photoPath = null
        suggestedPrompt = null
        return p to prompt
    }
}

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
    val scratchpad: String = "",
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
    private var currentScratchpad: String = ""
    private var wireHistory = mutableListOf<AiWireMessage>()
    private var rollingSummary: String = ""
    private var pendingCallsQueue: List<AiToolCall> = emptyList()
    private var pendingVisionAttachments = mutableListOf<Pair<String, EncodedImageAttachment>>()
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

    fun attachLocalPhotoFile(path: String) {
        viewModelScope.launch {
            ImageAttachmentEncoder.encodeFile(File(path))
                .onSuccess { encoded ->
                    _uiState.value = _uiState.value.copy(pendingImage = encoded)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + AiChatBubble(
                            id = nextId.incrementAndGet(),
                            isUser = false,
                            text = "无法读取作业照片：${err.message}",
                            isError = true
                        )
                    )
                }
        }
    }

    /** Handles Pi-style slash commands (including `/compact <focus>` and `/rewind`). */
    fun handleUserInput(rawText: String) {
        val trimmed = rawText.trim()
        when {
            trimmed.equals("/new", ignoreCase = true) -> {
                newSession()
                return
            }
            trimmed.equals("/compact", ignoreCase = true) || trimmed.startsWith("/compact ", ignoreCase = true) -> {
                val focus = trimmed.removePrefix("/compact").trim().ifEmpty { null }
                compactNow(focus)
                return
            }
            trimmed.equals("/rewind", ignoreCase = true) -> {
                rewindLastUserTurn()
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

    fun updateScratchpadManual(content: String) {
        currentScratchpad = content.take(1200)
        _uiState.value = _uiState.value.copy(scratchpad = currentScratchpad)
        persistCurrentSession()
        refreshTokenEstimate()
    }

    /** Lossless checkpoint rewind to before the selected user bubble (Pi /tree style). */
    fun rewindToUserBubble(bubbleId: Long) {
        if (_uiState.value.loading || _uiState.value.compacting) return
        val uiList = _uiState.value.messages
        val bubbleIdx = uiList.indexOfFirst { it.id == bubbleId && it.isUser }
        if (bubbleIdx < 0) return

        val userOrderFromStart = uiList.take(bubbleIdx).count { it.isUser }
        var seenUsers = 0
        var wireCutIdx = wireHistory.size
        for (i in wireHistory.indices) {
            if (wireHistory[i].role == AiRole.USER) {
                if (seenUsers == userOrderFromStart) {
                    wireCutIdx = i
                    break
                }
                seenUsers++
            }
        }
        val restoredBubbles = uiList.take(bubbleIdx)
        wireHistory = wireHistory.take(wireCutIdx).toMutableList()
        _uiState.value = _uiState.value.copy(
            messages = restoredBubbles,
            pendingConfirm = null
        )
        appendSystemNote("已无损回溯到此轮对话之前，可以重新提问或换个方向继续")
        refreshTokenEstimate()
        persistCurrentSession()
    }

    fun rewindLastUserTurn() {
        val lastUser = _uiState.value.messages.lastOrNull { it.isUser } ?: return
        rewindToUserBubble(lastUser.id)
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

    fun compactNow(focusInstruction: String? = null) {
        if (_uiState.value.loading || _uiState.value.compacting || wireHistory.size < 4) return
        activeJob = viewModelScope.launch {
            val compacted = performCompaction(manual = true, focusInstruction = focusInstruction)
            if (compacted) {
                val hint = if (!focusInstruction.isNullOrBlank()) "（重点保留：$focusInstruction）" else ""
                appendSystemNote("已压缩历史对话$hint，保留草稿本与近期上下文（约 ${_uiState.value.estimatedTokens} tok）")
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
        currentScratchpad = ""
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
            val curTokens = AiContextCompactor.estimateTokens(
                buildStaticSystemPrompt(),
                buildDynamicRuntimeContext(),
                wireHistory
            )
            if (AiContextCompactor.shouldAutoCompact(AiMcpPrefs.aiAutoCompact.value, wireHistory.size, curTokens)) {
                val didCompact = performCompaction(manual = false)
                if (didCompact) {
                    appendSystemNote("长对话已自动压缩为摘要，草稿本已保留")
                }
            }

            val provider = AiMcpPrefs.providerType.value
            val baseUrl = AiMcpPrefs.baseUrl.value
            val apiKey = AiMcpPrefs.apiKey.value
            val model = AiMcpPrefs.modelId.value
            val readOnly = _uiState.value.planModeOnly
            val allowShots = AiMcpPrefs.aiAllowReadScreenshots.value
            val allowDev = AiMcpPrefs.aiAllowDeviceControl.value
            val allowScr = AiMcpPrefs.aiAllowScreenControl.value
            val tools = when (provider) {
                AiProviderType.OPENAI -> GlintToolSchemas.toOpenAiToolsJson(
                    readOnlyOnly = readOnly,
                    allowScreenshots = allowShots,
                    allowDeviceControl = allowDev,
                    allowScreenControl = allowScr
                )
                AiProviderType.ANTHROPIC -> GlintToolSchemas.toAnthropicToolsJson(
                    readOnlyOnly = readOnly,
                    allowScreenshots = allowShots,
                    allowDeviceControl = allowDev,
                    allowScreenControl = allowScr
                )
            }

            // KV-cache-friendly context assembly: invariant static system prompt + tail dynamic block
            val assembled = AiContextCompactor.assembleContextFor(
                staticSystemPrompt = buildStaticSystemPrompt(),
                dynamicRuntimeContext = buildDynamicRuntimeContext(),
                rawMessages = wireHistory.toList()
            )

            _uiState.value = _uiState.value.copy(
                loading = true,
                loadingStatus = if (readOnly) "AI 规划中 (${provider.code}$model)..." else "AI 思考中 (${provider.code}$model)..."
            )

            val result = AiApiClient.sendChatTurn(
                provider = provider,
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                systemPrompt = assembled.staticSystemPrompt,
                messages = assembled.messages,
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

    private suspend fun performCompaction(manual: Boolean, focusInstruction: String? = null): Boolean {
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
            val prompt = AiContextCompactor.buildCompactionPrompt(
                existingSummary = rollingSummary,
                transcript = transcript,
                focusInstruction = focusInstruction
            )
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
            val actionArg = call.arguments["action"]?.let { it.toString().trim('"').lowercase() }
            val isMemoryRead = call.name == "manage_memory" && actionArg in setOf("recall", "list")
            val isScreenRead = call.name == "screen_control" && actionArg == "inspect_ui"

            // Enforce Plan (read-only) mode guard
            if (planMode && spec?.isWrite == true && !isMemoryRead && !isScreenRead && call.name != "update_scratchpad") {
                val blocked = buildJsonObject {
                    put("ok", false)
                    put("summary", "当前处于规划模式 (Plan)，已拦截写入操作，请仅输出建议方案。")
                }.toString()
                wireHistory.add(AiWireMessage(AiRole.TOOL, blocked, toolCallId = call.id, toolName = call.name))
                chips.add(AiToolChip(call.name, "规划模式已拦截写入", ok = false))
                continue
            }

            val needsConfirm = !isMemoryRead && !isScreenRead && spec != null &&
                (spec.isDestructive || (confirmAllWrites && spec.isWrite))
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
        // Attach any screenshots captured during this tool batch as a trailing vision message
        if (pendingVisionAttachments.isNotEmpty()) {
            val toAttach = pendingVisionAttachments.toList()
            pendingVisionAttachments.clear()
            toAttach.forEach { (label, img) ->
                _uiState.value = _uiState.value.copy(
                    messages = _uiState.value.messages + AiChatBubble(
                        id = nextId.getAndIncrement(),
                        isUser = false,
                        text = label,
                        imageBytes = img.jpegBytes
                    )
                )
                wireHistory.add(
                    AiWireMessage(
                        role = AiRole.USER,
                        text = "这是刚才工具读取的截图：$label，请结合图像继续分析并完成我的请求。",
                        imageBase64Jpeg = img.base64Jpeg
                    )
                )
            }
            wireHistory = AiContextCompactor.stripOldImages(wireHistory, keepLatestImages = 1).toMutableList()
        }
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
        res.updatedScratchpad?.let { sp ->
            currentScratchpad = sp
            _uiState.value = _uiState.value.copy(scratchpad = sp)
        }
        res.attachedImage?.let { img ->
            pendingVisionAttachments.add(res.summary to img)
        }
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
        currentScratchpad = session.scratchpad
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
            scratchpad = currentScratchpad,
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
                scratchpad = currentScratchpad,
                bubbles = storedBubbles,
                wireMessages = storedWire
            )
        )
    }

    private fun refreshTokenEstimate() {
        val est = AiContextCompactor.estimateTokens(
            buildStaticSystemPrompt(),
            buildDynamicRuntimeContext(),
            wireHistory
        )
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

    /**
     * 100% invariant static system prompt prefix to maximize DeepSeek / OpenAI / Anthropic
     * prompt prefix KV-cache hit rates.
     */
    private fun buildStaticSystemPrompt(): String {
        val customRules = AiMcpPrefs.aiCustomInstructions.value.trim()
        return buildString {
            appendLine("你是「琉课 GlintSchedule」的内置 AI 课表、自动化与手机辅助管家。")
            appendLine("核心原则：")
            appendLine("1. 回答准确简洁，优先用中文交流，支持 Markdown 表格、列表与代码块。")
            appendLine("2. 修改课表/设置前如需 ID 请先查询；一条指令含多项修改时可并行调用多个工具。")
            appendLine("3. 可调用 `update_scratchpad` 在跨压缩工作草稿本记录复杂多步任务进度与待办 ID。")
            appendLine("4. 记忆自主维护：值得长期保留的偏好调用 `save_memory`（加简短 tags，仅极核心项 `pinned=true`）；重复/过时记忆主动 `manage_memory(action='compact'/'update'/'delete')` 整理。")
            appendLine("5. 支持直接读写 `:root { --var: val; }` 类 CSS 样式表 `themeCss` 并一键同步课程配色。")
            appendLine("6. 涉及敏感支付/银行/密码/验证码界面严禁绕过安全守卫，也绝不要要求用户将密钥写入记忆或草稿本。")
            appendLine("7. 完成工具操作后，用简洁中文总结已完成的变化。")
            if (customRules.isNotEmpty()) {
                appendLine()
                appendLine("<custom_instructions>")
                appendLine(customRules)
                appendLine("</custom_instructions>")
            }
        }.trim()
    }

    /** Volatile per-turn context appended cleanly at the tail USER turn. */
    private fun buildDynamicRuntimeContext(): String {
        val today = LocalDate.now()
        val memories = AiMcpPrefs.aiMemories.value
        val onDemand = AiMcpPrefs.aiMemoryOnDemand.value
        return buildString {
            appendLine("当前日期：$today（星期${today.dayOfWeek.value}）")
            if (_uiState.value.planModeOnly) {
                appendLine("模式：【规划模式 Plan Mode】仅查询与制定方案，禁止写入或操控手机。")
            }
            if (currentScratchpad.isNotBlank()) {
                appendLine("<scratchpad>")
                appendLine(currentScratchpad)
                appendLine("</scratchpad>")
            }
            if (memories.isNotEmpty()) {
                if (onDemand) {
                    val pinned = memories.filter { it.pinned }.take(AiMcpPrefs.MAX_PINNED_MEMORIES)
                    val nonPinned = memories.filterNot { it in pinned }
                    if (pinned.isNotEmpty()) {
                        appendLine("<pinned_memory>")
                        pinned.forEach { m -> appendLine("- [${m.id}] ${m.content}") }
                        appendLine("</pinned_memory>")
                    }
                    if (nonPinned.isNotEmpty()) {
                        val allTags = nonPinned.flatMap { it.tags }.distinct().take(12)
                        val tagHint = if (allTags.isNotEmpty()) "，标签：${allTags.joinToString(" ") { "#$it" }}" else ""
                        appendLine("<memory_index>本机另有 ${nonPinned.size} 条非置顶记忆$tagHint，需要时调用 `manage_memory(action='recall', query/tag)` 按需读取。</memory_index>")
                    }
                } else {
                    appendLine("<user_memory>")
                    memories.forEach { m ->
                        val tagText = if (m.tags.isNotEmpty()) " [${m.tags.joinToString(",")}]" else ""
                        appendLine("- [${m.id}]$tagText ${m.content}")
                    }
                    appendLine("</user_memory>")
                }
            }
            if (rollingSummary.isNotBlank()) {
                appendLine("<conversation_summary>")
                appendLine(rollingSummary)
                appendLine("</conversation_summary>")
            }
        }.trim()
    }
}
