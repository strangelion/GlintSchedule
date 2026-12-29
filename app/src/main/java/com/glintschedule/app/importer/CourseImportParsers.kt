package com.glintschedule.app.importer

import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.util.WeekMaskUtils
import com.glintschedule.app.util.WeekMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object CourseImportParsers {

    const val AI_TIMETABLE_PROMPT: String = """请识别这张课表截图/图片（或文档）中的所有课程，并严格只返回一段合法 JSON（不要解释、不要多余文字）。
格式如下：
{
  "courses": [
    {
      "name": "高等数学",
      "teacher": "张老师",
      "location": "教三-204",
      "dayOfWeek": 1,
      "startSection": 1,
      "endSection": 2,
      "weeks": "1-16周"
    }
  ],
  "unscheduled": [
    { "name": "毕业实习", "teacher": "王老师", "credits": 2, "note": "未排具体时间" }
  ],
  "sectionTimes": [
    { "sectionNumber": 1, "startTime": "08:00", "endTime": "08:45" }
  ]
}
要求：
1. dayOfWeek 为 1-7（1=周一，7=周日）。
2. weeks 支持 "1-16周"、"1-15周(单)"、"1-12,14-17周" 或数字数组 [1,3,5]。
3. 如同一门课在不同时间或教室上课，请拆分为多条记录。
4. 若图片中包含作息时间，请一并填入 sectionTimes；未包含则留空数组 []。"""

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    /**
     * Auto-detects PureSchedule JSON backup vs WakeUp 5-line format.
     */
    fun parseScheduleJsonOrWakeUp(raw: String): ImportResult {
        val trimmed = raw.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return ImportResult(emptyList(), warnings = listOf("文件内容为空"))
        }

        // Try PureSchedule backup format first
        if (trimmed.startsWith("{") && trimmed.contains("\"formatVersion\"")) {
            val backup = runCatching { json.decodeFromString<GlintScheduleBackup>(trimmed) }.getOrNull()
            if (backup != null) {
                return ImportResult(
                    courses = backup.courses,
                    unscheduledCourses = backup.unscheduledCourses,
                    sectionTimes = backup.sectionTimes.map {
                        SectionTimeEntity(it.sectionNumber, it.startMinuteOfDay, it.endMinuteOfDay)
                    },
                    semesterStartEpochDay = backup.semesterStartEpochDay,
                    totalWeeks = backup.totalWeeks
                )
            }
        }

        // Try WakeUp 5-line format
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size >= 5) {
            return parseWakeUpFiveLines(lines)
        }

        // Fallback: try raw portal JSON array
        if (trimmed.startsWith("[")) {
            return parsePortalExtractedJson(trimmed)
        }

        return ImportResult(emptyList(), warnings = listOf("无法识别的文件格式，请选择 WakeUp 导出文件或琉课 JSON 备份"))
    }

    /**
     * Parses WakeUp Schedule's standard 5-line JSON export:
     * Line 1: courseLen / metadata (ignored)
     * Line 2: time nodes JSON array [{node, startTime, endTime}]
     * Line 3: table config JSON object {startDate, maxWeek}
     * Line 4: courses metadata JSON array [{id, courseName, color}]
     * Line 5: course details JSON array [{id, day, startNode, step, startWeek, endWeek, type, room, teacher}]
     */
    fun parseWakeUpFiveLines(lines: List<String>): ImportResult {
        val warnings = mutableListOf<String>()
        val sectionTimes = mutableListOf<SectionTimeEntity>()
        var startEpochDay: Long? = null
        var maxWeeks: Int? = null

        // Line 2: section times
        runCatching {
            val arr = json.parseToJsonElement(lines[1]).jsonArray
            for (el in arr) {
                val obj = el.jsonObject
                val node = obj["node"]?.jsonPrimitive?.intOrNull ?: continue
                val startStr = obj["startTime"]?.jsonPrimitive?.contentOrNull ?: continue
                val endStr = obj["endTime"]?.jsonPrimitive?.contentOrNull ?: continue
                sectionTimes.add(
                    SectionTimeEntity(
                        sectionNumber = node,
                        startMinuteOfDay = WeekMaskUtils.parseMinuteOfDay(startStr),
                        endMinuteOfDay = WeekMaskUtils.parseMinuteOfDay(endStr)
                    )
                )
            }
        }.onFailure { warnings.add("WakeUp 作息时间解析跳过") }

        // Line 3: table settings
        runCatching {
            val obj = json.parseToJsonElement(lines[2]).jsonObject
            val startDateStr = obj["startDate"]?.jsonPrimitive?.contentOrNull
            if (!startDateStr.isNullOrBlank()) {
                val normalized = startDateStr.replace("/", "-").substringBefore(" ")
                val parts = normalized.split("-")
                if (parts.size == 3) {
                    val date = LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                    startEpochDay = date.toEpochDay()
                }
            }
            maxWeeks = obj["maxWeek"]?.jsonPrimitive?.intOrNull
        }

        // Line 4: course id -> (name, color)
        val courseMetaMap = mutableMapOf<Int, Pair<String, String?>>()
        runCatching {
            val arr = json.parseToJsonElement(lines[3]).jsonArray
            for (el in arr) {
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
                val name = obj["courseName"]?.jsonPrimitive?.contentOrNull ?: continue
                val rawColor = obj["color"]?.jsonPrimitive?.contentOrNull
                val normalizedColor = rawColor?.let { c ->
                    if (c.startsWith("#") && c.length == 9) "#${c.substring(3)}" else c
                }
                courseMetaMap[id] = name to normalizedColor
            }
        }.onFailure { warnings.add("WakeUp 课程名表解析失败") }

        // Line 5: course sessions
        val drafts = mutableListOf<ImportedCourseDraft>()
        runCatching {
            val arr = json.parseToJsonElement(lines[4]).jsonArray
            for (el in arr) {
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
                val meta = courseMetaMap[id] ?: continue
                val day = obj["day"]?.jsonPrimitive?.intOrNull ?: 1
                val startNode = obj["startNode"]?.jsonPrimitive?.intOrNull ?: 1
                val step = obj["step"]?.jsonPrimitive?.intOrNull ?: 2
                val startWeek = obj["startWeek"]?.jsonPrimitive?.intOrNull ?: 1
                val endWeek = obj["endWeek"]?.jsonPrimitive?.intOrNull ?: 16
                val type = obj["type"]?.jsonPrimitive?.intOrNull ?: 0 // 0=all, 1=odd, 2=even
                val room = obj["room"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val teacher = obj["teacher"]?.jsonPrimitive?.contentOrNull.orEmpty()

                val mode = when (type) {
                    1 -> WeekMode.ODD
                    2 -> WeekMode.EVEN
                    else -> WeekMode.ALL
                }
                drafts.add(
                    ImportedCourseDraft(
                        name = meta.first.trim(),
                        teacher = teacher.trim(),
                        location = room.trim(),
                        dayOfWeek = day.coerceIn(1, 7),
                        startSection = startNode.coerceAtLeast(1),
                        endSection = (startNode + step - 1).coerceAtLeast(startNode),
                        weeksMask = WeekMaskUtils.fromRange(startWeek, endWeek, mode),
                        colorHex = meta.second
                    )
                )
            }
        }.onFailure { warnings.add("WakeUp 课程节次明细解析失败：${it.message}") }

        return ImportResult(
            courses = drafts,
            sectionTimes = sectionTimes.takeIf { it.isNotEmpty() },
            semesterStartEpochDay = startEpochDay,
            totalWeeks = maxWeeks,
            warnings = warnings
        )
    }

    /**
     * Parses a standard iCalendar (.ics) file into ImportedCourseDraft entries mapped against section times.
     */
    fun parseIcs(
        rawIcs: String,
        semesterStartEpochDay: Long,
        sectionTimes: List<SectionTimeEntity>,
        totalWeeks: Int = 20
    ): ImportResult {
        val unfolded = rawIcs
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")

        val blocks = unfolded.split("BEGIN:VEVENT").drop(1)
        val drafts = mutableListOf<ImportedCourseDraft>()
        val semesterMonday = LocalDate.ofEpochDay(semesterStartEpochDay)

        for (block in blocks) {
            val body = block.substringBefore("END:VEVENT")
            var summary = ""
            var location = ""
            var description = ""
            var dtStartRaw = ""
            var dtEndRaw = ""
            var rrule = ""

            for (line in body.lines()) {
                val trimmed = line.trim()
                val idx = trimmed.indexOf(':')
                if (idx <= 0) continue
                val key = trimmed.substring(0, idx).substringBefore(';').uppercase()
                val value = trimmed.substring(idx + 1).replace("\\n", " ").replace("\\,", ",").trim()
                when (key) {
                    "SUMMARY" -> summary = value
                    "LOCATION" -> location = value
                    "DESCRIPTION" -> description = value
                    "DTSTART" -> dtStartRaw = value
                    "DTEND" -> dtEndRaw = value
                    "RRULE" -> rrule = value
                }
            }

            if (summary.isBlank() || dtStartRaw.isBlank()) continue
            val startDateTime = parseIcsDateTime(dtStartRaw) ?: continue
            val endDateTime = parseIcsDateTime(dtEndRaw) ?: startDateTime.plusMinutes(90)

            val startMinute = startDateTime.hour * 60 + startDateTime.minute
            val endMinute = endDateTime.hour * 60 + endDateTime.minute
            val startSection = nearestSection(sectionTimes, startMinute, matchStart = true)
            val endSection = nearestSection(sectionTimes, endMinute, matchStart = false).coerceAtLeast(startSection)

            val firstWeek = (Math.floorDiv(ChronoUnit.DAYS.between(semesterMonday, startDateTime.toLocalDate()), 7L).toInt() + 1)
                .coerceIn(1, totalWeeks)

            val weeksMask = if (rrule.isNotBlank()) {
                val params = rrule.split(";").mapNotNull {
                    val p = it.split("=")
                    if (p.size == 2) p[0].uppercase() to p[1] else null
                }.toMap()
                val interval = params["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val count = params["COUNT"]?.toIntOrNull()
                val untilDate = params["UNTIL"]?.let { parseIcsDateTime(it)?.toLocalDate() }
                val weeks = mutableListOf<Int>()
                var w = firstWeek
                var emitted = 0
                while (w <= totalWeeks) {
                    val curDate = semesterMonday.plusDays((w - 1).toLong() * 7L + (startDateTime.dayOfWeek.value - 1).toLong())
                    if (untilDate != null && curDate.isAfter(untilDate)) break
                    if (count != null && emitted >= count) break
                    weeks.add(w)
                    emitted++
                    w += interval
                }
                WeekMaskUtils.fromWeeks(weeks)
            } else {
                WeekMaskUtils.fromWeeks(listOf(firstWeek))
            }

            val teacher = Regex("教师[:：]\\s*([^\\s,，;；]+)").find(description)?.groupValues?.getOrNull(1).orEmpty()
            drafts.add(
                ImportedCourseDraft(
                    name = summary,
                    teacher = teacher,
                    location = location,
                    dayOfWeek = startDateTime.dayOfWeek.value,
                    startSection = startSection,
                    endSection = endSection,
                    weeksMask = weeksMask
                )
            )
        }

        return ImportResult(courses = drafts)
    }

    /**
     * Normalizes JSON returned from PortalParsersJs OR XiaoAi AISchedule scripts.
     * Supports:
     * 1) Object payload: { courses: [...], unscheduled: [...], sectionTimes: [...] }
     * 2) PureSchedule array: [{ name, teacher, location, dayOfWeek, startSection, endSection, weeks/weekList }]
     * 3) XiaoAi AISchedule array: [{ name, position, teacher, day, sections: [1,2], weeks: [1,2,3] }]
     * Items without valid day/sections are routed to unscheduledCourses instead of dropped.
     */
    fun parsePortalExtractedJson(rawJson: String): ImportResult {
        val cleaned = extractJsonPayload(rawJson)
        val warnings = mutableListOf<String>()
        val drafts = mutableListOf<ImportedCourseDraft>()
        val unscheduled = mutableListOf<UnscheduledCourseDraft>()
        var parsedSectionTimes: List<SectionTimeEntity>? = null
        var parsedCurrentWeek: Int? = null
        var parsedSemesterName: String? = null
        var parsedStartEpochDay: Long? = null

        runCatching {
            val root = json.parseToJsonElement(cleaned)
            val courseArray: JsonArray = when (root) {
                is JsonArray -> root
                is JsonObject -> {
                    parsedCurrentWeek = root["currentWeek"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1..30 }
                    if (parsedCurrentWeek != null) {
                        parsedStartEpochDay = WeekMaskUtils.currentMondayEpochDay() - (parsedCurrentWeek!! - 1) * 7L
                    }
                    parsedSemesterName = root["semesterName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

                    (root["unscheduled"] as? JsonArray)?.forEach { el ->
                        if (el is JsonObject) {
                            val n = el["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            if (isValidCourseName(n)) {
                                unscheduled.add(
                                    UnscheduledCourseDraft(
                                        name = n,
                                        teacher = el["teacher"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                                        credits = el["credits"]?.jsonPrimitive?.contentOrNull?.toFloatOrNull() ?: 0f,
                                        note = el["note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                                    )
                                )
                            }
                        }
                    }
                    val timesArr = root["sectionTimes"] as? JsonArray
                    if (timesArr != null && timesArr.isNotEmpty()) {
                        val list = mutableListOf<SectionTimeEntity>()
                        for (el in timesArr) {
                            if (el !is JsonObject) continue
                            val num = (el["sectionNumber"] ?: el["section"])?.jsonPrimitive?.intOrNull ?: continue
                            val startRaw = el["startTime"]?.jsonPrimitive?.contentOrNull
                            val endRaw = el["endTime"]?.jsonPrimitive?.contentOrNull
                            val startMin = el["startMinuteOfDay"]?.jsonPrimitive?.intOrNull
                                ?: startRaw?.let { WeekMaskUtils.parseMinuteOfDay(it) } ?: continue
                            val endMin = el["endMinuteOfDay"]?.jsonPrimitive?.intOrNull
                                ?: endRaw?.let { WeekMaskUtils.parseMinuteOfDay(it) } ?: (startMin + 45)
                            list.add(SectionTimeEntity(num, startMin, endMin))
                        }
                        if (list.isNotEmpty()) parsedSectionTimes = list.sortedBy { it.sectionNumber }
                    }
                    (root["courses"] as? JsonArray) ?: (root["courseInfos"] as? JsonArray) ?: JsonArray(emptyList())
                }
                else -> JsonArray(emptyList())
            }

            for (el in courseArray) {
                if (el !is JsonObject) continue
                val name = el["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (!isValidCourseName(name)) continue
                val teacher = el["teacher"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val location = (el["location"] ?: el["position"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

                val day = (el["dayOfWeek"] ?: el["day"])?.jsonPrimitive?.intOrNull
                val sectionsArr = (el["sections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
                val startSec = el["startSection"]?.jsonPrimitive?.intOrNull ?: sectionsArr.minOrNull()
                val endSec = el["endSection"]?.jsonPrimitive?.intOrNull ?: sectionsArr.maxOrNull() ?: startSec

                // Route items without valid schedule slots into unscheduledCourses
                if (day == null || day !in 1..7 || startSec == null || startSec < 1) {
                    unscheduled.add(
                        UnscheduledCourseDraft(
                            name = name,
                            teacher = teacher,
                            note = listOfNotNull(
                                location.takeIf { it.isNotBlank() },
                                el["note"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                        )
                    )
                    continue
                }

                val weeksElement = el["weeks"]
                val weekList = (el["weekList"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }
                    ?: (weeksElement as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }
                    ?: emptyList()
                val weeksStr = (weeksElement as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()

                val mask = when {
                    weekList.isNotEmpty() -> WeekMaskUtils.fromWeeks(weekList)
                    weeksStr.isNotBlank() -> WeekMaskUtils.parseWeeksString(weeksStr)
                    else -> WeekMaskUtils.fromRange(1, 16)
                }

                drafts.add(
                    ImportedCourseDraft(
                        name = name,
                        teacher = teacher,
                        location = location,
                        dayOfWeek = day,
                        startSection = startSec,
                        endSection = maxOf(startSec, endSec ?: startSec),
                        weeksMask = if (mask != 0L) mask else WeekMaskUtils.fromRange(1, 16)
                    )
                )
            }
        }.onFailure {
            warnings.add("解析提取结果失败：${it.message}")
        }
        return ImportResult(
            courses = drafts,
            unscheduledCourses = unscheduled,
            sectionTimes = parsedSectionTimes,
            semesterStartEpochDay = parsedStartEpochDay,
            currentWeek = parsedCurrentWeek,
            semesterName = parsedSemesterName,
            warnings = warnings
        )
    }

    fun exportGlintScheduleJson(
        config: SemesterConfigEntity,
        sectionTimes: List<SectionTimeEntity>,
        coursesWithSessions: List<CourseWithSessions>
    ): String {
        val scheduled = coursesWithSessions.filter { !it.course.isUnscheduled }
        val unscheduled = coursesWithSessions.filter { it.course.isUnscheduled }.map {
            UnscheduledCourseDraft(
                name = it.course.name,
                teacher = it.course.teacher,
                credits = it.course.credits,
                note = it.course.note
            )
        }
        val drafts = scheduled.flatMap { cws ->
            cws.sessions.map { s ->
                ImportedCourseDraft(
                    name = cws.course.name,
                    teacher = s.teacherOverride?.takeIf { it.isNotBlank() } ?: cws.course.teacher,
                    location = s.locationOverride?.takeIf { it.isNotBlank() } ?: cws.course.location,
                    dayOfWeek = s.dayOfWeek,
                    startSection = s.startSection,
                    endSection = s.endSection,
                    weeksMask = s.weeksMask,
                    colorHex = cws.course.colorHex,
                    note = cws.course.note
                )
            }
        }
        val backup = GlintScheduleBackup(
            semesterName = config.semesterName,
            semesterStartEpochDay = config.startDateEpochDay,
            totalWeeks = config.totalWeeks,
            sectionTimes = sectionTimes.map {
                SerializableSectionTime(it.sectionNumber, it.startMinuteOfDay, it.endMinuteOfDay)
            },
            courses = drafts,
            unscheduledCourses = unscheduled
        )
        return json.encodeToString(backup)
    }

    fun exportIcs(
        config: SemesterConfigEntity,
        sectionTimes: List<SectionTimeEntity>,
        coursesWithSessions: List<CourseWithSessions>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//GlintSchedule//CN")
        sb.appendLine("CALSCALE:GREGORIAN")

        val timeMap = sectionTimes.associateBy { it.sectionNumber }
        val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

        for (cws in coursesWithSessions) {
            for (session in cws.sessions) {
                val startSlot = timeMap[session.startSection] ?: continue
                val endSlot = timeMap[session.endSection] ?: startSlot
                val weeks = WeekMaskUtils.toWeekList(session.weeksMask, config.totalWeeks)
                val location = session.locationOverride?.takeIf { it.isNotBlank() } ?: cws.course.location
                val teacher = session.teacherOverride?.takeIf { it.isNotBlank() } ?: cws.course.teacher
                for (w in weeks) {
                    val date = WeekMaskUtils.dateForWeekAndDay(config.startDateEpochDay, w, session.dayOfWeek)
                    val dtStart = LocalDateTime.of(date, LocalTime.of(startSlot.startMinuteOfDay / 60, startSlot.startMinuteOfDay % 60))
                    val dtEnd = LocalDateTime.of(date, LocalTime.of(endSlot.endMinuteOfDay / 60, endSlot.endMinuteOfDay % 60))
                    sb.appendLine("BEGIN:VEVENT")
                    sb.appendLine("UID:${cws.course.id}-${session.id}-w$w@glintschedule")
                    sb.appendLine("SUMMARY:${escapeIcs(cws.course.name)}")
                    if (location.isNotBlank()) sb.appendLine("LOCATION:${escapeIcs(location)}")
                    if (teacher.isNotBlank()) sb.appendLine("DESCRIPTION:${escapeIcs("教师:$teacher 第${w}周")}")
                    sb.appendLine("DTSTART:${dtStart.format(fmt)}")
                    sb.appendLine("DTEND:${dtEnd.format(fmt)}")
                    sb.appendLine("END:VEVENT")
                }
            }
        }
        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun extractJsonPayload(raw: String): String {
        var s = raw.trim().removePrefix("\uFEFF")
        if (s.startsWith("\"") && s.endsWith("\"")) {
            s = runCatching { json.decodeFromString<String>(s) }.getOrDefault(s).trim()
        }
        // Strip markdown code fences (```json ... ```)
        val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
        val fenced = fenceRegex.find(s)?.groupValues?.getOrNull(1)?.trim()
        if (!fenced.isNullOrBlank()) return fenced

        val objStart = s.indexOf('{')
        val objEnd = s.lastIndexOf('}')
        val arrStart = s.indexOf('[')
        val arrEnd = s.lastIndexOf(']')
        return when {
            objStart != -1 && objEnd > objStart && (arrStart == -1 || objStart < arrStart) ->
                s.substring(objStart, objEnd + 1)
            arrStart != -1 && arrEnd > arrStart ->
                s.substring(arrStart, arrEnd + 1)
            else -> s
        }
    }

    private fun isValidCourseName(raw: String): Boolean {
        val name = raw.trim()
        if (name.length < 2) return false
        if (Regex("^(?:第?\\s*\\d{1,2}\\s*节(?:\\s*[\\(（].*[\\)）])?|上午|下午|晚上|晚间|节次|时间|星期[一二三四五六日天]|周[一二三四五六日天])$").matches(name)) return false
        if (Regex("^(?:第\\s*)?\\d+(?:\\s*[-,~，至–—]\\s*\\d+)*\\s*周(?:\\s*[\\(（]?[单双]周?[\\)）]?)?$").matches(name)) return false
        if (Regex("^(?:第\\s*)?\\d{1,2}\\s*[-~至–—]\\s*\\d{1,2}\\s*节$").matches(name)) return false
        if (Regex("^[^\\s]{1,8}\\*+$").matches(name)) return false
        return true
    }

    private fun escapeIcs(text: String): String =
        text.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    private fun parseIcsDateTime(raw: String): LocalDateTime? {
        val clean = raw.trim().removeSuffix("Z")
        return runCatching {
            when {
                clean.length >= 15 && clean.contains('T') ->
                    LocalDateTime.parse(clean.substring(0, 15), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                clean.length == 8 ->
                    LocalDate.parse(clean, DateTimeFormatter.BASIC_ISO_DATE).atTime(8, 0)
                else -> null
            }
        }.getOrNull()
    }

    private fun nearestSection(
        times: List<SectionTimeEntity>,
        minuteOfDay: Int,
        matchStart: Boolean
    ): Int {
        if (times.isEmpty()) return 1
        return times.minByOrNull {
            val target = if (matchStart) it.startMinuteOfDay else it.endMinuteOfDay
            kotlin.math.abs(target - minuteOfDay)
        }?.sectionNumber ?: 1
    }
}
