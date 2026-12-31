package com.glintschedule.app.data.repository

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.GlintScheduleDatabase
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.importer.ImportResult
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AutomationRuleResolver {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun decodePre(raw: String?): PreClassActionConfig {
        if (raw.isNullOrBlank()) return PreClassActionConfig()
        return runCatching { json.decodeFromString<PreClassActionConfig>(raw) }
            .getOrDefault(PreClassActionConfig())
    }

    fun decodePost(raw: String?): PostClassActionConfig {
        if (raw.isNullOrBlank()) return PostClassActionConfig()
        return runCatching { json.decodeFromString<PostClassActionConfig>(raw) }
            .getOrDefault(PostClassActionConfig())
    }

    fun encodePre(config: PreClassActionConfig): String = json.encodeToString(config)

    fun encodePost(config: PostClassActionConfig): String = json.encodeToString(config)

    fun effectivePreConfig(course: CourseEntity, semester: SemesterConfigEntity): PreClassActionConfig {
        return if (course.overrideAutomation && !course.preActionsJson.isNullOrBlank()) {
            decodePre(course.preActionsJson)
        } else {
            decodePre(semester.defaultPreActionsJson)
        }
    }

    fun effectivePostConfig(course: CourseEntity, semester: SemesterConfigEntity): PostClassActionConfig {
        return if (course.overrideAutomation && !course.postActionsJson.isNullOrBlank()) {
            decodePost(course.postActionsJson)
        } else {
            decodePost(semester.defaultPostActionsJson)
        }
    }

    fun effectivePreLeadMinutes(course: CourseEntity, semester: SemesterConfigEntity): Int {
        return if (course.overrideAutomation && course.preClassLeadMinutes != null) {
            course.preClassLeadMinutes.coerceIn(0, 120)
        } else {
            semester.defaultPreClassLeadMinutes.coerceIn(0, 120)
        }
    }

    fun effectivePostDelayMinutes(course: CourseEntity, semester: SemesterConfigEntity): Int {
        return if (course.overrideAutomation && course.postClassDelayMinutes != null) {
            course.postClassDelayMinutes.coerceIn(0, 60)
        } else {
            semester.defaultPostClassDelayMinutes.coerceIn(0, 60)
        }
    }
}

