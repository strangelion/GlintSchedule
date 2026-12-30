package com.glintschedule.app.ai

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlintToolEngineSchemaTest {

    @Test
    fun `exposes 25 unique tools internally while keeping MCP strictly at 20`() {
        val specs = GlintToolSchemas.allSpecs
        assertEquals(25, specs.size)
        assertEquals(specs.size, specs.map { it.name }.toSet().size)

        val openAiAll = GlintToolSchemas.toOpenAiToolsJson(
            allowScreenshots = true,
            allowDeviceControl = true,
            allowScreenControl = true
        )
        val anthropicAll = GlintToolSchemas.toAnthropicToolsJson(
            allowScreenshots = true,
            allowDeviceControl = true,
            allowScreenControl = true
        )
        val openAiDefaultOff = GlintToolSchemas.toOpenAiToolsJson()
        val mcpReadOnly = GlintToolSchemas.toMcpToolsJson(allowWrite = false, allowDelete = false)

        assertEquals(25, openAiAll.size)
        assertEquals(25, anthropicAll.size)
        // Default off: excludes screenshot + device control + screen control (25 - 4 = 21)
        assertEquals(21, openAiDefaultOff.size)
        // Hard security isolation: LAN MCP NEVER sees scratchpad/screenshots/device/screen tools
        assertEquals(20, mcpReadOnly.size)
        val mcpNames = mcpReadOnly.map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        GlintToolSchemas.localOnlyToolNames.forEach { forbidden ->
            assertTrue("MCP must hide $forbidden", forbidden !in mcpNames)
        }

        val upsertMcp = mcpReadOnly.first {
            it.jsonObject["name"]!!.jsonPrimitive.content == "upsert_course"
        }.jsonObject
        assertTrue(upsertMcp["description"]!!.jsonPrimitive.content.contains("只读"))
        assertEquals(false, upsertMcp["annotations"]!!.jsonObject["readOnlyHint"]!!.jsonPrimitive.boolean)

        val deleteMcp = mcpReadOnly.first {
            it.jsonObject["name"]!!.jsonPrimitive.content == "delete_courses"
        }.jsonObject
        assertTrue(deleteMcp["description"]!!.jsonPrimitive.content.contains("禁止远程删除"))
        assertEquals(true, deleteMcp["annotations"]!!.jsonObject["destructiveHint"]!!.jsonPrimitive.boolean)

        val saveMem = GlintToolSchemas.specByName("save_memory")!!
        val saveKeys = saveMem.parametersSchema["properties"]!!.jsonObject.keys
        assertTrue(saveKeys.contains("tags"))
        assertTrue(saveKeys.contains("pinned"))

        val manageMem = GlintToolSchemas.specByName("manage_memory")!!
        val manageKeys = manageMem.parametersSchema["properties"]!!.jsonObject.keys
        assertTrue(manageKeys.contains("query"))
        assertTrue(manageKeys.contains("tag"))
        assertTrue(manageKeys.contains("replaceIds"))
        assertTrue(manageKeys.contains("mergedContent"))
        val actions = manageMem.parametersSchema["properties"]!!.jsonObject["action"]!!.jsonObject["enum"]!!.toString()
        listOf("recall", "update", "delete", "compact", "clear_all").forEach {
            assertTrue("Missing action $it", actions.contains(it))
        }
    }

    @Test
    fun `sanitizes text dates times and hex colors strictly`() {
        assertEquals("高等数学", GlintToolSchemas.sanitizeText("  高等数学\u0000\n\t  "))
        assertEquals("abcde", GlintToolSchemas.sanitizeText("abcdefghij", maxLen = 5))

        assertNotNull(GlintToolSchemas.parseLocalDate("2026-10-01"))
        assertNull(GlintToolSchemas.parseLocalDate("2026/10/01"))

        assertEquals(8 * 60 + 20, GlintToolSchemas.parseTimeMinutes("08:20"))
        assertEquals("08:20", GlintToolSchemas.formatMinutes(8 * 60 + 20))
        assertNull(GlintToolSchemas.parseTimeMinutes("25:00"))
        assertNull(GlintToolSchemas.parseTimeMinutes("08:60"))

        assertEquals("#1D63ED", GlintToolSchemas.normalizeColorHex("#1d63ed"))
        assertEquals("#FFFFFF", GlintToolSchemas.normalizeColorHex("#fff"))
        assertNull(GlintToolSchemas.normalizeColorHex("javascript:alert(1)"))
    }

    @Test
    fun `settings schema supports theme css and never exposes api key or mcp token`() {
        val getSettings = GlintToolSchemas.specByName("get_app_settings")!!
        val updateSettings = GlintToolSchemas.specByName("update_app_settings")!!
        val updateKeys = updateSettings.parametersSchema["properties"]!!.jsonObject.keys
        assertTrue(updateKeys.contains("themeCss"))
        assertTrue(updateKeys.contains("paletteHexes"))
        assertTrue(updateKeys.contains("syncPaletteToCourses"))
        assertTrue(updateKeys.contains("resetThemeCss"))
        assertTrue(updateKeys.none { it.contains("key", true) || it.contains("token", true) || it.contains("secret", true) })
        assertTrue(getSettings.description.lowercase().contains("不含"))

        // Plan / read-only tool filter excludes mutating course/settings tools while keeping read + memory recall + scratchpad
        val roTools = GlintToolSchemas.toOpenAiToolsJson(readOnlyOnly = true)
        assertEquals(8, roTools.size)
        val roNames = roTools.map { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        assertTrue(roNames.contains("list_courses"))
        assertTrue(roNames.contains("manage_memory"))
        assertTrue(roNames.contains("update_scratchpad"))
        assertTrue(!roNames.contains("upsert_course"))
        assertTrue(!roNames.contains("delete_courses"))
        assertTrue(!roNames.contains("control_device"))
        assertTrue(!roNames.contains("screen_control"))
    }
}
