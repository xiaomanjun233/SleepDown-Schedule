package com.xiaomanjun.sleepdownschedule.feature.home.week

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.domain.course.alreadyScheduledAt
import com.xiaomanjun.sleepdownschedule.domain.course.buildWeekConflictGroups
import com.xiaomanjun.sleepdownschedule.domain.course.wouldBeAbsorbedBy
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapSlot
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.layoutScheduleOverlapSlots
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.overlapEntryKey
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import kotlin.math.roundToInt

internal fun continuousSpanFrom(course: CourseEntity, start: Int, periodIndexes: List<Int>): Int {
    var span = 0
    var expected = start
    for (periodIndex in periodIndexes.dropWhile { it != start }) {
        if (periodIndex != expected || periodIndex !in course.periods) break
        span += 1
        expected += 1
    }
    return span
}

internal data class WeekCourseEditTarget(
    val weekday: Int,
    val periods: List<Int>,
    val valid: Boolean
)

internal fun WeekEditOverlayRequest.rowTopFor(period: Int): Float {
    val index = periodIndexes.indexOf(period).coerceAtLeast(0)
    return rowTopsPx.getOrNull(index) ?: index * periodRowHeightPx
}

internal fun WeekEditOverlayRequest.columnFor(day: Int): Int =
    if (weekdays.isEmpty()) day - 1 else weekdays.indexOf(day).coerceAtLeast(0)

internal fun WeekEditOverlayRequest.weekdayAfterMove(deltaX: Float): Int {
    val days = weekdays.ifEmpty { (1..weekdayCount).toList() }
    return days[(columnFor(dayIndex) + (deltaX / gridColumnWidthPx).roundToInt()).coerceIn(days.indices)]
}

internal fun WeekEditOverlayRequest.columnDeltaTo(day: Int): Int = columnFor(day) - columnFor(dayIndex)

internal fun WeekEditOverlayRequest.startPeriodAfterMove(deltaY: Float): Int =
    periodIndexes.minByOrNull { kotlin.math.abs(rowTopFor(it) - rowTopFor(periodIndex) - deltaY) } ?: periodIndex

internal fun WeekEditOverlayRequest.heightForSpan(span: Int, startPeriod: Int = periodIndex, gap: Float = 0f): Float {
    val first = periodIndexes.indexOf(startPeriod).coerceAtLeast(0)
    val last = (first + span.coerceAtLeast(1) - 1).coerceAtMost(periodIndexes.lastIndex)
    if (last < first) return periodRowHeightPx
    return (rowTopFor(periodIndexes[last]) + periodRowHeightPx - rowTopFor(startPeriod) - gap).coerceAtLeast(1f)
}

internal fun WeekEditOverlayRequest.spanForHeight(height: Float, gap: Float = 0f): Int =
    (1..maxSpan.coerceAtLeast(1)).minByOrNull { kotlin.math.abs(heightForSpan(it, gap = gap) - height) } ?: 1

// Keep physical finger travel independent from the resistance of the moving edge.
internal fun WeekEditOverlayRequest.resizedHeight(height: Float, deltaY: Float, padding: Float): Float =
    (height + deltaY).coerceIn(
        heightForSpan(1, gap = padding),
        heightForSpan(maxSpan, gap = padding)
    )

internal fun WeekEditOverlayRequest.resizeFrameHeight(raw: Float, gap: Float): Float {
    var lower = heightForSpan(1, gap = gap)
    if (raw <= lower) return lower
    for (span in 2..maxSpan) {
        val upper = heightForSpan(span, gap = gap)
        if (raw <= upper) return lower + LauncherDragMotion.resizeTravel(raw - lower, upper - lower)
        lower = upper
    }
    return lower
}

/** Preview and release share the same grid. Velocity only affects the landing animation. */
internal fun WeekEditOverlayRequest.moveTarget(deltaX: Float, gridDeltaY: Float) =
    weekCourseEditTarget(periodIndexes, weekdayAfterMove(deltaX), startPeriodAfterMove(gridDeltaY), currentSpan, weekdayCount)

internal fun WeekEditOverlayRequest.resizeTarget(height: Float, gap: Float = 0f) =
    weekCourseEditTarget(periodIndexes, dayIndex, periodIndex, spanForHeight(height, gap), weekdayCount)

internal fun weekCourseEditTarget(
    periodIndexes: List<Int>,
    weekday: Int,
    startPeriod: Int,
    span: Int,
    weekdayCount: Int
): WeekCourseEditTarget {
    val safeWeekday = weekday.coerceIn(1, weekdayCount.coerceAtLeast(1))
    if (periodIndexes.isEmpty() || span <= 0) {
        return WeekCourseEditTarget(safeWeekday, emptyList(), false)
    }
    val requestedPosition = periodIndexes.indexOf(startPeriod).let { exactPosition ->
        when {
            exactPosition >= 0 -> exactPosition
            // A fast release can put the overlay a few pixels below the timetable. Treat that
            // overshoot as the last legal start row instead of rejecting an otherwise valid drop
            // on the bottom cell. Keep an above-top release invalid so accidental edge escapes
            // still spring back to the source card.
            startPeriod > periodIndexes.last() -> periodIndexes.lastIndex
            else -> -1
        }
    }
    if (requestedPosition < 0) {
        return WeekCourseEditTarget(safeWeekday, emptyList(), false)
    }
    val maxStartPosition = (periodIndexes.size - span).coerceAtLeast(0)
    val startPosition = requestedPosition.coerceIn(0, maxStartPosition)
    val targetPeriods = periodIndexes.drop(startPosition).take(span)
    return WeekCourseEditTarget(
        weekday = safeWeekday,
        periods = targetPeriods,
        valid = targetPeriods.size == span
    )
}

