package com.glintschedule.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? GlintScheduleApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.alarmManager.rescheduleAll()
                WidgetUpdater.updateAllWidgets(context)
            } finally {
                pending.finish()
            }
        }
    }
}
