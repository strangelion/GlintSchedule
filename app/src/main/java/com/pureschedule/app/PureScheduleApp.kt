package com.pureschedule.app

import android.app.Application
import android.content.Context
import com.pureschedule.app.data.db.PureScheduleDatabase
import com.pureschedule.app.data.prefs.SystemSnapshotStore
import com.pureschedule.app.data.prefs.ThemePrefs
import com.pureschedule.app.data.repository.ScheduleRepository
import com.pureschedule.app.engine.AutomationExecutor
import com.pureschedule.app.engine.NotificationHelper
import com.pureschedule.app.engine.ScheduleAlarmManager
import com.pureschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database: PureScheduleDatabase = PureScheduleDatabase.getInstance(context)
    val snapshotStore: SystemSnapshotStore = SystemSnapshotStore(context)
    val notificationHelper: NotificationHelper = NotificationHelper(context)

    lateinit var alarmManager: ScheduleAlarmManager
        private set

    val repository: ScheduleRepository = ScheduleRepository(
        db = database,
        onScheduleMutated = {
            if (::alarmManager.isInitialized) {
                alarmManager.rescheduleAll()
            }
            WidgetUpdater.updateAllWidgets(context)
        }
    )

    val automationExecutor: AutomationExecutor = AutomationExecutor(
        context = context,
        repository = repository,
        snapshotStore = snapshotStore
    )

    init {
        alarmManager = ScheduleAlarmManager(
            context = context,
            repository = repository,
            notificationHelper = notificationHelper
        )
    }
}

class PureScheduleApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        ThemePrefs.init(this)
        container = AppContainer(this)
        // Avoid triggering alarm scheduling inside the short-lived :importer process
        val processName = getProcessName()
        if (processName == packageName) {
            container.notificationHelper.ensureChannels()
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    container.alarmManager.rescheduleAll()
                    WidgetUpdater.updateAllWidgets(this@PureScheduleApp)
                }
            }
        }
    }
}
