package com.glintschedule.desktop

import com.glintschedule.desktop.ai.AiReviewPolicy
import com.glintschedule.desktop.ai.DesktopToolRiskClassifier
import com.glintschedule.desktop.ai.ToolRiskLevel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopRiskPolicyTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun autoRiskAllowsReadsAndScheduleWritesButFlagsOsAndShell() {
        val ws = tempDir.newFolder("ws")

        val readRes = DesktopToolRiskClassifier.classify("list_courses", JsonObject(emptyMap()), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.READ_ONLY, readRes.level)
        assertFalse(readRes.requiresApproval)

        val schedWrite = DesktopToolRiskClassifier.classify("upsert_course", JsonObject(mapOf("name" to JsonPrimitive("高数"))), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.SCHEDULE_WRITE, schedWrite.level)
        assertFalse(schedWrite.requiresApproval)

        val wsWrite = DesktopToolRiskClassifier.classify("write_file", JsonObject(mapOf("path" to JsonPrimitive("notes.txt"))), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.MODERATE_OS, wsWrite.level)
        assertTrue(wsWrite.requiresApproval)

        val outsideWrite = DesktopToolRiskClassifier.classify("write_file", JsonObject(mapOf("path" to JsonPrimitive(tempDir.root.resolve("outside.txt").absolutePath))), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.HIGH_RISK, outsideWrite.level)
        assertTrue(outsideWrite.requiresApproval)

        val benignShell = DesktopToolRiskClassifier.classify("run_shell", JsonObject(mapOf("command" to JsonPrimitive("git status"))), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.MODERATE_OS, benignShell.level)
        assertTrue(benignShell.requiresApproval)

        val dangerousShell = DesktopToolRiskClassifier.classify("run_shell", JsonObject(mapOf("command" to JsonPrimitive("rm -rf /tmp/foo"))), AiReviewPolicy.AUTO_RISK, ws)
        assertEquals(ToolRiskLevel.HIGH_RISK, dangerousShell.level)
        assertTrue(dangerousShell.requiresApproval)
    }

    @Test
    fun manualAllRequiresApprovalForEverythingAndNoneSkipsEverything() {
        val ws = tempDir.newFolder("ws2")
        val readManual = DesktopToolRiskClassifier.classify("list_courses", JsonObject(emptyMap()), AiReviewPolicy.MANUAL_ALL, ws)
        assertTrue(readManual.requiresApproval)

        val dangerousNone = DesktopToolRiskClassifier.classify("run_shell", JsonObject(mapOf("command" to JsonPrimitive("Remove-Item -Recurse foo"))), AiReviewPolicy.NONE_UNRESTRICTED, ws)
        assertEquals(ToolRiskLevel.HIGH_RISK, dangerousNone.level)
        assertFalse(dangerousNone.requiresApproval)
    }
}
