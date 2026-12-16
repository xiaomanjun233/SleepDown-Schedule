package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import java.time.LocalDate
import java.time.LocalTime

internal fun coursesVisibleInWeek(courses: List<CourseEntity>, week: Int): List<CourseEntity> {
    val visible = courses.filter { course ->
        course.timingReviewReason == null && !course.isHiddenByPeriodAlignment() && week in course.weeks && parityMatches(course.weekParity, week)
    }
    val singleWeekOverrideKeys = visible
        .filter { it.weeks.distinct() == listOf(week) }
        .map { it.occurrenceOverrideKey() }
        .toSet()
    if (singleWeekOverrideKeys.isEmpty()) return visible
    return visible.filter { course ->
        course.weeks.distinct() == listOf(week) || course.occurrenceOverrideKey() !in singleWeekOverrideKeys
    }
}

internal data class WeekCourseBuckets(
    val visibleCourses: List<CourseEntity>,
    val byWeekday: Map<Int, List<CourseEntity>>,
    val weekendHasCourse: Boolean,
    /** Days taken off by an adjustment: their regular cards stay visible but read-only and greyed. */
    val cancelledWeekdays: Set<Int> = emptySet(),
    /** Days that host lessons moved from another date: shown normally, but never edited in place. */
    val makeupWeekdays: Set<Int> = emptySet()
)

private val schoolWeekdays = (1..5).toList()
private val fullWeekdays = (1..7).toList()

/** Display keeps cancelled lessons as placeholders. Reminders still use coursesForDate. */
internal data class ScheduleDisplayDay(
    val date: LocalDate,
    val week: Int?,
    val adjustment: ScheduleAdjustment?,
    val periods: List<PeriodEntity>,
    val courses: List<CourseEntity>
) {
    val cancelled: Boolean get() = adjustment != null && adjustment.sourceDate == null
    val readOnly: Boolean get() = adjustment != null
}

/** Resolve the source once, then project its original lessons onto the destination bells. */
private data class DisplayDate(
    val date: LocalDate,
    val adjustment: ScheduleAdjustment?,
    val sourceWeek: Int?,
    val sourceWeekday: Int
) {
    fun project(
        courses: List<CourseEntity>,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        catalog: TimetableCatalog
    ): List<CourseEntity> = courses.map { original ->
        val course = if (adjustment?.sourceDate != null) original.copy(weekday = date.dayOfWeek.value) else original
        if (periods.isEmpty()) course else projectCourseArrangement(course, config, periods, catalog, date)
    }
}

private fun displayDate(config: ScheduleConfigEntity, date: LocalDate, week: Int?, today: LocalDate): DisplayDate {
    val adjustment = scheduleAdjustmentForDate(config, date)
    val source = adjustment?.sourceDate?.let(LocalDate::parse)
    val sourceWeek = if (week == null || source == null) week else adjustedTeachingWeekForDate(config, source, today)
    return DisplayDate(date, adjustment, sourceWeek, (source ?: date).dayOfWeek.value)
}

internal fun scheduleDisplayDay(state: AppState, date: LocalDate): ScheduleDisplayDay {
    val config = state.config
    val day = displayDate(config, date, scheduleWeekForDateOrNull(config, date), today = date)
    val periods = resolveTimetable(config, state.periods, state.timetableCatalog, date).periods.ifEmpty { state.periods }
    val courses = day.sourceWeek?.let { week ->
        // The override key includes weekday, so unrelated days cannot shadow this occurrence.
        val sources = state.courses.filter { it.weekday == day.sourceWeekday }.map { it.originalArrangement() }
        day.project(coursesVisibleInWeek(sources, week), config, periods, state.timetableCatalog)
            .filterNot { it.isHiddenByPeriodAlignment() }
            .sortedWith(compareBy<CourseEntity> { courseStartTime(it, periods) ?: LocalTime.MAX }.thenBy { it.name })
    }.orEmpty()
    return ScheduleDisplayDay(date, day.sourceWeek, day.adjustment, periods, courses)
}

internal fun weekCourseBuckets(courses: List<CourseEntity>, week: Int): WeekCourseBuckets {
    val visibleCourses = coursesVisibleInWeek(courses, week)
    return WeekCourseBuckets(
        visibleCourses = visibleCourses,
        byWeekday = visibleCourses.groupBy { it.weekday },
        weekendHasCourse = visibleCourses.any { it.weekday == 6 || it.weekday == 7 }
    )
}

internal data class ScheduleDisplayWeek(
    val periods: List<PeriodEntity>,
    val buckets: WeekCourseBuckets
)

/** The rail and its projected courses must use the same timetable, including on a combo change. */
internal fun scheduleDisplayWeek(state: AppState, week: Int, today: LocalDate): ScheduleDisplayWeek {
    val periods = resolveWeekTimetable(state.config, state.periods, state.timetableCatalog, week, today)
        .periods.ifEmpty { state.periods }
    return ScheduleDisplayWeek(periods, weekCourseBuckets(
        state.courses, week, state.config, today, state.timetableCatalog, periods
    ))
}

internal fun weekCourseBuckets(
    courses: List<CourseEntity>,
    week: Int,
    config: ScheduleConfigEntity,
    today: LocalDate = LocalDate.now(),
    catalog: TimetableCatalog = TimetableCatalog(),
    periods: List<PeriodEntity> = emptyList()
): WeekCourseBuckets {
    val start = scheduleWeekStartDate(config, week, today)
    val sources = courses.map { it.originalArrangement() }
    val sourceWeeks = mutableMapOf<Int, Map<Int, List<CourseEntity>>>()
    val cancelled = mutableSetOf<Int>()
    val makeup = mutableSetOf<Int>()
    val visible = fullWeekdays.flatMap { weekday ->
        val date = start.plusDays(scheduleWeekdayOffset(config, weekday))
        val day = displayDate(config, date, week, today)
        if (day.adjustment != null) {
            if (day.adjustment.sourceDate == null) cancelled += weekday else makeup += weekday
        }
        val sourceWeek = day.sourceWeek ?: return@flatMap emptyList()
        val byWeekday = sourceWeeks.getOrPut(sourceWeek) {
            coursesVisibleInWeek(sources, sourceWeek).groupBy { it.weekday }
        }
        day.project(byWeekday[day.sourceWeekday].orEmpty(), config, periods, catalog)
    }
    return WeekCourseBuckets(
        visibleCourses = visible,
        byWeekday = visible.groupBy { it.weekday },
        // Cancelled classes must not make an otherwise empty weekend claim to have courses.
        weekendHasCourse = visible.any { it.weekday >= 6 && it.weekday !in cancelled },
        cancelledWeekdays = cancelled,
        makeupWeekdays = makeup
    )
}

internal fun visibleWeekdaysForBuckets(
    buckets: WeekCourseBuckets,
    hideEmptyWeekends: Boolean,
    weekStartsOnSunday: Boolean = false
): List<Int> = if (hideEmptyWeekends && !buckets.weekendHasCourse) {
    schoolWeekdays
} else {
    if (weekStartsOnSunday) listOf(7, 1, 2, 3, 4, 5, 6) else fullWeekdays
}

internal fun CourseEntity.occurrenceOverrideKey(): String {
    return listOf(
        weekday.toString(),
        periods.distinct().sorted().joinToString(","),
        customStartTime.orEmpty(),
        customEndTime.orEmpty(),
        customPeriodTimes.orEmpty(),
        independentPeriodSchemeId?.toString().orEmpty(),
        name.trim()
    ).joinToString("|")
}
