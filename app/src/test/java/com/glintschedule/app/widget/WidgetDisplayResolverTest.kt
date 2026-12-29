package com.glintschedule.app.widget

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WidgetDisplayResolverTest {

    private val today = LocalDate.of(2026, 12, 29)
    private val tomorrow = today.plusDays(1)

    private fun fakeClass(name: String, date: LocalDate, startH: Int, endH: Int): ResolvedClassInstance {
        return ResolvedClassInstance(
            course = CourseEntity(id = startH.toLong(), name = name),
            session = CourseSessionEntity(id = startH.toLong(), courseId = startH.toLong(), dayOfWeek = date.dayOfWeek.value, startSection = 1, endSection = 2, weeksMask = 1L),
            weekNumber = 1,
            date = date,
            startDateTime = LocalDateTime.of(date, LocalTime.of(startH, 0)),
            endDateTime = LocalDateTime.of(date, LocalTime.of(endH, 0)),
            effectiveLocation = "教一-101",
            effectiveTeacher = "张老师",
            effectiveLeadMinutes = 15,
            effectivePostDelayMinutes = 0,
            preConfig = PreClassActionConfig(),
            postConfig = PostClassActionConfig()
        )
    }

    @Test
    fun hideFinishedRemovesEndedClassesButKeepsOngoingAndUpcoming() {
        val morning = fakeClass("早八高数", today, 8, 10)
        val current = fakeClass("光电子学", today, 14, 16)
        val evening = fakeClass("大学英语", today, 19, 21)
        val res = WidgetDisplayResolver.resolve(
            today = today,
            tomorrow = tomorrow,
            now = LocalDateTime.of(today, LocalTime.of(15, 0)),
            todayClasses = listOf(morning, current, evening),
            tomorrowClasses = emptyList(),
            hideFinished = true,
            autoTomorrow = true
        )
        assertFalse(res.isTomorrow)
        assertFalse(res.allTodayFinished)
        assertEquals(listOf("光电子学", "大学英语"), res.items.map { it.course.name })
    }

    @Test
    fun autoTomorrowSwitchesWhenTodayFinishedOrEmpty() {
        val morning = fakeClass("早八高数", today, 8, 10)
        val tmrMorning = fakeClass("明日数据结构", tomorrow, 8, 10)

        val afterFinish = WidgetDisplayResolver.resolve(
            today = today,
            tomorrow = tomorrow,
            now = LocalDateTime.of(today, LocalTime.of(18, 0)),
            todayClasses = listOf(morning),
            tomorrowClasses = listOf(tmrMorning),
            hideFinished = true,
            autoTomorrow = true
        )
        assertTrue(afterFinish.isTomorrow)
        assertTrue(afterFinish.allTodayFinished)
        assertEquals(listOf("明日数据结构"), afterFinish.items.map { it.course.name })

        val emptyToday = WidgetDisplayResolver.resolve(
            today = today,
            tomorrow = tomorrow,
            now = LocalDateTime.of(today, LocalTime.of(9, 0)),
            todayClasses = emptyList(),
            tomorrowClasses = listOf(tmrMorning),
            hideFinished = true,
            autoTomorrow = true
        )
        assertTrue(emptyToday.isTomorrow)
        assertFalse(emptyToday.allTodayFinished)
        assertEquals(listOf("明日数据结构"), emptyToday.items.map { it.course.name })
    }

    @Test
    fun staysOnTodayWhenAutoTomorrowDisabledOrTomorrowEmpty() {
        val morning = fakeClass("早八高数", today, 8, 10)
        val tmrMorning = fakeClass("明日数据结构", tomorrow, 8, 10)

        val disabled = WidgetDisplayResolver.resolve(
            today = today,
            tomorrow = tomorrow,
            now = LocalDateTime.of(today, LocalTime.of(18, 0)),
            todayClasses = listOf(morning),
            tomorrowClasses = listOf(tmrMorning),
            hideFinished = false,
            autoTomorrow = false
        )
        assertFalse(disabled.isTomorrow)
        assertTrue(disabled.allTodayFinished)
        assertEquals(listOf("早八高数"), disabled.items.map { it.course.name })

        val noTmr = WidgetDisplayResolver.resolve(
            today = today,
            tomorrow = tomorrow,
            now = LocalDateTime.of(today, LocalTime.of(18, 0)),
            todayClasses = listOf(morning),
            tomorrowClasses = emptyList(),
            hideFinished = true,
            autoTomorrow = true
        )
        assertFalse(noTmr.isTomorrow)
        assertTrue(noTmr.allTodayFinished)
        assertTrue(noTmr.items.isEmpty())
    }
}
