package com.xiaomanjun.sleepdownschedule.domain.course

import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.domain.schedule.*

import java.time.LocalDate
import java.time.LocalTime

/**
 * A visually continuous portion of a course. Imported courses may contain
 * discontinuous period indexes, so they must not be represented by one tall card.
 */
data class WeekCourseSegment(
    val course: CourseEntity,
    val startPosition: Int,
    val endPosition: Int,
    val periods: List<Int>
) {
    val span: Int get() = endPosition - startPosition + 1
}

/** A connected component in the interval-overlap graph for one weekday. */
data class WeekConflictGroup(
    val segments: List<WeekCourseSegment>
) {
    val courses: List<CourseEntity> = segments
        .map { it.course }
        .distinctBy { it.id }

    val hasConflict: Boolean get() = courses.size > 1
}

fun buildWeekConflictGroups(
    courses: List<CourseEntity>,
    periodIndexes: List<Int>,
    periodDefinitions: List<PeriodEntity> = emptyList()
): List<WeekConflictGroup> {
    if (periodIndexes.isEmpty()) return emptyList()
    val positionByPeriod = periodIndexes.withIndex().associate { it.value to it.index }
    val segments = courses.flatMap { courseWeekDisplayFragments(it, periodDefinitions) }.flatMap { course ->
        val positions = course.displayPeriodIndices()
            .mapNotNull(positionByPeriod::get)
            .distinct()
            .sorted()
        if (positions.isEmpty()) {
            emptyList()
        } else if (periodDefinitions.isNotEmpty() && course.customTimeRangeOrNull() != null) {
            listOf(course.toWeekSegment(positions.first(), positions.last(), periodIndexes))
        } else {
            buildList {
                var start = positions.first()
                var previous = start
                positions.drop(1).forEach { position ->
                    if (position != previous + 1) {
                        add(course.toWeekSegment(start, previous, periodIndexes))
                        start = position
                    }
                    previous = position
                }
                add(course.toWeekSegment(start, previous, periodIndexes))
            }
        }
    }.sortedWith(
        compareBy<WeekCourseSegment> { it.startPosition }
            .thenBy { it.endPosition }
            .thenBy { it.course.id }
    )
    if (segments.isEmpty()) return emptyList()

    fun overlaps(first: WeekCourseSegment, second: WeekCourseSegment): Boolean {
        if (first.startPosition > second.endPosition || second.startPosition > first.endPosition) {
            return false
        }
        if (periodDefinitions.isEmpty() ||
            (!first.course.hasCustomTime() && !second.course.hasCustomTime())
        ) return true
        val firstIntervals = first.course.occupiedTimeIntervals(periodDefinitions)
        val secondIntervals = second.course.occupiedTimeIntervals(periodDefinitions)
        if (firstIntervals.isEmpty() || secondIntervals.isEmpty()) return true
        return firstIntervals.any { (firstStart, firstEnd) ->
            secondIntervals.any { (secondStart, secondEnd) ->
                firstStart < secondEnd && secondStart < firstEnd
            }
        }
    }

    val remaining = segments.indices.toMutableSet()
    val groups = mutableListOf<WeekConflictGroup>()
    while (remaining.isNotEmpty()) {
        val queue = ArrayDeque<Int>()
        val component = mutableListOf<WeekCourseSegment>()
        val firstIndex = remaining.first()
        remaining.remove(firstIndex)
        queue.addLast(firstIndex)
        while (queue.isNotEmpty()) {
            val index = queue.removeFirst()
            val segment = segments[index]
            component += segment
            val connected = remaining.filter { candidate -> overlaps(segment, segments[candidate]) }
            connected.forEach { candidate ->
                remaining.remove(candidate)
                queue.addLast(candidate)
            }
        }
        groups += WeekConflictGroup(
            component.sortedWith(
                compareBy<WeekCourseSegment> { courseStartTime(it.course, periodDefinitions) ?: LocalTime.MIN }
                    .thenBy { it.startPosition }
                    .thenBy { it.endPosition }
                    .thenBy { it.course.id }
            )
        )
    }
    return groups.sortedWith(
        compareBy<WeekConflictGroup> { group -> group.segments.minOf { it.startPosition } }
            .thenBy { group -> group.segments.minOf { it.endPosition } }
    )
}

fun conflictWeeksForEditedCourse(
    original: CourseEntity,
    edited: CourseEntity,
    courses: List<CourseEntity>,
    periodDefinitions: List<PeriodEntity> = emptyList()
): List<Int> {
    return edited.weeks
        .distinct()
        .sorted()
        .filter { week ->
            parityMatches(edited.weekParity, week) &&
                courses.any { other ->
                    other.id != original.id &&
                        edited.conflictsWith(other, week, periodDefinitions) &&
                        !original.conflictsWith(other, week, periodDefinitions)
                }
        }
}

