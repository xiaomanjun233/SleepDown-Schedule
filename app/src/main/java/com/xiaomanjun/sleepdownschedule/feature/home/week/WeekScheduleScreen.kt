package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.WeekDockScrollPadding
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalCourseTextMotionFrozen
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalHomeTextContrastFrozen
import com.xiaomanjun.sleepdownschedule.currentTimelinePeriod
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleDisplayWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.adjustedTeachingWeekForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeSegments
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleAdjustmentForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleDisplayWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekForDateOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.domain.schedule.teachingDateForSchedule
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePagerStartOverflow
import com.xiaomanjun.sleepdownschedule.feature.home.TrackHomeWallpaperTextMotion
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarOverflowClip
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarOverflowViewport
import com.xiaomanjun.sleepdownschedule.feature.home.rememberWeekTime
import com.xiaomanjun.sleepdownschedule.feature.home.weekDayTimeline
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.scheduleWeekStartDate

@Composable
internal fun SinglePillWeekScheduleScreen(
    state: AppState,
    displayWeek: Int,
    returnToCurrentWeekRequest: Int = 0,
    adaptiveMetrics: HomeAdaptiveMetrics,
    cardHeight: Dp,
    cardColor: ComposeColor,
    textColor: ComposeColor,
    backdrops: WeekScheduleBackdrops,
    hostCallbacks: WeekScheduleHostCallbacks,
    editCallbacks: WeekScheduleEditCallbacks = WeekScheduleEditCallbacks(),
    style: WeekViewStyle = WeekViewStyle.BOUNDLESS
) {
    val boundless = style == WeekViewStyle.BOUNDLESS
    val weekEditMode = editCallbacks.weekEditMode
    val scrollState = rememberScrollState()
    val weekAddition = LocalWeekCourseAddition.current
    val weekEditOverlay = rememberWeekEditOverlayController(scrollState = scrollState, scheduleId = state.config.id)
    val rowHeaderWidth = if (boundless) BoundlessWeekRowHeaderWidth else 56.dp
    val clock by rememberWeekTime()
    val today = clock.toLocalDate()
    val now = clock.toLocalTime()
    val weekStart = scheduleWeekStartDate(state.config, displayWeek, today)
    val todayTimeline = remember(state.config, state.periods, state.courses, state.timetableCatalog, today, now) {
        weekDayTimeline(state, today, now)
    }
    val todayWeek = scheduleWeekForDateOrNull(state.config, today)
    val weekCache = remember(state.courses, state.periods, state.config, state.timetableCatalog, today) {
        mutableMapOf<Int, ScheduleDisplayWeek>()
    }
    fun scheduleForWeek(week: Int) = weekCache.getOrPut(week) { scheduleDisplayWeek(state, week, today) }
    fun openOccurrence(course: CourseEntity, week: Int, bounds: Rect?) {
        val original = state.courses.firstOrNull { it.id == course.id } ?: course
        val date = scheduleWeekStartDate(state.config, week, today).plusDays(scheduleWeekdayOffset(state.config, course.weekday))
        val source = teachingDateForSchedule(state.config, date)
        val sourceWeek = source?.let { adjustedTeachingWeekForDate(state.config, it, today) } ?: week
        hostCallbacks.onCourseClick(original, sourceWeek, bounds)
    }
    val currentOpenOccurrence = rememberUpdatedState<(CourseEntity, Int, Rect?) -> Unit>(::openOccurrence)
    val (displayBaseline, _) = scheduleForWeek(displayWeek)
    var weekJump by remember { mutableStateOf<AdjacentWeekJump?>(null) }
    val showingCurrentWeek = !today.isBefore(weekStart) && today.isBefore(weekStart.plusWeeks(1))
    val activePeriodIndex = if (showingCurrentWeek) todayTimeline.activePeriodIndex
        else currentTimelinePeriod(displayBaseline, now)?.periodIndex
    val hasAdjustmentBadges = remember(state.config.scheduleAdjustmentsJson) {
        decodeScheduleAdjustments(state.config.scheduleAdjustmentsJson).isNotEmpty()
    }
    var programmaticPage by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val gridCache = remember(state, cardHeight, density.fontScale, today) { mutableMapOf<Int, WeekTimeSlotGrid>() }
    fun gridForWeek(week: Int) = gridCache.getOrPut(week) {
        val (weekPeriods, buckets) = scheduleForWeek(week)
        val days = weekPresentationWeekdays(buckets, state.courses, state.config, week)
        val intervals = buckets.visibleCourses.flatMap { courseTimeSegments(it, weekPeriods) }.map { it.start to it.end }
        weekTimeSlotGrid(
            runCatching { resolvedTimeSlotCourses(state.config.timeSlotCoursesJson, weekPeriods) }.getOrDefault(emptyList()),
            weekPeriods.size, cardHeight.value, 40f * density.fontScale.coerceAtLeast(1f), days,
            weekPeriods, intervals, week
        )
    }
    val timeGrid = gridForWeek(displayWeek)
    val horizontalContentPadding = if (adaptiveMetrics.isLargeScreen) adaptiveMetrics.tabletContentMargin else 0.dp
    val weekGridEndPadding = when {
        adaptiveMetrics.isLargeScreen -> if (hasAdjustmentBadges) 4.dp else 0.dp
        boundless -> BoundlessWeekGridEndPadding
        else -> 8.dp
    }
    // Boundless header geometry stays in sync with AppTopBar (statusBarsPadding + 66dp) + 46dp header row.
    val boundlessHeaderOffset = adaptiveMetrics.safeTop + 66.dp + BoundlessWeekHeaderRowHeight
    val pagerState = rememberPagerState(
        initialPage = (displayWeek - 1).coerceAtLeast(0),
        pageCount = { state.config.totalWeeks.coerceAtLeast(1) }
    )
    val latestDisplayWeek by rememberUpdatedState(displayWeek)
    val latestSwipeWeek by rememberUpdatedState(hostCallbacks.onSwipeWeek)
    val weekTail = rememberWeekPageTailMotion(pagerState)
    val homeSwitching = LocalHomeTextContrastFrozen.current
    val weekHeaderPreview = remember(pagerState) {
        derivedStateOf {
            // currentPage changes halfway through the swipe. Only the header follows it.
            if (programmaticPage < 0) pagerState.currentPage.coerceIn(0, pagerState.pageCount - 1) + 1 else null
        }
    }
    WeekSchedulePagerEffects(
        pagerState = pagerState,
        totalWeeks = state.config.totalWeeks,
        displayWeek = displayWeek,
        returnToCurrentWeekRequest = returnToCurrentWeekRequest,
        weekTail = weekTail,
        weekHeaderPreview = weekHeaderPreview,
        programmaticPage = { programmaticPage },
        onProgrammaticPageChange = { programmaticPage = it },
        weekJump = { weekJump },
        onWeekJumpChange = { weekJump = it },
        onSwipeWeek = hostCallbacks.onSwipeWeek,
        onWeekHeaderPreview = hostCallbacks.onWeekHeaderPreview,
        onWeekJumpSettled = hostCallbacks.onWeekJumpSettled
    )

    val contentUnderTopBar by remember { derivedStateOf { scrollState.value > 0 } }
    LaunchedEffect(contentUnderTopBar, hostCallbacks.onContentUnderTopBarChange) {
        hostCallbacks.onContentUnderTopBarChange(contentUnderTopBar)
    }
    val overlayHostBounds = remember { mutableStateOf<Rect?>(null) }
    val stationaryCoursesBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "week-stationary-courses"
    )
    val weekEditOwnsPager = weekEditMode || weekEditOverlay.request != null
    // The wave can start while the landing clone still samples the course layer.
    val needsStationaryCoursesBackdrop = weekEditOverlay.request != null ||
        (weekEditMode && weekEditOverlay.landingRipple == null)
    stationaryCoursesBackdrop.graphicsLayer.compositingStrategy =
        if (needsStationaryCoursesBackdrop) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    val floatingSamplingBase = backdrops.floatingCourseBackdrop ?: backdrops.backdrop
    val liftedCourseBackdrop = if (floatingSamplingBase != null) {
        rememberGlassCombinedBackdrop(floatingSamplingBase, stationaryCoursesBackdrop)
    } else null
    val overlayScreenHeightPx = with(density) { adaptiveMetrics.screenHeight.toPx() }
    val overlayEdgePx = with(density) { if (adaptiveMetrics.isLargeScreen) 64.dp.toPx() else 88.dp.toPx() }
    val dragPaddingPx = with(density) { 4.dp.toPx() }

    // Keep the edit chrome's shadows and exit scale outside the pager's cross-axis clip.
    var retainEditControlOverflow by remember { mutableStateOf(weekEditMode) }
    WeekScheduleEditEffects(
        state = state,
        displayWeek = displayWeek,
        weekEditMode = weekEditMode,
        weekEditOverlay = weekEditOverlay,
        pagerState = pagerState,
        scrollState = scrollState,
        weekAddition = weekAddition,
        programmaticPage = { programmaticPage },
        coursesForWeek = { scheduleForWeek(it).buckets.visibleCourses },
        onSwipeWeek = hostCallbacks.onSwipeWeek,
        onRetainEditOverflowChange = { retainEditControlOverflow = it }
    )

    // Include the glass shadow and entrance overshoot, with extra room below the last row.
    // Adjustment badges sit on the lower corner. Keep bottom overflow stable across weeks
    // without adding badge space above the first row.
    val courseTopOverflow = if (retainEditControlOverflow) 24.dp else 0.dp
    val editControlBottomOverflow = when {
        retainEditControlOverflow -> 40.dp
        hasAdjustmentBadges -> 24.dp
        else -> 0.dp
    }
    val pageTextFrozen = remember(homeSwitching, weekTail, scrollState) {
        derivedStateOf { homeSwitching.value || scrollState.isScrollInProgress || weekTail.moving }
    }
    TrackHomeWallpaperTextMotion { scrollState.isScrollInProgress || weekTail.moving }

    CompositionLocalProvider(
        LocalWeekTimeSlotGrid provides timeGrid,
        LocalWeekEditMotionState provides weekEditOverlay,
        LocalWeekPageTail provides weekTail,
        LocalHomeTextContrastFrozen provides pageTextFrozen,
        LocalCourseTextMotionFrozen provides pageTextFrozen
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
                .weekTailTouchAnchor(weekTail)
                .weekScheduleMoveGestureHost(
                    weekEditOverlay = weekEditOverlay,
                    config = state.config,
                    displayWeek = displayWeek,
                    latestDisplayWeek = { latestDisplayWeek },
                    latestSwipeWeek = { latestSwipeWeek(it) },
                    overlayScreenHeightPx = overlayScreenHeightPx,
                    overlayEdgePx = overlayEdgePx,
                    dragPaddingPx = dragPaddingPx,
                    onUpdateCourseSingleWeek = editCallbacks.onUpdateCourseSingleWeek
                )
                .onGloballyPositioned { overlayHostBounds.value = it.boundsInRoot() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .homeSidebarOverflowViewport()
                    .pageVerticalScroll(
                        state = scrollState,
                        enabled = !(weekEditOverlay.gestureActive && weekEditOverlay.request?.mode == WeekEditOverlayMode.Resize)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = horizontalContentPadding + LocalHomePagerStartOverflow.current,
                        end = horizontalContentPadding
                    )
                ) {
                    if (boundless) {
                        // Courses start right below the fixed header and travel behind it (and the app
                        // bar) when the user scrolls up.
                        Spacer(Modifier.height(boundlessHeaderOffset))
                    } else {
                        WeekScheduleHeaderBar(
                            config = state.config,
                            courses = state.courses,
                            displayWeek = displayWeek,
                            previewWeek = weekHeaderPreview.value,
                            today = today,
                            topSpacerHeight = adaptiveMetrics.weekTopSpacerHeight,
                            rowHeaderWidth = rowHeaderWidth,
                            weekGridEndPadding = weekGridEndPadding,
                            textColor = textColor,
                            headerBackdrop = backdrops.headerBackdrop,
                            onSwipeWeek = hostCallbacks.onSwipeWeek
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(timeGrid.totalHeight.dp + editControlBottomOverflow)
                            .then(if (retainEditControlOverflow || hasAdjustmentBadges) Modifier else Modifier.homeSidebarOverflowClip())
                    ) {
                        WeekPeriodTimeRail(
                            rowHeaderWidth = rowHeaderWidth,
                            cardHeight = cardHeight,
                            displayBaseline = displayBaseline,
                            timeGrid = timeGrid,
                            showingCurrentWeek = showingCurrentWeek,
                            todayTimeline = todayTimeline,
                            activePeriodIndex = activePeriodIndex,
                            textColor = textColor
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (needsStationaryCoursesBackdrop) {
                                        // Keep this display list independent of the moving sibling.
                                        // Scroll, a week change or any changed card still redraws it.
                                        Modifier.graphicsLayer().glassBackdropProducer(stationaryCoursesBackdrop)
                                    } else Modifier
                                )
                        ) {
                            val pagerZeroOffset = remember { Animatable(0f) }
                            val pagerMotion = remember(pagerZeroOffset) {
                                WeekLayerMotion(direction = 0, outgoing = false, layerOffset = pagerZeroOffset)
                            }
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(start = LocalHomePagerStartOverflow.current),
                                modifier = Modifier
                                    .offset(y = -courseTopOverflow)
                                    .fillMaxWidth()
                                    .homeSidebarOverflowViewport()
                                    // The parent reserves the bottom gutter. Allow the pager's extra
                                    // top gutter to extend above it without compressing the last row.
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .height(timeGrid.totalHeight.dp + courseTopOverflow + editControlBottomOverflow),
                                userScrollEnabled = !weekEditOwnsPager && programmaticPage < 0,
                                // Keep the pager topology stable while a home overlay opens/closes.
                                beyondViewportPageCount = 1,
                                key = { weekJump?.logicalPage(it) ?: it }
                            ) { page ->
                                val pageWeek = (weekJump?.logicalPage(page) ?: page) + 1
                                val (pagePeriods, pageBuckets) = scheduleForWeek(pageWeek)
                                val pageCourses = pageBuckets.visibleCourses
                                val pageWeekdays = weekEditOverlay.request?.let { it.weekdays.ifEmpty { (1..it.weekdayCount).toList() } }
                                    ?: remember(pageBuckets, state.courses, state.config, pageWeek) {
                                        weekPresentationWeekdays(pageBuckets, state.courses, state.config, pageWeek)
                                    }
                                val isActivePage = programmaticPage < 0 && pageWeek == displayWeek && pagerState.settledPage == page
                                val openPageOccurrence = remember(pageWeek) {
                                    { course: CourseEntity, bounds: Rect? ->
                                        currentOpenOccurrence.value(course, pageWeek, bounds)
                                    }
                                }
                                val pageCardCount = remember(pageWeek) { mutableIntStateOf(0) }
                                WeekPageSamplingScope(weekTail, page, homeSwitching, weekJump) {
                                    CompositionLocalProvider(LocalWeekTimeSlotGrid provides gridForWeek(pageWeek)) {
                                        WeekCourseColumnsLayer(
                                            modifier = Modifier.padding(
                                                start = rowHeaderWidth,
                                                top = courseTopOverflow,
                                                bottom = editControlBottomOverflow,
                                                end = weekGridEndPadding
                                            ),
                                            courses = pageCourses,
                                            referenceCourses = state.courses,
                                            weekdays = pageWeekdays,
                                            periods = pagePeriods,
                                            cardHeight = cardHeight,
                                            cardColor = cardColor,
                                            backdrop = backdrops.backdrop,
                                            config = state.config,
                                            motion = pagerMotion,
                                            editState = WeekGridEditState(
                                                editMode = weekEditMode && isActivePage,
                                                editWeek = pageWeek,
                                                allWeekCourses = pageCourses,
                                                conflictFocusCourseId = editCallbacks.conflictFocusCourseId,
                                                conflictFocusCourseKey = editCallbacks.conflictFocusCourseKey,
                                                activeOverlayCourseId = weekEditOverlay.request?.takeIf { it.editWeek == pageWeek }?.course?.id,
                                                activeOverlayTargetKey = weekEditOverlay.committedTargetKey,
                                                activeOverlayTargetWeek = weekEditOverlay.committedTargetWeek,
                                                canSelectAddSlot = isActivePage && !weekEditMode &&
                                                    !pagerState.isScrollInProgress && !scrollState.isScrollInProgress
                                            ),
                                            editActions = WeekGridEditActions(
                                                onEnterEditMode = editCallbacks.onEnterWeekEditMode,
                                                onUpdateSingleWeekCourse = { original, edited ->
                                                    editCallbacks.onUpdateCourseSingleWeek(original, edited, pageWeek)
                                                },
                                                onResolveCourseConflict = { original, moved ->
                                                    editCallbacks.onResolveCourseConflict(original, moved, pageWeek)
                                                },
                                                onDeleteSingleWeekCourse = { course ->
                                                    editCallbacks.onDeleteCourseSingleWeek(course, pageWeek)
                                                },
                                                onStartWeekEditOverlay = weekEditOverlay::start,
                                                onDragWeekEditOverlay = { delta ->
                                                    weekEditOverlay.drag(delta, overlayScreenHeightPx, overlayEdgePx, dragPaddingPx)
                                                },
                                                onFinishMoveOverlay = { velocity ->
                                                    weekEditOverlay.finishMove(
                                                        velocity = velocity,
                                                        canMoveToWeekday = { day ->
                                                            scheduleAdjustmentForDate(
                                                                state.config,
                                                                scheduleWeekStartDate(state.config, pageWeek)
                                                                    .plusDays(scheduleWeekdayOffset(state.config, day))
                                                            ) == null
                                                        },
                                                        onUpdateCourseSingleWeek = editCallbacks.onUpdateCourseSingleWeek
                                                    )
                                                },
                                                onFinishResizeOverlay = { velocity ->
                                                    weekEditOverlay.finishResize(
                                                        velocity = velocity,
                                                        resizePaddingPx = dragPaddingPx,
                                                        onUpdateCourseSingleWeek = editCallbacks.onUpdateCourseSingleWeek
                                                    )
                                                },
                                                onCancelWeekEditOverlay = weekEditOverlay::cancelGesture,
                                                onBlankLongPress = hostCallbacks.onBlankLongPress,
                                                onCourseClick = openPageOccurrence
                                            ),
                                            editScrollState = scrollState,
                                            railClock = WeekRailClockSpec(
                                                day = today.dayOfWeek.value.takeIf { pageWeek == todayWeek },
                                                periods = todayTimeline.periods.takeIf {
                                                    pageWeek == todayWeek && todayTimeline.exceptionalActivePeriod
                                                }.orEmpty(),
                                                courseId = todayTimeline.activeCourseId
                                            ),
                                            onRenderedCardCountChanged = { count ->
                                                pageCardCount.intValue = count
                                                if (pageWeek == displayWeek) hostCallbacks.onRenderedCardCountChanged(count)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(
                        Modifier.height(
                            (if (adaptiveMetrics.usesSidebar) 24.dp else WeekDockScrollPadding) + adaptiveMetrics.safeBottom
                        )
                    )
                }
            }
            WeekEditOverlayHost(
                motion = weekEditOverlay,
                hostBounds = overlayHostBounds,
                backdrop = liftedCourseBackdrop ?: floatingSamplingBase,
                config = state.config
            )
        }
    }
}
