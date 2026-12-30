package com.glintschedule.app.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class CodeBlock(val language: String?, val code: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data class BulletList(val items: List<String>) : MdBlock
    data class OrderedList(val items: List<Pair<String, String>>) : MdBlock
    data class Quote(val lines: List<String>) : MdBlock
    data object Divider : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

/**
 * Pure-Kotlin lightweight Markdown block parser (zero WebView / zero external dependencies).
 * Intentionally omits LaTeX formula rendering to stay fast and lean.
 */
object MarkdownBlockParser {
    private val headingRegex = Regex("^(#{1,4})\\s+(.*)$")
    private val dividerRegex = Regex("^\\s*(?:[-*_]){3,}\\s*$")
    private val bulletRegex = Regex("^\\s*[-*+]\\s+(.*)$")
    private val orderedRegex = Regex("^\\s*(\\d+[.)])\\s+(.*)$")
    private val tableSeparatorRegex = Regex("^\\s*\\|?\\s*:?-+:?\\s*(?:\\|\\s*:?-+:?\\s*)+\\|?\\s*$")

    fun parse(raw: String): List<MdBlock> {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<MdBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block ```lang ... ```
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim().ifEmpty { null }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing fence
                blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // 2. Divider (--- / ***)
            if (dividerRegex.matches(line)) {
                blocks.add(MdBlock.Divider)
                i++
                continue
            }

            // 3. Heading (# .. ####)
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
                i++
                continue
            }

            // 4. Table (header row + | --- | separator row + optional data rows)
            if (line.contains('|') && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1])) {
                val headers = splitTableRow(line)
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && lines[i].trim().isNotEmpty() && lines[i].contains('|')) {
                    val cells = splitTableRow(lines[i])
                    val padded = if (cells.size < headers.size) {
                        cells + List(headers.size - cells.size) { "" }
                    } else cells.take(headers.size)
                    rows.add(padded)
                    i++
                }
                blocks.add(MdBlock.Table(headers, rows))
                continue
            }

            // 5. Quote (> ...)
            if (trimmed.startsWith(">")) {
                val qLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    qLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MdBlock.Quote(qLines))
                continue
            }

            // 6. Bullet list (- / * / +)
            if (bulletRegex.matches(line)) {
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val m = bulletRegex.matchEntire(lines[i]) ?: break
                    items.add(m.groupValues[1].trim())
                    i++
                }
                blocks.add(MdBlock.BulletList(items))
                continue
            }

            // 7. Ordered list (1. / 2))
            if (orderedRegex.matches(line)) {
                val items = mutableListOf<Pair<String, String>>()
                while (i < lines.size) {
                    val m = orderedRegex.matchEntire(lines[i]) ?: break
                    items.add(m.groupValues[1] to m.groupValues[2].trim())
                    i++
                }
                blocks.add(MdBlock.OrderedList(items))
                continue
            }

            // 8. Paragraph (collect contiguous plain lines)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrim = cur.trim()
                if (curTrim.isEmpty() ||
                    curTrim.startsWith("```") ||
                    curTrim.startsWith(">") ||
                    headingRegex.matches(curTrim) ||
                    dividerRegex.matches(cur) ||
                    bulletRegex.matches(cur) ||
                    orderedRegex.matches(cur) ||
                    (cur.contains('|') && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1]))
                ) {
                    break
                }
                paraLines.add(cur)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
            } else {
                // Safety fallback to prevent infinite loops on unexpected input
                blocks.add(MdBlock.Paragraph(line))
                i++
            }
        }
        return blocks
    }

    private fun splitTableRow(line: String): List<String> {
        val cleaned = line.trim().removePrefix("|").removeSuffix("|")
        return cleaned.split('|').map { it.trim() }
    }
}

/**
 * Parses inline Markdown spans (**bold**, __bold__, *italic*, ~~strike~~, `code`, [text](url)).
 * Unclosed markers safely fall back to literal text without dropping characters.
 */
