package com.xiaomanjun.sleepdownschedule.domain.course

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity

internal fun CourseEntity.hasSameOccurrenceSlot(other: CourseEntity): Boolean {
    return weekday == other.weekday &&
        periods.distinct().sorted() == other.periods.distinct().sorted() &&
        name.trim() == other.name.trim() &&
        teacher.orEmpty().trim() == other.teacher.orEmpty().trim() &&
        location.orEmpty().trim() == other.location.orEmpty().trim() &&
        note.orEmpty().trim() == other.note.orEmpty().trim() &&
        customStartTime == other.customStartTime &&
        customEndTime == other.customEndTime &&
        customPeriodTimes == other.customPeriodTimes &&
        originalPeriodTimes == other.originalPeriodTimes &&
        independentPeriodSchemeId == other.independentPeriodSchemeId && credit == other.credit &&
        customColorArgb == other.customColorArgb &&
        weekParity == other.weekParity &&
        scheduleId == other.scheduleId
}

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
    val sourcePaletteIndex: Int?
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
        reviewReason = timingReviewReason, legacySource = legacyTimingSourceJson, sourcePaletteIndex = sourcePaletteIndex
    )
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
