package com.pureschedule.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.pureschedule.app.MainActivity
import com.pureschedule.app.PureScheduleApp
import com.pureschedule.app.R
import com.pureschedule.app.engine.ScheduleCalculator
import com.pureschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

class WeekWidgetProvider : AppWidgetProvider() {

    private val colIds = intArrayOf(
        R.id.col_d1, R.id.col_d2, R.id.col_d3, R.id.col_d4, R.id.col_d5, R.id.col_d6, R.id.col_d7
    )
    private val titleIds = intArrayOf(
        R.id.tv_d1_title, R.id.tv_d2_title, R.id.tv_d3_title, R.id.tv_d4_title,
        R.id.tv_d5_title, R.id.tv_d6_title, R.id.tv_d7_title
    )
    private val bodyIds = intArrayOf(
        R.id.tv_d1_body, R.id.tv_d2_body, R.id.tv_d3_body, R.id.tv_d4_body,
        R.id.tv_d5_body, R.id.tv_d6_body, R.id.tv_d7_body
    )

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "miui.appwidget.action.APPWIDGET_UPDATE") {
            WidgetUpdater.updateAllWidgets(context)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? PureScheduleApp ?: return
        val today = LocalDate.now()
        val data = runCatching {
            runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val week = WeekMaskUtils.currentWeekNumber(cfg.startDateEpochDay, today)
                week to ScheduleCalculator.getClassesForWeek(week, cfg, courses, times, exceptions, daySwaps)
            }
        }.getOrNull()

        for (id in appWidgetIds) {
            val rv = RemoteViews(context.packageName, R.layout.widget_week)
            val week = data?.first ?: 1
            val weekMap = data?.second.orEmpty()
            val totalClasses = weekMap.values.sumOf { it.size }
            rv.setTextViewText(R.id.tv_week_header, "第${week}周 · 琉课")
            rv.setTextViewText(R.id.tv_week_summary, "共 ${totalClasses} 节")

            for (day in 1..7) {
                val idx = day - 1
                val isToday = today.dayOfWeek.value == day
                rv.setInt(
                    colIds[idx],
                    "setBackgroundResource",
                    if (isToday) R.drawable.widget_day_today_bg else R.drawable.widget_day_normal_bg
                )
                rv.setTextViewText(
                    titleIds[idx],
                    WeekMaskUtils.dayOfWeekShortLabel(day) + if (isToday) "•" else ""
                )
                val list = weekMap[day].orEmpty()
                val preview = if (list.isEmpty()) "—" else list.take(4).joinToString("\n") {
                    it.course.name.take(4)
                }
                rv.setTextViewText(bodyIds[idx], preview)
            }

            val pi = PendingIntent.getActivity(
                context,
                id,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.widget_week_root, pi)
            appWidgetManager.updateAppWidget(id, rv)
        }
    }
}
