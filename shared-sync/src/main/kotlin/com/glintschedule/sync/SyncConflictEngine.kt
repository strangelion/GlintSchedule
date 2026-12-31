package com.glintschedule.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

enum class SyncConflictKind(val label: String) {
    SEMESTER_CONFIG_DIFF("学期与作息差异"),
    COURSE_MODIFIED_BOTH("课程信息冲突"),
    COURSE_ONLY_LOCAL("仅本机存在课程"),
    COURSE_ONLY_REMOTE("仅对端存在课程"),
    TASK_DIFF("待办状态/提醒差异"),
    DAY_SWAP_DIFF("放假/调休冲突"),
    EXCEPTION_DIFF("调课/考试差异")
}

enum class ConflictChoice(val label: String) {
    KEEP_LOCAL("保留本机"),
    KEEP_REMOTE("保留对端"),
    MERGE_BOTH("双方合并")
}

enum class SyncMergeStrategy(val label: String) {
    SMART_MERGE("智能合并"),
    PREFER_REMOTE("以对端为主"),
    PREFER_LOCAL("以本机为主")
}

data class SyncConflict(
    val id: String,
    val kind: SyncConflictKind,
    val title: String,
    val localSummary: String,
    val remoteSummary: String,
    val defaultChoice: ConflictChoice
)

data class ScheduleCollision(
    val courseAName: String,
    val courseBName: String,
    val dayOfWeek: Int,
    val overlapSections: String,
    val overlapWeeks: String
)

data class SyncDiffReport(
    val conflicts: List<SyncConflict>,
    val localCollisions: List<ScheduleCollision>,
    val remoteCollisions: List<ScheduleCollision>,
    val mergedCollisions: List<ScheduleCollision>,
    val summary: String
)

object SyncConflictEngine {

    fun detectScheduleCollisions(courses: List<SyncCourse>): List<ScheduleCollision> {
        val scheduled = courses.filter { !it.isUnscheduled && it.sessions.isNotEmpty() }
        val collisions = linkedSetOf<ScheduleCollision>()
        for (i in scheduled.indices) {
            val a = scheduled[i]
            for (j in i + 1 until scheduled.size) {
                val b = scheduled[j]
                for (sa in a.sessions) {
                    for (sb in b.sessions) {
                        if (sa.dayOfWeek != sb.dayOfWeek) continue
                        val overlapMask = sa.weeksMask and sb.weeksMask
                        if (overlapMask == 0L) continue
                        val secStart = maxOf(sa.startSection, sb.startSection)
                        val secEnd = minOf(sa.endSection, sb.endSection)
                        if (secStart <= secEnd) {
                            val secText = if (secStart == secEnd) "第${secStart}节" else "第${secStart}-${secEnd}节"
                            collisions.add(
                                ScheduleCollision(
                                    courseAName = a.name,
                                    courseBName = b.name,
                                    dayOfWeek = sa.dayOfWeek,
                                    overlapSections = secText,
                                    overlapWeeks = SyncWeekMask.formatWeeks(overlapMask)
                                )
                            )
                        }
                    }
                }
            }
        }
        return collisions.toList()
    }

    private fun courseMatchKey(c: SyncCourse): String =
        c.syncKey.ifBlank { SyncKeyGenerator.courseKey(c.name, c.teacher) }

    private fun taskMatchKey(t: SyncTask): String {
        val normalizedCourse = SyncKeyGenerator.normalize(t.courseName.orEmpty())
        val normalizedTitle = SyncKeyGenerator.normalize(t.title)
        return t.syncKey.ifBlank { "t:$normalizedCourse|$normalizedTitle|${t.createdAtMillis / 1000L}" }
    }

    private fun taskSemanticKey(t: SyncTask): String =
        "${SyncKeyGenerator.normalize(t.courseName.orEmpty())}|${SyncKeyGenerator.normalize(t.title)}"

    private fun exceptionMatchKey(e: SyncException): String =
        e.syncKey.ifBlank {
            SyncKeyGenerator.exceptionKey(
                e.type, e.courseName, e.originalDateEpochDay, e.targetDateEpochDay, e.targetStartSection, e.titleOverride
            )
        }

