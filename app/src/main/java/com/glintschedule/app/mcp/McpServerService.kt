package com.glintschedule.app.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.glintschedule.app.GlintScheduleApp
import com.glintschedule.app.MainActivity
import com.glintschedule.app.R
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.McpWriteMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class McpRuntimeState(
    val running: Boolean = false,
    val port: Int = AiMcpPrefs.DEFAULT_MCP_PORT,
    val ipv4Urls: List<String> = emptyList(),
    val ipv6Urls: List<String> = emptyList(),
    val lastError: String? = null
) {
    val allUrls: List<String> get() = ipv4Urls + ipv6Urls
}

/** Shared live runtime handle so Compose UI and notification actions control the running MCP server. */
object McpServerRuntime {
    val securityGuard = McpSecurityGuard()
    val approvalManager = McpApprovalManager()

    private val _state = MutableStateFlow(McpRuntimeState())
    val state: StateFlow<McpRuntimeState> = _state.asStateFlow()

    internal fun update(updater: (McpRuntimeState) -> McpRuntimeState) {
        _state.value = updater(_state.value)
    }

    fun start(context: Context) {
        val intent = Intent(context, McpServerService::class.java).apply {
            action = McpServerService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, McpServerService::class.java).apply {
            action = McpServerService.ACTION_STOP
        }
        context.stopService(intent)
    }

    fun refreshNotification(context: Context) {
        if (!_state.value.running) return
        val intent = Intent(context, McpServerService::class.java).apply {
            action = McpServerService.ACTION_REFRESH
        }
        context.startService(intent)
    }

    fun buildClientConfigSnippet(url: String, token: String): String = """
        {
          "mcpServers": {
            "glintschedule": {
              "url": "$url",
              "headers": {
                "Authorization": "Bearer $token",
                "X-Glint-Client": "my-pc-client"
              }
            }
          }
        }
    """.trimIndent()
}

/**
 * Explicit user-controlled Foreground Service hosting the dual-stack IPv4/IPv6 LAN MCP server.
 * Zero background polling or listening when stopped.
 */
class McpServerService : Service() {
    companion object {
        const val CHANNEL_ID = "mcp_server_status"
        const val APPROVAL_CHANNEL_ID = "mcp_approval_prompt"
        const val NOTIFICATION_ID = 9421
        const val APPROVAL_NOTIFICATION_BASE_ID = 9500

        const val ACTION_START = "com.glintschedule.app.mcp.START"
        const val ACTION_STOP = "com.glintschedule.app.mcp.STOP"
        const val ACTION_REFRESH = "com.glintschedule.app.mcp.REFRESH"
        const val ACTION_APPROVAL_DECISION = "com.glintschedule.app.mcp.APPROVAL_DECISION"

        const val EXTRA_REQUEST_ID = "extra_req_id"
        const val EXTRA_DECISION = "extra_decision"
    }

