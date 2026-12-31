package com.glintschedule.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.glintschedule.app.model.TaskTriggerPhase
import kotlinx.serialization.Serializable

@Entity(tableName = "semester_config")
data class SemesterConfigEntity(
    @PrimaryKey val id: Int = 1,
    val semesterName: String = "默认学期",
    val startDateEpochDay: Long,
    val totalWeeks: Int = 20,
    val showWeekends: Boolean = true,
    val showOngoingNotification: Boolean = true,
    val defaultPreClassLeadMinutes: Int = 15,
    val defaultPostClassDelayMinutes: Int = 0,
    val defaultPreActionsJson: String,
    val defaultPostActionsJson: String
)

@Serializable
@Entity(tableName = "section_times")
data class SectionTimeEntity(
    @PrimaryKey val sectionNumber: Int,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int
)

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val colorHex: String = "#5B8FB9",
    val note: String = "",
    val credits: Float = 0f,
    val isUnscheduled: Boolean = false,
    val overrideAutomation: Boolean = false,
    val preClassLeadMinutes: Int? = null,
    val postClassDelayMinutes: Int? = null,
    val preActionsJson: String? = null,
    val postActionsJson: String? = null
)

@Entity(
    tableName = "course_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId")]
)
data class CourseSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val startSection: Int,
    val endSection: Int,
    val locationOverride: String? = null,
    val teacherOverride: String? = null,
    val weeksMask: Long
)

@Entity(
    tableName = "course_tasks",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("courseId")]
)
data class CourseTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long? = null,
    val title: String,
    val triggerPhase: String = TaskTriggerPhase.POST_CLASS.name,
    val isRecurring: Boolean = false,
    val completed: Boolean = false,
    val targetDateEpochDay: Long? = null,
    val photoPath: String? = null,
    val remindBeforeNextClass: Boolean = true,
    val customReminderAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class CourseExceptionType(val label: String) {
    CANCELLED("停课"),
    MOVED("调课"),
    EXTRA("加课"),
    EXAM("考试")
}

@Entity(tableName = "course_exceptions")
data class CourseExceptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // CourseExceptionType.name
    val courseId: Long? = null,
    val sessionId: Long? = null,
    val originalDateEpochDay: Long? = null,
    val targetDateEpochDay: Long? = null,
    val targetStartSection: Int? = null,
    val targetEndSection: Int? = null,
    val targetStartMinuteOfDay: Int? = null,
    val targetEndMinuteOfDay: Int? = null,
    val titleOverride: String? = null,
    val locationOverride: String? = null,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class DaySwapMode(val label: String) {
    HOLIDAY("放假停课"),
    USE_WEEKDAY("调休补课")
}

@Entity(tableName = "day_swaps")
data class DaySwapEntity(
    @PrimaryKey val dateEpochDay: Long,
    val mode: String, // DaySwapMode.name
    val sourceDayOfWeek: Int? = null,
    val sourceWeekOverride: Int? = null,
    val label: String = ""
)

data class CourseWithSessions(
    @Embedded val course: CourseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "courseId"
    )
    val sessions: List<CourseSessionEntity>
)
