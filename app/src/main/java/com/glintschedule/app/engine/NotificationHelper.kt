package com.glintschedule.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.glintschedule.app.MainActivity
import com.glintschedule.app.R
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.model.NetworkAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.receiver.ScheduleAlarmReceiver
import com.glintschedule.app.ui.alarm.ReminderAlarmActivity
import com.glintschedule.app.util.AppShortcutHelper
import com.glintschedule.app.util.TaskPhotoStore
import java.time.format.DateTimeFormatter

data class IslandSendResult(
    val posted: Boolean,
    val missingNotificationPermission: Boolean,
    val statusHint: String
)

class NotificationHelper(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    fun ensureChannels() {
        val sysManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val strongAlarm = NotificationChannel(
            CHANNEL_STRONG_ALARM,
            context.getString(R.string.channel_strong_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_strong_alarm_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val reminder = NotificationChannel(
            CHANNEL_CLASS_REMINDER,
            context.getString(R.string.channel_class_reminder_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_class_reminder_desc)
            enableVibration(true)
        }

        val postClass = NotificationChannel(
            CHANNEL_POST_CLASS,
            context.getString(R.string.channel_post_class_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_post_class_desc)
        }

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING_STATUS,
            context.getString(R.string.channel_ongoing_status_name),
            // New channel ID with IMPORTANCE_HIGH (silent: no sound/vibration) so HyperOS 3 FocusPlugin
            // and Android 16 Live Updates immediately allow capsule promotion on existing installs.
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_ongoing_status_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        sysManager.createNotificationChannels(listOf(strongAlarm, reminder, postClass, ongoing))
    }

    fun showPreClassNotification(
        courseId: Long,
        courseName: String,
        location: String,
        timeText: String,
        leadMinutes: Int,
        config: PreClassActionConfig,
        summary: ExecutionSummary,
        notificationId: Int = courseId.toInt().coerceAtLeast(1000) + 1000
    ) {
        ensureChannels()
        val channelId = if (config.strongAlarmMode) CHANNEL_STRONG_ALARM else CHANNEL_CLASS_REMINDER

        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val locPart = if (location.isNotBlank()) " · @$location" else ""
        val leadPart = if (leadMinutes > 0) "${leadMinutes}分钟后上课" else "即将上课"
        val title = "$leadPart：$courseName$locPart"

        val lines = mutableListOf<String>()
        lines.add("时间：$timeText")
        if (summary.notes.isNotEmpty()) lines.add("已执行：${summary.notes.joinToString("、")}")
        if (summary.checklistItems.isNotEmpty()) {
            lines.add("课前清单：${summary.checklistItems.joinToString(" / ")}")
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle(title)
            .setContentText(lines.joinToString(" | "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (config.strongAlarmMode) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        if (!config.targetAppPackage.isNullOrBlank()) {
            val launchIntent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_LAUNCH_APP
                putExtra(EXTRA_PACKAGE_NAME, config.targetAppPackage)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val launchPi = PendingIntent.getBroadcast(
                context,
                notificationId + 1,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "打开${config.targetAppLabel ?: "应用"}", launchPi)
        }

        if (config.networkAction != NetworkAction.NONE) {
            val panelAction = if (config.networkAction == NetworkAction.OPEN_INTERNET_PANEL) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                else Settings.ACTION_WIFI_SETTINGS
            } else {
                Settings.ACTION_BLUETOOTH_SETTINGS
            }
            val panelIntent = PendingIntent.getActivity(
                context,
                notificationId + 2,
                Intent(panelAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val label = if (config.networkAction == NetworkAction.OPEN_INTERNET_PANEL) "网络设置" else "蓝牙设置"
            builder.addAction(0, label, panelIntent)
        }

        if (config.strongAlarmMode) {
            val fullScreenIntent = Intent(context, ReminderAlarmActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(ReminderAlarmActivity.EXTRA_COURSE_NAME, courseName)
                putExtra(ReminderAlarmActivity.EXTRA_LOCATION, location)
                putExtra(ReminderAlarmActivity.EXTRA_TIME_TEXT, timeText)
                putExtra(ReminderAlarmActivity.EXTRA_LEAD_MINUTES, leadMinutes)
                putExtra(ReminderAlarmActivity.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(ReminderAlarmActivity.EXTRA_TARGET_APP_PKG, config.targetAppPackage)
                putExtra(ReminderAlarmActivity.EXTRA_TARGET_APP_LABEL, config.targetAppLabel)
                putStringArrayListExtra(
                    ReminderAlarmActivity.EXTRA_CHECKLIST,
                    ArrayList(summary.checklistItems)
                )
            }
            val fullScreenPi = PendingIntent.getActivity(
                context,
                notificationId + 3,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setFullScreenIntent(fullScreenPi, true)
            builder.setOngoing(true)

            val dismissIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 4,
                Intent(context, ScheduleAlarmReceiver::class.java).apply {
                    action = ACTION_DISMISS_ALARM
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "关闭提醒", dismissIntent)
        }

        safeNotify(notificationId, builder.build())
    }

    fun showPostClassNotification(
        courseId: Long?,
        courseName: String,
        config: PostClassActionConfig,
        summary: ExecutionSummary,
        notificationId: Int = ((courseId ?: 999L).toInt().coerceAtLeast(1000)) + 5000
    ) {
        ensureChannels()
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lines = mutableListOf<String>()
        if (summary.notes.isNotEmpty()) lines.add(summary.notes.joinToString("、"))
        if (summary.checklistItems.isNotEmpty()) {
            lines.add("课后事项：${summary.checklistItems.joinToString(" / ")}")
        }
        if (lines.isEmpty()) lines.add("可以记录作业或准备下一节课")

        val builder = NotificationCompat.Builder(context, CHANNEL_POST_CLASS)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle("已下课：$courseName")
            .setContentText(lines.joinToString(" | "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        if (config.enableQuickHomeworkReply) {
            val remoteInput = RemoteInput.Builder(KEY_QUICK_HOMEWORK)
                .setLabel("输入作业或待办内容...")
                .build()
            val replyIntent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                action = ACTION_QUICK_ADD_HOMEWORK
                putExtra(EXTRA_COURSE_ID, courseId ?: -1L)
                putExtra(EXTRA_COURSE_NAME, courseName)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val replyPi = PendingIntent.getBroadcast(context, notificationId + 1, replyIntent, replyFlags)
            val action = NotificationCompat.Action.Builder(0, "+ 记作业/待办", replyPi)
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(false)
                .build()
            builder.addAction(action)
        }

        if (!config.targetAppPackage.isNullOrBlank()) {
            val launchPi = PendingIntent.getBroadcast(
                context,
                notificationId + 2,
                Intent(context, ScheduleAlarmReceiver::class.java).apply {
                    action = ACTION_LAUNCH_APP
                    putExtra(EXTRA_PACKAGE_NAME, config.targetAppPackage)
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "打开${config.targetAppLabel ?: "应用"}", launchPi)
        }

        val snapIntent = Intent(context, MainActivity::class.java).apply {
            action = AppShortcutHelper.ACTION_SNAP_HOMEWORK_PHOTO
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (courseId != null && courseId > 0L) putExtra(AppShortcutHelper.EXTRA_COURSE_ID, courseId)
            putExtra(AppShortcutHelper.EXTRA_COURSE_NAME, courseName)
        }
        val snapPi = PendingIntent.getActivity(
            context,
            notificationId + 3,
            snapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "拍板书", snapPi)

        safeNotify(notificationId, builder.build())
    }

    fun updateOngoingStatusNotification(enabled: Boolean, status: LiveScheduleStatus) {
        if (!enabled) {
            manager.cancel(NOTIFICATION_ID_ONGOING)
            return
        }
        ensureChannels()

        when (status) {
            is LiveScheduleStatus.InClass -> {
                val inst = status.instance
                val loc = if (inst.effectiveLocation.isNotBlank()) " @${inst.effectiveLocation}" else ""
                val content = "${inst.startDateTime.format(timeFmt)}-${inst.endDateTime.format(timeFmt)} · 距离下课"
                postChronometerNotification(
                    title = "上课中 · ${inst.course.name}$loc",
                    content = content,
                    courseId = inst.course.id.takeIf { it > 0L },
                    courseName = inst.course.name,
                    room = inst.effectiveLocation,
                    targetEpochMillis = status.endEpochMillis,
                    isOngoing = true
                )
            }
            is LiveScheduleStatus.UpcomingClass -> {
                val inst = status.instance
                val loc = if (inst.effectiveLocation.isNotBlank()) " @${inst.effectiveLocation}" else ""
                val content = "${inst.startDateTime.format(timeFmt)}-${inst.endDateTime.format(timeFmt)} · 距离上课"
                postChronometerNotification(
                    title = "下节课 · ${inst.course.name}$loc",
                    content = content,
                    courseId = inst.course.id.takeIf { it > 0L },
                    courseName = inst.course.name,
                    room = inst.effectiveLocation,
                    targetEpochMillis = status.startEpochMillis,
                    isOngoing = false
                )
            }
            LiveScheduleStatus.AllDoneToday, LiveScheduleStatus.NoClassToday -> {
                manager.cancel(NOTIFICATION_ID_ONGOING)
            }
        }
    }

    fun showTestIslandNotification(): IslandSendResult {
        ensureChannels()
        if (!manager.areNotificationsEnabled()) {
            return IslandSendResult(
                posted = false,
                missingNotificationPermission = true,
                statusHint = "尚未授予通知权限，请允许通知后重试"
            )
        }
        postChronometerNotification(
            title = "下节课 · 高等数学 @教三-204",
            content = "14:00-15:40 · 灵动岛/实况通知测试",
            courseId = null,
            courseName = "高等数学",
            room = "教三-204",
            targetEpochMillis = System.currentTimeMillis() + 15 * 60_000L,
            isOngoing = false,
            notificationId = NOTIFICATION_ID_ONGOING,
            progressPercent = 35
        )
        val promotedOk = DynamicIslandAdapter.canPostPromotedNotifications(context)
        val focusOk = DynamicIslandAdapter.checkHyperOsFocusPermission(context)
        val hint = when {
            focusOk == false && !promotedOk -> "通知已发出！系统未开放本应用超级岛/实况通知权限，请点上方“去开启权限”或查看通知栏"
            focusOk == false -> "通知已发出！HyperOS 焦点通知未授白名单，已降级为标准倒计时/Android 16 实况通道"
            !promotedOk -> "通知已发出！请在系统设置开启「实况通知 / 超级岛」权限以展示状态栏胶囊"
            else -> "已发送灵动岛 / 实况倒计时通知，请查看顶部状态栏或通知栏"
        }
        return IslandSendResult(posted = true, missingNotificationPermission = false, statusHint = hint)
    }

    private fun postChronometerNotification(
        title: String,
        content: String,
        courseId: Long? = null,
        courseName: String,
        room: String,
        targetEpochMillis: Long,
        isOngoing: Boolean,
        notificationId: Int = NOTIFICATION_ID_ONGOING,
        progressPercent: Int? = null
    ) {
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = android.app.Notification.Builder(context, CHANNEL_ONGOING_STATUS)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle(title)
            .setContentText(content)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(targetEpochMillis)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
            .setContentIntent(pi)

        // Quick action 1: inline reply "+ 记作业" (saves to separate confirm ID so island stays alive)
        val remoteInput = android.app.RemoteInput.Builder(KEY_QUICK_HOMEWORK)
            .setLabel("记一条作业/待办...")
            .build()
        val replyIntent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_QUICK_ADD_HOMEWORK
            putExtra(EXTRA_COURSE_ID, courseId ?: -1L)
            putExtra(EXTRA_COURSE_NAME, courseName)
            putExtra(EXTRA_NOTIFICATION_ID, 8050)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(context, notificationId + 11, replyIntent, replyFlags)
        val addHwAction = android.app.Notification.Action.Builder(null, "+ 记作业", replyPi)
            .addRemoteInput(remoteInput)
            .build()
        builder.addAction(addHwAction)

        // Quick action 2: instant camera capture "拍板书"
        val snapIntent = Intent(context, MainActivity::class.java).apply {
            action = AppShortcutHelper.ACTION_SNAP_HOMEWORK_PHOTO
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (courseId != null && courseId > 0L) putExtra(AppShortcutHelper.EXTRA_COURSE_ID, courseId)
            putExtra(AppShortcutHelper.EXTRA_COURSE_NAME, courseName)
        }
        val snapPi = PendingIntent.getActivity(
            context,
            notificationId + 12,
            snapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(android.app.Notification.Action.Builder(null, "拍板书", snapPi).build())

        DynamicIslandAdapter.applyToPlatformBuilder(
            context = context,
            builder = builder,
            mode = ThemePrefs.islandMode.value,
            title = title,
            subtitle = content,
            courseName = courseName,
            room = room,
            isOngoing = isOngoing,
            notificationId = notificationId,
            progressPercent = progressPercent
        )

        safeNotify(notificationId, builder.build())
    }

    fun showTaskReminderNotification(
        taskId: Long,
        courseName: String,
        title: String,
        photoPath: String?
    ) {
        ensureChannels()
        val notifId = 7000 + (taskId.toInt() and 0x7FF)
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                action = AppShortcutHelper.ACTION_TASKS
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val completeIntent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_COMPLETE_TASK
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val completePi = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val header = if (courseName.isNotBlank()) "作业提醒 · $courseName" else "待办提醒"
        val builder = NotificationCompat.Builder(context, CHANNEL_CLASS_REMINDER)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle(header)
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, "✓ 标记已完成", completePi)

        if (!photoPath.isNullOrBlank()) {
            TaskPhotoStore.decodeThumbnail(photoPath, 720)?.let { bmp ->
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(bmp)
                        .setSummaryText(title)
                )
            }
        }
        safeNotify(notifId, builder.build())
    }

    fun updateHomeworkSavedConfirmation(notificationId: Int, courseName: String, text: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_POST_CLASS)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle("已记录待办 · $courseName")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        safeNotify(notificationId, notification)
    }

    fun cancelNotification(id: Int) {
        manager.cancel(id)
    }

    private fun safeNotify(id: Int, notification: android.app.Notification) {
        runCatching {
            if (manager.areNotificationsEnabled()) {
                manager.notify(id, notification)
            }
        }
    }

    companion object {
        const val CHANNEL_STRONG_ALARM = "channel_strong_alarm"
        const val CHANNEL_CLASS_REMINDER = "channel_class_reminder"
        const val CHANNEL_POST_CLASS = "channel_post_class"
        const val CHANNEL_ONGOING_STATUS = "channel_live_island_v2"

        const val NOTIFICATION_ID_ONGOING = 8001

        const val ACTION_QUICK_ADD_HOMEWORK = "com.glintschedule.app.ACTION_QUICK_ADD_HOMEWORK"
        const val ACTION_COMPLETE_TASK = "com.glintschedule.app.ACTION_COMPLETE_TASK"
        const val ACTION_LAUNCH_APP = "com.glintschedule.app.ACTION_LAUNCH_APP"
        const val ACTION_DISMISS_ALARM = "com.glintschedule.app.ACTION_DISMISS_ALARM"

        const val KEY_QUICK_HOMEWORK = "key_quick_homework"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_COURSE_NAME = "extra_course_name"
        const val EXTRA_TASK_ID = "extra_task_id"
    }
}
