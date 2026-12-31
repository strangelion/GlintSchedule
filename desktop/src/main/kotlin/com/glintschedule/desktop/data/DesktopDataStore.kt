package com.glintschedule.desktop.data

import com.glintschedule.desktop.ai.AiReviewPolicy
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncJsonCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetAddress
import java.util.UUID

@Serializable
enum class DesktopAiProvider(val label: String, val defaultBaseUrl: String) {
    OPENAI("OpenAI 兼容 (o/)", "https://api.deepseek.com/v1"),
    ANTHROPIC("Anthropic 兼容 (a/)", "https://api.anthropic.com/v1")
}

@Serializable
enum class DesktopWindowEffect(val label: String) {
    NONE("无"),
    ACRYLIC("亚克力"),
    MICA("Mica"),
    MICA_ALT("Mica Alt"),
    LIQUID_GLASS("液态玻璃")
}

@Serializable
enum class DesktopGlassStyle(val label: String) {
    CLEAR_DROPLET("清透水滴"),
    STANDARD_LIQUID("标准液态"),
    FROSTED_JELLY("柔雾凝脂"),
    PRISM_RAINBOW("流光棱镜")
}

@Serializable
data class DesktopSettings(
    val darkTheme: Boolean = false,
    val windowEffect: DesktopWindowEffect = DesktopWindowEffect.LIQUID_GLASS,
    val glassStyle: DesktopGlassStyle = DesktopGlassStyle.STANDARD_LIQUID,
    val deviceId: String = "desktop-${UUID.randomUUID().toString().take(8)}",
    val deviceName: String = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC"),
    val aiProvider: DesktopAiProvider = DesktopAiProvider.OPENAI,
    val aiBaseUrl: String = DesktopAiProvider.OPENAI.defaultBaseUrl,
    val aiApiKey: String = "",
    val aiModel: String = "deepseek-chat",
    val reviewPolicy: AiReviewPolicy = AiReviewPolicy.AUTO_RISK,
    val agentWorkspaceDir: String = System.getProperty("user.home").orEmpty(),
    val phoneSyncUrl: String = "http://192.168.1.100:18765",
    val phoneSyncToken: String = "",
    val sharedSyncFilePath: String = ""
)

@Serializable
data class DesktopMemoryItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val content: String,
    val tag: String = "偏好",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class DesktopChatMessage(
    val id: String = UUID.randomUUID().toString().take(8),
    val role: String, // user / assistant / tool
    val text: String = "",
    val toolCallsJson: String? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val reasoningContent: String? = null,
    val traceOk: Boolean = true,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Serializable
data class DesktopSessionState(
    val rollingSummary: String = "",
    val messages: List<DesktopChatMessage> = emptyList()
)

class DesktopDataStore(
    val baseDir: File = defaultDataDir()
) {
    companion object {
        fun defaultDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home").orEmpty()
            return when {
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: "$home\\AppData\\Roaming"
                    File(appData, "GlintSchedule")
                }
                os.contains("mac") -> File(home, "Library/Application Support/GlintSchedule")
                else -> {
                    val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share"
                    File(xdg, "glintschedule")
                }
            }
        }
    }

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scheduleFile get() = File(baseDir, "schedule.json")
    private val settingsFile get() = File(baseDir, "settings.json")
    private val memoriesFile get() = File(baseDir, "ai_memories.json")
    private val sessionFile get() = File(baseDir, "ai_sessions.json")

    init {
        if (!baseDir.exists()) baseDir.mkdirs()
    }

    private fun atomicWrite(file: File, content: String) {
        if (!baseDir.exists()) baseDir.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun loadSettings(): DesktopSettings {
        if (!settingsFile.exists()) return DesktopSettings().also(::saveSettings)
        return runCatching {
            json.decodeFromString<DesktopSettings>(settingsFile.readText(Charsets.UTF_8))
        }.getOrElse { DesktopSettings() }
    }

    fun saveSettings(settings: DesktopSettings) {
        atomicWrite(settingsFile, json.encodeToString(settings))
    }

    fun loadSnapshot(settings: DesktopSettings = loadSettings()): GlintSyncSnapshot {
        if (!scheduleFile.exists()) {
            return GlintSyncSnapshot(
                deviceId = settings.deviceId,
                deviceName = settings.deviceName
            ).also(::saveSnapshot)
        }
        return runCatching {
            SyncJsonCodec.decodeAny(
                scheduleFile.readText(Charsets.UTF_8),
                fallbackDeviceId = settings.deviceId,
                fallbackDeviceName = settings.deviceName
            ).getOrThrow()
        }.getOrElse {
            GlintSyncSnapshot(deviceId = settings.deviceId, deviceName = settings.deviceName)
        }
    }

    fun saveSnapshot(snapshot: GlintSyncSnapshot) {
        atomicWrite(scheduleFile, SyncJsonCodec.encode(snapshot))
    }

    fun loadMemories(): List<DesktopMemoryItem> {
        if (!memoriesFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DesktopMemoryItem>>(memoriesFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun saveMemories(items: List<DesktopMemoryItem>) {
        atomicWrite(memoriesFile, json.encodeToString(items))
    }

    fun loadSession(): DesktopSessionState {
        if (!sessionFile.exists()) return DesktopSessionState()
        return runCatching {
            json.decodeFromString<DesktopSessionState>(sessionFile.readText(Charsets.UTF_8))
        }.getOrDefault(DesktopSessionState())
    }

    fun saveSession(session: DesktopSessionState) {
        val capped = if (session.messages.size > 80) {
            session.copy(messages = session.messages.takeLast(80))
        } else session
        atomicWrite(sessionFile, json.encodeToString(capped))
    }
}