class ScheduleRepository(
    private val db: GlintScheduleDatabase,
    private val onScheduleMutated: suspend () -> Unit
) {
    private val palette = listOf(
        "#5B8FB9", "#65A88D", "#E09F5A", "#9E7BB5",
        "#D97B7B", "#52A8A8", "#8BA85A", "#7A89C2",
        "#C989A6", "#6D9EC1", "#B88C64", "#71A89E"
    )

    fun observeSemesterConfig(): Flow<SemesterConfigEntity> =
        db.semesterConfigDao().observeConfig().map { it ?: GlintScheduleDatabase.defaultSemesterConfig() }

    fun observeSectionTimes(): Flow<List<SectionTimeEntity>> =
        db.sectionTimeDao().observeAll().map { it.ifEmpty { GlintScheduleDatabase.defaultSectionTimes() } }

    fun observeAllCoursesWithSessions(): Flow<List<CourseWithSessions>> =
        db.courseDao().observeAllWithSessions()

    fun observeAllTasks(): Flow<List<CourseTaskEntity>> =
        db.courseTaskDao().observeAll()

    fun observeExceptions(): Flow<List<CourseExceptionEntity>> =
        db.courseExceptionDao().observeAll()

    fun observeDaySwaps(): Flow<List<DaySwapEntity>> =
        db.daySwapDao().observeAll()

    suspend fun getExceptions(): List<CourseExceptionEntity> = db.courseExceptionDao().getAll()

    suspend fun getDaySwaps(): List<DaySwapEntity> = db.daySwapDao().getAll()

    suspend fun saveException(exception: CourseExceptionEntity): Long {
        val id = db.courseExceptionDao().upsert(exception)
        onScheduleMutated()
        return id
    }

    suspend fun deleteException(exception: CourseExceptionEntity) {
        db.courseExceptionDao().delete(exception)
        onScheduleMutated()
    }

    suspend fun saveDaySwap(swap: DaySwapEntity) {
        db.daySwapDao().upsert(swap)
        onScheduleMutated()
    }

    suspend fun saveDaySwaps(swaps: List<DaySwapEntity>) {
        if (swaps.isEmpty()) return
        db.daySwapDao().upsertAll(swaps)
        onScheduleMutated()
    }

    suspend fun deleteDaySwap(swap: DaySwapEntity) {
        db.daySwapDao().delete(swap)
        onScheduleMutated()
    }

    suspend fun deleteDaySwaps(swaps: List<DaySwapEntity>) {
        if (swaps.isEmpty()) return
        db.daySwapDao().deleteByDates(swaps.map { it.dateEpochDay })
        onScheduleMutated()
    }

    suspend fun getSemesterConfig(): SemesterConfigEntity {
        return db.semesterConfigDao().getConfig() ?: GlintScheduleDatabase.defaultSemesterConfig().also {
            db.semesterConfigDao().upsert(it)
        }
    }

    suspend fun getSectionTimes(): List<SectionTimeEntity> {
        val list = db.sectionTimeDao().getAll()
        return if (list.isEmpty()) {
            GlintScheduleDatabase.defaultSectionTimes().also { db.sectionTimeDao().upsertAll(it) }
        } else list
    }

    suspend fun getAllCoursesWithSessions(): List<CourseWithSessions> =
        db.courseDao().getAllWithSessions()

    suspend fun getCourseWithSessions(courseId: Long): CourseWithSessions? =
        db.courseDao().getWithSessions(courseId)

    suspend fun getAllTasks(): List<CourseTaskEntity> = db.courseTaskDao().getAll()

    suspend fun getTaskById(taskId: Long): CourseTaskEntity? = db.courseTaskDao().getById(taskId)

    suspend fun getActiveTasksForPhase(courseId: Long, phase: String): List<CourseTaskEntity> =
        db.courseTaskDao().getActiveTasksForPhase(courseId, phase)

    suspend fun getPendingTasksForPreClass(courseId: Long, onEpochDay: Long): List<CourseTaskEntity> =
        db.courseTaskDao().getPendingTasksForPreClass(courseId, onEpochDay)

    suspend fun getPendingCustomReminderTasks(nowMillis: Long): List<CourseTaskEntity> =
        db.courseTaskDao().getPendingCustomReminderTasks(nowMillis)

    suspend fun clearTaskCustomReminder(taskId: Long) {
        db.courseTaskDao().clearCustomReminder(taskId)
        onScheduleMutated()
    }

    suspend fun saveSemesterConfig(config: SemesterConfigEntity) {
        db.semesterConfigDao().upsert(config)
        onScheduleMutated()
    }

    suspend fun saveSectionTimes(times: List<SectionTimeEntity>) {
        db.sectionTimeDao().deleteAll()
        db.sectionTimeDao().upsertAll(times.sortedBy { it.sectionNumber })
        onScheduleMutated()
    }

    suspend fun saveCourseWithSessions(
        course: CourseEntity,
        sessions: List<CourseSessionEntity>
    ): Long {
        val id = db.courseDao().saveCourseWithSessions(course, sessions)
        onScheduleMutated()
        return id
    }

    suspend fun deleteCourses(ids: List<Long>) {
        if (ids.isEmpty()) return
        db.courseDao().deleteCoursesByIds(ids)
        onScheduleMutated()
    }

    suspend fun clearAllCourses() {
        db.courseDao().deleteAllCourses()
        onScheduleMutated()
    }

    suspend fun batchUpdateColor(ids: List<Long>, colorHex: String) {
        if (ids.isEmpty()) return
        db.courseDao().updateColorForCourses(ids, colorHex)
        onScheduleMutated()
    }

    suspend fun applyPaletteToAllCourses(paletteHexes: List<String>): Int {
        if (paletteHexes.isEmpty()) return 0
        val all = db.courseDao().getAllWithSessions()
        if (all.isEmpty()) return 0
        all.forEachIndexed { idx, cws ->
            val color = paletteHexes[idx % paletteHexes.size]
            db.courseDao().updateColorForCourses(listOf(cws.course.id), color)
        }
        onScheduleMutated()
        return all.size
    }

    suspend fun batchUpdateOverride(ids: List<Long>, override: Boolean) {
        if (ids.isEmpty()) return
        db.courseDao().updateOverrideForCourses(ids, override)
        onScheduleMutated()
    }

    suspend fun batchShiftWeeks(courseIds: List<Long>, delta: Int) {
        if (courseIds.isEmpty() || delta == 0) return
        val maxWeeks = getSemesterConfig().totalWeeks.coerceAtLeast(25)
        val sessions = db.courseDao().getSessionsForCourses(courseIds)
        val updated = sessions.map {
            it.copy(weeksMask = WeekMaskUtils.shiftWeeks(it.weeksMask, delta, maxWeeks))
        }
        db.courseDao().updateSessions(updated)
        onScheduleMutated()
    }

    suspend fun saveTask(task: CourseTaskEntity): Long {
        val id = db.courseTaskDao().insert(task)
        onScheduleMutated()
        return id
    }

    suspend fun updateTask(task: CourseTaskEntity) {
        db.courseTaskDao().update(task)
        onScheduleMutated()
    }

    suspend fun setTaskCompleted(taskId: Long, completed: Boolean) {
        db.courseTaskDao().setCompleted(taskId, completed)
        onScheduleMutated()
    }

    suspend fun deleteTask(task: CourseTaskEntity) {
        db.courseTaskDao().delete(task)
        onScheduleMutated()
    }

    suspend fun deleteCompletedTasks() {
        db.courseTaskDao().deleteCompleted()
        onScheduleMutated()
    }

    /**
     * Imports a parsed ImportResult by grouping sessions by course name + base teacher + location.
     * Supports both replace-all and merge modes.
     */
    suspend fun applyImportResult(result: ImportResult, replaceExisting: Boolean): Int {
        if (replaceExisting) {
            db.courseDao().deleteAllCourses()
        }
        if (!result.sectionTimes.isNullOrEmpty()) {
            db.sectionTimeDao().deleteAll()
            db.sectionTimeDao().upsertAll(result.sectionTimes.sortedBy { it.sectionNumber })
        }
        if (result.semesterStartEpochDay != null || !result.semesterName.isNullOrBlank()) {
            val cur = getSemesterConfig()
            db.semesterConfigDao().upsert(
                cur.copy(
                    semesterName = result.semesterName?.takeIf { it.isNotBlank() } ?: cur.semesterName,
                    startDateEpochDay = result.semesterStartEpochDay ?: cur.startDateEpochDay,
                    totalWeeks = result.totalWeeks ?: cur.totalWeeks
                )
            )
        }

        val grouped = result.courses.groupBy { draft ->
            draft.name.trim()
        }

        var colorIndex = 0
        var importedCount = 0
        val existingByName = if (replaceExisting) emptyMap() else {
            db.courseDao().getAllWithSessions().associateBy { it.course.name.trim() }
        }

        for ((name, drafts) in grouped) {
            if (name.isBlank()) continue
            val first = drafts.first()
            val primaryTeacher = drafts.map { it.teacher.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
            val primaryLocation = drafts.map { it.location.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
            val color = first.colorHex?.takeIf { it.startsWith("#") }
                ?: palette[colorIndex++ % palette.size]

            val existing = existingByName[name]
            val courseEntity = if (existing != null) {
                existing.course
            } else {
                CourseEntity(
                    name = name,
                    teacher = primaryTeacher,
                    location = primaryLocation,
                    colorHex = color,
                    note = first.note.orEmpty()
                )
            }

            val sessions = drafts.map { d ->
                CourseSessionEntity(
                    courseId = courseEntity.id,
                    dayOfWeek = d.dayOfWeek.coerceIn(1, 7),
                    startSection = d.startSection.coerceAtLeast(1),
                    endSection = maxOf(d.startSection, d.endSection).coerceAtLeast(1),
                    locationOverride = d.location.trim().takeIf { it.isNotEmpty() && it != courseEntity.location },
                    teacherOverride = d.teacher.trim().takeIf { it.isNotEmpty() && it != courseEntity.teacher },
                    weeksMask = if (d.weeksMask != 0L) d.weeksMask else WeekMaskUtils.fromRange(1, 16)
                )
            }

            if (existing != null) {
                val merged = existing.sessions + sessions
                db.courseDao().saveCourseWithSessions(courseEntity, merged)
            } else {
                db.courseDao().saveCourseWithSessions(courseEntity, sessions)
            }
            importedCount += drafts.size
        }

        // Import unscheduled courses (MOOC / practice / TBD courses) without dropping them
        for (u in result.unscheduledCourses) {
            val cleanName = u.name.trim()
            if (cleanName.isBlank()) continue
            if (!replaceExisting && existingByName.containsKey(cleanName)) continue
            val entity = CourseEntity(
                name = cleanName,
                teacher = u.teacher.trim(),
                location = "",
                colorHex = palette[colorIndex++ % palette.size],
                note = u.note.trim(),
                credits = u.credits,
                isUnscheduled = true
            )
            db.courseDao().insertCourse(entity)
            importedCount++
        }

        onScheduleMutated()
        return importedCount
    }
}
