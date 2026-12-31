package com.glintschedule.app.engine

import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.DaySwapMode
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.model.AudioAction
import com.glintschedule.app.model.HailPreAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.util.WeekMaskUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class ResolvedClassInstance(
    val course: CourseEntity,
    val session: CourseSessionEntity,
    val weekNumber: Int,
    val date: LocalDate,
    val startDateTime: LocalDateTime,
    val endDateTime: LocalDateTime,
    val effectiveLocation: String,
    val effectiveTeacher: String,
    val effectiveLeadMinutes: Int,
    val effectivePostDelayMinutes: Int,
    val preConfig: PreClassActionConfig,
    val postConfig: PostClassActionConfig,
    val badgeText: String? = null,
    val exceptionId: Long? = null,
    val isNonCurrentWeek: Boolean = false,
    val isCustomClockTime: Boolean = false
) {
    val instanceKey: String
        get() = if (exceptionId != null) {
            "exc_${exceptionId}_${date.toEpochDay()}"
        } else {
            "${course.id}_${session.id}_${date.toEpochDay()}"
        }
}

data class UpcomingClassOccurrence(
    val instance: ResolvedClassInstance,
    val reminderDateTime: LocalDateTime
)

data class ConflictInfo(
    val existingCourseName: String,
    val dayOfWeek: Int,
    val overlapSections: String,
    val overlapWeeks: String
)

enum class AlarmEventType {
    PRE_CLASS_REMINDER,
    CLASS_START,
    CLASS_END,
    MIDNIGHT_REFRESH
}

data class ScheduledAlarmEvent(
    val eventType: AlarmEventType,
    val triggerAtMillis: Long,
    val requestCode: Int,
    val isStrongAlarm: Boolean,
    val instance: ResolvedClassInstance?
)

sealed interface LiveScheduleStatus {
    data class InClass(val instance: ResolvedClassInstance, val endEpochMillis: Long) : LiveScheduleStatus
    data class UpcomingClass(val instance: ResolvedClassInstance, val startEpochMillis: Long) : LiveScheduleStatus
    data object AllDoneToday : LiveScheduleStatus
    data object NoClassToday : LiveScheduleStatus
}

object ScheduleCalculator {

