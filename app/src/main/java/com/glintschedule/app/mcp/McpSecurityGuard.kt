package com.glintschedule.app.mcp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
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

data class DeviceFingerprintInfo(
    val fingerprint: String,
    val macAddress: String?,
    val macSource: String,
    val normalizedIp: String
)

/**
 * Pure-Kotlin security guard protecting the LAN/IPv6 MCP HTTP server against:
 * - Unauthorized source IPs (RFC1918 + loopback + IPv6 loopback/ULA/link-local/same-/64 subnet)
 * - DNS Rebinding (strict IPv4/IPv6 Host header validation)
 * - Browser CSRF / LAN drive-by scanning (strict Origin header validation)
 * - Timing attacks & URL token leakage (constant-time Bearer comparison; query tokens rejected)
 * - Brute-force auth guessing (5 consecutive failures -> 15 min IP ban)
 * - Request flooding / abuse (sliding-window per-IP rate limiting: 60 req/min, 20 write/min)
 * - Device spoofing / rogue clients (EUI-64 MAC / ARP lookup + SHA-256 device fingerprint)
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

    /** Parse numeric IPv4 or IPv6 literal without triggering DNS resolution. */
    fun parseNumericIp(rawIp: String): InetAddress? {
        val ip = normalizeIp(rawIp)
        if (ip.isEmpty()) return null
        val isV4Literal = ip.all { it.isDigit() || it == '.' }
        val isV6Literal = ip.contains(':') && ip.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
        if (!isV4Literal && !isV6Literal) return null
        return runCatching { InetAddress.getByName(ip) }.getOrNull()
    }

    /** Canonical string form for IPv4/IPv6 literal comparison (handles compressed IPv6). */
    fun canonicalIpString(rawIp: String): String? {
        val addr = parseNumericIp(rawIp) ?: return null
        return when (addr) {
            is Inet4Address -> addr.hostAddress
            is Inet6Address -> {
                val b = addr.address
                // Map IPv4-mapped IPv6 (::ffff:a.b.c.d) to dotted IPv4
                if (isIpv4MappedBytes(b)) {
                    "${b[12].toInt() and 0xFF}.${b[13].toInt() and 0xFF}.${b[14].toInt() and 0xFF}.${b[15].toInt() and 0xFF}"
                } else {
                    (0 until 8).joinToString(":") { i ->
                        val hi = b[i * 2].toInt() and 0xFF
                        val lo = b[i * 2 + 1].toInt() and 0xFF
                        ((hi shl 8) or lo).toString(16)
                    }
                }
            }
            else -> normalizeIp(rawIp).lowercase()
        }
    }

    /** Returns the first 64 bits of an IPv6 address as 4 normalized hex groups, e.g. "2408:821b:53a0:3dd0". */
    fun extractIpv6Prefix64(rawIp: String): String? {
        val addr = parseNumericIp(rawIp) as? Inet6Address ?: return null
        val b = addr.address
        if (isIpv4MappedBytes(b)) return null
        return (0 until 4).joinToString(":") { i ->
            val hi = b[i * 2].toInt() and 0xFF
            val lo = b[i * 2 + 1].toInt() and 0xFF
            ((hi shl 8) or lo).toString(16)
        }
    }

    /**
     * Extracts the IEEE 802 48-bit MAC address from an EUI-64 SLAAC IPv6 address (RFC 4291).
     * Returns uppercase colon-separated format (e.g., "62:CC:AB:AE:B7:F4") or null for privacy/non-EUI-64 addresses.
     */
    fun extractEui64MacFromIpv6(rawIp: String): String? {
        val addr = parseNumericIp(rawIp) as? Inet6Address ?: return null
        val b = addr.address
        if (isIpv4MappedBytes(b)) return null
        if ((b[11].toInt() and 0xFF) != 0xFF || (b[12].toInt() and 0xFF) != 0xFE) return null
        val macBytes = byteArrayOf(
            (b[8].toInt() xor 0x02).toByte(),
            b[9],
            b[10],
            b[13],
            b[14],
            b[15]
        )
        return macBytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }

    /**
     * Best-effort lookup in /proc/net/arp. Works on older/custom ROMs; on Android 11-16
     * SELinux blocks /proc/net/arp so this cleanly returns null (never fabricates a MAC).
     */
    fun tryResolveSystemArpMac(rawIp: String): String? {
        val target = normalizeIp(rawIp)
        if (!target.contains('.')) return null
        return runCatching {
            val file = File("/proc/net/arp")
            if (!file.canRead()) return null
            file.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4 && cols[0] == target) {
                        val mac = cols[3].uppercase()
                        if (mac.matches(Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")) && mac != "00:00:00:00:00:00") {
                            return@runCatching mac
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    /**
     * Builds a deterministic SHA-256 device fingerprint (e.g., "FP-A1B2:C3D4:E5F6").
     * Uses real MAC (EUI-64 or ARP) when available; otherwise binds to IP + client ID + User-Agent
     * and reports the exact MAC availability source transparently.
     */
    fun computeDeviceFingerprint(
        rawIp: String,
        userAgent: String,
        declaredClientId: String? = null,
        arpMacOverride: String? = null
    ): DeviceFingerprintInfo {
        val normalized = normalizeIp(rawIp)
        val eui64Mac = extractEui64MacFromIpv6(normalized)
        val resolvedMac = when {
            !arpMacOverride.isNullOrBlank() -> arpMacOverride.uppercase()
            eui64Mac != null -> eui64Mac
            else -> tryResolveSystemArpMac(normalized)
        }
        val macSource = when {
            !arpMacOverride.isNullOrBlank() -> "ARP表"
            eui64Mac != null -> "IPv6 EUI-64"
            resolvedMac != null -> "ARP表"
            else -> "系统SELinux隔离(IP+客户端指纹)"
        }

        val stableId = declaredClientId?.trim()?.take(80).orEmpty()
        val ua = userAgent.trim().take(120)
        val material = if (resolvedMac != null) {
            "MAC=$resolvedMac|CID=$stableId|UA=$ua"
        } else {
            val ipKey = canonicalIpString(normalized) ?: normalized
            "IP=$ipKey|CID=$stableId|UA=$ua"
        }

        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
        val hex = (0 until 6).joinToString("") { "%02X".format(digest[it].toInt() and 0xFF) }
        val shortFp = "FP-${hex.substring(0, 4)}:${hex.substring(4, 8)}:${hex.substring(8, 12)}"
        return DeviceFingerprintInfo(
            fingerprint = shortFp,
            macAddress = resolvedMac,
            macSource = macSource,
            normalizedIp = normalized
        )
    }

    /**
     * Backward-compatible RFC1918 IPv4 + loopback IPv6 check.
     */
    fun isAllowedLanIp(rawIp: String): Boolean = isAllowedClientIp(
        rawIp = rawIp,
        enableIpv6 = true,
        allowGlobalIpv6 = false,
        localIpv6Prefixes64 = emptySet()
    )

    /**
     * Comprehensive IPv4 + IPv6 client allowlist check:
     * - IPv4: loopback (127/8) and RFC1918 (10/8, 172.16/12, 192.168/16)
     * - IPv6 (when enableIpv6=true):
     *   - loopback (::1)
     *   - ULA (fc00::/7)
     *   - link-local (fe80::/10)
     *   - same Wi-Fi / LAN /64 subnet prefix
     *   - global unicast (2000::/3) only when allowGlobalIpv6=true
     */
    fun isAllowedClientIp(
        rawIp: String,
        enableIpv6: Boolean,
        allowGlobalIpv6: Boolean,
        localIpv6Prefixes64: Set<String>
    ): Boolean {
        val ip = normalizeIp(rawIp)
        if (ip.isEmpty()) return false
        val addr = parseNumericIp(ip) ?: return false

        if (addr is Inet4Address) {
            val b = addr.address
            val a = b[0].toInt() and 0xFF
            val c = b[1].toInt() and 0xFF
            return when {
                a == 127 -> true
                a == 10 -> true
                a == 172 && c in 16..31 -> true
                a == 192 && c == 168 -> true
                else -> false
            }
        }

        if (addr is Inet6Address) {
            val b = addr.address
            if (isIpv4MappedBytes(b)) {
                val v4 = "${b[12].toInt() and 0xFF}.${b[13].toInt() and 0xFF}.${b[14].toInt() and 0xFF}.${b[15].toInt() and 0xFF}"
                return isAllowedClientIp(v4, enableIpv6, allowGlobalIpv6, localIpv6Prefixes64)
            }
            if (!enableIpv6) return false
            if (addr.isLoopbackAddress) return true

            val first = b[0].toInt() and 0xFF
            val second = b[1].toInt() and 0xFF
            // Unique Local Address (fc00::/7)
            if ((first and 0xFE) == 0xFC) return true
            // Link-Local (fe80::/10)
            if (first == 0xFE && (second and 0xC0) == 0x80) return true

            // Same /64 LAN subnet prefix (SLAAC / campus / home Wi-Fi IPv6)
            val prefix64 = extractIpv6Prefix64(ip)
            if (prefix64 != null && prefix64 in localIpv6Prefixes64) return true

            // Cross-network global unicast (2000::/3) only when explicitly permitted
            if (allowGlobalIpv6 && (first and 0xE0) == 0x20) return true
            return false
        }
        return false
    }

    /**
     * Anti-DNS-Rebinding guard: Host header must match localhost, loopback, or one of
     * the device's active LAN IPv4 / IPv6 addresses (optionally with :expectedPort).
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
            hostOnly = raw.substring(1, closeIdx).substringBefore('%')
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
        return isAllowedHostValue(hostOnly, allowedLanHosts)
    }

    /**
     * Anti-CSRF guard: native MCP clients omit Origin (allowed).
     * If a browser attaches Origin, only same-LAN / loopback IPv4 or IPv6 origins are accepted.
     */
    fun isAllowedOriginHeader(originHeader: String?, allowedLanHosts: Set<String>): Boolean {
        val raw = originHeader?.trim()
        if (raw.isNullOrEmpty()) return true
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("[")?.removeSuffix("]")?.substringBefore('%') ?: return false
        return isAllowedHostValue(host, allowedLanHosts)
    }

    private fun isAllowedHostValue(hostOnly: String, allowedLanHosts: Set<String>): Boolean {
        if (hostOnly == "localhost" || hostOnly == "127.0.0.1" || hostOnly == "::1") return true
        val canonicalCandidate = canonicalIpString(hostOnly)
        if (canonicalCandidate == "0:0:0:0:0:0:0:1") return true
        return allowedLanHosts.any { allowed ->
            val clean = normalizeIp(allowed).lowercase()
            clean == hostOnly || (canonicalCandidate != null && canonicalIpString(clean) == canonicalCandidate)
        }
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

    fun banIpImmediately(rawIp: String, nowMs: Long = System.currentTimeMillis()) {
        val ip = normalizeIp(rawIp)
        synchronized(lock) {
            failureCounts.remove(ip)
            bannedIps[ip] = nowMs + banDurationMs
            publishBannedLocked(nowMs)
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

    /** Sliding 60-second window rate limiter. */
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
            reason = reason.take(140)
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

    private fun isIpv4MappedBytes(b: ByteArray): Boolean =
        b.size == 16 &&
            (0 until 10).all { b[it] == 0.toByte() } &&
            b[10] == 0xFF.toByte() &&
            b[11] == 0xFF.toByte()
}
