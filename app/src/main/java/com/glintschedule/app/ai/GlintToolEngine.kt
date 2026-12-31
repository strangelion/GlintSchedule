package com.glintschedule.app.ai

import android.content.Context
import com.glintschedule.app.control.DeviceControlBridge
import com.glintschedule.app.control.DeviceScreenshotReader
import com.glintschedule.app.control.GlintAccessibilityRuntime
import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.DaySwapMode
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.data.prefs.AppThemeMode
import com.glintschedule.app.data.prefs.IslandMode
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.MotionPreset
import com.glintschedule.app.data.prefs.SystemUiStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WindowEffectMode
import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.data.repository.ScheduleRepository
import com.glintschedule.app.engine.AutomationExecutor
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.model.AppLaunchMode
import com.glintschedule.app.model.AudioAction
import com.glintschedule.app.model.FreezerBackend
import com.glintschedule.app.model.HailPostAction
import com.glintschedule.app.model.HailPreAction
import com.glintschedule.app.model.NetworkAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.model.TriggerTiming
import com.glintschedule.app.ui.theme.CourseCardStyle
import com.glintschedule.app.ui.theme.OverlapDisplayMode
import com.glintschedule.app.ui.theme.ThemeCssCodec
import com.glintschedule.app.util.TaskPhotoStore
import com.glintschedule.app.util.WeekMaskUtils
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class ToolCaller {
    IN_APP_AI,
    LAN_MCP
}

data class GlintToolSpec(
    val name: String,
    val description: String,
    val isWrite: Boolean,
    val isDestructive: Boolean,
    val parametersSchema: JsonObject
)

data class ToolExecResult(
    val ok: Boolean,
    val summary: String,
    val dataJson: JsonElement,
    val attachedImage: EncodedImageAttachment? = null,
    val updatedScratchpad: String? = null
)

/**
 * Pure helper utilities for tool schema definitions and input sanitization.
 * Unit-tested independently of Android Context/Room.
 */
object GlintToolSchemas {
    val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    const val MAX_HOLIDAY_DAYS = 60L
    const val MAX_REMOTE_DELETE_COURSES = 3
    const val MAX_SESSIONS_PER_COURSE = 20
    const val MAX_SECTIONS = 20

