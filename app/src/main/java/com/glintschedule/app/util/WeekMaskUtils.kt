package com.glintschedule.app.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class WeekMode {
    ALL, ODD, EVEN
}

object WeekMaskUtils {
    const val MIN_WEEK = 1
    const val MAX_WEEK = 30

    fun fromRange(start: Int, end: Int, mode: WeekMode = WeekMode.ALL): Long {
        val s = start.coerceIn(MIN_WEEK, MAX_WEEK)
        val e = end.coerceIn(s, MAX_WEEK)
        var mask = 0L
        for (w in s..e) {
            val include = when (mode) {
                WeekMode.ALL -> true
                WeekMode.ODD -> w % 2 == 1
                WeekMode.EVEN -> w % 2 == 0
            }
            if (include) {
                mask = mask or (1L shl (w - 1))
            }
        }
        return mask
    }

    fun fromWeeks(weeks: Collection<Int>): Long {
        var mask = 0L
        for (w in weeks) {
            if (w in MIN_WEEK..MAX_WEEK) {
                mask = mask or (1L shl (w - 1))
            }
        }
        return mask
    }

    fun toggleWeek(mask: Long, week: Int): Long {
        if (week !in MIN_WEEK..MAX_WEEK) return mask
        return mask xor (1L shl (week - 1))
    }

    fun shiftWeeks(mask: Long, delta: Int, maxWeeks: Int = MAX_WEEK): Long {
        val clampedMax = maxWeeks.coerceIn(MIN_WEEK, MAX_WEEK)
        val shifted = toWeekList(mask, MAX_WEEK)
            .map { it + delta }
            .filter { it in MIN_WEEK..clampedMax }
        return fromWeeks(shifted)
    }

    fun toWeekList(mask: Long, maxWeeks: Int = 25): List<Int> {
        val limit = maxWeeks.coerceIn(MIN_WEEK, MAX_WEEK)
        val result = mutableListOf<Int>()
        for (w in MIN_WEEK..limit) {
            if (isActiveInWeek(mask, w)) {
                result.add(w)
            }
        }
        return result
    }

    fun isActiveInWeek(mask: Long, week: Int): Boolean {
        if (week !in MIN_WEEK..MAX_WEEK) return false
        return (mask and (1L shl (week - 1))) != 0L
    }

    fun formatWeeks(mask: Long, maxWeeks: Int = 25): String {
        val weeks = toWeekList(mask, maxWeeks)
        if (weeks.isEmpty()) return "未选择周次"
        if (weeks.size == 1) return "第${weeks.first()}周"

        val first = weeks.first()
        val last = weeks.last()
        val allOdd = weeks.all { it % 2 == 1 }
        val allEven = weeks.all { it % 2 == 0 }

        if (allOdd && weeks.size > 1) {
            val expectedCount = ((last - first) / 2) + 1
            if (weeks.size == expectedCount) {
                return "${first}-${last}周(单)"
            }
        }
        if (allEven && weeks.size > 1) {
            val expectedCount = ((last - first) / 2) + 1
            if (weeks.size == expectedCount) {
                return "${first}-${last}周(双)"
            }
        }

        val ranges = mutableListOf<String>()
        var rangeStart = weeks[0]
        var prev = weeks[0]
        for (i in 1 until weeks.size) {
            val cur = weeks[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                ranges.add(if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev")
                rangeStart = cur
                prev = cur
            }
        }
        ranges.add(if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev")
        return ranges.joinToString(",") + "周"
    }

    /**
     * Parses common Chinese university academic portal week strings:
     * e.g., "1-16周", "1-15(单)", "2-16双周", "第1-8周,10-16周", "3,5,7周", "1-16周(单周)"
     */
    fun parseWeeksString(raw: String, maxWeeks: Int = 25): Long {
        if (raw.isBlank()) return 0L
        val normalized = raw
            .replace('，', ',')
            .replace('、', ',')
            .replace('；', ',')
            .replace(';', ',')
            .replace('—', '-')
            .replace('–', '-')
            .replace('～', '-')
            .replace('~', '-')
            .replace('至', '-')
            .replace('（', '(')
            .replace('）', ')')
            .replace("第", "")
            .replace(" ", "")

        val parts = normalized.split(',').filter { it.isNotBlank() }
        var mask = 0L
        val rangeRegex = Regex("(\\d+)(?:-(\\d+))?")

        for (part in parts) {
            val mode = when {
                part.contains("单") -> WeekMode.ODD
                part.contains("双") -> WeekMode.EVEN
                else -> WeekMode.ALL
            }
            val match = rangeRegex.find(part) ?: continue
            val start = match.groupValues[1].toIntOrNull() ?: continue
            val end = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: start
            val safeStart = minOf(start, end).coerceIn(MIN_WEEK, maxWeeks)
            val safeEnd = maxOf(start, end).coerceIn(MIN_WEEK, maxWeeks)
            mask = mask or fromRange(safeStart, safeEnd, mode)
        }
        return mask
    }

    fun currentWeekNumber(
        semesterStartEpochDay: Long,
        today: LocalDate = LocalDate.now()
    ): Int {
        val startMonday = LocalDate.ofEpochDay(semesterStartEpochDay)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val daysDiff = ChronoUnit.DAYS.between(startMonday, today)
        return Math.floorDiv(daysDiff, 7L).toInt() + 1
    }

    fun daysUntilSemesterStart(
        semesterStartEpochDay: Long,
        today: LocalDate = LocalDate.now()
    ): Long {
        val startMonday = LocalDate.ofEpochDay(semesterStartEpochDay)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return ChronoUnit.DAYS.between(today, startMonday)
    }

    fun formatSemesterStatus(
        semesterStartEpochDay: Long,
        totalWeeks: Int,
        today: LocalDate = LocalDate.now()
    ): String {
        val week = currentWeekNumber(semesterStartEpochDay, today)
        return when {
            week < 1 -> {
                val days = daysUntilSemesterStart(semesterStartEpochDay, today).coerceAtLeast(1L)
                "未开学 · 距开学${days}天"
            }
            week > totalWeeks -> "已结课 · 假期中"
            else -> "第${week}周"
        }
    }

    fun dateForWeekAndDay(
        semesterStartEpochDay: Long,
        week: Int,
        dayOfWeek: Int
    ): LocalDate {
        val startMonday = LocalDate.ofEpochDay(semesterStartEpochDay)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return startMonday.plusDays(((week - 1).toLong() * 7L) + (dayOfWeek - 1).toLong())
    }

    fun currentMondayEpochDay(today: LocalDate = LocalDate.now()): Long {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
    }

    fun dayOfWeekLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周$dayOfWeek"
    }

    fun dayOfWeekShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> "$dayOfWeek"
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val safe = minuteOfDay.coerceIn(0, 24 * 60 - 1)
        val h = safe / 60
        val m = safe % 60
        return "%02d:%02d".format(h, m)
    }

    fun parseMinuteOfDay(text: String, fallback: Int = 8 * 60): Int {
        val parts = text.trim().split(":")
        if (parts.size != 2) return fallback
        val h = parts[0].toIntOrNull() ?: return fallback
        val m = parts[1].toIntOrNull() ?: return fallback
        if (h !in 0..23 || m !in 0..59) return fallback
        return h * 60 + m
    }
}
