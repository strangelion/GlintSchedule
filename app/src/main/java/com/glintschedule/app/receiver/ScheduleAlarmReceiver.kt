package com.glintschedule.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.engine.AlarmEventType
import com.glintschedule.app.engine.NotificationHelper
import com.glintschedule.app.engine.ScheduleAlarmManager
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.model.TriggerTiming
import com.glintschedule.app.util.AppShortcutHelper
import com.glintschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class ScheduleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? GlintScheduleApp ?: return
        val container = app.container
        val action = intent.action ?: return

        when (action) {
            NotificationHelper.ACTION_LAUNCH_APP -> {
                val pkg = intent.getStringExtra(NotificationHelper.EXTRA_PACKAGE_NAME)
                val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
                if (!pkg.isNullOrBlank()) {
                    container.automationExecutor.launchTargetApp(pkg)
                }
                if (notifId > 0) container.notificationHelper.cancelNotification(notifId)
                return
            }
            NotificationHelper.ACTION_DISMISS_ALARM -> {
                val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
                if (notifId > 0) container.notificationHelper.cancelNotification(notifId)
                return
            }
            NotificationHelper.ACTION_QUICK_ADD_HOMEWORK -> {
                val results = RemoteInput.getResultsFromIntent(intent)
                val text = results?.getCharSequence(NotificationHelper.KEY_QUICK_HOMEWORK)?.toString()?.trim()
                val courseIdRaw = intent.getLongExtra(NotificationHelper.EXTRA_COURSE_ID, -1L)
                val courseName = intent.getStringExtra(NotificationHelper.EXTRA_COURSE_NAME).orEmpty()
                val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 6000)
                if (!text.isNullOrBlank()) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            container.repository.saveTask(
                                CourseTaskEntity(
                                    courseId = courseIdRaw.takeIf { it > 0L },
                                    title = text,
                                    triggerPhase = TaskTriggerPhase.POST_CLASS.name,
                                    isRecurring = false,
                                    completed = false,
                                    targetDateEpochDay = LocalDate.now().toEpochDay(),
                                    remindBeforeNextClass = true
                                )
                            )
                            container.notificationHelper.updateHomeworkSavedConfirmation(notifId, courseName, text)
                        } finally {
                            pending.finish()
                        }
                    }
                }
                return
            }
            NotificationHelper.ACTION_COMPLETE_TASK -> {
                val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
                val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
                if (taskId > 0L) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            container.repository.setTaskCompleted(taskId, true)
                            container.repository.clearTaskCustomReminder(taskId)
                            if (notifId > 0) container.notificationHelper.cancelNotification(notifId)
                            WidgetUpdater.updateAllWidgets(context)
                        } finally {
                            pending.finish()
                        }
                    }
                }
                return
            }
            ScheduleAlarmManager.ACTION_TASK_REMINDER -> {
                val taskId = intent.getLongExtra(ScheduleAlarmManager.EXTRA_TASK_ID, -1L)
                if (taskId > 0L) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val task = container.repository.getTaskById(taskId)
                            if (task != null && !task.completed) {
                                val courseName = task.courseId?.let {
                                    container.repository.getCourseWithSessions(it)?.course?.name
                                }.orEmpty()
                                container.notificationHelper.showTaskReminderNotification(
                                    taskId = task.id,
                                    courseName = courseName,
                                    title = task.title,
                                    photoPath = task.photoPath
                                )
                            }
                            if (task != null) container.repository.clearTaskCustomReminder(taskId)
                        } finally {
                            pending.finish()
                        }
                    }
                }
                return
            }
            ScheduleAlarmManager.ACTION_SCHEDULE_ALARM -> {
                val eventTypeName = intent.getStringExtra(ScheduleAlarmManager.EXTRA_EVENT_TYPE) ?: return
                val eventType = runCatching { AlarmEventType.valueOf(eventTypeName) }.getOrNull() ?: return
                val courseId = intent.getLongExtra(ScheduleAlarmManager.EXTRA_COURSE_ID, -1L)
                val sessionId = intent.getLongExtra(ScheduleAlarmManager.EXTRA_SESSION_ID, -1L)
                val dateEpochDay = intent.getLongExtra(ScheduleAlarmManager.EXTRA_DATE_EPOCH_DAY, -1L)
                val exceptionId = intent.getLongExtra(ScheduleAlarmManager.EXTRA_EXCEPTION_ID, -1L)

                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        handleScheduledEvent(container, eventType, courseId, sessionId, dateEpochDay, exceptionId)
                        container.alarmManager.rescheduleAll()
                        WidgetUpdater.updateAllWidgets(context)
                        AppShortcutHelper.refreshDynamicShortcuts(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private suspend fun handleScheduledEvent(
        container: com.glintschedule.app.AppContainer,
        eventType: AlarmEventType,
        courseId: Long,
        sessionId: Long,
        dateEpochDay: Long,
        exceptionId: Long
    ) {
        if (eventType == AlarmEventType.MIDNIGHT_REFRESH || dateEpochDay <= 0L) {
            return
        }
        val config = container.repository.getSemesterConfig()
        val courses = container.repository.getAllCoursesWithSessions()
        val sectionTimes = container.repository.getSectionTimes()
        val exceptions = container.repository.getExceptions()
        val daySwaps = container.repository.getDaySwaps()
        val date = LocalDate.ofEpochDay(dateEpochDay)
        val todayClasses = ScheduleCalculator.getClassesForDate(
            date, config, courses, sectionTimes, exceptions, daySwaps
        )
        val instance = if (exceptionId > 0L) {
            todayClasses.firstOrNull { it.exceptionId == exceptionId }
        } else {
            todayClasses.firstOrNull { it.course.id == courseId && it.session.id == sessionId }
        } ?: return

        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        when (eventType) {
            AlarmEventType.PRE_CLASS_REMINDER -> {
                val summary = container.automationExecutor.executePreClassActions(
                    instance = instance,
                    timing = TriggerTiming.AT_REMINDER
                )
                if (instance.preConfig.enableReminder) {
                    container.notificationHelper.showPreClassNotification(
                        courseId = instance.course.id,
                        courseName = instance.course.name,
                        location = instance.effectiveLocation,
                        timeText = "${instance.startDateTime.format(fmt)}-${instance.endDateTime.format(fmt)}",
                        leadMinutes = instance.effectiveLeadMinutes,
                        config = instance.preConfig,
                        summary = summary
                    )
                }
            }
            AlarmEventType.CLASS_START -> {
                container.automationExecutor.executePreClassActions(
                    instance = instance,
                    timing = TriggerTiming.AT_CLASS_START
                )
            }
            AlarmEventType.CLASS_END -> {
                val hasNext = ScheduleCalculator.hasImminentNextClass(
                    justEnded = instance,
                    allClassesToday = todayClasses,
                    thresholdMinutes = 20L
                )
                val summary = container.automationExecutor.executePostClassActions(
                    instance = instance,
                    hasImminentNextClass = hasNext
                )
                if (instance.postConfig.enablePostReminder) {
                    container.notificationHelper.showPostClassNotification(
                        courseId = instance.course.id,
                        courseName = instance.course.name,
                        config = instance.postConfig,
                        summary = summary
                    )
                }
            }
            AlarmEventType.MIDNIGHT_REFRESH -> Unit
        }
    }
}