    fun getClassesForDate(
        date: LocalDate,
        config: SemesterConfigEntity,
        coursesWithSessions: List<CourseWithSessions>,
        sectionTimes: List<SectionTimeEntity>,
        exceptions: List<CourseExceptionEntity> = emptyList(),
        daySwaps: List<DaySwapEntity> = emptyList()
    ): List<ResolvedClassInstance> {
        val epochDay = date.toEpochDay()
        val week = WeekMaskUtils.currentWeekNumber(config.startDateEpochDay, date)
        val timeMap = sectionTimes.associateBy { it.sectionNumber }
        val courseMap = coursesWithSessions.associateBy { it.course.id }
        val swap = daySwaps.firstOrNull { it.dateEpochDay == epochDay }

        val suppressedSessionIds = exceptions
            .filter {
                (it.type == CourseExceptionType.CANCELLED.name || it.type == CourseExceptionType.MOVED.name) &&
                    it.originalDateEpochDay == epochDay
            }
            .mapNotNull { it.sessionId }
            .toSet()

        val instances = mutableListOf<ResolvedClassInstance>()

        // 1. Regular weekly classes (respecting holiday / day-swap)
        val isHoliday = swap?.mode == DaySwapMode.HOLIDAY.name
        if (!isHoliday && week in 1..config.totalWeeks) {
            val effectiveDayOfWeek = if (swap?.mode == DaySwapMode.USE_WEEKDAY.name && swap.sourceDayOfWeek != null) {
                swap.sourceDayOfWeek.coerceIn(1, 7)
            } else {
                date.dayOfWeek.value
            }
            val effectiveWeek = if (swap?.mode == DaySwapMode.USE_WEEKDAY.name && swap.sourceWeekOverride != null) {
                swap.sourceWeekOverride.coerceIn(1, config.totalWeeks)
            } else {
                week
            }
            val swapBadge = if (swap?.mode == DaySwapMode.USE_WEEKDAY.name) "调休" else null

            for (cws in coursesWithSessions) {
                if (cws.course.isUnscheduled) continue
                val preConfig = AutomationRuleResolver.effectivePreConfig(cws.course, config)
                val postConfig = AutomationRuleResolver.effectivePostConfig(cws.course, config)
                val leadMinutes = AutomationRuleResolver.effectivePreLeadMinutes(cws.course, config)
                val postDelayMinutes = AutomationRuleResolver.effectivePostDelayMinutes(cws.course, config)

                for (session in cws.sessions) {
                    if (session.dayOfWeek != effectiveDayOfWeek) continue
                    if (!WeekMaskUtils.isActiveInWeek(session.weeksMask, effectiveWeek)) continue
                    if (session.id != 0L && session.id in suppressedSessionIds) continue

                    val (startTime, endTime) = resolveTimesForSections(timeMap, session.startSection, session.endSection)
                    val effectiveLocation = session.locationOverride?.takeIf { it.isNotBlank() }
                        ?: cws.course.location
                    val effectiveTeacher = session.teacherOverride?.takeIf { it.isNotBlank() }
                        ?: cws.course.teacher

                    instances.add(
                        ResolvedClassInstance(
                            course = cws.course,
                            session = session,
                            weekNumber = week.coerceAtLeast(1),
                            date = date,
                            startDateTime = LocalDateTime.of(date, startTime),
                            endDateTime = LocalDateTime.of(date, endTime),
                            effectiveLocation = effectiveLocation,
                            effectiveTeacher = effectiveTeacher,
                            effectiveLeadMinutes = leadMinutes,
                            effectivePostDelayMinutes = postDelayMinutes,
                            preConfig = preConfig,
                            postConfig = postConfig,
                            badgeText = swapBadge
                        )
                    )
                }
            }
        }

        // 2. Targeted exceptions for this date (MOVED / EXTRA / EXAM)
        for (exc in exceptions) {
            if (exc.targetDateEpochDay != epochDay) continue
            if (exc.type == CourseExceptionType.CANCELLED.name) continue

            val linkedCws = exc.courseId?.let { courseMap[it] }
            val linkedSession = linkedCws?.sessions?.firstOrNull { it.id == exc.sessionId }
            val hasCustomClock = exc.targetStartMinuteOfDay != null && exc.targetEndMinuteOfDay != null
            val (startSec, endSec) = when {
                exc.targetStartSection != null -> {
                    val s = exc.targetStartSection
                    s to (exc.targetEndSection ?: s).coerceAtLeast(s)
                }
                hasCustomClock -> inferSectionsForMinutes(
                    sectionTimes,
                    exc.targetStartMinuteOfDay!!,
                    exc.targetEndMinuteOfDay!!
                )
                else -> {
                    val s = linkedSession?.startSection ?: 1
                    s to (linkedSession?.endSection ?: s).coerceAtLeast(s)
                }
            }

            val (startTime, endTime) = if (hasCustomClock) {
                minuteToTime(exc.targetStartMinuteOfDay!!) to minuteToTime(exc.targetEndMinuteOfDay!!)
            } else {
                resolveTimesForSections(timeMap, startSec, endSec)
            }

            val badge = when (exc.type) {
                CourseExceptionType.MOVED.name -> "调课"
                CourseExceptionType.EXAM.name -> "考试"
                else -> "加课"
            }

            val courseEntity = linkedCws?.course ?: CourseEntity(
                id = -(exc.id.coerceAtLeast(1L)),
                name = exc.titleOverride?.takeIf { it.isNotBlank() } ?: badge,
                location = exc.locationOverride.orEmpty(),
                colorHex = if (exc.type == CourseExceptionType.EXAM.name) "#D97B7B" else "#E09F5A",
                note = exc.note
            )
            val effectiveCourse = if (!exc.titleOverride.isNullOrBlank() && linkedCws != null) {
                courseEntity.copy(name = exc.titleOverride)
            } else courseEntity

            val syntheticSession = (linkedSession ?: CourseSessionEntity(
                id = -(exc.id.coerceAtLeast(1L)),
                courseId = effectiveCourse.id,
                dayOfWeek = date.dayOfWeek.value,
                startSection = startSec,
                endSection = endSec,
                weeksMask = 0L
            )).copy(
                dayOfWeek = date.dayOfWeek.value,
                startSection = startSec,
                endSection = endSec
            )

            val preConfig = AutomationRuleResolver.effectivePreConfig(effectiveCourse, config)
            val postConfig = AutomationRuleResolver.effectivePostConfig(effectiveCourse, config)
            val leadMinutes = AutomationRuleResolver.effectivePreLeadMinutes(effectiveCourse, config)
            val postDelayMinutes = AutomationRuleResolver.effectivePostDelayMinutes(effectiveCourse, config)

            instances.add(
                ResolvedClassInstance(
                    course = effectiveCourse,
                    session = syntheticSession,
                    weekNumber = week.coerceAtLeast(1),
                    date = date,
                    startDateTime = LocalDateTime.of(date, startTime),
                    endDateTime = LocalDateTime.of(date, endTime),
                    effectiveLocation = exc.locationOverride?.takeIf { it.isNotBlank() }
                        ?: linkedSession?.locationOverride?.takeIf { it.isNotBlank() }
                        ?: effectiveCourse.location,
                    effectiveTeacher = linkedSession?.teacherOverride?.takeIf { it.isNotBlank() }
                        ?: effectiveCourse.teacher,
                    effectiveLeadMinutes = leadMinutes,
                    effectivePostDelayMinutes = postDelayMinutes,
                    preConfig = preConfig,
                    postConfig = postConfig,
                    badgeText = badge,
                    exceptionId = exc.id,
                    isCustomClockTime = hasCustomClock
                )
            )
        }

        return instances.sortedBy { it.startDateTime }
    }

