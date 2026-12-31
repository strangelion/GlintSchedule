package com.glintschedule.desktop.ai

import com.glintschedule.desktop.data.DesktopMemoryItem
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncConflictEngine
import com.glintschedule.sync.SyncCourse
import com.glintschedule.sync.SyncDaySwap
import com.glintschedule.sync.SyncKeyGenerator
import com.glintschedule.sync.SyncSession
import com.glintschedule.sync.SyncTask
import com.glintschedule.sync.SyncWeekMask
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

data class DesktopToolResult(
    val ok: Boolean,
    val summary: String,
    val output: String,
    val compactRequested: Boolean = false
)

object DesktopContextCompactor {
    fun estimateTokens(systemPrompt: String, summary: String, messages: List<DesktopWireMessage>): Int {
        fun count(s: String): Int {
            var nonAscii = 0
            var ascii = 0
            for (c in s) if (c.code > 127) nonAscii++ else ascii++
            return ceil(nonAscii * 0.7 + ascii * 0.25).toInt()
        }
        var total = count(systemPrompt) + count(summary)
        for (m in messages) {
            total += 4 + count(m.text) + count(m.reasoningContent.orEmpty())
            m.toolCalls.forEach { total += count(it.name) + count(it.arguments.toString()) + 6 }
        }
        return total
    }

    fun splitSafe(messages: List<DesktopWireMessage>, keepRecent: Int = 6): Pair<List<DesktopWireMessage>, List<DesktopWireMessage>> {
        if (messages.size <= keepRecent) return emptyList<DesktopWireMessage>() to messages
        var split = (messages.size - keepRecent).coerceAtLeast(0)
        while (split > 0 && messages[split].role == "tool") split--
        if (split == 0) return emptyList<DesktopWireMessage>() to messages
        return messages.subList(0, split) to messages.subList(split, messages.size)
    }

    fun fallbackSummary(existing: String, dropped: List<DesktopWireMessage>, maxChars: Int = 900): String {
        val lines = mutableListOf<String>()
        if (existing.isNotBlank()) lines.add(existing.trim().take(maxChars / 2))
        dropped.forEach { m ->
            when (m.role) {
                "user" -> lines.add("· 用户：${m.text.replace('\n', ' ').take(70)}")
                "assistant" -> {
                    if (m.toolCalls.isNotEmpty()) lines.add("· 调用：${m.toolCalls.joinToString(",") { it.name }}")
                    if (m.text.isNotBlank()) lines.add("· 助手：${m.text.replace('\n', ' ').take(70)}")
                }
            }
        }
        val merged = lines.joinToString("\n")
        return if (merged.length <= maxChars) merged else merged.takeLast(maxChars)
    }
}

