package com.glintschedule.app.ai

import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiContextCompactorTest {

    @Test
    fun `strips old screenshot base64 while keeping latest image`() {
        val msgs = listOf(
            AiWireMessage(AiRole.USER, text = "图1", imageBase64Jpeg = "OLD1"),
            AiWireMessage(AiRole.ASSISTANT, text = "收到1"),
            AiWireMessage(AiRole.USER, text = "图2", imageBase64Jpeg = "NEW2")
        )
        val stripped = AiContextCompactor.stripOldImages(msgs, keepLatestImages = 1)
        assertNull(stripped[0].imageBase64Jpeg)
        assertTrue(stripped[0].text.contains("历史截图已压缩省略"))
        assertEquals("NEW2", stripped[2].imageBase64Jpeg)
    }

    @Test
    fun `never splits assistant tool calls from trailing tool results`() {
        val msgs = listOf(
            AiWireMessage(AiRole.USER, text = "查一下"),
            AiWireMessage(AiRole.ASSISTANT, text = "ok"),
            AiWireMessage(
                AiRole.ASSISTANT,
                text = "",
                toolCalls = listOf(AiToolCall("c1", "list_courses", buildJsonObject {}))
            ),
            AiWireMessage(AiRole.TOOL, text = "r1", toolCallId = "c1", toolName = "list_courses"),
            AiWireMessage(AiRole.TOOL, text = "r2", toolCallId = "c2", toolName = "list_tasks"),
            AiWireMessage(AiRole.ASSISTANT, text = "done"),
            AiWireMessage(AiRole.USER, text = "继续")
        )
        val (dropped, kept) = AiContextCompactor.splitForCompaction(msgs, keepRecentCount = 3)
        // Must not start kept with AiRole.TOOL
        assertFalse(kept.first().role == AiRole.TOOL)
        assertEquals(msgs.size, dropped.size + kept.size)
        assertTrue(kept.any { it.role == AiRole.ASSISTANT && it.toolCalls.isNotEmpty() })
        assertTrue(kept.any { it.role == AiRole.TOOL })
    }

    @Test
    fun `truncates oversized tool output and bounds fallback summary`() {
        val big = "A".repeat(8000)
        val cut = AiContextCompactor.truncateToolPayload(big, maxChars = 1000)
        assertTrue(cut.length < 1100)
        assertTrue(cut.contains("已截断省略"))

        val manyMsgs = (1..40).map { AiWireMessage(AiRole.USER, text = "第${it}条测试消息：修改课程与设置偏好") }
        val summary = AiContextCompactor.buildFallbackSummary("旧摘要", manyMsgs, maxChars = 300)
        assertTrue(summary.length <= 300)

        val tok = AiContextCompactor.estimateTokens("sys", summary, listOf(AiWireMessage(AiRole.USER, "你好世界", imageBase64Jpeg = "abc")))
        assertTrue(tok > 800)
    }

    @Test
    fun `assembles KV-cache-friendly context with invariant system prompt and focus compaction`() {
        val staticSys = "STATIC_SYSTEM_RULES"
        val assembled1 = AiContextCompactor.assembleContextFor(
            staticSystemPrompt = staticSys,
            dynamicRuntimeContext = "日期：2026-12-30\n<scratchpad>待改高数</scratchpad>",
            rawMessages = listOf(
                AiWireMessage(AiRole.USER, text = "你好"),
                AiWireMessage(AiRole.ASSISTANT, text = "您好"),
                AiWireMessage(AiRole.USER, text = "帮我查课表")
            )
        )
        val assembled2 = AiContextCompactor.assembleContextFor(
            staticSystemPrompt = staticSys,
            dynamicRuntimeContext = "日期：2026-12-31\n<conversation_summary>已查</conversation_summary>",
            rawMessages = listOf(
                AiWireMessage(AiRole.USER, text = "你好"),
                AiWireMessage(AiRole.ASSISTANT, text = "您好"),
                AiWireMessage(AiRole.USER, text = "继续")
            )
        )
        // Static system prompt stays byte-for-byte identical across turns for prefix KV cache
        assertEquals(assembled1.staticSystemPrompt, assembled2.staticSystemPrompt)
        assertFalse(assembled1.messages[0].text.contains("<runtime_context>"))
        assertTrue(assembled1.messages.last().text.contains("<scratchpad>待改高数</scratchpad>"))
        assertTrue(assembled1.messages.last().text.endsWith("帮我查课表"))

        val prompt = AiContextCompactor.buildCompactionPrompt("旧摘要", "用户：加考试", "考试时间与教室")
        assertTrue(prompt.contains("旧摘要"))
        assertTrue(prompt.contains("考试时间与教室"))
    }
}
