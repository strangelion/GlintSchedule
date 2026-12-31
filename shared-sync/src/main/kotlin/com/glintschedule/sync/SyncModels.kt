package com.glintschedule.sync

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@Serializable
data class SyncSemesterConfig(
    val semesterName: String = "默认学期",
    val startDateEpochDay: Long = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay(),
    val totalWeeks: Int = 20,
    val showWeekends: Boolean = true,
    val defaultPreClassLeadMinutes: Int = 15,
    val defaultPostClassDelayMinutes: Int = 0
)

@Serializable
data class SyncSectionTime(
    val sectionNumber: Int,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int
)

@Serializable
data class SyncSession(
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val startSection: Int,
    val endSection: Int,
    val locationOverride: String? = null,
    val teacherOverride: String? = null,
    val weeksMask: Long
)

@Serializable
data class SyncCourse(
    val syncKey: String = "",
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val colorHex: String = "#5B8FB9",
    val note: String = "",
    val credits: Float = 0f,
    val isUnscheduled: Boolean = false,
    val sessions: List<SyncSession> = emptyList()
)

@Serializable
data class SyncTask(
    val syncKey: String = "",
    val courseSyncKey: String? = null,
    val courseName: String? = null,
    val title: String,
    val triggerPhase: String = "POST_CLASS",
    val isRecurring: Boolean = false,
    val completed: Boolean = false,
    val targetDateEpochDay: Long? = null,
    val remindBeforeNextClass: Boolean = true,
    val customReminderAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class SyncException(
    val syncKey: String = "",
    val type: String, // CANCELLED / MOVED / EXTRA / EXAM
    val courseSyncKey: String? = null,
    val courseName: String? = null,
    val originalDateEpochDay: Long? = null,
    val targetDateEpochDay: Long? = null,
    val targetStartSection: Int? = null,
    val targetEndSection: Int? = null,
    val targetStartMinuteOfDay: Int? = null,
    val targetEndMinuteOfDay: Int? = null,
    val titleOverride: String? = null,
    val locationOverride: String? = null,
    val note: String = ""
)

@Serializable
data class SyncDaySwap(
    val dateEpochDay: Long,
    val mode: String, // HOLIDAY / USE_WEEKDAY
    val sourceDayOfWeek: Int? = null,
    val sourceWeekOverride: Int? = null,
    val label: String = ""
)

@Serializable
data class GlintSyncSnapshot(
    val formatVersion: Int = 2,
    val deviceId: String = "unknown",
    val deviceName: String = "未知设备",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val semester: SyncSemesterConfig = SyncSemesterConfig(),
    val sectionTimes: List<SyncSectionTime> = SyncWeekMask.defaultSectionTimes(),
    val courses: List<SyncCourse> = emptyList(),
    val tasks: List<SyncTask> = emptyList(),
    val exceptions: List<SyncException> = emptyList(),
    val daySwaps: List<SyncDaySwap> = emptyList()
)

object SyncWeekMask {
    const val MAX_WEEK_BIT = 60

    fun fromRange(startWeek: Int, endWeek: Int, oddOnly: Boolean = false, evenOnly: Boolean = false): Long {
        val s = startWeek.coerceIn(1, MAX_WEEK_BIT)
        val e = endWeek.coerceIn(s, MAX_WEEK_BIT)
        var mask = 0L
        for (w in s..e) {
            if (oddOnly && w % 2 == 0) continue
            if (evenOnly && w % 2 == 1) continue
            mask = mask or (1L shl (w - 1))
        }
        return mask
    }

    fun isActiveInWeek(mask: Long, week: Int): Boolean {
        if (week !in 1..MAX_WEEK_BIT) return false
        return (mask and (1L shl (week - 1))) != 0L
    }

    fun formatWeeks(mask: Long): String {
        if (mask == 0L) return "无周次"
        val weeks = (1..MAX_WEEK_BIT).filter { isActiveInWeek(mask, it) }
        if (weeks.isEmpty()) return "无周次"
        if (weeks.size == 1) return "第${weeks[0]}周"

        val allOdd = weeks.all { it % 2 == 1 }
        val allEven = weeks.all { it % 2 == 0 }
        val step = if (allOdd || allEven) 2 else 1

        val ranges = mutableListOf<String>()
        var start = weeks.first()
        var prev = start
        for (i in 1 until weeks.size) {
            val cur = weeks[i]
            if (cur - prev == step) {
                prev = cur
            } else {
                ranges.add(if (start == prev) "$start" else "$start-$prev")
                start = cur
                prev = cur
            }
        }
        ranges.add(if (start == prev) "$start" else "$start-$prev")
        val suffix = when {
            allOdd && weeks.size > 1 -> " (单)"
            allEven && weeks.size > 1 -> " (双)"
            else -> ""
        }
        return "第${ranges.joinToString(",")}周$suffix"
    }

    fun currentWeekNumber(startDateEpochDay: Long, today: LocalDate = LocalDate.now()): Int {
        val start = LocalDate.ofEpochDay(startDateEpochDay)
        val days = ChronoUnit.DAYS.between(start, today)
        if (days < 0) return 0
        return (days / 7L).toInt() + 1
    }

    fun dateForWeekAndDay(startDateEpochDay: Long, week: Int, dayOfWeek: Int): LocalDate {
        val start = LocalDate.ofEpochDay(startDateEpochDay)
        return start.plusDays((week - 1).toLong() * 7L + (dayOfWeek - 1).toLong())
    }

    fun defaultSectionTimes(): List<SyncSectionTime> = listOf(
        SyncSectionTime(1, 8 * 60, 8 * 60 + 45),
        SyncSectionTime(2, 8 * 60 + 55, 9 * 60 + 40),
        SyncSectionTime(3, 10 * 60, 10 * 60 + 45),
        SyncSectionTime(4, 10 * 60 + 55, 11 * 60 + 40),
        SyncSectionTime(5, 14 * 60, 14 * 60 + 45),
        SyncSectionTime(6, 14 * 60 + 55, 15 * 60 + 40),
        SyncSectionTime(7, 16 * 60, 16 * 60 + 45),
        SyncSectionTime(8, 16 * 60 + 55, 17 * 60 + 40),
        SyncSectionTime(9, 19 * 60, 19 * 60 + 45),
        SyncSectionTime(10, 19 * 60 + 55, 20 * 60 + 40),
        SyncSectionTime(11, 20 * 60 + 50, 21 * 60 + 35),
        SyncSectionTime(12, 21 * 60 + 45, 22 * 60 + 30)
    )

    fun formatMinute(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    fun weekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> ""
    }
}

object SyncKeyGenerator {
    fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), " ")

    fun courseKey(name: String, teacher: String = ""): String {
        val n = normalize(name)
        val t = normalize(teacher)
        return if (t.isNotEmpty()) "c:$n|$t" else "c:$n"
    }

    fun taskKey(title: String, courseName: String? = null, createdAtMillis: Long = 0L): String {
        val t = normalize(title)
        val c = normalize(courseName.orEmpty())
        val bucket = if (createdAtMillis > 0L) createdAtMillis / 1000L else 0L
        return "t:$c|$t|$bucket"
    }

    fun exceptionKey(
        type: String,
        courseName: String?,
        originalDateEpochDay: Long?,
        targetDateEpochDay: Long?,
        targetStartSection: Int?,
        titleOverride: String?
    ): String {
        val namePart = normalize(titleOverride?.takeIf { it.isNotBlank() } ?: courseName.orEmpty())
        return "e:${type.uppercase()}|$namePart|${originalDateEpochDay ?: -1}|${targetDateEpochDay ?: -1}|${targetStartSection ?: -1}"
    }
}