    private fun courseContentSignature(c: SyncCourse): String {
        val sessionsSig = c.sessions
            .sortedWith(compareBy({ it.dayOfWeek }, { it.startSection }, { it.endSection }, { it.weeksMask }))
            .joinToString(";") {
                "${it.dayOfWeek}:${it.startSection}-${it.endSection}:${it.weeksMask}:${it.locationOverride.orEmpty()}:${it.teacherOverride.orEmpty()}"
            }
        return "${SyncKeyGenerator.normalize(c.name)}|${SyncKeyGenerator.normalize(c.teacher)}|${SyncKeyGenerator.normalize(c.location)}|${c.isUnscheduled}|${c.note.trim()}|$sessionsSig"
    }

    private fun summarizeCourse(c: SyncCourse): String {
        if (c.isUnscheduled) return "未排课 · ${c.teacher.ifBlank { "无教师" }}"
        val slots = c.sessions.joinToString("，") {
            val sec = if (it.startSection == it.endSection) "第${it.startSection}节" else "第${it.startSection}-${it.endSection}节"
            "${SyncWeekMask.weekdayLabel(it.dayOfWeek)}$sec(${SyncWeekMask.formatWeeks(it.weeksMask)})"
        }
        val loc = c.location.ifBlank { "未填教室" }
        return "$loc · $slots"
    }

    private fun summarizeTask(t: SyncTask): String {
        val state = if (t.completed) "已完成" else "未完成"
        val rem = buildList {
            if (t.remindBeforeNextClass && !t.courseName.isNullOrBlank()) add("课前提醒")
            if (t.customReminderAtMillis != null) add("定时提醒")
            if (t.targetDateEpochDay != null) add("目标日${LocalDate.ofEpochDay(t.targetDateEpochDay)}")
        }.joinToString("/")
        return if (rem.isEmpty()) state else "$state · $rem"
    }

    private fun summarizeDaySwap(d: SyncDaySwap): String {
        val date = LocalDate.ofEpochDay(d.dateEpochDay)
        val desc = if (d.mode == "HOLIDAY") "放假停课" else "按${SyncWeekMask.weekdayLabel(d.sourceDayOfWeek ?: 1)}上课"
        return "$date $desc${if (d.label.isNotBlank()) "（${d.label}）" else ""}"
    }