fun conflictWeeksForEditedCourseGroup(
    originals: List<CourseEntity>,
    edited: List<CourseEntity>,
    courses: List<CourseEntity>,
    periodDefinitions: List<PeriodEntity> = emptyList()
): List<Int> {
    val originalIds = originals.map(CourseEntity::id).toSet()
    val otherCourses = courses.filterNot { it.id in originalIds }
    return edited
        .flatMap(CourseEntity::weeks)
        .distinct()
        .sorted()
        .filter { week ->
            edited.any { replacement ->
                replacement.weekday in 1..7 &&
                    week in replacement.weeks &&
                    otherCourses.any { other ->
                        replacement.conflictsWith(other, week, periodDefinitions) &&
                            originals.none { original ->
                                original.conflictsWith(other, week, periodDefinitions)
                            }
                    }
            }
        }
}

fun conflictWeeksForAddedCourses(
    added: List<CourseEntity>,
    courses: List<CourseEntity>,
    periodDefinitions: List<PeriodEntity> = emptyList()
): List<Int> = added
    .flatMap(CourseEntity::weeks)
    .distinct()
    .sorted()
    .filter { week ->
        added.any { candidate ->
            week in candidate.weeks &&
                courses.any { existing ->
                    candidate.conflictsWith(existing, week, periodDefinitions)
                }
        }
    }

data class AddedCourseConflictCheck(
    val conflictWeeks: List<Int>,
    val unresolvedTimingReason: String? = null,
)

/**
 * Resolves conflicts on each candidate week's actual calendar date against the full timetable
 * catalog (including date-rule combo schemes and independent course schemes).
 */
fun checkConflictsForAddedCourses(
    added: List<CourseEntity>,
    courses: List<CourseEntity>,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    catalog: TimetableCatalog = TimetableCatalog(),
    today: LocalDate = LocalDate.now(),
): AddedCourseConflictCheck {
    val dateCaches = HashMap<LocalDate, TimetableResolutionCache>()
    val conflictWeeks = linkedSetOf<Int>()
    var unresolvedTimingReason: String? = null

    val candidateWeeks = added.flatMap(CourseEntity::weeks).distinct().sorted()
    for (week in candidateWeeks) {
        for (candidate in added) {
            if (week !in candidate.weeks || !parityMatches(candidate.weekParity, week)) continue
            val metadataOnly = periods.isEmpty() &&
                config.activeTimetableComboId == null &&
                candidate.independentPeriodSchemeId == null &&
                !candidate.hasCustomTime()
            if (metadataOnly) {
                if (courses.any { existing -> candidate.conflictsWith(existing, week, emptyList()) }) {
                    conflictWeeks += week
                }
                continue
            }
            val date = scheduleWeekStartDate(config, week, today)
                .plusDays(scheduleWeekdayOffset(config, candidate.weekday))
            val cache = dateCaches.getOrPut(date) { TimetableResolutionCache(config, periods, catalog, date) }
            val candidateOcc = resolveCourseOccurrence(candidate, config, periods, catalog, date, cache)
            if (candidateOcc.reviewReason != null && unresolvedTimingReason == null) {
                unresolvedTimingReason = candidateOcc.reviewReason
            }
            for (existing in courses) {
                if (existing.scheduleId != candidate.scheduleId || existing.weekday != candidate.weekday) continue
                if (week !in existing.weeks || !parityMatches(existing.weekParity, week)) continue
                val existingOcc = resolveCourseOccurrence(existing, config, periods, catalog, date, cache)
                if (existingOcc.reviewReason != null && unresolvedTimingReason == null) {
                    unresolvedTimingReason = existingOcc.reviewReason
                }
                val overlaps = if (candidateOcc.segments.isNotEmpty() && existingOcc.segments.isNotEmpty()) {
                    candidateOcc.segments.any { a ->
                        existingOcc.segments.any { b -> a.start < b.end && b.start < a.end }
                    }
                } else {
                    candidate.periods.any { it in existing.periods }
                }
                if (overlaps) conflictWeeks += week
            }
        }
    }
    return AddedCourseConflictCheck(
        conflictWeeks = conflictWeeks.toList().sorted(),
        unresolvedTimingReason = unresolvedTimingReason,
    )
}

fun conflictWeeksForSingleWeekEdit(
    original: CourseEntity,
    edited: CourseEntity,
    targetWeek: Int,
    courses: List<CourseEntity>,
    periodDefinitions: List<PeriodEntity> = emptyList()
): List<Int> {
    val destinationWeek = edited.weeks.distinct().singleOrNull() ?: targetWeek
    if (destinationWeek != targetWeek) return conflictWeeksForAddedCourses(
        listOf(edited.copy(id = 0, weeks = listOf(destinationWeek))),
        courses.filterNot { it.id == original.id } + original.copy(weeks = original.weeks.filter { it != targetWeek }),
        periodDefinitions
    )
    return conflictWeeksForEditedCourse(original.copy(weeks = listOf(targetWeek)),
        edited.copy(weeks = listOf(targetWeek)), courses, periodDefinitions)
}

private fun CourseEntity.toWeekSegment(
    start: Int,
    end: Int,
    periodIndexes: List<Int>
): WeekCourseSegment {
    return WeekCourseSegment(
        course = this,
        startPosition = start,
        endPosition = end,
        periods = periodIndexes.subList(start, end + 1)
    )
}
