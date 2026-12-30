package com.glintschedule.app.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `blocks DNS rebinding host headers`() {
        val guard = McpSecurityGuard()
        val lanHosts = setOf("192.168.1.100")

        assertTrue(guard.isValidHostHeader("192.168.1.100:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("localhost:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("127.0.0.1:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("[::1]:8765", 8765, lanHosts))
        assertTrue(guard.isValidHostHeader("127.0.0.1", 8765, lanHosts))

        assertFalse(guard.isValidHostHeader("evil.com:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("192.168.1.100.evil.com:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("192.168.1.100:9999", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader("user@127.0.0.1:8765", 8765, lanHosts))
        assertFalse(guard.isValidHostHeader(null, 8765, lanHosts))
    }

    @Test
    fun `blocks cross-origin CSRF origins while allowing absent origin`() {
        val guard = McpSecurityGuard()
        val lanHosts = setOf("192.168.1.50")

        assertTrue(guard.isAllowedOriginHeader(null, lanHosts))
        assertTrue(guard.isAllowedOriginHeader("", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://localhost:3000", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://127.0.0.1:5173", lanHosts))
        assertTrue(guard.isAllowedOriginHeader("http://192.168.1.50:8765", lanHosts))

        assertFalse(guard.isAllowedOriginHeader("https://evil.example", lanHosts))
        assertFalse(guard.isAllowedOriginHeader("http://192.168.1.50.attacker.com", lanHosts))
        assertFalse(guard.isAllowedOriginHeader("null", lanHosts))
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

        // Still banned at 14m59s, expired after 15m
        assertTrue(guard.isBanned(ip, t0 + 15 * 60_000L - 1))
        assertFalse(guard.isBanned(ip, t0 + 15 * 60_000L + 1))

        // Manual unban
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
        assertFalse(guard.checkRateLimit(ip, isWrite = true, nowMs = t0 + 200)) // 3rd write blocked

        // Read requests still allowed up to total 5
        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 300))
        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 400))
        assertTrue(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 500))
        assertFalse(guard.checkRateLimit(ip, isWrite = false, nowMs = t0 + 600)) // 6th req blocked

        // Window slides after 60s
        assertTrue(guard.checkRateLimit(ip, isWrite = true, nowMs = t0 + 61_000L))
    }
}
