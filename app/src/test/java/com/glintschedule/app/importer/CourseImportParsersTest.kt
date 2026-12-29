package com.glintschedule.app.importer

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.GlintScheduleDatabase
import com.glintschedule.app.util.WeekMaskUtils
import com.glintschedule.app.util.WeekMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CourseImportParsersTest {

    @Test
    fun parsesWakeUpFiveLineFormat() {
        val wakeUp = """
            {"courseLen":45,"id":1}
            [{"node":1,"startTime":"08:00","endTime":"08:45"},{"node":2,"startTime":"08:55","endTime":"09:40"}]
            {"startDate":"2026-9-7","maxWeek":18}
            [{"id":0,"courseName":"数据结构","color":"#FF5B8FB9"}]
            [{"id":0,"day":2,"startNode":1,"step":2,"startWeek":1,"endWeek":15,"type":1,"room":"教三-102","teacher":"李教授"}]
        """.trimIndent()

        val result = CourseImportParsers.parseScheduleJsonOrWakeUp(wakeUp)
        assertEquals(1, result.courses.size)
        val c = result.courses.first()
        assertEquals("数据结构", c.name)
        assertEquals("李教授", c.teacher)
        assertEquals("教三-102", c.location)
        assertEquals(2, c.dayOfWeek)
        assertEquals(1, c.startSection)
        assertEquals(2, c.endSection)
        assertEquals("#5B8FB9", c.colorHex)
        assertEquals(WeekMaskUtils.fromRange(1, 15, WeekMode.ODD), c.weeksMask)
        assertEquals(18, result.totalWeeks)
        assertEquals(LocalDate.of(2026, 9, 7).toEpochDay(), result.semesterStartEpochDay)
    }

    @Test
    fun pureScheduleBackupRoundTripIncludingUnscheduled() {
        val config = GlintScheduleDatabase.defaultSemesterConfig()
        val times = GlintScheduleDatabase.defaultSectionTimes()
        val course = CourseWithSessions(
            course = CourseEntity(id = 1, name = "计算机网络", teacher = "王老师", location = "信息楼-405", colorHex = "#65A88D"),
            sessions = listOf(
                CourseSessionEntity(id = 1, courseId = 1, dayOfWeek = 4, startSection = 5, endSection = 6, weeksMask = WeekMaskUtils.fromRange(1, 16))
            )
        )
        val mooc = CourseWithSessions(
            course = CourseEntity(id = 2, name = "创新创业慕课", teacher = "周老师", credits = 1.5f, isUnscheduled = true),
            sessions = emptyList()
        )

        val exported = CourseImportParsers.exportGlintScheduleJson(config, times, listOf(course, mooc))
        val parsed = CourseImportParsers.parseScheduleJsonOrWakeUp(exported)
        assertEquals(1, parsed.courses.size)
        assertEquals(1, parsed.unscheduledCourses.size)
        assertEquals("创新创业慕课", parsed.unscheduledCourses.first().name)
        assertEquals(12, parsed.sectionTimes?.size)
    }

    @Test
    fun parsesIcsAndPortalJsonAndAiScheduleFormat() {
        val monday = LocalDate.of(2026, 9, 7)
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            SUMMARY:线性代数
            LOCATION:教二-201
            DESCRIPTION:教师:赵老师
            DTSTART:20260908T080000
            DTEND:20260908T094000
            RRULE:FREQ=WEEKLY;INTERVAL=1;COUNT=16
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val icsRes = CourseImportParsers.parseIcs(ics, monday.toEpochDay(), GlintScheduleDatabase.defaultSectionTimes(), 20)
        assertEquals(1, icsRes.courses.size)
        assertEquals("线性代数", icsRes.courses.first().name)

        // XiaoAi AISchedule format + unscheduled item routing
        val aiSchedulePayload = """
            {
              "courses": [
                {"name":"操作系统","position":"实验A202","teacher":"陈老师","day":3,"sections":[3,4],"weeks":[2,4,6,8]},
                {"name":"毕业实习","teacher":"林老师","day":0,"sections":[]}
              ],
              "unscheduled": [
                {"name":"职业生涯规划","teacher":"吴老师","credits":1.0}
              ],
              "sectionTimes": [
                {"section":1,"startTime":"08:00","endTime":"08:45"}
              ]
            }
        """.trimIndent()

        val res = CourseImportParsers.parsePortalExtractedJson(aiSchedulePayload)
        assertEquals(1, res.courses.size)
        assertEquals("实验A202", res.courses.first().location)
        assertEquals(3, res.courses.first().startSection)
        assertEquals(4, res.courses.first().endSection)
        assertTrue(WeekMaskUtils.isActiveInWeek(res.courses.first().weeksMask, 4))
        assertEquals(2, res.unscheduledCourses.size)
        assertEquals(1, res.sectionTimes?.size)
    }

    @Test
    fun parsesHbuNewUrpPayloadWithSectionTimesAndCurrentWeek() {
        val hbuPayload = """
            {
              "courses": [
                {"name":"大学数学C(概率统计II)","teacher":"王瑞宁","location":"五四路校区第七教学楼119","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"大学数学C(概率统计II)","teacher":"王瑞宁","location":"五四路校区综合教学楼108","dayOfWeek":1,"startSection":1,"endSection":4,"weeks":"第14周"},
                {"name":"光电子学","teacher":"董福龙","location":"五四路校区第七教学楼110","dayOfWeek":3,"startSection":9,"endSection":11,"weeks":"1-12,14-17周"}
              ],
              "unscheduled": [
                {"name":"物理学专业人才培养方案","teacher":"","credits":0}
              ],
              "sectionTimes": [
                {"sectionNumber":1,"startTime":"08:20","endTime":"09:05"},
                {"sectionNumber":2,"startTime":"09:15","endTime":"10:00"},
                {"sectionNumber":11,"startTime":"20:50","endTime":"21:35"}
              ],
              "currentWeek": 18,
              "semesterName": "2026-2027 秋"
            }
        """.trimIndent()

        val res = CourseImportParsers.parsePortalExtractedJson(hbuPayload)
        assertEquals(3, res.courses.size)
        assertEquals(18, res.currentWeek)
        assertEquals("2026-2027 秋", res.semesterName)
        assertEquals(3, res.sectionTimes?.size)
        assertEquals(8 * 60 + 20, res.sectionTimes?.first()?.startMinuteOfDay)
        assertEquals(21 * 60 + 35, res.sectionTimes?.last()?.endMinuteOfDay)
        assertTrue(res.semesterStartEpochDay != null)
        assertEquals(18, WeekMaskUtils.currentWeekNumber(res.semesterStartEpochDay!!))
        assertTrue(WeekMaskUtils.isActiveInWeek(res.courses[1].weeksMask, 14))
        assertEquals(
            (1..12).toList() + (14..17).toList(),
            WeekMaskUtils.toWeekList(res.courses[2].weeksMask)
        )
    }

    @Test
    fun filtersGarbagePortalRowsWhileKeepingRealCourses() {
        val mixedPayload = """
            {
              "courses": [
                {"name":"第1节(08:20-09:05)","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"王瑞宁*","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"1-13周","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"第14周","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":4,"weeks":"第14周"},
                {"name":"1-2节","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"上午","teacher":"","location":"","dayOfWeek":1,"startSection":1,"endSection":4,"weeks":"1-16周"},
                {"name":"大学数学C(概率统计II)","teacher":"王瑞宁","location":"五四路校区第七教学楼119","dayOfWeek":1,"startSection":1,"endSection":2,"weeks":"1-13周"},
                {"name":"光电子学","teacher":"董福龙","location":"五四路校区第七教学楼110","dayOfWeek":3,"startSection":9,"endSection":11,"weeks":"1-12,14-17周"}
              ],
              "unscheduled": [
                {"name":"王瑞宁*","teacher":"","credits":0},
                {"name":"1-13周","teacher":"","credits":0},
                {"name":"大学物理实验","teacher":"张老师","credits":1.5}
              ]
            }
        """.trimIndent()

        val res = CourseImportParsers.parsePortalExtractedJson(mixedPayload)
        assertEquals(listOf("大学数学C(概率统计II)", "光电子学"), res.courses.map { it.name })
        assertEquals(listOf("大学物理实验"), res.unscheduledCourses.map { it.name })
    }

    @Test
    fun parsesAiMarkdownFencedJsonWithProse() {
        val aiResponse = """
            好的！我已经识别出课表中的所有课程，结果如下：
            ```json
            {
              "courses": [
                {"name":"量子力学","teacher":"李老师","location":"理A-301","dayOfWeek":2,"startSection":3,"endSection":4,"weeks":"1-16周"},
                {"name":"大学英语","teacher":"周老师","location":"外语楼-202","dayOfWeek":5,"startSection":1,"endSection":2,"weeks":"1-15周(单)"}
              ],
              "unscheduled": [
                {"name":"创新创业实践","teacher":"陈老师","credits":1.0}
              ]
            }
            ```
            如有遗漏欢迎告诉我补充。
        """.trimIndent()

        val res = CourseImportParsers.parsePortalExtractedJson(aiResponse)
        assertEquals(listOf("量子力学", "大学英语"), res.courses.map { it.name })
        assertEquals(1, res.unscheduledCourses.size)
        assertEquals("创新创业实践", res.unscheduledCourses.first().name)
        assertTrue(WeekMaskUtils.isActiveInWeek(res.courses[1].weeksMask, 3))
        assertTrue(!WeekMaskUtils.isActiveInWeek(res.courses[1].weeksMask, 4))
    }
}
