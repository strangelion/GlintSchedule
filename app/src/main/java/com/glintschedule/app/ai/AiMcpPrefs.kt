package com.glintschedule.app.ai

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom

enum class AiProviderType(
    val code: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    OPENAI(
        code = "o/",
        label = "OpenAI 兼容 (o/)",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini"
    ),
    ANTHROPIC(
        code = "a/",
        label = "Anthropic 兼容 (a/)",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-sonnet-latest"
    );

    companion object {
        fun fromName(raw: String?): AiProviderType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPENAI
    }
}

enum class McpWriteMode(val label: String) {
    READ_ONLY("只读模式"),
    ASK_ON_DEVICE("写入需同意"),
    AUTO_ALLOW("自动写入");

    companion object {
        fun fromName(raw: String?): McpWriteMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: READ_ONLY
    }
}

@Serializable
data class TrustedMcpDevice(
    val fingerprint: String,
    val displayName: String,
    val lastIp: String,
    val macAddress: String? = null,
    val macSource: String = "系统SELinux隔离",
    val userAgent: String = "",
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val requestCount: Int = 1,
    val blocked: Boolean = false
)

@Serializable
data class AiMemoryItem(
    val id: String,
    val content: String,
    val createdAtMs: Long,
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val updatedAtMs: Long = createdAtMs
)

@Serializable
data class StoredToolChip(
    val name: String,
    val summary: String,
    val ok: Boolean
)

@Serializable
data class StoredAiBubble(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val reasoning: String? = null,
    val toolChips: List<StoredToolChip> = emptyList(),
    val isError: Boolean = false,
    val isSystemNote: Boolean = false
)

@Serializable
data class StoredWireMessage(
    val role: String,
    val text: String = "",
    val toolCallsJson: String? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val reasoningContent: String? = null
)

@Serializable
data class AiChatSession(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val rollingSummary: String = "",
    val scratchpad: String = "",
    val bubbles: List<StoredAiBubble> = emptyList(),
    val wireMessages: List<StoredWireMessage> = emptyList()
)

/**
 * Local-only private storage for AI API configuration and LAN/IPv6 MCP security settings.
 * Never exported to backups and never exposed through any AI/MCP tool.
 */
object AiMcpPrefs {
    private const val PREFS_NAME = "glint_ai_mcp_prefs"

    private const val KEY_PROVIDER = "ai_provider_type"
    private const val KEY_BASE_URL_OPENAI = "ai_base_url_openai"
    private const val KEY_BASE_URL_ANTHROPIC = "ai_base_url_anthropic"
    private const val KEY_API_KEY_OPENAI = "ai_api_key_openai"
    private const val KEY_API_KEY_ANTHROPIC = "ai_api_key_anthropic"
    private const val KEY_MODEL_OPENAI = "ai_model_openai"
    private const val KEY_MODEL_ANTHROPIC = "ai_model_anthropic"
    private const val KEY_CACHED_MODELS_OPENAI = "ai_cached_models_openai"
    private const val KEY_CACHED_MODELS_ANTHROPIC = "ai_cached_models_anthropic"
    private const val KEY_CONFIRM_ALL_WRITES = "ai_confirm_all_writes"
    private const val KEY_AI_AUTO_COMPACT = "ai_auto_compact"
    private const val KEY_AI_MEMORY_ON_DEMAND = "ai_memory_on_demand"
    private const val KEY_AI_CUSTOM_INSTRUCTIONS = "ai_custom_instructions"
    private const val KEY_AI_ALLOW_READ_SCREENSHOTS = "ai_allow_read_screenshots"
    private const val KEY_AI_ALLOW_DEVICE_CONTROL = "ai_allow_device_control"
    private const val KEY_AI_ALLOW_SCREEN_CONTROL = "ai_allow_screen_control"
    private const val KEY_AI_MEMORIES = "ai_memories"
    private const val AI_AGENT_DIR_NAME = "ai_agent"
    private const val SESSIONS_FILE_NAME = "sessions.json"
    private const val LEGACY_SESSIONS_FILE_NAME = "ai_chat_sessions.json"
    const val MAX_MEMORY_ITEMS = 30
    const val MAX_MEMORY_LENGTH = 120
    const val MAX_PINNED_MEMORIES = 3
    const val MAX_MEMORY_TAGS = 3
    const val MAX_SESSIONS = 10
    const val MAX_CUSTOM_INSTRUCTIONS = 600