    fun getClassesForWeek(
        week: Int,
        config: SemesterConfigEntity,
        coursesWithSessions: List<CourseWithSessions>,
        sectionTimes: List<SectionTimeEntity>,
        exceptions: List<CourseExceptionEntity> = emptyList(),
        daySwaps: List<DaySwapEntity> = emptyList(),
        includeNonCurrentWeek: Boolean = false
    ): Map<Int, List<ResolvedClassInstance>> {
        val timeMap = sectionTimes.associateBy { it.sectionNumber }
        val result = linkedMapOf<Int, List<ResolvedClassInstance>>()
        for (day in 1..7) {
            val date = WeekMaskUtils.dateForWeekAndDay(config.startDateEpochDay, week, day)
            val active = getClassesForDate(date, config, coursesWithSessions, sectionTimes, exceptions, daySwaps)
            if (!includeNonCurrentWeek) {
                result[day] = active
            } else {
                val activeKeys = active.map { Triple(it.course.id, it.session.startSection, it.session.endSection) }.toSet()
                val offWeek = mutableListOf<ResolvedClassInstance>()
                for (cws in coursesWithSessions) {
                    if (cws.course.isUnscheduled) continue
                    val preConfig = AutomationRuleResolver.effectivePreConfig(cws.course, config)
                    val postConfig = AutomationRuleResolver.effectivePostConfig(cws.course, config)
                    val leadMinutes = AutomationRuleResolver.effectivePreLeadMinutes(cws.course, config)
                    val postDelayMinutes = AutomationRuleResolver.effectivePostDelayMinutes(cws.course, config)
                    for (session in cws.sessions) {
                        if (session.dayOfWeek != day) continue
                        if (WeekMaskUtils.isActiveInWeek(session.weeksMask, week)) continue
                        val key = Triple(cws.course.id, session.startSection, session.endSection)
                        if (key in activeKeys) continue
                        val (startTime, endTime) = resolveTimesForSections(timeMap, session.startSection, session.endSection)
                        val effectiveLocation = session.locationOverride?.takeIf { it.isNotBlank() }
                            ?: cws.course.location
                        val effectiveTeacher = session.teacherOverride?.takeIf { it.isNotBlank() }
                            ?: cws.course.teacher
                        offWeek.add(
                            ResolvedClassInstance(
                                course = cws.course,
                                session = session,
                                weekNumber = week.coerceAtLeast(1),
                                date = date,
                                startDateTime = LocalDateTime.of(date, startTime),
                                endDateTime = LocalDateTime.of(date, endTime),
                                effectiveLocation = effectiveLocation,
                                effectiveTeacher = effectiveTeacher,
                                effectiveLeadMinutes = leadMinutes,
                                effectivePostDelayMinutes = postDelayMinutes,
                                preConfig = preConfig,
                                postConfig = postConfig,
                                badgeText = "非本周",
                                isNonCurrentWeek = true
                            )
                        )
                    }
                }
                result[day] = (active + offWeek).sortedBy { it.startDateTime }
            }
        }
        return result
    }

