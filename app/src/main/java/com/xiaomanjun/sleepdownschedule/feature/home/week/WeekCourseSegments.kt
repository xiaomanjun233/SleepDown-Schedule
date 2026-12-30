package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleAdjustmentForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleDisplayWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.domain.course.WeekConflictGroup
import com.xiaomanjun.sleepdownschedule.domain.course.WeekCourseSegment
import com.xiaomanjun.sleepdownschedule.domain.course.buildWeekConflictGroups
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeSegments
import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.occurrenceOverrideKey
import com.xiaomanjun.sleepdownschedule.domain.schedule.exactTimeWeekPlacement
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapEntry
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapSlot
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.layoutScheduleOverlapSlots
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.overlapEntryKey
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.LocalDate
import kotlinx.coroutines.flow.map

internal data class WeekOverlapSegmentMeta(
    val key: String,
    val course: CourseEntity,
    val startSlot: Double,
    val endSlot: Double,
    val isTopInGrid: Boolean
)

internal data class WeekRenderedSegment(
    val groupIndex: Int,
    val group: WeekConflictGroup,
    val segment: WeekCourseSegment,
    val overlapKey: String = "",
    val stackOrder: Int = 0,
    val showOverlapBadge: Boolean = false,
    val overlapGroup: List<WeekOverlapSegmentMeta> = emptyList()
)

internal const val WeekCustomTimeLabelGap = 1f
internal val WeekCourseCardInset = 2.dp

internal fun weekCardVerticalBounds(
    segment: WeekCourseSegment,
    periods: List<PeriodEntity>,
    cardHeight: Dp,
    timeGrid: WeekTimeSlotGrid? = null,
    edgeLabelHeight: Float = 12f,
    useRailClocks: Boolean = false,
): Pair<Float, Float> {
    val customRange = segment.course.customTimeRangeOrNull()
    val actual = if (useRailClocks) courseTimeSegments(segment.course, periods) else emptyList()
    val first = actual.minByOrNull { it.start }
    val last = actual.maxByOrNull { it.end }
    val timeRange = if (first != null && last != null) first.start to last.end else customRange
    timeRange?.let { (start, end) ->
        val overallRange = actual.size == 1 && segment.course.periods.size > 1
        val firstLesson = if (overallRange) segment.course.periods.minOrNull() else first?.index
        val lastLesson = if (overallRange) segment.course.periods.maxOrNull() else last?.index
        val top = timeGrid?.clockPosition(start, firstLesson)
        val bottom = timeGrid?.clockPosition(end, lastLesson)
        if (top != null && bottom != null) {
            val from = if (bottom > top) top else if (top >= timeGrid.totalHeight) timeGrid.rowTops.lastOrNull() ?: 0f else top
            val to = if (bottom > top) bottom else (from + cardHeight.value).coerceAtMost(timeGrid.totalHeight)
            val labelSpace = if (customRange != null) edgeLabelHeight else WeekCourseCardInset.value
            val inset = minOf(labelSpace, ((to - from) - 18f).coerceAtLeast(0f) / 2)
            return (from + inset) to (to - inset).coerceAtLeast(from + inset + 1f)
        }
    }
    val exact = exactTimeWeekPlacement(segment.course, periods)
    val startRow = exact?.topRows ?: segment.startPosition.toFloat()
    val endRow = startRow + (exact?.heightRows ?: segment.span.toFloat())
    return weekGridCardBounds(startRow, endRow, cardHeight, timeGrid, insetPeriod = exact == null)
}

internal fun weekGridCardBounds(
    startRow: Float,
    endRow: Float,
    cardHeight: Dp,
    timeGrid: WeekTimeSlotGrid?,
    insetPeriod: Boolean = true
): Pair<Float, Float> {
    val inset = if (insetPeriod) WeekCourseCardInset.value else 0f
    val top = (timeGrid?.top(startRow) ?: cardHeight.value * startRow) + inset
    val bottom = (timeGrid?.bottom(endRow) ?: cardHeight.value * endRow) - inset
    val height = (bottom - top).coerceAtLeast(if (insetPeriod) 18f else 1f)
    return top to top + height
}

internal fun weekGlassCandidateId(
    dayIndex: Int,
    segment: WeekCourseSegment,
    groupIndex: Int
): String = "$dayIndex:${segment.course.id}:${segment.startPosition}:${segment.endPosition}:$groupIndex"

