package com.glintschedule.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionStringsAccurately() {
        assertTrue(AppUpdateChecker.compareVersions("v1.4.0", "1.3.0") > 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.3.0", "1.3.0"))
        assertTrue(AppUpdateChecker.compareVersions("1.2.9", "1.3.0") < 0)
        assertTrue(AppUpdateChecker.compareVersions("v1.3.1-beta", "1.3.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("2.0", "1.9.9") > 0)
    }
}
