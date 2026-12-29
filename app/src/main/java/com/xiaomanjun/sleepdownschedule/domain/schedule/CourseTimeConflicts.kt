package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import java.time.LocalTime

fun CourseEntity.conflictsWith(other: CourseEntity, week: Int): Boolean {
    return conflictsWith(other, week, emptyList())
}

fun CourseEntity.conflictsWith(
    other: CourseEntity,
    week: Int,
    periodDefinitions: List<PeriodEntity>
): Boolean {
    if (id == other.id || scheduleId != other.scheduleId || weekday != other.weekday) return false
    if (week !in weeks || week !in other.weeks) return false
    if (!parityMatches(weekParity, week) || !parityMatches(other.weekParity, week)) return false
    if (periodDefinitions.isNotEmpty()) {
        val ownIntervals = occupiedTimeIntervals(periodDefinitions)
        val otherIntervals = other.occupiedTimeIntervals(periodDefinitions)
        return ownIntervals.any { (ownStart, ownEnd) ->
                otherIntervals.any { (otherStart, otherEnd) ->
                    ownStart < otherEnd && otherStart < ownEnd
                }
        }
    }
    val otherPeriods = other.periods.toHashSet()
    return periods.any(otherPeriods::contains)
}

internal fun CourseEntity.occupiedTimeIntervals(
    periodDefinitions: List<PeriodEntity>
): List<Pair<LocalTime, LocalTime>> {
    return courseTimeSegments(this, periodDefinitions).map { it.start to it.end }
}
