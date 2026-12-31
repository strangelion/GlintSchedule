package com.glintschedule.app.ui.automation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.engine.AppFreezerBridge
import com.glintschedule.app.model.AppLaunchMode
import com.glintschedule.app.model.AudioAction
import com.glintschedule.app.model.FreezerBackend
import com.glintschedule.app.model.HailPostAction
import com.glintschedule.app.model.HailPreAction
import com.glintschedule.app.model.NetworkAction
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.model.TriggerTiming
import androidx.compose.ui.platform.LocalContext
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureSelectablePill
import kotlin.math.roundToInt

@Composable
fun CollapsibleRuleGroup(
    title: String,
    summary: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPureColors.current
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    PureCard(cornerRadius = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (summary.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = if (expanded) GlintIcons.ChevronUp else GlintIcons.ChevronDown,
                contentDescription = if (expanded) "收起" else "展开",
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.65f))
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreClassRuleEditor(
    leadMinutes: Int,
    onLeadMinutesChange: (Int) -> Unit,
    config: PreClassActionConfig,
    onConfigChange: (PreClassActionConfig) -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var showHailAppPicker by remember { mutableStateOf(false) }

    val reminderSummary = if (config.enableReminder) {
        buildList {
            add("提前 ${leadMinutes} 分钟")
            if (config.strongAlarmMode) add("强提醒")
            if (config.showChecklist) add("含准备清单")
        }.joinToString(" · ")
    } else {
        "已关闭提醒"
    }

    val deviceSummary = buildList {
        add(config.audioAction.label)
        if (config.adjustBrightness) add("亮度 ${config.targetBrightnessPercent}%")
        if (config.networkAction != NetworkAction.NONE) add(config.networkAction.label)
    }.joinToString(" · ")

    val linkSummary = buildList {
        config.targetAppLabel?.let { add(it) }
        if (config.hailAction != HailPreAction.NONE) add(config.hailAction.label)
        if (config.enableBroadcastIntent) add("自定义广播")
    }.ifEmpty { listOf("未配置") }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CollapsibleRuleGroup(
            title = "提醒与时机",
            summary = reminderSummary,
            initiallyExpanded = true
        ) {
            SwitchRow(
                title = "启用课前提醒",
                subtitle = "提前发送教室、时间与待办清单",
                checked = config.enableReminder,
                onCheckedChange = { onConfigChange(config.copy(enableReminder = it)) }
            )
            if (config.enableReminder) {
                Column {
                    Text("提前提醒时间：${leadMinutes} 分钟", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Slider(
                        value = leadMinutes.toFloat(),
                        onValueChange = { onLeadMinutesChange(it.roundToInt()) },
                        valueRange = 5f..60f,
                        steps = 10
                    )
                }
                SwitchRow(
                    title = "强提醒（闹钟级全屏锁屏）",
                    subtitle = "锁屏亮屏提醒，避免息屏漏掉重要课程",
                    checked = config.strongAlarmMode,
                    onCheckedChange = { onConfigChange(config.copy(strongAlarmMode = it)) }
                )
            }
            SwitchRow(
                title = "附带课前准备清单",
                subtitle = "自动展示该课程未完成的课前待办",
                checked = config.showChecklist,
                onCheckedChange = { onConfigChange(config.copy(showChecklist = it)) }
            )
        }

        CollapsibleRuleGroup(
            title = "声音 · 亮度 · 网络",
            summary = deviceSummary,
            initiallyExpanded = false
        ) {
            Text("声音 / 勿扰策略", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AudioAction.entries.forEach { action ->
                    PureSelectablePill(
                        selected = config.audioAction == action,
                        onClick = { onConfigChange(config.copy(audioAction = action)) },
                        label = action.label
                    )
                }
            }
            if (config.audioAction != AudioAction.NONE) {
                Text("执行时机", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TriggerTiming.entries.forEach { timing ->
                        PureSelectablePill(
                            selected = config.audioTriggerTiming == timing,
                            onClick = { onConfigChange(config.copy(audioTriggerTiming = timing)) },
                            label = timing.label
                        )
                    }
                }
            }
            SwitchRow(
                title = "课前自动调节屏幕亮度",
                subtitle = "需要“修改系统设置”权限",
                checked = config.adjustBrightness,
                onCheckedChange = { onConfigChange(config.copy(adjustBrightness = it)) }
            )
            if (config.adjustBrightness) {
                Column {
                    Text("目标亮度：${config.targetBrightnessPercent}%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.targetBrightnessPercent.toFloat(),
                        onValueChange = { onConfigChange(config.copy(targetBrightnessPercent = it.roundToInt())) },
                        valueRange = 10f..100f
                    )
                }
            }
            Text("网络 / 蓝牙快捷操作", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NetworkAction.entries.forEach { act ->
                    PureSelectablePill(
                        selected = config.networkAction == act,
                        onClick = { onConfigChange(config.copy(networkAction = act)) },
                        label = act.label
                    )
                }
            }
        }

        CollapsibleRuleGroup(
            title = "应用联动 · 冻结工具 · 广播",
            summary = linkSummary,
            initiallyExpanded = false
        ) {
            val ctx = LocalContext.current
            val installedFreezers = remember { AppFreezerBridge.detectInstalledFreezers(ctx) }
            Column {
                Text("课前关联应用（如学习通、雨课堂）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = { showAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(config.targetAppLabel?.let { "已绑定：$it（点击更改）" } ?: "选择要跳转/拉起的应用")
                }
                if (!config.targetAppPackage.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLaunchMode.entries.forEach { mode ->
                            PureSelectablePill(
                                selected = config.appLaunchMode == mode,
                                onClick = { onConfigChange(config.copy(appLaunchMode = mode)) },
                                label = mode.label
                            )
                        }
                    }
                }
            }
            Text("冻结工具联动 · 课前解冻", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HailPreAction.entries.forEach { act ->
                    PureSelectablePill(
                        selected = config.hailAction == act,
                        onClick = { onConfigChange(config.copy(hailAction = act)) },
                        label = act.label
                    )
                }
            }
            if (config.hailAction != HailPreAction.NONE) {
                Text(
                    text = if (installedFreezers.isEmpty()) "选择冻结引擎（暂未检测到常见冻结软件，也可选 Root）"
                    else "已检测到：${installedFreezers.joinToString(" / ") { it.label }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FreezerBackend.entries.forEach { backend ->
                        val label = if (backend in installedFreezers) "${backend.label} ✓" else backend.label
                        PureSelectablePill(
                            selected = config.freezerBackend == backend,
                            onClick = { onConfigChange(config.copy(freezerBackend = backend)) },
                            label = label
                        )
                    }
                }
            }
            if (config.hailAction == HailPreAction.UNFREEZE_PACKAGE || config.hailAction == HailPreAction.LAUNCH_PACKAGE) {
                OutlinedButton(onClick = { showHailAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        (config.hailTargetLabel ?: config.targetAppLabel)?.let { "解冻目标：$it（点击更改）" }
                            ?: "选择要解冻的应用（如学习通/雨课堂）"
                    )
                }
            } else if (config.hailAction == HailPreAction.UNFREEZE_TAG) {
                OutlinedTextField(
                    value = config.hailTagName,
                    onValueChange = { onConfigChange(config.copy(hailTagName = it)) },
                    label = { Text("雹标签名称（如：上课）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SwitchRow(
                title = "联动 Tasker / MacroDroid 广播",
                subtitle = "课前发送携带课程信息的 Intent 广播",
                checked = config.enableBroadcastIntent,
                onCheckedChange = { onConfigChange(config.copy(enableBroadcastIntent = it)) }
            )
            if (config.enableBroadcastIntent) {
                OutlinedTextField(
                    value = config.customBroadcastAction,
                    onValueChange = { onConfigChange(config.copy(customBroadcastAction = it)) },
                    label = { Text("广播 Action") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            onDismiss = { showAppPicker = false },
            onSelect = { pkg, label ->
                onConfigChange(config.copy(targetAppPackage = pkg, targetAppLabel = label))
                showAppPicker = false
            }
        )
    }
    if (showHailAppPicker) {
        AppPickerDialog(
            onDismiss = { showHailAppPicker = false },
            onSelect = { pkg, label ->
                onConfigChange(config.copy(hailTargetPackage = pkg, hailTargetLabel = label))
                showHailAppPicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostClassRuleEditor(
    delayMinutes: Int,
    onDelayMinutesChange: (Int) -> Unit,
    config: PostClassActionConfig,
    onConfigChange: (PostClassActionConfig) -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var showHailAppPicker by remember { mutableStateOf(false) }

    val reminderSummary = if (config.enablePostReminder) {
        buildList {
            add(if (delayMinutes == 0) "立即执行" else "延迟 ${delayMinutes} 分钟")
            if (config.enableQuickHomeworkReply) add("通知记作业")
            if (config.showChecklist) add("含待办清单")
        }.joinToString(" · ")
    } else {
        "已关闭课后提醒"
    }

    val restoreSummary = buildList {
        if (config.restoreAudio) add("恢复声音")
        if (config.restoreBrightness) add("恢复亮度")
        if (config.keepStateDuringBackToBack) add("连堂保持")
    }.ifEmpty { listOf("不自动恢复") }.joinToString(" · ")

    val linkSummary = buildList {
        config.targetAppLabel?.let { add(it) }
        if (config.hailAction != HailPostAction.NONE) add(config.hailAction.label)
        if (config.enableBroadcastIntent) add("自定义广播")
    }.ifEmpty { listOf("未配置") }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CollapsibleRuleGroup(
            title = "课后提醒与作业",
            summary = reminderSummary,
            initiallyExpanded = true
        ) {
            SwitchRow(
                title = "启用课后提醒",
                subtitle = "下课后提示状态恢复与作业/签退",
                checked = config.enablePostReminder,
                onCheckedChange = { onConfigChange(config.copy(enablePostReminder = it)) }
            )
            Column {
                Text(
                    if (delayMinutes == 0) "下课后立即执行" else "下课后延迟 $delayMinutes 分钟执行",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = delayMinutes.toFloat(),
                    onValueChange = { onDelayMinutesChange(it.roundToInt()) },
                    valueRange = 0f..15f,
                    steps = 14
                )
            }
            SwitchRow(
                title = "通知栏直接记作业",
                subtitle = "在课后通知中展开输入框，秒记作业待办",
                checked = config.enableQuickHomeworkReply,
                onCheckedChange = { onConfigChange(config.copy(enableQuickHomeworkReply = it)) }
            )
            SwitchRow(
                title = "附带课后待办清单",
                checked = config.showChecklist,
                onCheckedChange = { onConfigChange(config.copy(showChecklist = it)) }
            )
        }

        CollapsibleRuleGroup(
            title = "声音与亮度恢复",
            summary = restoreSummary,
            initiallyExpanded = false
        ) {
            SwitchRow(
                title = "自动恢复课前声音 / 勿扰",
                checked = config.restoreAudio,
                onCheckedChange = { onConfigChange(config.copy(restoreAudio = it)) }
            )
            SwitchRow(
                title = "自动恢复课前屏幕亮度",
                checked = config.restoreBrightness,
                onCheckedChange = { onConfigChange(config.copy(restoreBrightness = it)) }
            )
            SwitchRow(
                title = "连堂课保持静音状态",
                subtitle = "20分钟内仍有下节课时不提前恢复音量/亮度",
                checked = config.keepStateDuringBackToBack,
                onCheckedChange = { onConfigChange(config.copy(keepStateDuringBackToBack = it)) }
            )
        }

        CollapsibleRuleGroup(
            title = "应用联动 · 冻结工具 · 广播",
            summary = linkSummary,
            initiallyExpanded = false
        ) {
            val ctx = LocalContext.current
            val installedFreezers = remember { AppFreezerBridge.detectInstalledFreezers(ctx) }
            Column {
                Text("课后关联应用（如笔记软件）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = { showAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(config.targetAppLabel?.let { "已绑定：$it（点击更改）" } ?: "选择课后快捷打开的应用")
                }
            }
            Text("冻结工具联动 · 课后冻结", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HailPostAction.entries.forEach { act ->
                    PureSelectablePill(
                        selected = config.hailAction == act,
                        onClick = { onConfigChange(config.copy(hailAction = act)) },
                        label = act.label
                    )
                }
            }
            if (config.hailAction != HailPostAction.NONE) {
                Text(
                    text = if (installedFreezers.isEmpty()) "选择冻结引擎（暂未检测到常见冻结软件，也可选 Root）"
                    else "已检测到：${installedFreezers.joinToString(" / ") { it.label }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FreezerBackend.entries.forEach { backend ->
                        val label = if (backend in installedFreezers) "${backend.label} ✓" else backend.label
                        PureSelectablePill(
                            selected = config.freezerBackend == backend,
                            onClick = { onConfigChange(config.copy(freezerBackend = backend)) },
                            label = label
                        )
                    }
                }
            }
            if (config.hailAction == HailPostAction.FREEZE_PACKAGE) {
                OutlinedButton(onClick = { showHailAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        (config.hailTargetLabel ?: config.targetAppLabel)?.let { "冻结目标：$it（点击更改）" }
                            ?: "选择课后自动冻结的应用"
                    )
                }
            } else if (config.hailAction == HailPostAction.FREEZE_TAG) {
                OutlinedTextField(
                    value = config.hailTagName,
                    onValueChange = { onConfigChange(config.copy(hailTagName = it)) },
                    label = { Text("雹标签名称（如：上课）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SwitchRow(
                title = "联动 Tasker / MacroDroid 广播",
                checked = config.enableBroadcastIntent,
                onCheckedChange = { onConfigChange(config.copy(enableBroadcastIntent = it)) }
            )
            if (config.enableBroadcastIntent) {
                OutlinedTextField(
                    value = config.customBroadcastAction,
                    onValueChange = { onConfigChange(config.copy(customBroadcastAction = it)) },
                    label = { Text("课后广播 Action") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            onDismiss = { showAppPicker = false },
            onSelect = { pkg, label ->
                onConfigChange(config.copy(targetAppPackage = pkg, targetAppLabel = label))
                showAppPicker = false
            }
        )
    }
    if (showHailAppPicker) {
        AppPickerDialog(
            onDismiss = { showHailAppPicker = false },
            onSelect = { pkg, label ->
                onConfigChange(config.copy(hailTargetPackage = pkg, hailTargetLabel = label))
                showHailAppPicker = false
            }
        )
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
