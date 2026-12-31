package com.glintschedule.app.control

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings
import com.glintschedule.app.engine.AutomationExecutor
import com.glintschedule.app.model.CampusAppPresets
import com.glintschedule.app.model.FreezerBackend

/**
 * Official-API system-level device control bridge for the in-app AI assistant.
 * Never accessible from the LAN MCP server.
 */
class DeviceControlBridge(
    private val context: Context,
    private val automationExecutor: AutomationExecutor
) {
    fun setAudio(mode: String): Result<String> = automationExecutor.setAudioModeDirect(mode)

    fun setBrightness(percent: Int): Result<String> = automationExecutor.setBrightnessDirect(percent)

    fun openApp(appNameOrPackage: String): Result<String> {
        val query = appNameOrPackage.trim()
        if (query.isEmpty()) return Result.failure(IllegalArgumentException("缺少应用名或包名"))

        val resolvedPkg = resolvePackageName(query)
            ?: return Result.failure(IllegalArgumentException("未找到匹配应用：$query"))
        if (SensitiveAppGuard.isSensitivePackage(resolvedPkg)) {
            return Result.failure(SecurityException(SensitiveAppGuard.explainBlock(resolvedPkg)))
        }
        val ok = automationExecutor.launchOrUnfreezeApp(resolvedPkg)
        return if (ok) Result.success("已打开 $query（$resolvedPkg）")
        else Result.failure(IllegalStateException("打开失败：$query（若已被冻结请确认已安装雹/小黑屋/冰箱等冻结工具）"))
    }

    fun hailAction(
        action: String,
        packageOrName: String?,
        tagName: String?,
        backendName: String? = null
    ): Result<String> {
        val pkg = packageOrName?.takeIf { it.isNotBlank() }?.let { resolvePackageName(it) ?: it }
        if (pkg != null && SensitiveAppGuard.isSensitivePackage(pkg)) {
            return Result.failure(SecurityException(SensitiveAppGuard.explainBlock(pkg)))
        }
        val backend = backendName?.let { name ->
            FreezerBackend.entries.firstOrNull { it.name.equals(name, true) }
        } ?: FreezerBackend.AUTO
        return automationExecutor.dispatchHailDirect(action, pkg, tagName, backend)
    }

    fun setSystemAlarm(hour: Int, minute: Int, message: String): Result<String> {
        if (hour !in 0..23 || minute !in 0..59) {
            return Result.failure(IllegalArgumentException("时间需在 00:00..23:59"))
        }
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, message.take(60).ifBlank { "琉课提醒" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "已调用系统时钟创建 %02d:%02d 闹钟".format(hour, minute)
        }
    }

    fun openPanel(panel: String): Result<String> {
        val action = when (panel.uppercase()) {
            "WIFI" -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "ALARM" -> AlarmClock.ACTION_SHOW_ALARMS
            "SETTINGS" -> Settings.ACTION_SETTINGS
            else -> return Result.failure(IllegalArgumentException("不支持的面板：$panel"))
        }
        return runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "已打开系统面板：$panel"
        }
    }

    private fun resolvePackageName(query: String): String? {
        if (query.contains('.') && !query.contains(' ')) return query
        val lower = query.lowercase()
        CampusAppPresets.all.firstOrNull {
            it.name.lowercase() == lower || it.name.lowercase().contains(lower)
        }?.let { return it.packageName }

        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        return apps.firstOrNull { info ->
            val label = info.loadLabel(pm)?.toString().orEmpty().lowercase()
            label == lower || label.contains(lower)
        }?.activityInfo?.packageName
    }
}
