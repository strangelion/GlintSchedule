package com.glintschedule.app.engine

import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.model.FreezerBackend
import com.glintschedule.app.model.HailPostAction
import com.glintschedule.app.model.HailPreAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.ui.schedule.resolveVisibleWeekDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFreezerBridgeTest {

    @Test
    fun `validates android package names strictly to prevent shell injection`() {
        assertTrue(AppFreezerBridge.isValidAndroidPackageName("com.chaoxing.mobile"))
        assertTrue(AppFreezerBridge.isValidAndroidPackageName("web1n.stopapp"))
        assertTrue(AppFreezerBridge.isValidAndroidPackageName("github.tornaco.android.thanos.pro"))

        assertFalse(AppFreezerBridge.isValidAndroidPackageName(""))
        assertFalse(AppFreezerBridge.isValidAndroidPackageName("singleword"))
        assertFalse(AppFreezerBridge.isValidAndroidPackageName("com.foo; rm -rf /"))
        assertFalse(AppFreezerBridge.isValidAndroidPackageName("com.foo && id"))
        assertFalse(AppFreezerBridge.isValidAndroidPackageName("../etc/passwd"))
        assertFalse(AppFreezerBridge.isValidAndroidPackageName("123.bad.pkg"))
    }

    @Test
    fun `round trips freezer backend and decodes legacy json safely to AUTO`() {
        val pre = PreClassActionConfig(
            freezerBackend = FreezerBackend.ICEBOX,
            hailAction = HailPreAction.LAUNCH_PACKAGE,
            hailTargetPackage = "com.chaoxing.mobile"
        )
        val post = PostClassActionConfig(
            freezerBackend = FreezerBackend.BLACKROOM,
            hailAction = HailPostAction.FREEZE_PACKAGE,
            hailTargetPackage = "com.chaoxing.mobile"
        )
        val decodedPre = AutomationRuleResolver.decodePre(AutomationRuleResolver.encodePre(pre))
        val decodedPost = AutomationRuleResolver.decodePost(AutomationRuleResolver.encodePost(post))
        assertEquals(FreezerBackend.ICEBOX, decodedPre.freezerBackend)
        assertEquals(FreezerBackend.BLACKROOM, decodedPost.freezerBackend)

        // Legacy saved config without freezerBackend field
        val legacyJson = """{"enableReminder":true,"hailAction":"UNFREEZE_PACKAGE"}"""
        val legacyDecoded = AutomationRuleResolver.decodePre(legacyJson)
        assertEquals(FreezerBackend.AUTO, legacyDecoded.freezerBackend)
        assertEquals(HailPreAction.UNFREEZE_PACKAGE, legacyDecoded.hailAction)
    }

    @Test
    fun `resolves visible week days with independent weekend toggles and auto hide`() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), resolveVisibleWeekDays(true, true, false, emptySet()))
        assertEquals(listOf(1, 2, 3, 4, 5, 7), resolveVisibleWeekDays(false, true, false, setOf(6)))
        assertEquals(listOf(1, 2, 3, 4, 5, 6), resolveVisibleWeekDays(true, false, false, setOf(7)))
        assertEquals(listOf(1, 2, 3, 4, 5), resolveVisibleWeekDays(false, false, false, setOf(6, 7)))

        // Auto-hide empty weekend
        assertEquals(listOf(1, 2, 3, 4, 5), resolveVisibleWeekDays(true, true, true, setOf(1, 3)))
        assertEquals(listOf(1, 2, 3, 4, 5, 6), resolveVisibleWeekDays(true, true, true, setOf(1, 6)))
        assertEquals(listOf(1, 2, 3, 4, 5, 7), resolveVisibleWeekDays(true, true, true, setOf(2, 7)))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), resolveVisibleWeekDays(true, true, true, setOf(6, 7)))
        assertEquals(listOf(1, 2, 3, 4, 5), resolveVisibleWeekDays(false, true, true, setOf(6)))
    }
}