    private const val KEY_MCP_PORT = "mcp_port"
    private const val KEY_MCP_TOKEN = "mcp_token"
    private const val KEY_MCP_WRITE_MODE = "mcp_write_mode"
    private const val KEY_MCP_ALLOW_WRITE = "mcp_allow_write"
    private const val KEY_MCP_ALLOW_DELETE = "mcp_allow_delete"
    private const val KEY_MCP_IDLE_STOP_MIN = "mcp_idle_stop_min"
    private const val KEY_MCP_ENABLE_IPV6 = "mcp_enable_ipv6"
    private const val KEY_MCP_ALLOW_GLOBAL_IPV6 = "mcp_allow_global_ipv6"
    private const val KEY_MCP_REQUIRE_DEVICE_APPROVAL = "mcp_require_device_approval"
    private const val KEY_MCP_TRUSTED_DEVICES = "mcp_trusted_devices"

    const val DEFAULT_MCP_PORT = 8765
    val IDLE_OPTIONS_MINUTES = listOf(15, 30, 60, 0)

    private val secureRandom = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _providerType = MutableStateFlow(AiProviderType.OPENAI)
    val providerType: StateFlow<AiProviderType> = _providerType.asStateFlow()

    private val _baseUrl = MutableStateFlow(AiProviderType.OPENAI.defaultBaseUrl)
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _modelId = MutableStateFlow(AiProviderType.OPENAI.defaultModel)
    val modelId: StateFlow<String> = _modelId.asStateFlow()

    private val _cachedModels = MutableStateFlow<List<String>>(emptyList())
    val cachedModels: StateFlow<List<String>> = _cachedModels.asStateFlow()

    private val _confirmAllWrites = MutableStateFlow(false)
    val confirmAllWrites: StateFlow<Boolean> = _confirmAllWrites.asStateFlow()

    private val _aiAutoCompact = MutableStateFlow(true)
    val aiAutoCompact: StateFlow<Boolean> = _aiAutoCompact.asStateFlow()

    private val _aiMemoryOnDemand = MutableStateFlow(true)
    val aiMemoryOnDemand: StateFlow<Boolean> = _aiMemoryOnDemand.asStateFlow()

    private val _aiCustomInstructions = MutableStateFlow("")
    val aiCustomInstructions: StateFlow<String> = _aiCustomInstructions.asStateFlow()

    private val _aiAllowReadScreenshots = MutableStateFlow(false)
    val aiAllowReadScreenshots: StateFlow<Boolean> = _aiAllowReadScreenshots.asStateFlow()

    private val _aiAllowDeviceControl = MutableStateFlow(false)
    val aiAllowDeviceControl: StateFlow<Boolean> = _aiAllowDeviceControl.asStateFlow()

    private val _aiAllowScreenControl = MutableStateFlow(false)
    val aiAllowScreenControl: StateFlow<Boolean> = _aiAllowScreenControl.asStateFlow()

    private val _aiSessions = MutableStateFlow<List<AiChatSession>>(emptyList())
    val aiSessions: StateFlow<List<AiChatSession>> = _aiSessions.asStateFlow()

    private val _aiMemories = MutableStateFlow<List<AiMemoryItem>>(emptyList())
    val aiMemories: StateFlow<List<AiMemoryItem>> = _aiMemories.asStateFlow()

    private val _mcpPort = MutableStateFlow(DEFAULT_MCP_PORT)
    val mcpPort: StateFlow<Int> = _mcpPort.asStateFlow()

    private val _mcpToken = MutableStateFlow("")
    val mcpToken: StateFlow<String> = _mcpToken.asStateFlow()

    private val _mcpWriteMode = MutableStateFlow(McpWriteMode.READ_ONLY)
    val mcpWriteMode: StateFlow<McpWriteMode> = _mcpWriteMode.asStateFlow()

    private val _mcpAllowWrite = MutableStateFlow(false)
    val mcpAllowWrite: StateFlow<Boolean> = _mcpAllowWrite.asStateFlow()

    private val _mcpAllowDelete = MutableStateFlow(false)
    val mcpAllowDelete: StateFlow<Boolean> = _mcpAllowDelete.asStateFlow()

