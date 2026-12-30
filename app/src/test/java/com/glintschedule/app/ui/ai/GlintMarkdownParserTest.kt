package com.glintschedule.app.ui.ai

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlintMarkdownParserTest {

    @Test
    fun `parses heading paragraph divider lists quote code and table`() {
        val sample = """
            # 今日课表

            以下是你的安排：

            | 时间 | 课程 | 教室 |
            | --- | --- | --- |
            | 08:20 | 高等数学 | 教三-204 |
            | 10:15 | 光电子学 | 教七-110 |

            - **记得带课本**
            - `实验报告` 提交

            1. 上午去教室
            2. 课后打卡

            > 提示：今日无调休

            ---

            ```css
            :root {
              --accent: #5B7C99;
            }
            ```
        """.trimIndent()

        val blocks = MarkdownBlockParser.parse(sample)
        assertTrue(blocks[0] is MdBlock.Heading)
        assertEquals(1, (blocks[0] as MdBlock.Heading).level)
        assertEquals("今日课表", (blocks[0] as MdBlock.Heading).text)

        assertTrue(blocks[1] is MdBlock.Paragraph)

        val table = blocks[2] as MdBlock.Table
        assertEquals(listOf("时间", "课程", "教室"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals("高等数学", table.rows[0][1])

        val bullet = blocks[3] as MdBlock.BulletList
        assertEquals(2, bullet.items.size)

        val ordered = blocks[4] as MdBlock.OrderedList
        assertEquals("1.", ordered.items[0].first)
        assertEquals("课后打卡", ordered.items[1].second)

        val quote = blocks[5] as MdBlock.Quote
        assertEquals(listOf("提示：今日无调休"), quote.lines)

        assertTrue(blocks[6] is MdBlock.Divider)

        val code = blocks[7] as MdBlock.CodeBlock
        assertEquals("css", code.language)
        assertTrue(code.code.contains("--accent: #5B7C99;"))
    }

    @Test
    fun `handles unclosed code fence safely`() {
        val raw = "```json\n{\"ok\":true}"
        val blocks = MarkdownBlockParser.parse(raw)
        assertEquals(1, blocks.size)
        val code = blocks[0] as MdBlock.CodeBlock
        assertEquals("json", code.language)
        assertEquals("{\"ok\":true}", code.code)
    }

    @Test
    fun `formats inline markdown and falls back safely on unclosed markers`() {
        val formatted = buildInlineMarkdown(
            "这是 **加粗**、`代码`、*斜体*、~~删除~~ 和 [链接](https://example.com)",
            accentColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.DarkGray
        )
        assertEquals("这是 加粗、代码、斜体、删除 和 链接", formatted.text)
        assertTrue(formatted.spanStyles.isNotEmpty())

        val unclosed = buildInlineMarkdown(
            "保留 * 未闭合 ** 符号 ` 不吞字",
            accentColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.DarkGray
        )
        assertEquals("保留 * 未闭合 ** 符号 ` 不吞字", unclosed.text)
    }

    @Test
    fun `pads short table rows to header column count`() {
        val raw = """
            | A | B | C |
            | --- | --- | --- |
            | 1 | 2 |
        """.trimIndent()
        val table = MarkdownBlockParser.parse(raw).first() as MdBlock.Table
        assertEquals(listOf("1", "2", ""), table.rows[0])
    }
}