    fun sanitizeText(raw: String?, maxLen: Int = 120): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(minOf(raw.length, maxLen))
        for (ch in raw) {
            if (sb.length >= maxLen) break
            if (ch >= ' ' && ch != '\u007F') sb.append(ch)
        }
        return sb.toString().trim()
    }

    fun parseLocalDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(raw.trim()) }.getOrNull()
    }

    fun parseTimeMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val parts = raw.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toInt()
            val m = parts[1].toInt()
            if (h !in 0..23 || m !in 0..59) return null
            h * 60 + m
        }.getOrNull()
    }

    fun formatMinutes(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        return String.format("%02d:%02d", clamped / 60, clamped % 60)
    }

    fun normalizeColorHex(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return ThemeCssCodec.normalizeHex(raw)
    }

    fun strProp(desc: String) = buildJsonObject {
        put("type", "string")
        put("description", desc)
    }

    fun enumStrProp(values: List<String>, desc: String) = buildJsonObject {
        put("type", "string")
        put("enum", buildJsonArray { values.forEach { add(JsonPrimitive(it)) } })
        put("description", desc)
    }

    fun intProp(desc: String, min: Int? = null, max: Int? = null) = buildJsonObject {
        put("type", "integer")
        put("description", desc)
        if (min != null) put("minimum", min)
        if (max != null) put("maximum", max)
    }

    fun numProp(desc: String) = buildJsonObject {
        put("type", "number")
        put("description", desc)
    }

    fun boolProp(desc: String) = buildJsonObject {
        put("type", "boolean")
        put("description", desc)
    }

    fun objectSchema(
        properties: Map<String, JsonObject>,
        required: List<String> = emptyList()
    ): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            properties.forEach { (k, v) -> put(k, v) }
        })
        if (required.isNotEmpty()) {
            put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
        }
        put("additionalProperties", false)
    }

    val allSpecs: List<GlintToolSpec> = listOf(
        // ---- Read Tools (6) ----
        GlintToolSpec(
            name = "get_schedule_overview",
            description = "获取当前学期概览（学期名、开学日期、当前周次、总周数、课程数量、作息节次、未完成待办数、未来14天放假/调休/异动）。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(emptyMap())
        ),
        GlintToolSpec(
            name = "list_courses",
            description = "列出已录入的课程及其排课节次、周次、教室、教师与自动化覆盖状态，可按关键词搜索。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(
                mapOf("query" to strProp("可选，按课程名/教师/地点筛选"))
            )
        ),
        GlintToolSpec(
            name = "get_classes_for_date",
            description = "查询指定日期的实际课程安排（已综合放假、调休补课、停课、调课、加课与精准时间考试）。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(
                mapOf("date" to strProp("日期 YYYY-MM-DD，默认今天"))
            )
        ),
        GlintToolSpec(
            name = "list_tasks",
            description = "查看待办/作业/课前准备清单（含是否有板书照片、下节课前提醒与定时提醒）。本机应用内 AI 可传 attachPhotoTaskId 直接读取对应照片进行识图分析。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(
                mapOf(
                    "includeCompleted" to boolProp("是否包含已完成待办，默认 false"),
                    "attachPhotoTaskId" to intProp("可选（仅限本机 AI）：读取指定待办关联的板书/作业照片并附带到当前视觉上下文")
                )
            )
        ),
        GlintToolSpec(
            name = "list_exceptions_and_holidays",
            description = "列出所有临时异动（停课/调课/加课/考试）和放假/调休补课记录。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(emptyMap())
        ),
        GlintToolSpec(
            name = "get_app_settings",
            description = "读取当前琉课外观、液态玻璃、动效、小组件、灵动岛及全局默认自动化配置（不含任何 API Key 或令牌）。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(emptyMap())
        ),

        // ---- Write Tools (12) ----
        GlintToolSpec(
            name = "upsert_course",
            description = "新增或更新一门课程及其上课时间段（sessions）。若传入 courseId 则更新对应课程并替换其 sessions；否则新建课程。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "courseId" to intProp("可选，已有课程 ID；不传表示新建"),
                    "name" to strProp("课程名称（必填）"),
                    "teacher" to strProp("授课教师"),
                    "location" to strProp("默认教室/地点"),
                    "colorHex" to strProp("可选颜色，格式 #RRGGBB"),
                    "credits" to numProp("可选学分"),
                    "note" to strProp("备注"),
                    "isUnscheduled" to boolProp("是否为未排时间课程（如慕课/实践/待排）"),
                    "sessions" to buildJsonObject {
                        put("type", "array")
                        put("description", "上课时间列表（最多 20 条）")
                        put("items", objectSchema(
                            properties = mapOf(
                                "dayOfWeek" to intProp("星期几，1=周一 .. 7=周日", 1, 7),
                                "startSection" to intProp("开始节次，如 1", 1, 20),
                                "endSection" to intProp("结束节次，如 2", 1, 20),
                                "startWeek" to intProp("起始周，如 1", 1, 30),
                                "endWeek" to intProp("结束周，如 16", 1, 30),
                                "weekType" to enumStrProp(listOf("ALL", "ODD", "EVEN"), "周次类型：ALL/ODD/EVEN"),
                                "weeks" to buildJsonObject {
                                    put("type", "array")
                                    put("description", "可选精确周次列表，如 [1,3,5,7]；若提供则优先于 startWeek/endWeek")
                                    put("items", buildJsonObject { put("type", "integer") })
                                },
                                "locationOverride" to strProp("可选单段地点覆盖"),
                                "teacherOverride" to strProp("可选单段教师覆盖")
                            ),
                            required = listOf("dayOfWeek", "startSection", "endSection")
                        ))
                    }
                ),
                required = listOf("name")
            )
        ),
        GlintToolSpec(
            name = "delete_courses",
            description = "按 courseId 删除指定课程（不可恢复）。局域网 MCP 模式需单独开启允许远程删除，且单次最多 3 门。",
            isWrite = true,
            isDestructive = true,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "courseIds" to buildJsonObject {
                        put("type", "array")
                        put("description", "要删除的课程 ID 列表")
                        put("items", buildJsonObject { put("type", "integer") })
                    }
                ),
                required = listOf("courseIds")
            )
        ),
        GlintToolSpec(
            name = "add_holiday_range",
            description = "设置放假日期段（支持单日或连续多日，最多 60 天），放假期间停课且不触发闹钟。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "startDate" to strProp("开始日期 YYYY-MM-DD"),
                    "endDate" to strProp("结束日期 YYYY-MM-DD（单日可与 startDate 相同）"),
                    "label" to strProp("假期名称，如 国庆节放假 / 运动会")
                ),
                required = listOf("startDate", "endDate")
            )
        ),
        GlintToolSpec(
            name = "add_day_swap",
            description = "设置调休补课日，使指定日期按某星期几的课表上课（如周日补周三的课）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "date" to strProp("补课日期 YYYY-MM-DD"),
                    "sourceDayOfWeek" to intProp("按哪天课表上，1=周一 .. 7=周日", 1, 7),
                    "sourceWeekOverride" to intProp("可选，按第几周的单双周规则取课", 1, 30),
                    "label" to strProp("备注名称，如 国庆调休补周三")
                ),
                required = listOf("date", "sourceDayOfWeek")
            )
        ),
        GlintToolSpec(
            name = "add_exam_or_extra",
            description = "添加考试（EXAM）或临时加课（EXTRA），支持按精准钟点时间（HH:mm）或按节次录入。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "type" to enumStrProp(listOf("EXAM", "EXTRA"), "类型：EXAM 考试 或 EXTRA 加课"),
                    "date" to strProp("日期 YYYY-MM-DD"),
                    "title" to strProp("标题，如 高等数学期末考试"),
                    "courseId" to intProp("可选关联课程 ID"),
                    "startTime" to strProp("可选精准开始时间 HH:mm（推荐考试使用）"),
                    "endTime" to strProp("可选精准结束时间 HH:mm"),
                    "startSection" to intProp("可选开始节次（未填精准时间时使用）", 1, 20),
                    "endSection" to intProp("可选结束节次", 1, 20),
                    "location" to strProp("考场或教室"),
                    "note" to strProp("备注，如 座位号/携带物品")
                ),
                required = listOf("type", "date", "title")
            )
        ),
        GlintToolSpec(
            name = "cancel_or_move_session",
            description = "对某天某门课执行临时停课（CANCELLED）或调课（MOVED 到新日期与时间/地点）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "action" to enumStrProp(listOf("CANCELLED", "MOVED"), "CANCELLED 停课 或 MOVED 调课"),
                    "originalDate" to strProp("原定上课日期 YYYY-MM-DD"),
                    "courseId" to intProp("可选课程 ID（不传则按 courseName 匹配）"),
                    "courseName" to strProp("可选课程名（用于匹配课程）"),
                    "sessionId" to intProp("可选具体排课段 sessionId"),
                    "targetDate" to strProp("调课后的新日期 YYYY-MM-DD（MOVED 必填）"),
                    "targetStartSection" to intProp("可选调课后开始节次", 1, 20),
                    "targetEndSection" to intProp("可选调课后结束节次", 1, 20),
                    "targetStartTime" to strProp("可选调课后精准开始时间 HH:mm"),
                    "targetEndTime" to strProp("可选调课后精准结束时间 HH:mm"),
                    "location" to strProp("可选新教室"),
                    "note" to strProp("备注")
                ),
                required = listOf("action", "originalDate")
            )
        ),
        GlintToolSpec(
            name = "delete_exception_or_swap",
            description = "删除一条临时异动记录（exceptionId）或移除某日期/日期段的放假调休记录。",
            isWrite = true,
            isDestructive = true,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "exceptionId" to intProp("要删除的异动记录 ID"),
                    "startDate" to strProp("要清除放假/调休的开始日期 YYYY-MM-DD"),
                    "endDate" to strProp("要清除放假/调休的结束日期 YYYY-MM-DD（可选，默认等于 startDate）")
                )
            )
        ),
        GlintToolSpec(
            name = "manage_task",
            description = "管理待办与课前准备/课后作业清单（新建、完成、取消完成、删除）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "action" to enumStrProp(listOf("create", "complete", "uncomplete", "delete"), "操作类型"),
                    "taskId" to intProp("complete/uncomplete/delete 必填的任务 ID"),
                    "title" to strProp("create 必填的任务标题"),
                    "courseId" to intProp("可选关联课程 ID"),
                    "triggerPhase" to enumStrProp(
                        TaskTriggerPhase.entries.map { it.name },
                        "提醒阶段：PRE_CLASS / POST_CLASS / GENERAL"
                    ),
                    "isRecurring" to boolProp("是否每次课重复提醒"),
                    "targetDate" to strProp("可选目标日期 YYYY-MM-DD"),
                    "remindBeforeNextClass" to boolProp("是否在下次该课前自动提醒"),
                    "customReminderAt" to strProp("可选定时提醒时间 YYYY-MM-DD HH:mm；传空字符串清除")
                ),
                required = listOf("action")
            )
        ),
        GlintToolSpec(
            name = "update_semester_config",
            description = "修改学期基本配置（学期名、开学日、总周数、是否显示周末、常驻通知/灵动岛开关、默认课前提前分钟与课后延迟分钟）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "semesterName" to strProp("学期名称"),
                    "startDate" to strProp("第 1 周周一日期 YYYY-MM-DD"),
                    "totalWeeks" to intProp("总周数", 1, 30),
                    "showWeekends" to boolProp("是否显示周末"),
                    "showOngoingNotification" to boolProp("是否启用常驻上课状态通知/灵动岛"),
                    "defaultPreClassLeadMinutes" to intProp("默认课前提前提醒分钟数", 0, 120),
                    "defaultPostClassDelayMinutes" to intProp("默认课后延迟提醒分钟数", 0, 60)
                )
            )
        ),
        GlintToolSpec(
            name = "update_section_times",
            description = "整体更新每日节次作息时间表（如冬季/夏季作息调整）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "sections" to buildJsonObject {
                        put("type", "array")
                        put("description", "节次时间列表（1..20）")
                        put("items", objectSchema(
                            properties = mapOf(
                                "sectionNumber" to intProp("节次编号", 1, 20),
                                "startTime" to strProp("开始时间 HH:mm"),
                                "endTime" to strProp("结束时间 HH:mm")
                            ),
                            required = listOf("sectionNumber", "startTime", "endTime")
                        ))
                    }
                ),
                required = listOf("sections")
            )
        ),
        GlintToolSpec(
            name = "update_automation_config",
            description = "配置全局默认或单门课程的课前/课后自动化规则（提醒/强闹钟、静音/震动/勿扰、亮度、网络面板、关联应用、雹解冻/冻结、自定义广播）。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "courseId" to intProp("可选，传则修改单门课程专属规则，不传则修改全局默认规则"),
                    "overrideAutomation" to boolProp("单课程时是否启用独立规则覆盖全局"),
                    "preClassLeadMinutes" to intProp("课前提前分钟数", 0, 120),
                    "postClassDelayMinutes" to intProp("课后延迟分钟数", 0, 60),
                    "pre" to objectSchema(
                        properties = mapOf(
                            "enableReminder" to boolProp("开启课前提醒"),
                            "strongAlarmMode" to boolProp("强闹钟提醒"),
                            "audioAction" to enumStrProp(AudioAction.entries.map { it.name }, "音频动作"),
                            "audioTriggerTiming" to enumStrProp(TriggerTiming.entries.map { it.name }, "执行时机"),
                            "adjustBrightness" to boolProp("自动调整亮度"),
                            "targetBrightnessPercent" to intProp("目标亮度 1..100", 1, 100),
                            "networkAction" to enumStrProp(NetworkAction.entries.map { it.name }, "网络快捷操作"),
                            "targetAppPackage" to strProp("课前目标应用包名（传空字符串清空）"),
                            "targetAppLabel" to strProp("课前目标应用名"),
                            "appLaunchMode" to enumStrProp(AppLaunchMode.entries.map { it.name }, "启动方式"),
                            "freezerBackend" to enumStrProp(FreezerBackend.entries.map { it.name }, "冻结工具引擎（默认 AUTO 自动匹配雹/小黑屋/冰箱/空调狗/炼妖壶/灭霸/黑阈）"),
                            "hailAction" to enumStrProp(HailPreAction.entries.map { it.name }, "冻结工具课前动作"),
                            "hailTargetPackage" to strProp("雹目标应用包名"),
                            "hailTargetLabel" to strProp("雹目标应用名"),
                            "hailTagName" to strProp("雹标签名"),
                            "showChecklist" to boolProp("展示课前清单"),
                            "enableBroadcastIntent" to boolProp("发送自定义广播"),
                            "customBroadcastAction" to strProp("自定义广播 Action")
                        )
                    ),
                    "post" to objectSchema(
                        properties = mapOf(
                            "enablePostReminder" to boolProp("开启课后提醒"),
                            "enableQuickHomeworkReply" to boolProp("支持通知栏快速记录作业"),
                            "restoreAudio" to boolProp("课后恢复音量/勿扰"),
                            "restoreBrightness" to boolProp("课后恢复亮度"),
                            "keepStateDuringBackToBack" to boolProp("连堂课时保持静音/亮度"),
                            "targetAppPackage" to strProp("课后目标应用包名（传空字符串清空）"),
                            "targetAppLabel" to strProp("课后目标应用名"),
                            "freezerBackend" to enumStrProp(FreezerBackend.entries.map { it.name }, "冻结工具引擎（默认 AUTO 自动匹配）"),
                            "hailAction" to enumStrProp(HailPostAction.entries.map { it.name }, "冻结工具课后动作"),
                            "hailTargetPackage" to strProp("雹目标应用包名"),
                            "hailTargetLabel" to strProp("雹目标应用名"),
                            "hailTagName" to strProp("雹标签名"),
                            "showChecklist" to boolProp("展示课后清单"),
                            "enableBroadcastIntent" to boolProp("发送自定义广播"),
                            "customBroadcastAction" to strProp("自定义广播 Action")
                        )
                    )
                )
            )
        ),
        GlintToolSpec(
            name = "update_app_settings",
            description = "修改琉课应用外观、系统风格、窗口光学效果、液态玻璃风格、动效、预判式返回、课表卡片、小组件与灵动岛模式。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "themeMode" to enumStrProp(AppThemeMode.entries.map { it.name }, "界面明暗主题"),
                    "systemStyle" to enumStrProp(SystemUiStyle.entries.map { it.name }, "系统视觉风格"),
                    "windowEffect" to enumStrProp(WindowEffectMode.entries.map { it.name }, "窗口效果"),
                    "liquidGlassStyle" to enumStrProp(LiquidGlassStyle.entries.map { it.name }, "液态玻璃风格"),
                    "motionPreset" to enumStrProp(MotionPreset.entries.map { it.name }, "动画预设"),
                    "predictiveBack" to boolProp("预判式返回开关"),
                    "autoHideDock" to boolProp("底栏滚动自动隐藏"),
                    "accentHex" to strProp("强调色 #RRGGBB 或 reset 恢复默认"),
                    "customCanvasHex" to strProp("背景色 #RRGGBB 或 reset 恢复默认"),
                    "cardStyle" to enumStrProp(CourseCardStyle.entries.map { it.key }, "课程卡片风格"),
                    "overlapMode" to enumStrProp(OverlapDisplayMode.entries.map { it.key }, "冲突课程展示方式"),
                    "cardOpacity" to numProp("卡片不透明度 0.25..1.0"),
                    "cardCornerRadiusDp" to intProp("卡片圆角 dp", 6, 18),
                    "cardGapDp" to intProp("卡片间距 dp", 1, 5),
                    "rowHeightDp" to intProp("每节高度 dp", 48, 88),
                    "fontScale" to numProp("卡片字体缩放 0.85..1.25"),
                    "showGridLines" to boolProp("显示网格线"),
                    "showCardStripe" to boolProp("显示课程左侧竖条"),
                    "showTeacher" to boolProp("卡片显示教师"),
                    "showLocation" to boolProp("卡片显示地点"),
                    "showNonCurrentWeek" to boolProp("显示非本周课程"),
                    "showSaturday" to boolProp("显示周六"),
                    "showSunday" to boolProp("显示周日"),
                    "autoHideEmptyWeekend" to boolProp("周末无课时自动隐藏"),
                    "wallpaperDimAlpha" to numProp("壁纸压暗透明度 0.05..0.75"),
                    "widgetHideFinished" to boolProp("小组件隐藏已结束课程"),
                    "widgetAutoTomorrow" to boolProp("小组件今日结束自动显示明日课程"),
                    "islandMode" to enumStrProp(IslandMode.entries.map { it.name }, "灵动岛适配模式"),
                    "themeCss" to strProp("直接导入整段类 CSS 样式表（:root { --accent: #...; --card-style: soft; --palette: #..., #...; }），解析后立即生效"),
                    "paletteHexes" to buildJsonObject {
                        put("type", "array")
                        put("description", "课程色板 HEX 数组（最多 24 色），如 [\"#6B8CAE\", \"#7FA695\"]")
                        put("items", buildJsonObject { put("type", "string") })
                    },
                    "syncPaletteToCourses" to boolProp("设为 true 时将当前自定义色板一键重新分配给所有已有课程"),
                    "resetThemeCss" to boolProp("设为 true 时将类 CSS 样式表恢复默认")
                )
            )
        ),
        GlintToolSpec(
            name = "save_memory",
            description = "将用户的长期偏好或背景信息保存到本机 AI 记忆库（上限 30 条，每条不超过 120 字）。默认不常驻，按需读取；仅极核心的偏好才设 pinned=true。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "content" to strProp("要记住的内容，如：我是大二光电专业，周三下午不想排课"),
                    "tags" to buildJsonObject {
                        put("type", "array")
                        put("description", "可选主题标签（最多 3 个），如 [\"排课\", \"外观\", \"提醒\"]")
                        put("items", buildJsonObject { put("type", "string") })
                    },
                    "pinned" to boolProp("是否设为常驻核心记忆（最多注入前 3 条，默认 false）")
                ),
                required = listOf("content")
            )
        ),
        GlintToolSpec(
            name = "manage_memory",
            description = "按需检索与自主整理本机 AI 记忆：支持按关键词/标签 recall 读取、update 更新、delete 删除单条或批量、compact 将多条旧记忆合并压缩为一条、clear_all 清空。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "action" to enumStrProp(listOf("recall", "list", "update", "delete", "compact", "clear_all"), "操作类型"),
                    "query" to strProp("recall 时可选关键词筛选"),
                    "tag" to strProp("recall 时可选标签筛选"),
                    "memoryId" to strProp("update/delete 单条时的记忆 ID"),
                    "memoryIds" to buildJsonObject {
                        put("type", "array")
                        put("description", "delete 批量删除时的记忆 ID 列表")
                        put("items", buildJsonObject { put("type", "string") })
                    },
                    "content" to strProp("update 时的新内容"),
                    "replaceIds" to buildJsonObject {
                        put("type", "array")
                        put("description", "compact 合并压缩时被替换的旧记忆 ID 列表（至少 2 条）")
                        put("items", buildJsonObject { put("type", "string") })
                    },
                    "mergedContent" to strProp("compact 合并后的精炼新记忆（≤120 字）"),
                    "tags" to buildJsonObject {
                        put("type", "array")
                        put("description", "update/compact 时的主题标签（最多 3 个）")
                        put("items", buildJsonObject { put("type", "string") })
                    },
                    "pinned" to boolProp("update/compact 时是否设为置顶核心记忆")
                ),
                required = listOf("action")
            )
        ),
        // ---- Local In-App Agent Only Tools (5, strictly hidden & blocked on LAN MCP) ----
        GlintToolSpec(
            name = "update_scratchpad",
            description = "更新当前会话的外部工作草稿本（类似 SCRATCHPAD.md，≤1200 字）。跨上下文压缩无损保留，适合记录复杂多步任务进度、待核对课程或临时 ID。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "content" to strProp("新的草稿本完整内容（传空字符串清空）")
                ),
                required = listOf("content")
            )
        ),
        GlintToolSpec(
            name = "list_recent_screenshots",
            description = "列出手机「截屏/Screenshots」相册中最近的截屏元数据（仅含 ID/文件名/时间/尺寸），不读取像素。仅限本机应用内 AI 开启权限后使用。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "limit" to intProp("返回数量 1..8，默认 5", 1, 8)
                )
            )
        ),
        GlintToolSpec(
            name = "read_screenshot",
            description = "读取手机截屏相册中指定或最新一张截图并附加到当前视觉上下文中供识图分析（如识别课表、考试通知或调休公告）。",
            isWrite = false,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "mediaId" to intProp("可选，从 list_recent_screenshots 获取的 mediaId；不传默认读最新一张")
                )
            )
        ),
        GlintToolSpec(
            name = "control_device",
            description = "通过 Android 官方接口执行系统级手机控制：音量/勿扰、亮度、打开/解冻应用（支持雹 Hail）、创建系统闹钟或打开系统面板。",
            isWrite = true,
            isDestructive = false,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "action" to enumStrProp(
                        listOf("set_audio", "set_brightness", "open_app", "hail", "set_alarm", "open_panel"),
                        "操作类型"
                    ),
                    "audioMode" to enumStrProp(
                        listOf("NORMAL", "VIBRATE", "SILENT", "DND_PRIORITY", "DND_TOTAL_SILENCE"),
                        "set_audio 必填"
                    ),
                    "brightnessPercent" to intProp("set_brightness 必填 5..100", 5, 100),
                    "app" to strProp("open_app/hail 使用的应用名称或包名"),
                    "hailAction" to enumStrProp(
                        listOf("FREEZE", "UNFREEZE", "LAUNCH", "FREEZE_TAG", "UNFREEZE_TAG", "FREEZE_AUTO", "FREEZE_NON_WHITELISTED"),
                        "冻结/解冻子动作"
                    ),
                    "freezerBackend" to enumStrProp(FreezerBackend.entries.map { it.name }, "冻结工具引擎，默认 AUTO"),
                    "hailTag" to strProp("hail 标签名"),
                    "hour" to intProp("set_alarm 小时 0..23", 0, 23),
                    "minute" to intProp("set_alarm 分钟 0..59", 0, 59),
                    "message" to strProp("set_alarm 闹钟备注"),
                    "panel" to enumStrProp(listOf("WIFI", "BLUETOOTH", "ALARM", "SETTINGS"), "open_panel 目标面板")
                ),
                required = listOf("action")
            )
        ),
        GlintToolSpec(
            name = "screen_control",
            description = "通过用户手动开启的无障碍服务查看当前屏幕语义树/实时截屏，并执行点击、滑动、输入或返回/桌面操作（已内置支付/银行/密码页面硬黑名单）。",
            isWrite = true,
            isDestructive = true,
            parametersSchema = objectSchema(
                properties = mapOf(
                    "action" to enumStrProp(
                        listOf("inspect_ui", "capture_screen", "tap", "tap_text", "swipe", "input_text", "global_action"),
                        "屏幕操控动作"
                    ),
                    "x" to intProp("tap 坐标 X"),
                    "y" to intProp("tap 坐标 Y"),
                    "x2" to intProp("swipe 终点 X"),
                    "y2" to intProp("swipe 终点 Y"),
                    "durationMs" to intProp("swipe 持续毫秒 100..1200", 100, 1200),
                    "text" to strProp("tap_text 目标文本 或 input_text 输入内容"),
                    "targetText" to strProp("input_text 可选目标输入框提示词"),
                    "globalAction" to enumStrProp(listOf("BACK", "HOME", "RECENTS", "NOTIFICATIONS"), "global_action 类型")
                ),
                required = listOf("action")
            )
        )
    )

    /** Tools strictly forbidden from LAN MCP remote invocation and hidden from MCP tools/list. */
    val localOnlyToolNames: Set<String> = setOf(
        "update_scratchpad",
        "list_recent_screenshots",
        "read_screenshot",
        "control_device",
        "screen_control"
    )

    fun specByName(name: String): GlintToolSpec? = allSpecs.firstOrNull { it.name == name }

    private fun filterInAppSpecs(
        readOnlyOnly: Boolean,
        allowScreenshots: Boolean,
        allowDeviceControl: Boolean,
        allowScreenControl: Boolean
    ): List<GlintToolSpec> = allSpecs.filter { spec ->
        when {
            spec.name == "list_recent_screenshots" || spec.name == "read_screenshot" -> allowScreenshots
            spec.name == "control_device" -> allowDeviceControl && !readOnlyOnly
            spec.name == "screen_control" -> allowScreenControl && !readOnlyOnly
            spec.name == "update_scratchpad" -> true
            readOnlyOnly && spec.isWrite && spec.name != "manage_memory" -> false
            else -> true
        }
    }

    fun toOpenAiToolsJson(
        readOnlyOnly: Boolean = false,
        allowScreenshots: Boolean = false,
        allowDeviceControl: Boolean = false,
        allowScreenControl: Boolean = false
    ): JsonArray = buildJsonArray {
        for (spec in filterInAppSpecs(readOnlyOnly, allowScreenshots, allowDeviceControl, allowScreenControl)) {
            add(buildJsonObject {
                put("type", "function")
                put("function", buildJsonObject {
                    put("name", spec.name)
                    put("description", spec.description)
                    put("parameters", spec.parametersSchema)
                })
            })
        }
    }

    fun toAnthropicToolsJson(
        readOnlyOnly: Boolean = false,
        allowScreenshots: Boolean = false,
        allowDeviceControl: Boolean = false,
        allowScreenControl: Boolean = false
    ): JsonArray = buildJsonArray {
        for (spec in filterInAppSpecs(readOnlyOnly, allowScreenshots, allowDeviceControl, allowScreenControl)) {
            add(buildJsonObject {
                put("name", spec.name)
                put("description", spec.description)
                put("input_schema", spec.parametersSchema)
            })
        }
    }

    fun toMcpToolsJson(allowWrite: Boolean, allowDelete: Boolean): JsonArray = buildJsonArray {
        for (spec in allSpecs) {
            // Hard security boundary: never expose phone screenshots/control/scratchpad to LAN MCP
            if (spec.name in localOnlyToolNames) continue
            val permissionTag = when {
                spec.isDestructive && !allowDelete -> " [当前已禁止远程删除]"
                spec.isWrite && !allowWrite -> " [当前只读模式已禁用写入]"
                else -> ""
            }
            add(buildJsonObject {
                put("name", spec.name)
                put("description", spec.description + permissionTag)
                put("inputSchema", spec.parametersSchema)
                put("annotations", buildJsonObject {
                    put("readOnlyHint", !spec.isWrite)
                    put("destructiveHint", spec.isDestructive)
                })
            })
        }
    }
}

