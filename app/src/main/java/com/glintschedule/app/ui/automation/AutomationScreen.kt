package com.glintschedule.app.ui.automation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.ui.theme.PureSegmentedControl
import kotlinx.coroutines.launch

@Composable
fun AutomationScreen(
    state: AppUiState,
    onSaveSemesterConfig: (SemesterConfigEntity) -> Unit,
    onTestPreClass: (PreClassActionConfig, Int) -> Unit,
    onTestPostClass: (PostClassActionConfig) -> Unit,
    onOpenPermissionDoctor: () -> Unit,
    onEditCourse: (Long) -> Unit
) {
    val colors = LocalPureColors.current
    val cfg = state.semesterConfig
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val scope = rememberCoroutineScope()
    var leadMinutes by remember(cfg.defaultPreClassLeadMinutes) { mutableIntStateOf(cfg.defaultPreClassLeadMinutes) }
    var postDelay by remember(cfg.defaultPostClassDelayMinutes) { mutableIntStateOf(cfg.defaultPostClassDelayMinutes) }
    var preConfig by remember(cfg.defaultPreActionsJson) { mutableStateOf(AutomationRuleResolver.decodePre(cfg.defaultPreActionsJson)) }
    var postConfig by remember(cfg.defaultPostActionsJson) { mutableStateOf(AutomationRuleResolver.decodePost(cfg.defaultPostActionsJson)) }

    val customCourses = state.courses.filter { it.course.overrideAutomation }

    fun persist(
        lead: Int = leadMinutes,
        delay: Int = postDelay,
        pre: PreClassActionConfig = preConfig,
        post: PostClassActionConfig = postConfig
    ) {
        onSaveSemesterConfig(
            cfg.copy(
                defaultPreClassLeadMinutes = lead,
                defaultPostClassDelayMinutes = delay,
                defaultPreActionsJson = AutomationRuleResolver.encodePre(pre),
                defaultPostActionsJson = AutomationRuleResolver.encodePost(post)
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(
            title = "自动化",
            subtitle = "静音 · 勿扰 · 亮度 · 多冻结工具联动",
            actions = {
                PureIconActionButton(
                    icon = GlintIcons.Shield,
                    contentDescription = "权限体检",
                    tint = colors.accent,
                    onClick = onOpenPermissionDoctor
                )
            }
        )

        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onTestPreClass(preConfig, leadMinutes) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(GlintIcons.Play, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("测课前提醒", fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { onTestPostClass(postConfig) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("测课后恢复", fontSize = 13.sp)
                        }
                    }

                    PureSegmentedControl(
                        items = listOf("课前动作", "课后恢复", "单课规则(${customCourses.size})"),
                        selectedIndex = pagerState.currentPage,
                        onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } }
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) { page ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .padding(bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (page) {
                            0 -> PreClassRuleEditor(
                                leadMinutes = leadMinutes,
                                onLeadMinutesChange = { leadMinutes = it; persist(lead = it) },
                                config = preConfig,
                                onConfigChange = { preConfig = it; persist(pre = it) }
                            )
                            1 -> PostClassRuleEditor(
                                delayMinutes = postDelay,
                                onDelayMinutesChange = { postDelay = it; persist(delay = it) },
                                config = postConfig,
                                onConfigChange = { postConfig = it; persist(post = it) }
                            )
                            else -> PureCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (customCourses.isEmpty()) {
                                        Text(
                                            "目前所有课程均跟随全局规则。\n在课表中点开任意课程，选择「编辑 / 自动化」即可为单门课单独设置规则。",
                                            fontSize = 12.5.sp,
                                            color = colors.textSecondary
                                        )
                                    } else {
                                        customCourses.forEachIndexed { idx, cws ->
                                            if (idx > 0) {
                                                HorizontalDivider(thickness = 0.6.dp, color = colors.border)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onEditCourse(cws.course.id) }
                                                    .padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    cws.course.name,
                                                    modifier = Modifier.weight(1f),
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    "提前${cws.course.preClassLeadMinutes ?: leadMinutes}分钟",
                                                    fontSize = 12.sp,
                                                    color = colors.accent
                                                )
                                                Icon(GlintIcons.ChevronRight, null, tint = colors.textMuted)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
