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
    return visible.withoutOverriddenLessons()
}

private fun List<CourseEntity>.withoutOverriddenLessons(): List<CourseEntity> {
    val overrides = filter { it.followsTeachingCalendar && it.weeks.distinct().size == 1 }
        .mapTo(hashSetOf()) { it.occurrenceOverrideKey() }
    if (overrides.isEmpty()) return this
    return filter { !it.followsTeachingCalendar || it.weeks.distinct().size == 1 || it.occurrenceOverrideKey() !in overrides }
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
    val courses: List<CourseEntity>,
    val calendarWeek: Int? = week,
) {
    val cancelled: Boolean get() = adjustment != null && adjustment.sourceDate == null
    val readOnly: Boolean get() = adjustment != null
    fun weekFor(course: CourseEntity) = if (course.followsTeachingCalendar) week else calendarWeek
    fun muted(course: CourseEntity) = cancelled && course.followsTeachingCalendar
    fun readOnly(course: CourseEntity) = readOnly && course.followsTeachingCalendar
}

private fun ScheduleOccurrenceDate.displayCourses(
    courses: List<CourseEntity>, config: ScheduleConfigEntity, periods: List<PeriodEntity>, catalog: TimetableCatalog,
): List<CourseEntity> = courses.asSequence()
    .filter { matches(it, keepCancelled = true) && it.timingReviewReason == null }
    .map { it.originalArrangement() }
    .toList().withoutOverriddenLessons()
    .map { original ->
        val course = if (original.weekday == date.dayOfWeek.value) original else original.copy(weekday = date.dayOfWeek.value)
        if (periods.isEmpty()) course else projectCourseArrangement(course, config, periods, catalog, date)
    }

internal fun scheduleDisplayDay(state: AppState, date: LocalDate): ScheduleDisplayDay {
    val config = state.config
    val day = occurrenceDate(config, date, today = date)
    val periods = resolveTimetable(config, state.periods, state.timetableCatalog, date).periods.ifEmpty { state.periods }
    val courses = day.displayCourses(state.courses, config, periods, state.timetableCatalog)
        .filterNot { it.isHiddenByPeriodAlignment() }
        .sortedWith(compareBy<CourseEntity> { courseStartTime(it, periods) ?: LocalTime.MAX }.thenBy { it.name })
    return ScheduleDisplayDay(date, day.teachingWeek ?: day.calendarWeek, day.adjustment, periods, courses, day.calendarWeek)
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
    val byWeekday = courses.groupBy { it.weekday }
    val cancelled = mutableSetOf<Int>()
    val makeup = mutableSetOf<Int>()
    val visible = fullWeekdays.flatMap { weekday ->
        val date = start.plusDays(scheduleWeekdayOffset(config, weekday))
        val day = occurrenceDate(config, date, today, gridWeek = week)
        if (day.adjustment != null) {
            if (day.adjustment.sourceDate == null) cancelled += weekday else makeup += weekday
        }
        val sourceDay = day.teachingDate?.dayOfWeek?.value
        val candidates = if (sourceDay != null && sourceDay != weekday)
            byWeekday[sourceDay].orEmpty() + byWeekday[weekday].orEmpty()
        else byWeekday[weekday].orEmpty()
        day.displayCourses(candidates, config, periods, catalog)
    }
    return WeekCourseBuckets(
        visibleCourses = visible,
        byWeekday = visible.groupBy { it.weekday },
        // Cancelled classes must not make an otherwise empty weekend claim to have courses.
        weekendHasCourse = visible.any { it.weekday >= 6 && (!it.followsTeachingCalendar || it.weekday !in cancelled) },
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
        itemType.name,
        weekday.toString(),
        periods.distinct().sorted().joinToString(","),
        customStartTime.orEmpty(),
        customEndTime.orEmpty(),
        customPeriodTimes.orEmpty(),
        independentPeriodSchemeId?.toString().orEmpty(),
        name.trim()
    ).joinToString("|")
}
