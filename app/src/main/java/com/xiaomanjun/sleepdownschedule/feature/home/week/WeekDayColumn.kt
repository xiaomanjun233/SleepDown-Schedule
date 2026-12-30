package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.layout.adaptiveWeekCardCornerRadius
import com.xiaomanjun.sleepdownschedule.ui.layout.currentWindowSizeDp
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.feature.course.card.WeekCourseOverlayCardContent
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseOverlapPreview
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseRemoval
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapEntry
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.MutedCourseLightColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate

@Composable
internal fun WeekDayColumn(
    column: WeekDayColumnData,
    grid: WeekGridMetrics,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    motion: WeekLayerMotion,
    editState: WeekGridEditState,
    editActivation: State<Float>,
    editActions: WeekGridEditActions,
    onDragStateChanged: (dayIndex: Int?) -> Unit = {}
) {
    val periodIndexes = remember(grid.periods) { grid.periods.map { it.periodIndex } }
    val dayIndex = column.dayIndex
    val editWeek = editState.editWeek
    val editingAllowed = column.editingAllowed
    val muted = column.muted

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(grid.timeGrid.totalHeight.dp)
    ) {
        val measuredCardLayoutWidth = (maxWidth - 4.dp).coerceAtLeast(1.dp)
        if (grid.emptyBackground.alpha > 0f) {
            Box(Modifier.fillMaxSize()) {
                grid.periods.forEachIndexed { index, _ ->
                    if (index !in grid.timeGrid.collapsedRows) {
                        Box(Modifier.offset(y = grid.timeGrid.rowTops[index].dp)) {
                            EmptyWeekCell(grid.timeGrid.rowHeights[index].dp, grid.emptyBackground)
                        }
                    }
                }
            }
        }
        if (column.holidayLabel != null) {
            Box(
                Modifier.fillMaxSize().padding(2.dp)
                    .clip(RoundedRectangle(14.dp)).background(MutedCourseLightColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    column.holidayLabel,
                    Modifier.padding(horizontal = 4.dp, vertical = 18.dp),
                    color = homeForegroundColor(config).copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        column.referenceCards.forEach { card ->
            key(card.course.id, card.top, card.bottom) {
                val tailKey = weekReferenceTailKey(dayIndex, card)
                val height = (card.bottom - card.top).dp
                val corner = adaptiveWeekCardCornerRadius(
                    measuredCardLayoutWidth, height,
                    currentWindowSizeDp().width, currentWindowSizeDp().height, config.weekCardCornerProgress
                )
                CourseGlassCard(
                    backdrop = backdrop, config = config, course = card.course,
                    muted = true, shape = RoundedRectangle(corner), onClick = null,
                    modifier = Modifier.offset(y = card.top.dp).fillMaxWidth()
                        .padding(horizontal = WeekCourseCardInset).height(height)
                        .weekPageTail(tailKey, column.tailCardOrder[tailKey], column.tailColumnFraction)
                        .homeSwitchGroup(column.tailCardOrder[tailKey])
                ) {
                    WeekCourseOverlayCardContent(card.course, config, muted = true)
                }
            }
        }
        column.renderedSegments.forEachIndexed { renderedIndex, rendered ->
            val groupIndex = rendered.groupIndex
            val segment = rendered.segment
            val glassCandidateId = weekGlassCandidateId(dayIndex, segment, groupIndex)
            val overlapController = LocalCourseOverlapPreview.current
            val hiddenByOverlap = overlapController?.hides(segment.course, dayIndex, editWeek) == true
            val overlapAdjustmentLabel = if (!editingAllowed) if (muted) "停" else "补" else null
            val overlapAdjustedDate = if (editingAllowed) null else
                scheduleWeekStartDate(config, editWeek).plusDays(scheduleWeekdayOffset(config, dayIndex))
            val overlapEntries = remember(
                rendered.overlapGroup, dayIndex, editWeek, editingAllowed, muted,
                overlapAdjustmentLabel, overlapAdjustedDate
            ) {
                rendered.overlapGroup.map { meta ->
                    ScheduleOverlapEntry(
                        key = meta.key,
                        course = meta.course,
                        weekday = dayIndex,
                        week = editWeek,
                        startSlot = meta.startSlot,
                        endSlot = meta.endSlot,
                        editingAllowed = editingAllowed || !meta.course.followsTeachingCalendar,
                        muted = muted && meta.course.followsTeachingCalendar,
                        adjustmentLabel = overlapAdjustmentLabel.takeIf { meta.course.followsTeachingCalendar },
                        adjustedOccurrenceDate = overlapAdjustedDate.takeIf { meta.course.followsTeachingCalendar },
                        isTopInGrid = meta.isTopInGrid
                    )
                }
            }
            val bounds = column.visibleCardBounds[renderedIndex]
            val segmentTop = bounds.first.dp
            val segmentHeight = (bounds.second - bounds.first).dp
            Box(
                modifier = Modifier
                    .offset(y = segmentTop)
                    .fillMaxWidth()
                    .padding(horizontal = WeekCourseCardInset)
                    .height(segmentHeight)
                    .weekPageTail(
                        cardKey = glassCandidateId,
                        cardOrderFraction = column.tailCardOrder[glassCandidateId],
                        columnOrderFraction = column.tailColumnFraction
                    )
                    // Keep the custom clock labels on the same moving surface as their card.
                    .homeSwitchGroup(column.tailCardOrder[glassCandidateId])
                    .zIndex(
                        if (LocalCourseRemoval.current?.matches(segment.course, editWeek) == true) 20f
                        else groupIndex.toFloat() + rendered.stackOrder * 0.01f
                    )
            ) {
                WeekCourseBlock(
                    course = segment.course,
                    periods = grid.periods,
                    geometry = WeekCourseCardGeometry(
                        height = segmentHeight,
                        topInGrid = segmentTop,
                        dayIndex = dayIndex,
                        periodIndex = periodIndexes[segment.startPosition],
                        gridColumnWidth = grid.gridColumnWidth,
                        cardLayoutWidth = measuredCardLayoutWidth,
                        periodRowHeight = grid.periodRowHeight,
                        weekdayCount = grid.weekdayCount,
                        shortcutPivotX = column.shortcutPivotX,
                        stackIndex = groupIndex,
                        cardOrderFraction = column.tailCardOrder[glassCandidateId],
                        columnOrderFraction = column.tailColumnFraction
                    ),
                    backdrop = backdrop,
                    config = config,
                    editActivation = editActivation,
                    motion = motion,
                    overlap = WeekCourseOverlapInfo(
                        entries = overlapEntries,
                        entryKey = rendered.overlapKey,
                        showBadge = rendered.showOverlapBadge
                    ),
                    editState = editState,
                    editActions = editActions,
                    editingAllowed = editingAllowed || !segment.course.followsTeachingCalendar,
                    muted = muted && segment.course.followsTeachingCalendar,
                    onDragStateChanged = onDragStateChanged
                )
                if (!hiddenByOverlap) segment.course.customTimeRangeOrNull()?.let { (start, end) ->
                    val labelColor = glassForegroundColor(config)
                    WeekCourseTimeLabel(
                        text = start.toString(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = -(grid.timeLabelHeight + WeekCustomTimeLabelGap).dp)
                            .zIndex(12f),
                        color = labelColor,
                        fontSize = 8.sp,
                        lineHeight = 9.sp
                    )
                    WeekCourseTimeLabel(
                        text = end.toString(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = (grid.timeLabelHeight + WeekCustomTimeLabelGap).dp)
                            .zIndex(12f),
                        color = labelColor,
                        fontSize = 8.sp,
                        lineHeight = 9.sp
                    )
                }
            }
        }
    }
}
