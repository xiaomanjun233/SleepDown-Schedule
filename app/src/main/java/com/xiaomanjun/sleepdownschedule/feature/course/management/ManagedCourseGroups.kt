package com.xiaomanjun.sleepdownschedule.feature.course.management

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.isHiddenByPeriodAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.managedCourseGroupKey

internal data class ManagedCourseGroup(
    val key: String,
    val courses: List<CourseEntity>
) {
    val representative: CourseEntity = courses.minBy(CourseEntity::id)
    val isExam: Boolean get() = representative.itemType == CourseItemType.EXAM
}

private val arrangementOrder = compareBy<CourseEntity> { it.weekday }
    .thenBy { it.customTimeRangeOrNull()?.first }
    .thenBy { it.periods.minOrNull() ?: Int.MAX_VALUE }
    .thenBy { it.id }

internal fun buildManagedCourseGroups(courses: List<CourseEntity>): List<ManagedCourseGroup> = courses
    .groupBy(::managedCourseGroupKey)
    .map { (key, entries) -> ManagedCourseGroup(key, entries.sortedWith(arrangementOrder)) }
    .sortedWith(
        compareBy<ManagedCourseGroup> { it.representative.customColorArgb ?: Long.MAX_VALUE }
            .thenBy { it.key }
    )

internal fun managedCourseGroupForCourseId(
    courses: List<CourseEntity>,
    courseId: Long
): ManagedCourseGroup? {
    val selected = courses.firstOrNull { it.id == courseId } ?: return null
    val key = managedCourseGroupKey(selected)
    val entries = courses.filter { managedCourseGroupKey(it) == key }
    return ManagedCourseGroup(key, entries.sortedWith(arrangementOrder))
}

internal data class ManagedCourseDaySummary(val weekday: Int, val times: List<String>)

internal fun buildManagedCourseDaySummaries(
    courses: List<CourseEntity>, periods: List<PeriodEntity>, weekStartsOnSunday: Boolean
): List<ManagedCourseDaySummary> = courses.groupBy(CourseEntity::weekday).entries
    .sortedBy { (day, _) -> if (weekStartsOnSunday) day % 7 else day }
    .map { (day, entries) ->
        ManagedCourseDaySummary(day, entries.map { arrangement ->
            if (arrangement.isHiddenByPeriodAlignment()) {
                "暂不显示 · 原始第${arrangement.originalArrangement().periods.joinToString("、")}节"
            } else courseTimeLabel(arrangement, periods).replace(" - ", "–")
        }.distinct())
    }
