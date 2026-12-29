package com.glintschedule.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.R
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.util.WeekMaskUtils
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

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? GlintScheduleApp ?: return
        val today = LocalDate.now()
        val data = runCatching {
            runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val week = WeekMaskUtils.currentWeekNumber(cfg.startDateEpochDay, today)
                val displayWeek = week.coerceIn(1, cfg.totalWeeks.coerceAtLeast(1))
                val header = if (week < 1) {
                    "未开学 · 第1周预览"
                } else if (week > cfg.totalWeeks) {
                    "已结课 · 假期中"
                } else {
                    "第${week}周 · 琉课"
                }
                header to ScheduleCalculator.getClassesForWeek(displayWeek, cfg, courses, times, exceptions, daySwaps)
            }
        }.getOrNull()

        for (id in appWidgetIds) {
            val rv = RemoteViews(context.packageName, R.layout.widget_week)
            val header = data?.first ?: "本周课表 · 琉课"
            val weekMap = data?.second.orEmpty()
            val totalClasses = weekMap.values.sumOf { it.size }
            rv.setTextViewText(R.id.tv_week_header, header)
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

            rv.setOnClickPendingIntent(R.id.widget_week_root, WidgetUpdater.openAppPendingIntent(context, 400 + id))
            appWidgetManager.updateAppWidget(id, rv)
        }
    }
}
