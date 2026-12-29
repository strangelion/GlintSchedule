package com.pureschedule.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.pureschedule.app.MainActivity
import com.pureschedule.app.PureScheduleApp
import com.pureschedule.app.R
import com.pureschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH || intent.action == "miui.appwidget.action.APPWIDGET_UPDATE") {
            WidgetUpdater.updateAllWidgets(context)
        }
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val today = LocalDate.now()
        val week = runCatching {
            val app = context.applicationContext as PureScheduleApp
            val cfg = runBlocking { app.container.repository.getSemesterConfig() }
            WeekMaskUtils.currentWeekNumber(cfg.startDateEpochDay, today)
        }.getOrDefault(1)

        val dateStr = today.format(DateTimeFormatter.ofPattern("M月d日"))
        views.setTextViewText(R.id.tv_today_subtitle, "第${week}周 · $dateStr ${WeekMaskUtils.dayOfWeekLabel(today.dayOfWeek.value)}")

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.tv_today_title, openAppIntent)

        val refreshIntent = PendingIntent.getBroadcast(
            context,
            appWidgetId,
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
        const val ACTION_REFRESH = "com.pureschedule.app.WIDGET_TODAY_REFRESH"
    }
}
