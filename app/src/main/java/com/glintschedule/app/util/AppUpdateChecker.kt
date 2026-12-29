package com.glintschedule.app.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseTitle: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val releasePageUrl: String
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class NoReleaseYet(val repoUrl: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    const val DEFAULT_GITHUB_REPO = "strangelion/GlintSchedule"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Compares semantic-like version strings (e.g., "v1.4.0" vs "1.3.0").
     * Returns > 0 if [latest] is newer than [current], 0 if equal, < 0 if older.
     */
    fun compareVersions(latest: String, current: String): Int {
        val lParts = normalizeVersionParts(latest)
        val cParts = normalizeVersionParts(current)
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l != c) return l.compareTo(c)
        }
        return 0
    }

    private fun normalizeVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split('.').map { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    suspend fun checkLatestRelease(
        currentVersion: String,
        repoSlug: String = DEFAULT_GITHUB_REPO
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().trim('/')
        val apiUrl = "https://api.github.com/repos/$cleanSlug/releases/latest"
        val releasesPageFallback = "https://github.com/$cleanSlug/releases"

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GlintSchedule-Android")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.NoReleaseYet(releasesPageFallback)
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("服务器返回状态码 $code，请稍后重试")
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = json.parseToJsonElement(body).jsonObject
            val tagName = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tagName.isBlank()) {
                return@withContext UpdateCheckResult.NoReleaseYet(releasesPageFallback)
            }

            val releaseName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { tagName }
            val releaseNotes = obj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { "查看发布页了解详细更新内容" }
            val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { releasesPageFallback }

            var releaseApkUrl: String? = null
            var anyApkUrl: String? = null
            val assets = obj["assets"] as? JsonArray
            assets?.forEach { el ->
                val asset = el as? JsonObject ?: return@forEach
                val name = asset["name"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val dl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.endsWith(".apk") && dl.startsWith("http")) {
                    if (anyApkUrl == null) anyApkUrl = dl
                    if (name.contains("release") && releaseApkUrl == null) releaseApkUrl = dl
                }
            }
            val downloadUrl = releaseApkUrl ?: anyApkUrl ?: htmlUrl

            if (compareVersions(tagName, currentVersion) > 0) {
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = tagName,
                    releaseTitle = releaseName,
                    releaseNotes = releaseNotes,
                    downloadUrl = downloadUrl,
                    releasePageUrl = htmlUrl
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion = currentVersion)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("检查更新失败：${e.localizedMessage ?: "网络不可用"}")
        } finally {
            conn?.disconnect()
        }
    }
}
