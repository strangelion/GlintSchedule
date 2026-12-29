package com.glintschedule.app.util

import android.content.Context
import android.content.Intent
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
 * Manages cross-brand dynamic launcher long-press shortcuts via ShortcutManagerCompat.
 * Works across Xiaomi HyperOS, OPPO ColorOS, vivo OriginOS, Huawei HarmonyOS, Honor,
 * Samsung OneUI, and stock Android Pixel launchers.
 */
object AppShortcutHelper {
    const val ACTION_TODAY = "com.glintschedule.app.SHORTCUT_TODAY"
    const val ACTION_ADD_COURSE = "com.glintschedule.app.SHORTCUT_ADD_COURSE"
    const val ACTION_IMPORT = "com.glintschedule.app.SHORTCUT_IMPORT"
    const val ACTION_EXCEPTIONS = "com.glintschedule.app.SHORTCUT_EXCEPTIONS"
    const val ACTION_TASKS = "com.glintschedule.app.SHORTCUT_TASKS"

    private const val ID_DYNAMIC_NEXT = "dynamic_next_class"
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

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