    fun analyze(local: GlintSyncSnapshot, remote: GlintSyncSnapshot): SyncDiffReport {
        val conflicts = mutableListOf<SyncConflict>()

        // 1. Semester & section times diff
        val semDiff = local.semester != remote.semester || local.sectionTimes != remote.sectionTimes
        if (semDiff) {
            val defaultChoice = if (remote.exportedAtMillis >= local.exportedAtMillis) {
                ConflictChoice.KEEP_REMOTE
            } else ConflictChoice.KEEP_LOCAL
            conflicts.add(
                SyncConflict(
                    id = "semester_config",
                    kind = SyncConflictKind.SEMESTER_CONFIG_DIFF,
                    title = "学期配置与作息时间",
                    localSummary = "${local.semester.semesterName} · ${local.semester.totalWeeks}周 · 开学 ${LocalDate.ofEpochDay(local.semester.startDateEpochDay)} · ${local.sectionTimes.size}节",
                    remoteSummary = "${remote.semester.semesterName} · ${remote.semester.totalWeeks}周 · 开学 ${LocalDate.ofEpochDay(remote.semester.startDateEpochDay)} · ${remote.sectionTimes.size}节",
                    defaultChoice = defaultChoice
                )
            )
        }

        // 2. Courses diff (match by syncKey, fallback by normalized course name)
        val localCoursesByName = local.courses.associateBy { SyncKeyGenerator.normalize(it.name) }
        val remoteCoursesByName = remote.courses.associateBy { SyncKeyGenerator.normalize(it.name) }
        val allCourseNames = (localCoursesByName.keys + remoteCoursesByName.keys).sorted()
        for (normName in allCourseNames) {
            val lc = localCoursesByName[normName]
            val rc = remoteCoursesByName[normName]
            when {
                lc != null && rc == null -> conflicts.add(
                    SyncConflict(
                        id = "course:$normName",
                        kind = SyncConflictKind.COURSE_ONLY_LOCAL,
                        title = "课程：${lc.name}",
                        localSummary = summarizeCourse(lc),
                        remoteSummary = "对端不存在",
                        defaultChoice = ConflictChoice.KEEP_LOCAL
                    )
                )
                lc == null && rc != null -> conflicts.add(
                    SyncConflict(
                        id = "course:$normName",
                        kind = SyncConflictKind.COURSE_ONLY_REMOTE,
                        title = "课程：${rc.name}",
                        localSummary = "本机不存在",
                        remoteSummary = summarizeCourse(rc),
                        defaultChoice = ConflictChoice.KEEP_REMOTE
                    )
                )
                lc != null && rc != null -> {
                    if (courseContentSignature(lc) != courseContentSignature(rc)) {
                        val defaultChoice = if (remote.exportedAtMillis >= local.exportedAtMillis) {
                            ConflictChoice.KEEP_REMOTE
                        } else ConflictChoice.KEEP_LOCAL
                        conflicts.add(
                            SyncConflict(
                                id = "course:$normName",
                                kind = SyncConflictKind.COURSE_MODIFIED_BOTH,
                                title = "课程：${lc.name}",
                                localSummary = summarizeCourse(lc),
                                remoteSummary = summarizeCourse(rc),
                                defaultChoice = defaultChoice
                            )
                        )
                    }
                }
            }
        }

        // 3. Tasks diff
        val localTasksMap = local.tasks.associateBy { taskSemanticKey(it) }
        val remoteTasksMap = remote.tasks.associateBy { taskSemanticKey(it) }
        val allTaskKeys = (localTasksMap.keys + remoteTasksMap.keys).sorted()
        for (tk in allTaskKeys) {
            val lt = localTasksMap[tk]
            val rt = remoteTasksMap[tk]
            if (lt != null && rt != null) {
                val differs = lt.completed != rt.completed ||
                    lt.remindBeforeNextClass != rt.remindBeforeNextClass ||
                    lt.customReminderAtMillis != rt.customReminderAtMillis ||
                    lt.targetDateEpochDay != rt.targetDateEpochDay ||
                    lt.triggerPhase != rt.triggerPhase
                if (differs) {
                    val defaultChoice = if (rt.completed && !lt.completed) ConflictChoice.KEEP_REMOTE
                    else if (lt.completed && !rt.completed) ConflictChoice.KEEP_LOCAL
                    else if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE
                    else ConflictChoice.KEEP_LOCAL
                    conflicts.add(
                        SyncConflict(
                            id = "task:$tk",
                            kind = SyncConflictKind.TASK_DIFF,
                            title = "待办：${lt.title}",
                            localSummary = summarizeTask(lt),
                            remoteSummary = summarizeTask(rt),
                            defaultChoice = defaultChoice
                        )
                    )
                }
            }
        }

        // 4. Day swaps diff
        val localSwaps = local.daySwaps.associateBy { it.dateEpochDay }
        val remoteSwaps = remote.daySwaps.associateBy { it.dateEpochDay }
        for (epoch in (localSwaps.keys + remoteSwaps.keys).sorted()) {
            val ls = localSwaps[epoch]
            val rs = remoteSwaps[epoch]
            if (ls != null && rs != null && ls != rs) {
                conflicts.add(
                    SyncConflict(
                        id = "swap:$epoch",
                        kind = SyncConflictKind.DAY_SWAP_DIFF,
                        title = "调休/放假：${LocalDate.ofEpochDay(epoch)}",
                        localSummary = summarizeDaySwap(ls),
                        remoteSummary = summarizeDaySwap(rs),
                        defaultChoice = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
                    )
                )
            }
        }

        // 5. Exceptions diff
        val localExcs = local.exceptions.associateBy { exceptionMatchKey(it) }
        val remoteExcs = remote.exceptions.associateBy { exceptionMatchKey(it) }
        for (ek in (localExcs.keys + remoteExcs.keys).sorted()) {
            val le = localExcs[ek]
            val re = remoteExcs[ek]
            if (le != null && re != null && le != re) {
                conflicts.add(
                    SyncConflict(
                        id = "exc:$ek",
                        kind = SyncConflictKind.EXCEPTION_DIFF,
                        title = "课程调整：${le.titleOverride ?: le.courseName ?: le.type}",
                        localSummary = "${le.type} ${le.locationOverride.orEmpty()} ${le.note}".trim(),
                        remoteSummary = "${re.type} ${re.locationOverride.orEmpty()} ${re.note}".trim(),
                        defaultChoice = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
                    )
                )
            }
        }

        val localCols = detectScheduleCollisions(local.courses)
        val remoteCols = detectScheduleCollisions(remote.courses)
        val mergedPreview = merge(
            local = local,
            remote = remote,
            strategy = SyncMergeStrategy.SMART_MERGE,
            choices = emptyMap(),
            deviceId = local.deviceId,
            deviceName = local.deviceName
        )
        val mergedCols = detectScheduleCollisions(mergedPreview.courses)

        val summary = buildString {
            append("共发现 ${conflicts.size} 项差异")
            if (mergedCols.isNotEmpty()) append("，合并后存在 ${mergedCols.size} 处排课时间冲突")
            else append("，合并后无排课时间冲突")
        }

        return SyncDiffReport(
            conflicts = conflicts,
            localCollisions = localCols,
            remoteCollisions = remoteCols,
            mergedCollisions = mergedCols,
            summary = summary
        )
    }

