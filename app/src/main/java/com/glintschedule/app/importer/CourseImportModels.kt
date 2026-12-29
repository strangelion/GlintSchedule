package com.glintschedule.app.importer

import com.glintschedule.app.data.db.SectionTimeEntity
import kotlinx.serialization.Serializable

@Serializable
data class ImportedCourseDraft(
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val weeksMask: Long,
    val colorHex: String? = null,
    val note: String? = null
)

@Serializable
data class UnscheduledCourseDraft(
    val name: String,
    val teacher: String = "",
    val credits: Float = 0f,
    val note: String = ""
)

@Serializable
data class SerializableSectionTime(
    val sectionNumber: Int,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int
)

@Serializable
data class ImportResult(
    val courses: List<ImportedCourseDraft>,
    val unscheduledCourses: List<UnscheduledCourseDraft> = emptyList(),
    val sectionTimes: List<SectionTimeEntity>? = null,
    val semesterStartEpochDay: Long? = null,
    val currentWeek: Int? = null,
    val semesterName: String? = null,
    val totalWeeks: Int? = null,
    val warnings: List<String> = emptyList()
)

@Serializable
data class GlintScheduleBackup(
    val formatVersion: Int = 1,
    val semesterName: String = "导入学期",
    val semesterStartEpochDay: Long,
    val totalWeeks: Int = 20,
    val sectionTimes: List<SerializableSectionTime>,
    val courses: List<ImportedCourseDraft>,
    val unscheduledCourses: List<UnscheduledCourseDraft> = emptyList()
)
