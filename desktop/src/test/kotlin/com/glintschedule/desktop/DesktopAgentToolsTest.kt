package com.glintschedule.desktop

import com.glintschedule.desktop.ai.DesktopAgentTools
import com.glintschedule.desktop.data.DesktopMemoryItem
import com.glintschedule.sync.GlintSyncSnapshot
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopAgentToolsTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun fileScheduleAndMemoryToolsWorkInWorkspace() {
        val ws = tempDir.newFolder("agent_ws")
        var snapshot = GlintSyncSnapshot(deviceId = "test", deviceName = "TestPC")
        var memories = emptyList<DesktopMemoryItem>()

        val tools = DesktopAgentTools(
            getSnapshot = { snapshot },
            updateSnapshot = { snapshot = it },
            getMemories = { memories },
            updateMemories = { memories = it },
            getWorkspaceDir = { ws },
            getSyncStatusSummary = { "ok" }
        )

        // File write / read / edit / list / search
        assertTrue(tools.execute("write_file", buildJsonObject {
            put("path", "todo.md")
            put("content", "第一行\n高数作业\n第三行")
        }).ok)
        val readRes = tools.execute("read_file", buildJsonObject {
            put("path", "todo.md")
            put("startLine", 1)
            put("endLine", 3)
        })
        assertTrue(readRes.ok && readRes.output.contains("高数作业"))
        assertTrue(tools.execute("edit_file", buildJsonObject {
            put("path", "todo.md")
            put("target", "高数作业")
            put("replacement", "高数作业（已完成）")
        }).ok)
        assertTrue(tools.execute("list_dir", JsonObject(emptyMap())).output.contains("todo.md"))
        assertTrue(tools.execute("search_files", buildJsonObject { put("query", "已完成") }).output.contains("todo.md"))

        // Schedule upsert & conflict detection
        assertTrue(tools.execute("upsert_course", buildJsonObject {
            put("name", "高等数学")
            put("dayOfWeek", 1)
            put("startSection", 1)
            put("endSection", 2)
        }).ok)
        assertTrue(tools.execute("upsert_course", buildJsonObject {
            put("name", "线性代数")
            put("dayOfWeek", 1)
            put("startSection", 2)
            put("endSection", 3)
        }).ok)
        val conflictRes = tools.execute("check_schedule_conflicts", JsonObject(emptyMap()))
        assertTrue(conflictRes.ok && conflictRes.output.contains("高等数学") && conflictRes.output.contains("线性代数"))

        // Memory save / search / delete
        assertTrue(tools.execute("save_memory", buildJsonObject {
            put("content", "偏好早上复习高数")
            put("tag", "学习")
        }).ok)
        assertEquals(1, memories.size)
        assertTrue(tools.execute("search_memory", buildJsonObject { put("query", "早上") }).output.contains("高数"))
        assertTrue(tools.execute("delete_memory", buildJsonObject { put("id", JsonPrimitive(memories.first().id)) }).ok)
        assertTrue(memories.isEmpty())
    }
}
