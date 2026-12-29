package com.glintschedule.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeekMaskUtilsTest {

    @Test
    fun rangeOddEvenAndFormatRoundTrip() {
        val all = WeekMaskUtils.fromRange(1, 16, WeekMode.ALL)
        assertEquals((1..16).toList(), WeekMaskUtils.toWeekList(all))
        assertEquals("1-16周", WeekMaskUtils.formatWeeks(all))

        val odd = WeekMaskUtils.fromRange(1, 15, WeekMode.ODD)
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), WeekMaskUtils.toWeekList(odd))
        assertEquals("1-15周(单)", WeekMaskUtils.formatWeeks(odd))
        assertTrue(WeekMaskUtils.isActiveInWeek(odd, 3))
        assertFalse(WeekMaskUtils.isActiveInWeek(odd, 4))

        val even = WeekMaskUtils.fromRange(2, 16, WeekMode.EVEN)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), WeekMaskUtils.toWeekList(even))
        assertEquals("2-16周(双)", WeekMaskUtils.formatWeeks(even))
    }

    @Test
    fun parseChinesePortalWeekStrings() {
        assertEquals(WeekMaskUtils.fromRange(1, 16), WeekMaskUtils.parseWeeksString("1-16周"))
        assertEquals(WeekMaskUtils.fromRange(1, 15, WeekMode.ODD), WeekMaskUtils.parseWeeksString("1-15(单)"))
        assertEquals(WeekMaskUtils.fromRange(2, 14, WeekMode.EVEN), WeekMaskUtils.parseWeeksString("2-14双周"))
        assertEquals(
            WeekMaskUtils.fromWeeks(listOf(1, 2, 3, 4, 7, 10, 11, 12)),
            WeekMaskUtils.parseWeeksString("第1-4周,7,10-12周")
        )
    }

    @Test
    fun shiftAndToggleWeeks() {
        val mask = WeekMaskUtils.fromWeeks(listOf(1, 2, 5))
        assertEquals(listOf(2, 3, 6), WeekMaskUtils.toWeekList(WeekMaskUtils.shiftWeeks(mask, 1)))
        val toggled = WeekMaskUtils.toggleWeek(mask, 2)
        assertEquals(listOf(1, 5), WeekMaskUtils.toWeekList(toggled))
    }

    @Test
    fun currentWeekNumberAndDateCalculation() {
        val startMonday = LocalDate.of(2026, 9, 7)
        assertEquals(1, WeekMaskUtils.currentWeekNumber(startMonday.toEpochDay(), LocalDate.of(2026, 9, 7)))
        assertEquals(1, WeekMaskUtils.currentWeekNumber(startMonday.toEpochDay(), LocalDate.of(2026, 9, 13)))
        assertEquals(2, WeekMaskUtils.currentWeekNumber(startMonday.toEpochDay(), LocalDate.of(2026, 9, 14)))
        assertEquals(
            LocalDate.of(2026, 9, 16),
            WeekMaskUtils.dateForWeekAndDay(startMonday.toEpochDay(), week = 2, dayOfWeek = 3)
        )
    }

    @Test
    fun formatSemesterStatusHandlesPreSemesterInSemesterAndVacation() {
        val startMonday = LocalDate.of(2027, 3, 1)
        assertEquals(
            "未开学 · 距开学10天",
            WeekMaskUtils.formatSemesterStatus(startMonday.toEpochDay(), totalWeeks = 20, today = startMonday.minusDays(10))
        )
        assertEquals(
            "第2周",
            WeekMaskUtils.formatSemesterStatus(startMonday.toEpochDay(), totalWeeks = 20, today = startMonday.plusDays(9))
        )
        assertEquals(
            "已结课 · 假期中",
            WeekMaskUtils.formatSemesterStatus(startMonday.toEpochDay(), totalWeeks = 20, today = startMonday.plusWeeks(21))
        )
    }
}