class DesktopAgentTools(
    private val getSnapshot: () -> GlintSyncSnapshot,
    private val updateSnapshot: (GlintSyncSnapshot) -> Unit,
    private val getMemories: () -> List<DesktopMemoryItem>,
    private val updateMemories: (List<DesktopMemoryItem>) -> Unit,
    private val getWorkspaceDir: () -> File,
    private val getSyncStatusSummary: () -> String
) {
    companion object {
        private const val MAX_OUTPUT_CHARS = 8_000

        private fun prop(type: String, desc: String): JsonObject = buildJsonObject {
            put("type", type)
            put("description", desc)
        }

        private fun toolDef(name: String, desc: String, properties: Map<String, JsonObject>, required: List<String> = emptyList()): JsonObject =
            buildJsonObject {
                put("type", "function")
                put("function", buildJsonObject {
                    put("name", name)
                    put("description", desc)
                    put("parameters", buildJsonObject {
                        put("type", "object")
                        put("properties", buildJsonObject {
                            properties.forEach { (k, v) -> put(k, v) }
                        })
                        if (required.isNotEmpty()) {
                            put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
                        }
                    })
                })
            }

        fun buildOpenAiToolsJson(): JsonArray = buildJsonArray {
            add(toolDef("list_courses", "列出电脑端当前学期全部课程与排课节次", emptyMap()))
            add(toolDef("upsert_course", "新增或更新课程（含周次、星期、节次）", mapOf(
                "name" to prop("string", "课程名称"),
                "teacher" to prop("string", "教师"),
                "location" to prop("string", "教室地点"),
                "dayOfWeek" to prop("integer", "星期 1-7"),
                "startSection" to prop("integer", "开始节次"),
                "endSection" to prop("integer", "结束节次"),
                "startWeek" to prop("integer", "开始周，默认1"),
                "endWeek" to prop("integer", "结束周，默认16"),
                "oddOnly" to prop("boolean", "是否仅单周"),
                "evenOnly" to prop("boolean", "是否仅双周"),
                "note" to prop("string", "备注")
            ), listOf("name")))
            add(toolDef("delete_course", "按课程名称删除课程", mapOf("name" to prop("string", "课程名")), listOf("name")))
            add(toolDef("check_schedule_conflicts", "检查当前全部课程是否存在时间冲突", emptyMap()))
            add(toolDef("list_tasks", "列出待办作业列表", mapOf("includeCompleted" to prop("boolean", "是否包含已完成"))))
            add(toolDef("upsert_task", "新增作业或待办", mapOf(
                "title" to prop("string", "待办标题"),
                "courseName" to prop("string", "关联课程名（可空）"),
                "triggerPhase" to prop("string", "PRE_CLASS 或 POST_CLASS"),
                "remindBeforeNextClass" to prop("boolean", "是否下节课前提醒")
            ), listOf("title")))
            add(toolDef("toggle_task", "切换待办完成状态", mapOf(
                "title" to prop("string", "待办标题关键词"),
                "completed" to prop("boolean", "目标完成状态")
            ), listOf("title", "completed")))
            add(toolDef("delete_task", "按标题关键词删除待办", mapOf("title" to prop("string", "标题关键词")), listOf("title")))
            add(toolDef("manage_day_swap", "添加或删除某日放假/调休", mapOf(
                "date" to prop("string", "YYYY-MM-DD"),
                "mode" to prop("string", "HOLIDAY / USE_WEEKDAY / DELETE"),
                "sourceDayOfWeek" to prop("integer", "补课参照星期 1-7"),
                "label" to prop("string", "标签")
            ), listOf("date", "mode")))
            add(toolDef("get_sync_status", "获取电脑端同步状态与课程/待办统计", emptyMap()))
            add(toolDef("save_memory", "保存长期记忆（用户习惯、偏好或项目信息）", mapOf(
                "content" to prop("string", "记忆内容"),
                "tag" to prop("string", "标签")
            ), listOf("content")))
            add(toolDef("search_memory", "检索长期记忆", mapOf("query" to prop("string", "关键词"))))
            add(toolDef("delete_memory", "按 ID 删除一条长期记忆", mapOf("id" to prop("string", "记忆 ID")), listOf("id")))
            add(toolDef("compact_context", "主动压缩较早的对话上下文", emptyMap()))
            add(toolDef("get_system_info", "获取本机操作系统、工作区与时间信息", emptyMap()))
            add(toolDef("list_dir", "列出目录中的文件与子文件夹", mapOf("path" to prop("string", "目录路径，留空默认为工作区"))))
            add(toolDef("read_file", "读取本地文本文件（支持行范围）", mapOf(
                "path" to prop("string", "文件路径（相对工作区或绝对路径）"),
                "startLine" to prop("integer", "起始行（1开始）"),
                "endLine" to prop("integer", "结束行（含）")
            ), listOf("path")))
            add(toolDef("search_files", "在指定目录按文件名或内容关键词搜索（最多50条）", mapOf(
                "query" to prop("string", "搜索关键词"),
                "path" to prop("string", "目录路径，留空默认工作区")
            ), listOf("query")))
            add(toolDef("write_file", "写入或创建本地文本文件", mapOf(
                "path" to prop("string", "文件路径"),
                "content" to prop("string", "文件内容")
            ), listOf("path", "content")))
            add(toolDef("edit_file", "精确替换文件中的目标文本", mapOf(
                "path" to prop("string", "文件路径"),
                "target" to prop("string", "要替换的原文"),
                "replacement" to prop("string", "替换后的内容")
            ), listOf("path", "target", "replacement")))
            add(toolDef("open_path_or_url", "用系统默认程序打开文件/目录或浏览器打开 URL", mapOf(
                "target" to prop("string", "本地路径或 http/https URL")
            ), listOf("target")))
            add(toolDef("run_shell", "在工作区执行系统终端命令（Windows 使用 PowerShell，20秒超时）", mapOf(
                "command" to prop("string", "命令行内容")
            ), listOf("command")))
        }
    }

    private fun str(args: JsonObject, key: String): String =
        (args[key] as? JsonPrimitive)?.content.orEmpty()

    private fun intArg(args: JsonObject, key: String, default: Int): Int =
        (args[key] as? JsonPrimitive)?.intOrNull ?: default

    private fun boolArg(args: JsonObject, key: String, default: Boolean): Boolean =
        (args[key] as? JsonPrimitive)?.booleanOrNull ?: default

    private fun bound(text: String): String =
        if (text.length <= MAX_OUTPUT_CHARS) text else text.take(MAX_OUTPUT_CHARS) + "\n...(已截断，共 ${text.length} 字符)"

    fun execute(toolName: String, args: JsonObject): DesktopToolResult = runCatching {
        when (toolName) {
            "list_courses" -> execListCourses()
            "upsert_course" -> execUpsertCourse(args)
            "delete_course" -> execDeleteCourse(str(args, "name"))
            "check_schedule_conflicts" -> execCheckConflicts()
            "list_tasks" -> execListTasks(boolArg(args, "includeCompleted", true))
            "upsert_task" -> execUpsertTask(args)
            "toggle_task" -> execToggleTask(str(args, "title"), boolArg(args, "completed", true))
            "delete_task" -> execDeleteTask(str(args, "title"))
            "manage_day_swap" -> execManageDaySwap(args)
            "get_sync_status" -> DesktopToolResult(true, "获取同步状态", getSyncStatusSummary())
            "save_memory" -> execSaveMemory(str(args, "content"), str(args, "tag").ifBlank { "偏好" })
            "search_memory" -> execSearchMemory(str(args, "query"))
            "delete_memory" -> execDeleteMemory(str(args, "id"))
            "compact_context" -> DesktopToolResult(true, "请求压缩上下文", "将压缩较早的对话记录", compactRequested = true)
            "get_system_info" -> execSystemInfo()
            "list_dir" -> execListDir(str(args, "path"))
            "read_file" -> execReadFile(str(args, "path"), intArg(args, "startLine", 1), intArg(args, "endLine", 250))
            "search_files" -> execSearchFiles(str(args, "query"), str(args, "path"))
            "write_file" -> execWriteFile(str(args, "path"), str(args, "content"))
            "edit_file" -> execEditFile(str(args, "path"), str(args, "target"), str(args, "replacement"))
            "open_path_or_url" -> execOpenTarget(str(args, "target"))
            "run_shell" -> execRunShell(str(args, "command"))
            else -> DesktopToolResult(false, "未知工具：$toolName", "不支持的工具：$toolName")
        }
    }.getOrElse { ex ->
        DesktopToolResult(false, "执行失败：${ex.message}", ex.message ?: "未知错误")
    }

    private fun execListCourses(): DesktopToolResult {
        val snap = getSnapshot()
        if (snap.courses.isEmpty()) return DesktopToolResult(true, "共 0 门课程", "当前学期暂无课程")
        val lines = snap.courses.map { c ->
            val slots = c.sessions.joinToString("，") {
                "${SyncWeekMask.weekdayLabel(it.dayOfWeek)}${it.startSection}-${it.endSection}节(${SyncWeekMask.formatWeeks(it.weeksMask)})"
            }.ifBlank { "未排课" }
            "- ${c.name} | 教师:${c.teacher.ifBlank { "-" }} | 地点:${c.location.ifBlank { "-" }} | $slots"
        }
        return DesktopToolResult(true, "列出 ${snap.courses.size} 门课程", bound(lines.joinToString("\n")))
    }

    private fun execUpsertCourse(args: JsonObject): DesktopToolResult {
        val name = str(args, "name").trim()
        require(name.isNotEmpty()) { "课程名不能为空" }
        val snap = getSnapshot()
        val norm = SyncKeyGenerator.normalize(name)
        val existing = snap.courses.firstOrNull { SyncKeyGenerator.normalize(it.name) == norm }
        val day = intArg(args, "dayOfWeek", -1)
        val newSession = if (day in 1..7) {
            val s = intArg(args, "startSection", 1).coerceAtLeast(1)
            val e = intArg(args, "endSection", s).coerceAtLeast(s)
            val sw = intArg(args, "startWeek", 1).coerceIn(1, 40)
            val ew = intArg(args, "endWeek", 16).coerceIn(sw, 40)
            val mask = SyncWeekMask.fromRange(sw, ew, boolArg(args, "oddOnly", false), boolArg(args, "evenOnly", false))
            SyncSession(day, s, e, null, null, mask)
        } else null

        val teacher = str(args, "teacher").ifBlank { existing?.teacher.orEmpty() }
        val location = str(args, "location").ifBlank { existing?.location.orEmpty() }
        val note = str(args, "note").ifBlank { existing?.note.orEmpty() }
        val updatedCourse = if (existing != null) {
            existing.copy(
                teacher = teacher,
                location = location,
                note = note,
                sessions = if (newSession != null) (existing.sessions + newSession).distinct() else existing.sessions
            )
        } else {
            val palette = listOf("#5B8FB9", "#65A88D", "#E09F5A", "#9E7BB5", "#D97B7B", "#52A8A8")
            SyncCourse(
                syncKey = SyncKeyGenerator.courseKey(name, teacher),
                name = name,
                teacher = teacher,
                location = location,
                colorHex = palette[snap.courses.size % palette.size],
                note = note,
                isUnscheduled = newSession == null,
                sessions = listOfNotNull(newSession)
            )
        }
        val nextCourses = snap.courses.filterNot { SyncKeyGenerator.normalize(it.name) == norm } + updatedCourse
        updateSnapshot(snap.copy(courses = nextCourses, exportedAtMillis = System.currentTimeMillis()))
        val cols = SyncConflictEngine.detectScheduleCollisions(nextCourses)
        val colNote = if (cols.isNotEmpty()) "\n⚠️ 检测到冲突：${cols.joinToString("；") { "${it.courseAName} vs ${it.courseBName} (${SyncWeekMask.weekdayLabel(it.dayOfWeek)} ${it.overlapSections} ${it.overlapWeeks})" }}" else ""
        return DesktopToolResult(true, "已保存课程「$name」", "已保存课程「$name」$colNote")
    }

    private fun execDeleteCourse(rawName: String): DesktopToolResult {
        val norm = SyncKeyGenerator.normalize(rawName)
        val snap = getSnapshot()
        val next = snap.courses.filterNot { SyncKeyGenerator.normalize(it.name) == norm }
        if (next.size == snap.courses.size) return DesktopToolResult(false, "未找到课程", "未找到课程「$rawName」")
        updateSnapshot(snap.copy(courses = next, exportedAtMillis = System.currentTimeMillis()))
        return DesktopToolResult(true, "已删除课程「$rawName」", "已删除课程「$rawName」")
    }

    private fun execCheckConflicts(): DesktopToolResult {
        val cols = SyncConflictEngine.detectScheduleCollisions(getSnapshot().courses)
        return if (cols.isEmpty()) {
            DesktopToolResult(true, "无时间冲突", "当前课表没有检测到任何排课时间冲突。")
        } else {
            val text = cols.joinToString("\n") {
                "- ${it.courseAName} ↔ ${it.courseBName}：${SyncWeekMask.weekdayLabel(it.dayOfWeek)} ${it.overlapSections} (${it.overlapWeeks})"
            }
            DesktopToolResult(true, "发现 ${cols.size} 处冲突", text)
        }
    }

    private fun execListTasks(includeCompleted: Boolean): DesktopToolResult {
        val list = getSnapshot().tasks.filter { includeCompleted || !it.completed }
        if (list.isEmpty()) return DesktopToolResult(true, "共 0 条待办", "当前没有待办")
        val text = list.joinToString("\n") {
            "[${if (it.completed) "x" else " "}] ${it.title} (${it.courseName ?: "通用"} · ${it.triggerPhase})"
        }
        return DesktopToolResult(true, "列出 ${list.size} 条待办", bound(text))
    }

    private fun execUpsertTask(args: JsonObject): DesktopToolResult {
        val title = str(args, "title").trim()
        require(title.isNotEmpty()) { "待办标题不能为空" }
        val courseName = str(args, "courseName").trim().takeIf { it.isNotEmpty() }
        val phase = str(args, "triggerPhase").uppercase().takeIf { it == "PRE_CLASS" || it == "POST_CLASS" } ?: "POST_CLASS"
        val remindNext = boolArg(args, "remindBeforeNextClass", true)
        val snap = getSnapshot()
        val task = SyncTask(
            syncKey = SyncKeyGenerator.taskKey(title, courseName, System.currentTimeMillis()),
            courseName = courseName,
            title = title,
            triggerPhase = phase,
            remindBeforeNextClass = remindNext
        )
        updateSnapshot(snap.copy(tasks = listOf(task) + snap.tasks, exportedAtMillis = System.currentTimeMillis()))
        return DesktopToolResult(true, "已添加待办「$title」", "已添加待办「$title」")
    }

    private fun execToggleTask(keyword: String, completed: Boolean): DesktopToolResult {
        val snap = getSnapshot()
        val norm = SyncKeyGenerator.normalize(keyword)
        var changed = false
        val next = snap.tasks.map { t ->
            if (!changed && SyncKeyGenerator.normalize(t.title).contains(norm)) {
                changed = true
                t.copy(completed = completed)
            } else t
        }
        if (!changed) return DesktopToolResult(false, "未找到待办", "未找到包含「$keyword」的待办")
        updateSnapshot(snap.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
        return DesktopToolResult(true, "已更新待办状态", "已将待办设为${if (completed) "已完成" else "未完成"}")
    }

    private fun execDeleteTask(keyword: String): DesktopToolResult {
        val snap = getSnapshot()
        val norm = SyncKeyGenerator.normalize(keyword)
        val idx = snap.tasks.indexOfFirst { SyncKeyGenerator.normalize(it.title).contains(norm) }
        if (idx < 0) return DesktopToolResult(false, "未找到待办", "未找到包含「$keyword」的待办")
        val removed = snap.tasks[idx]
        val next = snap.tasks.toMutableList().apply { removeAt(idx) }
        updateSnapshot(snap.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
        return DesktopToolResult(true, "已删除待办", "已删除待办「${removed.title}」")
    }

    private fun execManageDaySwap(args: JsonObject): DesktopToolResult {
        val date = LocalDate.parse(str(args, "date").trim())
        val mode = str(args, "mode").trim().uppercase()
        val snap = getSnapshot()
        val rest = snap.daySwaps.filterNot { it.dateEpochDay == date.toEpochDay() }
        val next = when (mode) {
            "DELETE" -> rest
            "HOLIDAY" -> rest + SyncDaySwap(date.toEpochDay(), "HOLIDAY", label = str(args, "label").ifBlank { "放假" })
            "USE_WEEKDAY" -> rest + SyncDaySwap(
                date.toEpochDay(), "USE_WEEKDAY",
                sourceDayOfWeek = intArg(args, "sourceDayOfWeek", 1).coerceIn(1, 7),
                label = str(args, "label").ifBlank { "调休补课" }
            )
            else -> error("mode 必须是 HOLIDAY / USE_WEEKDAY / DELETE")
        }
        updateSnapshot(snap.copy(daySwaps = next.sortedBy { it.dateEpochDay }, exportedAtMillis = System.currentTimeMillis()))
        return DesktopToolResult(true, "已更新 $date 放假/调休", "已设置 $date -> $mode")
    }

    private fun execSaveMemory(content: String, tag: String): DesktopToolResult {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "记忆内容不能为空" }
        val item = DesktopMemoryItem(content = clean, tag = tag)
        updateMemories(listOf(item) + getMemories())
        return DesktopToolResult(true, "已保存记忆", "已写入记忆 [${item.id}] ($tag): $clean")
    }

    private fun execSearchMemory(query: String): DesktopToolResult {
        val q = query.trim().lowercase()
        val hits = getMemories().filter {
            q.isEmpty() || it.content.lowercase().contains(q) || it.tag.lowercase().contains(q)
        }
        if (hits.isEmpty()) return DesktopToolResult(true, "无匹配记忆", "未找到相关记忆")
        return DesktopToolResult(true, "找到 ${hits.size} 条记忆", hits.joinToString("\n") { "[${it.id}] (${it.tag}) ${it.content}" })
    }

    private fun execDeleteMemory(id: String): DesktopToolResult {
        val cur = getMemories()
        val next = cur.filterNot { it.id == id.trim() }
        if (next.size == cur.size) return DesktopToolResult(false, "未找到记忆 ID", "未找到记忆 $id")
        updateMemories(next)
        return DesktopToolResult(true, "已删除记忆 $id", "已删除记忆 $id")
    }

    private fun execSystemInfo(): DesktopToolResult {
        val ws = getWorkspaceDir()
        val text = """
            操作系统: ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})
            Java 版本: ${System.getProperty("java.version")}
            工作区目录: ${ws.absolutePath}
            当前日期: ${LocalDate.now()}
        """.trimIndent()
        return DesktopToolResult(true, "读取本机信息", text)
    }

    private fun execListDir(rawPath: String): DesktopToolResult {
        val dir = if (rawPath.isBlank()) getWorkspaceDir() else DesktopToolRiskClassifier.resolveSafeFile(rawPath, getWorkspaceDir())
        if (!dir.exists() || !dir.isDirectory) return DesktopToolResult(false, "目录不存在", "目录不存在：${dir.absolutePath}")
        val entries = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
        val text = entries.take(150).joinToString("\n") { f ->
            if (f.isDirectory) "[DIR]  ${f.name}/" else "[FILE] ${f.name} (${f.length()} B)"
        }
        return DesktopToolResult(true, "列出 ${entries.size} 项", bound(text.ifBlank { "(空目录)" }))
    }

    private fun execReadFile(rawPath: String, startLine: Int, endLine: Int): DesktopToolResult {
        val file = DesktopToolRiskClassifier.resolveSafeFile(rawPath, getWorkspaceDir())
        if (!file.exists() || !file.isFile) return DesktopToolResult(false, "文件不存在", "文件不存在：${file.absolutePath}")
        val lines = file.readLines(Charsets.UTF_8)
        val s = startLine.coerceIn(1, lines.size.coerceAtLeast(1))
        val e = endLine.coerceIn(s, lines.size.coerceAtLeast(s))
        val body = if (lines.isEmpty()) "(空文件)" else (s..e).joinToString("\n") { idx -> "$idx: ${lines[idx - 1]}" }
        return DesktopToolResult(true, "读取 ${file.name} ($s-$e/${lines.size})", bound(body))
    }

    private fun execSearchFiles(query: String, rawPath: String): DesktopToolResult {
        val q = query.trim().lowercase()
        require(q.isNotEmpty()) { "搜索关键词不能为空" }
        val root = if (rawPath.isBlank()) getWorkspaceDir() else DesktopToolRiskClassifier.resolveSafeFile(rawPath, getWorkspaceDir())
        if (!root.exists() || !root.isDirectory) return DesktopToolResult(false, "目录不存在", "目录不存在：${root.absolutePath}")
        val hits = mutableListOf<String>()
        root.walkTopDown().maxDepth(5).forEach { f ->
            if (hits.size >= 50) return@forEach
            if (f.name.startsWith(".") && f != root) return@forEach
            if (f.isFile) {
                val rel = f.relativeToOrSelf(root).path
                if (f.name.lowercase().contains(q)) {
                    hits.add("[NAME] $rel")
                } else if (f.length() < 256_000) {
                    runCatching {
                        val content = f.readText(Charsets.UTF_8)
                        val lineIdx = content.lineSequence().indexOfFirst { it.lowercase().contains(q) }
                        if (lineIdx >= 0) hits.add("[LINE ${lineIdx + 1}] $rel")
                    }
                }
            }
        }
        return DesktopToolResult(true, "匹配 ${hits.size} 项", if (hits.isEmpty()) "未找到匹配「$query」的文件" else bound(hits.joinToString("\n")))
    }

    private fun execWriteFile(rawPath: String, content: String): DesktopToolResult {
        val file = DesktopToolRiskClassifier.resolveSafeFile(rawPath, getWorkspaceDir())
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
        return DesktopToolResult(true, "已写入 ${file.name}", "已成功写入 ${file.absolutePath}（${content.length} 字符）")
    }

    private fun execEditFile(rawPath: String, target: String, replacement: String): DesktopToolResult {
        val file = DesktopToolRiskClassifier.resolveSafeFile(rawPath, getWorkspaceDir())
        if (!file.exists() || !file.isFile) return DesktopToolResult(false, "文件不存在", "文件不存在：${file.absolutePath}")
        val text = file.readText(Charsets.UTF_8)
        if (!text.contains(target)) return DesktopToolResult(false, "未找到目标文本", "文件中未匹配到指定原文")
        val count = text.split(target).size - 1
        val updated = text.replace(target, replacement)
        file.writeText(updated, Charsets.UTF_8)
        return DesktopToolResult(true, "已替换 $count 处", "已在 ${file.absolutePath} 中完成 $count 处替换")
    }

    private fun execOpenTarget(target: String): DesktopToolResult {
        val clean = target.trim()
        require(clean.isNotEmpty()) { "路径或 URL 不能为空" }
        val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else error("当前环境不支持系统 Desktop 调用")
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            desktop.browse(URI(clean))
            return DesktopToolResult(true, "已打开链接", "已调用浏览器打开 $clean")
        }
        val f = DesktopToolRiskClassifier.resolveSafeFile(clean, getWorkspaceDir())
        if (!f.exists()) return DesktopToolResult(false, "路径不存在", "路径不存在：${f.absolutePath}")
        desktop.open(f)
        return DesktopToolResult(true, "已打开 ${f.name}", "已打开 ${f.absolutePath}")
    }

    private fun execRunShell(command: String): DesktopToolResult {
        val cmd = command.trim()
        require(cmd.isNotEmpty()) { "命令不能为空" }
        val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val procCmd = if (isWin) listOf("powershell.exe", "-NoProfile", "-Command", cmd) else listOf("sh", "-c", cmd)
        val proc = ProcessBuilder(procCmd)
            .directory(getWorkspaceDir().takeIf { it.exists() && it.isDirectory })
            .redirectErrorStream(true)
            .start()
        val finished = proc.waitFor(20, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return DesktopToolResult(false, "命令超时", "执行超过 20 秒已强制终止")
        }
        val output = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val code = proc.exitValue()
        return DesktopToolResult(
            ok = code == 0,
            summary = "退出码 $code",
            output = bound("exitCode=$code\n$output")
        )
    }
}
