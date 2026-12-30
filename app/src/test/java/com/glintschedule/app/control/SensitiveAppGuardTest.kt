package com.glintschedule.app.control

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveAppGuardTest {

    @Test
    fun `blocks payment banking password manager and installer packages`() {
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.eg.android.AlipayGphone"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.icbc"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("cmb.pb"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.unionpay"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.x8bit.bitwarden"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.agilebits.onepassword"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.google.android.apps.authenticator2"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.android.permissioncontroller"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.miui.packageinstaller"))
        assertTrue(SensitiveAppGuard.isSensitivePackage("com.android.mms"))
    }

    @Test
    fun `allows normal apps but blocks sensitive payment screens inside them`() {
        assertFalse(SensitiveAppGuard.isSensitivePackage("com.glintschedule.app"))
        assertFalse(SensitiveAppGuard.isSensitivePackage("com.chaoxing.mobile"))
        assertFalse(SensitiveAppGuard.isSensitivePackage("com.tencent.mm"))

        assertFalse(
            SensitiveAppGuard.isSensitiveScreenContent(
                "com.tencent.mm",
                listOf("教务通知群", "明天上午十点补课")
            )
        )
        assertTrue(
            SensitiveAppGuard.isSensitiveScreenContent(
                "com.tencent.mm",
                listOf("微信支付", "请输入支付密码", "转账金额 ¥100")
            )
        )
        assertTrue(
            SensitiveAppGuard.isSensitiveScreenContent(
                "com.example.chat",
                listOf("您的短信验证码是 123456")
            )
        )
    }
}
