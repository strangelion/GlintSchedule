package com.glintschedule.desktop.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

@Serializable
enum class AiReviewPolicy(val label: String, val desc: String) {
    AUTO_RISK("智能风险审查", "自动放行读取与常规课表写入；文件修改、删除与命令执行需确认"),
    MANUAL_ALL("全部手动审查", "每一次工具调用（含读取与课表修改）前均弹出审批卡片"),
    NONE_UNRESTRICTED("无审查模式", "完全跳过本地确认直接执行工具（高风险，请仅在可信环境使用）")
}

enum class ToolRiskLevel(val label: String) {
    READ_ONLY("只读"),
    SCHEDULE_WRITE("课表写入"),
    MODERATE_OS("中风险"),
    HIGH_RISK("高风险")
}

data class ToolRiskAssessment(
    val level: ToolRiskLevel,
    val reason: String,
    val requiresApproval: Boolean
)

object DesktopToolRiskClassifier {

    private val readOnlyTools = setOf(
        "list_courses", "check_schedule_conflicts", "list_tasks", "get_sync_status",
        "search_memory", "compact_context",
        "get_system_info", "list_dir", "read_file", "search_files"
    )

    private val scheduleWriteTools = setOf(
        "upsert_course", "upsert_task", "toggle_task", "manage_day_swap",
        "save_memory", "delete_memory"
    )

    private val dangerousShellTokens = listOf(
        "rm ", "rm\t", "rm-", "del ", "erase ", "rmdir", "remove-item",
        "format ", "diskpart", "shutdown", "restart-computer", "reboot",
        "reg ", "regedit", "set-itemproperty", "sudo ", "su ",
        "iex", "invoke-expression", "invoke-webrequest", "curl ", "wget ",
        "taskkill", "stop-process", "kill ", "chmod ", "chown ",
        "git push", "git reset --hard", "git clean", "net user", "sc delete",
        ">", ">>", "|", ";", "&&", "||", "`", "$("
    )

    private val benignReadCommands = listOf(
        "ls", "dir", "pwd", "get-location", "whoami", "hostname", "date", "get-date",
        "echo ", "write-output ", "git status", "git log", "git diff", "java -version", "python --version"
    )

    private val sensitivePathParts = listOf(
        ".ssh", ".gnupg", ".aws", ".kube", "windows\\system32", "c:\\windows",
        "/etc/", "/usr/", "/bin/", "/sbin/", "/system/", "appdata\\roaming\\microsoft"
    )

    fun classify(
        toolName: String,
        args: JsonObject,
        policy: AiReviewPolicy,
        workspaceDir: File
    ): ToolRiskAssessment {
        val (level, reason) = when {
            toolName in readOnlyTools -> ToolRiskLevel.READ_ONLY to "只读查询操作"
            toolName in scheduleWriteTools -> ToolRiskLevel.SCHEDULE_WRITE to "常规课表/待办/记忆更新"
            toolName == "delete_course" || toolName == "delete_task" ->
                ToolRiskLevel.MODERATE_OS to "将删除课表或待办条目"
            toolName == "open_path_or_url" ->
                ToolRiskLevel.MODERATE_OS to "将调用系统打开本地文件或外部链接"
            toolName == "write_file" || toolName == "edit_file" -> {
                val rawPath = (args["path"] as? JsonPrimitive)?.content.orEmpty()
                classifyFileWrite(rawPath, workspaceDir)
            }
            toolName == "run_shell" -> {
                val cmd = (args["command"] as? JsonPrimitive)?.content.orEmpty()
                classifyShellCommand(cmd)
            }
            else -> ToolRiskLevel.HIGH_RISK to "未知工具操作"
        }

        val requiresApproval = when (policy) {
            AiReviewPolicy.NONE_UNRESTRICTED -> false
            AiReviewPolicy.MANUAL_ALL -> true
            AiReviewPolicy.AUTO_RISK -> level == ToolRiskLevel.MODERATE_OS || level == ToolRiskLevel.HIGH_RISK
        }

        return ToolRiskAssessment(level = level, reason = reason, requiresApproval = requiresApproval)
    }

    private fun classifyFileWrite(rawPath: String, workspaceDir: File): Pair<ToolRiskLevel, String> {
        if (rawPath.isBlank()) return ToolRiskLevel.HIGH_RISK to "文件路径为空"
        val lower = rawPath.lowercase().replace('/', '\\')
        if (sensitivePathParts.any { lower.contains(it.replace('/', '\\')) }) {
            return ToolRiskLevel.HIGH_RISK to "目标路径位于敏感系统或凭证目录"
        }
        val target = resolveSafeFile(rawPath, workspaceDir)
        val wsCanonical = runCatching { workspaceDir.canonicalFile }.getOrDefault(workspaceDir.absoluteFile)
        val targetCanonical = runCatching { target.canonicalFile }.getOrDefault(target.absoluteFile)
        val insideWorkspace = targetCanonical.toPath().startsWith(wsCanonical.toPath())
        return if (insideWorkspace) {
            ToolRiskLevel.MODERATE_OS to "修改工作区内的文件：${target.name}"
        } else {
            ToolRiskLevel.HIGH_RISK to "写入工作区外部路径：${target.absolutePath}"
        }
    }

    private fun classifyShellCommand(command: String): Pair<ToolRiskLevel, String> {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return ToolRiskLevel.HIGH_RISK to "空命令"
        val lower = trimmed.lowercase()
        if (dangerousShellTokens.any { lower.contains(it) }) {
            return ToolRiskLevel.HIGH_RISK to "命令包含潜在破坏性指令、管道、重定向或提权/网络关键词"
        }
        if (benignReadCommands.any { lower == it.trim() || lower.startsWith(it) }) {
            return ToolRiskLevel.MODERATE_OS to "本地只读终端命令"
        }
        return ToolRiskLevel.HIGH_RISK to "未列入白名单的终端命令，请人工审查"
    }

    fun resolveSafeFile(rawPath: String, workspaceDir: File): File {
        val f = File(rawPath)
        return if (f.isAbsolute) f else File(workspaceDir, rawPath)
    }
}
