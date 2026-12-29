package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import java.time.LocalTime

// Source-compatible names; immutable values live in model, independently of domain rules.
typealias AlignedCourseTime = com.xiaomanjun.sleepdownschedule.model.AlignedCourseTime
typealias EffectiveCourseArrangement = com.xiaomanjun.sleepdownschedule.model.EffectiveCourseArrangement
typealias CoursePeriodTime = com.xiaomanjun.sleepdownschedule.model.CoursePeriodTime

/** Metadata edits retain the full source even when the caller came from a grid fragment. */
fun CourseEntity.originalArrangement(): CourseEntity {
    val source = arrangementProjection?.source ?: return this
    return copy(
        periods = source.periods,
        customStartTime = source.customStartTime,
        customEndTime = source.customEndTime,
        customPeriodTimes = source.customPeriodTimes,
        originalPeriodTimes = source.originalPeriodTimes,
        arrangementProjection = null,
    )
}

fun CourseEntity.arrangementForWrite(): CourseEntity =
    if (arrangementProjection?.matches(this) == true) originalArrangement()
    else if (arrangementProjection != null) copy(arrangementProjection = null, originalPeriodTimes = null)
    else this

fun CourseEntity.effectiveArrangementOrNull(): EffectiveCourseArrangement? =
    arrangementProjection?.takeIf { it.matches(this) }

fun CourseEntity.isHiddenByPeriodAlignment(): Boolean =
    effectiveArrangementOrNull()?.times?.isEmpty() == true

fun CourseEntity.displayPeriodIndices(): List<Int> =
    effectiveArrangementOrNull()?.periods ?: periods

fun encodeCoursePeriodTimes(times: List<CoursePeriodTime>): String? = times.takeIf { it.isNotEmpty() }
    ?.sortedBy { it.index }?.joinToString(";") { "${it.index},${it.start}-${it.end}" }

fun CourseEntity.customTimeRangeOrNull(): Pair<LocalTime, LocalTime>? {
    effectiveArrangementOrNull()?.let { display ->
        val start = display.displayStart?.let(LocalTime::parse) ?: return null
        val end = display.displayEnd?.let(LocalTime::parse) ?: return null
        return (start to end).takeIf { end > start }
    }
    val start = customStartTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
    val end = customEndTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
    return (start to end).takeIf { end.isAfter(start) }
}

fun CourseEntity.hasCustomTime(): Boolean = effectiveArrangementOrNull()?.let { it.times.any { time -> time.exact } }
    ?: (customTimeRangeOrNull() != null || !customPeriodTimes.isNullOrBlank())

internal fun courseAllowsWeekPeriodDrag(course: CourseEntity): Boolean {
    val source = course.originalArrangement()
    return source.independentPeriodSchemeId == null && source.customStartTime == null &&
        source.customPeriodTimes.isNullOrBlank() && !course.hasCustomTime() &&
        course.effectiveArrangementOrNull()?.hiddenPeriods?.isNotEmpty() != true
}

internal fun List<PeriodEntity>.toPeriodTimes(): List<CoursePeriodTime> = mapNotNull { period ->
    val start = runCatching { LocalTime.parse(period.startTime) }.getOrNull() ?: return@mapNotNull null
    val end = runCatching { LocalTime.parse(period.endTime) }.getOrNull() ?: return@mapNotNull null
    CoursePeriodTime(period.periodIndex, start, end)
}

/**
 * Keeps exact-time courses compatible with the existing period-backed grid and notifications.
 * Every period touched by the exact interval becomes an anchor; if the interval sits completely
 * inside a break, the nearest period start is used as a stable fallback.
 */
fun courseAnchorPeriodsForTimeRange(
    start: LocalTime,
    end: LocalTime,
    periods: List<PeriodEntity>,
): List<Int> = computeAnchorPeriodsForTimeRange(start, end, periods.toPeriodTimes())

internal fun exactTimeWeekPlacement(
    course: CourseEntity,
    periods: List<PeriodEntity>,
): WeekExactTimePlacement? {
    val (courseStart, courseEnd) = course.customTimeRangeOrNull() ?: return null
    return computeExactTimeWeekPlacement(courseStart, courseEnd, periods.toPeriodTimes())
}

/** Exact-time events outside teaching rows (including breaks) need their own visible card. */
internal fun courseNeedsSupplementaryWeekRow(course: CourseEntity, periods: List<PeriodEntity>): Boolean =
    course.hasCustomTime() && (exactTimeWeekPlacement(course, periods)?.heightRows ?: 0f) <= 0f

/** Match complete consecutive lessons only; partial overlaps and ambiguous grids stay exact. */
fun matchingPeriodIndicesForTimeRange(
    start: LocalTime,
    end: LocalTime,
    periods: List<PeriodEntity>,
): List<Int> = matchingPeriodSpan(
    start,
    end,
    periods.sortedBy { it.periodIndex }.map {
        CoursePeriodTime(it.periodIndex, LocalTime.parse(it.startTime), LocalTime.parse(it.endTime))
    }.filter { it.end > it.start },
).map { it.index }

/** A legacy per-lesson clock is ordinary only when every lesson exactly fits the current grid. */
fun matchingPeriodIndicesForCourseClock(
    start: String?,
    end: String?,
    clock: String?,
    selectedIndices: List<Int>,
    periods: List<PeriodEntity>,
): List<Int> {
    val lessons = parseCoursePeriodTimes(clock)
    if (!clock.isNullOrBlank() && lessons.isEmpty()) return emptyList()
    if (lessons.isNotEmpty()) {
        if (lessons.map { it.index }.sorted() != selectedIndices.distinct().sorted()) return emptyList()
        val mapped = lessons.sortedBy { it.start }.map { lesson ->
            matchingPeriodIndicesForTimeRange(lesson.start, lesson.end, periods)
                .takeIf { it.isNotEmpty() } ?: return emptyList()
        }.flatten()
        val order = periods.sortedBy { it.periodIndex }.map { it.periodIndex }
        val positions = mapped.map(order::indexOf)
        if (positions.distinct().size != positions.size ||
            positions.zipWithNext().any { (a, b) -> b != a + 1 }
        ) return emptyList()
        return mapped
    }
    val from = start?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return emptyList()
    val to = end?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return emptyList()
    return matchingPeriodIndicesForTimeRange(from, to, periods)
}

private fun matchingPeriodSpan(
    start: LocalTime,
    end: LocalTime,
    targets: List<CoursePeriodTime>,
): List<CoursePeriodTime> {
    val touched = targets.withIndex().filter { it.value.start < end && it.value.end > start }
    if (touched.isEmpty() || touched.first().value.start != start || touched.last().value.end != end) {
        return emptyList()
    }
    if (touched.zipWithNext().any { (a, b) ->
            b.index != a.index + 1 || a.value.end > b.value.start
        }
    ) return emptyList()
    return touched.map { it.value }
}
