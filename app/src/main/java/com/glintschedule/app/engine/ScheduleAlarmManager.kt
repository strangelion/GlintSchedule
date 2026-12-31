package com.glintschedule.app.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.glintschedule.app.MainActivity
import com.glintschedule.app.data.repository.ScheduleRepository
import com.glintschedule.app.receiver.ScheduleAlarmReceiver
import java.time.LocalDateTime

class ScheduleAlarmManager(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val notificationHelper: NotificationHelper
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs: SharedPreferences =
        context.getSharedPreferences("scheduled_alarms_prefs", Context.MODE_PRIVATE)

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    suspend fun rescheduleAll() {
        cancelPreviouslyScheduled()

        val config = repository.getSemesterConfig()
        val courses = repository.getAllCoursesWithSessions()
        val sectionTimes = repository.getSectionTimes()
        val exceptions = repository.getExceptions()
        val daySwaps = repository.getDaySwaps()
        val now = LocalDateTime.now()

        // Refresh ongoing status notification using zero-polling Chronometer
        val todayClasses = ScheduleCalculator.getClassesForDate(
            now.toLocalDate(), config, courses, sectionTimes, exceptions, daySwaps
        )
        notificationHelper.updateOngoingStatusNotification(
            enabled = config.showOngoingNotification,
            status = ScheduleCalculator.computeLiveStatus(now, todayClasses)
        )

        val upcoming = ScheduleCalculator.computeUpcomingEvents(
            now = now,
            config = config,
            coursesWithSessions = courses,
            sectionTimes = sectionTimes,
            exceptions = exceptions,
            daySwaps = daySwaps,
            horizonDays = 3,
            maxEvents = 16
        )

        val scheduledCodes = mutableSetOf<String>()
        val exactAllowed = canScheduleExactAlarms()

        for (event in upcoming) {
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_SCHEDULE_ALARM
                putExtra(EXTRA_EVENT_TYPE, event.eventType.name)
                if (event.instance != null) {
                    putExtra(EXTRA_COURSE_ID, event.instance.course.id)
                    putExtra(EXTRA_SESSION_ID, event.instance.session.id)
                    putExtra(EXTRA_DATE_EPOCH_DAY, event.instance.date.toEpochDay())
                    putExtra(EXTRA_EXCEPTION_ID, event.instance.exceptionId ?: -1L)
                }
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                event.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (event.isStrongAlarm && exactAllowed) {
                    val showIntent = PendingIntent.getActivity(
                        context,
                        event.requestCode,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(event.triggerAtMillis, showIntent),
                        pendingIntent
                    )
                } else if (exactAllowed) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        event.triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        event.triggerAtMillis,
                        pendingIntent
                    )
                }
                scheduledCodes.add(event.requestCode.toString())
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    event.triggerAtMillis,
                    pendingIntent
                )
                scheduledCodes.add(event.requestCode.toString())
            }
        }

        prefs.edit().putStringSet(KEY_CODES, scheduledCodes).apply()

        // Schedule custom timed homework/task reminder alarms
        val taskCodes = mutableSetOf<String>()
        val pendingTasks = repository.getPendingCustomReminderTasks(System.currentTimeMillis()).take(16)
        for (task in pendingTasks) {
            val triggerAt = task.customReminderAtMillis ?: continue
            val reqCode = 900_000 + (task.id.toInt() and 0xFFFF)
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_TASK_REMINDER
                putExtra(EXTRA_TASK_ID, task.id)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (exactAllowed) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
                taskCodes.add(reqCode.toString())
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                taskCodes.add(reqCode.toString())
            }
        }
        prefs.edit().putStringSet(KEY_TASK_CODES, taskCodes).apply()
    }

    private fun cancelPreviouslyScheduled() {
        val oldCodes = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        for (codeStr in oldCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_SCHEDULE_ALARM
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        val oldTaskCodes = prefs.getStringSet(KEY_TASK_CODES, emptySet()).orEmpty()
        for (codeStr in oldTaskCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_TASK_REMINDER
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        prefs.edit().remove(KEY_CODES).remove(KEY_TASK_CODES).apply()
    }

    companion object {
        const val ACTION_SCHEDULE_ALARM = "com.glintschedule.app.ACTION_SCHEDULE_ALARM"
        const val ACTION_TASK_REMINDER = "com.glintschedule.app.ACTION_TASK_REMINDER"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_EVENT_TYPE = "extra_event_type"
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_DATE_EPOCH_DAY = "extra_date_epoch_day"
        const val EXTRA_EXCEPTION_ID = "extra_exception_id"
        private const val KEY_CODES = "request_codes"
        private const val KEY_TASK_CODES = "task_request_codes"
    }
}
