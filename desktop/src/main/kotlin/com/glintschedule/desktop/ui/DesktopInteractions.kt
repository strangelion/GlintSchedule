package com.glintschedule.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

enum class DesktopShortcutAction {
    TAB_1, TAB_2, TAB_3, TAB_4, TAB_5,
    OPEN_SETTINGS, TOGGLE_THEME, TOGGLE_HELP,
    PREV_WEEK, NEXT_WEEK, JUMP_TODAY,
    NEW_ITEM, REFRESH_SYNC,
    CLEAR_CHAT, TOGGLE_MEMORY,
    APPROVE_PENDING, ESCAPE
}

data class DesktopShortcutEvent(
    val action: DesktopShortcutAction,
    val seq: Long = System.nanoTime()
)

/**
 * Unified desktop interaction modifier supporting:
 * - Primary click
 * - Double click (optional)
 * - Left-button long-press -> [onContextMenu]
 * - Right-click (secondary button) -> [onContextMenu]
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.desktopContextTrigger(
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    onContextMenu: () -> Unit
): Modifier = this
    .pointerInput(onContextMenu) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    onContextMenu()
                }
            }
        }
    }
    .combinedClickable(
        onClick = onClick,
        onDoubleClick = onDoubleClick,
        onLongClick = onContextMenu
    )

@Composable
fun DesktopShortcutHelpDialog(onDismiss: () -> Unit) {
    val c = LocalDesktopColors.current
    val scrollState = rememberScrollState()
    Dialog(onDismissRequest = onDismiss) {
        DesktopCard(
            modifier = Modifier.width(520.dp).heightIn(max = 580.dp),
            cornerRadius = 20.dp,
            backgroundColor = c.card.copy(alpha = if (c.isDark) 0.95f else 0.97f)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(DesktopGlintIcons.Keyboard, null, tint = c.accent, modifier = Modifier.size(20.dp))
                        Text("快捷键与鼠标操作", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    DesktopIconButton(
                        icon = DesktopGlintIcons.Close,
                        contentDescription = "关闭",
                        onClick = onDismiss
                    )
                }
                HorizontalDivider(color = c.border.copy(alpha = 0.6f))

                Box(modifier = Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        ShortcutSectionTitle("全局切换")
                        ShortcutRow("Ctrl + 1 ~ 5", "切换 课表 / 清单 / 同步 / AI 助手 / 设置")
                        ShortcutRow("Ctrl + ,", "打开设置")
                        ShortcutRow("Ctrl + D", "切换深色 / 浅色外观")
                        ShortcutRow("F1 / Ctrl + /", "打开或关闭本说明")

                        ShortcutSectionTitle("课表 / 清单 / 同步")
                        ShortcutRow("Alt + ← / →", "切换上一周 / 下一周")
                        ShortcutRow("Shift + 滚轮", "在课表区域横向翻周")
                        ShortcutRow("Ctrl + T", "回到本周")
                        ShortcutRow("Ctrl + N", "新建课程 / 聚焦新待办输入框")
                        ShortcutRow("Ctrl + R / F5", "在同步页拉取手机端并检查冲突")

                        ShortcutSectionTitle("AI 助手")
                        ShortcutRow("Enter / Shift+Enter", "发送消息 / 插入换行")
                        ShortcutRow("↑ / ↓", "回溯历史输入")
                        ShortcutRow("Ctrl + Enter / Esc", "允许执行 / 拒绝当前审批操作")
                        ShortcutRow("Ctrl + M / Ctrl + K", "切换记忆抽屉 / 清空对话")

                        ShortcutSectionTitle("鼠标手势")
                        ShortcutRow("长按空白格拖动", "连续框选多节（如 2-6 节）快速建课")
                        ShortcutRow("长按或右键", "弹出课表、待办与对话的快捷菜单")
                        ShortcutRow("双击待办卡片", "快速标记完成或恢复未完成")
                    }
                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(scrollState),
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                    )
                }

                Spacer(Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    DesktopPrimaryButton(text = "知道了", onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ShortcutSectionTitle(title: String) {
    val c = LocalDesktopColors.current
    Text(
        text = title,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = c.accent,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun ShortcutRow(keys: String, desc: String) {
    val c = LocalDesktopColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = desc, fontSize = 12.5.sp, color = c.textPrimary, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(c.subtle)
                .border(0.7.dp, c.border, RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(text = keys, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, color = c.textSecondary)
        }
    }
}
