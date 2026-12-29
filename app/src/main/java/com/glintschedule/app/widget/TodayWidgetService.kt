package com.glintschedule.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.R
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.engine.ScheduleCalculator
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class TodayWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        TodayRemoteViewsFactory(applicationContext)
}

private class TodayRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<ResolvedClassInstance> = emptyList()
    private var isTomorrowMode: Boolean = false
    private val fmt = DateTimeFormatter.ofPattern("HH:mm")

    override fun onCreate() {}

    override fun onDataSetChanged() {
        ThemePrefs.init(context)
        val app = context.applicationContext as? GlintScheduleApp ?: return
        val hideFinished = ThemePrefs.widgetHideFinished.value
        val autoTomorrow = ThemePrefs.widgetAutoTomorrow.value
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val now = LocalDateTime.now()
        runCatching {
            val res = runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                val tList = ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
                val nList = ScheduleCalculator.getClassesForDate(tomorrow, cfg, courses, times, exceptions, daySwaps)
                WidgetDisplayResolver.resolve(today, tomorrow, now, tList, nList, hideFinished, autoTomorrow)
            }
            items = res.items
            isTomorrowMode = res.isTomorrow
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_today_item)
        val rv = RemoteViews(context.packageName, R.layout.widget_today_item)
        val now = LocalDateTime.now()
        val timeRange = "${item.startDateTime.format(fmt)}-${item.endDateTime.format(fmt)}"
        val loc = if (item.effectiveLocation.isNotBlank()) " · ${item.effectiveLocation}" else ""

        rv.setTextViewText(R.id.tv_item_name, item.course.name)
        rv.setTextViewText(R.id.tv_item_meta, "$timeRange$loc")
        val status = when {
            isTomorrowMode -> "明日"
            now.isAfter(item.endDateTime) -> "已结束"
            !now.isBefore(item.startDateTime) -> "上课中"
            else -> "待上课"
        }
        rv.setTextViewText(R.id.tv_item_status, status)
        runCatching {
            rv.setInt(R.id.view_color_bar, "setBackgroundColor", Color.parseColor(item.course.colorHex))
        }
        rv.setOnClickFillInIntent(R.id.widget_today_item_root, Intent())
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
