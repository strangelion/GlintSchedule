package com.glintschedule.app.ui.ai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glintschedule.app.ai.AiMcpPrefs
import com.glintschedule.app.ai.AiProviderType
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSegmentedControl

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    vm: AiAssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val ui by vm.uiState.collectAsState()

    val provider by AiMcpPrefs.providerType.collectAsState()
    val baseUrl by AiMcpPrefs.baseUrl.collectAsState()
    val apiKey by AiMcpPrefs.apiKey.collectAsState()
    val modelId by AiMcpPrefs.modelId.collectAsState()
    val cachedModels by AiMcpPrefs.cachedModels.collectAsState()
    val confirmAllWrites by AiMcpPrefs.confirmAllWrites.collectAsState()

    var showConfig by remember { mutableStateOf(apiKey.isBlank()) }
    var showKeyPlain by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) vm.attachImage(uri)
    }

    LaunchedEffect(ui.messages.size, ui.pendingConfirm, ui.loading) {
        if (ui.messages.isNotEmpty() || ui.pendingConfirm != null) {
            val target = (ui.messages.size + if (ui.pendingConfirm != null) 1 else 0 - 1).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
            .navigationBarsPadding()
    ) {
        PureHeaderBar(
            title = "AI 课表助手",
            subtitle = "${provider.code}${modelId.ifBlank { "未选模型" }} · ${if (apiKey.isBlank()) "未配置 Key" else "已就绪"}",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showConfig = !showConfig }) {
                    Icon(
                        GlintIcons.Settings,
                        contentDescription = "API 配置",
                        tint = if (showConfig) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { vm.clearChat() }) {
                    Icon(
                        GlintIcons.Sweep,
                        contentDescription = "清空对话",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        AnimatedVisibility(visible = showConfig) {
            PureCard(
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("API 接口配置", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.textPrimary)
                        Text(
                            "收起",
                            fontSize = 12.sp,
                            color = colors.accent,
                            modifier = Modifier.clickable { showConfig = false }.padding(4.dp)
                        )
                    }

                    PureSegmentedControl(
                        items = AiProviderType.entries.map { it.label },
                        selectedIndex = AiProviderType.entries.indexOf(provider),
                        onSelect = { idx ->
                            AiMcpPrefs.setProviderType(context, AiProviderType.entries[idx])
                        }
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { AiMcpPrefs.setBaseUrl(context, it) },
                        label = { Text("Base URL（支持中转站/自建）", fontSize = 12.sp) },
                        placeholder = { Text(provider.defaultBaseUrl, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = aiFieldColors(colors)
                    )

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { AiMcpPrefs.setApiKey(context, it) },
                        label = { Text("API Key（仅存本机，绝不上传或暴露给 MCP）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Text(
                                if (showKeyPlain) "隐藏" else "显示",
                                fontSize = 11.5.sp,
                                color = colors.accent,
                                modifier = Modifier
                                    .clickable { showKeyPlain = !showKeyPlain }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = aiFieldColors(colors)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = modelId,
                            onValueChange = { AiMcpPrefs.setModelId(context, it) },
                            label = { Text("模型 ID", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = aiFieldColors(colors)
                        )
                        OutlinedButton(
                            onClick = { vm.fetchModels() },
                            enabled = !ui.fetchingModels,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            if (ui.fetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(GlintIcons.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("拉取模型", fontSize = 12.sp)
                            }
                        }
                    }

                    ui.modelFetchMessage?.let { msg ->
                        Text(msg, fontSize = 11.5.sp, color = colors.textSecondary)
                    }

                    if (cachedModels.isNotEmpty()) {
                        if (cachedModels.size > 10) {
                            OutlinedTextField(
                                value = modelSearch,
                                onValueChange = { modelSearch = it },
                                placeholder = { Text("筛选模型（共 ${cachedModels.size} 个）", fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = aiFieldColors(colors)
                            )
                        }
                        val shown = cachedModels.filter {
                            modelSearch.isBlank() || it.contains(modelSearch, ignoreCase = true)
                        }.take(24)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            shown.forEach { m ->
                                val selected = m == modelId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.accent else colors.cardSubtle)
                                        .border(
                                            0.8.dp,
                                            if (selected) colors.accent else colors.border,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { AiMcpPrefs.setModelId(context, m) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        m,
                                        fontSize = 11.sp,
                                        color = if (selected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    SwitchRow(
                        title = "所有修改操作均需我手动确认",
                        subtitle = "关闭时仅删除/清除异动等高风险操作弹出确认卡片",
                        checked = confirmAllWrites,
                        onCheckedChange = { AiMcpPrefs.setConfirmAllWrites(context, it) }
                    )
                }
            }
        }

        // Chat stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            if (ui.messages.isEmpty()) {
                item {
                    AiEmptyState(
                        onPickPrompt = { prompt ->
                            if (apiKey.isBlank()) showConfig = true
                            else vm.sendMessage(prompt)
                        },
                        onPickImage = { imagePicker.launch("image/*") }
                    )
                }
            }

            items(ui.messages, key = { it.id }) { bubble ->
                AiBubbleView(bubble = bubble)
            }

            ui.pendingConfirm?.let { pending ->
                item {
                    ConfirmToolCard(
                        pending = pending,
                        onAllow = { vm.resolvePendingConfirm(true) },
                        onDeny = { vm.resolvePendingConfirm(false) }
                    )
                }
            }

            if (ui.loading || ui.loadingStatus != null) {
                item {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.card)
                            .border(0.8.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.8.dp,
                            color = colors.accent
                        )
                        Text(
                            ui.loadingStatus ?: "处理中...",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }

        // Input dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.card)
                .border(0.6.dp, colors.border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ui.pendingImage?.let { img ->
                val bmp = remember(img.jpegBytes) {
                    BitmapFactory.decodeByteArray(img.jpegBytes, 0, img.jpegBytes.size)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardSubtle)
                        .padding(6.dp)
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "已选截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("已附加截图", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("${img.width}×${img.height} · ${(img.jpegBytes.size / 1024)} KB", fontSize = 11.sp, color = colors.textSecondary)
                    }
                    IconButton(onClick = { vm.clearPendingImage() }, modifier = Modifier.size(28.dp)) {
                        Icon(GlintIcons.Close, "移除图片", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.cardSubtle)
                ) {
                    Icon(
                        GlintIcons.ImageFrame,
                        contentDescription = "上传截图",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("发指令或上传课表/考试截图…", fontSize = 13.sp, color = colors.textMuted) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    colors = aiFieldColors(colors)
                )

                val isBusy = ui.loading
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isBusy) colors.danger else colors.accent)
                        .clickable {
                            if (isBusy) {
                                vm.cancelActive()
                            } else {
                                if (apiKey.isBlank()) {
                                    showConfig = true
                                } else {
                                    val toSend = inputText
                                    inputText = ""
                                    vm.sendMessage(toSend)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isBusy) GlintIcons.Close else GlintIcons.Send,
                        contentDescription = if (isBusy) "停止" else "发送",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiEmptyState(
    onPickPrompt: (String) -> Unit,
    onPickImage: () -> Unit
) {
    val colors = LocalPureColors.current
    val suggestions = listOf(
        "看看今天和明天有什么课",
        "设置国庆 10月1日-7日 放假，10月10日补周三课",
        "切换为小米风格并开启流光棱镜液态玻璃",
        "把默认课前提醒改为提前 20 分钟并静音"
    )
    PureCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GlintIcons.Sparkles, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                Text("支持 o/ 与 a/ 多模态 API", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
            }
            Text(
                "可以直接上传课表/考试通知截图，或用自然语言控制课程增删改、放假调休、精准时间考试、待办作业、自动化规则（含雹解冻/冻结）以及所有外观设置。",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { s ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft)
                            .clickable { onPickPrompt(s) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(s, fontSize = 11.5.sp, color = colors.accent, fontWeight = FontWeight.Medium)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardSubtle)
                        .border(0.8.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable { onPickImage() }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("上传课表/考试截图", fontSize = 11.5.sp, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun AiBubbleView(bubble: AiChatBubble) {
    val colors = LocalPureColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (bubble.isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (bubble.toolChips.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bubble.toolChips.forEach { chip ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chip.ok) colors.success.copy(alpha = 0.12f) else colors.dangerSoft)
                            .border(
                                0.6.dp,
                                if (chip.ok) colors.success.copy(alpha = 0.4f) else colors.danger.copy(alpha = 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            chip.name,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (chip.ok) colors.success else colors.danger
                        )
                        Text(
                            chip.summary,
                            fontSize = 11.sp,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (bubble.text.isNotBlank() || bubble.imageBytes != null) {
            val bg = when {
                bubble.isUser -> colors.accent
                bubble.isError -> colors.dangerSoft
                else -> colors.card
            }
            val fg = when {
                bubble.isUser -> Color.White
                bubble.isError -> colors.danger
                else -> colors.textPrimary
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .then(
                        if (!bubble.isUser) Modifier.border(0.7.dp, if (bubble.isError) colors.danger.copy(alpha = 0.3f) else colors.border, RoundedCornerShape(16.dp))
                        else Modifier
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bubble.imageBytes?.let { bytes ->
                    val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "用户截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
                if (bubble.text.isNotBlank()) {
                    Text(bubble.text, color = fg, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun ConfirmToolCard(
    pending: PendingToolConfirm,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    val colors = LocalPureColors.current
    PureCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (pending.isDestructive) colors.danger.copy(alpha = 0.55f) else colors.accent.copy(alpha = 0.45f),
                    RoundedCornerShape(colors.cardRadius)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    GlintIcons.Shield,
                    null,
                    tint = if (pending.isDestructive) colors.danger else colors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    if (pending.isDestructive) "高风险操作确认" else "修改操作确认",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (pending.isDestructive) colors.danger else colors.textPrimary
                )
            }
            Text(pending.readableSummary, fontSize = 13.sp, color = colors.textPrimary, fontWeight = FontWeight.Medium)
            Text(
                "工具：${pending.call.name}",
                fontSize = 11.sp,
                color = colors.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("拒绝", fontSize = 12.5.sp, color = colors.textSecondary)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pending.isDestructive) colors.danger else colors.accent)
                        .clickable { onAllow() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("允许执行", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun aiFieldColors(colors: com.glintschedule.app.ui.theme.PureColors) =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.accent
    )
