package com.glintschedule.app.data.repository

import android.os.Build
import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncCourse
import com.glintschedule.sync.SyncDaySwap
import com.glintschedule.sync.SyncException
import com.glintschedule.sync.SyncJsonCodec
import com.glintschedule.sync.SyncKeyGenerator
import com.glintschedule.sync.SyncSectionTime
import com.glintschedule.sync.SyncSemesterConfig
import com.glintschedule.sync.SyncSession
import com.glintschedule.sync.SyncTask

/**
 * Lossless adapter converting Android Room entities to/from cross-device [GlintSyncSnapshot].
 * Preserves per-course automation overrides and local task photo paths across sync merges.
 */
object AndroidSyncAdapter {

    suspend fun exportSnapshot(
        repo: ScheduleRepository,
        deviceId: String = "android-${Build.MODEL.ifBlank { "phone" }.replace(' ', '_')}",
        deviceName: String = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Android 手机" }
    ): GlintSyncSnapshot {
        val cfg = repo.getSemesterConfig()
        val times = repo.getSectionTimes()
        val courses = repo.getAllCoursesWithSessions()
        val tasks = repo.getAllTasks()
        val exceptions = repo.getExceptions()
        val daySwaps = repo.getDaySwaps()

        val courseById = courses.associateBy { it.course.id }

        val syncCourses = courses.map { cws ->
            SyncCourse(
                syncKey = SyncKeyGenerator.courseKey(cws.course.name, cws.course.teacher),
                name = cws.course.name,
                teacher = cws.course.teacher,
                location = cws.course.location,
                colorHex = cws.course.colorHex,
                note = cws.course.note,
                credits = cws.course.credits,
                isUnscheduled = cws.course.isUnscheduled,
                sessions = cws.sessions.map { s ->
                    SyncSession(
                        dayOfWeek = s.dayOfWeek,
                        startSection = s.startSection,
                        endSection = s.endSection,
                        locationOverride = s.locationOverride,
                        teacherOverride = s.teacherOverride,
                        weeksMask = s.weeksMask
                    )
                }
            )
        }

        val syncTasks = tasks.map { t ->
            val linkedCourse = t.courseId?.let { courseById[it]?.course }
            SyncTask(
                syncKey = SyncKeyGenerator.taskKey(t.title, linkedCourse?.name, t.createdAtMillis),
                courseSyncKey = linkedCourse?.let { SyncKeyGenerator.courseKey(it.name, it.teacher) },
                courseName = linkedCourse?.name,
                title = t.title,
                triggerPhase = t.triggerPhase,
                isRecurring = t.isRecurring,
                completed = t.completed,
                targetDateEpochDay = t.targetDateEpochDay,
                remindBeforeNextClass = t.remindBeforeNextClass,
                customReminderAtMillis = t.customReminderAtMillis,
                createdAtMillis = t.createdAtMillis
            )
        }

        val syncExceptions = exceptions.map { e ->
            val linkedCourse = e.courseId?.let { courseById[it]?.course }
            SyncException(
                syncKey = SyncKeyGenerator.exceptionKey(
                    e.type, linkedCourse?.name, e.originalDateEpochDay, e.targetDateEpochDay, e.targetStartSection, e.titleOverride
                ),
                type = e.type,
                courseSyncKey = linkedCourse?.let { SyncKeyGenerator.courseKey(it.name, it.teacher) },
                courseName = linkedCourse?.name,
                originalDateEpochDay = e.originalDateEpochDay,
                targetDateEpochDay = e.targetDateEpochDay,
                targetStartSection = e.targetStartSection,
                targetEndSection = e.targetEndSection,
                targetStartMinuteOfDay = e.targetStartMinuteOfDay,
                targetEndMinuteOfDay = e.targetEndMinuteOfDay,
                titleOverride = e.titleOverride,
                locationOverride = e.locationOverride,
                note = e.note
            )
        }

        val syncSwaps = daySwaps.map { d ->
            SyncDaySwap(
                dateEpochDay = d.dateEpochDay,
                mode = d.mode,
                sourceDayOfWeek = d.sourceDayOfWeek,
                sourceWeekOverride = d.sourceWeekOverride,
                label = d.label
            )
        }

        return GlintSyncSnapshot(
            formatVersion = 2,
            deviceId = deviceId,
            deviceName = deviceName,
            exportedAtMillis = System.currentTimeMillis(),
            semester = SyncSemesterConfig(
                semesterName = cfg.semesterName,
                startDateEpochDay = cfg.startDateEpochDay,
                totalWeeks = cfg.totalWeeks,
                showWeekends = cfg.showWeekends,
                defaultPreClassLeadMinutes = cfg.defaultPreClassLeadMinutes,
                defaultPostClassDelayMinutes = cfg.defaultPostClassDelayMinutes
            ),
            sectionTimes = times.map { SyncSectionTime(it.sectionNumber, it.startMinuteOfDay, it.endMinuteOfDay) },
            courses = syncCourses,
            tasks = syncTasks,
            exceptions = syncExceptions,
            daySwaps = syncSwaps
        )
    }