    private val _mcpIdleStopMinutes = MutableStateFlow(30)
    val mcpIdleStopMinutes: StateFlow<Int> = _mcpIdleStopMinutes.asStateFlow()

    private val _mcpEnableIpv6 = MutableStateFlow(true)
    val mcpEnableIpv6: StateFlow<Boolean> = _mcpEnableIpv6.asStateFlow()

    private val _mcpAllowGlobalIpv6 = MutableStateFlow(false)
    val mcpAllowGlobalIpv6: StateFlow<Boolean> = _mcpAllowGlobalIpv6.asStateFlow()

    private val _mcpRequireDeviceApproval = MutableStateFlow(true)
    val mcpRequireDeviceApproval: StateFlow<Boolean> = _mcpRequireDeviceApproval.asStateFlow()

    private val _trustedDevices = MutableStateFlow<List<TrustedMcpDevice>>(emptyList())
    val trustedDevices: StateFlow<List<TrustedMcpDevice>> = _trustedDevices.asStateFlow()

    fun init(context: Context) {
        val prefs = prefs(context)
        val provider = AiProviderType.fromName(prefs.getString(KEY_PROVIDER, null))
        _providerType.value = provider
        loadProviderFields(prefs, provider)
        _confirmAllWrites.value = prefs.getBoolean(KEY_CONFIRM_ALL_WRITES, false)
        _aiAutoCompact.value = prefs.getBoolean(KEY_AI_AUTO_COMPACT, true)
        _aiMemoryOnDemand.value = prefs.getBoolean(KEY_AI_MEMORY_ON_DEMAND, true)
        _aiCustomInstructions.value = prefs.getString(KEY_AI_CUSTOM_INSTRUCTIONS, "").orEmpty()
        _aiAllowReadScreenshots.value = prefs.getBoolean(KEY_AI_ALLOW_READ_SCREENSHOTS, false)
        _aiAllowDeviceControl.value = prefs.getBoolean(KEY_AI_ALLOW_DEVICE_CONTROL, false)
        _aiAllowScreenControl.value = prefs.getBoolean(KEY_AI_ALLOW_SCREEN_CONTROL, false)
        _aiSessions.value = loadSessionsFromDisk(context)
        val rawMemories = prefs.getString(KEY_AI_MEMORIES, null)
        _aiMemories.value = if (rawMemories.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<AiMemoryItem>>(rawMemories) }.getOrDefault(emptyList())
        }

        _mcpPort.value = prefs.getInt(KEY_MCP_PORT, DEFAULT_MCP_PORT).coerceIn(1024, 65535)
        var token = prefs.getString(KEY_MCP_TOKEN, null).orEmpty()
        if (token.length < 32) {
            token = generateSecureToken()
            prefs.edit().putString(KEY_MCP_TOKEN, token).apply()
        }
        _mcpToken.value = token

        // Security default: Read-Only until user explicitly changes mode
        val rawMode = prefs.getString(KEY_MCP_WRITE_MODE, null)
        val legacyAllowWrite = prefs.getBoolean(KEY_MCP_ALLOW_WRITE, false)
        val mode = if (rawMode != null) {
            McpWriteMode.fromName(rawMode)
        } else if (legacyAllowWrite) {
            McpWriteMode.ASK_ON_DEVICE
        } else {
            McpWriteMode.READ_ONLY
        }
        _mcpWriteMode.value = mode
        _mcpAllowWrite.value = mode != McpWriteMode.READ_ONLY
        _mcpAllowDelete.value = if (mode != McpWriteMode.READ_ONLY) {
            prefs.getBoolean(KEY_MCP_ALLOW_DELETE, false)
        } else false

        val idle = prefs.getInt(KEY_MCP_IDLE_STOP_MIN, 30)
        _mcpIdleStopMinutes.value = if (idle in IDLE_OPTIONS_MINUTES) idle else 30

        _mcpEnableIpv6.value = prefs.getBoolean(KEY_MCP_ENABLE_IPV6, true)
        _mcpAllowGlobalIpv6.value = prefs.getBoolean(KEY_MCP_ALLOW_GLOBAL_IPV6, false)
        _mcpRequireDeviceApproval.value = prefs.getBoolean(KEY_MCP_REQUIRE_DEVICE_APPROVAL, true)

