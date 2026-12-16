package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.adaptiveWeekCardCornerRadius
import com.xiaomanjun.sleepdownschedule.core.ui.layout.currentWindowSizeDp
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseOverlapPreview
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseRemoval
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapEntry
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.overlapEntryKey
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.MutedCourseLightColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.scheduleWeekStartDate
import kotlinx.coroutines.flow.map

@Composable
internal fun WeekDayColumn(
    courses: List<CourseEntity>,
    referenceCards: List<NonCurrentWeekCard> = emptyList(),
    holidayLabel: String? = null,
    renderedSegments: List<WeekRenderedSegment>,
    visibleCardBounds: List<Pair<Float, Float>>,
    tailCardOrder: Map<String, Float>,
    tailColumnFraction: Float?,
    periods: List<PeriodEntity>,
    cardHeight: Dp,
    cardColor: ComposeColor,
    emptyBackground: ComposeColor,
    timeGrid: WeekTimeSlotGrid,
    timeLabelHeight: Float,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    shortcutPivotX: Float,
    weekMotionDirection: Int = 0,
    weekMotionOutgoing: Boolean = false,
    dayIndex: Int = 1,
    gridColumnWidth: Dp = 0.dp,
    periodRowHeight: Dp = cardHeight,
    layerOffset: Animatable<Float, AnimationVector1D>? = null,
    layerTravel: Float = 1f,
    editMode: Boolean = false,
    editActivation: State<Float>,
    editingAllowed: Boolean = true,
    muted: Boolean = false,
    editWeek: Int = 1,
    allWeekCourses: List<CourseEntity> = emptyList(),
    weekdayCount: Int = 7,
    onEnterEditMode: () -> Unit = {},
    onUpdateSingleWeekCourse: (CourseEntity, CourseEntity) -> Unit = { _, _ -> },
    conflictFocusCourseId: Long? = null,
    conflictFocusCourseKey: String? = null,
    onResolveCourseConflict: (CourseEntity, CourseEntity) -> Unit = { _, _ -> },
    onDeleteSingleWeekCourse: (CourseEntity) -> Unit = {},
    onCourseClick: (CourseEntity, Rect?) -> Unit,
    onDragStateChanged: (dayIndex: Int?, courseId: Long?) -> Unit = { _, _ -> },
    draggingCourseId: Long? = null,
    activeOverlayCourseId: Long? = null,
    activeOverlayTargetKey: String? = null,
    activeOverlayTargetWeek: Int = 0,
    onStartWeekEditOverlay: (WeekEditOverlayRequest) -> Unit = {},
    onDragWeekEditOverlay: (Offset) -> Unit = {},
    onFinishMoveOverlay: (Velocity) -> Unit = {},
    onFinishResizeOverlay: (Velocity) -> Unit = {},
    onCancelWeekEditOverlay: () -> Unit = {}
) {
    val density = LocalDensity.current
    val periodIndexes = remember(periods) { periods.map { it.periodIndex } }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(timeGrid.totalHeight.dp)
    ) {
        val measuredCardLayoutWidth = (maxWidth - 4.dp).coerceAtLeast(1.dp)
        if (emptyBackground.alpha > 0f) {
            Box(Modifier.fillMaxSize()) {
                periods.forEachIndexed { index, _ -> if (index !in timeGrid.collapsedRows) Box(Modifier.offset(y = timeGrid.rowTops[index].dp)) { EmptyWeekCell(timeGrid.rowHeights[index].dp, emptyBackground) } }
            }
        }
        if (holidayLabel != null) {
            Box(Modifier.fillMaxSize().padding(2.dp)
                .clip(RoundedRectangle(14.dp)).background(MutedCourseLightColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.TopCenter) {
                Text(holidayLabel, Modifier.padding(horizontal = 4.dp, vertical = 18.dp),
                    color = homeForegroundColor(config).copy(alpha = 0.6f),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            }
        }
        referenceCards.forEach { card ->
            key(card.course.id, card.top, card.bottom) {
                val tailKey = weekReferenceTailKey(dayIndex, card)
                val height = (card.bottom - card.top).dp
                val corner = adaptiveWeekCardCornerRadius(measuredCardLayoutWidth, height,
                    currentWindowSizeDp().width, currentWindowSizeDp().height, config.weekCardCornerProgress)
                CourseGlassCard(backdrop = backdrop, config = config, course = card.course,
                    muted = true, shape = RoundedRectangle(corner), onClick = null,
                    modifier = Modifier.offset(y = card.top.dp).fillMaxWidth()
                        .padding(horizontal = WeekCourseCardInset).height(height)
                        .weekPageTail(tailKey, tailCardOrder[tailKey], tailColumnFraction)
                        .homeSwitchGroup(tailCardOrder[tailKey]),
                    ) {
                    WeekCourseOverlayCardContent(card.course, config, muted = true)
                }
            }
        }
        renderedSegments.forEachIndexed { renderedIndex, rendered ->
            val groupIndex = rendered.groupIndex
            val group = rendered.group
            val segment = rendered.segment
            val glassCandidateId = weekGlassCandidateId(dayIndex, segment, groupIndex)
            val overlapController = LocalCourseOverlapPreview.current
            val hiddenByOverlap = overlapController?.hides(segment.course, dayIndex, editWeek) == true
            val overlapAdjustmentLabel = if (!editingAllowed) if (muted) "停" else "补" else null
            val overlapAdjustedDate = if (editingAllowed) null else
                scheduleWeekStartDate(config, editWeek).plusDays(
                    com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(config, dayIndex)
                )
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
                        editingAllowed = editingAllowed,
                        muted = muted,
                        adjustmentLabel = overlapAdjustmentLabel,
                        adjustedOccurrenceDate = overlapAdjustedDate,
                        isTopInGrid = meta.isTopInGrid
                    )
                }
            }
            val bounds = visibleCardBounds[renderedIndex]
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
                        cardOrderFraction = tailCardOrder[glassCandidateId],
                        columnOrderFraction = tailColumnFraction
                    )
                    // Keep the custom clock labels on the same moving surface as their card.
                    .homeSwitchGroup(tailCardOrder[glassCandidateId])
                    .zIndex(
                        if (LocalCourseRemoval.current?.matches(segment.course, editWeek) == true) 20f
                        else groupIndex.toFloat() + rendered.stackOrder * 0.01f
                    )
            ) {
                WeekCourseBlock(
                    course = segment.course,
                    periods = periods,
                    height = segmentHeight,
                    topInGrid = segmentTop,
                    cardColor = cardColor,
                    backdrop = backdrop,
                    config = config,
                    weekMotionDirection = weekMotionDirection,
                    weekMotionOutgoing = weekMotionOutgoing,
                    dayIndex = dayIndex,
                    periodIndex = periodIndexes[segment.startPosition],
                    shortcutPivotX = shortcutPivotX,
                    gridColumnWidth = gridColumnWidth,
                    cardLayoutWidth = measuredCardLayoutWidth,
                    periodRowHeight = periodRowHeight,
                    layerOffset = layerOffset,
                    layerTravel = layerTravel,
                    stackIndex = groupIndex,
                    cardOrderFraction = tailCardOrder[glassCandidateId],
                    columnOrderFraction = tailColumnFraction,
                    overlapEntries = overlapEntries,
                    overlapEntryKey = rendered.overlapKey,
                    showOverlapBadge = rendered.showOverlapBadge,
                    editingAllowed = editingAllowed,
                    muted = muted,
                    editMode = editMode,
                    editActivation = editActivation,
                    editWeek = editWeek,
                    allWeekCourses = allWeekCourses,
                    weekdayCount = weekdayCount,
                    onEnterEditMode = onEnterEditMode,
                    onUpdateSingleWeekCourse = onUpdateSingleWeekCourse,
                    onDeleteSingleWeekCourse = onDeleteSingleWeekCourse,
                    onCourseClick = onCourseClick,
                    onDragStateChanged = onDragStateChanged,
                    activeOverlayCourseId = activeOverlayCourseId,
                    activeOverlayTargetKey = activeOverlayTargetKey,
                    activeOverlayTargetWeek = activeOverlayTargetWeek,
                    onStartWeekEditOverlay = onStartWeekEditOverlay,
                    onDragWeekEditOverlay = onDragWeekEditOverlay,
                    onFinishMoveOverlay = onFinishMoveOverlay,
                    onFinishResizeOverlay = onFinishResizeOverlay,
                    onCancelWeekEditOverlay = onCancelWeekEditOverlay
                )
                if (!hiddenByOverlap) segment.course.customTimeRangeOrNull()?.let { (start, end) ->
                    val labelColor = glassForegroundColor(config)
                    WeekCourseTimeLabel(
                                text = start.toString(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = -(timeLabelHeight + WeekCustomTimeLabelGap).dp)
                                    .zIndex(12f),
                                color = labelColor,
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                    )
                    WeekCourseTimeLabel(
                                text = end.toString(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .offset(y = (timeLabelHeight + WeekCustomTimeLabelGap).dp)
                                    .zIndex(12f),
                                color = labelColor,
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                    )
                }
            }
        }

    }
}
