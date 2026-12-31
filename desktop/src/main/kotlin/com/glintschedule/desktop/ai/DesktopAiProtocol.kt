package com.glintschedule.desktop.ai

import com.glintschedule.desktop.data.DesktopAiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

data class DesktopToolCall(
    val id: String,
    val name: String,
    val arguments: JsonObject
)

data class DesktopWireMessage(
    val role: String, // user / assistant / tool
    val text: String = "",
    val toolCalls: List<DesktopToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val reasoningContent: String? = null
)

data class DesktopAssistantTurn(
    val text: String,
    val toolCalls: List<DesktopToolCall>,
    val reasoningContent: String? = null
)

object DesktopAiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun resolveBase(provider: DesktopAiProvider, raw: String): String {
        val c = raw.trim().trimEnd('/').ifEmpty { provider.defaultBaseUrl }
        return when {
            c.endsWith("/chat/completions", ignoreCase = true) -> c.dropLast("/chat/completions".length).trimEnd('/')
            c.endsWith("/messages", ignoreCase = true) -> c.dropLast("/messages".length).trimEnd('/')
            c.endsWith("/models", ignoreCase = true) -> c.dropLast("/models".length).trimEnd('/')
            else -> c
        }
    }

    suspend fun fetchModels(provider: DesktopAiProvider, baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = resolveBase(provider, baseUrl)
                val url = URL("$base/models")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    if (provider == DesktopAiProvider.OPENAI) {
                        setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                    } else {
                        setRequestProperty("x-api-key", apiKey.trim())
                        setRequestProperty("anthropic-version", "2023-06-01")
                    }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("HTTP $code：${raw.take(240)}")
                val root = json.parseToJsonElement(raw).jsonObject
                val arr = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray) ?: JsonArray(emptyList())
                arr.mapNotNull { elem ->
                    when (elem) {
                        is JsonPrimitive -> elem.content.trim().takeIf { it.isNotEmpty() }
                        is JsonObject -> (elem["id"] as? JsonPrimitive)?.content?.trim()
                            ?: (elem["name"] as? JsonPrimitive)?.content?.trim()
                        else -> null
                    }
                }.distinct().sorted()
            }
        }

    suspend fun sendTurn(
        provider: DesktopAiProvider,
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        messages: List<DesktopWireMessage>,
        toolsJson: JsonArray
    ): Result<DesktopAssistantTurn> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) error("请先在「设置」中填写 API Key")
            val base = resolveBase(provider, baseUrl)
            val endpoint = if (provider == DesktopAiProvider.OPENAI) "$base/chat/completions" else "$base/messages"
            val reqBody = if (provider == DesktopAiProvider.OPENAI) {
                buildOpenAiBody(model, systemPrompt, messages, toolsJson)
            } else {
                buildAnthropicBody(model, systemPrompt, messages, toolsJson)
            }
            val bytes = reqBody.toString().toByteArray(Charsets.UTF_8)
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 90_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (provider == DesktopAiProvider.OPENAI) {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                } else {
                    setRequestProperty("x-api-key", apiKey.trim())
                    setRequestProperty("anthropic-version", "2023-06-01")
                }
                setFixedLengthStreamingMode(bytes.size)
            }
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) error("HTTP $code：${raw.take(400)}")
            if (provider == DesktopAiProvider.OPENAI) parseOpenAiTurn(raw) else parseAnthropicTurn(raw)
        }
    }

    private fun buildOpenAiBody(
        model: String,
        systemPrompt: String,
        messages: List<DesktopWireMessage>,
        toolsJson: JsonArray
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", systemPrompt)
            })
            for (m in messages) {
                when (m.role) {
                    "user" -> add(buildJsonObject {
                        put("role", "user")
                        put("content", m.text)
                    })
                    "assistant" -> add(buildJsonObject {
                        put("role", "assistant")
                        if (m.text.isNotEmpty() || m.toolCalls.isEmpty()) put("content", m.text)
                        if (m.reasoningContent != null) put("reasoning_content", m.reasoningContent)
                        if (m.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                m.toolCalls.forEach { tc ->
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
                    "tool" -> add(buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", m.toolCallId.orEmpty())
                        if (!m.toolName.isNullOrBlank()) put("name", m.toolName)
                        put("content", m.text)
                    })
                }
            }
        })
        if (toolsJson.isNotEmpty()) {
            put("tools", toolsJson)
            put("tool_choice", "auto")
        }
    }

    private fun buildAnthropicBody(
        model: String,
        systemPrompt: String,
        messages: List<DesktopWireMessage>,
        toolsJson: JsonArray
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("max_tokens", 2048)
        put("system", systemPrompt)
        if (toolsJson.isNotEmpty()) {
            put("tools", buildJsonArray {
                toolsJson.forEach { elem ->
                    val fn = (elem as? JsonObject)?.get("function") as? JsonObject ?: return@forEach
                    add(buildJsonObject {
                        put("name", fn["name"] ?: JsonPrimitive(""))
                        put("description", fn["description"] ?: JsonPrimitive(""))
                        put("input_schema", fn["parameters"] ?: JsonObject(emptyMap()))
                    })
                }
            })
        }
        put("messages", buildJsonArray {
            var i = 0
            while (i < messages.size) {
                val m = messages[i]
                when (m.role) {
                    "user" -> {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", m.text)
                        })
                        i++
                    }
                    "assistant" -> {
                        add(buildJsonObject {
                            put("role", "assistant")
                            put("content", buildJsonArray {
                                if (m.text.isNotEmpty()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", m.text)
                                    })
                                }
                                m.toolCalls.forEach { tc ->
                                    add(buildJsonObject {
                                        put("type", "tool_use")
                                        put("id", tc.id)
                                        put("name", tc.name)
                                        put("input", tc.arguments)
                                    })
                                }
                            })
                        })
                        i++
                    }
                    "tool" -> {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", buildJsonArray {
                                while (i < messages.size && messages[i].role == "tool") {
                                    val tm = messages[i]
                                    add(buildJsonObject {
                                        put("type", "tool_result")
                                        put("tool_use_id", tm.toolCallId.orEmpty())
                                        put("content", tm.text)
                                    })
                                    i++
                                }
                            })
                        })
                    }
                    else -> i++
                }
            }
        })
    }

    private fun parseOpenAiTurn(raw: String): DesktopAssistantTurn {
        val root = json.parseToJsonElement(raw).jsonObject
        val msg = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
            ?: return DesktopAssistantTurn("", emptyList())
        val content = (msg["content"] as? JsonPrimitive)?.content.orEmpty()
        val reasoning = (msg["reasoning_content"] as? JsonPrimitive)?.content
        val calls = (msg["tool_calls"] as? JsonArray)?.mapNotNull { elem ->
            val obj = elem.jsonObject
            val id = (obj["id"] as? JsonPrimitive)?.content ?: "call_${System.nanoTime()}"
            val fn = obj["function"]?.jsonObject ?: return@mapNotNull null
            val name = fn["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val rawArgs = (fn["arguments"] as? JsonPrimitive)?.content ?: "{}"
            val parsedArgs = runCatching { json.parseToJsonElement(rawArgs).jsonObject }.getOrDefault(JsonObject(emptyMap()))
            DesktopToolCall(id = id, name = name, arguments = parsedArgs)
        }.orEmpty()
        return DesktopAssistantTurn(text = content, toolCalls = calls, reasoningContent = reasoning)
    }

    private fun parseAnthropicTurn(raw: String): DesktopAssistantTurn {
        val root = json.parseToJsonElement(raw).jsonObject
        val blocks = root["content"] as? JsonArray ?: return DesktopAssistantTurn("", emptyList())
        val textParts = mutableListOf<String>()
        val calls = mutableListOf<DesktopToolCall>()
        for (block in blocks) {
            val obj = block as? JsonObject ?: continue
            when ((obj["type"] as? JsonPrimitive)?.content) {
                "text" -> (obj["text"] as? JsonPrimitive)?.content?.let { textParts.add(it) }
                "tool_use" -> {
                    val id = (obj["id"] as? JsonPrimitive)?.content ?: "tool_${System.nanoTime()}"
                    val name = (obj["name"] as? JsonPrimitive)?.content ?: continue
                    val input = obj["input"] as? JsonObject ?: JsonObject(emptyMap())
                    calls.add(DesktopToolCall(id = id, name = name, arguments = input))
                }
            }
        }
        return DesktopAssistantTurn(text = textParts.joinToString("\n"), toolCalls = calls)
    }
}
