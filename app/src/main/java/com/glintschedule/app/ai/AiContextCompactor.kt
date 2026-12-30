package com.glintschedule.app.ai

import kotlin.math.ceil

/**
 * Pure-Kotlin context compaction helpers keeping multi-turn AI conversations small,
 * fast, and token-bounded without breaking tool_calls <-> tool_result pairing.
 */
object AiContextCompactor {
    const val DEFAULT_AUTO_COMPACT_MESSAGES = 16
    const val DEFAULT_AUTO_COMPACT_TOKENS = 6000
    const val DEFAULT_KEEP_RECENT = 6
    const val DEFAULT_MAX_TOOL_CHARS = 6000
    const val DEFAULT_MAX_SUMMARY_CHARS = 800

    /** Fast local heuristic token estimator (CJK/non-ASCII ~0.7 tok/char, ASCII ~0.25 tok/char). */
    fun estimateTokens(
        systemPrompt: String,
        rollingSummary: String,
        messages: List<AiWireMessage>
    ): Int {
        var total = estimateTextTokens(systemPrompt) + estimateTextTokens(rollingSummary)
        for (m in messages) {
            total += 4 // message role/envelope overhead
            total += estimateTextTokens(m.text)
            if (!m.reasoningContent.isNullOrEmpty()) total += estimateTextTokens(m.reasoningContent)
            if (!m.imageBase64Jpeg.isNullOrBlank()) total += 800 // approximate vision patch cost
            for (tc in m.toolCalls) {
                total += estimateTextTokens(tc.name) + estimateTextTokens(tc.arguments.toString()) + 6
            }
        }
        return total
    }