    private var server: McpLanServer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var approvalWatchJob: Job? = null
    private val shownNotificationIds = mutableSetOf<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()
        when (intent?.action) {
            ACTION_STOP -> {
                stopServerAndSelf()
                return START_NOT_STICKY
            }
            ACTION_APPROVAL_DECISION -> {
                val reqId = intent.getStringExtra(EXTRA_REQUEST_ID)
                val decisionName = intent.getStringExtra(EXTRA_DECISION)
                val decision = decisionName?.let { runCatching { ApprovalDecision.valueOf(it) }.getOrNull() }
                if (!reqId.isNullOrBlank() && decision != null) {
                    McpServerRuntime.approvalManager.resolve(reqId, decision)
                }
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (server?.isRunning == true) {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val port = AiMcpPrefs.mcpPort.value
                    val urls = buildUrlLists(port)
                    McpServerRuntime.update {
                        it.copy(port = port, ipv4Urls = urls.first, ipv6Urls = urls.second)
                    }
                    nm.notify(NOTIFICATION_ID, buildStatusNotification(port, urls.first, urls.second))
                }
                return START_NOT_STICKY
            }
            else -> startServer()
        }
        return START_NOT_STICKY
    }

    private fun startServer() {
        val port = AiMcpPrefs.mcpPort.value
        val urls = buildUrlLists(port)
        val notif = buildStatusNotification(port, urls.first, urls.second)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }

        server?.stop()
        val app = application as GlintScheduleApp
        val instance = McpLanServer(
            port = port,
            tokenProvider = { AiMcpPrefs.mcpToken.value },
            writeModeProvider = { AiMcpPrefs.mcpWriteMode.value },
            allowDeleteProvider = { AiMcpPrefs.mcpAllowDelete.value },
            enableIpv6Provider = { AiMcpPrefs.mcpEnableIpv6.value },
            allowGlobalIpv6Provider = { AiMcpPrefs.mcpAllowGlobalIpv6.value },
            requireDeviceApprovalProvider = { AiMcpPrefs.mcpRequireDeviceApproval.value },
            idleStopMinutesProvider = { AiMcpPrefs.mcpIdleStopMinutes.value },
            isDeviceTrusted = { fp -> AiMcpPrefs.isDeviceTrusted(fp) },
            isDeviceBlocked = { fp -> AiMcpPrefs.isDeviceBlocked(fp) },
            onTrustDevice = { dev -> AiMcpPrefs.trustOrUpdateDevice(this, dev) },
            onBlockDevice = { dev -> AiMcpPrefs.trustOrUpdateDevice(this, dev.copy(blocked = true)) },
            onDeviceSeen = { fp, ip -> AiMcpPrefs.recordDeviceSeen(this, fp, ip) },
            toolEngine = app.container.toolEngine,
            securityGuard = McpServerRuntime.securityGuard,
            approvalManager = McpServerRuntime.approvalManager,
            onIdleTimeout = {
                McpServerRuntime.update {
                    it.copy(running = false, ipv4Urls = emptyList(), ipv6Urls = emptyList(), lastError = "空闲超时，已自动关闭局域网 MCP 服务")
                }
                clearApprovalNotifications()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            },
            onExportSyncSnapshot = {
                com.glintschedule.app.data.repository.AndroidSyncAdapter.exportSnapshotJson(app.container.repository)
            },
            onApplySyncSnapshot = { body ->
                com.glintschedule.app.data.repository.AndroidSyncAdapter.applySnapshotJson(app.container.repository, body)
            }
        )

        val result = instance.start()
        if (result.isSuccess) {
            server = instance
            McpServerRuntime.update {
                McpRuntimeState(
                    running = true,
                    port = port,
                    ipv4Urls = urls.first,
                    ipv6Urls = urls.second,
                    lastError = null
                )
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildStatusNotification(port, urls.first, urls.second))
            startWatchingApprovals()
        } else {
            val err = result.exceptionOrNull()?.message ?: "端口 $port 已被占用或启动失败"
            McpServerRuntime.update {
                McpRuntimeState(running = false, port = port, lastError = err)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startWatchingApprovals() {
        approvalWatchJob?.cancel()
        approvalWatchJob = serviceScope.launch {
            McpServerRuntime.approvalManager.pendingApprovals.collect { pending ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val activeIds = pending.map { it.id }.toSet()

                val toRemove = shownNotificationIds - activeIds
                toRemove.forEach { id ->
                    nm.cancel(notificationIdFor(id))
                    shownNotificationIds.remove(id)
                }

                pending.forEach { req ->
                    if (req.id !in shownNotificationIds) {
                        nm.notify(notificationIdFor(req.id), buildApprovalNotification(req))
                        shownNotificationIds.add(req.id)
                    }
                }
            }
        }
    }

    private fun clearApprovalNotifications() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shownNotificationIds.forEach { nm.cancel(notificationIdFor(it)) }
        shownNotificationIds.clear()
    }

    private fun notificationIdFor(reqId: String): Int =
        APPROVAL_NOTIFICATION_BASE_ID + (reqId.hashCode() and 0x0FFF)

    private fun stopServerAndSelf() {
        approvalWatchJob?.cancel()
        clearApprovalNotifications()
        server?.stop()
        server = null
        McpServerRuntime.update {
            it.copy(running = false, ipv4Urls = emptyList(), ipv6Urls = emptyList())
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        approvalWatchJob?.cancel()
        clearApprovalNotifications()
        server?.stop()
        server = null
        serviceScope.cancel()
        McpServerRuntime.update {
            it.copy(running = false, ipv4Urls = emptyList(), ipv6Urls = emptyList())
        }
        super.onDestroy()
    }

    private fun buildUrlLists(port: Int): Pair<List<String>, List<String>> {
        val info = McpLanServer.detectLocalAddresses(includeIpv6 = AiMcpPrefs.mcpEnableIpv6.value)
        val v4 = info.ipv4s.map { McpLanServer.formatMcpUrl(it, port) }
            .ifEmpty { listOf("http://127.0.0.1:$port/mcp") }
        val v6 = info.ipv6s.map { McpLanServer.formatMcpUrl(it, port) }
        return v4 to v6
    }

    private fun ensureChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val statusChannel = NotificationChannel(
            CHANNEL_ID,
            "局域网 MCP 服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "显示局域网 MCP 服务运行状态与快捷停止按钮"
            setShowBadge(false)
        }
        val approvalChannel = NotificationChannel(
            APPROVAL_CHANNEL_ID,
            "MCP 设备与操作审批",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "当新设备请求连接或 AI 发起写入操作时弹出本机一键确认"
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannels(listOf(statusChannel, approvalChannel))
    }

    private fun buildStatusNotification(port: Int, v4Urls: List<String>, v6Urls: List<String>): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            9421,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this,
            9422,
            Intent(this, McpServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stackText = if (AiMcpPrefs.mcpEnableIpv6.value && v6Urls.isNotEmpty()) "IPv4+IPv6" else "IPv4"
        val modeText = when (AiMcpPrefs.mcpWriteMode.value) {
            McpWriteMode.READ_ONLY -> "只读"
            McpWriteMode.ASK_ON_DEVICE -> "写入需同意"
            McpWriteMode.AUTO_ALLOW -> if (AiMcpPrefs.mcpAllowDelete.value) "自动读写+删" else "自动写入"
        }
        val primaryUrl = v4Urls.firstOrNull() ?: v6Urls.firstOrNull() ?: "http://127.0.0.1:$port/mcp"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle("MCP 运行中 · $stackText · $modeText")
            .setContentText(primaryUrl)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "停止服务", stopPi)
            .build()
    }

    private fun buildApprovalNotification(req: PendingApprovalRequest): Notification {
        val nid = notificationIdFor(req.id)
        val openPi = PendingIntent.getActivity(
            this,
            nid,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val allowDecision = if (req.kind == ApprovalKind.DEVICE_PAIRING) {
            ApprovalDecision.ALLOW_AND_TRUST
        } else {
            ApprovalDecision.ALLOW_ONCE
        }
        val allowLabel = if (req.kind == ApprovalKind.DEVICE_PAIRING) "同意并信任" else "允许执行"
        val allowPi = PendingIntent.getService(
            this,
            nid + 1,
            Intent(this, McpServerService::class.java).apply {
                action = ACTION_APPROVAL_DECISION
                putExtra(EXTRA_REQUEST_ID, req.id)
                putExtra(EXTRA_DECISION, allowDecision.name)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val denyPi = PendingIntent.getService(
            this,
            nid + 2,
            Intent(this, McpServerService::class.java).apply {
                action = ACTION_APPROVAL_DECISION
                putExtra(EXTRA_REQUEST_ID, req.id)
                putExtra(EXTRA_DECISION, ApprovalDecision.DENY.name)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val idLine = req.macAddress?.let { "MAC $it" } ?: req.fingerprint
        val text = "${req.summary}\n来源：${req.clientIp} · $idLine"
        return NotificationCompat.Builder(this, APPROVAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle(req.kind.label)
            .setContentText(req.summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setTimeoutAfter(45_000L)
            .setContentIntent(openPi)
            .addAction(0, allowLabel, allowPi)
            .addAction(0, "拒绝", denyPi)
            .build()
    }
}
