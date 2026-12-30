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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class McpRuntimeState(
    val running: Boolean = false,
    val port: Int = AiMcpPrefs.DEFAULT_MCP_PORT,
    val lanUrls: List<String> = emptyList(),
    val lastError: String? = null
)

/** Shared live runtime handle so Compose UI can observe server state and manage bans. */
object McpServerRuntime {
    val securityGuard = McpSecurityGuard()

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
                "Authorization": "Bearer $token"
              }
            }
          }
        }
    """.trimIndent()
}

/**
 * Explicit user-controlled Foreground Service hosting the LAN MCP server.
 * Zero background polling or listening when stopped.
 */
class McpServerService : Service() {
    companion object {
        const val CHANNEL_ID = "mcp_server_status"
        const val NOTIFICATION_ID = 9421
        const val ACTION_START = "com.glintschedule.app.mcp.START"
        const val ACTION_STOP = "com.glintschedule.app.mcp.STOP"
        const val ACTION_REFRESH = "com.glintschedule.app.mcp.REFRESH"
    }

    private var server: McpLanServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_STOP -> {
                stopServerAndSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (server?.isRunning == true) {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildNotification(AiMcpPrefs.mcpPort.value))
                }
                return START_NOT_STICKY
            }
            else -> startServer()
        }
        return START_NOT_STICKY
    }

    private fun startServer() {
        val port = AiMcpPrefs.mcpPort.value
        val notif = buildNotification(port)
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
            allowWriteProvider = { AiMcpPrefs.mcpAllowWrite.value },
            allowDeleteProvider = { AiMcpPrefs.mcpAllowDelete.value },
            idleStopMinutesProvider = { AiMcpPrefs.mcpIdleStopMinutes.value },
            toolEngine = app.container.toolEngine,
            securityGuard = McpServerRuntime.securityGuard,
            onIdleTimeout = {
                McpServerRuntime.update {
                    it.copy(running = false, lastError = "空闲超时，已自动关闭局域网 MCP 服务")
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        )

        val result = instance.start()
        if (result.isSuccess) {
            server = instance
            val urls = buildUrls(port)
            McpServerRuntime.update {
                McpRuntimeState(running = true, port = port, lanUrls = urls, lastError = null)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(port))
        } else {
            val err = result.exceptionOrNull()?.message ?: "端口 $port 已被占用或启动失败"
            McpServerRuntime.update {
                McpRuntimeState(running = false, port = port, lanUrls = emptyList(), lastError = err)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopServerAndSelf() {
        server?.stop()
        server = null
        McpServerRuntime.update {
            it.copy(running = false, lanUrls = emptyList())
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        McpServerRuntime.update { it.copy(running = false, lanUrls = emptyList()) }
        super.onDestroy()
    }

    private fun buildUrls(port: Int): List<String> {
        val ips = McpLanServer.detectLanIpv4Addresses()
        return if (ips.isEmpty()) listOf("http://127.0.0.1:$port/mcp")
        else ips.map { "http://$it:$port/mcp" }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "局域网 MCP 服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "显示局域网 MCP 服务运行状态与快捷停止按钮"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(port: Int): Notification {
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
        val urls = buildUrls(port)
        val primaryUrl = urls.firstOrNull() ?: "http://127.0.0.1:$port/mcp"
        val modeText = when {
            AiMcpPrefs.mcpAllowDelete.value -> "读写+删"
            AiMcpPrefs.mcpAllowWrite.value -> "读写模式"
            else -> "只读模式"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_schedule)
            .setContentTitle("局域网 MCP 运行中 · $modeText")
            .setContentText(primaryUrl)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "停止服务", stopPi)
            .build()
    }
}