        val rawDevices = prefs.getString(KEY_MCP_TRUSTED_DEVICES, null)
        _trustedDevices.value = if (rawDevices.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<TrustedMcpDevice>>(rawDevices) }.getOrDefault(emptyList())
        }
    }

    fun setProviderType(context: Context, provider: AiProviderType) {
        val prefs = prefs(context)
        _providerType.value = provider
        prefs.edit().putString(KEY_PROVIDER, provider.name).apply()
        loadProviderFields(prefs, provider)
    }

    fun setBaseUrl(context: Context, url: String) {
        val trimmed = url.trim()
        val p = _providerType.value
        _baseUrl.value = trimmed
        val key = if (p == AiProviderType.OPENAI) KEY_BASE_URL_OPENAI else KEY_BASE_URL_ANTHROPIC
        prefs(context).edit().putString(key, trimmed).apply()
    }

    fun setApiKey(context: Context, apiKey: String) {
        val trimmed = apiKey.trim()
        val p = _providerType.value
        _apiKey.value = trimmed
        val key = if (p == AiProviderType.OPENAI) KEY_API_KEY_OPENAI else KEY_API_KEY_ANTHROPIC
        prefs(context).edit().putString(key, trimmed).apply()
    }

    fun setModelId(context: Context, modelId: String) {
        val trimmed = modelId.trim()
        val p = _providerType.value
        _modelId.value = trimmed
        val key = if (p == AiProviderType.OPENAI) KEY_MODEL_OPENAI else KEY_MODEL_ANTHROPIC
        prefs(context).edit().putString(key, trimmed).apply()
    }

    fun setCachedModels(context: Context, models: List<String>) {
        val cleaned = models.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
        val p = _providerType.value
        _cachedModels.value = cleaned
        val key = if (p == AiProviderType.OPENAI) KEY_CACHED_MODELS_OPENAI else KEY_CACHED_MODELS_ANTHROPIC
        prefs(context).edit().putString(key, cleaned.joinToString("\n")).apply()
    }

    fun setConfirmAllWrites(context: Context, confirm: Boolean) {
        _confirmAllWrites.value = confirm
        prefs(context).edit().putBoolean(KEY_CONFIRM_ALL_WRITES, confirm).apply()
    }

    fun setAiAutoCompact(context: Context, enabled: Boolean) {
        _aiAutoCompact.value = enabled
        prefs(context).edit().putBoolean(KEY_AI_AUTO_COMPACT, enabled).apply()
    }

    fun setAiMemoryOnDemand(context: Context, enabled: Boolean) {
        _aiMemoryOnDemand.value = enabled
        prefs(context).edit().putBoolean(KEY_AI_MEMORY_ON_DEMAND, enabled).apply()
    }

    fun setAiCustomInstructions(context: Context, text: String) {
        val cleaned = text.take(MAX_CUSTOM_INSTRUCTIONS)
        _aiCustomInstructions.value = cleaned
        prefs(context).edit().putString(KEY_AI_CUSTOM_INSTRUCTIONS, cleaned).apply()
    }

    fun setAiAllowReadScreenshots(context: Context, allow: Boolean) {
        _aiAllowReadScreenshots.value = allow
        prefs(context).edit().putBoolean(KEY_AI_ALLOW_READ_SCREENSHOTS, allow).apply()
    }

    fun setAiAllowDeviceControl(context: Context, allow: Boolean) {
        _aiAllowDeviceControl.value = allow
        prefs(context).edit().putBoolean(KEY_AI_ALLOW_DEVICE_CONTROL, allow).apply()
    }

    fun setAiAllowScreenControl(context: Context, allow: Boolean) {
        _aiAllowScreenControl.value = allow
        prefs(context).edit().putBoolean(KEY_AI_ALLOW_SCREEN_CONTROL, allow).apply()
    }

    @Synchronized
    fun saveSession(context: Context, session: AiChatSession) {
        val current = _aiSessions.value.filterNot { it.id == session.id }
        val updated = (listOf(session) + current)
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_SESSIONS)
        persistSessions(context, updated)
    }

    @Synchronized
    fun deleteSession(context: Context, sessionId: String) {
        val updated = _aiSessions.value.filterNot { it.id == sessionId }
        persistSessions(context, updated)
    }

    @Synchronized
    fun clearAllSessions(context: Context) {
        persistSessions(context, emptyList())
    }

    private fun agentSessionsFile(context: Context): java.io.File {
        val dir = java.io.File(context.filesDir, AI_AGENT_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return java.io.File(dir, SESSIONS_FILE_NAME)
    }

    private fun loadSessionsFromDisk(context: Context): List<AiChatSession> {
        val file = agentSessionsFile(context)
        val legacy = java.io.File(context.filesDir, LEGACY_SESSIONS_FILE_NAME)
        if (!file.exists() && legacy.exists()) {
            runCatching {
                legacy.copyTo(file, overwrite = true)
                legacy.delete()
            }
        }
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<AiChatSession>>(file.readText(Charsets.UTF_8))
                .sortedByDescending { it.updatedAtMs }
                .take(MAX_SESSIONS)
        }.getOrDefault(emptyList())
    }

    private fun persistSessions(context: Context, sessions: List<AiChatSession>) {
        _aiSessions.value = sessions
        runCatching {
            val file = agentSessionsFile(context)
            file.writeText(json.encodeToString(sessions), Charsets.UTF_8)
        }
    }

    private fun cleanTags(raw: List<String>): List<String> =
        raw.map { it.replace(Regex("[\\s#]+"), "").take(12) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_MEMORY_TAGS)

    @Synchronized
    fun addMemory(
        context: Context,
        rawContent: String,
        tags: List<String> = emptyList(),
        pinned: Boolean = false
    ): AiMemoryItem? {
        val cleaned = rawContent
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .trim()
            .take(MAX_MEMORY_LENGTH)
        if (cleaned.isEmpty()) return null
        val cleanedTags = cleanTags(tags)
        val now = System.currentTimeMillis()
        val existing = _aiMemories.value.firstOrNull { it.content.equals(cleaned, ignoreCase = true) }
        if (existing != null) {
            return updateMemory(
                context,
                existing.id,
                tags = if (cleanedTags.isNotEmpty()) cleanedTags else null,
                pinned = if (pinned) true else null
            )
        }
        val item = AiMemoryItem(
            id = "mem_${now.toString(36)}_${(Math.random() * 9999).toInt()}",
            content = cleaned,
            createdAtMs = now,
            tags = cleanedTags,
            pinned = pinned,
            updatedAtMs = now
        )
        val updated = (listOf(item) + _aiMemories.value)
            .sortedWith(compareByDescending<AiMemoryItem> { it.pinned }.thenByDescending { it.updatedAtMs })
            .take(MAX_MEMORY_ITEMS)
        persistMemories(context, updated)
        return item
    }

    @Synchronized
    fun updateMemory(
        context: Context,
        id: String,
        content: String? = null,
        tags: List<String>? = null,
        pinned: Boolean? = null
    ): AiMemoryItem? {
        val list = _aiMemories.value
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val old = list[idx]
        val newContent = content?.replace(Regex("[\\r\\n\\t]+"), " ")?.trim()?.take(MAX_MEMORY_LENGTH)
            ?.takeIf { it.isNotEmpty() } ?: old.content
        val updatedItem = old.copy(
            content = newContent,
            tags = tags?.let(::cleanTags) ?: old.tags,
            pinned = pinned ?: old.pinned,
            updatedAtMs = System.currentTimeMillis()
        )
        val newList = list.toMutableList().apply { set(idx, updatedItem) }
            .sortedWith(compareByDescending<AiMemoryItem> { it.pinned }.thenByDescending { it.updatedAtMs })
        persistMemories(context, newList)
        return updatedItem
    }

    @Synchronized
    fun deleteMemory(context: Context, id: String): Boolean =
        deleteMemories(context, listOf(id)) > 0

    @Synchronized
    fun deleteMemories(context: Context, ids: List<String>): Int {
        val idSet = ids.filter { it.isNotBlank() }.toSet()
        if (idSet.isEmpty()) return 0
        val before = _aiMemories.value
        val updated = before.filterNot { it.id in idSet }
        val removed = before.size - updated.size
        if (removed > 0) persistMemories(context, updated)
        return removed
    }

    /** Atomically replaces multiple old memories with a single merged/compacted memory. */
    @Synchronized
    fun compactMemories(
        context: Context,
        replaceIds: List<String>,
        mergedContent: String,
        tags: List<String> = emptyList(),
        pinned: Boolean? = null
    ): AiMemoryItem? {
        val cleaned = mergedContent.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(MAX_MEMORY_LENGTH)
        if (cleaned.isEmpty()) return null
        val idSet = replaceIds.filter { it.isNotBlank() }.toSet()
        if (idSet.size < 2) return null
        val before = _aiMemories.value
        val matched = before.filter { it.id in idSet }
        if (matched.isEmpty()) return null

        val keepPinned = pinned ?: matched.any { it.pinned }
        val mergedTags = if (tags.isNotEmpty()) cleanTags(tags)
        else cleanTags(matched.flatMap { it.tags })

        val now = System.currentTimeMillis()
        val newItem = AiMemoryItem(
            id = "mem_${now.toString(36)}_${(Math.random() * 9999).toInt()}",
            content = cleaned,
            createdAtMs = now,
            tags = mergedTags,
            pinned = keepPinned,
            updatedAtMs = now
        )
        val remaining = before.filterNot { it.id in idSet }
        val updated = (listOf(newItem) + remaining)
            .sortedWith(compareByDescending<AiMemoryItem> { it.pinned }.thenByDescending { it.updatedAtMs })
            .take(MAX_MEMORY_ITEMS)
        persistMemories(context, updated)
        return newItem
    }

    /** Pure query/tag lookup for on-demand memory recall. */
    fun recallMemories(query: String? = null, tag: String? = null): List<AiMemoryItem> {
        val q = query?.trim()?.lowercase().orEmpty()
        val t = tag?.replace("#", "")?.trim()?.lowercase().orEmpty()
        return _aiMemories.value.filter { item ->
            val matchQuery = q.isEmpty() ||
                item.content.lowercase().contains(q) ||
                item.tags.any { it.lowercase().contains(q) }
            val matchTag = t.isEmpty() || item.tags.any { it.lowercase() == t }
            matchQuery && matchTag
        }
    }

    @Synchronized
    fun clearAllMemories(context: Context) {
        persistMemories(context, emptyList())
    }

    private fun persistMemories(context: Context, list: List<AiMemoryItem>) {
        _aiMemories.value = list
        prefs(context).edit().putString(KEY_AI_MEMORIES, json.encodeToString(list)).apply()
    }

    fun setMcpPort(context: Context, port: Int): Int {
        val clamped = port.coerceIn(1024, 65535)
        _mcpPort.value = clamped
        prefs(context).edit().putInt(KEY_MCP_PORT, clamped).apply()
        return clamped
    }

    fun rotateMcpToken(context: Context): String {
        val token = generateSecureToken()
        _mcpToken.value = token
        prefs(context).edit().putString(KEY_MCP_TOKEN, token).apply()
        return token
    }

    fun setMcpWriteMode(context: Context, mode: McpWriteMode) {
        _mcpWriteMode.value = mode
        val allowWrite = mode != McpWriteMode.READ_ONLY
        _mcpAllowWrite.value = allowWrite
        val editor = prefs(context).edit()
            .putString(KEY_MCP_WRITE_MODE, mode.name)
            .putBoolean(KEY_MCP_ALLOW_WRITE, allowWrite)
        if (!allowWrite) {
            _mcpAllowDelete.value = false
            editor.putBoolean(KEY_MCP_ALLOW_DELETE, false)
        }
        editor.apply()
    }

    fun setMcpAllowWrite(context: Context, allow: Boolean) {
        setMcpWriteMode(context, if (allow) McpWriteMode.ASK_ON_DEVICE else McpWriteMode.READ_ONLY)
    }

    fun setMcpAllowDelete(context: Context, allow: Boolean) {
        val effective = allow && _mcpAllowWrite.value
        _mcpAllowDelete.value = effective
        prefs(context).edit().putBoolean(KEY_MCP_ALLOW_DELETE, effective).apply()
    }

    fun setMcpIdleStopMinutes(context: Context, minutes: Int) {
        val valid = if (minutes in IDLE_OPTIONS_MINUTES) minutes else 30
        _mcpIdleStopMinutes.value = valid
        prefs(context).edit().putInt(KEY_MCP_IDLE_STOP_MIN, valid).apply()
    }

    fun setMcpEnableIpv6(context: Context, enable: Boolean) {
        _mcpEnableIpv6.value = enable
        val editor = prefs(context).edit().putBoolean(KEY_MCP_ENABLE_IPV6, enable)
        if (!enable) {
            _mcpAllowGlobalIpv6.value = false
            editor.putBoolean(KEY_MCP_ALLOW_GLOBAL_IPV6, false)
        }
        editor.apply()
    }

    fun setMcpAllowGlobalIpv6(context: Context, allow: Boolean) {
        val effective = allow && _mcpEnableIpv6.value
        _mcpAllowGlobalIpv6.value = effective
        prefs(context).edit().putBoolean(KEY_MCP_ALLOW_GLOBAL_IPV6, effective).apply()
    }

    fun setMcpRequireDeviceApproval(context: Context, require: Boolean) {
        _mcpRequireDeviceApproval.value = require
        prefs(context).edit().putBoolean(KEY_MCP_REQUIRE_DEVICE_APPROVAL, require).apply()
    }

    @Synchronized
    fun trustOrUpdateDevice(context: Context, device: TrustedMcpDevice) {
        val current = _trustedDevices.value.toMutableList()
        val idx = current.indexOfFirst { it.fingerprint == device.fingerprint }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                displayName = device.displayName.ifBlank { prev.displayName },
                lastIp = device.lastIp,
                macAddress = device.macAddress ?: prev.macAddress,
                macSource = if (device.macAddress != null) device.macSource else prev.macSource,
                userAgent = device.userAgent.ifBlank { prev.userAgent },
                lastSeenMs = device.lastSeenMs,
                requestCount = prev.requestCount + 1,
                blocked = device.blocked
            )
        } else {
            current.add(0, device)
        }
        val trimmed = current.sortedByDescending { it.lastSeenMs }.take(50)
        persistTrustedDevices(context, trimmed)
    }

    @Synchronized
    fun recordDeviceSeen(context: Context, fingerprint: String, ip: String, nowMs: Long = System.currentTimeMillis()) {
        val current = _trustedDevices.value.toMutableList()
        val idx = current.indexOfFirst { it.fingerprint == fingerprint }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                lastIp = ip,
                lastSeenMs = nowMs,
                requestCount = prev.requestCount + 1
            )
            persistTrustedDevices(context, current.sortedByDescending { it.lastSeenMs })
        }
    }

    @Synchronized
    fun setDeviceBlocked(context: Context, fingerprint: String, blocked: Boolean) {
        val updated = _trustedDevices.value.map {
            if (it.fingerprint == fingerprint) it.copy(blocked = blocked) else it
        }
        persistTrustedDevices(context, updated)
    }

    @Synchronized
    fun removeDevice(context: Context, fingerprint: String) {
        val updated = _trustedDevices.value.filterNot { it.fingerprint == fingerprint }
        persistTrustedDevices(context, updated)
    }

    @Synchronized
    fun clearTrustedDevices(context: Context) {
        persistTrustedDevices(context, emptyList())
    }

    fun isDeviceTrusted(fingerprint: String): Boolean =
        _trustedDevices.value.any { it.fingerprint == fingerprint && !it.blocked }

    fun isDeviceBlocked(fingerprint: String): Boolean =
        _trustedDevices.value.any { it.fingerprint == fingerprint && it.blocked }

    private fun persistTrustedDevices(context: Context, list: List<TrustedMcpDevice>) {
        _trustedDevices.value = list
        prefs(context).edit().putString(KEY_MCP_TRUSTED_DEVICES, json.encodeToString(list)).apply()
    }

    fun generateSecureToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun loadProviderFields(
        prefs: android.content.SharedPreferences,
        provider: AiProviderType
    ) {
        val isOpenAi = provider == AiProviderType.OPENAI
        _baseUrl.value = prefs.getString(
            if (isOpenAi) KEY_BASE_URL_OPENAI else KEY_BASE_URL_ANTHROPIC,
            provider.defaultBaseUrl
        )?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
        _apiKey.value = prefs.getString(
            if (isOpenAi) KEY_API_KEY_OPENAI else KEY_API_KEY_ANTHROPIC,
            ""
        ).orEmpty()
        _modelId.value = prefs.getString(
            if (isOpenAi) KEY_MODEL_OPENAI else KEY_MODEL_ANTHROPIC,
            provider.defaultModel
        )?.takeIf { it.isNotBlank() } ?: provider.defaultModel
        val rawModels = prefs.getString(
            if (isOpenAi) KEY_CACHED_MODELS_OPENAI else KEY_CACHED_MODELS_ANTHROPIC,
            ""
        ).orEmpty()
        _cachedModels.value = rawModels.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
