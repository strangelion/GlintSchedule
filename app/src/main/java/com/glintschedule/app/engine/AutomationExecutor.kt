package com.glintschedule.app.engine

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import com.glintschedule.app.data.prefs.SystemSnapshotStore
import com.glintschedule.app.data.repository.ScheduleRepository
import com.glintschedule.app.model.AppLaunchMode
import com.glintschedule.app.model.AudioAction
import com.glintschedule.app.model.CampusAppPresets
import com.glintschedule.app.model.HailPostAction
import com.glintschedule.app.model.HailPreAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.model.TriggerTiming

data class ExecutionSummary(
    val notes: List<String>,
    val checklistItems: List<String>
)

class AutomationExecutor(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val snapshotStore: SystemSnapshotStore
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    suspend fun executePreClassActions(
        instance: ResolvedClassInstance,
        timing: TriggerTiming
    ): ExecutionSummary {
        val config = instance.preConfig
        val notes = mutableListOf<String>()

        if (config.audioAction != AudioAction.NONE && config.audioTriggerTiming == timing) {
            applyPreClassAudio(instance.instanceKey, config, notes)
        }
        if (config.adjustBrightness && config.audioTriggerTiming == timing) {
            applyPreClassBrightness(instance.instanceKey, config, notes)
        }
        if (timing == TriggerTiming.AT_REMINDER && config.hailAction != HailPreAction.NONE) {
            executeHailPreAction(config, notes)
        }
        if (timing == TriggerTiming.AT_REMINDER && config.enableBroadcastIntent) {
            sendAutomationBroadcast(
                action = config.customBroadcastAction,
                phase = "PRE_CLASS",
                instance = instance,
                targetPkg = config.targetAppPackage,
                hailPkg = config.hailTargetPackage,
                hailTag = config.hailTagName
            )
            notes.add("已发送自动化广播")
        }
        if (timing == TriggerTiming.AT_REMINDER &&
            !config.targetAppPackage.isNullOrBlank() &&
            config.appLaunchMode == AppLaunchMode.AUTO_LAUNCH_IF_PERMITTED &&
            Settings.canDrawOverlays(context)
        ) {
            if (launchOrUnfreezeApp(config.targetAppPackage)) {
                notes.add("已拉起 ${config.targetAppLabel ?: "目标应用"}")
            }
        }

        val checklist = if (config.showChecklist && instance.course.id > 0L) {
            repository.getActiveTasksForPhase(instance.course.id, TaskTriggerPhase.PRE_CLASS.name)
                .map { it.title }
        } else emptyList()

        return ExecutionSummary(notes = notes, checklistItems = checklist)
    }

    suspend fun executePostClassActions(
        instance: ResolvedClassInstance,
        hasImminentNextClass: Boolean
    ): ExecutionSummary {
        val config = instance.postConfig
        val notes = mutableListOf<String>()

        val keepState = config.keepStateDuringBackToBack && hasImminentNextClass
        if (keepState) {
            notes.add("检测到紧接下节课，暂不恢复音量/亮度或重新冻结")
        } else {
            restoreFromSnapshot(config, notes)
            if (config.hailAction != HailPostAction.NONE) {
                executeHailPostAction(config, notes)
            }
        }

        if (config.enableBroadcastIntent) {
            sendAutomationBroadcast(
                action = config.customBroadcastAction,
                phase = "POST_CLASS",
                instance = instance,
                targetPkg = config.targetAppPackage,
                hailPkg = config.hailTargetPackage,
                hailTag = config.hailTagName
            )
            notes.add("已发送课后自动化广播")
        }

        val checklist = if (config.showChecklist && instance.course.id > 0L) {
            repository.getActiveTasksForPhase(instance.course.id, TaskTriggerPhase.POST_CLASS.name)
                .map { it.title }
        } else emptyList()

        return ExecutionSummary(notes = notes, checklistItems = checklist)
    }

    fun executeTestPreClass(config: PreClassActionConfig): List<String> {
        val notes = mutableListOf<String>()
        if (config.audioAction != AudioAction.NONE) {
            applyPreClassAudio("test_session", config, notes)
        }
        if (config.adjustBrightness) {
            applyPreClassBrightness("test_session", config, notes)
        }
        if (config.hailAction != HailPreAction.NONE) {
            executeHailPreAction(config, notes)
        }
        if (config.enableBroadcastIntent) {
            sendBroadcastSimple(config.customBroadcastAction, "PRE_CLASS_TEST", "测试课程", "教三-201")
            notes.add("已发送测试广播")
        }
        return notes
    }

    fun executeTestPostClass(config: PostClassActionConfig): List<String> {
        val notes = mutableListOf<String>()
        restoreFromSnapshot(config, notes)
        if (config.hailAction != HailPostAction.NONE) {
            executeHailPostAction(config, notes)
        }
        if (config.enableBroadcastIntent) {
            sendBroadcastSimple(config.customBroadcastAction, "POST_CLASS_TEST", "测试课程", "教三-201")
            notes.add("已发送课后测试广播")
        }
        return notes
    }

    private fun executeHailPreAction(config: PreClassActionConfig, notes: MutableList<String>) {
        when (config.hailAction) {
            HailPreAction.NONE -> Unit
            HailPreAction.UNFREEZE_PACKAGE -> {
                val pkg = config.hailTargetPackage?.takeIf { it.isNotBlank() } ?: config.targetAppPackage
                if (pkg.isNullOrBlank()) {
                    notes.add("雹联动：未选择目标应用")
                    return
                }
                if (dispatchHailIntent("com.aistra.hail.action.UNFREEZE", "package" to pkg, "hail://unfreeze?package=$pkg")) {
                    notes.add("已通过雹解冻 ${config.hailTargetLabel ?: config.targetAppLabel ?: pkg}")
                } else {
                    notes.add("未能调用雹（请确认已安装雹并授权）")
                }
            }
            HailPreAction.LAUNCH_PACKAGE -> {
                val pkg = config.hailTargetPackage?.takeIf { it.isNotBlank() } ?: config.targetAppPackage
                if (pkg.isNullOrBlank()) {
                    notes.add("雹联动：未选择目标应用")
                    return
                }
                if (dispatchHailIntent("com.aistra.hail.action.LAUNCH", "package" to pkg, "hail://launch?package=$pkg")) {
                    notes.add("已通过雹解冻并启动 ${config.hailTargetLabel ?: config.targetAppLabel ?: pkg}")
                } else {
                    notes.add("未能调用雹（请确认已安装雹并授权）")
                }
            }
            HailPreAction.UNFREEZE_TAG -> {
                val tag = config.hailTagName.trim().ifEmpty { "上课" }
                if (dispatchHailIntent("com.aistra.hail.action.UNFREEZE_TAG", "tag" to tag, "hail://unfreeze_tag?tag=${Uri.encode(tag)}")) {
                    notes.add("已通过雹解冻标签「$tag」")
                } else {
                    notes.add("未能调用雹解冻标签「$tag」")
                }
            }
        }
    }

    private fun executeHailPostAction(config: PostClassActionConfig, notes: MutableList<String>) {
        when (config.hailAction) {
            HailPostAction.NONE -> Unit
            HailPostAction.FREEZE_PACKAGE -> {
                val pkg = config.hailTargetPackage?.takeIf { it.isNotBlank() } ?: config.targetAppPackage
                if (pkg.isNullOrBlank()) {
                    notes.add("雹联动：未选择待冻结应用")
                    return
                }
                if (dispatchHailIntent("com.aistra.hail.action.FREEZE", "package" to pkg, "hail://freeze?package=$pkg")) {
                    notes.add("已通过雹冻结 ${config.hailTargetLabel ?: config.targetAppLabel ?: pkg}")
                } else {
                    notes.add("未能调用雹冻结应用")
                }
            }
            HailPostAction.FREEZE_TAG -> {
                val tag = config.hailTagName.trim().ifEmpty { "上课" }
                if (dispatchHailIntent("com.aistra.hail.action.FREEZE_TAG", "tag" to tag, "hail://freeze_tag?tag=${Uri.encode(tag)}")) {
                    notes.add("已通过雹冻结标签「$tag」")
                } else {
                    notes.add("未能调用雹冻结标签「$tag」")
                }
            }
            HailPostAction.FREEZE_AUTO -> {
                if (dispatchHailIntent("com.aistra.hail.action.FREEZE_AUTO", null, null)) {
                    notes.add("已触发雹自动冻结")
                } else {
                    notes.add("未能触发雹自动冻结")
                }
            }
            HailPostAction.FREEZE_NON_WHITELISTED -> {
                if (dispatchHailIntent("com.aistra.hail.action.FREEZE_NON_WHITELISTED", null, "hail://freeze_non_whitelisted")) {
                    notes.add("已通过雹冻结非白名单应用")
                } else {
                    notes.add("未能调用雹冻结非白名单应用")
                }
            }
        }
    }

    private fun dispatchHailIntent(
        action: String,
        extra: Pair<String, String>?,
        fallbackUri: String?
    ): Boolean {
        val actionIntent = Intent(action).apply {
            `package` = CampusAppPresets.PKG_HAIL
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (extra != null) putExtra(extra.first, extra.second)
        }
        if (runCatching { context.startActivity(actionIntent) }.isSuccess) return true
        if (fallbackUri != null) {
            val uriIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(uriIntent) }.isSuccess
        }
        return false
    }

    fun launchTargetApp(packageName: String): Boolean = launchOrUnfreezeApp(packageName)

    fun setAudioModeDirect(mode: String): Result<String> {
        val canPolicy = notificationManager.isNotificationPolicyAccessGranted
        return runCatching {
            when (mode.uppercase()) {
                "NORMAL" -> {
                    if (canPolicy) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    "已恢复正常响铃模式"
                }
                "VIBRATE" -> {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    "已切换为震动模式"
                }
                "SILENT" -> {
                    if (canPolicy) {
                        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                        "已切换为静音模式"
                    } else {
                        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        "未授勿扰权限，已降级为震动模式"
                    }
                }
                "DND_PRIORITY" -> {
                    if (!canPolicy) error("缺少勿扰访问权限，请先在权限体检中开启")
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    "已开启勿扰（仅重要通知）"
                }
                "DND_TOTAL_SILENCE" -> {
                    if (!canPolicy) error("缺少勿扰访问权限，请先在权限体检中开启")
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                    "已开启勿扰（完全静音）"
                }
                else -> error("不支持的声音模式：$mode")
            }
        }
    }

    fun setBrightnessDirect(percent: Int): Result<String> {
        if (!Settings.System.canWrite(context)) {
            return Result.failure(SecurityException("缺少「修改系统设置」权限，请先在权限体检中开启"))
        }
        return runCatching {
            val pct = percent.coerceIn(5, 100)
            val rawValue = ((pct / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                rawValue
            )
            "已将屏幕亮度设为 $pct%"
        }
    }

    fun dispatchHailDirect(action: String, packageName: String?, tagName: String?): Result<String> {
        if (!isPackageInstalled(CampusAppPresets.PKG_HAIL)) {
            return Result.failure(IllegalStateException("未安装雹（Hail）"))
        }
        val ok = when (action.uppercase()) {
            "FREEZE" -> {
                if (packageName.isNullOrBlank()) return Result.failure(IllegalArgumentException("缺少 packageName"))
                dispatchHailIntent("com.aistra.hail.action.FREEZE", "package" to packageName, "hail://freeze?package=$packageName")
            }
            "UNFREEZE" -> {
                if (packageName.isNullOrBlank()) return Result.failure(IllegalArgumentException("缺少 packageName"))
                dispatchHailIntent("com.aistra.hail.action.UNFREEZE", "package" to packageName, "hail://unfreeze?package=$packageName")
            }
            "LAUNCH" -> {
                if (packageName.isNullOrBlank()) return Result.failure(IllegalArgumentException("缺少 packageName"))
                dispatchHailIntent("com.aistra.hail.action.LAUNCH", "package" to packageName, "hail://launch?package=$packageName")
            }
            "FREEZE_TAG" -> {
                val tag = tagName?.takeIf { it.isNotBlank() } ?: "上课"
                dispatchHailIntent("com.aistra.hail.action.FREEZE_TAG", "tag" to tag, "hail://freeze_tag?tag=$tag")
            }
            "UNFREEZE_TAG" -> {
                val tag = tagName?.takeIf { it.isNotBlank() } ?: "上课"
                dispatchHailIntent("com.aistra.hail.action.UNFREEZE_TAG", "tag" to tag, "hail://unfreeze_tag?tag=$tag")
            }
            "FREEZE_AUTO" -> dispatchHailIntent("com.aistra.hail.action.FREEZE_AUTO", null, "hail://freeze_auto")
            else -> return Result.failure(IllegalArgumentException("不支持的雹操作：$action"))
        }
        return if (ok) Result.success("已触发雹操作：$action")
        else Result.failure(IllegalStateException("调用雹失败，请确认已在雹中开启外部调用"))
    }

    fun launchOrUnfreezeApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(launchIntent) }.isSuccess) return true
        }
        // Fallback: if app is frozen/disabled and Hail is installed, ask Hail to unfreeze & launch it
        if (isPackageInstalled(CampusAppPresets.PKG_HAIL)) {
            return dispatchHailIntent("com.aistra.hail.action.LAUNCH", "package" to packageName, "hail://launch?package=$packageName")
        }
        return false
    }

    private fun applyPreClassAudio(
        sessionKey: String,
        config: PreClassActionConfig,
        notes: MutableList<String>
    ) {
        val canPolicy = notificationManager.isNotificationPolicyAccessGranted
        val currentRinger = runCatching { audioManager.ringerMode }.getOrNull()
        val currentDnd = if (canPolicy) runCatching { notificationManager.currentInterruptionFilter }.getOrNull() else null

        snapshotStore.saveSnapshotIfAbsent(
            sessionKey = sessionKey,
            ringerMode = currentRinger,
            interruptionFilter = currentDnd,
            brightnessMode = readBrightnessMode(),
            brightnessValue = readBrightnessValue()
        )

        runCatching {
            when (config.audioAction) {
                AudioAction.NONE -> Unit
                AudioAction.VIBRATE -> {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    notes.add("已切换为震动模式")
                }
                AudioAction.SILENT -> {
                    if (canPolicy) {
                        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                        notes.add("已切换为静音模式")
                    } else {
                        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        notes.add("未授勿扰权限，已降级为震动")
                    }
                }
                AudioAction.DND_PRIORITY -> {
                    if (canPolicy) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        notes.add("已开启勿扰（仅重要通知）")
                    } else {
                        notes.add("缺少勿扰权限，跳过勿扰切换")
                    }
                }
                AudioAction.DND_TOTAL_SILENCE -> {
                    if (canPolicy) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                        notes.add("已开启勿扰（完全静音）")
                    } else {
                        notes.add("缺少勿扰权限，跳过完全静音")
                    }
                }
            }
        }.onFailure {
            notes.add("切换声音模式失败：${it.message}")
        }
    }

    private fun applyPreClassBrightness(
        sessionKey: String,
        config: PreClassActionConfig,
        notes: MutableList<String>
    ) {
        if (!Settings.System.canWrite(context)) {
            notes.add("缺少修改系统设置权限，跳过亮度调节")
            return
        }
        snapshotStore.saveSnapshotIfAbsent(
            sessionKey = sessionKey,
            ringerMode = runCatching { audioManager.ringerMode }.getOrNull(),
            interruptionFilter = if (notificationManager.isNotificationPolicyAccessGranted) {
                runCatching { notificationManager.currentInterruptionFilter }.getOrNull()
            } else null,
            brightnessMode = readBrightnessMode(),
            brightnessValue = readBrightnessValue()
        )
        runCatching {
            val pct = config.targetBrightnessPercent.coerceIn(5, 100)
            val rawValue = ((pct / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                rawValue
            )
            notes.add("已将亮度调节至 ${pct}%")
        }.onFailure {
            notes.add("调节亮度失败：${it.message}")
        }
    }

    private fun restoreFromSnapshot(
        config: PostClassActionConfig,
        notes: MutableList<String>
    ) {
        val snap = snapshotStore.getSnapshot()
        if (!snap.hasActiveSnapshot) return

        val canPolicy = notificationManager.isNotificationPolicyAccessGranted
        if (config.restoreAudio) {
            runCatching {
                if (snap.interruptionFilter != null && canPolicy) {
                    notificationManager.setInterruptionFilter(snap.interruptionFilter)
                }
                if (snap.ringerMode != null && (snap.ringerMode != AudioManager.RINGER_MODE_SILENT || canPolicy)) {
                    audioManager.ringerMode = snap.ringerMode
                }
                notes.add("已恢复课前声音/勿扰状态")
            }.onFailure {
                notes.add("恢复声音状态失败")
            }
        }
        if (config.restoreBrightness && Settings.System.canWrite(context)) {
            runCatching {
                if (snap.brightnessValue != null && snap.brightnessValue >= 0) {
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS,
                        snap.brightnessValue
                    )
                }
                if (snap.brightnessMode != null && snap.brightnessMode >= 0) {
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        snap.brightnessMode
                    )
                }
                notes.add("已恢复课前屏幕亮度")
            }
        }
        snapshotStore.clear()
    }

    private fun readBrightnessMode(): Int? = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
    }.getOrNull()

    private fun readBrightnessValue(): Int? = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrNull()

    private fun sendAutomationBroadcast(
        action: String,
        phase: String,
        instance: ResolvedClassInstance,
        targetPkg: String?,
        hailPkg: String?,
        hailTag: String
    ) {
        val cleanAction = action.trim().ifEmpty { "com.glintschedule.ACTION_$phase" }
        val intent = Intent(cleanAction).apply {
            putExtra("phase", phase)
            putExtra("course_name", instance.course.name)
            putExtra("location", instance.effectiveLocation)
            putExtra("teacher", instance.effectiveTeacher)
            putExtra("start_time", instance.startDateTime.toLocalTime().toString())
            putExtra("end_time", instance.endDateTime.toLocalTime().toString())
            putExtra("day_of_week", instance.session.dayOfWeek)
            putExtra("week_number", instance.weekNumber)
            if (!targetPkg.isNullOrBlank()) putExtra("target_app_package", targetPkg)
            if (!hailPkg.isNullOrBlank()) putExtra("hail_package", hailPkg)
            if (hailTag.isNotBlank()) putExtra("hail_tag", hailTag)
        }
        context.sendBroadcast(intent)
    }

    private fun sendBroadcastSimple(action: String, phase: String, name: String, location: String) {
        val cleanAction = action.trim().ifEmpty { "com.glintschedule.ACTION_$phase" }
        val intent = Intent(cleanAction).apply {
            putExtra("phase", phase)
            putExtra("course_name", name)
            putExtra("location", location)
        }
        context.sendBroadcast(intent)
    }
}
