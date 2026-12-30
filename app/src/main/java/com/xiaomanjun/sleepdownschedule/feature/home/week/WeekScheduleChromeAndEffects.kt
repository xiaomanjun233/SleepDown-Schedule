package com.xiaomanjun.sleepdownschedule.feature.home.week

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.layout.minimumWeekTimelineRowHeightDp
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleAdjustmentForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.feature.home.WeekDayTimeline
import com.xiaomanjun.sleepdownschedule.feature.home.HomeReadableText
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun WeekSchedulePagerEffects(
    pagerState: PagerState,
    totalWeeks: Int,
    displayWeek: Int,
    returnToCurrentWeekRequest: Int,
    weekTail: WeekPageTailMotion,
    weekHeaderPreview: State<Int?>,
    programmaticPage: () -> Int,
    onProgrammaticPageChange: (Int) -> Unit,
    weekJump: () -> AdjacentWeekJump?,
    onWeekJumpChange: (AdjacentWeekJump?) -> Unit,
    onSwipeWeek: (Int) -> Unit,
    onWeekHeaderPreview: (Int?) -> Unit,
    onWeekJumpSettled: (Int) -> Unit
) {
    val latestDisplayWeek by rememberUpdatedState(displayWeek)
    val latestReturnRequest by rememberUpdatedState(returnToCurrentWeekRequest)
    val latestSwipeWeek by rememberUpdatedState(onSwipeWeek)
    val latestWeekHeaderPreview by rememberUpdatedState(onWeekHeaderPreview)
    val latestWeekJumpSettled by rememberUpdatedState(onWeekJumpSettled)

    LaunchedEffect(pagerState) {
        try {
            snapshotFlow { weekHeaderPreview.value }.collect { latestWeekHeaderPreview(it) }
        } finally {
            latestWeekHeaderPreview(null)
        }
    }
    LaunchedEffect(pagerState, totalWeeks) {
        // Publish user swipes only after settling. Programmatic changes already own displayWeek.
        snapshotFlow {
            if (!pagerState.isScrollInProgress && programmaticPage() < 0) pagerState.settledPage else null
        }.distinctUntilChanged().collect { page ->
            if (page != null) {
                val settledWeek = (page + 1).coerceIn(1, totalWeeks.coerceAtLeast(1))
                if (settledWeek != latestDisplayWeek) latestSwipeWeek(settledWeek - latestDisplayWeek)
            }
        }
    }
    LaunchedEffect(pagerState, totalWeeks) {
        // Finish the currently visible pair, then consume the newest request. Intermediate rapid
        // clicks never become a queue of pages, and the settled observer cannot undo a pending jump.
        var handledReturnRequest = latestReturnRequest
        snapshotFlow { latestDisplayWeek to latestReturnRequest }.collect {
            fun targetPage() = (latestDisplayWeek - 1).coerceIn(0, pagerState.pageCount - 1)
            var moved = false
            try {
                while (pagerState.settledPage != targetPage() ||
                    abs(pagerState.currentPageOffsetFraction) > 0.00001f) {
                    moved = true
                    val target = targetPage()
                    onProgrammaticPageChange(target)
                    weekTail.leadFromTop()
                    val source = pagerState.currentPage
                    if (source != target) {
                        val jump = AdjacentWeekJump(source, target)
                        onWeekJumpChange(jump)
                        // Relocate the SAME visible week beside the destination before moving.
                        // requestScrollToPage bypasses key-based position retention for this rebase.
                        pagerState.requestScrollToPage(jump.sourceSlot)
                        weekTail.snapTo(jump.sourceSlot.toFloat())
                        // The destination is adjacent but still outside the tail's visible range.
                        // Mount and record its glass before the leading group starts moving.
                        withFrameNanos { }
                        withFrameNanos { }
                    }
                    pagerState.animateScrollToPage(
                        target,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 350f)
                    )
                    weekTail.awaitSettled()
                    // The substituted source is now completely offscreen, including its tail.
                    onWeekJumpChange(null)
                }
            } finally {
                weekJump()?.let { interrupted ->
                    val visiblePage = interrupted.logicalPage(pagerState.currentPage)
                        .coerceIn(0, pagerState.pageCount - 1)
                    onWeekJumpChange(null)
                    pagerState.requestScrollToPage(visiblePage)
                    weekTail.snapTo(visiblePage.toFloat())
                }
                onProgrammaticPageChange(-1)
            }
            if (moved || handledReturnRequest != latestReturnRequest) {
                handledReturnRequest = latestReturnRequest
                // Let the substituted page leave composition and draw once before recording
                // a new chrome/glass scene for the destination week.
                withFrameNanos { }
                withFrameNanos { }
                latestWeekJumpSettled(pagerState.settledPage + 1)
            }
        }
    }
}