internal fun renderedWeekSegments(
    weekday: Int,
    periods: List<PeriodEntity>,
    conflictGroups: List<WeekConflictGroup>,
    conflictFocusCourseId: Long?,
    conflictFocusCourseKey: String?
): List<WeekRenderedSegment> {
    data class RawCandidate(
        val key: String,
        val groupIndex: Int,
        val group: WeekConflictGroup,
        val segment: WeekCourseSegment,
        val startSlot: Double,
        val endSlot: Double,
        val slot: ScheduleOverlapSlot
    )

    val rawCandidates = mutableListOf<RawCandidate>()
    var preferredTopKey: String? = null

    conflictGroups.forEachIndexed { groupIndex, group ->
        val courseCount = group.courses.size
        group.courses.forEachIndexed { courseIndex, course ->
            val courseSegments = group.segments.filter { it.course.id == course.id }
            val segments = if (course.hasCustomTime() && course.arrangementProjection == null) {
                courseSegments.minByOrNull { it.startPosition }?.let(::listOf).orEmpty()
            } else {
                courseSegments
            }
            val matchesFocus = course.id == conflictFocusCourseId ||
                (conflictFocusCourseKey != null && course.occurrenceOverrideKey() == conflictFocusCourseKey)
            segments.forEach { segment ->
                val exact = exactTimeWeekPlacement(segment.course, periods)
                val startSlot = exact?.topRows?.toDouble() ?: segment.startPosition.toDouble()
                val endSlot = exact?.let { (it.topRows + it.heightRows).toDouble() }
                    ?: (segment.endPosition + 1).toDouble()
                val entryKey = overlapEntryKey(segment.course, weekday, startSlot, endSlot)
                if (matchesFocus && preferredTopKey == null) {
                    preferredTopKey = entryKey
                }
                rawCandidates += RawCandidate(
                    key = entryKey,
                    groupIndex = groupIndex,
                    group = group,
                    segment = segment,
                    startSlot = startSlot,
                    endSlot = endSlot,
                    slot = ScheduleOverlapSlot(
                        id = entryKey,
                        weekday = weekday,
                        start = startSlot,
                        end = endSlot,
                        stableOrder = courseCount - courseIndex
                    )
                )
            }
        }
    }

    if (rawCandidates.isEmpty()) return emptyList()
    val candidateById = rawCandidates.associateBy { it.key }
    val placements = layoutScheduleOverlapSlots(
        slots = rawCandidates.map { it.slot },
        preferredTopId = preferredTopKey
    )
    return placements.mapNotNull { placement ->
        val candidate = candidateById[placement.slot.id] ?: return@mapNotNull null
        val groupMetas = placement.previewGroup.mapNotNull { groupSlot ->
            val groupCandidate = candidateById[groupSlot.id] ?: return@mapNotNull null
            WeekOverlapSegmentMeta(
                key = groupSlot.id,
                course = groupCandidate.segment.course,
                startSlot = groupCandidate.startSlot,
                endSlot = groupCandidate.endSlot,
                isTopInGrid = groupSlot.id == placement.previewGroup.last().id
            )
        }
        WeekRenderedSegment(
            groupIndex = candidate.groupIndex,
            group = candidate.group,
            segment = candidate.segment,
            overlapKey = candidate.key,
            stackOrder = placement.stackOrder,
            showOverlapBadge = placement.showOverlapBadge,
            overlapGroup = groupMetas
        )
    }
}

internal fun resolveLiveOverlapEntriesForDay(
    state: AppState,
    week: Int,
    weekday: Int,
    anchorCourseIds: Set<Long>
): List<ScheduleOverlapEntry> {
    if (anchorCourseIds.isEmpty()) return emptyList()
    val today = LocalDate.now()
    val date = scheduleWeekStartDate(state.config, week, today).plusDays(scheduleWeekdayOffset(state.config, weekday))
    val adjustment = scheduleAdjustmentForDate(state.config, date)
    val (periods, buckets) = scheduleDisplayWeek(state, week, today)
    val dayCourses = buckets.byWeekday[weekday].orEmpty().filterNot {
        it.followsTeachingCalendar && adjustment?.allDayPlaceholder == true && adjustment.sourceDate == null
    }
    if (dayCourses.isEmpty()) return emptyList()
    val periodIndexes = periods.map { it.periodIndex }
    val segments = renderedWeekSegments(
        weekday = weekday,
        periods = periods,
        conflictGroups = buildWeekConflictGroups(dayCourses, periodIndexes, periods),
        conflictFocusCourseId = null,
        conflictFocusCourseKey = null
    )
    val editingAllowed = adjustment == null
    val muted = adjustment != null && adjustment.sourceDate == null
    val adjustmentLabel = if (!editingAllowed) if (muted) "停" else "补" else null
    val adjustedDate = date.takeIf { adjustment != null }
    val matchedGroup = segments
        .filter { it.overlapGroup.any { meta -> meta.course.id in anchorCourseIds } }
        .maxByOrNull { it.overlapGroup.size }
        ?.overlapGroup
        .orEmpty()
    if (matchedGroup.size <= 1) return emptyList()
    return matchedGroup.map { meta ->
        ScheduleOverlapEntry(
            key = meta.key,
            course = meta.course,
            weekday = weekday,
            week = week,
            startSlot = meta.startSlot,
            endSlot = meta.endSlot,
            editingAllowed = editingAllowed || !meta.course.followsTeachingCalendar,
            muted = muted && meta.course.followsTeachingCalendar,
            adjustmentLabel = adjustmentLabel.takeIf { meta.course.followsTeachingCalendar },
            adjustedOccurrenceDate = adjustedDate.takeIf { meta.course.followsTeachingCalendar },
            isTopInGrid = meta.isTopInGrid
        )
    }
}
