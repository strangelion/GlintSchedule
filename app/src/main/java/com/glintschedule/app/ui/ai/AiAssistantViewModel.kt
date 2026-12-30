package com.glintschedule.app.ui.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.ai.AiApiClient
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiProviderType
import com.glintschedule.app.ai.AiRole
import com.glintschedule.app.ai.AiToolCall
import com.glintschedule.app.ai.AiWireMessage
import com.glintschedule.app.ai.EncodedImageAttachment
import com.glintschedule.app.ai.GlintToolSchemas
import com.glintschedule.app.ai.ImageAttachmentEncoder
import com.glintschedule.app.ai.ToolCaller
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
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
    val imageBytes: ByteArray? = null,
    val toolChips: List<AiToolChip> = emptyList(),
    val isError: Boolean = false
)

data class AiAssistantUiState(
    val messages: List<AiChatBubble> = emptyList(),
    val pendingImage: EncodedImageAttachment? = null,
    val loading: Boolean = false,
    val loadingStatus: String? = null,
    val fetchingModels: Boolean = false,
    val modelFetchMessage: String? = null,
    val pendingConfirm: PendingToolConfirm? = null
)

class AiAssistantViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val MAX_TOOL_TURNS = 6
    }

    private val app = application as GlintScheduleApp
    private val toolEngine = app.container.toolEngine
    private val nextId = AtomicLong(1L)

    private val wireHistory = mutableListOf<AiWireMessage>()
    private var pendingCallsQueue: List<AiToolCall> = emptyList()
    private var remainingTurns: Int = 0
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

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

    fun sendMessage(rawText: String) {
        if (_uiState.value.loading || _uiState.value.pendingConfirm != null) return
        val text = rawText.trim()
        val img = _uiState.value.pendingImage
        if (text.isEmpty() && img == null) return

        val displayText = text.ifEmpty { "请识别这张截图中的课程/考试/调休信息并帮我处理。" }
        _uiState.value = _uiState.value.copy(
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

        remainingTurns = MAX_TOOL_TURNS
        pendingCallsQueue = emptyList()
        runAssistantTurn()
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
            loadingStatus = null,
            pendingConfirm = null
        )
    }

    fun clearChat() {
        cancelActive()
        wireHistory.clear()
        _uiState.value = AiAssistantUiState()
    }

    private fun runAssistantTurn() {
        activeJob = viewModelScope.launch {
            val provider = AiMcpPrefs.providerType.value
            val baseUrl = AiMcpPrefs.baseUrl.value
            val apiKey = AiMcpPrefs.apiKey.value
            val model = AiMcpPrefs.modelId.value
            val tools = when (provider) {
                AiProviderType.OPENAI -> GlintToolSchemas.toOpenAiToolsJson()
                AiProviderType.ANTHROPIC -> GlintToolSchemas.toAnthropicToolsJson()
            }

            _uiState.value = _uiState.value.copy(
                loading = true,
                loadingStatus = "AI 思考中 (${provider.code}$model)..."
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
                        toolCalls = turn.toolCalls
                    )
                )
                if (turn.text.isNotBlank()) {
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + AiChatBubble(
                            id = nextId.getAndIncrement(),
                            isUser = false,
                            text = turn.text
                        )
                    )
                }

                if (turn.toolCalls.isEmpty()) {
                    _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                    return@onSuccess
                }

                if (remainingTurns <= 0) {
                    appendErrorBubble("已达到单轮工具调用上限（${MAX_TOOL_TURNS}次），请继续发送指令。")
                    _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                    return@onSuccess
                }
                remainingTurns--
                pendingCallsQueue = turn.toolCalls
                drainPendingToolCalls()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(loading = false, loadingStatus = null)
                appendErrorBubble(err.message ?: "请求失败")
            }
        }
    }

    private suspend fun drainPendingToolCalls() {
        val confirmAllWrites = AiMcpPrefs.confirmAllWrites.value
        val chips = mutableListOf<AiToolChip>()

        while (pendingCallsQueue.isNotEmpty()) {
            val call = pendingCallsQueue.first()
            pendingCallsQueue = pendingCallsQueue.drop(1)

            val spec = GlintToolSchemas.specByName(call.name)
            val needsConfirm = spec != null && (spec.isDestructive || (confirmAllWrites && spec.isWrite))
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
                return
            }

            _uiState.value = _uiState.value.copy(loading = true, loadingStatus = "正在执行 ${call.name}...")
            val chip = executeSingleToolCall(call)
            chips.add(chip)
        }

        if (chips.isNotEmpty()) appendToolChipsBubble(chips)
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
        val payload = buildJsonObject {
            put("ok", res.ok)
            put("summary", res.summary)
            put("data", res.dataJson)
        }.toString()
        wireHistory.add(
            AiWireMessage(
                role = AiRole.TOOL,
                text = payload,
                toolCallId = call.id,
                toolName = call.name
            )
        )
        return AiToolChip(name = call.name, summary = res.summary, ok = res.ok)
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

    private fun buildSystemPrompt(): String {
        val today = LocalDate.now()
        return """
            你是「琉课 GlintSchedule」的内置 AI 课表与自动化管家。
            今天日期是 $today（星期${today.dayOfWeek.value}）。
            你可以直接调用工具查询和修改用户的课程表、未排时间课程、放假日期段、调休补课、停课/调课/加课/精准时间考试、待办/作业、学期配置、作息时间、全局及单课程自动化（提醒/静音/亮度/雹冻结解冻/广播）以及全部应用外观设置（主题/系统风格/液态玻璃/动效/卡片样式/小组件/灵动岛）。
            工作准则：
            1. 回答准确简洁，优先用中文交流，修改前如需要 ID 或课程信息请先调用查询工具。
            2. 用户上传课表或通知截图时，仔细识别课程名、教师、地点、星期、节次、周次（单双周）、考试日期与精准时间，再调用对应写入工具。
            3. 绝对不要编造或询问用户保存密钥到课表备注里。
            4. 执行完工具后用简洁中文总结已完成的变化。
        """.trimIndent()
    }
}
