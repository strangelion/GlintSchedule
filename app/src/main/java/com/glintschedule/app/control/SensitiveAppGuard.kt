package com.glintschedule.app.control

/**
 * Pure-Kotlin security guard blocking AI screen reading, screenshots, and accessibility
 * gesture injection on payment, banking, password manager, 2FA, lockscreen, SMS OTP,
 * and system permission/installer screens.
 */
object SensitiveAppGuard {
    private val exactSensitivePackages = setOf(
        "com.eg.android.alipaygphone",
        "com.unionpay",
        "com.unionpay.tsmservice",
        "com.finshell.wallet",
        "com.mipay.wallet",
        "com.huawei.wallet",
        "com.nearme.wallet",
        "com.vivo.wallet",
        "com.samsung.android.spay",
        "com.google.android.apps.walletnfcrel",
        "com.paypal.android.p2pmobile",
        "com.icbc",
        "com.chinamworld.main",
        "com.chinamworld.bocmbci",
        "cmb.pb",
        "com.android.bankabc",
        "com.bankcomm.bankcomm",
        "com.cgbchina.xpt",
        "com.citiccard.mobilebank",
        "com.pingan.paces.ccms",
        "com.spdbccc.app",
        "com.agilebits.onepassword",
        "com.x8bit.bitwarden",
        "keepass2android.keepass2android",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.keyguard",
        "com.android.mms",
        "com.google.android.apps.messaging"
    )

    private val sensitivePackageKeywords = listOf(
        "bank", "wallet", "alipay", "unionpay", "icbc", "cmb.", "ccb",
        "1password", "bitwarden", "keepass", "authenticator", "password",
        "keyguard", "packageinstaller", "permissioncontroller", "biometric", "credential"
    )

    private val sensitiveScreenKeywords = listOf(
        "支付密码", "输入密码", "确认支付", "转账金额", "立即付款",
        "付款码", "收款码", "银行卡", "信用卡", "安全键盘",
        "指纹支付", "面容支付", "验证码", "一次性密码", "解锁屏幕",
        "pay password", "enter password", "confirm payment", "verification code",
        "one-time password", "card number", "cvv"
    )

    fun isSensitivePackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return false
        if (pkg in exactSensitivePackages) return true
        return sensitivePackageKeywords.any { pkg.contains(it) }
    }

    /**
     * Checks both the foreground package name and visible screen texts (catching in-app
     * payment sheets such as WeChat Pay inside `com.tencent.mm`).
     */
    fun isSensitiveScreenContent(packageName: String?, visibleTexts: List<String>): Boolean {
        if (isSensitivePackage(packageName)) return true
        if (visibleTexts.isEmpty()) return false
        val joined = visibleTexts.joinToString("\n").lowercase()
        return sensitiveScreenKeywords.any { joined.contains(it.lowercase()) }
    }

    fun explainBlock(packageName: String?): String =
        if (!packageName.isNullOrBlank()) {
            "安全拦截：已禁止 AI 读取或操作敏感应用/支付密码界面（$packageName）"
        } else {
            "安全拦截：检测到支付、密码或验证码等敏感界面，已拒绝读取与操控"
        }
}