    fun merge(
        local: GlintSyncSnapshot,
        remote: GlintSyncSnapshot,
        strategy: SyncMergeStrategy = SyncMergeStrategy.SMART_MERGE,
        choices: Map<String, ConflictChoice> = emptyMap(),
        deviceId: String = local.deviceId,
        deviceName: String = local.deviceName
    ): GlintSyncSnapshot {
        fun resolveChoice(id: String, defaultWhenSmart: ConflictChoice): ConflictChoice {
            choices[id]?.let { return it }
            return when (strategy) {
                SyncMergeStrategy.PREFER_LOCAL -> ConflictChoice.KEEP_LOCAL
                SyncMergeStrategy.PREFER_REMOTE -> ConflictChoice.KEEP_REMOTE
                SyncMergeStrategy.SMART_MERGE -> defaultWhenSmart
            }
        }

        val semDefault = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
        val semChoice = resolveChoice("semester_config", semDefault)
        val mergedSemester = if (semChoice == ConflictChoice.KEEP_REMOTE) remote.semester else local.semester
        val mergedTimes = if (semChoice == ConflictChoice.KEEP_REMOTE) remote.sectionTimes else local.sectionTimes

        // Courses
        val localCoursesByName = local.courses.associateBy { SyncKeyGenerator.normalize(it.name) }
        val remoteCoursesByName = remote.courses.associateBy { SyncKeyGenerator.normalize(it.name) }
        val mergedCourses = mutableListOf<SyncCourse>()
        for (normName in (localCoursesByName.keys + remoteCoursesByName.keys).sorted()) {
            val lc = localCoursesByName[normName]
            val rc = remoteCoursesByName[normName]
            when {
                lc != null && rc == null -> {
                    val choice = resolveChoice("course:$normName", ConflictChoice.KEEP_LOCAL)
                    if (choice != ConflictChoice.KEEP_REMOTE) mergedCourses.add(lc)
                }
                lc == null && rc != null -> {
                    val choice = resolveChoice("course:$normName", ConflictChoice.KEEP_REMOTE)
                    if (choice != ConflictChoice.KEEP_LOCAL) mergedCourses.add(rc)
                }
                lc != null && rc != null -> {
                    if (courseContentSignature(lc) == courseContentSignature(rc)) {
                        mergedCourses.add(lc.copy(syncKey = courseMatchKey(lc)))
                    } else {
                        val def = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
                        when (resolveChoice("course:$normName", def)) {
                            ConflictChoice.KEEP_LOCAL -> mergedCourses.add(lc.copy(syncKey = courseMatchKey(lc)))
                            ConflictChoice.KEEP_REMOTE -> mergedCourses.add(rc.copy(syncKey = courseMatchKey(rc)))
                            ConflictChoice.MERGE_BOTH -> {
                                val combinedSessions = (lc.sessions + rc.sessions).distinctBy {
                                    Triple(it.dayOfWeek, it.startSection, it.endSection) to it.weeksMask
                                }
                                mergedCourses.add(
                                    lc.copy(
                                        syncKey = courseMatchKey(lc),
                                        teacher = lc.teacher.ifBlank { rc.teacher },
                                        location = lc.location.ifBlank { rc.location },
                                        note = listOf(lc.note.trim(), rc.note.trim()).filter { it.isNotEmpty() }.distinct().joinToString("；"),
                                        sessions = combinedSessions
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tasks (union by semantic key, resolve conflicts)
        val localTasksMap = local.tasks.associateBy { taskSemanticKey(it) }
        val remoteTasksMap = remote.tasks.associateBy { taskSemanticKey(it) }
        val mergedTasks = mutableListOf<SyncTask>()
        for (tk in (localTasksMap.keys + remoteTasksMap.keys)) {
            val lt = localTasksMap[tk]
            val rt = remoteTasksMap[tk]
            when {
                lt != null && rt == null -> mergedTasks.add(lt.copy(syncKey = taskMatchKey(lt)))
                lt == null && rt != null -> mergedTasks.add(rt.copy(syncKey = taskMatchKey(rt)))
                lt != null && rt != null -> {
                    val def = if (rt.completed && !lt.completed) ConflictChoice.KEEP_REMOTE
                    else if (lt.completed && !rt.completed) ConflictChoice.KEEP_LOCAL
                    else if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE
                    else ConflictChoice.KEEP_LOCAL
                    when (resolveChoice("task:$tk", def)) {
                        ConflictChoice.KEEP_LOCAL -> mergedTasks.add(lt.copy(syncKey = taskMatchKey(lt)))
                        ConflictChoice.KEEP_REMOTE -> mergedTasks.add(rt.copy(syncKey = taskMatchKey(rt)))
                        ConflictChoice.MERGE_BOTH -> mergedTasks.add(
                            lt.copy(
                                syncKey = taskMatchKey(lt),
                                completed = lt.completed || rt.completed,
                                remindBeforeNextClass = lt.remindBeforeNextClass || rt.remindBeforeNextClass,
                                customReminderAtMillis = lt.customReminderAtMillis ?: rt.customReminderAtMillis,
                                targetDateEpochDay = lt.targetDateEpochDay ?: rt.targetDateEpochDay
                            )
                        )
                    }
                }
            }
        }

        // Day swaps
        val localSwaps = local.daySwaps.associateBy { it.dateEpochDay }
        val remoteSwaps = remote.daySwaps.associateBy { it.dateEpochDay }
        val mergedSwaps = (localSwaps.keys + remoteSwaps.keys).sorted().mapNotNull { epoch ->
            val ls = localSwaps[epoch]
            val rs = remoteSwaps[epoch]
            when {
                ls != null && rs == null -> ls
                ls == null && rs != null -> rs
                ls != null && rs != null && ls == rs -> ls
                ls != null && rs != null -> {
                    val def = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
                    if (resolveChoice("swap:$epoch", def) == ConflictChoice.KEEP_REMOTE) rs else ls
                }
                else -> null
            }
        }

        // Exceptions
        val localExcs = local.exceptions.associateBy { exceptionMatchKey(it) }
        val remoteExcs = remote.exceptions.associateBy { exceptionMatchKey(it) }
        val mergedExcs = (localExcs.keys + remoteExcs.keys).sorted().mapNotNull { ek ->
            val le = localExcs[ek]
            val re = remoteExcs[ek]
            when {
                le != null && re == null -> le.copy(syncKey = ek)
                le == null && re != null -> re.copy(syncKey = ek)
                le != null && re != null && le == re -> le.copy(syncKey = ek)
                le != null && re != null -> {
                    val def = if (remote.exportedAtMillis >= local.exportedAtMillis) ConflictChoice.KEEP_REMOTE else ConflictChoice.KEEP_LOCAL
                    if (resolveChoice("exc:$ek", def) == ConflictChoice.KEEP_REMOTE) re.copy(syncKey = ek) else le.copy(syncKey = ek)
                }
                else -> null
            }
        }

        return GlintSyncSnapshot(
            formatVersion = 2,
            deviceId = deviceId,
            deviceName = deviceName,
            exportedAtMillis = System.currentTimeMillis(),
            semester = mergedSemester,
            sectionTimes = mergedTimes,
            courses = mergedCourses,
            tasks = mergedTasks.sortedWith(compareBy({ it.completed }, { -it.createdAtMillis })),
            exceptions = mergedExcs,
            daySwaps = mergedSwaps
        )
    }
}

object SyncJsonCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class LegacyCourseDraft(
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
    private data class LegacyUnscheduledDraft(
        val name: String,
        val teacher: String = "",
        val credits: Float = 0f,
        val note: String = ""
    )

    @Serializable
    private data class LegacyBackupV1(
        val formatVersion: Int = 1,
        val semesterName: String = "导入学期",
        val semesterStartEpochDay: Long,
        val totalWeeks: Int = 20,
        val sectionTimes: List<SyncSectionTime> = emptyList(),
        val courses: List<LegacyCourseDraft> = emptyList(),
        val unscheduledCourses: List<LegacyUnscheduledDraft> = emptyList()
    )

    fun encode(snapshot: GlintSyncSnapshot): String = json.encodeToString(snapshot)

    /** Decodes either v2 GlintSyncSnapshot JSON or legacy v1 GlintScheduleBackup JSON. */
    fun decodeAny(raw: String, fallbackDeviceId: String = "imported", fallbackDeviceName: String = "导入文件"): Result<GlintSyncSnapshot> {
        return runCatching {
            val trimmed = raw.trim()
            if (trimmed.contains("\"formatVersion\": 2") || trimmed.contains("\"formatVersion\":2") || trimmed.contains("\"semester\":")) {
                json.decodeFromString<GlintSyncSnapshot>(trimmed)
            } else {
                val legacy = json.decodeFromString<LegacyBackupV1>(trimmed)
                val palette = listOf("#5B8FB9", "#65A88D", "#E09F5A", "#9E7BB5", "#D97B7B", "#52A8A8")
                var idx = 0
                val grouped = legacy.courses.groupBy { it.name.trim() }.mapNotNull { (name, drafts) ->
                    if (name.isBlank()) return@mapNotNull null
                    val first = drafts.first()
                    val teacher = drafts.map { it.teacher.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
                    val location = drafts.map { it.location.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
                    SyncCourse(
                        syncKey = SyncKeyGenerator.courseKey(name, teacher),
                        name = name,
                        teacher = teacher,
                        location = location,
                        colorHex = first.colorHex?.takeIf { it.startsWith("#") } ?: palette[idx++ % palette.size],
                        note = first.note.orEmpty(),
                        sessions = drafts.map { d ->
                            SyncSession(
                                dayOfWeek = d.dayOfWeek.coerceIn(1, 7),
                                startSection = d.startSection.coerceAtLeast(1),
                                endSection = maxOf(d.startSection, d.endSection).coerceAtLeast(1),
                                locationOverride = d.location.trim().takeIf { it.isNotEmpty() && it != location },
                                teacherOverride = d.teacher.trim().takeIf { it.isNotEmpty() && it != teacher },
                                weeksMask = if (d.weeksMask != 0L) d.weeksMask else SyncWeekMask.fromRange(1, 16)
                            )
                        }
                    )
                }
                val unsched = legacy.unscheduledCourses.mapNotNull { u ->
                    val name = u.name.trim()
                    if (name.isBlank()) return@mapNotNull null
                    SyncCourse(
                        syncKey = SyncKeyGenerator.courseKey(name, u.teacher),
                        name = name,
                        teacher = u.teacher.trim(),
                        credits = u.credits,
                        note = u.note.trim(),
                        colorHex = palette[idx++ % palette.size],
                        isUnscheduled = true
                    )
                }
                GlintSyncSnapshot(
                    formatVersion = 2,
                    deviceId = fallbackDeviceId,
                    deviceName = fallbackDeviceName,
                    semester = SyncSemesterConfig(
                        semesterName = legacy.semesterName,
                        startDateEpochDay = legacy.semesterStartEpochDay,
                        totalWeeks = legacy.totalWeeks
                    ),
                    sectionTimes = legacy.sectionTimes.ifEmpty { SyncWeekMask.defaultSectionTimes() },
                    courses = grouped + unsched
                )
            }
        }
    }
}
