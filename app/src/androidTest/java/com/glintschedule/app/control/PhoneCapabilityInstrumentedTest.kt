package com.glintschedule.app.control

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.ai.AiChatSession
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.GlintToolSchemas
import com.glintschedule.app.ai.ToolCaller
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneCapabilityInstrumentedTest {
    private val tag = "GlintPhoneCapTest"

    private fun app(): GlintScheduleApp =
        ApplicationProvider.getApplicationContext<Context>() as GlintScheduleApp

    @Test
    fun mcpCallerHardBlockedFromAllPhoneCapabilities(): Unit = runBlocking {
        val app = app()
        val prevShot = AiMcpPrefs.aiAllowReadScreenshots.value
        val prevDev = AiMcpPrefs.aiAllowDeviceControl.value
        val prevScr = AiMcpPrefs.aiAllowScreenControl.value
        try {
            AiMcpPrefs.setAiAllowReadScreenshots(app, true)
            AiMcpPrefs.setAiAllowDeviceControl(app, true)
            AiMcpPrefs.setAiAllowScreenControl(app, true)

            val engine = app.container.toolEngine
            for (toolName in GlintToolSchemas.localOnlyToolNames) {
                val res = engine.execute(
                    toolName = toolName,
                    args = buildJsonObject {},
                    caller = ToolCaller.LAN_MCP,
                    mcpAllowWrite = true,
                    mcpAllowDelete = true
                )
                assertFalse("LAN_MCP must be blocked from $toolName", res.ok)
                assertTrue("Expected security block msg for $toolName: ${res.summary}", res.summary.contains("安全拦截"))
                Log.i(tag, "MCP_BLOCKED $toolName -> ${res.summary}")
            }
        } finally {
            AiMcpPrefs.setAiAllowReadScreenshots(app, prevShot)
            AiMcpPrefs.setAiAllowDeviceControl(app, prevDev)
            AiMcpPrefs.setAiAllowScreenControl(app, prevScr)
        }
    }

    @Test
    fun defaultOffSwitchesBlockInAppPhoneTools(): Unit = runBlocking {
        val app = app()
        val prevShot = AiMcpPrefs.aiAllowReadScreenshots.value
        val prevDev = AiMcpPrefs.aiAllowDeviceControl.value
        val prevScr = AiMcpPrefs.aiAllowScreenControl.value
        try {
            AiMcpPrefs.setAiAllowReadScreenshots(app, false)
            AiMcpPrefs.setAiAllowDeviceControl(app, false)
            AiMcpPrefs.setAiAllowScreenControl(app, false)

            val engine = app.container.toolEngine
            val r1 = engine.execute("list_recent_screenshots", buildJsonObject {}, ToolCaller.IN_APP_AI)
            val r2 = engine.execute("read_screenshot", buildJsonObject {}, ToolCaller.IN_APP_AI)
            val r3 = engine.execute("control_device", buildJsonObject { put("action", "set_audio"); put("audioMode", "VIBRATE") }, ToolCaller.IN_APP_AI)
            val r4 = engine.execute("screen_control", buildJsonObject { put("action", "inspect_ui") }, ToolCaller.IN_APP_AI)

            assertFalse(r1.ok); assertFalse(r2.ok); assertFalse(r3.ok); assertFalse(r4.ok)
            Log.i(tag, "DEFAULT_OFF_OK: ${r1.summary} | ${r3.summary} | ${r4.summary}")
        } finally {
            AiMcpPrefs.setAiAllowReadScreenshots(app, prevShot)
            AiMcpPrefs.setAiAllowDeviceControl(app, prevDev)
            AiMcpPrefs.setAiAllowScreenControl(app, prevScr)
        }
    }

    @Test
    fun screenshotReaderListsAndEncodesRealScreenshotsOnPhone(): Unit = runBlocking {
        val app = app()
        val prevShot = AiMcpPrefs.aiAllowReadScreenshots.value
        try {
            AiMcpPrefs.setAiAllowReadScreenshots(app, true)
            val hasPerm = DeviceScreenshotReader.hasPermission(app)
            Log.i(tag, "SCREENSHOT_PERM=$hasPerm")
            val engine = app.container.toolEngine
            val listRes = engine.execute("list_recent_screenshots", buildJsonObject { put("limit", 3) }, ToolCaller.IN_APP_AI)
            if (!hasPerm) {
                assertFalse(listRes.ok)
                Log.i(tag, "SCREENSHOT_SKIPPED_NO_PERM: ${listRes.summary}")
                return@runBlocking
            }

            assertTrue("list_recent_screenshots failed: ${listRes.summary}", listRes.ok)
            val arr = listRes.dataJson.jsonArray
            Log.i(tag, "SCREENSHOT_COUNT=${arr.size}")
            if (arr.isNotEmpty()) {
                val readRes = engine.execute("read_screenshot", buildJsonObject {}, ToolCaller.IN_APP_AI)
                assertTrue("read_screenshot failed: ${readRes.summary}", readRes.ok)
                val img = readRes.attachedImage
                assertNotNull(img)
                assertTrue(img!!.width <= 1440 && img.height <= 1440)
                Log.i(tag, "SCREENSHOT_READ_OK: ${readRes.summary} | ${img.jpegBytes.size / 1024}KB")
            } else {
                Log.i(tag, "SCREENSHOT_NONE_FOUND_IN_ALBUM")
            }
        } finally {
            AiMcpPrefs.setAiAllowReadScreenshots(app, prevShot)
        }
    }

    @Test
    fun deviceControlAudioAndSensitiveBlocklistOnPhone(): Unit = runBlocking {
        val app = app()
        val prevDev = AiMcpPrefs.aiAllowDeviceControl.value
        val audioMgr = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val origRinger = audioMgr.ringerMode
        try {
            AiMcpPrefs.setAiAllowDeviceControl(app, true)
            val engine = app.container.toolEngine

            // 1. Safe vibrate toggle and immediate restore
            val vibRes = engine.execute(
                "control_device",
                buildJsonObject { put("action", "set_audio"); put("audioMode", "VIBRATE") },
                ToolCaller.IN_APP_AI
            )
            assertTrue("set_audio VIBRATE failed: ${vibRes.summary}", vibRes.ok)
            assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioMgr.ringerMode)
            Log.i(tag, "DEVICE_AUDIO_VIBRATE_OK: ${vibRes.summary}")

            // Restore immediately
            audioMgr.ringerMode = origRinger
            Log.i(tag, "DEVICE_AUDIO_RESTORED: ringerMode=$origRinger")

            // 2. Hard block launching sensitive banking/payment app
            val blockRes = engine.execute(
                "control_device",
                buildJsonObject { put("action", "open_app"); put("app", "com.eg.android.AlipayGphone") },
                ToolCaller.IN_APP_AI
            )
            assertFalse("Alipay launch must be blocked", blockRes.ok)
            assertTrue(blockRes.summary.contains("安全拦截"))
            Log.i(tag, "SENSITIVE_BLOCK_OK: ${blockRes.summary}")

            // 3. Launching GlintSchedule itself succeeds
            val openSelf = engine.execute(
                "control_device",
                buildJsonObject { put("action", "open_app"); put("app", "com.glintschedule.app") },
                ToolCaller.IN_APP_AI
            )
            assertTrue("open_app self failed: ${openSelf.summary}", openSelf.ok)
            Log.i(tag, "OPEN_SELF_OK: ${openSelf.summary}")
        } finally {
            runCatching { audioMgr.ringerMode = origRinger }
            AiMcpPrefs.setAiAllowDeviceControl(app, prevDev)
        }
    }

    @Test
    fun accessibilityScreenControlAndEmergencyStop(): Unit = runBlocking {
        val app = app()
        val prevScr = AiMcpPrefs.aiAllowScreenControl.value
        try {
            AiMcpPrefs.setAiAllowScreenControl(app, true)
            GlintAccessibilityRuntime.clearEmergencyStop()
            val engine = app.container.toolEngine
            val connected = GlintAccessibilityRuntime.connected.value
            Log.i(tag, "A11Y_CONNECTED=$connected")

            if (!connected) {
                val res = engine.execute("screen_control", buildJsonObject { put("action", "inspect_ui") }, ToolCaller.IN_APP_AI)
                assertFalse(res.ok)
                assertTrue(res.summary.contains("未连接"))
                Log.i(tag, "A11Y_NOT_CONNECTED_GRACEFUL: ${res.summary}")

                GlintAccessibilityRuntime.emergencyStop()
                val stopRes = engine.execute("screen_control", buildJsonObject { put("action", "inspect_ui") }, ToolCaller.IN_APP_AI)
                assertFalse(stopRes.ok)
                assertTrue(stopRes.summary.contains("紧急停止"))
                Log.i(tag, "A11Y_EMERGENCY_STOP_OK: ${stopRes.summary}")
                return@runBlocking
            }

            // If user manually enabled accessibility service, run real inspect/capture/ripple/swipe FX + stop!
            val inspect = engine.execute("screen_control", buildJsonObject { put("action", "inspect_ui") }, ToolCaller.IN_APP_AI)
            Log.i(tag, "A11Y_INSPECT: ok=${inspect.ok} | ${inspect.summary}")
            val capture = engine.execute("screen_control", buildJsonObject { put("action", "capture_screen") }, ToolCaller.IN_APP_AI)
            Log.i(tag, "A11Y_CAPTURE: ok=${capture.ok} | ${capture.summary} | bytes=${capture.attachedImage?.jpegBytes?.size ?: 0}")
            val tap = engine.execute("screen_control", buildJsonObject { put("action", "tap"); put("x", 540); put("y", 1100) }, ToolCaller.IN_APP_AI)
            Log.i(tag, "A11Y_TAP_RIPPLE: ok=${tap.ok} | ${tap.summary}")
            delay(450)
            val swipe = engine.execute(
                "screen_control",
                buildJsonObject {
                    put("action", "swipe"); put("x", 540); put("y", 1400); put("x2", 540); put("y2", 900); put("durationMs", 360)
                },
                ToolCaller.IN_APP_AI
            )
            Log.i(tag, "A11Y_SWIPE_TRAIL: ok=${swipe.ok} | ${swipe.summary}")

            GlintAccessibilityRuntime.emergencyStop()
            val blockedAfterStop = engine.execute("screen_control", buildJsonObject { put("action", "inspect_ui") }, ToolCaller.IN_APP_AI)
            assertFalse(blockedAfterStop.ok)
            assertTrue(blockedAfterStop.summary.contains("紧急停止"))
            Log.i(tag, "A11Y_EMERGENCY_STOP_OK: ${blockedAfterStop.summary}")
        } finally {
            GlintAccessibilityRuntime.clearEmergencyStop()
            AiMcpPrefs.setAiAllowScreenControl(app, prevScr)
        }
    }

    @Test
    fun aiSessionsStoredStrictlyInsideAppPrivateDir() {
        val app = app()
        val testId = "test_private_dir_check"
        try {
            AiMcpPrefs.saveSession(
                app,
                AiChatSession(
                    id = testId,
                    title = "私有目录校验",
                    updatedAtMs = System.currentTimeMillis(),
                    scratchpad = "ok"
                )
            )
            val privateFile = File(app.filesDir, "ai_agent/sessions.json")
            assertTrue("Expected private session file at ${privateFile.absolutePath}", privateFile.exists())
            assertTrue(privateFile.readText(Charsets.UTF_8).contains(testId))
            Log.i(tag, "PRIVATE_DIR_OK: ${privateFile.absolutePath} (${privateFile.length()} bytes)")
        } finally {
            AiMcpPrefs.deleteSession(app, testId)
        }
    }
}