@Composable
internal fun WeekScheduleEditEffects(
    state: AppState,
    displayWeek: Int,
    weekEditMode: Boolean,
    weekEditOverlay: WeekEditOverlayController,
    pagerState: PagerState,
    scrollState: ScrollState,
    weekAddition: WeekCourseAddition?,
    programmaticPage: () -> Int,
    coursesForWeek: (Int) -> List<CourseEntity>,
    onSwipeWeek: (Int) -> Unit,
    onRetainEditOverflowChange: (Boolean) -> Unit
) {
    val density = LocalDensity.current
    val latestState by rememberUpdatedState(state)
    val latestDisplayWeek by rememberUpdatedState(displayWeek)
    val latestWeekCourses by rememberUpdatedState(coursesForWeek)
    val latestSwipeWeek by rememberUpdatedState(onSwipeWeek)
    val pageEdgePx = with(density) { 28.dp.toPx() }
    val pageDragThresholdPx = with(density) { 12.dp.toPx() }

    LaunchedEffect(weekEditOverlay, pagerState, pageEdgePx) {
        snapshotFlow {
            val request = weekEditOverlay.request
            if (request == null || !weekEditOverlay.gestureActive || !weekEditOverlay.rootOwnsMoveGesture ||
                request.mode != WeekEditOverlayMode.Move ||
                abs(weekEditOverlay.offsetX) + abs(weekEditOverlay.offsetY) < pageDragThresholdPx) 0
            else {
                val left = request.sourceBounds.left - request.columnFor(request.dayIndex) * request.gridColumnWidthPx
                weekDragEdgeDirection(
                    weekEditOverlay.pointerPosition.x,
                    left,
                    left + request.weekdayCount * request.gridColumnWidthPx,
                    pageEdgePx,
                    request.destinationWeek,
                    latestState.config.totalWeeks
                )
            }
        }.distinctUntilChanged().collectLatest { direction ->
            if (direction == 0) return@collectLatest
            var dwell = 450L
            while (true) {
                delay(dwell)
                val request = weekEditOverlay.request ?: break
                if (!weekEditOverlay.gestureActive) break
                if (pagerState.isScrollInProgress || programmaticPage() >= 0) continue
                val target = (request.destinationWeek + direction).coerceIn(1, latestState.config.totalWeeks)
                if (target == request.destinationWeek) break
                weekEditOverlay.moveToWeek(target, latestWeekCourses(target))
                latestSwipeWeek(target - latestDisplayWeek)
                dwell = 650L
            }
        }
    }
    LaunchedEffect(weekEditMode) {
        if (weekEditMode) {
            onRetainEditOverflowChange(true)
        } else {
            delay(150)
            onRetainEditOverflowChange(false)
        }
    }
    LaunchedEffect(weekEditOverlay, weekEditMode) {
        if (!weekEditMode) weekEditOverlay.clear()
    }
    val handoff = weekEditOverlay.handoff
    LaunchedEffect(state.courses, displayWeek, handoff) {
        if (handoff != null && weekEditCommitTargetPresent(state.courses, handoff.key, handoff.week)) {
            // The target card reports its measured bounds through onGloballyPositioned. Waiting for
            // an unconditional extra frame here made the floating card settle, then visibly hover
            // while Room/Flow completed the handoff. Mark commit readiness immediately and let the
            // measured-target gate decide the exact ownership frame.
            weekEditOverlay.completeCommitHandoff(handoff)
        }
    }
    LaunchedEffect(weekAddition, scrollState, pagerState, weekEditMode) {
        if (weekAddition == null) return@LaunchedEffect
        if (weekEditMode) weekAddition.clear()
        else snapshotFlow { scrollState.isScrollInProgress || pagerState.isScrollInProgress }
            .collect { if (it) weekAddition.clear() }
    }
}

