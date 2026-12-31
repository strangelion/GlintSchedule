package com.glintschedule.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class AudioAction(val label: String) {
    NONE("不改变"),
    SILENT("静音"),
    VIBRATE("震动"),
    DND_PRIORITY("勿扰（仅重要通知）"),
    DND_TOTAL_SILENCE("勿扰（完全静音）")
}

@Serializable
enum class NetworkAction(val label: String) {
    NONE("无快捷操作"),
    OPEN_INTERNET_PANEL("快捷打开网络/Wi-Fi面板"),
    OPEN_BLUETOOTH_SETTINGS("快捷打开蓝牙设置")
}

@Serializable
enum class AppLaunchMode(val label: String) {
    NOTIFICATION_ACTION("通知栏按钮一键打开"),
    AUTO_LAUNCH_IF_PERMITTED("有悬浮窗权限时自动拉起")
}

@Serializable
enum class TriggerTiming(val label: String) {
    AT_REMINDER("课前提醒时执行"),
    AT_CLASS_START("正式上课时执行")
}

@Serializable
enum class TaskTriggerPhase(val label: String) {
    PRE_CLASS("课前准备"),
    POST_CLASS("课后作业"),
    GENERAL("常规待办")
}

@Serializable
enum class FreezerBackend(
    val label: String,
    val packageName: String?,
    val shortDesc: String
) {
    AUTO("自动匹配", null, "按 雹→小黑屋→冰箱→空调狗→炼妖壶→灭霸→黑阈 自动调用"),
    HAIL("雹 (Hail)", "com.aistra.hail", "支持单应用解冻/启动/冻结、标签与自动冻结"),
    BLACKROOM("小黑屋", "web1n.stopapp", "支持单应用解冻启动、冻结与一键全部冻结"),
    ICEBOX("冰箱 (Ice Box)", "com.catchingnow.icebox", "支持单应用解冻启动、冻结与一键全部冻结"),
    AIRFROZEN("空调狗", "me.yourbay.airfrozen", "支持单应用解冻启动与一键冻结"),
    ISLAND("炼妖壶 (Island)", "com.oasisfeng.island", "支持冻结/解冻应用"),
    THANOX("灭霸 (Thanox)", "github.tornaco.android.thanos", "支持 Thanox / Pro 应用启停"),
    BREVENT("黑阈 (Brevent)", "me.piebridge.brevent", "支持停用待机联动"),
    ROOT_SHELL("Root (pm)", null, "通过 su 直接执行 pm enable / disable-user")
}

@Serializable
enum class HailPreAction(val label: String) {
    NONE("不操作"),
    UNFREEZE_PACKAGE("解冻应用"),
    LAUNCH_PACKAGE("解冻并启动"),
    UNFREEZE_TAG("解冻标签（雹）")
}

@Serializable
enum class HailPostAction(val label: String) {
    NONE("不操作"),
    FREEZE_PACKAGE("冻结应用"),
    FREEZE_TAG("冻结标签（雹）"),
    FREEZE_AUTO("自动一键冻结"),
    FREEZE_NON_WHITELISTED("冻结非白名单（雹）")
}

data class CampusAppPreset(
    val name: String,
    val packageName: String,
    val category: String
)

object CampusAppPresets {
    const val PKG_HAIL = "com.aistra.hail"
    const val PKG_BLACKROOM = "web1n.stopapp"
    const val PKG_ICEBOX = "com.catchingnow.icebox"
    const val PKG_AIRFROZEN = "me.yourbay.airfrozen"
    const val PKG_ISLAND = "com.oasisfeng.island"
    const val PKG_THANOX = "github.tornaco.android.thanos"
    const val PKG_THANOX_PRO = "github.tornaco.android.thanos.pro"
    const val PKG_BREVENT = "me.piebridge.brevent"
    const val PKG_SHIZUKU = "moe.shizuku.privileged.api"
    const val PKG_DHIZUKU = "com.rosan.dhizuku"

    val all: List<CampusAppPreset> = listOf(
        CampusAppPreset("学习通", "com.chaoxing.mobile", "教学签到"),
        CampusAppPreset("雨课堂", "com.xuetangx.ykt", "教学签到"),
        CampusAppPreset("中国大学MOOC", "com.netease.edu.ucmooc", "网课慕课"),
        CampusAppPreset("知到（智慧树）", "com.able.wisdomtree", "网课慕课"),
        CampusAppPreset("今日校园", "com.wisedu.cpdaily", "校园通知"),
        CampusAppPreset("U校园", "com.unipus.ucampus", "外语学习"),
        CampusAppPreset("蓝墨云班课", "com.mosoteach.android", "教学签到"),
        CampusAppPreset("钉钉", "com.alibaba.android.rimet", "协同会议"),
        CampusAppPreset("腾讯会议", "com.tencent.wemeet.app", "协同会议"),
        CampusAppPreset("企业微信", "com.tencent.wework", "协同会议"),
        CampusAppPreset("飞书", "com.ss.android.lark", "协同会议"),
        CampusAppPreset("微信", "com.tencent.mm", "沟通"),
        CampusAppPreset("Notion", "notion.id", "笔记"),
        CampusAppPreset("Obsidian", "md.obsidian", "笔记"),
        CampusAppPreset("OneNote", "com.microsoft.office.onenote", "笔记"),
        CampusAppPreset("享做笔记", "com.jideos.jnotes", "笔记")
    )
}

@Serializable
data class PreClassActionConfig(
    val enableReminder: Boolean = true,
    val strongAlarmMode: Boolean = false,
    val audioAction: AudioAction = AudioAction.SILENT,
    val audioTriggerTiming: TriggerTiming = TriggerTiming.AT_CLASS_START,
    val adjustBrightness: Boolean = false,
    val targetBrightnessPercent: Int = 35,
    val networkAction: NetworkAction = NetworkAction.NONE,
    val targetAppPackage: String? = null,
    val targetAppLabel: String? = null,
    val appLaunchMode: AppLaunchMode = AppLaunchMode.NOTIFICATION_ACTION,
    val freezerBackend: FreezerBackend = FreezerBackend.AUTO,
    val hailAction: HailPreAction = HailPreAction.NONE,
    val hailTargetPackage: String? = null,
    val hailTargetLabel: String? = null,
    val hailTagName: String = "上课",
    val showChecklist: Boolean = true,
    val enableBroadcastIntent: Boolean = false,
    val customBroadcastAction: String = "com.glintschedule.ACTION_PRE_CLASS"
)

@Serializable
data class PostClassActionConfig(
    val enablePostReminder: Boolean = true,
    val enableQuickHomeworkReply: Boolean = true,
    val restoreAudio: Boolean = true,
    val restoreBrightness: Boolean = true,
    val keepStateDuringBackToBack: Boolean = true,
    val targetAppPackage: String? = null,
    val targetAppLabel: String? = null,
    val freezerBackend: FreezerBackend = FreezerBackend.AUTO,
    val hailAction: HailPostAction = HailPostAction.NONE,
    val hailTargetPackage: String? = null,
    val hailTargetLabel: String? = null,
    val hailTagName: String = "上课",
    val showChecklist: Boolean = true,
    val enableBroadcastIntent: Boolean = false,
    val customBroadcastAction: String = "com.glintschedule.ACTION_POST_CLASS"
)
