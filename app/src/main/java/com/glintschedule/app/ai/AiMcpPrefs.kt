package com.glintschedule.app.ai

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

/**
 * Local-only private storage for AI API configuration and LAN MCP security settings.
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

    private const val KEY_MCP_PORT = "mcp_port"
    private const val KEY_MCP_TOKEN = "mcp_token"
    private const val KEY_MCP_ALLOW_WRITE = "mcp_allow_write"
    private const val KEY_MCP_ALLOW_DELETE = "mcp_allow_delete"
    private const val KEY_MCP_IDLE_STOP_MIN = "mcp_idle_stop_min"

    const val DEFAULT_MCP_PORT = 8765
    val IDLE_OPTIONS_MINUTES = listOf(15, 30, 60, 0)

    private val secureRandom = SecureRandom()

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

    private val _mcpPort = MutableStateFlow(DEFAULT_MCP_PORT)
    val mcpPort: StateFlow<Int> = _mcpPort.asStateFlow()

    private val _mcpToken = MutableStateFlow("")
    val mcpToken: StateFlow<String> = _mcpToken.asStateFlow()

    private val _mcpAllowWrite = MutableStateFlow(false)
    val mcpAllowWrite: StateFlow<Boolean> = _mcpAllowWrite.asStateFlow()

    private val _mcpAllowDelete = MutableStateFlow(false)
    val mcpAllowDelete: StateFlow<Boolean> = _mcpAllowDelete.asStateFlow()

    private val _mcpIdleStopMinutes = MutableStateFlow(30)
    val mcpIdleStopMinutes: StateFlow<Int> = _mcpIdleStopMinutes.asStateFlow()

    fun init(context: Context) {
        val prefs = prefs(context)
        val provider = AiProviderType.fromName(prefs.getString(KEY_PROVIDER, null))
        _providerType.value = provider
        loadProviderFields(prefs, provider)
        _confirmAllWrites.value = prefs.getBoolean(KEY_CONFIRM_ALL_WRITES, false)

        _mcpPort.value = prefs.getInt(KEY_MCP_PORT, DEFAULT_MCP_PORT).coerceIn(1024, 65535)
        var token = prefs.getString(KEY_MCP_TOKEN, null).orEmpty()
        if (token.length < 32) {
            token = generateSecureToken()
            prefs.edit().putString(KEY_MCP_TOKEN, token).apply()
        }
        _mcpToken.value = token
        // Security default: Read-Only until user explicitly toggles write/delete access
        _mcpAllowWrite.value = prefs.getBoolean(KEY_MCP_ALLOW_WRITE, false)
        _mcpAllowDelete.value = prefs.getBoolean(KEY_MCP_ALLOW_DELETE, false)
        val idle = prefs.getInt(KEY_MCP_IDLE_STOP_MIN, 30)
        _mcpIdleStopMinutes.value = if (idle in IDLE_OPTIONS_MINUTES) idle else 30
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

    fun setMcpAllowWrite(context: Context, allow: Boolean) {
        _mcpAllowWrite.value = allow
        val editor = prefs(context).edit().putBoolean(KEY_MCP_ALLOW_WRITE, allow)
        if (!allow) {
            _mcpAllowDelete.value = false
            editor.putBoolean(KEY_MCP_ALLOW_DELETE, false)
        }
        editor.apply()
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