    fun detectConflicts(
        candidateSessions: List<CourseSessionEntity>,
        existingCourses: List<CourseWithSessions>,
        excludeCourseId: Long = 0L
    ): List<ConflictInfo> {
        val conflicts = mutableListOf<ConflictInfo>()
        for (cand in candidateSessions) {
            for (cws in existingCourses) {
                if (cws.course.isUnscheduled || (excludeCourseId != 0L && cws.course.id == excludeCourseId)) continue
                for (existing in cws.sessions) {
                    if (existing.dayOfWeek != cand.dayOfWeek) continue
                    val weekOverlap = existing.weeksMask and cand.weeksMask
                    if (weekOverlap == 0L) continue
                    val secStart = maxOf(existing.startSection, cand.startSection)
                    val secEnd = minOf(existing.endSection, cand.endSection)
                    if (secStart <= secEnd) {
                        conflicts.add(
                            ConflictInfo(
                                existingCourseName = cws.course.name,
                                dayOfWeek = cand.dayOfWeek,
                                overlapSections = if (secStart == secEnd) "第${secStart}节" else "第${secStart}-${secEnd}节",
                                overlapWeeks = WeekMaskUtils.formatWeeks(weekOverlap)
                            )
                        )
                    }
                }
            }
        }
        return conflicts.distinct()
    }

    fun hasImminentNextClass(
        justEnded: ResolvedClassInstance,
        allClassesToday: List<ResolvedClassInstance>,
        thresholdMinutes: Long = 20L
    ): Boolean {
        return allClassesToday.any { next ->
            next.instanceKey != justEnded.instanceKey &&
                !next.startDateTime.isBefore(justEnded.endDateTime) &&
                java.time.Duration.between(justEnded.endDateTime, next.startDateTime).toMinutes() <= thresholdMinutes
        }
    }

