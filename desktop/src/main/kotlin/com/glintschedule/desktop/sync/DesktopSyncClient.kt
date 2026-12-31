package com.glintschedule.desktop.sync

import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncJsonCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object DesktopSyncClient {

    fun normalizeBaseUrl(raw: String): String {
        var cleaned = raw.trim().trimEnd('/')
        if (cleaned.endsWith("/mcp", ignoreCase = true)) {
            cleaned = cleaned.dropLast(4).trimEnd('/')
        }
        if (cleaned.endsWith("/sync/snapshot", ignoreCase = true)) {
            cleaned = cleaned.dropLast("/sync/snapshot".length).trimEnd('/')
        }
        if (cleaned.endsWith("/sync/apply", ignoreCase = true)) {
            cleaned = cleaned.dropLast("/sync/apply".length).trimEnd('/')
        }
        if (!cleaned.startsWith("http://", ignoreCase = true) && !cleaned.startsWith("https://", ignoreCase = true)) {
            cleaned = "http://$cleaned"
        }
        return cleaned
    }

    suspend fun pullFromPhone(
        rawUrl: String,
        token: String,
        deviceId: String,
        deviceName: String
    ): Result<GlintSyncSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(rawUrl)
            val url = URL("$base/sync/snapshot")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 25_000
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("X-Glint-Device-Id", deviceId)
                setRequestProperty("X-Glint-Client", deviceName)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                error("HTTP $code：${body.ifBlank { "拉取失败，请在手机端确认已开启局域网 MCP 且同意配对" }}")
            }
            SyncJsonCodec.decodeAny(body, fallbackDeviceId = "phone", fallbackDeviceName = "Android 手机").getOrThrow()
        }
    }

    suspend fun pushToPhone(
        rawUrl: String,
        token: String,
        deviceId: String,
        deviceName: String,
        snapshot: GlintSyncSnapshot
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(rawUrl)
            val url = URL("$base/sync/apply")
            val payload = SyncJsonCodec.encode(snapshot).toByteArray(Charsets.UTF_8)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 60_000 // Allow user time to tap approve on phone
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("X-Glint-Device-Id", deviceId)
                setRequestProperty("X-Glint-Client", deviceName)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(payload.size)
            }
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                error("HTTP $code：${body.ifBlank { "回写失败，请检查手机端是否处于只读模式或拒绝了审批" }}")
            }
            "已成功回写合并数据到手机端"
        }
    }

    suspend fun importFromFile(file: File): Result<GlintSyncSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            SyncJsonCodec.decodeAny(raw, fallbackDeviceId = "file", fallbackDeviceName = file.name).getOrThrow()
        }
    }

    suspend fun exportToFile(file: File, snapshot: GlintSyncSnapshot): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            file.parentFile?.mkdirs()
            val encoded = SyncJsonCodec.encode(snapshot)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
