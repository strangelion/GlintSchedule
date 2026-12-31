package com.glintschedule.app

import android.app.Application
import android.content.Context
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.GlintToolEngine
import com.glintschedule.app.data.db.GlintScheduleDatabase
import com.glintschedule.app.data.prefs.SystemSnapshotStore
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.repository.ScheduleRepository
import com.glintschedule.app.engine.AutomationExecutor
import com.glintschedule.app.engine.NotificationHelper
import com.glintschedule.app.engine.ScheduleAlarmManager
import com.glintschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: GlintScheduleDatabase = GlintScheduleDatabase.getInstance(context)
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

    val toolEngine: GlintToolEngine = GlintToolEngine(
        context = context,
        repository = repository,
        automationExecutor = automationExecutor
    )

    init {
        alarmManager = ScheduleAlarmManager(
            context = context,
            repository = repository,
            notificationHelper = notificationHelper
        )
    }
}

class GlintScheduleApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        ThemePrefs.init(this)
        AiMcpPrefs.init(this)
        container = AppContainer(this)
        // Avoid triggering alarm scheduling inside the short-lived :importer process
        val processName = getProcessName()
        if (processName == packageName) {
            container.notificationHelper.ensureChannels()
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    container.alarmManager.rescheduleAll()
                    WidgetUpdater.updateAllWidgets(this@GlintScheduleApp)
                }
            }
        }
    }
}
