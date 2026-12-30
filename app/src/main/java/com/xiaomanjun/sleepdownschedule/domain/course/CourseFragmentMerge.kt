package com.xiaomanjun.sleepdownschedule.domain.course

import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.WeekParity

private data class CourseMergeKey(
    val scheduleId: Int,
    val name: String,
    val teacher: String,
    val location: String,
    val note: String,
    val weekday: Int,
    val periods: List<Int>,
    val customStartTime: String?,
    val customEndTime: String?,
    val customPeriodTimes: String?,
    val originalPeriodTimes: String?,
    val customColorArgb: Long?,
    val weekParity: WeekParity,
    val independentPeriodSchemeId: Long?,
    val credit: Float?,
    val reviewReason: String?,
    val legacySource: String?,
    val sourcePaletteIndex: Int?,
    val itemType: CourseItemType,
    val externalKey: String?,
    val reminderEnabled: Boolean,
    val reminderLeadMinutes: Int?
)

private fun CourseEntity.mergeKey(): CourseMergeKey {
    return CourseMergeKey(
        scheduleId = scheduleId,
        name = name.trim(),
        teacher = teacher.orEmpty().trim(),
        location = location.orEmpty().trim(),
        note = note.orEmpty().trim(),
        weekday = weekday,
        periods = periods.distinct().sorted(),
        customStartTime = customStartTime,
        customEndTime = customEndTime,
        customPeriodTimes = customPeriodTimes,
        originalPeriodTimes = originalPeriodTimes,
        customColorArgb = customColorArgb,
        weekParity = weekParity,
        independentPeriodSchemeId = independentPeriodSchemeId, credit = credit,
        reviewReason = timingReviewReason, legacySource = legacyTimingSourceJson, sourcePaletteIndex = sourcePaletteIndex,
        itemType = itemType, externalKey = externalKey,
        reminderEnabled = reminderEnabled, reminderLeadMinutes = reminderLeadMinutes
    )
}

/** Moving onto the same lesson in another active week would silently drop the source week. */
internal fun CourseEntity.alreadyScheduledAt(destination: CourseEntity, week: Int): Boolean =
    week in weeks && parityMatches(weekParity, week) &&
        mergeKey() == destination.mergeKey().copy(weekParity = weekParity)

/**
 * True when inserting [this] into [week] would collide with [other] under [planCourseFragmentMerges],
 * causing the moved occurrence to be absorbed without increasing the lesson count.
 */
internal fun CourseEntity.wouldBeAbsorbedBy(
    other: CourseEntity,
    week: Int,
    ignoreOriginalPeriodTimes: Boolean = false,
): Boolean {
    if (week !in other.weeks || !parityMatches(other.weekParity, week)) return false
    val incomingKey = mergeKey().copy(
        weekParity = WeekParity.ALL,
        originalPeriodTimes = if (ignoreOriginalPeriodTimes) null else originalPeriodTimes,
    )
    val existingKey = other.mergeKey().copy(
        weekParity = WeekParity.ALL,
        originalPeriodTimes = if (ignoreOriginalPeriodTimes) null else other.originalPeriodTimes,
    )
    return incomingKey == existingKey
}

/** Merge by persisted identity, keeping the oldest row and its references. */
internal data class CourseFragmentMerge(
    val replacement: CourseEntity?,
    val redundantIds: List<Long>
)

internal fun planCourseFragmentMerges(courses: List<CourseEntity>): List<CourseFragmentMerge> =
    courses.groupBy { it.mergeKey() }.values.mapNotNull { fragments ->
        if (fragments.size < 2) return@mapNotNull null
        val ordered = fragments.sortedBy { it.id }
        val keep = ordered.first()
        val weeks = ordered.flatMap { it.weeks }.filter { it > 0 }.distinct().sorted()
        CourseFragmentMerge(
            replacement = if (weeks.isNotEmpty() && keep.weeks != weeks) keep.copy(weeks = weeks) else null,
            redundantIds = ordered.drop(1).map { it.id }
        )
    }
