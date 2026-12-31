package com.glintschedule.app.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * Compact pill chip used for date/time triggers and HyperOS-style segmented tabs.
 */
@Composable
fun GlintPillChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) colors.accent else colors.cardSubtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) Color.White else colors.textPrimary,
            maxLines = 1
        )
    }
}

private const val CAL_BASE_YEAR = 1970
private const val CAL_TOTAL_MONTHS = 2400 // 1970..2169

private fun monthToCalPage(ym: YearMonth): Int =
    ((ym.year - CAL_BASE_YEAR) * 12 + (ym.monthValue - 1)).coerceIn(0, CAL_TOTAL_MONTHS - 1)

private fun calPageToMonth(page: Int): YearMonth {
    val safe = page.coerceIn(0, CAL_TOTAL_MONTHS - 1)
    return YearMonth.of(CAL_BASE_YEAR + safe / 12, safe % 12 + 1)
}

/**
 * HyperOS-inspired inline expandable Monday-first calendar grid with smooth
 * horizontal month swiping (HorizontalPager) and inline year/month selector.
 */
@Composable
fun GlintInlineCalendar(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val today = remember { LocalDate.now() }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = monthToCalPage(YearMonth.from(selectedDate)),
        pageCount = { CAL_TOTAL_MONTHS }
    )
    var showMonthPicker by remember { mutableStateOf(false) }

    val displayMonth = calPageToMonth(pagerState.currentPage)

    LaunchedEffect(selectedDate.year, selectedDate.monthValue) {
        val targetPage = monthToCalPage(YearMonth.from(selectedDate))
        if (!pagerState.isScrollInProgress && pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val delta = if (showMonthPicker) -12 else -1
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + delta).coerceIn(0, CAL_TOTAL_MONTHS - 1))
                        }
                    }
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = GlintIcons.ChevronLeft,
                    contentDescription = "上个月",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showMonthPicker = !showMonthPicker }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${displayMonth.year}/${String.format("%02d", displayMonth.monthValue)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = if (showMonthPicker) GlintIcons.ChevronUp else GlintIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.accentSoft)
                        .clickable {
                            showMonthPicker = false
                            scope.launch { pagerState.animateScrollToPage(monthToCalPage(YearMonth.from(today))) }
                            onSelectDate(today)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("今天", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val delta = if (showMonthPicker) 12 else 1
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + delta).coerceIn(0, CAL_TOTAL_MONTHS - 1))
                        }
                    }
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = GlintIcons.ChevronRight,
                    contentDescription = "下个月",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (showMonthPicker) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0 until 4) {
                            val monthNum = row * 4 + col + 1
                            val isCurrent = displayMonth.monthValue == monthNum
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCurrent) colors.accent else colors.cardSubtle)
                                    .clickable {
                                        val target = YearMonth.of(displayMonth.year, monthNum)
                                        showMonthPicker = false
                                        scope.launch { pagerState.scrollToPage(monthToCalPage(target)) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${monthNum}月",
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isCurrent) Color.White else colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Fixed weekday header (Monday first)
            val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
            Row(modifier = Modifier.fillMaxWidth()) {
                weekLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        color = colors.textMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            // Smooth horizontal swipe between months
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) { page ->
                val pageMonth = calPageToMonth(page)
                val firstDay = pageMonth.atDay(1)
                val leadingBlanks = firstDay.dayOfWeek.value - 1
                val daysInMonth = pageMonth.lengthOfMonth()
                val rows = (leadingBlanks + daysInMonth + 6) / 7

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - leadingBlanks + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = pageMonth.atDay(dayNum)
                                    val isSelected = date == selectedDate
                                    val isToday = date == today
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1.15f)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) colors.accent else Color.Transparent)
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(1.2.dp, colors.accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                } else Modifier
                                            )
                                            .clickable { onSelectDate(date) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            fontSize = 14.sp,
                                            fontWeight = when {
                                                isSelected || isToday -> FontWeight.SemiBold
                                                else -> FontWeight.Normal
                                            },
                                            color = when {
                                                isSelected -> Color.White
                                                isToday -> colors.accent
                                                else -> colors.textPrimary
                                            }
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1.15f))
                                }
                            }
                        }
                    }
                    // Keep consistent 6-row height so swiping between 4/5/6-row months doesn't jump
                    for (extra in rows until 6) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            repeat(7) {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1.15f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Smooth vertical snap-scroll wheel time picker (HyperOS / iOS style, 3 visible rows).
 */
@Composable
fun GlintInlineTimeWheel(
    hour: Int,
    minute: Int,
    onTimeChange: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val safeHour = hour.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "时",
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(88.dp)
                )
                Spacer(Modifier.width(28.dp))
                Text(
                    text = "分",
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(88.dp)
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(132.dp),
                contentAlignment = Alignment.Center
            ) {
                // Subtle selection band behind the center row
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft.copy(alpha = if (colors.isDark) 0.35f else 0.50f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SnapNumberWheel(
                        range = 0..23,
                        value = safeHour,
                        onValueChange = { newH -> onTimeChange(newH, safeMinute) },
                        modifier = Modifier.width(88.dp)
                    )
                    Text(
                        text = ":",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(28.dp)
                    )
                    SnapNumberWheel(
                        range = 0..59,
                        value = safeMinute,
                        onValueChange = { newM -> onTimeChange(safeHour, newM) },
                        modifier = Modifier.width(88.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SnapNumberWheel(
    range: IntRange,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPureColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val values = remember(range) { range.toList() }
    val count = values.size
    val loopCycles = 400
    val totalVirtualItems = count * loopCycles
    val midCycle = loopCycles / 2
    val itemHeight = 44.dp
    val halfItemPx = remember(density) { with(density) { (itemHeight / 2).toPx() } }

    val initialValIdx = values.indexOf(value).coerceAtLeast(0)
    // Center row is always firstVisibleItemIndex + 1 (3 visible rows, no spacer items needed when looping).
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (midCycle * count + initialValIdx - 1).coerceAtLeast(0)
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centeredVirtualIdx by remember {
        derivedStateOf {
            val offsetBias = if (listState.firstVisibleItemScrollOffset > halfItemPx) 1 else 0
            (listState.firstVisibleItemIndex + 1 + offsetBias).coerceIn(0, totalVirtualItems - 1)
        }
    }
    val centeredValue = values[((centeredVirtualIdx % count) + count) % count]

    LaunchedEffect(value) {
        val targetIdx = values.indexOf(value)
        if (targetIdx >= 0 && !listState.isScrollInProgress && centeredValue != value) {
            val currentMod = ((centeredVirtualIdx % count) + count) % count
            var delta = targetIdx - currentMod
            if (delta > count / 2) delta -= count
            if (delta < -count / 2) delta += count
            val newTopIdx = (centeredVirtualIdx + delta - 1).coerceIn(0, totalVirtualItems - 3)
            listState.scrollToItem(newTopIdx)
        }
    }

    var lastEmitted by remember { mutableStateOf(value) }
    LaunchedEffect(centeredValue) {
        if (centeredValue != lastEmitted) {
            lastEmitted = centeredValue
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onValueChange(centeredValue)
        }
    }

    // Consume leftover vertical scroll/fling so dragging the wheel never collapses a ModalBottomSheet.
    val sheetGuardConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = Offset(0f, available.y)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(0f, available.y)
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        modifier = modifier
            .height(itemHeight * 3)
            .nestedScroll(sheetGuardConnection),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(totalVirtualItems) { virtualIdx ->
            val num = values[virtualIdx % count]
            val isSelected = virtualIdx == centeredVirtualIdx
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clickable {
                        scope.launch {
                            listState.animateScrollToItem((virtualIdx - 1).coerceIn(0, totalVirtualItems - 3))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = String.format("%02d", num),
                    fontSize = if (isSelected) 24.sp else 17.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) colors.accent else colors.textSecondary.copy(alpha = 0.52f)
                )
            }
        }
    }
}

/**
 * Convenience inline row + collapsible calendar/time panel inside a PureCard.
 */
@Composable
fun GlintInlineDateTimeRow(
    label: String,
    date: LocalDate,
    dateExpanded: Boolean,
    onToggleDate: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    showTime: Boolean = false,
    hour: Int = 0,
    minute: Int = 0,
    timeExpanded: Boolean = false,
    onToggleTime: () -> Unit = {},
    onTimeChange: (Int, Int) -> Unit = { _, _ -> }
) {
    val colors = LocalPureColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlintPillChip(
                    text = "${date.year}/${String.format("%02d", date.monthValue)}/${String.format("%02d", date.dayOfMonth)}",
                    active = dateExpanded,
                    onClick = onToggleDate
                )
                if (showTime) {
                    GlintPillChip(
                        text = String.format("%02d:%02d", hour, minute),
                        active = timeExpanded,
                        onClick = onToggleTime
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = dateExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = colors.border.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                GlintInlineCalendar(selectedDate = date, onSelectDate = onSelectDate)
            }
        }
        AnimatedVisibility(
            visible = showTime && timeExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = colors.border.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                GlintInlineTimeWheel(hour = hour, minute = minute, onTimeChange = onTimeChange)
            }
        }
    }
}
