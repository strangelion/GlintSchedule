package com.glintschedule.app.mcp

import com.glintschedule.app.BuildConfig
import com.glintschedule.app.ai.GlintToolEngine
import com.glintschedule.app.ai.GlintToolSchemas
import com.glintschedule.app.ai.ToolCaller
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
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin Streamable HTTP JSON-RPC 2.0 MCP server listening on LAN.
 * Enforces defense-in-depth limits:
 * - Max 8 concurrent sockets
 * - 10s socket read timeout (Slowloris protection)
 * - 8 KB max HTTP header size, 256 KB max request body size
 * - Strict Content-Length parsing (rejects unbounded Transfer-Encoding: chunked)
 * - Zero sensitive data leaked on /health
 * - Optional idle auto-stop timer
 */
class McpLanServer(
    private val port: Int,
    private val tokenProvider: () -> String,
    private val allowWriteProvider: () -> Boolean,
    private val allowDeleteProvider: () -> Boolean,
    private val idleStopMinutesProvider: () -> Int,
    private val toolEngine: GlintToolEngine,
    val securityGuard: McpSecurityGuard = McpSecurityGuard(),
    private val onIdleTimeout: () -> Unit = {}
) {
    companion object {
        private const val MAX_CONCURRENT_CONNS = 8
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_BODY_BYTES = 256 * 1024

        fun detectLanIpv4Addresses(): List<String> {
            val preferred = mutableListOf<String>()
            val secondary = mutableListOf<String>()
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
                for (iface in ifaces) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val ip = addr.hostAddress ?: continue
                            if (ip.startsWith("192.168.") || ip.startsWith("10.") || is172Private(ip)) {
                                preferred.add(ip)
                            } else {
                                secondary.add(ip)
                            }
                        }
                    }
                }
            }
            return (preferred + secondary).distinct()
        }

        private fun is172Private(ip: String): Boolean {
            if (!ip.startsWith("172.")) return false
            val second = ip.split('.').getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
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
            ss.bind(InetSocketAddress("0.0.0.0", port), 16)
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

        // 1. Strict LAN IP allowlist
        if (!securityGuard.isAllowedLanIp(clientIp)) {
            securityGuard.recordAudit(clientIp, "CONNECT", null, false, "非局域网来源 IP")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"LAN clients only"}""")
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

        val allowedLanHosts = detectLanIpv4Addresses().toSet()

        // 3. Anti-DNS-Rebinding Host header validation
        if (!securityGuard.isValidHostHeader(req.headers["host"], port, allowedLanHosts)) {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "Host 非法（防 DNS 重绑定）")
            writeHttpResponse(out, 403, "Forbidden", """{"error":"Invalid Host header"}""")
            return
        }

        // 4. Anti-CSRF Origin header validation
        if (!securityGuard.isAllowedOriginHeader(req.headers["origin"], allowedLanHosts)) {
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

        // Only POST /mcp is accepted for MCP Streamable HTTP JSON-RPC 2.0
        if (req.method != "POST" || req.path != "/mcp") {
            securityGuard.recordAudit(clientIp, "${req.method} ${req.path}", null, false, "路径或方法不支持")
            writeHttpResponse(out, 404, "Not Found", """{"error":"Use POST /mcp"}""")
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

        // 8. Parse JSON-RPC 2.0 message
        val root = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
        if (root == null) {
            securityGuard.recordAudit(clientIp, "JSON_RPC", null, false, "JSON 格式无效")
            writeJsonRpcError(out, null, -32700, "Parse error")
            return
        }

        val idElem = root["id"]
        val rpcMethod = (root["method"] as? JsonPrimitive)?.content.orEmpty()
        val params = root["params"] as? JsonObject ?: JsonObject(emptyMap())

        when (rpcMethod) {
            "initialize" -> {
                securityGuard.recordAudit(clientIp, "initialize", null, true, "客户端握手成功")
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
                securityGuard.recordAudit(clientIp, "tools/list", null, true, "返回 ${GlintToolSchemas.allSpecs.size} 个工具")
                val toolsArr = GlintToolSchemas.toMcpToolsJson(
                    allowWrite = allowWriteProvider(),
                    allowDelete = allowDeleteProvider()
                )
                writeJsonRpcResult(out, idElem, buildJsonObject { put("tools", toolsArr) })
            }
            "tools/call" -> {
                handleToolCall(out, clientIp, idElem, params)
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
        params: JsonObject
    ) {
        val toolName = (params["name"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        val spec = GlintToolSchemas.specByName(toolName)
        if (spec == null) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName.ifBlank { "?" }, false, "未知工具")
            writeJsonRpcError(out, idElem, -32602, "Unknown tool: $toolName")
            return
        }

        val allowWrite = allowWriteProvider()
        val allowDelete = allowDeleteProvider()

        if (spec.isWrite && !allowWrite) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "只读模式已拦截写入")
            writeToolResult(out, idElem, ok = false, text = "安全拦截：当前局域网 MCP 处于只读模式，请在手机端开启“允许远程写入”后重试。")
            return
        }
        if (spec.isDestructive && !allowDelete) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "未授权远程删除，已拦截")
            writeToolResult(out, idElem, ok = false, text = "安全拦截：当前未开启“允许远程删除”，已拒绝执行 $toolName。")
            return
        }
        if (spec.isWrite && !securityGuard.checkRateLimit(clientIp, isWrite = true)) {
            securityGuard.recordAudit(clientIp, "tools/call", toolName, false, "超出写入限流（20 次/分钟）")
            writeHttpResponse(out, 429, "Too Many Requests", """{"error":"Write rate limit exceeded"}""")
            return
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
