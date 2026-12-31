package com.glintschedule.app.mcp

import com.glintschedule.app.BuildConfig
import com.glintschedule.app.ai.GlintToolEngine
import com.glintschedule.app.ai.GlintToolSchemas
import com.glintschedule.app.ai.McpWriteMode
import com.glintschedule.app.ai.ToolCaller
import com.glintschedule.app.ai.TrustedMcpDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class LocalNetworkInfo(
    val ipv4s: List<String> = emptyList(),
    val ipv6s: List<String> = emptyList(),
    val ipv6Prefixes64: Set<String> = emptySet()
) {
    val allHosts: Set<String>
        get() = (ipv4s + ipv6s).toSet()
}

/**
 * Pure-Kotlin dual-stack (IPv4 + IPv6) Streamable HTTP JSON-RPC 2.0 MCP server.
 * Zero CPU idle when stopped; blocks inside kernel accept() when started.
 */
class McpLanServer(
    private val port: Int,
    private val tokenProvider: () -> String,
    private val writeModeProvider: () -> McpWriteMode,
    private val allowDeleteProvider: () -> Boolean,
    private val enableIpv6Provider: () -> Boolean,
    private val allowGlobalIpv6Provider: () -> Boolean,
    private val requireDeviceApprovalProvider: () -> Boolean,
    private val idleStopMinutesProvider: () -> Int,
    private val isDeviceTrusted: (String) -> Boolean,
    private val isDeviceBlocked: (String) -> Boolean,
    private val onTrustDevice: (TrustedMcpDevice) -> Unit,
    private val onBlockDevice: (TrustedMcpDevice) -> Unit,
    private val onDeviceSeen: (String, String) -> Unit,
    private val toolEngine: GlintToolEngine,
    val securityGuard: McpSecurityGuard = McpSecurityGuard(),
    val approvalManager: McpApprovalManager = McpApprovalManager(),
    private val onIdleTimeout: () -> Unit = {},
    private val onExportSyncSnapshot: (suspend () -> String)? = null,
    private val onApplySyncSnapshot: (suspend (String) -> Result<String>)? = null
) {
    companion object {
        private const val MAX_CONCURRENT_CONNS = 8
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024

        private val CELLULAR_PREFIXES = listOf("rmnet", "ccmni", "pdp", "wwan", "v4-rmnet", "clat")
        private val PREFERRED_LAN_PREFIXES = listOf("wlan", "eth", "ap", "rndis", "usb")

        fun detectLocalAddresses(includeIpv6: Boolean): LocalNetworkInfo {
            val v4Primary = mutableListOf<String>()
            val v4Secondary = mutableListOf<String>()
            val v6Stable = mutableListOf<String>()
            val v6Temp = mutableListOf<String>()
            val v6Prefixes = linkedSetOf<String>()
            val helperGuard = McpSecurityGuard()

            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return LocalNetworkInfo()
                for (iface in ifaces) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name?.lowercase().orEmpty()
                    if (CELLULAR_PREFIXES.any { name.startsWith(it) }) continue
                    val isPreferredIface = PREFERRED_LAN_PREFIXES.any { name.startsWith(it) }

                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr.isLoopbackAddress) continue
                        when (addr) {
                            is Inet4Address -> {
                                val ip = addr.hostAddress ?: continue
                                val isPrivate = ip.startsWith("192.168.") || ip.startsWith("10.") || is172Private(ip)
                                if (isPreferredIface && isPrivate) v4Primary.add(ip)
                                else if (isPrivate) v4Primary.add(ip)
                                else if (isPreferredIface) v4Secondary.add(ip)
                            }
                            is Inet6Address -> {
                                if (!includeIpv6) continue
                                if (addr.isLinkLocalAddress || addr.isMulticastAddress) continue
                                val raw = addr.hostAddress?.substringBefore('%')?.lowercase() ?: continue
                                if (!isPreferredIface && !isUlaIpv6(addr.address)) continue
                                helperGuard.extractIpv6Prefix64(raw)?.let { v6Prefixes.add(it) }
                                // Prefer stable SLAAC/ULA addresses over short-lived temporary privacy ones
                                if (isUlaIpv6(addr.address) || isEui64Bytes(addr.address)) {
                                    v6Stable.add(raw)
                                } else {
                                    v6Temp.add(raw)
                                }
                            }
                        }
                    }
                }
            }

            return LocalNetworkInfo(
                ipv4s = (v4Primary + v4Secondary).distinct(),
                ipv6s = (v6Stable + v6Temp).distinct(),
                ipv6Prefixes64 = v6Prefixes
            )
        }

        fun formatMcpUrl(ip: String, port: Int): String =
            if (ip.contains(':')) "http://[${ip.substringBefore('%')}]:$port/mcp"
            else "http://$ip:$port/mcp"

        private fun is172Private(ip: String): Boolean {
            if (!ip.startsWith("172.")) return false
            val second = ip.split('.').getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }

        private fun isUlaIpv6(bytes: ByteArray): Boolean =
            bytes.size == 16 && ((bytes[0].toInt() and 0xFE) == 0xFC)

        private fun isEui64Bytes(bytes: ByteArray): Boolean =
            bytes.size == 16 && (bytes[11].toInt() and 0xFF) == 0xFF && (bytes[12].toInt() and 0xFF) == 0xFE
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val connSemaphore = Semaphore(MAX_CONCURRENT_CONNS)
    private val activeConns = AtomicInteger(0)
    private val lastActivityMs = AtomicLong(System.currentTimeMillis())

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var idleJob: Job? = null

    val isRunning: Boolean
        get() = serverSocket != null && !(serverSocket?.isClosed ?: true)

    fun start(): Result<Unit> {
        if (isRunning) return Result.success(Unit)
        return runCatching {
            val ss = ServerSocket()
            ss.reuseAddress = true
            val bindAddr = if (enableIpv6Provider()) {
                // Wildcard dual-stack bind (accepts both IPv4 & IPv6 on Linux/Android default bindv6only=0)
                InetSocketAddress(port)
            } else {
                InetSocketAddress("0.0.0.0", port)
            }
            ss.bind(bindAddr, 16)
            serverSocket = ss
            lastActivityMs.set(System.currentTimeMillis())

            val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = serverScope

            acceptJob = serverScope.launch {
                while (isActive && !ss.isClosed) {
                    val socket = try {
                        ss.accept()
                    } catch (_: SocketException) {
                        break
                    } catch (_: Throwable) {
                        continue
                    }

                    if (!connSemaphore.tryAcquire()) {
                        runCatching {
                            socket.soTimeout = 2000
                            writeHttpResponse(
                                socket.getOutputStream(),
                                503,
                                "Service Unavailable",
                                """{"error":"Server busy"}"""
                            )
                        }
                        runCatching { socket.close() }
                        continue
                    }

                    activeConns.incrementAndGet()
                    launch {
                        try {
                            handleClient(socket)
                        } finally {
                            activeConns.decrementAndGet()
                            connSemaphore.release()
                            runCatching { socket.close() }
                        }
                    }
                }
            }

            idleJob = serverScope.launch {
                while (isActive) {
                    delay(30_000L)
                    val idleLimitMin = idleStopMinutesProvider()
                    if (idleLimitMin > 0) {
                        val elapsed = System.currentTimeMillis() - lastActivityMs.get()
                        if (elapsed >= idleLimitMin * 60_000L) {
                            stop()
                            onIdleTimeout()
                            break
                        }
                    }
                }
            }
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        approvalManager.cancelAll()
        runCatching { serverSocket?.close() }
        serverSocket = null
        idleJob?.cancel()
        idleJob = null
        acceptJob?.cancel()
        acceptJob = null
        scope?.cancel()
        scope = null
    }

    private suspend fun handleClient(socket: Socket) {
        val rawIp = socket.inetAddress?.hostAddress.orEmpty()
        val clientIp = securityGuard.normalizeIp(rawIp)
        socket.soTimeout = SOCKET_TIMEOUT_MS
        val out = socket.getOutputStream()

        val enableIpv6 = enableIpv6Provider()
        val allowGlobalIpv6 = allowGlobalIpv6Provider()
        val netInfo = detectLocalAddresses(includeIpv6 = enableIpv6)

        // 1. Strict IPv4/IPv6 client allowlist
        if (!securityGuard.isAllowedClientIp(clientIp, enableIpv6, allowGlobalIpv6, netInfo.ipv6Prefixes64)) {
            securityGuard.recordAudit(clientIp, "CONNECT", null, false, "来源 IP 不在允许的局域网/IPv6 子网")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Client IP not allowed"}""")
            return
        }

        // 2. Active brute-force IP ban check
        if (securityGuard.isBanned(clientIp)) {
            securityGuard.recordAudit(clientIp, "CONNECT", null, false, "IP 已被临时封禁")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Client temporarily banned"}""")
            return
        }

        val input = BufferedInputStream(socket.getInputStream())
        val req = parseHttpRequest(input, out, clientIp) ?: return

        val allowedHosts = netInfo.allHosts

        // 3. Anti-DNS-Rebinding Host header validation (supports IPv4 & [IPv6])
        if (!securityGuard.isValidHostHeader(req.headers["host"], port, allowedHosts)) {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "Host 非法（防 DNS 重绑定）")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Invalid Host header"}""")
            return
        }

        // 4. Anti-CSRF Origin header validation
        if (!securityGuard.isAllowedOriginHeader(req.headers["origin"], allowedHosts)) {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "Origin 非法（防跨站请求）")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Cross-origin request blocked"}""")
            return
        }

        // 5. Reject query-string tokens
        if (securityGuard.hasForbiddenQueryToken(req.query)) {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "禁止通过 URL Query 传递密钥")
            writeHttpResponse(out, 400, "Bad Request", """{"error":"Use Authorization Bearer header"}""")
            return
        }

        // Minimal unauthenticated health probe (leaks zero user/schedule/version info)
        if (req.method == "GET" && req.path == "/health") {
            if (!securityGuard.checkRateLimit(clientIp, isWrite = false)) {
                writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Rate limit exceeded"}""")
                return
            }
            writeHttpResponse(out, 200, "OK", """{"status":"ok","service":"glintschedule-mcp"}""")
            return
        }

        val isMcpPost = req.method == "POST" && req.path == "/mcp"
        val isSyncGet = req.method == "GET" && req.path == "/sync/snapshot"
        val isSyncPost = req.method == "POST" && req.path == "/sync/apply"
        if (!isMcpPost && !isSyncGet && !isSyncPost) {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "路径或方法不支持")
            writeHttpResponse(out, 404, "Not Found", """{"error":"Use POST /mcp or GET/POST /sync/*"}""")
            return
        }

        // 6. Mandatory constant-time Bearer Token verification
        val expectedToken = tokenProvider()
        if (!securityGuard.verifyBearerToken(req.headers["authorization"], expectedToken)) {
            val bannedNow = securityGuard.recordAuthFailure(clientIp)
            val reason = if (bannedNow) "鉴权失败次数过多，已封禁 15 分钟" else "Bearer Token 无效或缺失"
            securityGuard.recordAudit(clientIp, "AUTH", null, false, reason)
            writeHttpResponse(
                out,
                if (bannedNow) 403 else 401,
                if (bannedNow) "Forbidden" else "Unauthorized",
                """{"error":"Unauthorized"}""",
                extraHeaders = if (!bannedNow) mapOf("WWW-Authenticate" to "Bearer") else emptyMap()
            )
            return
        }
        securityGuard.recordAuthSuccess(clientIp)
        lastActivityMs.set(System.currentTimeMillis())

        // 7. Base per-IP sliding window rate limit
        if (!securityGuard.checkRateLimit(clientIp, isWrite = false)) {
            securityGuard.recordAudit(clientIp, "POST /mcp", null, false, "超出频率限制（60 次/分钟）")
            writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Rate limit exceeded"}""")
            return
        }

        // 8. Parse JSON-RPC 2.0 message (for POST /mcp) or prepare sync payload (for /sync/*)
        val root = if (isMcpPost) {
            val parsed = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
            if (parsed == null) {
                securityGuard.recordAudit(clientIp, "JSON_RPC", null, false, "JSON 格式无效")
                writeJsonRpcError(out, null, -32700, "Parse error")
                return
            }
            parsed
        } else JsonObject(emptyMap())

        val idElem = root["id"]
        val rpcMethod = if (isMcpPost) {
            (root["method"] as? JsonPrimitive)?.content.orEmpty()
        } else if (isSyncGet) "sync/snapshot" else "sync/apply"
        val params = root["params"] as? JsonObject ?: JsonObject(emptyMap())

        // 9. Compute MAC / SHA-256 device fingerprint & verify trust / on-device pairing approval
        val ua = req.headers["user-agent"].orEmpty()
        val clientIdHeader = req.headers["x-glint-device-id"]
        val initClientName = ((params["clientInfo"] as? JsonObject)?.get("name") as? JsonPrimitive)?.content
        val deviceName = GlintToolSchemas.sanitizeText(
            req.headers["x-glint-client"] ?: initClientName ?: ua.substringBefore(' ').ifBlank { "MCP 客户端" },
            48
        ).ifEmpty { "MCP 客户端" }

        val fpInfo = securityGuard.computeDeviceFingerprint(clientIp, ua, clientIdHeader)

        if (isDeviceBlocked(fpInfo.fingerprint)) {
            securityGuard.recordAudit(clientIp, rpcMethod.ifBlank { "CONNECT" }, fpInfo.fingerprint, false, "设备指纹已被拉黑")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Device blocked by owner"}""")
            return
        }

        val trustedAlready = isDeviceTrusted(fpInfo.fingerprint)
        if (trustedAlready) {
            onDeviceSeen(fpInfo.fingerprint, clientIp)
        } else if (requireDeviceApprovalProvider()) {
            // Allow lightweight ping/cancel notifications without blocking if needed; pair on initialize/tools/*
            if (rpcMethod != "notifications/initialized" && rpcMethod != "notifications/cancelled") {
                val now = System.currentTimeMillis()
                val decision = approvalManager.requestApproval(
                    kind = ApprovalKind.DEVICE_PAIRING,
                    clientIp = clientIp,
                    deviceName = deviceName,
                    fingerprint = fpInfo.fingerprint,
                    macAddress = fpInfo.macAddress,
                    macSource = fpInfo.macSource,
                    summary = "请求接入琉课 MCP（$deviceName）",
                    nowMs = now
                )
                when (decision) {
                    null -> {
                        securityGuard.recordAudit(clientIp, "PAIR", fpInfo.fingerprint, false, "待审批队列已满")
                        writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Too many pending approvals"}""")
                        return
                    }
                    ApprovalDecision.ALLOW_AND_TRUST -> {
                        onTrustDevice(
                            TrustedMcpDevice(
                                fingerprint = fpInfo.fingerprint,
                                displayName = deviceName,
                                lastIp = clientIp,
                                macAddress = fpInfo.macAddress,
                                macSource = fpInfo.macSource,
                                userAgent = ua.take(120),
                                firstSeenMs = now,
                                lastSeenMs = now,
                                requestCount = 1,
                                blocked = false
                            )
                        )
                        securityGuard.recordAudit(clientIp, "PAIR", fpInfo.fingerprint, true, "本机已同意并信任设备（${fpInfo.macAddress ?: fpInfo.macSource}）")
                    }
                    ApprovalDecision.ALLOW_ONCE -> {
                        securityGuard.recordAudit(clientIp, "PAIR", fpInfo.fingerprint, true, "本机已仅允许本次请求")
                    }
                    ApprovalDecision.DENY_AND_BAN -> {
                        securityGuard.banIpImmediately(clientIp)
                        onBlockDevice(
                            TrustedMcpDevice(
                                fingerprint = fpInfo.fingerprint,
                                displayName = deviceName,
                                lastIp = clientIp,
                                macAddress = fpInfo.macAddress,
                                macSource = fpInfo.macSource,
                                userAgent = ua.take(120),
                                firstSeenMs = now,
                                lastSeenMs = now,
                                requestCount = 1,
                                blocked = true
                            )
                        )
                        securityGuard.recordAudit(clientIp, "PAIR", fpInfo.fingerprint, false, "本机已拒绝并拉黑设备指纹")
                        writeHttpResponse(out, 403, "Forbidden", """{"error":"Device denied and blocked"}""")
                        return
                    }
                    ApprovalDecision.DENY -> {
                        securityGuard.recordAudit(clientIp, "PAIR", fpInfo.fingerprint, false, "本机拒绝或审批超时")
                        writeHttpResponse(out, 403, "Forbidden", """{"error":"Device approval denied"}""")
                        return
                    }
                }
            }
        }

        val writeMode = writeModeProvider()
        val allowWrite = writeMode != McpWriteMode.READ_ONLY
        val allowDelete = allowDeleteProvider()

        if (isSyncGet) {
            val exporter = onExportSyncSnapshot
            if (exporter == null) {
                writeHttpResponse(out, 501, "Not Implemented", """{"error":"Sync export not enabled"}""")
                return
            }
            val payload = exporter()
            securityGuard.recordAudit(clientIp, "GET /sync/snapshot", fpInfo.fingerprint, true, "导出跨端同步快照 · $deviceName")
            writeHttpResponse(out, 200, "OK", payload)
            return
        }

        if (isSyncPost) {
            val applier = onApplySyncSnapshot
            if (applier == null) {
                writeHttpResponse(out, 501, "Not Implemented", """{"error":"Sync apply not enabled"}""")
                return
            }
            if (!allowWrite) {
                securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, false, "只读模式已拦截同步回写")
                writeHttpResponse(out, 403, "Forbidden", """{"error":"Server is in READ_ONLY mode"}""")
                return
            }
            if (!securityGuard.checkRateLimit(clientIp, isWrite = true)) {
                securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, false, "超出写入限流")
                writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Write rate limit exceeded"}""")
                return
            }
            if (writeMode == McpWriteMode.ASK_ON_DEVICE) {
                val decision = approvalManager.requestApproval(
                    kind = ApprovalKind.TOOL_WRITE,
                    clientIp = clientIp,
                    deviceName = deviceName,
                    fingerprint = fpInfo.fingerprint,
                    macAddress = fpInfo.macAddress,
                    macSource = fpInfo.macSource,
                    toolName = "sync/apply",
                    summary = "电脑端「$deviceName」请求将合并后的课表与待办回写至手机",
                    isDestructive = true
                )
                if (decision == ApprovalDecision.DENY_AND_BAN) {
                    securityGuard.banIpImmediately(clientIp)
                    securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, false, "已拒绝并封禁设备")
                    writeHttpResponse(out, 403, "Forbidden", """{"error":"Denied and banned"}""")
                    return
                }
                if (decision != ApprovalDecision.ALLOW_ONCE && decision != ApprovalDecision.ALLOW_AND_TRUST) {
                    securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, false, "手机端拒绝同步回写")
                    writeHttpResponse(out, 403, "Forbidden", """{"error":"Sync apply denied on device"}""")
                    return
                }
            }
            val res = applier(req.body)
            if (res.isSuccess) {
                val msg = res.getOrDefault("同步完成")
                securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, true, msg)
                val okJson = buildJsonObject {
                    put("ok", true)
                    put("summary", msg)
                }.toString()
                writeHttpResponse(out, 200, "OK", okJson)
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "同步应用失败"
                securityGuard.recordAudit(clientIp, "POST /sync/apply", fpInfo.fingerprint, false, errMsg)
                val errJson = buildJsonObject {
                    put("ok", false)
                    put("error", errMsg)
                }.toString()
                writeHttpResponse(out, 400, "Bad Request", errJson)
            }
            return
        }

        when (rpcMethod) {
            "initialize" -> {
                securityGuard.recordAudit(clientIp, "initialize", fpInfo.fingerprint, true, "握手成功 · $deviceName")
                val clientVersion = (params["protocolVersion"] as? JsonPrimitive)?.content
                val chosenVersion = when (clientVersion) {
                    "2024-11-05" -> "2024-11-05"
                    else -> "2025-03-26"
                }
                val result = buildJsonObject {
                    put("protocolVersion", chosenVersion)
                    put("capabilities", buildJsonObject {
                        put("tools", buildJsonObject { put("listChanged", false) })
                    })
                    put("serverInfo", buildJsonObject {
                        put("name", "glintschedule")
                        put("version", BuildConfig.VERSION_NAME)
                    })
                }
                writeJsonRpcResult(out, idElem, result)
            }
            "notifications/initialized", "notifications/cancelled" -> {
                writeHttpResponse(out, 202, "Accepted", "")
            }
            "ping" -> {
                writeJsonRpcResult(out, idElem, buildJsonObject {})
            }
            "tools/list" -> {
                val toolsArr = GlintToolSchemas.toMcpToolsJson(
                    allowWrite = allowWrite,
                    allowDelete = allowDelete
                )
                securityGuard.recordAudit(clientIp, "tools/list", fpInfo.fingerprint, true, "返回 ${toolsArr.size} 个工具")
                writeJsonRpcResult(out, idElem, buildJsonObject { put("tools", toolsArr) })
            }
            "tools/call" -> {
                handleToolCall(out, clientIp, idElem, params, writeMode, allowDelete, deviceName, fpInfo)
            }
            else -> {
                securityGuard.recordAudit(clientIp, rpcMethod.ifBlank { "unknown" }, null, false, "未知 MCP 方法")
                writeJsonRpcError(out, idElem, -32601, "Method not found: $rpcMethod")
            }
        }
    }

    private suspend fun handleToolCall(
        out: OutputStream,
        clientIp: String,
        idElem: JsonElement?,
        params: JsonObject,
        writeMode: McpWriteMode,
        allowDelete: Boolean,
        deviceName: String,
        fpInfo: DeviceFingerprintInfo
    ) {
        val toolName = (params["name"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        val spec = GlintToolSchemas.specByName(toolName)
        if (spec == null) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName.ifBlank { "?" }, false, "未知工具")
            writeJsonRpcError(out, idElem, -32602, "Unknown tool: $toolName")
            return
        }

        val allowWrite = writeMode != McpWriteMode.READ_ONLY
        if (spec.isWrite && !allowWrite) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "只读模式已拦截写入")
            writeToolResult(out, idElem, ok = false, text = "安全拦截：当前局域网 MCP 处于只读模式，请在手机端切换为「写入需同意」或「自动写入」后重试。")
            return
        }
        if (spec.isDestructive && !allowDelete) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "未授权远程删除，已拦截")
            writeToolResult(out, idElem, ok = false, text = "安全拦截：当前未开启「允许远程删除」，已拒绝执行 $toolName。")
            return
        }
        if (spec.isWrite && !securityGuard.checkRateLimit(clientIp, isWrite = true)) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "超出写入限流（20 次/分钟）")
            writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Write rate limit exceeded"}""")
            return
        }

        // On-device one-tap confirmation for writes in ASK_ON_DEVICE mode (and always for destructive calls in ASK mode)
        if (spec.isWrite && (writeMode == McpWriteMode.ASK_ON_DEVICE || spec.isDestructive)) {
            val summary = toolEngine.summarizeCallForConfirm(toolName, args)
            val decision = approvalManager.requestApproval(
                kind = ApprovalKind.TOOL_WRITE,
                clientIp = clientIp,
                deviceName = deviceName,
                fingerprint = fpInfo.fingerprint,
                macAddress = fpInfo.macAddress,
                macSource = fpInfo.macSource,
                toolName = toolName,
                summary = summary,
                isDestructive = spec.isDestructive
            )
            when (decision) {
                null -> {
                    securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "待审批操作过多")
                    writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Too many pending approvals"}""")
                    return
                }
                ApprovalDecision.DENY, ApprovalDecision.DENY_AND_BAN -> {
                    if (decision == ApprovalDecision.DENY_AND_BAN) {
                        securityGuard.banIpImmediately(clientIp)
                    }
                    securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "手机端已拒绝：$summary")
                    writeToolResult(out, idElem, ok = false, text = "用户已在手机端拒绝执行：$summary")
                    return
                }
                ApprovalDecision.ALLOW_AND_TRUST, ApprovalDecision.ALLOW_ONCE -> Unit
            }
        }

        val execResult = toolEngine.execute(
            toolName = toolName,
            args = args,
            caller = ToolCaller.LAN_MCP,
            mcpAllowWrite = allowWrite,
            mcpAllowDelete = allowDelete
        )
        securityGuard.recordAudit(clientIp, "tools/call", toolName, execResult.ok, execResult.summary)
        val payloadText = buildJsonObject {
            put("ok", execResult.ok)
            put("summary", execResult.summary)
            put("data", execResult.dataJson)
        }.toString()
        writeToolResult(out, idElem, ok = execResult.ok, text = payloadText)
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val query: String?,
        val headers: Map<String, String>,
        val body: String
    )

    private fun parseHttpRequest(
        input: BufferedInputStream,
        out: OutputStream,
        clientIp: String
    ): ParsedHttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var prev1 = 0
        var prev2 = 0
        var prev3 = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            if (headerBuf.size() > MAX_HEADER_BYTES) {
                securityGuard.recordAudit(clientIp, "HTTP", null, false, "请求头过大（>8KB）")
                writeHttpResponse(out, 431, "Request Header Fields Too Large", """{"error":"Headers too large"}""")
                return null
            }
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }

        val headerText = headerBuf.toString(Charsets.ISO_8859_1.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val reqLineParts = lines[0].split(' ')
        if (reqLineParts.size < 2) {
            writeHttpResponse(out, 400, "Bad Request", """{"error":"Malformed request line"}""")
            return null
        }
        val method = reqLineParts[0].uppercase()
        val rawTarget = reqLineParts[1]
        val path = rawTarget.substringBefore('?')
        val query = if (rawTarget.contains('?')) rawTarget.substringAfter('?') else null

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val colon = lines[i].indexOf(':')
            if (colon <= 0) continue
            val key = lines[i].substring(0, colon).trim().lowercase()
            val value = lines[i].substring(colon + 1).trim()
            headers[key] = value
        }

        if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) {
            securityGuard.recordAudit(clientIp, "HTTP", null, false, "拒绝 chunked 大流请求")
            writeHttpResponse(out, 411, "Length Required", """{"error":"Content-Length required"}""")
            return null
        }

        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLen < 0 || contentLen > MAX_BODY_BYTES) {
            securityGuard.recordAudit(clientIp, "HTTP", null, false, "请求体过大（>256KB）")
            writeHttpResponse(out, 413, "Payload Too Large", """{"error":"Payload too large"}""")
            return null
        }

        val bodyBytes = ByteArray(contentLen)
        var readTotal = 0
        while (readTotal < contentLen) {
            val n = input.read(bodyBytes, readTotal, contentLen - readTotal)
            if (n == -1) {
                writeHttpResponse(out, 400, "Bad Request", """{"error":"Incomplete request body"}""")
                return null
            }
            readTotal += n
        }

        return ParsedHttpRequest(
            method = method,
            path = path,
            query = query,
            headers = headers,
            body = bodyBytes.toString(Charsets.UTF_8)
        )
    }

    private fun writeToolResult(out: OutputStream, idElem: JsonElement?, ok: Boolean, text: String) {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", text)
                })
            })
            put("isError", !ok)
        }
        writeJsonRpcResult(out, idElem, result)
    }

    private fun writeJsonRpcResult(out: OutputStream, idElem: JsonElement?, result: JsonObject) {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", idElem ?: JsonNull)
            put("result", result)
        }.toString()
        writeHttpResponse(out, 200, "OK", body)
    }

    private fun writeJsonRpcError(out: OutputStream, idElem: JsonElement?, code: Int, message: String) {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", idElem ?: JsonNull)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        }.toString()
        writeHttpResponse(out, 200, "OK", body)
    }

    private fun writeHttpResponse(
        out: OutputStream,
        statusCode: Int,
        reason: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: application/json; charset=utf-8\r\n")
        sb.append("Content-Length: ").append(bytes.size).append("\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("Connection: close\r\n")
        extraHeaders.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        runCatching {
            out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            if (bytes.isNotEmpty()) out.write(bytes)
            out.flush()
        }
    }
}