class GlintToolEngine(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val automationExecutor: AutomationExecutor
) {
    private val deviceControl = DeviceControlBridge(context, automationExecutor)
    fun summarizeCallForConfirm(toolName: String, args: JsonObject): String = when (toolName) {
        "delete_courses" -> {
            val ids = args["courseIds"]?.let { runCatching { it.jsonArray.mapNotNull { e -> e.jsonPrimitive.longOrNull } }.getOrNull() }.orEmpty()
            "永久删除课程 ID：${ids.joinToString(", ")}"
        }
        "delete_exception_or_swap" -> {
            val excId = args["exceptionId"]?.jsonPrimitive?.longOrNull
            val start = args["startDate"]?.jsonPrimitive?.content.orEmpty()
            val end = args["endDate"]?.jsonPrimitive?.content ?: start
            if (excId != null) "删除临时异动记录 #$excId"
            else "清除 $start 至 $end 的放假/调休记录"
        }
        "upsert_course" -> {
            val name = args["name"]?.jsonPrimitive?.content.orEmpty()
            val id = args["courseId"]?.jsonPrimitive?.longOrNull
            if (id != null) "更新课程「$name」(#$id)" else "新增课程「$name」"
        }
        "add_holiday_range" -> {
            val s = args["startDate"]?.jsonPrimitive?.content.orEmpty()
            val e = args["endDate"]?.jsonPrimitive?.content.orEmpty()
            val label = args["label"]?.jsonPrimitive?.content.orEmpty()
            "设置放假：$s ~ $e ${if (label.isNotBlank()) "($label)" else ""}"
        }
        "add_day_swap" -> {
            val d = args["date"]?.jsonPrimitive?.content.orEmpty()
            val dow = args["sourceDayOfWeek"]?.jsonPrimitive?.intOrNull ?: 1
            "设置调休补课：$d 按${WeekMaskUtils.dayOfWeekLabel(dow)}课表"
        }
        "add_exam_or_extra" -> {
            val title = args["title"]?.jsonPrimitive?.content.orEmpty()
            val date = args["date"]?.jsonPrimitive?.content.orEmpty()
            val type = if (args["type"]?.jsonPrimitive?.content == "EXAM") "考试" else "加课"
            "添加$type：$date $title"
        }
        "cancel_or_move_session" -> {
            val act = if (args["action"]?.jsonPrimitive?.content == "MOVED") "调课" else "停课"
            val d = args["originalDate"]?.jsonPrimitive?.content.orEmpty()
            val name = args["courseName"]?.jsonPrimitive?.content ?: args["courseId"]?.jsonPrimitive?.content.orEmpty()
            "临时$act：$d $name"
        }
        "manage_task" -> {
            val act = args["action"]?.jsonPrimitive?.content.orEmpty()
            val title = args["title"]?.jsonPrimitive?.content ?: "#${args["taskId"]?.jsonPrimitive?.content.orEmpty()}"
            "待办操作 ($act)：$title"
        }
        "update_semester_config" -> "修改学期设置"
        "update_section_times" -> "整体更新每日作息时间表"
        "update_automation_config" -> {
            val cid = args["courseId"]?.jsonPrimitive?.longOrNull
            if (cid != null) "修改课程 #$cid 的自动化规则" else "修改全局默认自动化规则"
        }
        "update_app_settings" -> {
            val keys = args.keys.joinToString("、")
            "修改应用设置：$keys"
        }
        "save_memory" -> "保存本机记忆：${args["content"]?.jsonPrimitive?.content.orEmpty().take(40)}"
        "manage_memory" -> "管理本机记忆 (${args["action"]?.jsonPrimitive?.content.orEmpty()})"
        "update_scratchpad" -> "更新工作草稿本"
        "control_device" -> "手机控制：${args["action"]?.jsonPrimitive?.content.orEmpty()} ${args["app"]?.jsonPrimitive?.content ?: args["audioMode"]?.jsonPrimitive?.content ?: args["brightnessPercent"]?.jsonPrimitive?.content.orEmpty()}"
        "screen_control" -> "屏幕操控：${args["action"]?.jsonPrimitive?.content.orEmpty()} ${args["text"]?.jsonPrimitive?.content.orEmpty()}"
        else -> "执行工具：$toolName"
    }

    suspend fun execute(
        toolName: String,
        args: JsonObject,
        caller: ToolCaller,
        mcpAllowWrite: Boolean = false,
        mcpAllowDelete: Boolean = false
    ): ToolExecResult {
        val spec = GlintToolSchemas.specByName(toolName)
            ?: return errorResult("未知工具：$toolName")

        // Hard security isolation: phone control/screenshot/scratchpad NEVER run via LAN MCP
        if (caller == ToolCaller.LAN_MCP && toolName in GlintToolSchemas.localOnlyToolNames) {
            return errorResult("安全拦截：工具 $toolName 仅限本机应用内 AI 助手使用，禁止通过局域网 MCP 调用")
        }

        val isMemoryRead = toolName == "manage_memory" &&
            args.str("action")?.lowercase() in setOf("recall", "list")
        if (caller == ToolCaller.LAN_MCP && !isMemoryRead) {
            if (spec.isWrite && !mcpAllowWrite) {
                return errorResult("当前局域网 MCP 处于只读模式，已拒绝写入操作 $toolName")
            }
            if (spec.isDestructive && !mcpAllowDelete) {
                return errorResult("当前局域网 MCP 未开启允许远程删除，已拒绝 $toolName")
            }
        }

        return runCatching {
            when (toolName) {
                "get_schedule_overview" -> getScheduleOverview()
                "list_courses" -> listCourses(args)
                "get_classes_for_date" -> getClassesForDate(args)
                "list_tasks" -> listTasks(args, caller)
                "list_exceptions_and_holidays" -> listExceptionsAndHolidays()
                "get_app_settings" -> getAppSettings()
                "upsert_course" -> upsertCourse(args)
                "delete_courses" -> deleteCourses(args, caller)
                "add_holiday_range" -> addHolidayRange(args)
                "add_day_swap" -> addDaySwap(args)
                "add_exam_or_extra" -> addExamOrExtra(args)
                "cancel_or_move_session" -> cancelOrMoveSession(args)
                "delete_exception_or_swap" -> deleteExceptionOrSwap(args)
                "manage_task" -> manageTask(args)
                "update_semester_config" -> updateSemesterConfig(args)
                "update_section_times" -> updateSectionTimes(args)
                "update_automation_config" -> updateAutomationConfig(args)
                "update_app_settings" -> updateAppSettings(args)
                "save_memory" -> saveMemory(args)
                "manage_memory" -> manageMemory(args, caller)
                "update_scratchpad" -> updateScratchpad(args)
                "list_recent_screenshots" -> listRecentScreenshots(args)
                "read_screenshot" -> readScreenshot(args)
                "control_device" -> controlDevice(args)
                "screen_control" -> screenControl(args)
                else -> errorResult("未实现的工具：$toolName")
            }
        }.getOrElse { e ->
            errorResult("执行失败：${e.message ?: e::class.java.simpleName}")
        }
    }

    private suspend fun getScheduleOverview(): ToolExecResult {
        val cfg = repository.getSemesterConfig()
        val courses = repository.getAllCoursesWithSessions()
        val sections = repository.getSectionTimes()
        val tasks = repository.getAllTasks()
        val exceptions = repository.getExceptions()
        val swaps = repository.getDaySwaps()
        val today = LocalDate.now()
        val startDate = LocalDate.ofEpochDay(cfg.startDateEpochDay)
        val currentWeek = WeekMaskUtils.currentWeekNumber(cfg.startDateEpochDay, today)
        val endDay = today.plusDays(14).toEpochDay()
        val upcomingSwaps = swaps.filter { it.dateEpochDay in today.toEpochDay()..endDay }
        val upcomingExceptions = exceptions.filter {
            val d = it.targetDateEpochDay ?: it.originalDateEpochDay
            d != null && d in today.toEpochDay()..endDay
        }

        val data = buildJsonObject {
            put("today", today.toString())
            put("semesterName", cfg.semesterName)
            put("startDate", startDate.toString())
            put("currentWeek", currentWeek)
            put("statusText", WeekMaskUtils.formatSemesterStatus(cfg.startDateEpochDay, cfg.totalWeeks, today))
            put("totalWeeks", cfg.totalWeeks)
            put("showWeekends", cfg.showWeekends)
            put("courseCount", courses.size)
            put("unscheduledCourseCount", courses.count { it.course.isUnscheduled })
            put("pendingTaskCount", tasks.count { !it.completed })
            put("defaultPreClassLeadMinutes", cfg.defaultPreClassLeadMinutes)
            put("defaultPostClassDelayMinutes", cfg.defaultPostClassDelayMinutes)
            put("showOngoingNotification", cfg.showOngoingNotification)
            put("sectionTimes", buildJsonArray {
                sections.sortedBy { it.sectionNumber }.forEach { s ->
                    add(buildJsonObject {
                        put("sectionNumber", s.sectionNumber)
                        put("startTime", GlintToolSchemas.formatMinutes(s.startMinuteOfDay))
                        put("endTime", GlintToolSchemas.formatMinutes(s.endMinuteOfDay))
                    })
                }
            })
            put("upcomingDaySwaps", buildJsonArray {
                upcomingSwaps.forEach { add(swapToJson(it)) }
            })
            put("upcomingExceptions", buildJsonArray {
                upcomingExceptions.forEach { add(exceptionToJson(it)) }
            })
        }
        return ToolExecResult(true, "已获取学期概览（${courses.size} 门课）", data)
    }

    private suspend fun listCourses(args: JsonObject): ToolExecResult {
        val query = GlintToolSchemas.sanitizeText(args.str("query"), 64).lowercase()
        val all = repository.getAllCoursesWithSessions()
        val filtered = if (query.isEmpty()) all else all.filter { cws ->
            cws.course.name.lowercase().contains(query) ||
                cws.course.teacher.lowercase().contains(query) ||
                cws.course.location.lowercase().contains(query)
        }
        val arr = buildJsonArray {
            filtered.forEach { cws ->
                add(buildJsonObject {
                    put("id", cws.course.id)
                    put("name", cws.course.name)
                    put("teacher", cws.course.teacher)
                    put("location", cws.course.location)
                    put("colorHex", cws.course.colorHex)
                    put("credits", cws.course.credits)
                    put("note", cws.course.note)
                    put("isUnscheduled", cws.course.isUnscheduled)
                    put("overrideAutomation", cws.course.overrideAutomation)
                    put("sessions", buildJsonArray {
                        cws.sessions.forEach { s ->
                            add(buildJsonObject {
                                put("sessionId", s.id)
                                put("dayOfWeek", s.dayOfWeek)
                                put("startSection", s.startSection)
                                put("endSection", s.endSection)
                                put("weeks", WeekMaskUtils.formatWeeks(s.weeksMask))
                                put("locationOverride", s.locationOverride ?: "")
                                put("teacherOverride", s.teacherOverride ?: "")
                            })
                        }
                    })
                })
            }
        }
        return ToolExecResult(true, "共返回 ${filtered.size} 门课程", arr)
    }

    private suspend fun getClassesForDate(args: JsonObject): ToolExecResult {
        val dateStr = args.str("date")
        val date = if (dateStr.isNullOrBlank()) LocalDate.now()
        else GlintToolSchemas.parseLocalDate(dateStr) ?: return errorResult("无效日期格式，请使用 YYYY-MM-DD")

        val cfg = repository.getSemesterConfig()
        val courses = repository.getAllCoursesWithSessions()
        val sections = repository.getSectionTimes()
        val exceptions = repository.getExceptions()
        val swaps = repository.getDaySwaps()
        val swap = swaps.firstOrNull { it.dateEpochDay == date.toEpochDay() }
        val classes = ScheduleCalculator.getClassesForDate(date, cfg, courses, sections, exceptions, swaps)

        val data = buildJsonObject {
            put("date", date.toString())
            put("dayOfWeek", date.dayOfWeek.value)
            put("weekNumber", WeekMaskUtils.currentWeekNumber(cfg.startDateEpochDay, date))
            if (swap != null) put("daySwap", swapToJson(swap))
            put("classes", buildJsonArray {
                classes.forEach { inst ->
                    add(buildJsonObject {
                        put("courseId", inst.course.id)
                        put("sessionId", inst.session.id)
                        put("name", inst.course.name)
                        put("teacher", inst.effectiveTeacher)
                        put("location", inst.effectiveLocation)
                        put("startTime", inst.startDateTime.toLocalTime().format(GlintToolSchemas.TIME_FMT))
                        put("endTime", inst.endDateTime.toLocalTime().format(GlintToolSchemas.TIME_FMT))
                        put("startSection", inst.session.startSection)
                        put("endSection", inst.session.endSection)
                        put("isCustomClockTime", inst.isCustomClockTime)
                        put("badge", inst.badgeText ?: "")
                        if (inst.exceptionId != null) put("exceptionId", inst.exceptionId)
                    })
                }
            })
        }
        return ToolExecResult(true, "$date 共 ${classes.size} 节课/考试", data)
    }

    private suspend fun listTasks(args: JsonObject, caller: ToolCaller): ToolExecResult {
        val attachPhotoTaskId = args.long("attachPhotoTaskId")
        val includeCompleted = args.bool("includeCompleted") ?: false
        val courses = repository.getAllCoursesWithSessions().associateBy { it.course.id }
        val allTasks = repository.getAllTasks()
        val tasks = allTasks.filter { includeCompleted || !it.completed }
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val zone = ZoneId.systemDefault()
        val arr = buildJsonArray {
            tasks.forEach { t ->
                add(buildJsonObject {
                    put("id", t.id)
                    put("title", t.title)
                    put("completed", t.completed)
                    put("triggerPhase", t.triggerPhase)
                    put("isRecurring", t.isRecurring)
                    put("hasPhoto", !t.photoPath.isNullOrBlank())
                    put("remindBeforeNextClass", t.remindBeforeNextClass)
                    t.customReminderAtMillis?.let { ms ->
                        put("customReminderAt", Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().format(fmt))
                    }
                    t.courseId?.let { cid ->
                        put("courseId", cid)
                        put("courseName", courses[cid]?.course?.name.orEmpty())
                    }
                    t.targetDateEpochDay?.let { put("targetDate", LocalDate.ofEpochDay(it).toString()) }
                })
            }
        }
        var attached: EncodedImageAttachment? = null
        var photoNote = ""
        if (attachPhotoTaskId != null) {
            if (caller == ToolCaller.LAN_MCP) {
                return errorResult("安全拦截：局域网 MCP 禁止读取私有待办照片")
            }
            val targetTask = allTasks.firstOrNull { it.id == attachPhotoTaskId }
                ?: return errorResult("未找到待办 #$attachPhotoTaskId")
            val rawPath = targetTask.photoPath
                ?: return errorResult("待办 #$attachPhotoTaskId 没有关联照片")
            val file = File(rawPath).canonicalFile
            val allowedDir = TaskPhotoStore.photosDir(context).canonicalFile
            if (!file.path.startsWith(allowedDir.path) || !file.exists()) {
                return errorResult("待办照片不存在或已清理")
            }
            attached = ImageAttachmentEncoder.encodeFile(file).getOrElse { err ->
                return errorResult("读取待办照片失败：${err.message}")
            }
            photoNote = "，并已附带待办 #$attachPhotoTaskId 的板书/作业照片"
        }
        return ToolExecResult(
            ok = true,
            summary = "共 ${tasks.size} 条待办$photoNote",
            dataJson = arr,
            attachedImage = attached
        )
    }

    private suspend fun listExceptionsAndHolidays(): ToolExecResult {
        val exceptions = repository.getExceptions()
        val swaps = repository.getDaySwaps()
        val data = buildJsonObject {
            put("exceptions", buildJsonArray { exceptions.forEach { add(exceptionToJson(it)) } })
            put("daySwapsAndHolidays", buildJsonArray { swaps.forEach { add(swapToJson(it)) } })
        }
        return ToolExecResult(true, "异动 ${exceptions.size} 条，放假/调休 ${swaps.size} 条", data)
    }

    private suspend fun getAppSettings(): ToolExecResult {
        val cfg = repository.getSemesterConfig()
        val pre = AutomationRuleResolver.decodePre(cfg.defaultPreActionsJson)
        val post = AutomationRuleResolver.decodePost(cfg.defaultPostActionsJson)
        // Intentionally never exposes API keys, MCP bearer tokens, or private file paths
        val data = buildJsonObject {
            put("themeMode", ThemePrefs.mode.value.name)
            put("systemStyle", ThemePrefs.systemStyle.value.name)
            put("windowEffect", ThemePrefs.windowEffect.value.name)
            put("liquidGlassStyle", ThemePrefs.liquidGlassStyle.value.name)
            put("motionPreset", ThemePrefs.motionPreset.value.name)
            put("predictiveBack", ThemePrefs.predictiveBack.value)
            put("autoHideDock", ThemePrefs.autoHideDock.value)
            put("accentHex", ThemePrefs.accentColorHex.value ?: "default")
            put("customCanvasHex", ThemePrefs.customCanvasHex.value ?: "default")
            put("cardStyle", ThemePrefs.cardStyle.value.key)
            put("overlapMode", ThemePrefs.overlapMode.value.key)
            put("cardOpacity", ThemePrefs.cardOpacity.value)
            put("cardCornerRadiusDp", ThemePrefs.cardCornerRadiusDp.value)
            put("cardGapDp", ThemePrefs.cardGapDp.value)
            put("rowHeightDp", ThemePrefs.rowHeightDp.value)
            put("fontScale", ThemePrefs.fontScale.value)
            put("showGridLines", ThemePrefs.showGridLines.value)
            put("showCardStripe", ThemePrefs.showCardStripe.value)
            put("showTeacher", ThemePrefs.showTeacherOnCard.value)
            put("showLocation", ThemePrefs.showLocationOnCard.value)
            put("showNonCurrentWeek", ThemePrefs.showNonCurrentWeek.value)
            put("showSaturday", ThemePrefs.showSaturday.value)
            put("showSunday", ThemePrefs.showSunday.value)
            put("autoHideEmptyWeekend", ThemePrefs.autoHideEmptyWeekend.value)
            put("wallpaperType", ThemePrefs.wallpaperType.value.name)
            put("wallpaperDimAlpha", ThemePrefs.wallpaperDimAlpha.value)
            put("widgetHideFinished", ThemePrefs.widgetHideFinished.value)
            put("widgetAutoTomorrow", ThemePrefs.widgetAutoTomorrow.value)
            put("islandMode", ThemePrefs.islandMode.value.name)
            put("paletteHexes", buildJsonArray {
                ThemePrefs.customPaletteHexes.value.forEach { add(JsonPrimitive(it)) }
            })
            put("themeCss", ThemeCssCodec.toCss(ThemePrefs.currentStyleSheet()))
            put("defaultAutomationPre", preConfigToJson(pre))
            put("defaultAutomationPost", postConfigToJson(post))
        }
        return ToolExecResult(true, "已读取应用设置与默认自动化规则", data)
    }

    private suspend fun upsertCourse(args: JsonObject): ToolExecResult {
        val name = GlintToolSchemas.sanitizeText(args.str("name"), 80)
        if (name.isEmpty()) return errorResult("课程名称不能为空")

        val courseId = args.long("courseId")
        val existing = courseId?.let { repository.getCourseWithSessions(it) }
        val teacher = GlintToolSchemas.sanitizeText(args.str("teacher") ?: existing?.course?.teacher, 60)
        val location = GlintToolSchemas.sanitizeText(args.str("location") ?: existing?.course?.location, 80)
        val colorHex = GlintToolSchemas.normalizeColorHex(args.str("colorHex"))
            ?: existing?.course?.colorHex
            ?: "#2563EB"
        val credits = args.float("credits")?.coerceIn(0f, 30f) ?: existing?.course?.credits ?: 0f
        val note = GlintToolSchemas.sanitizeText(args.str("note") ?: existing?.course?.note, 300)
        val isUnscheduled = args.bool("isUnscheduled") ?: existing?.course?.isUnscheduled ?: false

        val course = (existing?.course ?: CourseEntity(name = name)).copy(
            name = name,
            teacher = teacher,
            location = location,
            colorHex = colorHex,
            credits = credits,
            note = note,
            isUnscheduled = isUnscheduled
        )

        val sessionsArr = args["sessions"] as? JsonArray
        val sessions = if (sessionsArr != null) {
            sessionsArr.take(GlintToolSchemas.MAX_SESSIONS_PER_COURSE).mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val day = obj.int("dayOfWeek")?.coerceIn(1, 7) ?: return@mapNotNull null
                val startSec = obj.int("startSection")?.coerceIn(1, 20) ?: return@mapNotNull null
                val endSec = maxOf(startSec, obj.int("endSection")?.coerceIn(1, 20) ?: startSec)
                val mask = resolveWeeksMask(obj)
                val locOvr = GlintToolSchemas.sanitizeText(obj.str("locationOverride"), 80).ifEmpty { null }
                val teacherOvr = GlintToolSchemas.sanitizeText(obj.str("teacherOverride"), 60).ifEmpty { null }
                CourseSessionEntity(
                    courseId = course.id,
                    dayOfWeek = day,
                    startSection = startSec,
                    endSection = endSec,
                    locationOverride = locOvr,
                    teacherOverride = teacherOvr,
                    weeksMask = if (mask != 0L) mask else WeekMaskUtils.fromRange(1, 16)
                )
            }
        } else {
            existing?.sessions.orEmpty()
        }

        val savedId = repository.saveCourseWithSessions(course, if (isUnscheduled) emptyList() else sessions)
        val data = buildJsonObject {
            put("courseId", savedId)
            put("name", course.name)
            put("sessionCount", if (isUnscheduled) 0 else sessions.size)
            put("updated", existing != null)
        }
        return ToolExecResult(
            true,
            if (existing != null) "已更新课程「${course.name}」" else "已新增课程「${course.name}」（ID $savedId）",
            data
        )
    }

    private suspend fun deleteCourses(args: JsonObject, caller: ToolCaller): ToolExecResult {
        val ids = (args["courseIds"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.longOrNull }
            ?.distinct()
            .orEmpty()
        if (ids.isEmpty()) return errorResult("courseIds 不能为空")
        if (caller == ToolCaller.LAN_MCP && ids.size > GlintToolSchemas.MAX_REMOTE_DELETE_COURSES) {
            return errorResult("出于安全保护，局域网 MCP 单次最多删除 ${GlintToolSchemas.MAX_REMOTE_DELETE_COURSES} 门课程")
        }
        repository.deleteCourses(ids)
        return ToolExecResult(
            true,
            "已删除 ${ids.size} 门课程",
            buildJsonObject { put("deletedIds", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } }) }
        )
    }

    private suspend fun addHolidayRange(args: JsonObject): ToolExecResult {
        val start = GlintToolSchemas.parseLocalDate(args.str("startDate"))
            ?: return errorResult("无效 startDate，请使用 YYYY-MM-DD")
        val end = GlintToolSchemas.parseLocalDate(args.str("endDate"))
            ?: return errorResult("无效 endDate，请使用 YYYY-MM-DD")
        if (end.isBefore(start)) return errorResult("endDate 不能早于 startDate")
        val dayCount = ChronoUnit.DAYS.between(start, end) + 1L
        if (dayCount > GlintToolSchemas.MAX_HOLIDAY_DAYS) {
            return errorResult("单次放假区间不能超过 ${GlintToolSchemas.MAX_HOLIDAY_DAYS} 天")
        }
        val label = GlintToolSchemas.sanitizeText(args.str("label"), 40).ifEmpty { "放假" }
        val swaps = (0 until dayCount).map { offset ->
            DaySwapEntity(
                dateEpochDay = start.plusDays(offset).toEpochDay(),
                mode = DaySwapMode.HOLIDAY.name,
                label = label
            )
        }
        repository.saveDaySwaps(swaps)
        return ToolExecResult(
            true,
            "已设置 $start 至 $end 放假（共 $dayCount 天，$label）",
            buildJsonObject {
                put("startDate", start.toString())
                put("endDate", end.toString())
                put("days", dayCount)
                put("label", label)
            }
        )
    }

    private suspend fun addDaySwap(args: JsonObject): ToolExecResult {
        val date = GlintToolSchemas.parseLocalDate(args.str("date"))
            ?: return errorResult("无效 date，请使用 YYYY-MM-DD")
        val dow = args.int("sourceDayOfWeek")?.coerceIn(1, 7)
            ?: return errorResult("sourceDayOfWeek 需为 1..7")
        val weekOvr = args.int("sourceWeekOverride")?.coerceIn(1, 30)
        val label = GlintToolSchemas.sanitizeText(args.str("label"), 40)
            .ifEmpty { "补${WeekMaskUtils.dayOfWeekLabel(dow)}课" }

        repository.saveDaySwap(
            DaySwapEntity(
                dateEpochDay = date.toEpochDay(),
                mode = DaySwapMode.USE_WEEKDAY.name,
                sourceDayOfWeek = dow,
                sourceWeekOverride = weekOvr,
                label = label
            )
        )
        return ToolExecResult(
            true,
            "已设置 $date 调休按${WeekMaskUtils.dayOfWeekLabel(dow)}课表上课",
            buildJsonObject {
                put("date", date.toString())
                put("sourceDayOfWeek", dow)
                put("label", label)
            }
        )
    }

    private suspend fun addExamOrExtra(args: JsonObject): ToolExecResult {
        val type = when (args.str("type")?.uppercase()) {
            "EXAM" -> CourseExceptionType.EXAM
            "EXTRA" -> CourseExceptionType.EXTRA
            else -> return errorResult("type 必须是 EXAM 或 EXTRA")
        }
        val date = GlintToolSchemas.parseLocalDate(args.str("date"))
            ?: return errorResult("无效 date，请使用 YYYY-MM-DD")
        val title = GlintToolSchemas.sanitizeText(args.str("title"), 80)
        if (title.isEmpty()) return errorResult("title 不能为空")

        val startMin = GlintToolSchemas.parseTimeMinutes(args.str("startTime"))
        val endMin = GlintToolSchemas.parseTimeMinutes(args.str("endTime"))
        if ((startMin != null) != (endMin != null)) {
            return errorResult("精准时间需要同时提供 startTime 和 endTime（HH:mm）")
        }
        if (startMin != null && endMin != null && endMin <= startMin) {
            return errorResult("endTime 必须晚于 startTime")
        }

        val startSec = args.int("startSection")?.coerceIn(1, 20)
        val endSec = args.int("endSection")?.coerceIn(1, 20) ?: startSec
        val sectionTimes = repository.getSectionTimes()
        val inferred = if (startMin != null && endMin != null) {
            ScheduleCalculator.inferSectionsForMinutes(sectionTimes, startMin, endMin)
        } else null

        val entity = CourseExceptionEntity(
            type = type.name,
            courseId = args.long("courseId"),
            targetDateEpochDay = date.toEpochDay(),
            targetStartSection = startSec ?: inferred?.first,
            targetEndSection = endSec ?: inferred?.second,
            targetStartMinuteOfDay = startMin,
            targetEndMinuteOfDay = endMin,
            titleOverride = title,
            locationOverride = GlintToolSchemas.sanitizeText(args.str("location"), 80).ifEmpty { null },
            note = GlintToolSchemas.sanitizeText(args.str("note"), 200)
        )
        val id = repository.saveException(entity)
        return ToolExecResult(
            true,
            "已添加${type.label}：$date $title",
            exceptionToJson(entity.copy(id = id))
        )
    }

    private suspend fun cancelOrMoveSession(args: JsonObject): ToolExecResult {
        val action = when (args.str("action")?.uppercase()) {
            "CANCELLED" -> CourseExceptionType.CANCELLED
            "MOVED" -> CourseExceptionType.MOVED
            else -> return errorResult("action 必须是 CANCELLED 或 MOVED")
        }
        val origDate = GlintToolSchemas.parseLocalDate(args.str("originalDate"))
            ?: return errorResult("无效 originalDate，请使用 YYYY-MM-DD")

        val cfg = repository.getSemesterConfig()
        val courses = repository.getAllCoursesWithSessions()
        val sections = repository.getSectionTimes()
        val exceptions = repository.getExceptions()
        val swaps = repository.getDaySwaps()
        val dayClasses = ScheduleCalculator.getClassesForDate(origDate, cfg, courses, sections, exceptions, swaps)

        val courseIdArg = args.long("courseId")
        val sessionIdArg = args.long("sessionId")
        val nameQuery = GlintToolSchemas.sanitizeText(args.str("courseName"), 60).lowercase()

        val matched = dayClasses.firstOrNull { inst ->
            (sessionIdArg != null && inst.session.id == sessionIdArg) ||
                (courseIdArg != null && inst.course.id == courseIdArg) ||
                (nameQuery.isNotEmpty() && inst.course.name.lowercase().contains(nameQuery))
        } ?: return errorResult("在 $origDate 未找到匹配的课程，请先调用 get_classes_for_date 确认")

        val targetDate = if (action == CourseExceptionType.MOVED) {
            GlintToolSchemas.parseLocalDate(args.str("targetDate"))
                ?: return errorResult("调课 MOVED 必须提供有效的 targetDate（YYYY-MM-DD）")
        } else null

        val targetStartMin = GlintToolSchemas.parseTimeMinutes(args.str("targetStartTime"))
        val targetEndMin = GlintToolSchemas.parseTimeMinutes(args.str("targetEndTime"))
        if ((targetStartMin != null) != (targetEndMin != null)) {
            return errorResult("精准调课时间需要同时提供 targetStartTime 和 targetEndTime")
        }

        val entity = CourseExceptionEntity(
            type = action.name,
            courseId = matched.course.id,
            sessionId = matched.session.id.takeIf { it > 0L },
            originalDateEpochDay = origDate.toEpochDay(),
            targetDateEpochDay = targetDate?.toEpochDay(),
            targetStartSection = args.int("targetStartSection")?.coerceIn(1, 20)
                ?: if (action == CourseExceptionType.MOVED) matched.session.startSection else null,
            targetEndSection = args.int("targetEndSection")?.coerceIn(1, 20)
                ?: if (action == CourseExceptionType.MOVED) matched.session.endSection else null,
            targetStartMinuteOfDay = targetStartMin,
            targetEndMinuteOfDay = targetEndMin,
            locationOverride = GlintToolSchemas.sanitizeText(args.str("location"), 80).ifEmpty { null },
            note = GlintToolSchemas.sanitizeText(args.str("note"), 200)
        )
        val id = repository.saveException(entity)
        val msg = if (action == CourseExceptionType.CANCELLED) {
            "已将 $origDate「${matched.course.name}」设为停课"
        } else {
            "已将 $origDate「${matched.course.name}」调至 $targetDate"
        }
        return ToolExecResult(true, msg, exceptionToJson(entity.copy(id = id)))
    }

    private suspend fun deleteExceptionOrSwap(args: JsonObject): ToolExecResult {
        val excId = args.long("exceptionId")
        if (excId != null) {
            val existing = repository.getExceptions().firstOrNull { it.id == excId }
                ?: return errorResult("未找到异动记录 #$excId")
            repository.deleteException(existing)
            return ToolExecResult(true, "已删除异动记录 #$excId", buildJsonObject { put("deletedExceptionId", excId) })
        }

        val start = GlintToolSchemas.parseLocalDate(args.str("startDate"))
            ?: return errorResult("请提供 exceptionId 或 startDate")
        val end = GlintToolSchemas.parseLocalDate(args.str("endDate")) ?: start
        if (end.isBefore(start)) return errorResult("endDate 不能早于 startDate")
        val range = start.toEpochDay()..end.toEpochDay()
        val matched = repository.getDaySwaps().filter { it.dateEpochDay in range }
        if (matched.isEmpty()) return errorResult("$start 至 $end 无放假或调休记录")
        repository.deleteDaySwaps(matched)
        return ToolExecResult(
            true,
            "已清除 ${matched.size} 条放假/调休记录",
            buildJsonObject { put("deletedCount", matched.size) }
        )
    }

    private suspend fun manageTask(args: JsonObject): ToolExecResult {
        val action = args.str("action")?.lowercase() ?: return errorResult("缺少 action")
        return when (action) {
            "create" -> {
                val title = GlintToolSchemas.sanitizeText(args.str("title"), 100)
                if (title.isEmpty()) return errorResult("待办标题不能为空")
                val phase = TaskTriggerPhase.entries.firstOrNull {
                    it.name.equals(args.str("triggerPhase"), ignoreCase = true)
                }?.name ?: TaskTriggerPhase.POST_CLASS.name
                val targetDate = GlintToolSchemas.parseLocalDate(args.str("targetDate"))?.toEpochDay()
                val customMs = args.str("customReminderAt")?.takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching {
                        LocalDateTime.parse(raw.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.getOrNull()
                }
                val task = CourseTaskEntity(
                    courseId = args.long("courseId"),
                    title = title,
                    triggerPhase = phase,
                    isRecurring = args.bool("isRecurring") ?: false,
                    completed = false,
                    targetDateEpochDay = targetDate,
                    remindBeforeNextClass = args.bool("remindBeforeNextClass") ?: (args.long("courseId") != null),
                    customReminderAtMillis = customMs
                )
                val id = repository.saveTask(task)
                ToolExecResult(true, "已新增待办「$title」", buildJsonObject { put("taskId", id); put("title", title) })
            }
            "complete", "uncomplete" -> {
                val id = args.long("taskId") ?: return errorResult("需要 taskId")
                val done = action == "complete"
                repository.setTaskCompleted(id, done)
                ToolExecResult(true, if (done) "已完成待办 #$id" else "已恢复待办 #$id", buildJsonObject { put("taskId", id); put("completed", done) })
            }
            "delete" -> {
                val id = args.long("taskId") ?: return errorResult("需要 taskId")
                val existing = repository.getAllTasks().firstOrNull { it.id == id }
                    ?: return errorResult("未找到待办 #$id")
                repository.deleteTask(existing)
                ToolExecResult(true, "已删除待办 #$id", buildJsonObject { put("deletedTaskId", id) })
            }
            else -> errorResult("不支持的 action：$action")
        }
    }

    private suspend fun updateSemesterConfig(args: JsonObject): ToolExecResult {
        val cur = repository.getSemesterConfig()
        val newStart = args.str("startDate")?.let {
            GlintToolSchemas.parseLocalDate(it)?.toEpochDay()
                ?: return errorResult("无效 startDate，请使用 YYYY-MM-DD")
        } ?: cur.startDateEpochDay
        val updated = cur.copy(
            semesterName = GlintToolSchemas.sanitizeText(args.str("semesterName"), 40).ifEmpty { cur.semesterName },
            startDateEpochDay = newStart,
            totalWeeks = args.int("totalWeeks")?.coerceIn(1, 30) ?: cur.totalWeeks,
            showWeekends = args.bool("showWeekends") ?: cur.showWeekends,
            showOngoingNotification = args.bool("showOngoingNotification") ?: cur.showOngoingNotification,
            defaultPreClassLeadMinutes = args.int("defaultPreClassLeadMinutes")?.coerceIn(0, 120) ?: cur.defaultPreClassLeadMinutes,
            defaultPostClassDelayMinutes = args.int("defaultPostClassDelayMinutes")?.coerceIn(0, 60) ?: cur.defaultPostClassDelayMinutes
        )
        repository.saveSemesterConfig(updated)
        return ToolExecResult(
            true,
            "已更新学期配置（${updated.semesterName}，共 ${updated.totalWeeks} 周）",
            buildJsonObject {
                put("semesterName", updated.semesterName)
                put("startDate", LocalDate.ofEpochDay(updated.startDateEpochDay).toString())
                put("totalWeeks", updated.totalWeeks)
                put("showWeekends", updated.showWeekends)
                put("showOngoingNotification", updated.showOngoingNotification)
                put("defaultPreClassLeadMinutes", updated.defaultPreClassLeadMinutes)
                put("defaultPostClassDelayMinutes", updated.defaultPostClassDelayMinutes)
            }
        )
    }

    private suspend fun updateSectionTimes(args: JsonObject): ToolExecResult {
        val arr = args["sections"] as? JsonArray ?: return errorResult("缺少 sections 数组")
        if (arr.isEmpty() || arr.size > GlintToolSchemas.MAX_SECTIONS) {
            return errorResult("节次数量需在 1..${GlintToolSchemas.MAX_SECTIONS} 之间")
        }
        val list = mutableListOf<SectionTimeEntity>()
        for (elem in arr) {
            val obj = elem as? JsonObject ?: return errorResult("节次项格式错误")
            val num = obj.int("sectionNumber")?.coerceIn(1, 20) ?: return errorResult("缺少 sectionNumber")
            val sMin = GlintToolSchemas.parseTimeMinutes(obj.str("startTime"))
                ?: return errorResult("第 $num 节 startTime 格式错误")
            val eMin = GlintToolSchemas.parseTimeMinutes(obj.str("endTime"))
                ?: return errorResult("第 $num 节 endTime 格式错误")
            if (eMin <= sMin) return errorResult("第 $num 节结束时间必须晚于开始时间")
            list.add(SectionTimeEntity(num, sMin, eMin))
        }
        val deduped = list.associateBy { it.sectionNumber }.values.sortedBy { it.sectionNumber }
        repository.saveSectionTimes(deduped)
        return ToolExecResult(
            true,
            "已更新 ${deduped.size} 节课作息时间",
            buildJsonObject { put("sectionCount", deduped.size) }
        )
    }

    private suspend fun updateAutomationConfig(args: JsonObject): ToolExecResult {
        val courseId = args.long("courseId")
        val prePatch = args["pre"] as? JsonObject
        val postPatch = args["post"] as? JsonObject

        if (courseId == null) {
            val cfg = repository.getSemesterConfig()
            val newPre = patchPreConfig(AutomationRuleResolver.decodePre(cfg.defaultPreActionsJson), prePatch)
            val newPost = patchPostConfig(AutomationRuleResolver.decodePost(cfg.defaultPostActionsJson), postPatch)
            val updated = cfg.copy(
                defaultPreClassLeadMinutes = args.int("preClassLeadMinutes")?.coerceIn(0, 120) ?: cfg.defaultPreClassLeadMinutes,
                defaultPostClassDelayMinutes = args.int("postClassDelayMinutes")?.coerceIn(0, 60) ?: cfg.defaultPostClassDelayMinutes,
                defaultPreActionsJson = AutomationRuleResolver.encodePre(newPre),
                defaultPostActionsJson = AutomationRuleResolver.encodePost(newPost)
            )
            repository.saveSemesterConfig(updated)
            return ToolExecResult(
                true,
                "已更新全局默认自动化规则",
                buildJsonObject {
                    put("scope", "global")
                    put("pre", preConfigToJson(newPre))
                    put("post", postConfigToJson(newPost))
                }
            )
        } else {
            val existing = repository.getCourseWithSessions(courseId)
                ?: return errorResult("未找到课程 #$courseId")
            val cfg = repository.getSemesterConfig()
            val basePre = AutomationRuleResolver.effectivePreConfig(existing.course, cfg)
            val basePost = AutomationRuleResolver.effectivePostConfig(existing.course, cfg)
            val newPre = patchPreConfig(basePre, prePatch)
            val newPost = patchPostConfig(basePost, postPatch)
            val override = args.bool("overrideAutomation") ?: true
            val updatedCourse = existing.course.copy(
                overrideAutomation = override,
                preClassLeadMinutes = args.int("preClassLeadMinutes")?.coerceIn(0, 120) ?: existing.course.preClassLeadMinutes,
                postClassDelayMinutes = args.int("postClassDelayMinutes")?.coerceIn(0, 60) ?: existing.course.postClassDelayMinutes,
                preActionsJson = AutomationRuleResolver.encodePre(newPre),
                postActionsJson = AutomationRuleResolver.encodePost(newPost)
            )
            repository.saveCourseWithSessions(updatedCourse, existing.sessions)
            return ToolExecResult(
                true,
                "已更新「${existing.course.name}」的自动化规则",
                buildJsonObject {
                    put("scope", "course")
                    put("courseId", courseId)
                    put("overrideAutomation", override)
                    put("pre", preConfigToJson(newPre))
                    put("post", postConfigToJson(newPost))
                }
            )
        }
    }

    private suspend fun updateAppSettings(args: JsonObject): ToolExecResult {
        val applied = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (args.bool("resetThemeCss") == true) {
            ThemePrefs.resetStyleDefaults(context)
            applied.add("样式表=已恢复默认")
        }

        args.str("themeCss")?.takeIf { it.isNotBlank() }?.let { rawCss ->
            val safeCss = rawCss.take(4000)
            val parsed = ThemeCssCodec.parseCss(safeCss, ThemePrefs.currentStyleSheet())
            if (parsed.appliedCount > 0) {
                ThemePrefs.applyStyleSheet(context, parsed.sheet)
                applied.add("类CSS已应用(${parsed.appliedCount}项)")
            }
            warnings.addAll(parsed.warnings)
        }

        (args["paletteHexes"] as? JsonArray)?.let { arr ->
            val hexes = arr.take(24).mapNotNull {
                GlintToolSchemas.normalizeColorHex((it as? JsonPrimitive)?.content)
            }
            if (hexes.isNotEmpty()) {
                ThemePrefs.setCustomPaletteHexes(context, hexes)
                applied.add("课程色板=${hexes.size}色")
            }
        }

        args.str("themeMode")?.let { v ->
            AppThemeMode.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setMode(context, it); applied.add("主题=${it.label}")
            }
        }
        args.str("systemStyle")?.let { v ->
            SystemUiStyle.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setSystemStyle(context, it); applied.add("风格=${it.label}")
            }
        }
        args.str("windowEffect")?.let { v ->
            WindowEffectMode.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setWindowEffect(context, it); applied.add("窗口效果=${it.label}")
            }
        }
        args.str("liquidGlassStyle")?.let { v ->
            LiquidGlassStyle.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setLiquidGlassStyle(context, it); applied.add("液态玻璃=${it.label}")
            }
        }
        args.str("motionPreset")?.let { v ->
            MotionPreset.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setMotionPreset(context, it); applied.add("动效=${it.label}")
            }
        }
        args.bool("predictiveBack")?.let { ThemePrefs.setPredictiveBack(context, it); applied.add("预判返回=$it") }
        args.bool("autoHideDock")?.let { ThemePrefs.setAutoHideDock(context, it); applied.add("底栏隐藏=$it") }
        args.str("accentHex")?.let { v ->
            if (v.equals("reset", true) || v.equals("auto", true) || v.isBlank()) {
                ThemePrefs.setAccentColorHex(context, null); applied.add("强调色=默认")
            } else {
                GlintToolSchemas.normalizeColorHex(v)?.let {
                    ThemePrefs.setAccentColorHex(context, it); applied.add("强调色=$it")
                }
            }
        }
        args.str("customCanvasHex")?.let { v ->
            if (v.equals("reset", true) || v.equals("auto", true) || v.isBlank()) {
                ThemePrefs.setCustomCanvasHex(context, null); applied.add("背景色=默认")
            } else {
                GlintToolSchemas.normalizeColorHex(v)?.let {
                    ThemePrefs.setCustomCanvasHex(context, it); applied.add("背景色=$it")
                }
            }
        }
        args.str("cardStyle")?.let { v ->
            CourseCardStyle.fromKey(v)?.let { ThemePrefs.setCardStyle(context, it); applied.add("卡片=${it.label}") }
        }
        args.str("overlapMode")?.let { v ->
            OverlapDisplayMode.fromKey(v)?.let { ThemePrefs.setOverlapMode(context, it); applied.add("冲突排布=${it.label}") }
        }
        args.float("cardOpacity")?.let { ThemePrefs.setCardOpacity(context, it); applied.add("卡片透明度=$it") }
        args.int("cardCornerRadiusDp")?.let { ThemePrefs.setCardCornerRadiusDp(context, it); applied.add("圆角=${it}dp") }
        args.int("cardGapDp")?.let { ThemePrefs.setCardGapDp(context, it); applied.add("间距=${it}dp") }
        args.int("rowHeightDp")?.let { ThemePrefs.setRowHeightDp(context, it); applied.add("节高=${it}dp") }
        args.float("fontScale")?.let { ThemePrefs.setFontScale(context, it); applied.add("字号=$it") }
        args.bool("showGridLines")?.let { ThemePrefs.setShowGridLines(context, it); applied.add("网格线=$it") }
        args.bool("showCardStripe")?.let { ThemePrefs.setShowCardStripe(context, it); applied.add("左侧竖条=$it") }
        args.bool("showTeacher")?.let { ThemePrefs.setShowTeacherOnCard(context, it); applied.add("显示教师=$it") }
        args.bool("showLocation")?.let { ThemePrefs.setShowLocationOnCard(context, it); applied.add("显示地点=$it") }
        args.bool("showNonCurrentWeek")?.let { ThemePrefs.setShowNonCurrentWeek(context, it); applied.add("显示非本周=$it") }
        args.bool("showSaturday")?.let { ThemePrefs.setShowSaturday(context, it); applied.add("显示周六=$it") }
        args.bool("showSunday")?.let { ThemePrefs.setShowSunday(context, it); applied.add("显示周日=$it") }
        args.bool("autoHideEmptyWeekend")?.let { ThemePrefs.setAutoHideEmptyWeekend(context, it); applied.add("空周末自动隐藏=$it") }
        args.float("wallpaperDimAlpha")?.let { ThemePrefs.setWallpaperDimAlpha(context, it); applied.add("壁纸压暗=$it") }
        args.bool("widgetHideFinished")?.let { ThemePrefs.setWidgetHideFinished(context, it); applied.add("小组件隐藏已结束=$it") }
        args.bool("widgetAutoTomorrow")?.let { ThemePrefs.setWidgetAutoTomorrow(context, it); applied.add("小组件自动明日=$it") }
        args.str("islandMode")?.let { v ->
            IslandMode.entries.firstOrNull { it.name.equals(v, true) }?.let {
                ThemePrefs.setIslandMode(context, it); applied.add("灵动岛=${it.label}")
            }
        }

        if (args.bool("syncPaletteToCourses") == true) {
            val count = repository.applyPaletteToAllCourses(ThemePrefs.customPaletteHexes.value)
            applied.add("已同步配色至${count}门课")
        }

        if (applied.isEmpty()) {
            return if (warnings.isNotEmpty()) errorResult("类 CSS 未生效：${warnings.joinToString("；")}")
            else errorResult("未提供有效的应用设置字段")
        }
        return ToolExecResult(
            true,
            "已更新设置：${applied.joinToString("、")}",
            buildJsonObject {
                put("applied", buildJsonArray { applied.forEach { add(JsonPrimitive(it)) } })
                if (warnings.isNotEmpty()) {
                    put("warnings", buildJsonArray { warnings.forEach { add(JsonPrimitive(it)) } })
                }
            }
        )
    }

    private fun patchPreConfig(base: PreClassActionConfig, p: JsonObject?): PreClassActionConfig {
        if (p == null) return base
        return base.copy(
            enableReminder = p.bool("enableReminder") ?: base.enableReminder,
            strongAlarmMode = p.bool("strongAlarmMode") ?: base.strongAlarmMode,
            audioAction = p.str("audioAction")?.let { v -> AudioAction.entries.firstOrNull { it.name.equals(v, true) } } ?: base.audioAction,
            audioTriggerTiming = p.str("audioTriggerTiming")?.let { v -> TriggerTiming.entries.firstOrNull { it.name.equals(v, true) } } ?: base.audioTriggerTiming,
            adjustBrightness = p.bool("adjustBrightness") ?: base.adjustBrightness,
            targetBrightnessPercent = p.int("targetBrightnessPercent")?.coerceIn(1, 100) ?: base.targetBrightnessPercent,
            networkAction = p.str("networkAction")?.let { v -> NetworkAction.entries.firstOrNull { it.name.equals(v, true) } } ?: base.networkAction,
            targetAppPackage = if (p.containsKey("targetAppPackage")) GlintToolSchemas.sanitizeText(p.str("targetAppPackage"), 120).ifEmpty { null } else base.targetAppPackage,
            targetAppLabel = if (p.containsKey("targetAppLabel")) GlintToolSchemas.sanitizeText(p.str("targetAppLabel"), 40).ifEmpty { null } else base.targetAppLabel,
            appLaunchMode = p.str("appLaunchMode")?.let { v -> AppLaunchMode.entries.firstOrNull { it.name.equals(v, true) } } ?: base.appLaunchMode,
            freezerBackend = p.str("freezerBackend")?.let { v -> FreezerBackend.entries.firstOrNull { it.name.equals(v, true) } } ?: base.freezerBackend,
            hailAction = p.str("hailAction")?.let { v -> HailPreAction.entries.firstOrNull { it.name.equals(v, true) } } ?: base.hailAction,
            hailTargetPackage = if (p.containsKey("hailTargetPackage")) GlintToolSchemas.sanitizeText(p.str("hailTargetPackage"), 120).ifEmpty { null } else base.hailTargetPackage,
            hailTargetLabel = if (p.containsKey("hailTargetLabel")) GlintToolSchemas.sanitizeText(p.str("hailTargetLabel"), 40).ifEmpty { null } else base.hailTargetLabel,
            hailTagName = p.str("hailTagName")?.let { GlintToolSchemas.sanitizeText(it, 40) } ?: base.hailTagName,
            showChecklist = p.bool("showChecklist") ?: base.showChecklist,
            enableBroadcastIntent = p.bool("enableBroadcastIntent") ?: base.enableBroadcastIntent,
            customBroadcastAction = p.str("customBroadcastAction")?.let { GlintToolSchemas.sanitizeText(it, 100) } ?: base.customBroadcastAction
        )
    }

    private fun patchPostConfig(base: PostClassActionConfig, p: JsonObject?): PostClassActionConfig {
        if (p == null) return base
        return base.copy(
            enablePostReminder = p.bool("enablePostReminder") ?: base.enablePostReminder,
            enableQuickHomeworkReply = p.bool("enableQuickHomeworkReply") ?: base.enableQuickHomeworkReply,
            restoreAudio = p.bool("restoreAudio") ?: base.restoreAudio,
            restoreBrightness = p.bool("restoreBrightness") ?: base.restoreBrightness,
            keepStateDuringBackToBack = p.bool("keepStateDuringBackToBack") ?: base.keepStateDuringBackToBack,
            targetAppPackage = if (p.containsKey("targetAppPackage")) GlintToolSchemas.sanitizeText(p.str("targetAppPackage"), 120).ifEmpty { null } else base.targetAppPackage,
            targetAppLabel = if (p.containsKey("targetAppLabel")) GlintToolSchemas.sanitizeText(p.str("targetAppLabel"), 40).ifEmpty { null } else base.targetAppLabel,
            freezerBackend = p.str("freezerBackend")?.let { v -> FreezerBackend.entries.firstOrNull { it.name.equals(v, true) } } ?: base.freezerBackend,
            hailAction = p.str("hailAction")?.let { v -> HailPostAction.entries.firstOrNull { it.name.equals(v, true) } } ?: base.hailAction,
            hailTargetPackage = if (p.containsKey("hailTargetPackage")) GlintToolSchemas.sanitizeText(p.str("hailTargetPackage"), 120).ifEmpty { null } else base.hailTargetPackage,
            hailTargetLabel = if (p.containsKey("hailTargetLabel")) GlintToolSchemas.sanitizeText(p.str("hailTargetLabel"), 40).ifEmpty { null } else base.hailTargetLabel,
            hailTagName = p.str("hailTagName")?.let { GlintToolSchemas.sanitizeText(it, 40) } ?: base.hailTagName,
            showChecklist = p.bool("showChecklist") ?: base.showChecklist,
            enableBroadcastIntent = p.bool("enableBroadcastIntent") ?: base.enableBroadcastIntent,
            customBroadcastAction = p.str("customBroadcastAction")?.let { GlintToolSchemas.sanitizeText(it, 100) } ?: base.customBroadcastAction
        )
    }

    private fun resolveWeeksMask(obj: JsonObject): Long {
        val exactWeeks = (obj["weeks"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.filter { it in 1..30 }
        if (!exactWeeks.isNullOrEmpty()) {
            var mask = 0L
            exactWeeks.forEach { w -> mask = mask or (1L shl (w - 1)) }
            return mask
        }
        val start = obj.int("startWeek")?.coerceIn(1, 30) ?: 1
        val end = maxOf(start, obj.int("endWeek")?.coerceIn(1, 30) ?: 16)
        val type = obj.str("weekType")?.uppercase() ?: "ALL"
        var mask = 0L
        for (w in start..end) {
            val match = when (type) {
                "ODD" -> w % 2 == 1
                "EVEN" -> w % 2 == 0
                else -> true
            }
            if (match) mask = mask or (1L shl (w - 1))
        }
        return mask
    }

    private fun swapToJson(swap: DaySwapEntity): JsonObject = buildJsonObject {
        put("date", LocalDate.ofEpochDay(swap.dateEpochDay).toString())
        put("mode", swap.mode)
        swap.sourceDayOfWeek?.let { put("sourceDayOfWeek", it) }
        swap.sourceWeekOverride?.let { put("sourceWeekOverride", it) }
        put("label", swap.label)
    }

    private fun exceptionToJson(e: CourseExceptionEntity): JsonObject = buildJsonObject {
        put("id", e.id)
        put("type", e.type)
        e.courseId?.let { put("courseId", it) }
        e.originalDateEpochDay?.let { put("originalDate", LocalDate.ofEpochDay(it).toString()) }
        e.targetDateEpochDay?.let { put("targetDate", LocalDate.ofEpochDay(it).toString()) }
        e.targetStartSection?.let { put("targetStartSection", it) }
        e.targetEndSection?.let { put("targetEndSection", it) }
        e.targetStartMinuteOfDay?.let { put("targetStartTime", GlintToolSchemas.formatMinutes(it)) }
        e.targetEndMinuteOfDay?.let { put("targetEndTime", GlintToolSchemas.formatMinutes(it)) }
        e.titleOverride?.let { put("title", it) }
        e.locationOverride?.let { put("location", it) }
        if (e.note.isNotBlank()) put("note", e.note)
    }

    private fun preConfigToJson(c: PreClassActionConfig): JsonObject = buildJsonObject {
        put("enableReminder", c.enableReminder)
        put("strongAlarmMode", c.strongAlarmMode)
        put("audioAction", c.audioAction.name)
        put("audioTriggerTiming", c.audioTriggerTiming.name)
        put("adjustBrightness", c.adjustBrightness)
        put("targetBrightnessPercent", c.targetBrightnessPercent)
        put("networkAction", c.networkAction.name)
        put("targetAppPackage", c.targetAppPackage ?: "")
        put("targetAppLabel", c.targetAppLabel ?: "")
        put("appLaunchMode", c.appLaunchMode.name)
        put("freezerBackend", c.freezerBackend.name)
        put("hailAction", c.hailAction.name)
        put("hailTargetPackage", c.hailTargetPackage ?: "")
        put("hailTagName", c.hailTagName)
        put("showChecklist", c.showChecklist)
        put("enableBroadcastIntent", c.enableBroadcastIntent)
        put("customBroadcastAction", c.customBroadcastAction)
    }

    private fun postConfigToJson(c: PostClassActionConfig): JsonObject = buildJsonObject {
        put("enablePostReminder", c.enablePostReminder)
        put("enableQuickHomeworkReply", c.enableQuickHomeworkReply)
        put("restoreAudio", c.restoreAudio)
        put("restoreBrightness", c.restoreBrightness)
        put("keepStateDuringBackToBack", c.keepStateDuringBackToBack)
        put("targetAppPackage", c.targetAppPackage ?: "")
        put("targetAppLabel", c.targetAppLabel ?: "")
        put("freezerBackend", c.freezerBackend.name)
        put("hailAction", c.hailAction.name)
        put("hailTargetPackage", c.hailTargetPackage ?: "")
        put("hailTagName", c.hailTagName)
        put("showChecklist", c.showChecklist)
        put("enableBroadcastIntent", c.enableBroadcastIntent)
        put("customBroadcastAction", c.customBroadcastAction)
    }

    private fun saveMemory(args: JsonObject): ToolExecResult {
        val content = GlintToolSchemas.sanitizeText(args.str("content"), AiMcpPrefs.MAX_MEMORY_LENGTH)
        if (content.isEmpty()) return errorResult("记忆内容不能为空")
        val tags = (args["tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
        val pinned = args.bool("pinned") ?: false
        val saved = AiMcpPrefs.addMemory(context, content, tags = tags, pinned = pinned)
            ?: return errorResult("记忆保存失败")
        return ToolExecResult(
            true,
            "已记住：${saved.content}${if (saved.pinned) "（置顶）" else ""}",
            memoryToJson(saved)
        )
    }

    private fun manageMemory(args: JsonObject, caller: ToolCaller): ToolExecResult {
        return when (args.str("action")?.lowercase()) {
            "recall", "list" -> {
                val query = args.str("query")
                val tag = args.str("tag")
                val items = AiMcpPrefs.recallMemories(query = query, tag = tag)
                ToolExecResult(
                    true,
                    "检索到 ${items.size} 条本机记忆",
                    buildJsonArray { items.forEach { add(memoryToJson(it)) } }
                )
            }
            "update" -> {
                val id = args.str("memoryId").orEmpty()
                if (id.isEmpty()) return errorResult("update 需要 memoryId")
                val tags = (args["tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }
                val updated = AiMcpPrefs.updateMemory(
                    context = context,
                    id = id,
                    content = args.str("content"),
                    tags = tags,
                    pinned = args.bool("pinned")
                ) ?: return errorResult("未找到记忆 $id")
                ToolExecResult(true, "已更新记忆：${updated.content}", memoryToJson(updated))
            }
            "delete" -> {
                val singleId = args.str("memoryId")?.takeIf { it.isNotBlank() }
                val batchIds = (args["memoryIds"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content }
                    .orEmpty()
                val allIds = (listOfNotNull(singleId) + batchIds).distinct()
                if (allIds.isEmpty()) return errorResult("请提供 memoryId 或 memoryIds")
                val removed = AiMcpPrefs.deleteMemories(context, allIds)
                if (removed > 0) ToolExecResult(true, "已删除 $removed 条记忆", buildJsonObject { put("removedCount", removed) })
                else errorResult("未找到匹配的记忆 ID")
            }
            "compact" -> {
                val replaceIds = (args["replaceIds"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content }
                    .orEmpty()
                val mergedContent = args.str("mergedContent").orEmpty()
                if (replaceIds.size < 2) return errorResult("compact 需要至少 2 条 replaceIds")
                val tags = (args["tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
                val merged = AiMcpPrefs.compactMemories(
                    context = context,
                    replaceIds = replaceIds,
                    mergedContent = mergedContent,
                    tags = tags,
                    pinned = args.bool("pinned")
                ) ?: return errorResult("记忆合并失败，请检查 replaceIds 与 mergedContent")
                ToolExecResult(
                    true,
                    "已合并压缩 ${replaceIds.size} 条记忆 → ${merged.content}",
                    memoryToJson(merged)
                )
            }
            "clear_all" -> {
                if (caller == ToolCaller.LAN_MCP) {
                    return errorResult("安全拦截：局域网 MCP 不允许清空全部本机记忆")
                }
                AiMcpPrefs.clearAllMemories(context)
                ToolExecResult(true, "已清空全部本机记忆", buildJsonObject { put("cleared", true) })
            }
            else -> errorResult("不支持的 action，请使用 recall / list / update / delete / compact / clear_all")
        }
    }

    private fun memoryToJson(m: AiMemoryItem): JsonObject = buildJsonObject {
        put("id", m.id)
        put("content", m.content)
        put("pinned", m.pinned)
        put("tags", buildJsonArray { m.tags.forEach { add(JsonPrimitive(it)) } })
    }

    private fun updateScratchpad(args: JsonObject): ToolExecResult {
        val content = args.str("content").orEmpty().take(1200)
        return ToolExecResult(
            ok = true,
            summary = if (content.isBlank()) "已清空工作草稿本" else "已更新工作草稿本（${content.length} 字）",
            dataJson = buildJsonObject { put("length", content.length) },
            updatedScratchpad = content
        )
    }

    private fun listRecentScreenshots(args: JsonObject): ToolExecResult {
        if (!AiMcpPrefs.aiAllowReadScreenshots.value) {
            return errorResult("未开启「允许读取手机最近截屏」开关")
        }
        if (!DeviceScreenshotReader.hasPermission(context)) {
            return errorResult("缺少相册/图片读取权限，请在 AI 配置面板中点击开启授权")
        }
        val limit = args.int("limit")?.coerceIn(1, 8) ?: 5
        val list = DeviceScreenshotReader.listRecentScreenshots(context, limit)
        return ToolExecResult(
            true,
            "找到 ${list.size} 张最近截屏",
            buildJsonArray {
                list.forEach { s ->
                    add(buildJsonObject {
                        put("mediaId", s.mediaId)
                        put("displayName", s.displayName)
                        put("dateAddedSec", s.dateAddedSec)
                        put("width", s.width)
                        put("height", s.height)
                    })
                }
            }
        )
    }

    private suspend fun readScreenshot(args: JsonObject): ToolExecResult {
        if (!AiMcpPrefs.aiAllowReadScreenshots.value) {
            return errorResult("未开启「允许读取手机最近截屏」开关")
        }
        val res = DeviceScreenshotReader.loadScreenshotAsAttachment(context, args.long("mediaId"))
        return res.fold(
            onSuccess = { (meta, encoded) ->
                ToolExecResult(
                    ok = true,
                    summary = "已读取截屏：${meta.displayName}（${encoded.width}×${encoded.height}）",
                    dataJson = buildJsonObject {
                        put("mediaId", meta.mediaId)
                        put("displayName", meta.displayName)
                        put("width", encoded.width)
                        put("height", encoded.height)
                    },
                    attachedImage = encoded
                )
            },
            onFailure = { err -> errorResult(err.message ?: "读取截屏失败") }
        )
    }

    private fun controlDevice(args: JsonObject): ToolExecResult {
        if (!AiMcpPrefs.aiAllowDeviceControl.value) {
            return errorResult("未开启「允许系统级手机控制」开关")
        }
        val res = when (args.str("action")?.lowercase()) {
            "set_audio" -> deviceControl.setAudio(args.str("audioMode").orEmpty())
            "set_brightness" -> {
                val pct = args.int("brightnessPercent") ?: return errorResult("缺少 brightnessPercent")
                deviceControl.setBrightness(pct)
            }
            "open_app" -> deviceControl.openApp(args.str("app").orEmpty())
            "hail" -> deviceControl.hailAction(
                args.str("hailAction").orEmpty(),
                args.str("app"),
                args.str("hailTag"),
                args.str("freezerBackend")
            )
            "set_alarm" -> {
                val h = args.int("hour") ?: return errorResult("缺少 hour")
                val m = args.int("minute") ?: return errorResult("缺少 minute")
                deviceControl.setSystemAlarm(h, m, args.str("message").orEmpty())
            }
            "open_panel" -> deviceControl.openPanel(args.str("panel").orEmpty())
            else -> return errorResult("不支持的 control_device action")
        }
        return res.fold(
            onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
            onFailure = { err -> errorResult(err.message ?: "手机控制失败") }
        )
    }

    private suspend fun screenControl(args: JsonObject): ToolExecResult {
        if (!AiMcpPrefs.aiAllowScreenControl.value) {
            return errorResult("未开启「允许无障碍屏幕操控」开关")
        }
        if (GlintAccessibilityRuntime.emergencyStopped.value) {
            return errorResult("已触发紧急停止，请先在 AI 配置面板恢复无障碍操控")
        }
        val service = GlintAccessibilityRuntime.currentService()
            ?: return errorResult("无障碍服务未连接，请先在系统设置中开启「琉课 AI 屏幕操控辅助」")

        return when (args.str("action")?.lowercase()) {
            "inspect_ui" -> service.inspectUiTree().fold(
                onSuccess = { tree -> ToolExecResult(true, "已读取当前屏幕 ${tree["nodeCount"]} 个控件", tree) },
                onFailure = { err -> errorResult(err.message ?: "读取界面失败") }
            )
            "capture_screen" -> service.captureCurrentScreen().fold(
                onSuccess = { img ->
                    ToolExecResult(
                        ok = true,
                        summary = "已捕获当前屏幕（${img.width}×${img.height}）",
                        dataJson = buildJsonObject { put("width", img.width); put("height", img.height) },
                        attachedImage = img
                    )
                },
                onFailure = { err -> errorResult(err.message ?: "截屏失败") }
            )
            "tap" -> {
                val x = args.int("x") ?: return errorResult("缺少 x")
                val y = args.int("y") ?: return errorResult("缺少 y")
                service.tap(x.toFloat(), y.toFloat()).fold(
                    onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
                    onFailure = { err -> errorResult(err.message ?: "点击失败") }
                )
            }
            "tap_text" -> {
                val q = args.str("text").orEmpty()
                if (q.isBlank()) return errorResult("缺少 text")
                service.tapByText(q).fold(
                    onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
                    onFailure = { err -> errorResult(err.message ?: "点击文本失败") }
                )
            }
            "swipe" -> {
                val x1 = args.int("x") ?: return errorResult("缺少 x")
                val y1 = args.int("y") ?: return errorResult("缺少 y")
                val x2 = args.int("x2") ?: return errorResult("缺少 x2")
                val y2 = args.int("y2") ?: return errorResult("缺少 y2")
                val dur = args.int("durationMs")?.toLong() ?: 320L
                service.swipe(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), dur).fold(
                    onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
                    onFailure = { err -> errorResult(err.message ?: "滑动失败") }
                )
            }
            "input_text" -> {
                val text = args.str("text").orEmpty()
                service.inputText(text, args.str("targetText")).fold(
                    onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
                    onFailure = { err -> errorResult(err.message ?: "输入文本失败") }
                )
            }
            "global_action" -> {
                service.performGlobal(args.str("globalAction").orEmpty()).fold(
                    onSuccess = { msg -> ToolExecResult(true, msg, buildJsonObject { put("message", msg) }) },
                    onFailure = { err -> errorResult(err.message ?: "全局操作失败") }
                )
            }
            else -> errorResult("不支持的 screen_control action")
        }
    }

    private fun errorResult(msg: String) = ToolExecResult(
        ok = false,
        summary = msg,
        dataJson = buildJsonObject { put("error", msg) }
    )

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.float(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull ?: (this[key] as? JsonPrimitive)?.doubleOrNull?.toFloat()

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
