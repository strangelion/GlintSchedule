package com.glintschedule.app.util

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.MainActivity
import com.glintschedule.app.R
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.engine.ScheduleCalculator
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime

enum class ClassRelation {
    ONGOING,
    JUST_ENDED,
    UPCOMING
}

data class RelevantClassMatch(
    val instance: ResolvedClassInstance,
    val relation: ClassRelation
)

/**
 * Manages cross-brand dynamic launcher long-press shortcuts (context-aware quick homework
 * and instant blackboard/homework photo capture) and OEM desktop shortcut permissions.
 */
object AppShortcutHelper {
    const val ACTION_TODAY = "com.glintschedule.app.SHORTCUT_TODAY"
    const val ACTION_ADD_COURSE = "com.glintschedule.app.SHORTCUT_ADD_COURSE"
    const val ACTION_IMPORT = "com.glintschedule.app.SHORTCUT_IMPORT"
    const val ACTION_EXCEPTIONS = "com.glintschedule.app.SHORTCUT_EXCEPTIONS"
    const val ACTION_TASKS = "com.glintschedule.app.SHORTCUT_TASKS"
    const val ACTION_QUICK_HOMEWORK = "com.glintschedule.app.SHORTCUT_QUICK_HOMEWORK"
    const val ACTION_SNAP_HOMEWORK_PHOTO = "com.glintschedule.app.SHORTCUT_SNAP_HOMEWORK_PHOTO"

    const val EXTRA_COURSE_ID = "shortcut_course_id"
    const val EXTRA_COURSE_NAME = "shortcut_course_name"

    private const val ID_DYNAMIC_HOMEWORK = "dynamic_quick_homework"
    private const val ID_DYNAMIC_CAMERA = "dynamic_snap_photo"
    private const val MIUI_OP_INSTALL_SHORTCUT = 10017

    /**
     * Resolves the most contextually relevant class for quick homework / photo capture:
     * 1. Ongoing class right now
     * 2. Class that just ended within [postClassGraceMinutes]
     * 3. Next upcoming class today
     */
    internal fun resolveRelevantClass(
        classes: List<ResolvedClassInstance>,
        now: LocalDateTime,
        postClassGraceMinutes: Long = 25L
    ): RelevantClassMatch? {
        val ongoing = classes.firstOrNull { !now.isBefore(it.startDateTime) && !now.isAfter(it.endDateTime) }
        if (ongoing != null) return RelevantClassMatch(ongoing, ClassRelation.ONGOING)

        val justEnded = classes
            .filter { now.isAfter(it.endDateTime) && !now.isAfter(it.endDateTime.plusMinutes(postClassGraceMinutes)) }
            .maxByOrNull { it.endDateTime }
        if (justEnded != null) return RelevantClassMatch(justEnded, ClassRelation.JUST_ENDED)

        val upcoming = classes
            .filter { now.isBefore(it.startDateTime) }
            .minByOrNull { it.startDateTime }
        if (upcoming != null) return RelevantClassMatch(upcoming, ClassRelation.UPCOMING)

        return null
    }

    fun isDesktopShortcutPermissionGranted(context: Context): Boolean? {
        val m = Build.MANUFACTURER.lowercase()
        val isXiaomi = m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
        if (!isXiaomi) return null
        return runCatching {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = ops.javaClass.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val mode = method.invoke(ops, MIUI_OP_INSTALL_SHORTCUT, Process.myUid(), context.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    fun openDesktopShortcutPermissionSettings(context: Context) {
        val candidates = listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                putExtra("extra_pkgname", context.packageName)
            },
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                putExtra("extra_pkgname", context.packageName)
            }
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
                return
            }
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun refreshDynamicShortcuts(context: Context) {
        runCatching {
            val app = context.applicationContext as? GlintScheduleApp ?: return
            val today = LocalDate.now()
            val now = LocalDateTime.now()
            val classes = runBlocking {
                val cfg = app.container.repository.getSemesterConfig()
                val courses = app.container.repository.getAllCoursesWithSessions()
                val times = app.container.repository.getSectionTimes()
                val exceptions = app.container.repository.getExceptions()
                val daySwaps = app.container.repository.getDaySwaps()
                ScheduleCalculator.getClassesForDate(today, cfg, courses, times, exceptions, daySwaps)
            }

            val match = resolveRelevantClass(classes, now)
            val courseId = match?.instance?.course?.id?.takeIf { it > 0L }
            val courseName = match?.instance?.course?.name
            val shortName = courseName?.take(5)

            val hwShort = when (match?.relation) {
                ClassRelation.ONGOING -> "记作业·$shortName"
                ClassRelation.JUST_ENDED -> "补作业·$shortName"
                ClassRelation.UPCOMING -> "记待办·$shortName"
                null -> "速记作业"
            }
            val hwLong = when (match?.relation) {
                ClassRelation.ONGOING -> "为当前课程「$courseName」快速记作业"
                ClassRelation.JUST_ENDED -> "为刚结束的「$courseName」记录课后作业"
                ClassRelation.UPCOMING -> "为下节课「$courseName」添加准备/作业"
                null -> "快速记录作业或待办"
            }

            val camShort = if (shortName != null) "拍板书·$shortName" else "拍照记作业"
            val camLong = if (courseName != null) "立刻拍照并绑定到「$courseName」" else "立刻拍照记录板书或作业"

            val hwShortcut = ShortcutInfoCompat.Builder(context, ID_DYNAMIC_HOMEWORK)
                .setShortLabel(hwShort)
                .setLongLabel(hwLong)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_homework))
                .setRank(0)
                .setIntent(
                    Intent(context, MainActivity::class.java).apply {
                        action = ACTION_QUICK_HOMEWORK
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        if (courseId != null) putExtra(EXTRA_COURSE_ID, courseId)
                        if (!courseName.isNullOrBlank()) putExtra(EXTRA_COURSE_NAME, courseName)
                    }
                )
                .build()

            val camShortcut = ShortcutInfoCompat.Builder(context, ID_DYNAMIC_CAMERA)
                .setShortLabel(camShort)
                .setLongLabel(camLong)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_camera))
                .setRank(1)
                .setIntent(
                    Intent(context, MainActivity::class.java).apply {
                        action = ACTION_SNAP_HOMEWORK_PHOTO
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        if (courseId != null) putExtra(EXTRA_COURSE_ID, courseId)
                        if (!courseName.isNullOrBlank()) putExtra(EXTRA_COURSE_NAME, courseName)
                    }
                )
                .build()

            ShortcutManagerCompat.setDynamicShortcuts(context, listOf(hwShortcut, camShortcut))
        }
    }
}
