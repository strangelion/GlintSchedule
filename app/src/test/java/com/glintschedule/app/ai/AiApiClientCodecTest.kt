package com.glintschedule.app.ai

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiApiClientCodecTest {

    @Test
    fun `normalizes openai and anthropic endpoints`() {
        val o1 = AiProtocolCodec.resolveEndpoints(AiProviderType.OPENAI, "https://relay.example.com/v1/")
        assertEquals("https://relay.example.com/v1/models", o1.modelsUrl)
        assertEquals("https://relay.example.com/v1/chat/completions", o1.chatUrl)

        val o2 = AiProtocolCodec.resolveEndpoints(AiProviderType.OPENAI, "https://relay.example.com/v1/chat/completions")
        assertEquals("https://relay.example.com/v1/models", o2.modelsUrl)
        assertEquals("https://relay.example.com/v1/chat/completions", o2.chatUrl)

        val a1 = AiProtocolCodec.resolveEndpoints(AiProviderType.ANTHROPIC, "https://api.anthropic.com/v1")
        assertEquals("https://api.anthropic.com/v1/models", a1.modelsUrl)
        assertEquals("https://api.anthropic.com/v1/messages", a1.chatUrl)

        val a2 = AiProtocolCodec.resolveEndpoints(AiProviderType.ANTHROPIC, "https://proxy.dev/a/v1/messages")
        assertEquals("https://proxy.dev/a/v1/models", a2.modelsUrl)
        assertEquals("https://proxy.dev/a/v1/messages", a2.chatUrl)
    }

    @Test
    fun `parses models list from data array and models array`() {
        val raw1 = """{"object":"list","data":[{"id":"gpt-4o"},{"id":"claude-3-7-sonnet"},{"id":"gpt-4o"}]}"""
        assertEquals(listOf("claude-3-7-sonnet", "gpt-4o"), AiProtocolCodec.parseModelsResponse(raw1))

        val raw2 = """{"models":["gemini-2.5-pro","deepseek-chat"]}"""
        assertEquals(listOf("deepseek-chat", "gemini-2.5-pro"), AiProtocolCodec.parseModelsResponse(raw2))
    }

    @Test
    fun `builds multimodal openai request and parses tool_calls`() {
        val req = AiProtocolCodec.buildOpenAiChatRequest(
            model = "gpt-4o-mini",
            systemPrompt = "sys",
            messages = listOf(
                AiWireMessage(AiRole.USER, text = "录入课表", imageBase64Jpeg = "QUJD")
            ),
            tools = GlintToolSchemas.toOpenAiToolsJson()
        )
        val userContent = req["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonArray
        assertEquals("text", userContent[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("image_url", userContent[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(
            "data:image/jpeg;base64,QUJD",
            userContent[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        )

        val resp = """
            {
              "choices": [{
                "finish_reason": "tool_calls",
                "message": {
                  "content": null,
                  "tool_calls": [{
                    "id": "call_1",
                    "type": "function",
                    "function": {
                      "name": "add_holiday_range",
                      "arguments": "{\"startDate\":\"2026-10-01\",\"endDate\":\"2026-10-07\",\"label\":\"国庆\"}"
                    }
                  }]
                }
              }]
            }
        """.trimIndent()
        val parsed = AiProtocolCodec.parseOpenAiChatResponse(resp).getOrThrow()
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("add_holiday_range", parsed.toolCalls[0].name)
        assertEquals("2026-10-01", parsed.toolCalls[0].arguments["startDate"]!!.jsonPrimitive.content)
    }

    @Test
    fun `builds anthropic multimodal request merges tool_result and parses tool_use`() {
        val req = AiProtocolCodec.buildAnthropicChatRequest(
            model = "claude-3-5-sonnet-latest",
            systemPrompt = "sys",
            messages = listOf(
                AiWireMessage(AiRole.USER, text = "看图", imageBase64Jpeg = "WFla"),
                AiWireMessage(
                    AiRole.ASSISTANT,
                    text = "",
                    toolCalls = listOf(
                        AiToolCall("tu_1", "list_courses", buildJsonObject {}),
                        AiToolCall("tu_2", "list_tasks", buildJsonObject {})
                    )
                ),
                AiWireMessage(AiRole.TOOL, text = "ok1", toolCallId = "tu_1", toolName = "list_courses"),
                AiWireMessage(AiRole.TOOL, text = "ok2", toolCallId = "tu_2", toolName = "list_tasks")
            ),
            tools = GlintToolSchemas.toAnthropicToolsJson()
        )
        val wireMsgs = req["messages"]!!.jsonArray
        // Consecutive TOOL messages must merge into 1 user message
        assertEquals(3, wireMsgs.size)
        val toolResultContent = wireMsgs[2].jsonObject["content"]!!.jsonArray
        assertEquals(2, toolResultContent.size)
        assertEquals("tool_result", toolResultContent[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("tu_2", toolResultContent[1].jsonObject["tool_use_id"]!!.jsonPrimitive.content)

        val resp = """
            {
              "stop_reason": "tool_use",
              "content": [
                {"type": "text", "text": "好的，我来查询。"},
                {"type": "tool_use", "id": "toolu_9", "name": "update_app_settings", "input": {"systemStyle": "HYPEROS"}}
              ]
            }
        """.trimIndent()
        val parsed = AiProtocolCodec.parseAnthropicChatResponse(resp).getOrThrow()
        assertTrue(parsed.text.contains("查询"))
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("update_app_settings", parsed.toolCalls[0].name)
        assertEquals("HYPEROS", parsed.toolCalls[0].arguments["systemStyle"]!!.jsonPrimitive.content)
    }

    @Test
    fun `supports deepseek endpoint and reasoning_content round trip`() {
        val ds = AiProtocolCodec.resolveEndpoints(AiProviderType.OPENAI, "https://api.deepseek.com/v1")
        assertEquals("https://api.deepseek.com/v1/models", ds.modelsUrl)
        assertEquals("https://api.deepseek.com/v1/chat/completions", ds.chatUrl)

        val resp = """
            {
              "choices": [{
                "finish_reason": "tool_calls",
                "message": {
                  "role": "assistant",
                  "content": "",
                  "reasoning_content": "先查询课程再应用 CSS 主题",
                  "tool_calls": [{
                    "id": "call_ds_1",
                    "type": "function",
                    "function": {"name": "get_app_settings", "arguments": "{}"}
                  }]
                }
              }]
            }
        """.trimIndent()
        val parsed = AiProtocolCodec.parseOpenAiChatResponse(resp).getOrThrow()
        assertEquals("先查询课程再应用 CSS 主题", parsed.reasoningContent)

        val req = AiProtocolCodec.buildOpenAiChatRequest(
            model = "deepseek-reasoner",
            systemPrompt = "sys",
            messages = listOf(
                AiWireMessage(AiRole.USER, text = "改个主题"),
                AiWireMessage(
                    AiRole.ASSISTANT,
                    text = "",
                    toolCalls = parsed.toolCalls,
                    reasoningContent = parsed.reasoningContent
                ),
                AiWireMessage(AiRole.TOOL, text = "{}", toolCallId = "call_ds_1", toolName = "get_app_settings")
            ),
            tools = GlintToolSchemas.toOpenAiToolsJson()
        )
        val assistantMsg = req["messages"]!!.jsonArray[2].jsonObject
        assertEquals("先查询课程再应用 CSS 主题", assistantMsg["reasoning_content"]!!.jsonPrimitive.content)
    }
}
