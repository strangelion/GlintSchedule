package com.glintschedule.app.util

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AppShortcutHelperTest {

    private fun makeInstance(id: Long, name: String, startHour: Int, startMin: Int, endHour: Int, endMin: Int): ResolvedClassInstance {
        val date = LocalDate.of(2026, 12, 31)
        return ResolvedClassInstance(
            course = CourseEntity(id = id, name = name),
            session = CourseSessionEntity(id = id, courseId = id, dayOfWeek = 4, startSection = 1, endSection = 2, weeksMask = 1L),
            date = date,
            weekNumber = 1,
            startDateTime = LocalDateTime.of(date, LocalTime.of(startHour, startMin)),
            endDateTime = LocalDateTime.of(date, LocalTime.of(endHour, endMin)),
            effectiveLocation = "教三-101",
            effectiveTeacher = "王老师",
            effectiveLeadMinutes = 15,
            effectivePostDelayMinutes = 0,
            preConfig = PreClassActionConfig(),
            postConfig = PostClassActionConfig(),
            badgeText = null
        )
    }

    @Test
    fun `prefers ongoing then just ended within grace then next upcoming`() {
        val c1 = makeInstance(1, "高等数学", 8, 0, 9, 40)
        val c2 = makeInstance(2, "大学物理", 10, 0, 11, 40)
        val classes = listOf(c1, c2)
        val date = LocalDate.of(2026, 12, 31)

        val duringC1 = AppShortcutHelper.resolveRelevantClass(classes, LocalDateTime.of(date, LocalTime.of(8, 30)))
        assertEquals(ClassRelation.ONGOING, duringC1?.relation)
        assertEquals(1L, duringC1?.instance?.course?.id)

        val justAfterC1 = AppShortcutHelper.resolveRelevantClass(classes, LocalDateTime.of(date, LocalTime.of(9, 55)))
        assertEquals(ClassRelation.JUST_ENDED, justAfterC1?.relation)
        assertEquals(1L, justAfterC1?.instance?.course?.id)

        val afterGrace = AppShortcutHelper.resolveRelevantClass(classes, LocalDateTime.of(date, LocalTime.of(12, 10)))
        assertNull(afterGrace)

        val beforeC1 = AppShortcutHelper.resolveRelevantClass(classes, LocalDateTime.of(date, LocalTime.of(7, 30)))
        assertEquals(ClassRelation.UPCOMING, beforeC1?.relation)
        assertEquals(1L, beforeC1?.instance?.course?.id)
    }

    @Test
    fun `falls back to upcoming after post class grace window expires`() {
        val c1 = makeInstance(1, "线性代数", 8, 0, 9, 0)
        val c2 = makeInstance(2, "数据结构", 14, 0, 15, 40)
        val date = LocalDate.of(2026, 12, 31)

        val m = AppShortcutHelper.resolveRelevantClass(listOf(c1, c2), LocalDateTime.of(date, LocalTime.of(10, 0)))
        assertEquals(ClassRelation.UPCOMING, m?.relation)
        assertEquals(2L, m?.instance?.course?.id)
    }
}
