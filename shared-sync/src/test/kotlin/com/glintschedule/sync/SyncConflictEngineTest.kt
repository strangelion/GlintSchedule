package com.glintschedule.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SyncConflictEngineTest {

    private val baseDay = LocalDate.of(2026, 9, 7).toEpochDay()

    private fun mathCourse(location: String = "教一-101", mask: Long = SyncWeekMask.fromRange(1, 16)) = SyncCourse(
        syncKey = SyncKeyGenerator.courseKey("高等数学", "张教授"),
        name = "高等数学",
        teacher = "张教授",
        location = location,
        sessions = listOf(SyncSession(dayOfWeek = 1, startSection = 1, endSection = 2, weeksMask = mask))
    )

    private fun physicsCourse(day: Int = 1, start: Int = 2, end: Int = 3, mask: Long = SyncWeekMask.fromRange(1, 16)) = SyncCourse(
        syncKey = SyncKeyGenerator.courseKey("大学物理", "李老师"),
        name = "大学物理",
        teacher = "李老师",
        location = "理学院-201",
        sessions = listOf(SyncSession(dayOfWeek = day, startSection = start, endSection = end, weeksMask = mask))
    )

    @Test
    fun detectsScheduleCollisionsOnlyWhenWeeksAndSectionsOverlap() {
        val overlap = SyncConflictEngine.detectScheduleCollisions(listOf(mathCourse(), physicsCourse()))
        assertEquals(1, overlap.size)
        assertEquals("第2节", overlap[0].overlapSections)

        val oddEvenDisjoint = SyncConflictEngine.detectScheduleCollisions(
            listOf(
                mathCourse(mask = SyncWeekMask.fromRange(1, 15, oddOnly = true)),
                physicsCourse(mask = SyncWeekMask.fromRange(2, 16, evenOnly = true))
            )
        )
        assertTrue(oddEvenDisjoint.isEmpty())
    }

    @Test
    fun analyzesDiffsAndMergesWithOverrides() {
        val local = GlintSyncSnapshot(
            deviceId = "pc-1",
            deviceName = "PC",
            exportedAtMillis = 1000L,
            semester = SyncSemesterConfig("2026秋", baseDay, 20),
            courses = listOf(mathCourse(location = "教一-101"), physicsCourse(day = 3, start = 5, end = 6)),
            tasks = listOf(SyncTask(courseName = "高等数学", title = "第一章习题", completed = false, createdAtMillis = 100L)),
            daySwaps = listOf(SyncDaySwap(baseDay + 2, "HOLIDAY", label = "本机假"))
        )
        val remote = GlintSyncSnapshot(
            deviceId = "phone-1",
            deviceName = "Xiaomi 13",
            exportedAtMillis = 2000L,
            semester = SyncSemesterConfig("2026秋", baseDay, 20),
            courses = listOf(
                mathCourse(location = "教三-302"),
                SyncCourse(
                    syncKey = SyncKeyGenerator.courseKey("线性代数", "王老师"),
                    name = "线性代数",
                    teacher = "王老师",
                    location = "教二-204",
                    sessions = listOf(SyncSession(dayOfWeek = 1, startSection = 1, endSection = 2, weeksMask = SyncWeekMask.fromRange(1, 8)))
                )
            ),
            tasks = listOf(SyncTask(courseName = "高等数学", title = "第一章习题", completed = true, createdAtMillis = 100L)),
            daySwaps = listOf(SyncDaySwap(baseDay + 2, "USE_WEEKDAY", sourceDayOfWeek = 5, label = "补周五"))
        )

        val report = SyncConflictEngine.analyze(local, remote)
        assertTrue(report.conflicts.any { it.kind == SyncConflictKind.COURSE_MODIFIED_BOTH && it.title.contains("高等数学") })
        assertTrue(report.conflicts.any { it.kind == SyncConflictKind.COURSE_ONLY_LOCAL && it.title.contains("大学物理") })
        assertTrue(report.conflicts.any { it.kind == SyncConflictKind.COURSE_ONLY_REMOTE && it.title.contains("线性代数") })
        assertTrue(report.conflicts.any { it.kind == SyncConflictKind.TASK_DIFF && it.title.contains("第一章习题") })
        assertTrue(report.conflicts.any { it.kind == SyncConflictKind.DAY_SWAP_DIFF })
        assertTrue(report.mergedCollisions.any { it.courseAName == "线性代数" || it.courseBName == "线性代数" })

        val merged = SyncConflictEngine.merge(
            local = local,
            remote = remote,
            strategy = SyncMergeStrategy.SMART_MERGE,
            choices = mapOf("course:${SyncKeyGenerator.normalize("高等数学")}" to ConflictChoice.KEEP_LOCAL)
        )
        assertEquals("教一-101", merged.courses.first { it.name == "高等数学" }.location)
        assertEquals(3, merged.courses.size)
        assertTrue(merged.tasks.first { it.title == "第一章习题" }.completed)
        assertEquals("USE_WEEKDAY", merged.daySwaps.first().mode)
    }

    @Test
    fun roundTripsSnapshotAndParsesLegacyBackupV1() {
        val snap = GlintSyncSnapshot(
            deviceId = "d1",
            deviceName = "Laptop",
            semester = SyncSemesterConfig("测试学期", baseDay, 18),
            courses = listOf(mathCourse()),
            tasks = listOf(SyncTask(courseName = "高等数学", title = "复习", createdAtMillis = 500L))
        )
        val encoded = SyncJsonCodec.encode(snap)
        val decoded = SyncJsonCodec.decodeAny(encoded).getOrThrow()
        assertEquals("测试学期", decoded.semester.semesterName)
        assertEquals(1, decoded.courses.size)
        assertEquals(1, decoded.tasks.size)

        val legacyJson = """
            {
              "formatVersion": 1,
              "semesterName": "旧备份学期",
              "semesterStartEpochDay": $baseDay,
              "totalWeeks": 16,
              "sectionTimes": [{"sectionNumber":1,"startMinuteOfDay":480,"endMinuteOfDay":525}],
              "courses": [{"name":"英语","teacher":"Amy","location":"A101","dayOfWeek":2,"startSection":1,"endSection":2,"weeksMask":65535}],
              "unscheduledCourses": [{"name":"慕课","credits":2.0}]
            }
        """.trimIndent()
        val fromLegacy = SyncJsonCodec.decodeAny(legacyJson).getOrThrow()
        assertEquals("旧备份学期", fromLegacy.semester.semesterName)
        assertEquals(2, fromLegacy.courses.size)
        assertFalse(fromLegacy.courses.first { it.name == "英语" }.isUnscheduled)
        assertTrue(fromLegacy.courses.first { it.name == "慕课" }.isUnscheduled)
    }
}
