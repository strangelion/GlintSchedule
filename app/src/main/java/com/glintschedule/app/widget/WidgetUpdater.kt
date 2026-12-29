package com.glintschedule.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.glintschedule.app.MainActivity
import com.glintschedule.app.R
import com.glintschedule.app.util.AppShortcutHelper

object WidgetUpdater {

    fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun updateAllWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)

        val nextIds = manager.getAppWidgetIds(ComponentName(context, NextClassWidgetProvider::class.java))
        if (nextIds.isNotEmpty()) {
            context.sendBroadcast(
                Intent(context, NextClassWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, nextIds)
                }
            )
        }

        val todayIds = manager.getAppWidgetIds(ComponentName(context, TodayWidgetProvider::class.java))
        if (todayIds.isNotEmpty()) {
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(todayIds, R.id.lv_today_courses)
            context.sendBroadcast(
                Intent(context, TodayWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, todayIds)
                }
            )
        }

        val weekIds = manager.getAppWidgetIds(ComponentName(context, WeekWidgetProvider::class.java))
        if (weekIds.isNotEmpty()) {
            context.sendBroadcast(
                Intent(context, WeekWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, weekIds)
                }
            )
        }

        val agendaIds = manager.getAppWidgetIds(ComponentName(context, AgendaWidgetProvider::class.java))
        if (agendaIds.isNotEmpty()) {
            context.sendBroadcast(
                Intent(context, AgendaWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, agendaIds)
                }
            )
        }

        AppShortcutHelper.refreshDynamicShortcuts(context)
    }
}
