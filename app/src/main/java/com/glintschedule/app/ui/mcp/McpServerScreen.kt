package com.glintschedule.app.ui.mcp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.mcp.McpServerRuntime
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSectionTitle
import com.glintschedule.app.ui.theme.PureSegmentedControl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun McpServerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }

    val runtime by McpServerRuntime.state.collectAsState()
    val auditLogs by McpServerRuntime.securityGuard.auditLogs.collectAsState()
    val bannedIps by McpServerRuntime.securityGuard.bannedSnapshot.collectAsState()

    val port by AiMcpPrefs.mcpPort.collectAsState()
    val token by AiMcpPrefs.mcpToken.collectAsState()
    val allowWrite by AiMcpPrefs.mcpAllowWrite.collectAsState()
    val allowDelete by AiMcpPrefs.mcpAllowDelete.collectAsState()
    val idleMinutes by AiMcpPrefs.mcpIdleStopMinutes.collectAsState()

    var showToken by remember { mutableStateOf(false) }
    var portDraft by remember(port) { mutableStateOf(port.toString()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun copyText(label: String, text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "已复制$label", Toast.LENGTH_SHORT).show()
    }

    val primaryUrl = runtime.lanUrls.firstOrNull() ?: "http://<手机局域网IP>:$port/mcp"
    val modeLabel = when {
        allowDelete -> "读写 + 单课删除"
        allowWrite -> "读写模式"
        else -> "只读模式（默认更安全）"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
    ) {
        PureHeaderBar(
            title = "局域网 MCP 服务",
            subtitle = if (runtime.running) "运行中 · $modeLabel" else "已停止 · 零后台监听",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("服务状态")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (runtime.running) colors.success else colors.textMuted)
                            )
                            Column {
                                Text(
                                    if (runtime.running) "局域网 MCP 运行中" else "局域网 MCP 已停止",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                )
                                Text(
                                    if (runtime.running) "通知栏提供一键停止按钮" else "仅在你手动开启后才监听端口",
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Switch(
                            checked = runtime.running,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val parsed = portDraft.toIntOrNull()
                                    if (parsed != null && parsed in 1024..65535) {
                                        AiMcpPrefs.setMcpPort(context, parsed)
                                    }
                                    McpServerRuntime.start(context)
                                } else {
                                    McpServerRuntime.stop(context)
                                }
                            }
                        )
                    }

                    runtime.lastError?.let { err ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.dangerSoft)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(err, fontSize = 11.5.sp, color = colors.danger)
                        }
                    }

                    if (runtime.running) {
                        runtime.lanUrls.forEach { url ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.cardSubtle)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    url,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.accent,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    GlintIcons.Copy,
                                    contentDescription = "复制地址",
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { copyText(" MCP 地址", url) }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val snippet = McpServerRuntime.buildClientConfigSnippet(primaryUrl, token)
                                copyText(" MCP 客户端 JSON 配置", snippet)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(GlintIcons.Code, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制 Cursor / Claude / Antigravity 配置", fontSize = 12.sp)
                        }
                    }
                }
            }

            PureSectionTitle("安全防护与权限隔离")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(GlintIcons.Key, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                        Text("Bearer 访问密钥（256-bit）", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = colors.textPrimary)
                    }

                    val displayedToken = if (showToken) token else "${token.take(6)}••••••••••••••••${token.takeLast(4)}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardSubtle)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            displayedToken,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )
                        Text(
                            if (showToken) "隐藏" else "显示",
                            fontSize = 11.5.sp,
                            color = colors.accent,
                            modifier = Modifier.clickable { showToken = !showToken }.padding(horizontal = 6.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { copyText("访问密钥", token) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(GlintIcons.Copy, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("复制密钥", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                AiMcpPrefs.rotateMcpToken(context)
                                Toast.makeText(context, "已重置密钥，旧客户端需重新配置", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(GlintIcons.Refresh, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("一键重置", fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = portDraft,
                            onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) portDraft = it },
                            label = { Text("监听端口（1024-65535）", fontSize = 11.5.sp) },
                            singleLine = true,
                            enabled = !runtime.running,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        if (!runtime.running) {
                            OutlinedButton(
                                onClick = {
                                    val p = portDraft.toIntOrNull()
                                    if (p != null && p in 1024..65535) {
                                        AiMcpPrefs.setMcpPort(context, p)
                                        Toast.makeText(context, "端口已保存：$p", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "请输入 1024..65535 的有效端口", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(50.dp)
                            ) { Text("保存", fontSize = 12.sp) }
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                    SwitchRow(
                        title = "允许远程写入",
                        subtitle = "关闭时为默认只读模式；开启后允许增改课程、放假调休、待办、自动化与设置",
                        checked = allowWrite,
                        onCheckedChange = {
                            AiMcpPrefs.setMcpAllowWrite(context, it)
                            McpServerRuntime.refreshNotification(context)
                        }
                    )

                    SwitchRow(
                        title = "允许远程删除单门课程/异动",
                        subtitle = "单次最多删除 3 门课，远程全库清空已永久禁止",
                        checked = allowDelete,
                        enabled = allowWrite,
                        onCheckedChange = {
                            AiMcpPrefs.setMcpAllowDelete(context, it)
                            McpServerRuntime.refreshNotification(context)
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("空闲自动停止", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        val opts = AiMcpPrefs.IDLE_OPTIONS_MINUTES
                        PureSegmentedControl(
                            items = opts.map { if (it == 0) "手动" else "${it}分钟" },
                            selectedIndex = opts.indexOf(idleMinutes).coerceAtLeast(1),
                            onSelect = { idx -> AiMcpPrefs.setMcpIdleStopMinutes(context, opts[idx]) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft)
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Icon(GlintIcons.Lock, null, tint = colors.accent, modifier = Modifier.size(15.dp).padding(top = 1.dp))
                            Text(
                                "已启用纵深防御：仅限 RFC1918 局域网 IP · Host 防 DNS 重绑定 · Origin 防跨站 CSRF · 恒定时间 Token 校验（禁用 Query 参数）· 失败 5 次封禁 IP 15 分钟 · 限流 60 次/分（写入 20 次/分）· 最大 8 并发 / 256KB 请求上限 / 10s 超时。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            if (bannedIps.isNotEmpty()) {
                PureSectionTitle("已封禁 IP（${bannedIps.size}）")
                PureCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val now = System.currentTimeMillis()
                        bannedIps.forEach { entry ->
                            val remainMin = ((entry.bannedUntilMs - now) / 60_000L).coerceAtLeast(1L)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(entry.ip, fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, color = colors.danger, fontWeight = FontWeight.SemiBold)
                                    Text("剩余约 $remainMin 分钟自动解封", fontSize = 11.sp, color = colors.textSecondary)
                                }
                                Text(
                                    "解封",
                                    fontSize = 12.sp,
                                    color = colors.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { McpServerRuntime.securityGuard.unbanIp(entry.ip) }.padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            PureSectionTitle("实时安全审计日志（最近 30 条）")
            PureCard {
                if (auditLogs.isEmpty()) {
                    Text(
                        "暂无请求记录。启动服务并接入客户端后，所有放行与拦截尝试都会实时显示在此。",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                } else {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                "清空日志",
                                fontSize = 11.5.sp,
                                color = colors.accent,
                                modifier = Modifier.clickable { McpServerRuntime.securityGuard.clearAuditLogs() }
                            )
                        }
                        auditLogs.forEach { log ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (log.allowed) colors.cardSubtle else colors.dangerSoft)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (log.allowed) colors.success else colors.danger)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${timeFmt.format(Date(log.timestampMs))} · ${log.clientIp} · ${log.toolName ?: log.method}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        log.reason,
                                        fontSize = 11.sp,
                                        color = if (log.allowed) colors.textSecondary else colors.danger,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
