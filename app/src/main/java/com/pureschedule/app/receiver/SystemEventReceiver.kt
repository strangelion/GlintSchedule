package com.pureschedule.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pureschedule.app.PureScheduleApp
import com.pureschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? PureScheduleApp ?: return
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
