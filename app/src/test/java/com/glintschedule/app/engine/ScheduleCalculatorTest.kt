package com.glintschedule.app.engine

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.DaySwapMode
import com.glintschedule.app.data.db.GlintScheduleDatabase
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.model.AudioAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.util.WeekMaskUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleCalculatorTest {

    private val monday = LocalDate.of(2026, 9, 7)
    private val times = GlintScheduleDatabase.defaultSectionTimes()
    private val semester = SemesterConfigEntity(
        id = 1,
        semesterName = "测试学期",
        startDateEpochDay = monday.toEpochDay(),
        totalWeeks = 20,
        defaultPreClassLeadMinutes = 15,
        defaultPostClassDelayMinutes = 0,
        defaultPreActionsJson = AutomationRuleResolver.encodePre(PreClassActionConfig(audioAction = AudioAction.SILENT)),
        defaultPostActionsJson = AutomationRuleResolver.encodePost(PostClassActionConfig())
    )

    private val math = CourseWithSessions(
        course = CourseEntity(id = 1, name = "高等数学", location = "教一-101"),
        sessions = listOf(
            CourseSessionEntity(id = 11, courseId = 1, dayOfWeek = 1, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16))
        )
    )
    private val physics = CourseWithSessions(
        course = CourseEntity(
            id = 2,
            name = "大学物理实验",
            location = "实验楼-302",
            overrideAutomation = true,
            preClassLeadMinutes = 30,
            preActionsJson = AutomationRuleResolver.encodePre(PreClassActionConfig(strongAlarmMode = true, audioAction = AudioAction.VIBRATE))
        ),
        sessions = listOf(
            CourseSessionEntity(id = 21, courseId = 2, dayOfWeek = 1, startSection = 3, endSection = 4, weeksMask = WeekMaskUtils.fromRange(1, 16))
        )
    )
    private val mooc = CourseWithSessions(
        course = CourseEntity(id = 3, name = "慕课网课", isUnscheduled = true),
        sessions = emptyList()
    )

    @Test
    fun resolvesDateClassesAndPerCourseOverride() {
        val classes = ScheduleCalculator.getClassesForDate(monday, semester, listOf(physics, math, mooc), times)
        assertEquals(2, classes.size)
        assertEquals("高等数学", classes[0].course.name)
        assertEquals(15, classes[0].effectiveLeadMinutes)
        assertEquals(AudioAction.SILENT, classes[0].preConfig.audioAction)

        assertEquals("大学物理实验", classes[1].course.name)
        assertEquals(30, classes[1].effectiveLeadMinutes)
        assertTrue(classes[1].preConfig.strongAlarmMode)
        assertEquals(AudioAction.VIBRATE, classes[1].preConfig.audioAction)
    }

    @Test
    fun detectsImminentBackToBackClass() {
        val classes = ScheduleCalculator.getClassesForDate(monday, semester, listOf(math, physics), times)
        assertTrue(ScheduleCalculator.hasImminentNextClass(classes[0], classes, thresholdMinutes = 20L))
        assertFalse(ScheduleCalculator.hasImminentNextClass(classes[1], classes, thresholdMinutes = 20L))
    }

    @Test
    fun computesLiveStatusAndUpcomingEvents() {
        val classes = ScheduleCalculator.getClassesForDate(monday, semester, listOf(math, physics), times)
        val zone = ZoneId.of("Asia/Shanghai")

        assertTrue(ScheduleCalculator.computeLiveStatus(LocalDateTime.of(2026, 9, 7, 7, 30), classes, zone) is LiveScheduleStatus.UpcomingClass)
        assertTrue(ScheduleCalculator.computeLiveStatus(LocalDateTime.of(2026, 9, 7, 8, 30), classes, zone) is LiveScheduleStatus.InClass)
        assertTrue(ScheduleCalculator.computeLiveStatus(LocalDateTime.of(2026, 9, 7, 15, 0), classes, zone) is LiveScheduleStatus.AllDoneToday)

        val events = ScheduleCalculator.computeUpcomingEvents(
            now = LocalDateTime.of(2026, 9, 7, 7, 0),
            config = semester,
            coursesWithSessions = listOf(math, physics),
            sectionTimes = times,
            horizonDays = 0,
            zoneId = zone
        )
        assertTrue(events.any { it.eventType == AlarmEventType.PRE_CLASS_REMINDER && it.isStrongAlarm })
        assertTrue(events.any { it.eventType == AlarmEventType.MIDNIGHT_REFRESH })
    }

    @Test
    fun handlesCancelledMovedExtraExamAndDaySwaps() {
        val tuesday = monday.plusDays(1)
        val sunday = monday.plusDays(6)

        val exceptions = listOf(
            // Cancel physics on Monday
            CourseExceptionEntity(
                id = 100,
                type = CourseExceptionType.CANCELLED.name,
                courseId = 2,
                sessionId = 21,
                originalDateEpochDay = monday.toEpochDay()
            ),
            // Move math from Monday 1-2 to Tuesday 5-6 in new room
            CourseExceptionEntity(
                id = 101,
                type = CourseExceptionType.MOVED.name,
                courseId = 1,
                sessionId = 11,
                originalDateEpochDay = monday.toEpochDay(),
                targetDateEpochDay = tuesday.toEpochDay(),
                targetStartSection = 5,
                targetEndSection = 6,
                locationOverride = "教三-501"
            ),
            // Exam on Tuesday 1-2
            CourseExceptionEntity(
                id = 102,
                type = CourseExceptionType.EXAM.name,
                targetDateEpochDay = tuesday.toEpochDay(),
                targetStartSection = 1,
                targetEndSection = 2,
                titleOverride = "高数期中考试",
                locationOverride = "体育馆A区"
            )
        )

        val mondayAfter = ScheduleCalculator.getClassesForDate(monday, semester, listOf(math, physics), times, exceptions)
        assertTrue(mondayAfter.isEmpty())

        val tuesdayAfter = ScheduleCalculator.getClassesForDate(tuesday, semester, listOf(math, physics), times, exceptions)
        assertEquals(2, tuesdayAfter.size)
        assertEquals("考试", tuesdayAfter[0].badgeText)
        assertEquals("高数期中考试", tuesdayAfter[0].course.name)
        assertEquals("调课", tuesdayAfter[1].badgeText)
        assertEquals("教三-501", tuesdayAfter[1].effectiveLocation)

        // Holiday suppresses regular classes on Monday
        val holidaySwap = listOf(DaySwapEntity(dateEpochDay = monday.toEpochDay(), mode = DaySwapMode.HOLIDAY.name, label = "放假"))
        assertTrue(ScheduleCalculator.getClassesForDate(monday, semester, listOf(math), times, emptyList(), holidaySwap).isEmpty())

        // Sunday follows Monday's schedule
        val makeupSwap = listOf(DaySwapEntity(dateEpochDay = sunday.toEpochDay(), mode = DaySwapMode.USE_WEEKDAY.name, sourceDayOfWeek = 1, label = "补周一"))
        val sundayClasses = ScheduleCalculator.getClassesForDate(sunday, semester, listOf(math), times, emptyList(), makeupSwap)
        assertEquals(1, sundayClasses.size)
        assertEquals("调休", sundayClasses.first().badgeText)
    }

    @Test
    fun detectsScheduleConflicts() {
        val candidate = listOf(
            CourseSessionEntity(courseId = 0, dayOfWeek = 1, startSection = 2, endSection = 3, weeksMask = WeekMaskUtils.fromRange(1, 8))
        )
        val conflicts = ScheduleCalculator.detectConflicts(candidate, listOf(math, physics))
        assertEquals(2, conflicts.size)
        assertTrue(conflicts.any { it.existingCourseName == "高等数学" && it.overlapSections == "第2节" })
        assertTrue(conflicts.any { it.existingCourseName == "大学物理实验" && it.overlapSections == "第3节" })
    }

    @Test
    fun includesNonCurrentWeekClassesOnlyWhenEnabled() {
        val oddOnlyCourse = CourseWithSessions(
            course = CourseEntity(id = 9, name = "单周选修", location = "教二-108"),
            sessions = listOf(
                CourseSessionEntity(
                    id = 91,
                    courseId = 9,
                    dayOfWeek = 3,
                    startSection = 5,
                    endSection = 6,
                    weeksMask = WeekMaskUtils.fromRange(1, 15, com.glintschedule.app.util.WeekMode.ODD)
                )
            )
        )
        val week2Hidden = ScheduleCalculator.getClassesForWeek(
            week = 2,
            config = semester,
            coursesWithSessions = listOf(oddOnlyCourse),
            sectionTimes = times,
            includeNonCurrentWeek = false
        )
        assertTrue(week2Hidden[3].orEmpty().isEmpty())

        val week2Shown = ScheduleCalculator.getClassesForWeek(
            week = 2,
            config = semester,
            coursesWithSessions = listOf(oddOnlyCourse),
            sectionTimes = times,
            includeNonCurrentWeek = true
        )
        val wedList = week2Shown[3].orEmpty()
        assertEquals(1, wedList.size)
        assertTrue(wedList.first().isNonCurrentWeek)
        assertEquals("非本周", wedList.first().badgeText)
    }

    @Test
    fun multiDayHolidayRangeSuppressesAllDays() {
        val swaps = (0L..4L).map { offset ->
            DaySwapEntity(
                dateEpochDay = monday.plusDays(offset).toEpochDay(),
                mode = DaySwapMode.HOLIDAY.name,
                label = "国庆连休"
            )
        }
        for (offset in 0L..4L) {
            val dayClasses = ScheduleCalculator.getClassesForDate(
                monday.plusDays(offset), semester, listOf(math, physics), times, emptyList(), swaps
            )
            assertTrue("Expected empty classes on holiday day +$offset", dayClasses.isEmpty())
        }
        // Following Monday resumes regular schedule
        val nextMonClasses = ScheduleCalculator.getClassesForDate(
            monday.plusDays(7), semester, listOf(math, physics), times, emptyList(), swaps
        )
        assertEquals(2, nextMonClasses.size)
    }

    @Test
    fun exactClockTimeExamResolvesExactTimeAndInfersGridSections() {
        val tuesday = monday.plusDays(1)
        val exam = CourseExceptionEntity(
            id = 205,
            type = CourseExceptionType.EXAM.name,
            targetDateEpochDay = tuesday.toEpochDay(),
            targetStartSection = null,
            targetEndSection = null,
            targetStartMinuteOfDay = 14 * 60 + 30,
            targetEndMinuteOfDay = 16 * 60 + 30,
            titleOverride = "离散数学期末",
            locationOverride = "教七-201"
        )
        val classes = ScheduleCalculator.getClassesForDate(
            tuesday, semester, listOf(math), times, listOf(exam)
        )
        assertEquals(1, classes.size)
        val inst = classes.first()
        assertTrue(inst.isCustomClockTime)
        assertEquals("考试", inst.badgeText)
        assertEquals(LocalDateTime.of(tuesday, java.time.LocalTime.of(14, 30)), inst.startDateTime)
        assertEquals(LocalDateTime.of(tuesday, java.time.LocalTime.of(16, 30)), inst.endDateTime)
        // Must infer afternoon sections (5..7), not default section 1
        assertEquals(5, inst.session.startSection)
        assertEquals(7, inst.session.endSection)
    }

    @Test
    fun findUpcomingCourseOccurrencesHandlesMultiSessionWeek() {
        val multiMath = CourseWithSessions(
            course = CourseEntity(id = 40, name = "高等数学", location = "教一-101"),
            sessions = listOf(
                CourseSessionEntity(id = 401, courseId = 40, dayOfWeek = 1, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16)),
                CourseSessionEntity(id = 402, courseId = 40, dayOfWeek = 3, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16)),
                CourseSessionEntity(id = 403, courseId = 40, dayOfWeek = 5, startSection = 5, endSection = 6, weeksMask = WeekMaskUtils.fromRange(1, 16))
            )
        )
        val midMonday = LocalDateTime.of(monday, java.time.LocalTime.of(10, 0))
        val occs = ScheduleCalculator.findUpcomingCourseOccurrences(
            courseId = 40,
            after = midMonday,
            config = semester,
            coursesWithSessions = listOf(multiMath),
            sectionTimes = times,
            limit = 3
        )
        assertEquals(3, occs.size)
        assertEquals(monday.plusDays(2), occs[0].instance.date) // Wed
        assertEquals(monday.plusDays(4), occs[1].instance.date) // Fri
        assertEquals(monday.plusDays(7), occs[2].instance.date) // Next Mon
        assertEquals(occs[0].instance.startDateTime.minusMinutes(15), occs[0].reminderDateTime)
        assertEquals(occs[1].instance.startDateTime.minusMinutes(15), occs[1].reminderDateTime)
    }

    @Test
    fun findUpcomingCourseOccurrencesSkipsHoliday() {
        val multiMath = CourseWithSessions(
            course = CourseEntity(id = 41, name = "线代", location = "教二-202"),
            sessions = listOf(
                CourseSessionEntity(id = 411, courseId = 41, dayOfWeek = 1, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16)),
                CourseSessionEntity(id = 412, courseId = 41, dayOfWeek = 3, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16)),
                CourseSessionEntity(id = 413, courseId = 41, dayOfWeek = 5, startSection = 1, endSection = 2, weeksMask = WeekMaskUtils.fromRange(1, 16))
            )
        )
        val wedHoliday = listOf(
            DaySwapEntity(dateEpochDay = monday.plusDays(2).toEpochDay(), mode = DaySwapMode.HOLIDAY.name, label = "放假")
        )
        val occs = ScheduleCalculator.findUpcomingCourseOccurrences(
            courseId = 41,
            after = LocalDateTime.of(monday, java.time.LocalTime.of(12, 0)),
            config = semester,
            coursesWithSessions = listOf(multiMath),
            sectionTimes = times,
            daySwaps = wedHoliday,
            limit = 2
        )
        assertEquals(2, occs.size)
        assertEquals(monday.plusDays(4), occs[0].instance.date) // Fri (Wed skipped)
        assertEquals(monday.plusDays(7), occs[1].instance.date) // Next Mon
    }

    @Test
    fun findUpcomingCourseOccurrencesUsesCourseOverrideLeadMinutes() {
        val occs = ScheduleCalculator.findUpcomingCourseOccurrences(
            courseId = 2, // physics has overrideAutomation = true, preClassLeadMinutes = 30
            after = LocalDateTime.of(monday, java.time.LocalTime.of(7, 0)),
            config = semester,
            coursesWithSessions = listOf(math, physics),
            sectionTimes = times,
            limit = 1
        )
        assertEquals(1, occs.size)
        assertEquals(30, occs[0].instance.effectiveLeadMinutes)
        assertEquals(occs[0].instance.startDateTime.minusMinutes(30), occs[0].reminderDateTime)
    }
}
