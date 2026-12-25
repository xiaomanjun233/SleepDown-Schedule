package com.xiaomanjun.sleepdownschedule.feature.home.day

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.DayDockScrollPadding
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.agent.TodayAgentHost
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDayPageDrawingScope
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePagerStartOverflow
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePaneVisible
import com.xiaomanjun.sleepdownschedule.feature.home.dayHomeTopBarOverlapHeight
import com.xiaomanjun.sleepdownschedule.feature.home.dayItemOverlapsTopBar
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarOverflowViewport
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.feature.home.rememberDayPageTime
import com.xiaomanjun.sleepdownschedule.feature.home.TrackHomeWallpaperTextMotion
import com.xiaomanjun.sleepdownschedule.feature.home.weekDayTimeline
import com.xiaomanjun.sleepdownschedule.scheduleDayNavigationRange
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Both the card and its countdown must wait for the visible day to finish scrolling. */
internal class DayAssistantPager {
    var settled by mutableStateOf(false)

    suspend fun awaitSettled() {
        if (!settled) snapshotFlow { settled }.first { it }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DayScheduleScreen(
    state: AppState,
    agentState: AppState = state,
    adaptiveMetrics: HomeAdaptiveMetrics,
    displayDate: LocalDate,
    displayDayCount: Int = 1,
    cardColor: ComposeColor,
    textColor: ComposeColor,
    backdrop: Backdrop?,
    headerBackdrop: Backdrop? = backdrop,
    dayAgentBackdrop: Backdrop? = backdrop,
    onSwipeDay: (Int) -> Unit,
    onContentUnderTopBarChange: (Boolean) -> Unit,
    onRenderedCardCountChanged: (Int) -> Unit = {},
    dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    assistantPager: DayAssistantPager?,
    onCourseClick: (CourseEntity, Int, Rect?) -> Unit,
    onAgentAction: AgentActionHandler,
    onAgentImportFile: ((List<android.net.Uri>) -> Unit)? = null,
) {
    val strings = LocalContext.current.resources
    val centerPage = 10_000
    val anchorDate = remember { displayDate }
    val navigationRange = remember(state.config, anchorDate) {
        scheduleDayNavigationRange(state.config)
    }
    val pagerState = rememberPagerState(
        initialPage = centerPage,
        pageCount = { centerPage * 2 + 1 }
    )
    var gestureCommittedDate by remember { mutableStateOf<LocalDate?>(null) }
    var programmaticDayScroll by remember { mutableStateOf(false) }

    fun dateForPage(page: Int): LocalDate = anchorDate.plusDays((page - centerPage).toLong())
    fun clampToNavigationRange(date: LocalDate): LocalDate {
        val range = navigationRange ?: return date
        return date.coerceIn(range.start, range.endInclusive)
    }

    val paneVisible = LocalHomePaneVisible.current
    LaunchedEffect(pagerState, displayDate, paneVisible, assistantPager) {
        if (assistantPager == null) return@LaunchedEffect
        snapshotFlow {
            paneVisible.value && !pagerState.isScrollInProgress &&
                pagerState.currentPage == pagerState.settledPage &&
                kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.0005f &&
                dateForPage(pagerState.settledPage) == displayDate
        }.distinctUntilChanged().collect {
            assistantPager.settled = it
        }
    }
    DisposableEffect(assistantPager) {
        onDispose { assistantPager?.settled = false }
    }

    // Publish date changes as soon as the swipe crosses the page threshold so the header
    // title stays responsive, while keeping assistant settlement and range clamping on settledPage.
    LaunchedEffect(pagerState.currentPage) {
        if (programmaticDayScroll) return@LaunchedEffect
        val targetDate = dateForPage(pagerState.currentPage)
        val allowedDate = clampToNavigationRange(targetDate)
        if (allowedDate != displayDate) {
            gestureCommittedDate = allowedDate
            onSwipeDay(ChronoUnit.DAYS.between(displayDate, allowedDate).toInt())
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (programmaticDayScroll) return@LaunchedEffect
        val settledDate = dateForPage(pagerState.settledPage)
        val allowedDate = clampToNavigationRange(settledDate)
        if (settledDate != allowedDate) {
            programmaticDayScroll = true
            try {
                val allowedPage = (centerPage + ChronoUnit.DAYS.between(anchorDate, allowedDate).toInt())
                    .coerceIn(0, centerPage * 2)
                pagerState.animateScrollToPage(allowedPage, animationSpec = tween(durationMillis = 180))
            } finally {
                programmaticDayScroll = false
                gestureCommittedDate = null
            }
            return@LaunchedEffect
        }
        if (settledDate != displayDate) {
            gestureCommittedDate = settledDate
            onSwipeDay(ChronoUnit.DAYS.between(displayDate, settledDate).toInt())
        } else {
            gestureCommittedDate = null
        }
    }
    LaunchedEffect(displayDate) {
        if (gestureCommittedDate == displayDate) return@LaunchedEffect
        val safeDisplayDate = clampToNavigationRange(displayDate)
        if (safeDisplayDate != displayDate) {
            onSwipeDay(ChronoUnit.DAYS.between(displayDate, safeDisplayDate).toInt())
            return@LaunchedEffect
        }
        val dayOffset = ChronoUnit.DAYS.between(anchorDate, safeDisplayDate).toInt()
        val targetPage = (centerPage + dayOffset).coerceIn(0, centerPage * 2)
        if (pagerState.settledPage != targetPage) {
            programmaticDayScroll = true
            try {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = tween(durationMillis = 240)
                )
            } finally {
                programmaticDayScroll = false
                gestureCommittedDate = null
            }
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize().homeSidebarOverflowViewport(),
        contentPadding = PaddingValues(start = LocalHomePagerStartOverflow.current),
        beyondViewportPageCount = 1,
        key = { it }
    ) { page ->
        HomeDayPageDrawingScope(pagerState, page) {
            val targetDate = remember(anchorDate, page) { dateForPage(page) }
            val minuteClock by rememberDayPageTime(page)
            val primary = rememberDaySection(state, targetDate, minuteClock)
            val secondary = if (shouldShowSecondaryDay(
                    displayDayCount, targetDate, minuteClock, primary.day.courses, primary.day.periods
                )
            ) {
                // Two-day mode always shows the next date. A one-day preview needs a lesson.
                rememberDaySection(state, targetDate.plusDays(1), minuteClock)
                    .takeIf { shouldRenderSecondaryDay(displayDayCount, it.day.courses) }
            } else null
            val listState = rememberLazyListState()
            TrackHomeWallpaperTextMotion { listState.isScrollInProgress || pagerState.isScrollInProgress }
            val gradientHeight = with(LocalDensity.current) { dayHomeTopBarOverlapHeight(adaptiveMetrics).roundToPx() }
            val contentUnderTopBar by remember(listState, gradientHeight) {
                derivedStateOf {
                    val layout = listState.layoutInfo
                    layout.visibleItemsInfo.any {
                        dayItemOverlapsTopBar(it.offset, it.size, layout.beforeContentPadding, gradientHeight)
                    }
                }
            }
            LaunchedEffect(contentUnderTopBar, pagerState.settledPage, onContentUnderTopBarChange) {
                if (page == pagerState.settledPage) {
                    onContentUnderTopBarChange(contentUnderTopBar)
                }
            }
            val isToday = targetDate == minuteClock.toLocalDate()
            val todayTimeline = remember(state, targetDate, minuteClock) {
                if (isToday && primary.day.week != null && !primary.day.cancelled)
                    weekDayTimeline(state, targetDate, minuteClock.toLocalTime()) else null
            }
            val headerContent: @Composable () -> Unit = {
                todayTimeline?.activePeriodIndex?.let { periodIndex ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth().homeSwitchGroup(),
                        contentAlignment = Alignment.Center
                    ) {
                        DayStatusGlassPill(
                            text = strings.getString(R.string.course_period, periodIndex),
                            backdrop = headerBackdrop,
                            config = state.config,
                            special = todayTimeline.exceptionalActivePeriod
                        )
                    }
                }
            }
            val agentContent: @Composable () -> Unit = {
                if (isToday && abs(page - pagerState.currentPage) <= 1) {
                    val active = paneVisible.value && page == pagerState.settledPage
                    Box(Modifier.homeSwitchGroup()) {
                        TodayAgentHost(
                            state = agentState,
                            date = targetDate,
                            backdrop = dayAgentBackdrop,
                            collapsed = false,
                            isActive = active,
                            backgroundMotionState = dayAgentBackgroundMotionState,
                            onPrepareOpen = { assistantPager?.awaitSettled() },
                            onAgentAction = onAgentAction,
                            onImportFile = onAgentImportFile,
                        )
                    }
                }
            }
            if (targetDate == displayDate) SideEffect {
                onRenderedCardCountChanged(primary.remaining.size + (secondary?.remaining?.size ?: 0))
            }
            val courseList: LazyListScope.() -> Unit = {
                fun appendDay(section: DayScheduleSection, badge: String? = null) {
                    dayScheduleItems(
                        section = section,
                        config = state.config,
                        isToday = section.day.date == minuteClock.toLocalDate(),
                        secondaryBadge = badge,
                        cardColor = cardColor,
                        textColor = textColor,
                        backdrop = backdrop,
                        pillBackdrop = headerBackdrop,
                        tabletFontScale = if (adaptiveMetrics.isTabletLandscape) 1.10f else 1f,
                        scrolling = { listState.isScrollInProgress || pagerState.isScrollInProgress },
                        onCourseClick = onCourseClick
                    )
                }
                appendDay(primary)
                if (secondary != null) appendDay(secondary, if (displayDayCount == 1) strings.getString(R.string.home_next) else strings.getString(R.string.home_following))
            }
            if (adaptiveMetrics.isTabletLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = adaptiveMetrics.tabletContentMargin,
                            end = adaptiveMetrics.tabletContentMargin
                        ),
                    horizontalArrangement = Arrangement.spacedBy(adaptiveMetrics.dayPaneGap)
                ) {
                    Column(
                        modifier = Modifier
                            .width(adaptiveMetrics.daySidePaneWidth)
                            .fillMaxHeight()
                            .padding(top = adaptiveMetrics.dayContentTopPadding)
                            .pageVerticalScroll(rememberScrollState())
                            // Bottom clearance belongs to the scroll content. Padding the viewport
                            // itself clips the assistant cards before they reach the window edge.
                            .padding(bottom = if (adaptiveMetrics.usesSidebar) 20.dp + adaptiveMetrics.safeBottom else DayDockScrollPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        headerContent()
                        agentContent()
                    }
                    SleepDownLazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        state = listState,
                        contentPadding = PaddingValues(
                            top = adaptiveMetrics.dayContentTopPadding,
                            bottom = if (adaptiveMetrics.usesSidebar) 20.dp + adaptiveMetrics.safeBottom else DayDockScrollPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = courseList
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    SleepDownLazyColumn(
                        modifier = if (adaptiveMetrics.isLargeScreen) {
                            Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                                .fillMaxHeight()
                        } else {
                            Modifier.fillMaxSize()
                        },
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = adaptiveMetrics.dayContentTopPadding,
                            bottom = if (adaptiveMetrics.usesSidebar) 20.dp + adaptiveMetrics.safeBottom else DayDockScrollPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { headerContent() }
                        if (isToday && abs(page - pagerState.currentPage) <= 1) {
                            item(key = "today-agent-${state.config.id}") { agentContent() }
                        }
                        courseList()
                    }
                }
            }
        }
    }
}
