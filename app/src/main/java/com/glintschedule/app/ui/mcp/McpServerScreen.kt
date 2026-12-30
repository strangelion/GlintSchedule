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
import com.glintschedule.app.ai.McpWriteMode
import com.glintschedule.app.mcp.ApprovalDecision
import com.glintschedule.app.mcp.ApprovalKind
import com.glintschedule.app.mcp.McpServerRuntime
import com.glintschedule.app.mcp.PendingApprovalRequest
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
    val pendingApprovals by McpServerRuntime.approvalManager.pendingApprovals.collectAsState()
    val auditLogs by McpServerRuntime.securityGuard.auditLogs.collectAsState()
    val bannedIps by McpServerRuntime.securityGuard.bannedSnapshot.collectAsState()

    val port by AiMcpPrefs.mcpPort.collectAsState()
    val token by AiMcpPrefs.mcpToken.collectAsState()
    val writeMode by AiMcpPrefs.mcpWriteMode.collectAsState()
    val allowWrite by AiMcpPrefs.mcpAllowWrite.collectAsState()
    val allowDelete by AiMcpPrefs.mcpAllowDelete.collectAsState()
    val enableIpv6 by AiMcpPrefs.mcpEnableIpv6.collectAsState()
    val allowGlobalIpv6 by AiMcpPrefs.mcpAllowGlobalIpv6.collectAsState()
    val requireDeviceApproval by AiMcpPrefs.mcpRequireDeviceApproval.collectAsState()
    val trustedDevices by AiMcpPrefs.trustedDevices.collectAsState()
    val idleMinutes by AiMcpPrefs.mcpIdleStopMinutes.collectAsState()

    var showToken by remember { mutableStateOf(false) }
    var portDraft by remember(port) { mutableStateOf(port.toString()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun copyText(label: String, text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "已复制$label", Toast.LENGTH_SHORT).show()
    }

    val primaryUrl = runtime.ipv4Urls.firstOrNull()
        ?: runtime.ipv6Urls.firstOrNull()
        ?: "http://<手机局域网IP>:$port/mcp"
    val modeLabel = when (writeMode) {
        McpWriteMode.READ_ONLY -> "只读模式"
        McpWriteMode.ASK_ON_DEVICE -> if (allowDelete) "写入/删需本机同意" else "写入需本机同意"
        McpWriteMode.AUTO_ALLOW -> if (allowDelete) "自动读写+删" else "自动写入"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
    ) {
        PureHeaderBar(
            title = "局域网 MCP 服务",
            subtitle = if (runtime.running) "运行中 · $modeLabel" else "已停止 · 零额外耗电",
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
            if (pendingApprovals.isNotEmpty()) {
                PureSectionTitle("待本机同意（${pendingApprovals.size}）")
                pendingApprovals.forEach { req ->
                    ApprovalRequestCard(
                        req = req,
                        onDecision = { d -> McpServerRuntime.approvalManager.resolve(req.id, d) }
                    )
                }
            }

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
                                    if (runtime.running) "MCP 服务运行中" else "MCP 服务已停止",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                )
                                Text(
                                    if (runtime.running) "通知栏支持一键审批与停止" else "未开启时无监听、无唤醒，零后台耗电",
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
                        runtime.ipv4Urls.forEach { url ->
                            UrlCopyRow(label = "IPv4", url = url, onCopy = { copyText(" IPv4 地址", url) })
                        }
                        runtime.ipv6Urls.forEach { url ->
                            UrlCopyRow(label = "IPv6", url = url, onCopy = { copyText(" IPv6 地址", url) })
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

            PureSectionTitle("网络（IPv4 / IPv6）与权限审批")
            PureCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwitchRow(
                        title = "启用 IPv6 双栈监听",
                        subtitle = "自动放行 ::1、ULA (fc00::/7)、链路本地 (fe80::/10) 与同 Wi-Fi /64 子网（重启服务生效）",
                        checked = enableIpv6,
                        onCheckedChange = {
                            AiMcpPrefs.setMcpEnableIpv6(context, it)
                            McpServerRuntime.refreshNotification(context)
                        }
                    )

                    SwitchRow(
                        title = "允许跨网段公网 IPv6 连接",
                        subtitle = "默认关闭；开启后仍强制 Bearer 密钥 + 本机设备审批 + 指纹绑定",
                        checked = allowGlobalIpv6,
                        enabled = enableIpv6,
                        onCheckedChange = {
                            AiMcpPrefs.setMcpAllowGlobalIpv6(context, it)
                        }
                    )

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("远程写入策略", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        PureSegmentedControl(
                            items = McpWriteMode.entries.map { it.label },
                            selectedIndex = McpWriteMode.entries.indexOf(writeMode),
                            onSelect = { idx ->
                                AiMcpPrefs.setMcpWriteMode(context, McpWriteMode.entries[idx])
                                McpServerRuntime.refreshNotification(context)
                            }
                        )
                        Text(
                            when (writeMode) {
                                McpWriteMode.READ_ONLY -> "仅允许查询课表与设置，拦截所有写入与修改"
                                McpWriteMode.ASK_ON_DEVICE -> "AI 发起修改时会在手机端弹出「允许 / 拒绝」，点一下同意才执行"
                                McpWriteMode.AUTO_ALLOW -> "受信任设备的非删除修改将直接执行（建议仅在可信内网开启）"
                            },
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }

                    SwitchRow(
                        title = "新设备接入需本机同意",
                        subtitle = "记录设备 MAC（EUI-64/ARP）与 SHA-256 指纹，未知设备首次连接需手机确认",
                        checked = requireDeviceApproval,
                        onCheckedChange = { AiMcpPrefs.setMcpRequireDeviceApproval(context, it) }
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

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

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
                                "纵深防御：RFC1918 + IPv6 /64 子网白名单 · Host 防 DNS 重绑定 · Origin 防跨站 CSRF · 恒定时间 Token（禁 Query 传参）· 设备 MAC/指纹绑定 · 失败 5 次封禁 15 分钟 · 限流 60/min（写入 20/min）。注：Android 11+ 系统 SELinux 隔离 ARP 表，IPv4 无法直接读对方 MAC 时将自动使用客户端 SHA-256 指纹替代。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            PureSectionTitle("已授权设备与指纹（${trustedDevices.size}）")
            PureCard {
                if (trustedDevices.isEmpty()) {
                    Text(
                        "暂无已配对设备。客户端首次携带正确密钥连接时，将在此记录设备指纹与 MAC（若可用）。",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                } else {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        trustedDevices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (dev.blocked) colors.dangerSoft else colors.cardSubtle)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            dev.displayName,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (dev.blocked) colors.danger else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (dev.blocked) {
                                            Text("已拉黑", fontSize = 10.sp, color = colors.danger, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Text(
                                        "${dev.fingerprint} · ${dev.macAddress?.let { "MAC $it" } ?: dev.macSource}",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${dev.lastIp} · 请求 ${dev.requestCount} 次 · ${timeFmt.format(Date(dev.lastSeenMs))}",
                                        fontSize = 10.5.sp,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        if (dev.blocked) "解除拉黑" else "拉黑",
                                        fontSize = 11.sp,
                                        color = if (dev.blocked) colors.accent else colors.danger,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            AiMcpPrefs.setDeviceBlocked(context, dev.fingerprint, !dev.blocked)
                                        }.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        "移除",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        modifier = Modifier.clickable {
                                            AiMcpPrefs.removeDevice(context, dev.fingerprint)
                                        }.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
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

@Composable
private fun UrlCopyRow(label: String, url: String, onCopy: () -> Unit) {
    val colors = LocalPureColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardSubtle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(colors.accentSoft)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.accent)
        }
        Text(
            url,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            GlintIcons.Copy,
            contentDescription = "复制地址",
            tint = colors.accent,
            modifier = Modifier.size(18.dp).clickable { onCopy() }
        )
    }
}

@Composable
private fun ApprovalRequestCard(
    req: PendingApprovalRequest,
    onDecision: (ApprovalDecision) -> Unit
) {
    val colors = LocalPureColors.current
    val accent = if (req.isDestructive) colors.danger else colors.accent
    PureCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(colors.cardRadius))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(GlintIcons.Shield, null, tint = accent, modifier = Modifier.size(18.dp))
                Text(req.kind.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent)
            }
            Text(req.summary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(
                "来源 IP：${req.clientIp}\n指纹：${req.fingerprint}（${req.macAddress?.let { "MAC $it" } ?: req.macSource}）",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.textSecondary,
                lineHeight = 16.sp
            )
            if (req.kind == ApprovalKind.DEVICE_PAIRING) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accent)
                            .clickable { onDecision(ApprovalDecision.ALLOW_AND_TRUST) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("同意并信任", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onDecision(ApprovalDecision.ALLOW_ONCE) },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("仅本次", fontSize = 12.sp) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onDecision(ApprovalDecision.DENY) },
                        modifier = Modifier.weight(1f).height(36.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("拒绝", fontSize = 11.5.sp, color = colors.textSecondary) }
                    OutlinedButton(
                        onClick = { onDecision(ApprovalDecision.DENY_AND_BAN) },
                        modifier = Modifier.weight(1f).height(36.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("拒绝并拉黑", fontSize = 11.5.sp, color = colors.danger) }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onDecision(ApprovalDecision.DENY) },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("拒绝", fontSize = 12.sp, color = colors.textSecondary) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent)
                            .clickable { onDecision(ApprovalDecision.ALLOW_ONCE) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("允许执行", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