    suspend fun exportSnapshotJson(repo: ScheduleRepository): String =
        SyncJsonCodec.encode(exportSnapshot(repo))

    suspend fun applySnapshotJson(repo: ScheduleRepository, rawJson: String): Result<String> {
        val snapshot = SyncJsonCodec.decodeAny(rawJson).getOrElse {
            return Result.failure(IllegalArgumentException("同步快照 JSON 解析失败：${it.message}"))
        }
        return runCatching { applySnapshot(repo, snapshot) }
    }

    suspend fun applySnapshot(repo: ScheduleRepository, snapshot: GlintSyncSnapshot): String {
        // Preserve per-course Android automation overrides & local task photos
        val existingCoursesByName = repo.getAllCoursesWithSessions()
            .associateBy { SyncKeyGenerator.normalize(it.course.name) }
        val existingTasks = repo.getAllTasks()
        val existingPhotoBySemanticKey = existingTasks.associate { t ->
            val cName = existingCoursesByName.values.firstOrNull { it.course.id == t.courseId }?.course?.name.orEmpty()
            "${SyncKeyGenerator.normalize(cName)}|${SyncKeyGenerator.normalize(t.title)}" to t.photoPath
        }

        // 1. Update semester config & section times
        val curCfg = repo.getSemesterConfig()
        repo.saveSemesterConfig(
            curCfg.copy(
                semesterName = snapshot.semester.semesterName.ifBlank { curCfg.semesterName },
                startDateEpochDay = snapshot.semester.startDateEpochDay,
                totalWeeks = snapshot.semester.totalWeeks.coerceIn(1, 40),
                showWeekends = snapshot.semester.showWeekends,
                defaultPreClassLeadMinutes = snapshot.semester.defaultPreClassLeadMinutes.coerceIn(0, 120),
                defaultPostClassDelayMinutes = snapshot.semester.defaultPostClassDelayMinutes.coerceIn(0, 60)
            )
        )
        if (snapshot.sectionTimes.isNotEmpty()) {
            repo.saveSectionTimes(
                snapshot.sectionTimes.map {
                    SectionTimeEntity(it.sectionNumber, it.startMinuteOfDay, it.endMinuteOfDay)
                }
            )
        }

        // 2. Replace courses + sessions while keeping local automation overrides for matched courses
        repo.clearAllCourses()
        val newCourseIdByNormName = mutableMapOf<String, Long>()
        for (sc in snapshot.courses) {
            val normName = SyncKeyGenerator.normalize(sc.name)
            val prev = existingCoursesByName[normName]?.course
            val courseEntity = CourseEntity(
                id = 0L,
                name = sc.name.trim(),
                teacher = sc.teacher.trim(),
                location = sc.location.trim(),
                colorHex = sc.colorHex.ifBlank { prev?.colorHex ?: "#5B8FB9" },
                note = sc.note,
                credits = sc.credits,
                isUnscheduled = sc.isUnscheduled,
                overrideAutomation = prev?.overrideAutomation ?: false,
                preClassLeadMinutes = prev?.preClassLeadMinutes,
                postClassDelayMinutes = prev?.postClassDelayMinutes,
                preActionsJson = prev?.preActionsJson,
                postActionsJson = prev?.postActionsJson
            )
            val sessionEntities = sc.sessions.map { s ->
                CourseSessionEntity(
                    id = 0L,
                    courseId = 0L,
                    dayOfWeek = s.dayOfWeek.coerceIn(1, 7),
                    startSection = s.startSection.coerceAtLeast(1),
                    endSection = maxOf(s.startSection, s.endSection).coerceAtLeast(1),
                    locationOverride = s.locationOverride,
                    teacherOverride = s.teacherOverride,
                    weeksMask = s.weeksMask
                )
            }
            val newId = repo.saveCourseWithSessions(courseEntity, sessionEntities)
            newCourseIdByNormName[normName] = newId
        }

        // 3. Replace tasks while preserving local photo paths
        for (old in existingTasks) {
            repo.deleteTask(old)
        }
        for (st in snapshot.tasks) {
            val normCourse = SyncKeyGenerator.normalize(st.courseName.orEmpty())
            val linkedId = if (normCourse.isNotEmpty()) newCourseIdByNormName[normCourse] else null
            val preservedPhoto = existingPhotoBySemanticKey["$normCourse|${SyncKeyGenerator.normalize(st.title)}"]
            repo.saveTask(
                CourseTaskEntity(
                    id = 0L,
                    courseId = linkedId,
                    title = st.title,
                    triggerPhase = st.triggerPhase,
                    isRecurring = st.isRecurring,
                    completed = st.completed,
                    targetDateEpochDay = st.targetDateEpochDay,
                    photoPath = preservedPhoto,
                    remindBeforeNextClass = st.remindBeforeNextClass,
                    customReminderAtMillis = st.customReminderAtMillis,
                    createdAtMillis = st.createdAtMillis
                )
            )
        }

        // 4. Replace exceptions
        for (old in repo.getExceptions()) {
            repo.deleteException(old)
        }
        for (se in snapshot.exceptions) {
            val linkedId = se.courseName?.let { newCourseIdByNormName[SyncKeyGenerator.normalize(it)] }
            repo.saveException(
                CourseExceptionEntity(
                    id = 0L,
                    type = se.type,
                    courseId = linkedId,
                    sessionId = null,
                    originalDateEpochDay = se.originalDateEpochDay,
                    targetDateEpochDay = se.targetDateEpochDay,
                    targetStartSection = se.targetStartSection,
                    targetEndSection = se.targetEndSection,
                    targetStartMinuteOfDay = se.targetStartMinuteOfDay,
                    targetEndMinuteOfDay = se.targetEndMinuteOfDay,
                    titleOverride = se.titleOverride,
                    locationOverride = se.locationOverride,
                    note = se.note
                )
            )
        }

        // 5. Replace day swaps
        val oldSwaps = repo.getDaySwaps()
        if (oldSwaps.isNotEmpty()) repo.deleteDaySwaps(oldSwaps)
        if (snapshot.daySwaps.isNotEmpty()) {
            repo.saveDaySwaps(
                snapshot.daySwaps.map { d ->
                    DaySwapEntity(
                        dateEpochDay = d.dateEpochDay,
                        mode = d.mode,
                        sourceDayOfWeek = d.sourceDayOfWeek,
                        sourceWeekOverride = d.sourceWeekOverride,
                        label = d.label
                    )
                }
            )
        }

        return "已同步 ${snapshot.courses.size} 门课程、${snapshot.tasks.size} 条待办、${snapshot.daySwaps.size} 天调休、${snapshot.exceptions.size} 条调课/考试"
    }
}
