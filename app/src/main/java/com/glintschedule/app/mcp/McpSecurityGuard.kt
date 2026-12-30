package com.glintschedule.app.mcp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong

data class McpAuditEntry(
    val id: Long,
    val timestampMs: Long,
    val clientIp: String,
    val method: String,
    val toolName: String?,
    val allowed: Boolean,
    val reason: String
)

data class BannedIpEntry(
    val ip: String,
    val bannedUntilMs: Long
)

/**
 * Pure-Kotlin security guard protecting the LAN MCP HTTP server against:
 * - Public/non-LAN source IPs (RFC1918 + loopback allowlist)
 * - DNS Rebinding (strict Host header validation)
 * - Browser CSRF / LAN drive-by scanning (strict Origin header validation)
 * - Timing attacks & URL token leakage (constant-time Bearer header comparison; query tokens rejected)
 * - Brute-force auth guessing (5 consecutive failures -> 15 min IP ban)
 * - Request flooding / abuse (sliding-window per-IP rate limiting: 60 req/min, 20 write/min)
 * - Zero-visibility intrusion attempts (in-memory ring buffer audit log of last 30 requests)
 */
class McpSecurityGuard(
    private val maxAuthFailures: Int = 5,
    private val banDurationMs: Long = 15L * 60L * 1000L,
    private val maxRequestsPerMinute: Int = 60,
    private val maxWritesPerMinute: Int = 20,
    private val maxAuditEntries: Int = 30
) {
    private val lock = Any()
    private val failureCounts = HashMap<String, Int>()
    private val bannedIps = HashMap<String, Long>()
    private val requestTimestamps = HashMap<String, ArrayDeque<Long>>()
    private val writeTimestamps = HashMap<String, ArrayDeque<Long>>()
    private val auditBuffer = ArrayDeque<McpAuditEntry>()
    private val nextAuditId = AtomicLong(1L)

    private val _auditLogs = MutableStateFlow<List<McpAuditEntry>>(emptyList())
    val auditLogs: StateFlow<List<McpAuditEntry>> = _auditLogs.asStateFlow()

    private val _bannedSnapshot = MutableStateFlow<List<BannedIpEntry>>(emptyList())
    val bannedSnapshot: StateFlow<List<BannedIpEntry>> = _bannedSnapshot.asStateFlow()

    fun normalizeIp(rawIp: String): String {
        val trimmed = rawIp.trim().removePrefix("/").removePrefix("[").removeSuffix("]")
        val zoneStripped = trimmed.substringBefore('%')
        return if (zoneStripped.startsWith("::ffff:", ignoreCase = true)) {
            zoneStripped.substring(7)
        } else {
            zoneStripped
        }
    }

    /**
     * Strictly allows only loopback (127/8, ::1) and RFC1918 private LAN ranges
     * (10/8, 172.16/12, 192.168/16).
     */
    fun isAllowedLanIp(rawIp: String): Boolean {
        val ip = normalizeIp(rawIp)
        if (ip == "::1" || ip == "0:0:0:0:0:0:0:1") return true
        val parts = ip.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { p -> p.toIntOrNull()?.takeIf { it in 0..255 } ?: return false }
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 127 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            else -> false
        }
    }

    /**
     * Anti-DNS-Rebinding guard: Host header must match localhost, loopback, or one of
     * the device's active LAN IPv4 addresses (optionally with :expectedPort).
     */
    fun isValidHostHeader(
        hostHeader: String?,
        expectedPort: Int,
        allowedLanHosts: Set<String>
    ): Boolean {
        val raw = hostHeader?.trim()?.lowercase() ?: return false
        if (raw.isEmpty() || raw.contains(' ') || raw.contains('@') || raw.contains('/')) return false

        val hostOnly: String
        val portPart: Int?
        if (raw.startsWith("[")) {
            val closeIdx = raw.indexOf(']')
            if (closeIdx <= 1) return false
            hostOnly = raw.substring(1, closeIdx)
            val rest = raw.substring(closeIdx + 1)
            portPart = when {
                rest.isEmpty() -> null
                rest.startsWith(":") -> rest.substring(1).toIntOrNull() ?: return false
                else -> return false
            }
        } else {
            val colonIdx = raw.lastIndexOf(':')
            if (colonIdx > 0 && raw.indexOf(':') == colonIdx) {
                hostOnly = raw.substring(0, colonIdx)
                portPart = raw.substring(colonIdx + 1).toIntOrNull() ?: return false
            } else {
                hostOnly = raw
                portPart = null
            }
        }

        if (portPart != null && portPart != expectedPort) return false
        val allowed = buildSet {
            add("localhost")
            add("127.0.0.1")
            add("::1")
            add("0:0:0:0:0:0:0:1")
            allowedLanHosts.forEach { add(normalizeIp(it).lowercase()) }
        }
        return hostOnly in allowed
    }

    /**
     * Anti-CSRF guard: native MCP clients omit Origin (allowed).
     * If a browser attaches Origin, only same-LAN / loopback origins are accepted.
     */
    fun isAllowedOriginHeader(originHeader: String?, allowedLanHosts: Set<String>): Boolean {
        val raw = originHeader?.trim()
        if (raw.isNullOrEmpty()) return true
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") return true
        val normalized = normalizeIp(host).lowercase()
        return allowedLanHosts.any { normalizeIp(it).lowercase() == normalized }
    }

    /** Rejects any token passed via URL query string to prevent history/log leakage. */
    fun hasForbiddenQueryToken(queryString: String?): Boolean {
        if (queryString.isNullOrBlank()) return false
        val lower = queryString.lowercase()
        return lower.split('&').any { pair ->
            val key = pair.substringBefore('=').trim()
            key == "token" || key == "access_token" || key == "api_key" || key == "apikey" || key == "key" || key == "auth"
        }
    }

    /** Constant-time Bearer token comparison to prevent timing side-channels. */
    fun verifyBearerToken(authHeader: String?, expectedToken: String): Boolean {
        if (expectedToken.length < 16) return false
        if (authHeader.isNullOrBlank()) return false
        val parts = authHeader.trim().split(' ', limit = 2)
        if (parts.size != 2 || !parts[0].equals("Bearer", ignoreCase = true)) return false
        val presented = parts[1].trim()
        if (presented.isEmpty()) return false
        return MessageDigest.isEqual(
            presented.toByteArray(Charsets.UTF_8),
            expectedToken.toByteArray(Charsets.UTF_8)
        )
    }

    fun isBanned(rawIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val ip = normalizeIp(rawIp)
        synchronized(lock) {
            pruneExpiredBansLocked(nowMs)
            val until = bannedIps[ip] ?: return false
            return until > nowMs
        }
    }

    /** Records an auth failure; returns true if this failure triggered a new IP ban. */
    fun recordAuthFailure(rawIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val ip = normalizeIp(rawIp)
        synchronized(lock) {
            pruneExpiredBansLocked(nowMs)
            val count = (failureCounts[ip] ?: 0) + 1
            if (count >= maxAuthFailures) {
                failureCounts.remove(ip)
                bannedIps[ip] = nowMs + banDurationMs
                publishBannedLocked(nowMs)
                return true
            }
            failureCounts[ip] = count
            return false
        }
    }

    fun recordAuthSuccess(rawIp: String) {
        val ip = normalizeIp(rawIp)
        synchronized(lock) {
            failureCounts.remove(ip)
        }
    }

    fun unbanIp(rawIp: String, nowMs: Long = System.currentTimeMillis()) {
        val ip = normalizeIp(rawIp)
        synchronized(lock) {
            bannedIps.remove(ip)
            failureCounts.remove(ip)
            publishBannedLocked(nowMs)
        }
    }

    fun unbanAll(nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            bannedIps.clear()
            failureCounts.clear()
            publishBannedLocked(nowMs)
        }
    }

    /**
     * Sliding 60-second window rate limiter.
     * Returns true if allowed, false if client exceeded rate limit (HTTP 429).
     */
    fun checkRateLimit(
        rawIp: String,
        isWrite: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val ip = normalizeIp(rawIp)
        val cutoff = nowMs - 60_000L
        synchronized(lock) {
            val reqDeque = requestTimestamps.getOrPut(ip) { ArrayDeque() }
            while (reqDeque.isNotEmpty() && reqDeque.first() < cutoff) reqDeque.removeFirst()
            if (reqDeque.size >= maxRequestsPerMinute) return false

            if (isWrite) {
                val writeDeque = writeTimestamps.getOrPut(ip) { ArrayDeque() }
                while (writeDeque.isNotEmpty() && writeDeque.first() < cutoff) writeDeque.removeFirst()
                if (writeDeque.size >= maxWritesPerMinute) return false
                writeDeque.addLast(nowMs)
            }

            reqDeque.addLast(nowMs)
            return true
        }
    }

    fun recordAudit(
        rawIp: String,
        method: String,
        toolName: String?,
        allowed: Boolean,
        reason: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val entry = McpAuditEntry(
            id = nextAuditId.getAndIncrement(),
            timestampMs = nowMs,
            clientIp = normalizeIp(rawIp),
            method = method.take(48),
            toolName = toolName?.take(48),
            allowed = allowed,
            reason = reason.take(120)
        )
        synchronized(lock) {
            auditBuffer.addFirst(entry)
            while (auditBuffer.size > maxAuditEntries) auditBuffer.removeLast()
            _auditLogs.value = auditBuffer.toList()
        }
    }

    fun clearAuditLogs() {
        synchronized(lock) {
            auditBuffer.clear()
            _auditLogs.value = emptyList()
        }
    }

    fun getBannedIps(nowMs: Long = System.currentTimeMillis()): List<BannedIpEntry> {
        synchronized(lock) {
            pruneExpiredBansLocked(nowMs)
            return bannedIps.entries
                .map { BannedIpEntry(it.key, it.value) }
                .sortedByDescending { it.bannedUntilMs }
        }
    }

    private fun pruneExpiredBansLocked(nowMs: Long) {
        val iter = bannedIps.entries.iterator()
        var changed = false
        while (iter.hasNext()) {
            if (iter.next().value <= nowMs) {
                iter.remove()
                changed = true
            }
        }
        if (changed) publishBannedLocked(nowMs)
    }

    private fun publishBannedLocked(nowMs: Long) {
        _bannedSnapshot.value = bannedIps.entries
            .filter { it.value > nowMs }
            .map { BannedIpEntry(it.key, it.value) }
            .sortedByDescending { it.bannedUntilMs }
    }
}
