package com.glintschedule.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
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
 * Large 4x4 widget combining today's classes (up to 5 static rows) and tomorrow's preview.
 * Tapping anywhere launches GlintSchedule.
 */
class AgendaWidgetProvider : AppWidgetProvider() {

    private val rowIds = intArrayOf(R.id.ag_row_1, R.id.ag_row_2, R.id.ag_row_3, R.id.ag_row_4, R.id.ag_row_5)
    private val barIds = intArrayOf(R.id.ag_bar_1, R.id.ag_bar_2, R.id.ag_bar_3, R.id.ag_bar_4, R.id.ag_bar_5)
    private val nameIds = intArrayOf(R.id.ag_name_1, R.id.ag_name_2, R.id.ag_name_3, R.id.ag_name_4, R.id.ag_name_5)
    private val metaIds = intArrayOf(R.id.ag_meta_1, R.id.ag_meta_2, R.id.ag_meta_3, R.id.ag_meta_4, R.id.ag_meta_5)
    private val statIds = intArrayOf(R.id.ag_stat_1, R.id.ag_stat_2, R.id.ag_stat_3, R.id.ag_stat_4, R.id.ag_stat_5)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            WidgetUpdater.updateAllWidgets(context)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ThemePrefs.init(context)
        val hideFinished = ThemePrefs.widgetHideFinished.value
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val now = LocalDateTime.now()
        val app = context.applicationContext as? GlintScheduleApp

        val payload = runCatching {
            if (app == null) Triple("第1周", emptyList(), emptyList())
            else runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val statusLabel = WeekMaskUtils.formatSemesterStatus(cfg.startDateEpochDay, cfg.totalWeeks, today)
                val todayList = ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
                val tmrList = ScheduleCalculator.getClassesForDate(tomorrow, cfg, courses, times, exceptions, daySwaps)
                Triple(statusLabel, todayList, tmrList)
            }
        }.getOrElse { Triple("第1周", emptyList(), emptyList()) }

        val (statusLabel, todayList, tmrList) = payload
        val shownToday = if (hideFinished) todayList.filter { !now.isAfter(it.endDateTime) } else todayList
        val allFinished = todayList.isNotEmpty() && shownToday.isEmpty()
        val dateStr = today.format(DateTimeFormatter.ofPattern("M月d日"))

        for (id in appWidgetIds) {
            val rv = RemoteViews(context.packageName, R.layout.widget_agenda)
            rv.setTextViewText(R.id.tv_agenda_subtitle, "$statusLabel · $dateStr ${WeekMaskUtils.dayOfWeekLabel(today.dayOfWeek.value)}")

            if (shownToday.isEmpty()) {
                rv.setTextViewText(
                    R.id.tv_agenda_today_empty,
                    if (allFinished) "今日已结课，好好休息" else "今日无课，好好休息"
                )
                rv.setViewVisibility(R.id.tv_agenda_today_empty, View.VISIBLE)
                rv.setViewVisibility(R.id.ll_agenda_today_list, View.GONE)
            } else {
                rv.setViewVisibility(R.id.tv_agenda_today_empty, View.GONE)
                rv.setViewVisibility(R.id.ll_agenda_today_list, View.VISIBLE)
                for (i in 0 until 5) {
                    val item = shownToday.getOrNull(i)
                    if (item == null) {
                        rv.setViewVisibility(rowIds[i], View.GONE)
                    } else {
                        rv.setViewVisibility(rowIds[i], View.VISIBLE)
                        rv.setTextViewText(nameIds[i], item.course.name)
                        val loc = if (item.effectiveLocation.isNotBlank()) " · ${item.effectiveLocation}" else ""
                        rv.setTextViewText(metaIds[i], "${item.startDateTime.format(timeFmt)}-${item.endDateTime.format(timeFmt)}$loc")
                        val status = when {
                            now.isAfter(item.endDateTime) -> "已结束"
                            !now.isBefore(item.startDateTime) -> "上课中"
                            else -> "待上课"
                        }
                        rv.setTextViewText(statIds[i], status)
                        runCatching {
                            rv.setInt(barIds[i], "setBackgroundColor", Color.parseColor(item.course.colorHex))
                        }
                    }
                }
            }

            rv.setTextViewText(R.id.tv_agenda_tmr_count, "${tmrList.size} 门课")
            val tmrBody = if (tmrList.isEmpty()) {
                "明日无课，安心休息"
            } else {
                tmrList.take(3).joinToString("\n") { c ->
                    val loc = if (c.effectiveLocation.isNotBlank()) "  ${c.effectiveLocation}" else ""
                    "${c.startDateTime.format(timeFmt)}  ${c.course.name}$loc"
                }
            }
            rv.setTextViewText(R.id.tv_agenda_tmr_body, tmrBody)

            val refreshIntent = PendingIntent.getBroadcast(
                context,
                500 + id,
                Intent(context, AgendaWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.btn_agenda_refresh, refreshIntent)
            rv.setOnClickPendingIntent(R.id.widget_agenda_root, WidgetUpdater.openAppPendingIntent(context, 600 + id))

            appWidgetManager.updateAppWidget(id, rv)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.glintschedule.app.WIDGET_AGENDA_REFRESH"
    }
}