internal fun canCommitWeekCourseEditMove(
    target: WeekCourseEditTarget,
    canMoveToWeekday: Boolean,
    crossingWeek: Boolean,
    original: CourseEntity,
    edited: CourseEntity,
    destinationWeekCourses: List<CourseEntity> = emptyList(),
): Boolean {
    if (!target.valid || !canMoveToWeekday) return false
    if (!crossingWeek && edited.weekday == original.weekday && edited.periods == original.periods) return false
    val destinationWeek = edited.weeks.singleOrNull() ?: return false
    if (crossingWeek && original.alreadyScheduledAt(edited, destinationWeek)) return false
    if (destinationWeekCourses.any { other ->
            other.id != original.id && edited.wouldBeAbsorbedBy(other, destinationWeek, ignoreOriginalPeriodTimes = true)
        }
    ) return false
    return true
}

internal fun canCommitWeekCourseEditResize(
    target: WeekCourseEditTarget,
    original: CourseEntity,
    edited: CourseEntity,
    editWeek: Int = 0,
    weekCourses: List<CourseEntity> = emptyList(),
): Boolean {
    if (!target.valid || edited.periods == original.periods) return false
    if (editWeek > 0 && weekCourses.any { other ->
            other.id != original.id && edited.wouldBeAbsorbedBy(other, editWeek, ignoreOriginalPeriodTimes = true)
        }
    ) return false
    return true
}

internal data class WeekEditOverlapOutcome(
    val movedCardEndsBehindFront: Boolean,
    val frontHostCourse: CourseEntity?,
    val overlapCount: Int
)

internal fun predictWeekEditOverlapOutcome(
    original: CourseEntity,
    edited: CourseEntity,
    weekCourses: List<CourseEntity>,
    periodIndexes: List<Int>,
    week: Int
): WeekEditOverlapOutcome {
    if (periodIndexes.isEmpty()) {
        return WeekEditOverlapOutcome(movedCardEndsBehindFront = false, frontHostCourse = null, overlapCount = 1)
    }
    val remainingDayCourses = weekCourses.filter { other ->
        other.id != original.id &&
            week in other.weeks &&
            parityMatches(other.weekParity, week) &&
            other.weekday == edited.weekday
    }
    val simulatedMovedId = (weekCourses.maxOfOrNull { it.id } ?: 0L) + 1L
    val simulatedMoved = edited.copy(
        id = simulatedMovedId,
        weeks = listOf(week),
        weekParity = WeekParity.ALL
    )
    val postDropCourses = remainingDayCourses + simulatedMoved
    val courseById = postDropCourses.associateBy { it.id }
    val conflictGroups = buildWeekConflictGroups(postDropCourses, periodIndexes)
    data class SlotCandidate(val key: String, val courseId: Long, val slot: ScheduleOverlapSlot)
    val candidates = mutableListOf<SlotCandidate>()
    conflictGroups.forEach { group ->
        val courseCount = group.courses.size
        group.courses.forEachIndexed { courseIndex, course ->
            val segments = if (course.hasCustomTime() && course.arrangementProjection == null) {
                group.segments.filter { it.course.id == course.id }.minByOrNull { it.startPosition }?.let(::listOf).orEmpty()
            } else {
                group.segments.filter { it.course.id == course.id }
            }
            segments.forEach { segment ->
                val startSlot = segment.startPosition.toDouble()
                val endSlot = (segment.endPosition + 1).toDouble()
                val key = "${overlapEntryKey(course, edited.weekday, startSlot, endSlot)}_${courseCount - courseIndex}"
                candidates += SlotCandidate(
                    key = key,
                    courseId = course.id,
                    slot = ScheduleOverlapSlot(
                        id = key,
                        weekday = edited.weekday,
                        start = startSlot,
                        end = endSlot,
                        stableOrder = courseCount - courseIndex
                    )
                )
            }
        }
    }
    if (candidates.isEmpty()) {
        return WeekEditOverlapOutcome(movedCardEndsBehindFront = false, frontHostCourse = null, overlapCount = 1)
    }
    val candidateByKey = candidates.associateBy { it.key }
    val placements = layoutScheduleOverlapSlots(candidates.map { it.slot })
    val placementById = placements.associateBy { it.slot.id }
    val movedPlacements = placements.filter { placement ->
        candidateByKey[placement.slot.id]?.courseId == simulatedMovedId
    }
    val editedPlacement = movedPlacements.firstOrNull { it.overlapCount > 1 }
        ?: return WeekEditOverlapOutcome(movedCardEndsBehindFront = false, frontHostCourse = null, overlapCount = 1)
    val topSlot = editedPlacement.overlapGroup.lastOrNull()
        ?: return WeekEditOverlapOutcome(movedCardEndsBehindFront = false, frontHostCourse = null, overlapCount = editedPlacement.overlapCount)
    if (topSlot.id == editedPlacement.slot.id) {
        return WeekEditOverlapOutcome(
            movedCardEndsBehindFront = false,
            frontHostCourse = null,
            overlapCount = editedPlacement.overlapCount
        )
    }
    val topCandidate = candidateByKey[topSlot.id]
    val frontHostCourse = topCandidate?.let { courseById[it.courseId] }
    val topCount = placementById[topSlot.id]?.overlapCount ?: editedPlacement.overlapCount
    return WeekEditOverlapOutcome(
        movedCardEndsBehindFront = frontHostCourse != null,
        frontHostCourse = frontHostCourse,
        overlapCount = topCount
    )
}