    fun computeLiveStatus(
        now: LocalDateTime,
        todayClasses: List<ResolvedClassInstance>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LiveScheduleStatus {
        if (todayClasses.isEmpty()) return LiveScheduleStatus.NoClassToday
        val ongoing = todayClasses.firstOrNull { !now.isBefore(it.startDateTime) && now.isBefore(it.endDateTime) }
        if (ongoing != null) {
            return LiveScheduleStatus.InClass(
                instance = ongoing,
                endEpochMillis = ongoing.endDateTime.atZone(zoneId).toInstant().toEpochMilli()
            )
        }
        val upcoming = todayClasses.firstOrNull { now.isBefore(it.startDateTime) }
        if (upcoming != null) {
            return LiveScheduleStatus.UpcomingClass(
                instance = upcoming,
                startEpochMillis = upcoming.startDateTime.atZone(zoneId).toInstant().toEpochMilli()
            )
        }
        return LiveScheduleStatus.AllDoneToday
    }

    fun computeUpcomingEvents(
        now: LocalDateTime,
        config: SemesterConfigEntity,
        coursesWithSessions: List<CourseWithSessions>,
        sectionTimes: List<SectionTimeEntity>,
        exceptions: List<CourseExceptionEntity> = emptyList(),
        daySwaps: List<DaySwapEntity> = emptyList(),
        horizonDays: Int = 3,
        maxEvents: Int = 16,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledAlarmEvent> {
        val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
        val events = mutableListOf<ScheduledAlarmEvent>()

        for (dayOffset in 0..horizonDays) {
            val date = now.toLocalDate().plusDays(dayOffset.toLong())
            val classes = getClassesForDate(date, config, coursesWithSessions, sectionTimes, exceptions, daySwaps)
            for (inst in classes) {
                val hasPreAction = inst.preConfig.enableReminder ||
                    inst.preConfig.audioAction != AudioAction.NONE ||
                    inst.preConfig.adjustBrightness ||
                    inst.preConfig.hailAction != HailPreAction.NONE ||
                    inst.preConfig.enableBroadcastIntent
                if (hasPreAction) {
                    val preTime = inst.startDateTime.minusMinutes(inst.effectiveLeadMinutes.toLong())
                    val preMillis = preTime.atZone(zoneId).toInstant().toEpochMilli()
                    if (preMillis > nowMillis + 2_000L) {
                        events.add(
                            ScheduledAlarmEvent(
                                eventType = AlarmEventType.PRE_CLASS_REMINDER,
                                triggerAtMillis = preMillis,
                                requestCode = stableRequestCode(AlarmEventType.PRE_CLASS_REMINDER, inst.instanceKey),
                                isStrongAlarm = inst.preConfig.strongAlarmMode && inst.preConfig.enableReminder,
                                instance = inst
                            )
                        )
                    }
                }

                val startMillis = inst.startDateTime.atZone(zoneId).toInstant().toEpochMilli()
                if (startMillis > nowMillis + 2_000L) {
                    events.add(
                        ScheduledAlarmEvent(
                            eventType = AlarmEventType.CLASS_START,
                            triggerAtMillis = startMillis,
                            requestCode = stableRequestCode(AlarmEventType.CLASS_START, inst.instanceKey),
                            isStrongAlarm = false,
                            instance = inst
                        )
                    )
                }

                val endTime = inst.endDateTime.plusMinutes(inst.effectivePostDelayMinutes.toLong())
                val endMillis = endTime.atZone(zoneId).toInstant().toEpochMilli()
                if (endMillis > nowMillis + 2_000L) {
                    events.add(
                        ScheduledAlarmEvent(
                            eventType = AlarmEventType.CLASS_END,
                            triggerAtMillis = endMillis,
                            requestCode = stableRequestCode(AlarmEventType.CLASS_END, inst.instanceKey),
                            isStrongAlarm = false,
                            instance = inst
                        )
                    )
                }
            }
        }

        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1)
        val midnightMillis = nextMidnight.atZone(zoneId).toInstant().toEpochMilli()
        events.add(
            ScheduledAlarmEvent(
                eventType = AlarmEventType.MIDNIGHT_REFRESH,
                triggerAtMillis = midnightMillis,
                requestCode = REQUEST_CODE_MIDNIGHT,
                isStrongAlarm = false,
                instance = null
            )
        )

        return events.sortedBy { it.triggerAtMillis }.take(maxEvents)
    }

    fun findUpcomingCourseOccurrences(
        courseId: Long,
        after: LocalDateTime,
        config: SemesterConfigEntity,
        coursesWithSessions: List<CourseWithSessions>,
        sectionTimes: List<SectionTimeEntity>,
        exceptions: List<CourseExceptionEntity> = emptyList(),
        daySwaps: List<DaySwapEntity> = emptyList(),
        maxDays: Int = 45,
        limit: Int = 4
    ): List<UpcomingClassOccurrence> {
        if (courseId <= 0L || limit <= 0) return emptyList()
        val result = mutableListOf<UpcomingClassOccurrence>()
        val startDate = after.toLocalDate()
        for (dayOffset in 0..maxDays) {
            val date = startDate.plusDays(dayOffset.toLong())
            val classes = getClassesForDate(date, config, coursesWithSessions, sectionTimes, exceptions, daySwaps)
            for (inst in classes) {
                if (inst.course.id != courseId) continue
                if (!inst.startDateTime.isAfter(after)) continue
                val reminderTime = inst.startDateTime.minusMinutes(inst.effectiveLeadMinutes.toLong())
                result.add(UpcomingClassOccurrence(instance = inst, reminderDateTime = reminderTime))
                if (result.size >= limit) return result
            }
        }
        return result
    }

    internal fun inferSectionsForMinutes(
        sectionTimes: List<SectionTimeEntity>,
        startMin: Int,
        endMin: Int
    ): Pair<Int, Int> {
        val sorted = sectionTimes.sortedBy { it.sectionNumber }
        if (sorted.isEmpty()) return 1 to 2
        val overlapping = sorted.filter { it.endMinuteOfDay > startMin && it.startMinuteOfDay < endMin }
        if (overlapping.isNotEmpty()) {
            return overlapping.first().sectionNumber to overlapping.last().sectionNumber
        }
        // Fallback for break/lunch exams: snap to the nearest single section midpoint
        val mid = (startMin + endMin) / 2
        val nearest = sorted.minByOrNull { kotlin.math.abs((it.startMinuteOfDay + it.endMinuteOfDay) / 2 - mid) }
            ?: sorted.first()
        return nearest.sectionNumber to nearest.sectionNumber
    }

    private fun resolveTimesForSections(
        timeMap: Map<Int, SectionTimeEntity>,
        startSection: Int,
        endSection: Int
    ): Pair<LocalTime, LocalTime> {
        val startSlot = timeMap[startSection]
            ?: SectionTimeEntity(startSection, 8 * 60 + (startSection - 1) * 55, 8 * 60 + (startSection - 1) * 55 + 45)
        val endSlot = timeMap[endSection] ?: startSlot
        return minuteToTime(startSlot.startMinuteOfDay) to minuteToTime(endSlot.endMinuteOfDay)
    }

    private fun minuteToTime(minuteOfDay: Int): LocalTime = LocalTime.of(
        (minuteOfDay / 60).coerceIn(0, 23),
        (minuteOfDay % 60).coerceIn(0, 59)
    )

    const val REQUEST_CODE_MIDNIGHT = 990_001

    private fun stableRequestCode(type: AlarmEventType, instanceKey: String): Int {
        val raw = "${type.name}:$instanceKey".hashCode()
        return (raw and 0x7FFFFFFF).coerceAtLeast(100)
    }
}