    fun estimateTextTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var nonAscii = 0
        var ascii = 0
        for (ch in text) {
            if (ch.code > 127) nonAscii++ else ascii++
        }
        return ceil(nonAscii * 0.7 + ascii * 0.25).toInt()
    }

    /**
     * Strips base64 JPEG payloads from older user turns so repeated screenshot chats
     * don't re-upload megabytes on every turn. Keeps only the newest `keepLatestImages`.
     */
    fun stripOldImages(
        messages: List<AiWireMessage>,
        keepLatestImages: Int = 1
    ): List<AiWireMessage> {
        var remaining = keepLatestImages.coerceAtLeast(0)
        val result = messages.toMutableList()
        for (i in result.indices.reversed()) {
            val m = result[i]
            if (!m.imageBase64Jpeg.isNullOrBlank()) {
                if (remaining > 0) {
                    remaining--
                } else {
                    val marker = "[历史截图已压缩省略]"
                    val newText = if (m.text.isBlank()) marker else "${m.text}\n$marker"
                    result[i] = m.copy(text = newText, imageBase64Jpeg = null)
                }
            }
        }
        return result
    }

    /** Bounds oversized tool outputs (e.g., large course JSON dumps) to avoid blowing context. */
    fun truncateToolPayload(raw: String, maxChars: Int = DEFAULT_MAX_TOOL_CHARS): String {
        if (raw.length <= maxChars) return raw
        val omitted = raw.length - maxChars
        return raw.take(maxChars) + "\n...(内容过长，已截断省略 $omitted 字符)"
    }

    /**
     * Splits messages into (droppedOld, keptRecent) while NEVER splitting an
     * ASSISTANT(toolCalls) message away from its immediately following TOOL messages.
     */
    fun splitForCompaction(
        messages: List<AiWireMessage>,
        keepRecentCount: Int = DEFAULT_KEEP_RECENT
    ): Pair<List<AiWireMessage>, List<AiWireMessage>> {
        if (messages.size <= keepRecentCount) return emptyList<AiWireMessage>() to messages
        var splitIdx = (messages.size - keepRecentCount).coerceAtLeast(0)

        // Advance splitIdx backwards if it lands in the middle of a TOOL response run
        while (splitIdx > 0 && messages[splitIdx].role == AiRole.TOOL) {
            splitIdx--
        }
        // If we pulled splitIdx back to an ASSISTANT with toolCalls, keep that pair together in keptRecent
        if (splitIdx == 0) return emptyList<AiWireMessage>() to messages
        return messages.subList(0, splitIdx) to messages.subList(splitIdx, messages.size)
    }

    /** Builds the compact transcript passed to the LLM when generating a rolling summary. */
    fun formatMessagesForSummary(messages: List<AiWireMessage>, maxChars: Int = 4000): String {
        val sb = StringBuilder()
        for (m in messages) {
            val line = when (m.role) {
                AiRole.USER -> "用户：${m.text.replace('\n', ' ').take(180)}"
                AiRole.ASSISTANT -> {
                    val toolNote = if (m.toolCalls.isNotEmpty()) {
                        " [调用工具: ${m.toolCalls.joinToString(",") { it.name }}]"
                    } else ""
                    "助手：${m.text.replace('\n', ' ').take(180)}$toolNote"
                }
                AiRole.TOOL -> "工具结果(${m.toolName.orEmpty()})：${m.text.replace('\n', ' ').take(140)}"
            }
            if (sb.length + line.length + 1 > maxChars) break
            sb.appendLine(line)
        }
        return sb.toString().trim()
    }

    /** Deterministic offline fallback summary bounded to DEFAULT_MAX_SUMMARY_CHARS. */
    fun buildFallbackSummary(
        existingSummary: String,
        dropped: List<AiWireMessage>,
        maxChars: Int = DEFAULT_MAX_SUMMARY_CHARS
    ): String {
        val lines = mutableListOf<String>()
        if (existingSummary.isNotBlank()) {
            lines.add(existingSummary.trim().take(maxChars / 2))
        }
        for (m in dropped) {
            when (m.role) {
                AiRole.USER -> {
                    val t = m.text.replace('\n', ' ').trim().take(60)
                    if (t.isNotEmpty()) lines.add("· 用户：$t")
                }
                AiRole.ASSISTANT -> {
                    if (m.toolCalls.isNotEmpty()) {
                        lines.add("· 已调用：${m.toolCalls.joinToString(",") { it.name }}")
                    }
                    val t = m.text.replace('\n', ' ').trim().take(60)
                    if (t.isNotEmpty()) lines.add("· 助手：$t")
                }
                AiRole.TOOL -> Unit
            }
        }
        val merged = lines.joinToString("\n")
        return if (merged.length <= maxChars) merged else merged.takeLast(maxChars)
    }

    fun shouldAutoCompact(
        autoCompactEnabled: Boolean,
        messageCount: Int,
        estimatedTokens: Int
    ): Boolean = autoCompactEnabled && (
        messageCount > DEFAULT_AUTO_COMPACT_MESSAGES ||
            estimatedTokens > DEFAULT_AUTO_COMPACT_TOKENS
    )

    data class AssembledContext(
        val staticSystemPrompt: String,
        val messages: List<AiWireMessage>
    )

    /**
     * DeepSeek Harness / Pi inspired KV-cache-friendly context assembly:
     * Keeps `staticSystemPrompt` 100% invariant across turns (maximizing prefix KV-cache hit rate),
     * and injects volatile runtime state (today, pinned memory, memory index, scratchpad, summary,
     * plan mode) right into the tail USER turn instead of mutating Token 0.
     */
    fun assembleContextFor(
        staticSystemPrompt: String,
        dynamicRuntimeContext: String,
        rawMessages: List<AiWireMessage>
    ): AssembledContext {
        val ctx = dynamicRuntimeContext.trim()
        if (ctx.isEmpty()) {
            return AssembledContext(staticSystemPrompt = staticSystemPrompt, messages = rawMessages)
        }
        val block = "<runtime_context>\n$ctx\n</runtime_context>"
        val copy = rawMessages.toMutableList()
        val lastUserIdx = copy.indexOfLast { it.role == AiRole.USER }
        if (lastUserIdx >= 0) {
            val target = copy[lastUserIdx]
            val merged = if (target.text.isBlank()) block else "$block\n\n${target.text}"
            copy[lastUserIdx] = target.copy(text = merged)
        } else {
            copy.add(0, AiWireMessage(role = AiRole.USER, text = block))
        }
        return AssembledContext(staticSystemPrompt = staticSystemPrompt, messages = copy)
    }

    /** Builds a focus-guided compaction prompt (supports `/compact <focus>`). */
    fun buildCompactionPrompt(
        existingSummary: String,
        transcript: String,
        focusInstruction: String? = null
    ): String = buildString {
        if (existingSummary.isNotBlank()) {
            appendLine("旧摘要：")
            appendLine(existingSummary.trim())
            appendLine()
        }
        val focus = focusInstruction?.trim().orEmpty()
        if (focus.isNotEmpty()) {
            appendLine("请将以下历史对话压缩为不超过 300 字的中文要点摘要，特别重点保留：$focus。同时保留已修改的课程/日期/设置结果与关键 ID，不要客套：")
        } else {
            appendLine("请将以下历史对话压缩为不超过 300 字的中文要点摘要，保留已修改的课程/日期/设置结果、关键 ID 与用户偏好，不要客套：")
        }
        append(transcript)
    }
}
