package com.xiaomanjun.sleepdownschedule.feature.course.management

import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.isHiddenByPeriodAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardColorKey

internal data class ManagedCourseGroup(
    val key: String,
    val courses: List<CourseEntity>
) {
    val representative: CourseEntity get() = courses.minBy(CourseEntity::id)
}

internal fun buildManagedCourseGroups(courses: List<CourseEntity>): List<ManagedCourseGroup> = courses
    .groupBy(::courseCardColorKey)
    .map { (key, entries) ->
        ManagedCourseGroup(
            key = key,
            courses = entries.sortedWith(
                compareBy<CourseEntity> { it.weekday }
                    .thenBy { it.customTimeRangeOrNull()?.first }
                    .thenBy { it.periods.minOrNull() ?: Int.MAX_VALUE }
                    .thenBy { it.id }
            )
        )
    }
    .sortedWith(
        compareBy<ManagedCourseGroup> { it.representative.customColorArgb ?: Long.MAX_VALUE }
            .thenBy { it.key }
    )

internal fun managedCourseGroupForCourseId(
    courses: List<CourseEntity>,
    courseId: Long
): ManagedCourseGroup? {
    val selected = courses.firstOrNull { it.id == courseId } ?: return null
    val key = courseCardColorKey(selected)
    return buildManagedCourseGroups(courses).firstOrNull { it.key == key }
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