@Composable
internal fun Modifier.weekScheduleMoveGestureHost(
    weekEditOverlay: WeekEditOverlayController,
    config: ScheduleConfigEntity,
    displayWeek: Int,
    latestDisplayWeek: () -> Int,
    latestSwipeWeek: (Int) -> Unit,
    overlayScreenHeightPx: Float,
    overlayEdgePx: Float,
    dragPaddingPx: Float,
    onUpdateCourseSingleWeek: (CourseEntity, CourseEntity, Int) -> Unit
): Modifier = weekMoveGestureHost(
    controller = weekEditOverlay,
    onDrag = { weekEditOverlay.drag(it, overlayScreenHeightPx, overlayEdgePx, dragPaddingPx) },
    onFinish = { velocity ->
        val request = weekEditOverlay.request
        val saved = weekEditOverlay.finishMove(
            velocity = velocity,
            canMoveToWeekday = { day ->
                scheduleAdjustmentForDate(
                    config,
                    scheduleWeekStartDate(config, request?.destinationWeek ?: displayWeek)
                        .plusDays(scheduleWeekdayOffset(config, day))
                ) == null
            },
            onUpdateCourseSingleWeek = onUpdateCourseSingleWeek
        )
        if (!saved && request != null && request.destinationWeek != request.editWeek) {
            latestSwipeWeek(request.editWeek - latestDisplayWeek())
        }
    },
    onCancel = {
        val source = weekEditOverlay.request?.editWeek
        weekEditOverlay.cancelGesture()
        if (source != null && source != latestDisplayWeek()) latestSwipeWeek(source - latestDisplayWeek())
    }
)

