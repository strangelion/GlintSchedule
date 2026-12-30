package com.glintschedule.app.mcp

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpSecurityGuardTest {

    @Test
    fun `allows only RFC1918 and loopback IPs`() {
        val guard = McpSecurityGuard()
        assertTrue(guard.isAllowedLanIp("127.0.0.1"))
        assertTrue(guard.isAllowedLanIp("::1"))
        assertTrue(guard.isAllowedLanIp("10.0.0.5"))
        assertTrue(guard.isAllowedLanIp("172.16.0.1"))
        assertTrue(guard.isAllowedLanIp("172.31.255.254"))
        assertTrue(guard.isAllowedLanIp("192.168.1.42"))
        assertTrue(guard.isAllowedLanIp("::ffff:192.168.3.9"))

        assertFalse(guard.isAllowedLanIp("8.8.8.8"))
        assertFalse(guard.isAllowedLanIp("172.15.255.1"))
        assertFalse(guard.isAllowedLanIp("172.32.0.1"))
        assertFalse(guard.isAllowedLanIp("1.2.3.4"))
        assertFalse(guard.isAllowedLanIp("2001:db8::1"))
        assertFalse(guard.isAllowedLanIp("not-an-ip"))
    }

    @Test
    fun `allows ipv6 loopback ULA link-local and same subnet 64 prefix`() {
        val guard = McpSecurityGuard()
        val prefixes = setOf("2408:821b:53a0:3dd0")

        assertTrue(guard.isAllowedClientIp("::1", enableIpv6 = true, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
        assertTrue(guard.isAllowedClientIp("fd12:3456:789a::1", enableIpv6 = true, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
        assertTrue(guard.isAllowedClientIp("fe80::1%wlan0", enableIpv6 = true, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
        assertTrue(guard.isAllowedClientIp("2408:821b:53a0:3dd0::99", enableIpv6 = true, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))

        // Different /64 global IPv6 blocked unless explicitly allowed
        assertFalse(guard.isAllowedClientIp("2409:8a00:1234:5678::1", enableIpv6 = true, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
        assertTrue(guard.isAllowedClientIp("2409:8a00:1234:5678::1", enableIpv6 = true, allowGlobalIpv6 = true, localIpv6Prefixes64 = prefixes))

        // All IPv6 blocked when enableIpv6=false
        assertFalse(guard.isAllowedClientIp("2408:821b:53a0:3dd0::99", enableIpv6 = false, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
        assertFalse(guard.isAllowedClientIp("::1", enableIpv6 = false, allowGlobalIpv6 = false, localIpv6Prefixes64 = prefixes))
    }

    @Test
    fun `blocks DNS rebinding host headers including ipv6`() {
        val guard = McpSecurityGuard()
        val lanHosts = setOf("192.168.1.100", "2408:821b:53a0:3dd0:0:0:0:1")

        assertTrue(guard.isValidHostHeader("192.168.1.100:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("localhost:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("127.0.0.1:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("[::1]:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("[2408:821b:53a0:3dd0::1]:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("127.0.0.1", 8765, lanHosts))

        assertFalse(guard.isValidHostHeader("evil.com:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("192.168.1.100.evil.com:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("[2409:8a00::99]:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("192.168.1.100:9999", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("user@127.0.0.1:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader(null, 8765, lanHosts))
    }

    @Test
    fun `blocks cross-origin CSRF origins while allowing absent and lan ipv6 origins`() {
        val guard = McpSecurityGuard()
        val lanHosts = setOf("192.168.1.50", "fd00::10")

        assertTrue(guard.isAllowedOriginHeader(null, lanHosts))
        assertTrue(guard.isAllowedOriginHeader("", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://localhost:3000", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://127.0.0.1:5173", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://192.168.1.50:8765", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://[fd00::10]:8765", lanHosts))

        assertFalse(guard.isAllowedOriginHeader("https://evil.example", lanHosts))
        assertFalse(guard.isAllowedOriginHeader("http://192.168.1.50.attacker.com", lanHosts))
        assertFalse(guard.isAllowedOriginHeader("null", lanHosts))
    }

    @Test
    fun `extracts EUI-64 mac from ipv6 and computes stable device fingerprint`() {
        val guard = McpSecurityGuard()
        val mac = guard.extractEui64MacFromIpv6("2408:821b:53a0:3dd0:60cc:abff:feae:b7f4")
        assertEquals("62:CC:AB:AE:B7:F4", mac)
        assertNull(guard.extractEui64MacFromIpv6("2408:821b:53a0:3dd0:f0ba:69b3:c1ad:a399"))
        assertNull(guard.extractEui64MacFromIpv6("192.168.1.10"))

        val fp1 = guard.computeDeviceFingerprint("2408:821b:53a0:3dd0:60cc:abff:feae:b7f4", "Cursor/1.0", "pc-1")
        // Same MAC across a different IPv6 prefix keeps the exact same fingerprint
        val fp2 = guard.computeDeviceFingerprint("2408:9999:1111:2222:60cc:abff:feae:b7f4", "Cursor/1.0", "pc-1")
        val fp3 = guard.computeDeviceFingerprint("192.168.1.25", "OtherClient/2.0", "pc-2", arpMacOverride = "AA:BB:CC:DD:EE:FF")

        assertEquals("62:CC:AB:AE:B7:F4", fp1.macAddress)
        assertEquals("IPv6 EUI-64", fp1.macSource)
        assertEquals(fp1.fingerprint, fp2.fingerprint)
        assertTrue(fp1.fingerprint.startsWith("FP-"))
        assertNotEquals(fp1.fingerprint, fp3.fingerprint)
        assertEquals("ARP表", fp3.macSource)
    }

    @Test
    fun `rejects query string tokens and validates bearer token`() {
        val guard = McpSecurityGuard()
        val token = "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6"

        assertTrue(guard.hasForbiddenQueryToken("token=abc"))
        assertTrue(guard.hasForbiddenQueryToken("foo=1&api_key=xyz"))
        assertTrue(guard.hasForbiddenQueryToken("auth=123"))
        assertFalse(guard.hasForbiddenQueryToken("foo=bar&v=1"))

        assertTrue(guard.verifyBearerToken("Bearer $token", token))
        assertTrue(guard.verifyBearerToken("bearer $token", token))
        assertFalse(guard.verifyBearerToken("Basic $token", token))
        assertFalse(guard.verifyBearerToken("Bearer wrong-token", token))
        assertFalse(guard.verifyBearerToken(null, token))
        assertFalse(guard.verifyBearerToken("Bearer short", "short"))
    }

    @Test
    fun `bans IP after 5 consecutive auth failures and supports unban`() {
        val guard = McpSecurityGuard(maxAuthFailures = 5, banDurationMs = 15 * 60_000L)
        val t0 = 1_000_000L
        val ip = "192.168.1.77"

        repeat(4) {
            assertFalse(guard.recordAuthFailure(ip, t0))
            assertFalse(guard.isBanned(ip, t0))
        }
        assertTrue(guard.recordAuthFailure(ip, t0))
        assertTrue(guard.isBanned(ip, t0 + 1_000L))
        assertEquals(1, guard.getBannedIps(t0 + 1_000L).size)

        assertTrue(guard.isBanned(ip, t0 + 15 * 60_000L - 1))
        assertFalse(guard.isBanned(ip, t0 + 15 * 60_000L + 1))

        repeat(5) { guard.recordAuthFailure(ip, t0 + 20 * 60_000L) }
        assertTrue(guard.isBanned(ip, t0 + 20 * 60_000L))
        guard.unbanIp(ip, t0 + 20 * 60_000L)
        assertFalse(guard.isBanned(ip, t0 + 20 * 60_000L))
    }

    @Test
    fun `enforces sliding window rate limits for requests and writes`() {
        val guard = McpSecurityGuard(maxRequestsPerMinute = 5, maxWritesPerMinute = 2)
        val t0 = 10_000L
        val ip = "192.168.1.88"

        assertTrue(guard.checkRateLimit(ip, isWrite = true, nowMs = t0))
        assertTrue(guard.checkRateLimit(ip, isWrite = true, nowMs = t0 + 100))
        assertFalse(guard.checkRateLimit(ip, isWrite = true, nowMs = t0 + 200))

        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 300))
        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 400))
        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 500))
        assertFalse(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 600))

        assertTrue(guard.checkRateLimit(ip, isWrite = true, nowMs = t0 + 61_000L))
    }

    @Test
    fun `approval manager resolves decision and enforces queue limit`() = runBlocking {
        val mgr = McpApprovalManager(maxPending = 2, timeoutMs = 5_000L)
        val d1 = async {
            mgr.requestApproval(
                kind = ApprovalKind.DEVICE_PAIRING,
                clientIp = "fe80::1",
                deviceName = "PC",
                fingerprint = "FP-1111:2222:3333",
                macAddress = "62:CC:AB:AE:B7:F4",
                macSource = "IPv6 EUI-64",
                summary = "配对请求"
            )
        }
        val d2 = async {
            mgr.requestApproval(
                kind = ApprovalKind.TOOL_WRITE,
                clientIp = "fe80::1",
                deviceName = "PC",
                fingerprint = "FP-1111:2222:3333",
                macAddress = "62:CC:AB:AE:B7:F4",
                macSource = "IPv6 EUI-64",
                toolName = "add_holiday_range",
                summary = "放假"
            )
        }
        delay(50)
        assertEquals(2, mgr.pendingApprovals.value.size)

        // 3rd request exceeds maxPending=2 -> null immediately
        val overflow = mgr.requestApproval(
            kind = ApprovalKind.TOOL_WRITE,
            clientIp = "fe80::2",
            deviceName = "PC2",
            fingerprint = "FP-4444:5555:6666",
            macAddress = null,
            macSource = "系统SELinux隔离",
            summary = "overflow"
        )
        assertNull(overflow)

        val firstId = mgr.pendingApprovals.value[0].id
        val secondId = mgr.pendingApprovals.value[1].id
        assertTrue(mgr.resolve(firstId, ApprovalDecision.ALLOW_AND_TRUST))
        assertTrue(mgr.resolve(secondId, ApprovalDecision.DENY))
        assertEquals(ApprovalDecision.ALLOW_AND_TRUST, d1.await())
        assertEquals(ApprovalDecision.DENY, d2.await())
        assertTrue(mgr.pendingApprovals.value.isEmpty())
    }
}
