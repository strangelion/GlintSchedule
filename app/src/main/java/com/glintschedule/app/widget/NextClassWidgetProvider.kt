package com.glintschedule.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.R
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Compact 2x2 desktop widget showing current or next class with date, color bar, room & time.
 * Tapping anywhere launches GlintSchedule.
 */
class NextClassWidgetProvider : AppWidgetProvider() {

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val today = LocalDate.now()
        val now = LocalDateTime.now()
        val app = context.applicationContext as? GlintScheduleApp
        val classes = runCatching {
            if (app == null) emptyList()
            else runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
            }
        }.getOrDefault(emptyList())

        val ongoing = classes.firstOrNull { !now.isBefore(it.startDateTime) && !now.isAfter(it.endDateTime) }
        val next = classes.firstOrNull { now.isBefore(it.startDateTime) }
        val target = ongoing ?: next

        for (id in appWidgetIds) {
            val rv = RemoteViews(context.packageName, R.layout.widget_next)
            rv.setTextViewText(R.id.tv_next_date, "${today.monthValue}.${String.format("%02d", today.dayOfMonth)}")
            rv.setTextViewText(R.id.tv_next_weekday, WeekMaskUtils.dayOfWeekLabel(today.dayOfWeek.value))

            if (target != null) {
                rv.setTextViewText(R.id.tv_next_status, if (ongoing != null) "上课中" else "下节课")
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
                rv.setTextViewText(R.id.tv_next_status, if (classes.isEmpty()) "无课" else "已结课")
                rv.setTextViewText(R.id.tv_next_name, if (classes.isEmpty()) "今日无课" else "今日已结课")
                rv.setTextViewText(R.id.tv_next_location, "好好休息")
                rv.setTextViewText(R.id.tv_next_time, "")
                rv.setInt(R.id.view_next_color_bar, "setBackgroundColor", Color.parseColor("#94A3B8"))
            }

            rv.setTextViewText(
                R.id.tv_next_footer,
                if (classes.isEmpty()) "点击打开琉课 ›" else "今日共 ${classes.size} 门 ›"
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