@Composable
internal fun WeekScheduleHeaderBar(
    config: ScheduleConfigEntity,
    courses: List<CourseEntity>,
    displayWeek: Int,
    previewWeek: Int?,
    today: LocalDate,
    topSpacerHeight: Dp,
    rowHeaderWidth: Dp,
    weekGridEndPadding: Dp,
    textColor: ComposeColor,
    headerBackdrop: Backdrop?,
    onSwipeWeek: (Int) -> Unit
) {
    val strings = LocalContext.current.resources
    val weekHeaderOuterHorizontalPadding = 4.dp
    val weekHeaderLeadingSlotWidth =
        (rowHeaderWidth - weekHeaderOuterHorizontalPadding).coerceAtLeast(0.dp)
    val weekHeaderLabelsEndPadding =
        (weekGridEndPadding - weekHeaderOuterHorizontalPadding).coerceAtLeast(0.dp)
    Spacer(Modifier.height(topSpacerHeight))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .homeSwitchGroup(0f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        WeekSwitchButton(-1, config, headerBackdrop, enabled = displayWeek > 1) { onSwipeWeek(-1) }
        WeekHeaderCrossfade(
            target = scheduleWeekStartDate(config, previewWeek ?: displayWeek, today),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) { start ->
            val end = start.plusDays(6)
            HomeReadableText(
                text = "${start.monthValue}/${start.dayOfMonth}–${end.monthValue}/${end.dayOfMonth}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = textColor
            )
        }
        WeekSwitchButton(1, config, headerBackdrop, enabled = displayWeek < config.totalWeeks) { onSwipeWeek(1) }
    }
    Box(
        modifier = Modifier
            .height(46.dp)
            .fillMaxWidth()
            .padding(horizontal = weekHeaderOuterHorizontalPadding, vertical = 4.dp)
            .homeSwitchGroup(0f),
        contentAlignment = Alignment.Center
    ) {
        WeekHeaderPill(headerBackdrop, config, selected = false) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.width(weekHeaderLeadingSlotWidth).fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.getString(R.string.course_periods),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        textAlign = TextAlign.Center
                    )
                }
                WeekdayHeaderLabels(
                    displayWeek = previewWeek ?: displayWeek,
                    courses = courses,
                    config = config,
                    today = today,
                    textColor = textColor,
                    endPadding = weekHeaderLabelsEndPadding,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
internal fun WeekPeriodTimeRail(
    rowHeaderWidth: Dp,
    cardHeight: Dp,
    displayBaseline: List<PeriodEntity>,
    timeGrid: WeekTimeSlotGrid,
    showingCurrentWeek: Boolean,
    todayTimeline: WeekDayTimeline,
    activePeriodIndex: Int?,
    textColor: ComposeColor
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .width(rowHeaderWidth)
            .fillMaxHeight()
            .zIndex(2f)
    ) {
        // When the row is too short to render the full period-number plus
        // two-time-line stack without clipping, keep only the period number.
        val showTimeColumn =
            cardHeight.value >= minimumWeekTimelineRowHeightDp(density.fontScale)
        displayBaseline.forEachIndexed { rowIndex, period ->
            if (rowIndex in timeGrid.collapsedRows) return@forEachIndexed
            val displayedPeriod = if (showingCurrentWeek) {
                todayTimeline.periods.firstOrNull { it.periodIndex == period.periodIndex } ?: period
            } else period
            Box(
                modifier = Modifier
                    .offset(y = timeGrid.rowTops[rowIndex].dp)
                    .height(cardHeight)
                    .fillMaxWidth()
                    .homeSwitchGroup(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val isCurrent = activePeriodIndex == period.periodIndex
                    val isSpecialCurrent = showingCurrentWeek && isCurrent && todayTimeline.exceptionalActivePeriod
                    Box(
                        modifier = if (isCurrent) Modifier
                            .background(
                                ComposeColor(if (isSpecialCurrent) 0xFFFFC247 else 0xFF0A84FF),
                                RoundedRectangle(5.dp)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                        else Modifier,
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCurrent) {
                            Text(
                                period.periodIndex.toString(),
                                fontSize = 13.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                color = ComposeColor.White
                            )
                        } else {
                            HomeReadableText(
                                period.periodIndex.toString(),
                                fontSize = 13.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                color = textColor
                            )
                        }
                    }
                    if (showTimeColumn) {
                        HomeReadableText(
                            displayedPeriod.startTime,
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            color = textColor.copy(alpha = 0.86f)
                        )
                        HomeReadableText(
                            displayedPeriod.endTime,
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            color = textColor.copy(alpha = 0.86f)
                        )
                    }
                }
            }
        }
        if (showTimeColumn) timeGrid.clockBands.forEach { band ->
            Column(
                Modifier.offset(y = band.top.dp).height(band.height.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                HomeReadableText(band.start.toString(), fontSize = 9.sp, lineHeight = 11.sp, color = textColor)
                HomeReadableText(band.end.toString(), fontSize = 9.sp, lineHeight = 11.sp, color = textColor.copy(alpha = 0.86f))
            }
        }
        timeGrid.bands.filter { !it.inGrid }.forEach { band ->
            Column(
                Modifier.offset(y = band.top.dp).height(band.height.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                HomeReadableText(band.slot.startTime, fontSize = 10.sp, lineHeight = 12.sp, color = textColor)
                HomeReadableText(band.slot.endTime, fontSize = 10.sp, lineHeight = 12.sp, color = textColor.copy(alpha = 0.86f))
            }
        }
    }
}