fun buildInlineMarkdown(
    text: String,
    accentColor: Color,
    codeBgColor: Color,
    codeTextColor: Color
): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var i = 0
    val len = text.length

    while (i < len) {
        // Inline code: `code`
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                val startIdx = builder.length
                builder.append(text.substring(i + 1, end))
                builder.addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        background = codeBgColor,
                        color = codeTextColor
                    ),
                    startIdx,
                    builder.length
                )
                i = end + 1
                continue
            }
        }

        // Bold: **text** or __text__
        if (i + 1 < len && (text.startsWith("**", i) || text.startsWith("__", i))) {
            val marker = text.substring(i, i + 2)
            val end = text.indexOf(marker, i + 2)
            if (end > i + 2) {
                val startIdx = builder.length
                val inner = buildInlineMarkdown(text.substring(i + 2, end), accentColor, codeBgColor, codeTextColor)
                builder.append(inner)
                builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold), startIdx, builder.length)
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (i + 1 < len && text.startsWith("~~", i)) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                val startIdx = builder.length
                val inner = buildInlineMarkdown(text.substring(i + 2, end), accentColor, codeBgColor, codeTextColor)
                builder.append(inner)
                builder.addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), startIdx, builder.length)
                i = end + 2
                continue
            }
        }

        // Link: [label](url)
        if (text[i] == '[') {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    val startIdx = builder.length
                    builder.append(label)
                    builder.addStyle(
                        SpanStyle(color = accentColor, textDecoration = TextDecoration.Underline),
                        startIdx,
                        builder.length
                    )
                    i = closeParen + 1
                    continue
                }
            }
        }

        // Italic: *text* (avoid swallowing standalone bullet/multiply *)
        if (text[i] == '*' && i + 1 < len && !text[i + 1].isWhitespace()) {
            val end = text.indexOf('*', i + 1)
            if (end > i + 1 && !text[end - 1].isWhitespace()) {
                val startIdx = builder.length
                builder.append(text.substring(i + 1, end))
                builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, builder.length)
                i = end + 1
                continue
            }
        }

        builder.append(text[i])
        i++
    }
    return builder.toAnnotatedString()
}

@Composable
fun GlintMarkdownText(
    markdown: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val blocks = remember(markdown) { MarkdownBlockParser.parse(markdown) }
    val codeBg = if (colors.isDark) Color(0xFF232B38) else Color(0xFFEEF2F7)
    val inlineCodeText = if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1E40AF)

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> 16.5.sp
                            2 -> 15.5.sp
                            3 -> 14.5.sp
                            else -> 13.5.sp
                        }
                        Text(
                            text = buildInlineMarkdown(block.text, colors.accent, codeBg, inlineCodeText),
                            color = textColor,
                            fontSize = size,
                            fontWeight = FontWeight.Bold,
                            lineHeight = size * 1.35f
                        )
                    }
                    is MdBlock.Paragraph -> {
                        Text(
                            text = buildInlineMarkdown(block.text, colors.accent, codeBg, inlineCodeText),
                            color = textColor,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                    is MdBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { item ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("• ", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp)
                                    Text(
                                        text = buildInlineMarkdown(item, colors.accent, codeBg, inlineCodeText),
                                        color = textColor,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    is MdBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { (marker, item) ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("$marker ", color = colors.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                                    Text(
                                        text = buildInlineMarkdown(item, colors.accent, codeBg, inlineCodeText),
                                        color = textColor,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    is MdBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.cardSubtle)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(colors.accent.copy(alpha = 0.7f))
                            )
                            Text(
                                text = buildInlineMarkdown(block.lines.joinToString("\n"), colors.accent, codeBg, inlineCodeText),
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                    MdBlock.Divider -> {
                        HorizontalDivider(color = colors.border, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    is MdBlock.CodeBlock -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(codeBg)
                                .border(0.7.dp, colors.border, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = block.language ?: "code",
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textMuted
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            clipboard.setPrimaryClip(ClipData.newPlainText("code", block.code))
                                            Toast.makeText(context, "已复制代码", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(GlintIcons.Copy, contentDescription = "复制代码", tint = colors.accent, modifier = Modifier.size(12.dp))
                                    Text("复制", fontSize = 10.5.sp, color = colors.accent, fontWeight = FontWeight.Medium)
                                }
                            }
                            HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 0.6.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = block.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp,
                                    color = textColor
                                )
                            }
                        }
                    }
                    is MdBlock.Table -> {
                        val scroll = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.7.dp, colors.border, RoundedCornerShape(10.dp))
                                .horizontalScroll(scroll)
                        ) {
                            // Header row
                            Row(modifier = Modifier.background(colors.cardSubtle)) {
                                block.headers.forEachIndexed { idx, h ->
                                    Text(
                                        text = buildInlineMarkdown(h, colors.accent, codeBg, inlineCodeText),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        modifier = Modifier
                                            .widthIn(min = 66.dp, max = 160.dp)
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                    if (idx < block.headers.lastIndex) {
                                        Spacer(Modifier.width(0.6.dp).height(26.dp).background(colors.border.copy(alpha = 0.5f)))
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.border, thickness = 0.7.dp)
                            block.rows.forEachIndexed { rIdx, row ->
                                Row {
                                    row.forEachIndexed { cIdx, cell ->
                                        Text(
                                            text = buildInlineMarkdown(cell, colors.accent, codeBg, inlineCodeText),
                                            fontSize = 11.5.sp,
                                            color = textColor,
                                            lineHeight = 16.sp,
                                            modifier = Modifier
                                                .widthIn(min = 66.dp, max = 160.dp)
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                        if (cIdx < row.lastIndex) {
                                            Spacer(Modifier.width(0.6.dp).height(22.dp).background(colors.border.copy(alpha = 0.35f)))
                                        }
                                    }
                                }
                                if (rIdx < block.rows.lastIndex) {
                                    HorizontalDivider(color = colors.border.copy(alpha = 0.5f), thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
