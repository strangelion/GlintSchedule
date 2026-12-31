package com.glintschedule.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterConfigDao {
    @Query("SELECT * FROM semester_config WHERE id = 1")
    fun observeConfig(): Flow<SemesterConfigEntity?>

    @Query("SELECT * FROM semester_config WHERE id = 1")
    suspend fun getConfig(): SemesterConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: SemesterConfigEntity)
}

@Dao
interface SectionTimeDao {
    @Query("SELECT * FROM section_times ORDER BY sectionNumber ASC")
    fun observeAll(): Flow<List<SectionTimeEntity>>

    @Query("SELECT * FROM section_times ORDER BY sectionNumber ASC")
    suspend fun getAll(): List<SectionTimeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(times: List<SectionTimeEntity>)

    @Query("DELETE FROM section_times")
    suspend fun deleteAll()
}

@Dao
interface CourseDao {
    @Transaction
    @Query("SELECT * FROM courses ORDER BY name ASC")
    fun observeAllWithSessions(): Flow<List<CourseWithSessions>>

    @Transaction
    @Query("SELECT * FROM courses ORDER BY name ASC")
    suspend fun getAllWithSessions(): List<CourseWithSessions>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getWithSessions(courseId: Long): CourseWithSessions?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: CourseEntity): Long

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<CourseSessionEntity>)

    @Query("DELETE FROM course_sessions WHERE courseId = :courseId")
    suspend fun deleteSessionsForCourse(courseId: Long)

    @Query("DELETE FROM courses WHERE id IN (:ids)")
    suspend fun deleteCoursesByIds(ids: List<Long>)

    @Query("DELETE FROM courses")
    suspend fun deleteAllCourses()

    @Query("UPDATE courses SET colorHex = :colorHex WHERE id IN (:ids)")
    suspend fun updateColorForCourses(ids: List<Long>, colorHex: String)

    @Query("UPDATE courses SET overrideAutomation = :override WHERE id IN (:ids)")
    suspend fun updateOverrideForCourses(ids: List<Long>, override: Boolean)

    @Query("SELECT * FROM course_sessions WHERE courseId IN (:courseIds)")
    suspend fun getSessionsForCourses(courseIds: List<Long>): List<CourseSessionEntity>

    @Update
    suspend fun updateSessions(sessions: List<CourseSessionEntity>)

    @Transaction
    suspend fun saveCourseWithSessions(
        course: CourseEntity,
        sessions: List<CourseSessionEntity>
    ): Long {
        val courseId = if (course.id == 0L) {
            insertCourse(course)
        } else {
            updateCourse(course)
            deleteSessionsForCourse(course.id)
            course.id
        }
        if (sessions.isNotEmpty()) {
            insertSessions(sessions.map { it.copy(id = 0L, courseId = courseId) })
        }
        return courseId
    }
}

@Dao
interface CourseTaskDao {
    @Query("SELECT * FROM course_tasks ORDER BY completed ASC, createdAtMillis DESC")
    fun observeAll(): Flow<List<CourseTaskEntity>>

    @Query("SELECT * FROM course_tasks ORDER BY completed ASC, createdAtMillis DESC")
    suspend fun getAll(): List<CourseTaskEntity>

    @Query("SELECT * FROM course_tasks WHERE courseId = :courseId ORDER BY completed ASC, createdAtMillis DESC")
    fun observeForCourse(courseId: Long): Flow<List<CourseTaskEntity>>

    @Query(
        """
        SELECT * FROM course_tasks
        WHERE completed = 0
          AND triggerPhase = :phase
          AND (courseId = :courseId OR courseId IS NULL)
        ORDER BY createdAtMillis DESC
        """
    )
    suspend fun getActiveTasksForPhase(courseId: Long, phase: String): List<CourseTaskEntity>

    @Query("SELECT * FROM course_tasks WHERE id = :taskId")
    suspend fun getById(taskId: Long): CourseTaskEntity?

    @Query(
        """
        SELECT * FROM course_tasks
        WHERE completed = 0
          AND (
            (triggerPhase = 'PRE_CLASS' AND (courseId = :courseId OR courseId IS NULL))
            OR (remindBeforeNextClass = 1 AND courseId = :courseId)
          )
          AND (targetDateEpochDay IS NULL OR targetDateEpochDay <= :onEpochDay)
        ORDER BY createdAtMillis DESC
        """
    )
    suspend fun getPendingTasksForPreClass(courseId: Long, onEpochDay: Long): List<CourseTaskEntity>

    @Query(
        """
        SELECT * FROM course_tasks
        WHERE completed = 0
          AND customReminderAtMillis IS NOT NULL
          AND customReminderAtMillis > :nowMillis
        ORDER BY customReminderAtMillis ASC
        """
    )
    suspend fun getPendingCustomReminderTasks(nowMillis: Long): List<CourseTaskEntity>

    @Query("UPDATE course_tasks SET customReminderAtMillis = NULL WHERE id = :taskId")
    suspend fun clearCustomReminder(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: CourseTaskEntity): Long

    @Update
    suspend fun update(task: CourseTaskEntity)

    @Delete
    suspend fun delete(task: CourseTaskEntity)

    @Query("UPDATE course_tasks SET completed = :completed WHERE id = :taskId")
    suspend fun setCompleted(taskId: Long, completed: Boolean)

    @Query("DELETE FROM course_tasks WHERE completed = 1")
    suspend fun deleteCompleted()
}

@Dao
interface CourseExceptionDao {
    @Query("SELECT * FROM course_exceptions ORDER BY COALESCE(targetDateEpochDay, originalDateEpochDay, 0) ASC, createdAtMillis DESC")
    fun observeAll(): Flow<List<CourseExceptionEntity>>

    @Query("SELECT * FROM course_exceptions ORDER BY COALESCE(targetDateEpochDay, originalDateEpochDay, 0) ASC, createdAtMillis DESC")
    suspend fun getAll(): List<CourseExceptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(exception: CourseExceptionEntity): Long

    @Delete
    suspend fun delete(exception: CourseExceptionEntity)

    @Query("DELETE FROM course_exceptions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DaySwapDao {
    @Query("SELECT * FROM day_swaps ORDER BY dateEpochDay ASC")
    fun observeAll(): Flow<List<DaySwapEntity>>

    @Query("SELECT * FROM day_swaps ORDER BY dateEpochDay ASC")
    suspend fun getAll(): List<DaySwapEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(swap: DaySwapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(swaps: List<DaySwapEntity>)

    @Delete
    suspend fun delete(swap: DaySwapEntity)

    @Query("DELETE FROM day_swaps WHERE dateEpochDay = :dateEpochDay")
    suspend fun deleteByDate(dateEpochDay: Long)

    @Query("DELETE FROM day_swaps WHERE dateEpochDay IN (:dates)")
    suspend fun deleteByDates(dates: List<Long>)
}
