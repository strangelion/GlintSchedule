package com.glintschedule.app.util

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.MainActivity
import com.glintschedule.app.R
import com.glintschedule.app.engine.ScheduleCalculator
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Manages cross-brand dynamic launcher long-press shortcuts and OEM desktop shortcut permissions
 * (e.g., Xiaomi HyperOS / MIUI OP_INSTALL_SHORTCUT = 10017) required for in-app widget pinning.
 */
object AppShortcutHelper {
    const val ACTION_TODAY = "com.glintschedule.app.SHORTCUT_TODAY"
    const val ACTION_ADD_COURSE = "com.glintschedule.app.SHORTCUT_ADD_COURSE"
    const val ACTION_IMPORT = "com.glintschedule.app.SHORTCUT_IMPORT"
    const val ACTION_EXCEPTIONS = "com.glintschedule.app.SHORTCUT_EXCEPTIONS"
    const val ACTION_TASKS = "com.glintschedule.app.SHORTCUT_TASKS"

    private const val ID_DYNAMIC_NEXT = "dynamic_next_class"
    private const val MIUI_OP_INSTALL_SHORTCUT = 10017
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Checks whether the system allows creating desktop shortcuts / pinning widgets from inside the app.
     * Returns `true`/`false` on Xiaomi/Redmi/POCO (HyperOS/MIUI), or `null` when OEM exposes no AppOp check.
     */
    fun isDesktopShortcutPermissionGranted(context: Context): Boolean? {
        val m = Build.MANUFACTURER.lowercase()
        val isXiaomi = m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
        if (!isXiaomi) return null
        return runCatching {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = ops.javaClass.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val mode = method.invoke(ops, MIUI_OP_INSTALL_SHORTCUT, Process.myUid(), context.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    /** Opens the OEM permission editor (Xiaomi HyperOS/MIUI) or standard App Info settings. */
    fun openDesktopShortcutPermissionSettings(context: Context) {
        val candidates = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                putExtra("extra_pkgname", context.packageName)
            },
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                putExtra("extra_pkgname", context.packageName)
            }
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
                return
            }
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun refreshDynamicShortcuts(context: Context) {
        runCatching {
            val app = context.applicationContext as? GlintScheduleApp ?: return
            val today = LocalDate.now()
            val now = LocalDateTime.now()
            val classes = runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
            }

            val ongoing = classes.firstOrNull { !now.isBefore(it.startDateTime) && !now.isAfter(it.endDateTime) }
            val next = classes.firstOrNull { now.isBefore(it.startDateTime) }
            val target = ongoing ?: next

            val shortcut = if (target != null) {
                val prefix = if (ongoing != null) "上课中" else "下节"
                val shortName = target.course.name.take(5)
                val loc = if (target.effectiveLocation.isNotBlank()) " · ${target.effectiveLocation}" else ""
                val longText = "${target.startDateTime.format(timeFmt)}-${target.endDateTime.format(timeFmt)} ${target.course.name}$loc"
                ShortcutInfoCompat.Builder(context, ID_DYNAMIC_NEXT)
                    .setShortLabel("$prefix·$shortName")
                    .setLongLabel(longText)
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_today))
                    .setRank(0)
                    .setIntent(
                        Intent(context, MainActivity::class.java).apply {
                            action = ACTION_TODAY
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                    )
                    .build()
            } else {
                ShortcutInfoCompat.Builder(context, ID_DYNAMIC_NEXT)
                    .setShortLabel("清单与作业")
                    .setLongLabel("查看待办事项与课后作业")
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_today))
                    .setRank(0)
                    .setIntent(
                        Intent(context, MainActivity::class.java).apply {
                            action = ACTION_TASKS
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                    )
                    .build()
            }

            ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
        }
    }
}
