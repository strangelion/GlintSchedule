package com.glintschedule.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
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

class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ThemePrefs.init(context)
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            WidgetUpdater.updateAllWidgets(context)
        }
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val now = LocalDateTime.now()
        val hideFinished = ThemePrefs.widgetHideFinished.value
        val autoTomorrow = ThemePrefs.widgetAutoTomorrow.value

        val (statusLabel, isTomorrow, allFinished) = runCatching {
            val app = context.applicationContext as GlintScheduleApp
            runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val tList = ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
                val nList = ScheduleCalculator.getClassesForDate(tomorrow, cfg, courses, times, exceptions, daySwaps)
                val res = WidgetDisplayResolver.resolve(today, tomorrow, now, tList, nList, hideFinished, autoTomorrow)
                val label = WeekMaskUtils.formatSemesterStatus(cfg.startDateEpochDay, cfg.totalWeeks, res.displayDate)
                Triple(label, res.isTomorrow, res.allTodayFinished)
            }
        }.getOrDefault(Triple("第1周", false, false))

        val displayDate = if (isTomorrow) tomorrow else today
        val dateStr = displayDate.format(DateTimeFormatter.ofPattern("M月d日"))
        views.setTextViewText(R.id.tv_today_title, if (isTomorrow) "明日课表" else "今日课表")
        views.setTextViewText(
            R.id.tv_today_subtitle,
            "$statusLabel · $dateStr ${WeekMaskUtils.dayOfWeekLabel(displayDate.dayOfWeek.value)}"
        )
        views.setTextViewText(
            R.id.tv_today_empty,
            if (allFinished) "今日已结课，好好休息" else "今日无课，好好休息"
        )

        val openAppIntent = WidgetUpdater.openAppPendingIntent(context, 200 + appWidgetId)
        views.setOnClickPendingIntent(R.id.widget_today_root, openAppIntent)
        views.setOnClickPendingIntent(R.id.tv_today_title, openAppIntent)
        views.setOnClickPendingIntent(R.id.tv_today_subtitle, openAppIntent)
        views.setOnClickPendingIntent(R.id.tv_today_empty, openAppIntent)

        val refreshIntent = PendingIntent.getBroadcast(
            context,
            300 + appWidgetId,
            Intent(context, TodayWidgetProvider::class.java).apply { action = ACTION_REFRESH },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btn_today_refresh, refreshIntent)

        val serviceIntent = Intent(context, TodayWidgetService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }
        @Suppress("DEPRECATION")
        views.setRemoteAdapter(R.id.lv_today_courses, serviceIntent)
        views.setEmptyView(R.id.lv_today_courses, R.id.tv_today_empty)
        views.setPendingIntentTemplate(R.id.lv_today_courses, openAppIntent)

        manager.updateAppWidget(appWidgetId, views)
    }

    companion object {
        const val ACTION_REFRESH = "com.glintschedule.app.WIDGET_TODAY_REFRESH"
    }
}
