package com.glintschedule.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

enum class AiRole {
    USER,
    ASSISTANT,
    TOOL
}

data class AiToolCall(
    val id: String,
    val name: String,
    val arguments: JsonObject
)

data class AiWireMessage(
    val role: AiRole,
    val text: String = "",
    val imageBase64Jpeg: String? = null,
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val reasoningContent: String? = null
)

data class AiAssistantTurn(
    val text: String,
    val toolCalls: List<AiToolCall>,
    val stopReason: String? = null,
    val reasoningContent: String? = null
)

data class AiEndpoints(
    val modelsUrl: String,
    val chatUrl: String
)

/**
 * Pure codec for OpenAI-compatible (o/) and Anthropic-compatible (a/) APIs.
 * Supports URL normalization, model list parsing, multimodal base64 image payloads,
 * and bidirectional tool calling serialization.
 */
object AiProtocolCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun resolveEndpoints(provider: AiProviderType, rawBaseUrl: String): AiEndpoints {
        val cleaned = rawBaseUrl.trim().trimEnd('/')
            .ifEmpty { provider.defaultBaseUrl }

        return when (provider) {
            AiProviderType.OPENAI -> {
                val base = when {
                    cleaned.endsWith("/chat/completions", ignoreCase = true) ->
                        cleaned.removeSuffix("/chat/completions").removeSuffix("/CHAT/COMPLETIONS").trimEnd('/')
                    cleaned.endsWith("/models", ignoreCase = true) ->
                        cleaned.removeSuffix("/models").trimEnd('/')
                    else -> cleaned
                }
                val chatUrl = if (cleaned.endsWith("/chat/completions", ignoreCase = true)) {
                    cleaned
                } else {
                    "$base/chat/completions"
                }
                val modelsUrl = "$base/models"
                AiEndpoints(modelsUrl = modelsUrl, chatUrl = chatUrl)
            }
            AiProviderType.ANTHROPIC -> {
                val base = when {
                    cleaned.endsWith("/messages", ignoreCase = true) ->
                        cleaned.removeSuffix("/messages").trimEnd('/')
                    cleaned.endsWith("/models", ignoreCase = true) ->
                        cleaned.removeSuffix("/models").trimEnd('/')
                    else -> cleaned
                }
                val chatUrl = if (cleaned.endsWith("/messages", ignoreCase = true)) {
                    cleaned
                } else {
                    "$base/messages"
                }
                val modelsUrl = "$base/models"
                AiEndpoints(modelsUrl = modelsUrl, chatUrl = chatUrl)
            }
        }
    }

    fun parseModelsResponse(rawJson: String): List<String> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val found = linkedSetOf<String>()

        fun collectFromArray(arr: JsonArray) {
            for (item in arr) {
                when (item) {
                    is JsonPrimitive -> {
                        val id = item.content.trim()
                        if (id.isNotEmpty()) found.add(id)
                    }
                    is JsonObject -> {
                        val id = (item["id"] as? JsonPrimitive)?.content?.trim()
                            ?: (item["name"] as? JsonPrimitive)?.content?.trim()
                        if (!id.isNullOrEmpty()) found.add(id)
                    }
                    else -> Unit
                }
            }
        }

        when (root) {
            is JsonObject -> {
                (root["data"] as? JsonArray)?.let(::collectFromArray)
                if (found.isEmpty()) (root["models"] as? JsonArray)?.let(::collectFromArray)
            }
            is JsonArray -> collectFromArray(root)
            else -> Unit
        }
        return found.toList().sorted()
    }

    fun buildOpenAiChatRequest(
        model: String,
        systemPrompt: String,
        messages: List<AiWireMessage>,
        tools: JsonArray
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", systemPrompt)
            })
            for (msg in messages) {
                when (msg.role) {
                    AiRole.USER -> add(buildJsonObject {
                        put("role", "user")
                        if (!msg.imageBase64Jpeg.isNullOrBlank()) {
                            put("content", buildJsonArray {
                                if (msg.text.isNotBlank()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", msg.text)
                                    })
                                }
                                add(buildJsonObject {
                                    put("type", "image_url")
                                    put("image_url", buildJsonObject {
                                        put("url", "data:image/jpeg;base64,${msg.imageBase64Jpeg}")
                                    })
                                })
                            })
                        } else {
                            put("content", msg.text)
                        }
                    })
                    AiRole.ASSISTANT -> add(buildJsonObject {
                        put("role", "assistant")
                        if (msg.text.isNotEmpty() || msg.toolCalls.isEmpty()) {
                            put("content", msg.text)
                        }
                        // Preserve reasoning_content for DeepSeek reasoner multi-turn tool calls
                        if (msg.reasoningContent != null) {
                            put("reasoning_content", msg.reasoningContent)
                        }
                        if (msg.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                for (tc in msg.toolCalls) {
                                    add(buildJsonObject {
                                        put("id", tc.id)
                                        put("type", "function")
                                        put("function", buildJsonObject {
                                            put("name", tc.name)
                                            put("arguments", tc.arguments.toString())
                                        })
                                    })
                                }
                            })
                        }
                    })
                    AiRole.TOOL -> add(buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", msg.toolCallId.orEmpty())
                        if (!msg.toolName.isNullOrBlank()) put("name", msg.toolName)
                        put("content", msg.text)
                    })
                }
            }
        })
        if (tools.isNotEmpty()) {
            put("tools", tools)
            put("tool_choice", "auto")
        }
    }

    fun buildAnthropicChatRequest(
        model: String,
        systemPrompt: String,
        messages: List<AiWireMessage>,
        tools: JsonArray,
        maxTokens: Int = 4096
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("max_tokens", maxTokens)
        put("system", systemPrompt)
        if (tools.isNotEmpty()) {
            put("tools", tools)
        }
        put("messages", buildJsonArray {
            var idx = 0
            while (idx < messages.size) {
                val msg = messages[idx]
                when (msg.role) {
                    AiRole.USER -> {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", buildJsonArray {
                                if (!msg.imageBase64Jpeg.isNullOrBlank()) {
                                    add(buildJsonObject {
                                        put("type", "image")
                                        put("source", buildJsonObject {
                                            put("type", "base64")
                                            put("media_type", "image/jpeg")
                                            put("data", msg.imageBase64Jpeg)
                                        })
                                    })
                                }
                                if (msg.text.isNotBlank() || msg.imageBase64Jpeg.isNullOrBlank()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", msg.text.ifBlank { "请识别图片中的内容并按需操作。" })
                                    })
                                }
                            })
                        })
                        idx++
                    }
                    AiRole.ASSISTANT -> {
                        add(buildJsonObject {
                            put("role", "assistant")
                            put("content", buildJsonArray {
                                if (msg.text.isNotBlank()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", msg.text)
                                    })
                                }
                                for (tc in msg.toolCalls) {
                                    add(buildJsonObject {
                                        put("type", "tool_use")
                                        put("id", tc.id)
                                        put("name", tc.name)
                                        put("input", tc.arguments)
                                    })
                                }
                            })
                        })
                        idx++
                    }
                    AiRole.TOOL -> {
                        // Merge consecutive tool results into a single user message per Anthropic spec
                        val toolBlocks = buildJsonArray {
                            while (idx < messages.size && messages[idx].role == AiRole.TOOL) {
                                val tm = messages[idx]
                                add(buildJsonObject {
                                    put("type", "tool_result")
                                    put("tool_use_id", tm.toolCallId.orEmpty())
                                    put("content", tm.text)
                                })
                                idx++
                            }
                        }
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", toolBlocks)
                        })
                    }
                }
            }
        })
    }

    fun parseOpenAiChatResponse(rawJson: String): Result<AiAssistantTurn> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: throw IllegalArgumentException("响应中缺少 choices 字段")
            val message = choice["message"]?.jsonObject
                ?: throw IllegalArgumentException("响应中缺少 message 字段")

            val contentElem = message["content"]
            val text = when (contentElem) {
                is JsonPrimitive -> if (contentElem.isString) contentElem.content else ""
                is JsonArray -> contentElem.mapNotNull { part ->
                    (part as? JsonObject)?.get("text")?.jsonPrimitive?.content
                }.joinToString("\n")
                else -> ""
            }

            val toolCalls = (message["tool_calls"] as? JsonArray)?.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val id = (obj["id"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                    ?: "call_${System.nanoTime()}"
                val fn = obj["function"] as? JsonObject ?: return@mapNotNull null
                val name = (fn["name"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val rawArgs = fn["arguments"]
                val argsObj = parseToolArguments(rawArgs)
                AiToolCall(id = id, name = name, arguments = argsObj)
            }.orEmpty()

            val stopReason = (choice["finish_reason"] as? JsonPrimitive)?.content
            val reasoningContent = (message["reasoning_content"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            AiAssistantTurn(
                text = text.trim(),
                toolCalls = toolCalls,
                stopReason = stopReason,
                reasoningContent = reasoningContent
            )
        }
    }

    fun parseAnthropicChatResponse(rawJson: String): Result<AiAssistantTurn> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val contentArr = root["content"]?.jsonArray
                ?: throw IllegalArgumentException("响应中缺少 content 数组")
            val textParts = mutableListOf<String>()
            val toolCalls = mutableListOf<AiToolCall>()

            for (elem in contentArr) {
                val obj = elem as? JsonObject ?: continue
                when ((obj["type"] as? JsonPrimitive)?.content) {
                    "text" -> {
                        val t = (obj["text"] as? JsonPrimitive)?.content.orEmpty()
                        if (t.isNotEmpty()) textParts.add(t)
                    }
                    "tool_use" -> {
                        val id = (obj["id"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                            ?: "toolu_${System.nanoTime()}"
                        val name = (obj["name"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                            ?: continue
                        val inputObj = obj["input"] as? JsonObject ?: JsonObject(emptyMap())
                        toolCalls.add(AiToolCall(id = id, name = name, arguments = inputObj))
                    }
                }
            }
            val stopReason = (root["stop_reason"] as? JsonPrimitive)?.content
            AiAssistantTurn(
                text = textParts.joinToString("\n").trim(),
                toolCalls = toolCalls,
                stopReason = stopReason
            )
        }
    }

    fun parseToolArguments(rawArgs: JsonElement?): JsonObject = when (rawArgs) {
        is JsonObject -> rawArgs
        is JsonPrimitive -> {
            val txt = rawArgs.content.trim()
            if (txt.isEmpty()) JsonObject(emptyMap())
            else runCatching { json.parseToJsonElement(txt).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        }
        else -> JsonObject(emptyMap())
    }

    fun extractErrorMessage(rawBody: String, statusCode: Int): String {
        val parsed = runCatching {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val err = root["error"]
            when (err) {
                is JsonObject -> (err["message"] as? JsonPrimitive)?.content
                is JsonPrimitive -> err.content
                else -> (root["message"] as? JsonPrimitive)?.content
            }
        }.getOrNull()?.take(220)

        val friendly = when (statusCode) {
            401 -> "API Key 无效或未授权（HTTP 401）"
            403 -> "当前 Key 无访问权限（HTTP 403）"
            404 -> "接口地址或模型不存在（HTTP 404）"
            429 -> "请求过于频繁或额度不足（HTTP 429）"
            in 500..599 -> "服务端暂时不可用（HTTP $statusCode）"
            else -> "请求失败（HTTP $statusCode）"
        }
        return if (!parsed.isNullOrBlank()) "$friendly：$parsed" else friendly
    }
}

/**
 * Lightweight zero-dependency HTTPS/HTTP client for OpenAI (o/) and Anthropic (a/) APIs.
 * Never logs or echoes API keys in errors.
 */
object AiApiClient {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 90_000
    private const val ANTHROPIC_VERSION = "2023-06-01"

    suspend fun fetchModels(
        provider: AiProviderType,
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        }
        val endpoints = AiProtocolCodec.resolveEndpoints(provider, baseUrl)
        val result = executeHttp(
            urlStr = endpoints.modelsUrl,
            method = "GET",
            provider = provider,
            apiKey = apiKey,
            bodyJson = null
        )
        result.mapCatching { body ->
            val models = AiProtocolCodec.parseModelsResponse(body)
            if (models.isEmpty()) {
                throw IllegalStateException("接口已返回，但未解析到模型列表，请手动输入模型 ID")
            }
            models
        }
    }

    /**
     * Quick connectivity & API key test: checks GET /models with latency measurement,
     * falling back to a minimal 1-turn chat ping when a gateway omits /models.
     */
    suspend fun testConnection(
        provider: AiProviderType,
        baseUrl: String,
        apiKey: String,
        model: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        }
        val t0 = System.currentTimeMillis()
        val endpoints = AiProtocolCodec.resolveEndpoints(provider, baseUrl)
        val modelsRes = executeHttp(
            urlStr = endpoints.modelsUrl,
            method = "GET",
            provider = provider,
            apiKey = apiKey,
            bodyJson = null
        )
        if (modelsRes.isSuccess) {
            val ms = System.currentTimeMillis() - t0
            val models = AiProtocolCodec.parseModelsResponse(modelsRes.getOrThrow())
            val matchText = when {
                model.isBlank() -> "（请继续选择模型）"
                models.isEmpty() -> ""
                model in models -> "，已匹配 $model"
                else -> "，但列表未见 $model"
            }
            return@withContext Result.success("连接成功 (${ms}ms) · 发现 ${models.size} 个模型$matchText")
        }

        // Fallback: minimal ping request for gateways that disable /models
        if (model.isBlank()) return@withContext Result.failure(modelsRes.exceptionOrNull()!!)
        val pingBody = when (provider) {
            AiProviderType.OPENAI -> buildJsonObject {
                put("model", model)
                put("max_tokens", 8)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "hi")
                    })
                })
            }
            AiProviderType.ANTHROPIC -> buildJsonObject {
                put("model", model)
                put("max_tokens", 8)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "hi")
                    })
                })
            }
        }
        val pingRes = executeHttp(
            urlStr = endpoints.chatUrl,
            method = "POST",
            provider = provider,
            apiKey = apiKey,
            bodyJson = pingBody.toString()
        )
        pingRes.map {
            val ms = System.currentTimeMillis() - t0
            "连接成功 (${ms}ms) · $model 对话接口正常"
        }
    }

    suspend fun sendChatTurn(
        provider: AiProviderType,
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<AiWireMessage>,
        tools: JsonArray
    ): Result<AiAssistantTurn> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先在上方配置 API Key"))
        }
        if (model.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先选择或填写模型 ID"))
        }
        val endpoints = AiProtocolCodec.resolveEndpoints(provider, baseUrl)
        val reqBody = when (provider) {
            AiProviderType.OPENAI -> AiProtocolCodec.buildOpenAiChatRequest(model, systemPrompt, messages, tools)
            AiProviderType.ANTHROPIC -> AiProtocolCodec.buildAnthropicChatRequest(model, systemPrompt, messages, tools)
        }
        val httpResult = executeHttp(
            urlStr = endpoints.chatUrl,
            method = "POST",
            provider = provider,
            apiKey = apiKey,
            bodyJson = reqBody.toString()
        )
        httpResult.mapCatching { body ->
            when (provider) {
                AiProviderType.OPENAI -> AiProtocolCodec.parseOpenAiChatResponse(body).getOrThrow()
                AiProviderType.ANTHROPIC -> AiProtocolCodec.parseAnthropicChatResponse(body).getOrThrow()
            }
        }
    }

    private fun executeHttp(
        urlStr: String,
        method: String,
        provider: AiProviderType,
        apiKey: String,
        bodyJson: String?
    ): Result<String> {
        val url = runCatching { URL(urlStr) }.getOrElse {
            return Result.failure(IllegalArgumentException("Base URL 格式无效：$urlStr"))
        }
        if (url.protocol != "https" && url.protocol != "http") {
            return Result.failure(IllegalArgumentException("仅支持 http/https 协议"))
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "GlintSchedule-Android")
                when (provider) {
                    AiProviderType.OPENAI -> {
                        setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                    }
                    AiProviderType.ANTHROPIC -> {
                        setRequestProperty("x-api-key", apiKey.trim())
                        setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                    }
                }
                if (bodyJson != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    val bytes = bodyJson.toByteArray(Charsets.UTF_8)
                    setFixedLengthStreamingMode(bytes.size)
                    outputStream.use { it.write(bytes) }
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                Result.success(text)
            } else {
                Result.failure(IOException(AiProtocolCodec.extractErrorMessage(text, code)))
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("请求超时，请检查网络或中转站地址是否可达"))
        } catch (e: IOException) {
            Result.failure(IOException(e.message ?: "网络连接失败"))
        } finally {
            conn?.disconnect()
        }
    }
}
