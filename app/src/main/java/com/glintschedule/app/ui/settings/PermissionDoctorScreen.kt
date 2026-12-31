package com.glintschedule.app.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glintschedule.app.engine.DynamicIslandAdapter
import com.glintschedule.app.model.CampusAppPresets
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.util.AppShortcutHelper

@Composable
fun PermissionDoctorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val notifGranted = remember(refreshTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val exactAlarmGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        } else true
    }
    val batteryIgnored = remember(refreshTick) {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }
    val dndGranted = remember(refreshTick) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
    }
    val writeSettingsGranted = remember(refreshTick) {
        Settings.System.canWrite(context)
    }
    val overlayGranted = remember(refreshTick) {
        Settings.canDrawOverlays(context)
    }
    val shortcutPerm = remember(refreshTick) {
        AppShortcutHelper.isDesktopShortcutPermissionGranted(context)
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(title = "权限与防杀后台体检", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PermissionRow(
                title = "通知权限",
                description = "发送课前提醒、课后记作业与状态栏倒计时",
                granted = notifGranted,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppSettings(context)
                    }
                }
            )
            PermissionRow(
                title = "实况通知 / 超级岛权限（Android 16+）",
                description = "允许课程倒计时提升为状态栏胶囊/灵动岛（HyperOS/ColorOS/OriginOS 通用入口）",
                granted = remember(refreshTick) { DynamicIslandAdapter.canPostPromotedNotifications(context) },
                onAction = { DynamicIslandAdapter.openPromotedNotificationSettings(context) }
            )
            PermissionRow(
                title = "精准闹钟权限",
                description = "保障课前/课后提醒准时触发，不延迟漏响",
                granted = exactAlarmGranted,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        safeStart(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                }
            )
            PermissionRow(
                title = "忽略电池优化",
                description = "防止息屏或夜间省电策略延迟或拦截课前提醒",
                granted = batteryIgnored,
                onAction = {
                    safeStart(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }
            )
            PermissionRow(
                title = "勿扰模式控制权",
                description = "实现课前自动静音/开启勿扰，课后自动恢复响铃",
                granted = dndGranted,
                onAction = { safeStart(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            )
            PermissionRow(
                title = "修改系统设置（可选）",
                description = "支持课前自动调低屏幕亮度并在课后恢复",
                granted = writeSettingsGranted,
                onAction = {
                    safeStart(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
            )
            PermissionRow(
                title = "桌面快捷方式 / 小组件权限（小米/澎湃等）",
                description = "用于在应用内一键将 4 款课程小组件添加到桌面；未开启时也可在桌面手动添加",
                granted = shortcutPerm ?: true,
                onAction = { AppShortcutHelper.openDesktopShortcutPermissionSettings(context) }
            )
            PermissionRow(
                title = "悬浮窗权限（可选）",
                description = "仅在需要“自动拉起学习通/雨课堂”时使用",
                granted = overlayGranted,
                onAction = {
                    safeStart(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                }
            )

            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pm = context.packageManager
                    fun isPkg(pkg: String) = runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
                    val tools = remember(refreshTick) {
                        listOf(
                            Triple("雹（Hail）", isPkg(CampusAppPresets.PKG_HAIL), "解冻/启动/冻结/标签"),
                            Triple("小黑屋（BlackRoom）", isPkg(CampusAppPresets.PKG_BLACKROOM), "解冻启动/冻结/全部冻结"),
                            Triple("冰箱（Ice Box）", isPkg(CampusAppPresets.PKG_ICEBOX), "解冻启动/冻结/全部冻结"),
                            Triple("空调狗（AirFrozen）", isPkg(CampusAppPresets.PKG_AIRFROZEN), "解冻启动/冻结/全部冻结"),
                            Triple("炼妖壶（Island）", isPkg(CampusAppPresets.PKG_ISLAND), "冻结/解冻应用"),
                            Triple("灭霸（Thanox/Pro）", isPkg(CampusAppPresets.PKG_THANOX) || isPkg(CampusAppPresets.PKG_THANOX_PRO), "应用启停联动"),
                            Triple("黑阈（Brevent）", isPkg(CampusAppPresets.PKG_BREVENT), "停用待机（建议加白名单）"),
                            Triple("Shizuku", isPkg(CampusAppPresets.PKG_SHIZUKU), "免 Root 冻结授权"),
                            Triple("Dhizuku", isPkg(CampusAppPresets.PKG_DHIZUKU), "免 Root 设备所有者授权")
                        )
                    }
                    val installed = tools.filter { it.second }
                    val missing = tools.filter { !it.second }
                    Text("冻结与高级联动工具检测", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    if (installed.isEmpty()) {
                        Text(
                            "暂未检测到常见冻结工具；已支持 雹 / 小黑屋 / 冰箱 / 空调狗 / 炼妖壶 / 灭霸 / 黑阈 / Root (pm)。",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    } else {
                        installed.forEachIndexed { idx, (name, _, hint) ->
                            if (idx > 0) HorizontalDivider(thickness = 0.6.dp, color = colors.border)
                            ToolStatusRow(name = name, installed = true, hint = "已安装 · $hint")
                        }
                        if (missing.isNotEmpty()) {
                            HorizontalDivider(thickness = 0.6.dp, color = colors.border)
                            Text(
                                "其他支持但未检测到：${missing.joinToString("、") { it.first.substringBefore("（") }}",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val manufacturer = Build.MANUFACTURER.ifBlank { "Android" }
                    Text("厂商后台自启动保护（$manufacturer）", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        "小米/红米(HyperOS/MIUI)、华为/荣耀、OPPO/一加、vivo/iQOO 建议开启“自启动”并将省电策略设为“无限制”。",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                    OutlinedButton(onClick = { openOemAutostart(context) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Text("打开系统自启动 / 电池管理")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    val colors = LocalPureColors.current
    PureCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (granted) colors.success.copy(alpha = 0.12f) else colors.warning.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) GlintIcons.CheckCircle else GlintIcons.WarningTriangle,
                    contentDescription = null,
                    tint = if (granted) colors.success else colors.warning,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.textPrimary)
                Text(description, fontSize = 11.5.sp, color = colors.textSecondary)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onAction, shape = RoundedCornerShape(10.dp)) {
                Text(if (granted) "已开启" else "去开启", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ToolStatusRow(
    name: String,
    installed: Boolean,
    hint: String
) {
    val colors = LocalPureColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (installed) {
            Icon(
                imageVector = GlintIcons.CheckCircle,
                contentDescription = null,
                tint = colors.success,
                modifier = Modifier.size(17.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .border(1.3.dp, colors.textMuted, CircleShape)
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(hint, fontSize = 11.sp, color = colors.textSecondary)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (installed) colors.success.copy(alpha = 0.12f) else colors.cardSubtle)
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (installed) "已安装" else "未安装",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (installed) colors.success else colors.textMuted
            )
        }
    }
}

private fun safeStart(context: Context, intent: Intent) {
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        openAppSettings(context)
    }
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun openOemAutostart(context: Context) {
    val candidates = listOf(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
    )
    for (cn in candidates) {
        val intent = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    openAppSettings(context)
}
