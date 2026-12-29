package com.glintschedule.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.R
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Compact 2x2 desktop widget showing current/next class, or tomorrow's first class
 * once today is done (when auto-tomorrow is enabled). Tapping anywhere launches GlintSchedule.
 */
class NextClassWidgetProvider : AppWidgetProvider() {

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ThemePrefs.init(context)
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val now = LocalDateTime.now()
        val app = context.applicationContext as? GlintScheduleApp
        val autoTomorrow = ThemePrefs.widgetAutoTomorrow.value

        val (todayClasses, tmrClasses) = runCatching {
            if (app == null) emptyList<com.glintschedule.app.engine.ResolvedClassInstance>() to emptyList()
            else runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val tList = ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
                val nList = if (autoTomorrow) {
                    ScheduleCalculator.getClassesForDate(tomorrow, cfg, courses, times, exceptions, daySwaps)
                } else emptyList()
                tList to nList
            }
        }.getOrDefault(emptyList<com.glintschedule.app.engine.ResolvedClassInstance>() to emptyList())

        val ongoing = todayClasses.firstOrNull { !now.isBefore(it.startDateTime) && !now.isAfter(it.endDateTime) }
        val next = todayClasses.firstOrNull { now.isBefore(it.startDateTime) }
        val todayTarget = ongoing ?: next
        val showTomorrow = todayTarget == null && autoTomorrow && tmrClasses.isNotEmpty()
        val displayDate = if (showTomorrow) tomorrow else today
        val target = todayTarget ?: if (showTomorrow) tmrClasses.first() else null

        for (id in appWidgetIds) {
            val rv = RemoteViews(context.packageName, R.layout.widget_next)
            rv.setTextViewText(R.id.tv_next_date, "${displayDate.monthValue}.${String.format("%02d", displayDate.dayOfMonth)}")
            rv.setTextViewText(R.id.tv_next_weekday, WeekMaskUtils.dayOfWeekLabel(displayDate.dayOfWeek.value))

            if (target != null) {
                rv.setTextViewText(
                    R.id.tv_next_status,
                    when {
                        ongoing != null -> "上课中"
                        showTomorrow -> "明日"
                        else -> "下节课"
                    }
                )
                rv.setTextViewText(R.id.tv_next_name, target.course.name)
                rv.setTextViewText(
                    R.id.tv_next_location,
                    target.effectiveLocation.ifBlank { target.effectiveTeacher.ifBlank { "第${target.session.startSection}-${target.session.endSection}节" } }
                )
                rv.setTextViewText(
                    R.id.tv_next_time,
                    "${target.startDateTime.format(timeFmt)} - ${target.endDateTime.format(timeFmt)}"
                )
                runCatching {
                    rv.setInt(R.id.view_next_color_bar, "setBackgroundColor", Color.parseColor(target.course.colorHex))
                }
            } else {
                rv.setTextViewText(R.id.tv_next_status, if (todayClasses.isEmpty()) "无课" else "已结课")
                rv.setTextViewText(R.id.tv_next_name, if (todayClasses.isEmpty()) "今日无课" else "今日已结课")
                rv.setTextViewText(R.id.tv_next_location, "好好休息")
                rv.setTextViewText(R.id.tv_next_time, "")
                rv.setInt(R.id.view_next_color_bar, "setBackgroundColor", Color.parseColor("#94A3B8"))
            }

            rv.setTextViewText(
                R.id.tv_next_footer,
                when {
                    showTomorrow -> "明日共 ${tmrClasses.size} 门 ›"
                    todayClasses.isEmpty() -> "点击打开琉课 ›"
                    else -> "今日共 ${todayClasses.size} 门 ›"
                }
            )
            rv.setOnClickPendingIntent(R.id.widget_next_root, WidgetUpdater.openAppPendingIntent(context, 100 + id))
            appWidgetManager.updateAppWidget(id, rv)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            WidgetUpdater.updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.glintschedule.app.WIDGET_NEXT_REFRESH"
    }
}
