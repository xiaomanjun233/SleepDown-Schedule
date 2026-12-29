package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

fun todayCourses(state: AppState): List<CourseEntity> {
    return coursesForDate(state, LocalDate.now())
}

fun coursesOutsideShortenedTerm(
    courses: List<CourseEntity>,
    scheduleId: Int,
    previousTotalWeeks: Int,
    nextTotalWeeks: Int
): List<CourseEntity> {
    if (nextTotalWeeks >= previousTotalWeeks) return emptyList()
    return courses.filter { course ->
        course.scheduleId == scheduleId &&
            course.weeks.any { it > nextTotalWeeks && parityMatches(course.weekParity, it) }
    }
}

fun coursesForDate(state: AppState, date: LocalDate): List<CourseEntity> =
    projectedCoursesForDate(state, date).filterNot { it.isHiddenByPeriodAlignment() }

/** Single-week lesson overrides replace regular multi-week lessons sharing the same name and slot. */
internal fun List<CourseEntity>.withoutOverriddenLessons(): List<CourseEntity> {
    val overrides = filter { it.followsTeachingCalendar && it.weeks.distinct().size == 1 }
        .mapTo(hashSetOf()) { it.occurrenceOverrideKey() }
    if (overrides.isEmpty()) return this
    return filter { !it.followsTeachingCalendar || it.weeks.distinct().size == 1 || it.occurrenceOverrideKey() !in overrides }
}

/** Only lessons follow the academic calendar. Exams and todos keep their own calendar slot. */
internal val CourseEntity.followsTeachingCalendar: Boolean get() = itemType == CourseItemType.COURSE

internal data class ScheduleOccurrenceDate(
    val date: LocalDate,
    val adjustment: ScheduleAdjustment?,
    val teachingDate: LocalDate?,
    val teachingWeek: Int?,
    val calendarWeek: Int?,
) {
    fun weekFor(course: CourseEntity) = if (course.followsTeachingCalendar) teachingWeek else calendarWeek

    fun matches(course: CourseEntity, keepCancelled: Boolean): Boolean {
        if (!course.followsTeachingCalendar) {
            val explicitDate = course.explicitEventDateOrNull()
            if (explicitDate != null) {
                return date == explicitDate
            }
        }
        val weekday = if (course.followsTeachingCalendar) {
            if (teachingDate == null && !keepCancelled) return false
            (teachingDate ?: date).dayOfWeek.value
        } else date.dayOfWeek.value
        if (course.weekday != weekday) return false
        val week = weekFor(course) ?: return false
        return week in course.weeks && parityMatches(course.weekParity, week)
    }
}

internal fun occurrenceDate(
    config: ScheduleConfigEntity,
    date: LocalDate,
    today: LocalDate = LocalDate.now(),
    gridWeek: Int? = null,
    makeupAnchor: LocalDate = today,
): ScheduleOccurrenceDate {
    val adjustment = scheduleAdjustmentForDate(config, date)
    val source = if (adjustment == null) date else adjustment.sourceDate?.let(LocalDate::parse)
    val regularWeek = if (gridWeek != null) gridWeek.takeIf { it in 1..config.totalWeeks.coerceAtLeast(1) }
        else scheduleWeekForDateOrNull(config, date)
    val teachingWeek = if (source != null && source != date) adjustedTeachingWeekForDate(config, source, makeupAnchor)
        else regularWeek
    val eventCalendarWeek = when {
        gridWeek != null -> gridWeek
        config.autoCurrentWeek && parseScheduleDate(config.termStartDate) != null ->
            regularWeek ?: postTermWeekForDateOrNull(config, date)
        else -> {
            // Without a term start date (or in manual-week mode), anchor currentWeek to today's
            // calendar week so single-week exams/todos do not fire on every consecutive week.
            val anchorWeekStart = scheduleCalendarWeekStart(config, today)
            val queryWeekStart = scheduleCalendarWeekStart(config, date)
            val weekOffset = Math.floorDiv(ChronoUnit.DAYS.between(anchorWeekStart, queryWeekStart), 7L).toInt()
            val resolved = config.currentWeek.coerceIn(1, config.totalWeeks.coerceAtLeast(1)) + weekOffset
            resolved.takeIf { it >= 1 }
        }
    }
    return ScheduleOccurrenceDate(date, adjustment, source, teachingWeek, eventCalendarWeek)
}

/** Includes scheduled courses with no usable time so exports can report skipped rows. */
internal fun projectedCoursesForDate(
    state: AppState,
    date: LocalDate,
    today: LocalDate = LocalDate.now(),
): List<CourseEntity> {
    val day = occurrenceDate(state.config, date, today = today)
    val dayPeriods = resolveTimetable(state.config, state.periods, state.timetableCatalog, date)
        .periods.ifEmpty { state.periods }
    val matched = state.courses.asSequence()
        .filter { day.matches(it, keepCancelled = false) }
        .map { it.originalArrangement() }
        .toList()
        .withoutOverriddenLessons()
    return projectCourseArrangements(matched, state.config, dayPeriods, state.timetableCatalog, date)
        .sortedBy { courseStartTime(it, dayPeriods) ?: LocalTime.MAX }
}

fun scheduleDayNavigationRange(
    config: ScheduleConfigEntity,
    today: LocalDate = LocalDate.now(),
    courses: List<CourseEntity> = emptyList(),
): ClosedRange<LocalDate>? {
    if (!config.autoCurrentWeek || config.termStartDate.isNullOrBlank()) return null
    val start = parseScheduleDate(config.termStartDate) ?: return null
    val end = scheduleTermEndDate(config) ?: return null
    val makeupDates = decodeScheduleAdjustments(config.scheduleAdjustmentsJson).mapNotNull { entry ->
        val source = entry.sourceDate?.let(::parseScheduleDate) ?: return@mapNotNull null
        if (adjustedTeachingWeekForDate(config, source, today) == null) null else parseScheduleDate(entry.date)
    }
    // Before/after the semester the current date remains a useful empty landing page, and explicit
    // makeup dates stay browsable without exposing arbitrary clamped pre/post-term days.
    val minDate = (listOf(today, start) + makeupDates).minOrNull() ?: start
    val lastEvent = courses.asSequence().filterNot { it.followsTeachingCalendar }.mapNotNull { event ->
        val week = event.weeks.filter { it > config.totalWeeks && parityMatches(event.weekParity, it) }.maxOrNull()
            ?: return@mapNotNull null
        scheduleWeekStartDate(config, week, today).plusDays(scheduleWeekdayOffset(config, event.weekday))
    }.maxOrNull()
    val maxDate = (listOfNotNull(today, end, lastEvent) + makeupDates).maxOrNull() ?: end
    return minDate..maxDate
}

fun courseStartTime(course: CourseEntity, periods: List<PeriodEntity>): LocalTime? {
    return courseTimeSegments(course, periods).minOfOrNull { it.start }
}

fun courseEndTime(course: CourseEntity, periods: List<PeriodEntity>): LocalTime? {
    return courseTimeSegments(course, periods).maxOfOrNull { it.end }
}

fun courseTimeLabel(course: CourseEntity, periods: List<PeriodEntity>): String {
    val start = courseStartTime(course, periods)?.toString() ?: "--:--"
    val end = courseEndTime(course, periods)?.toString() ?: "--:--"
    return start + " - " + end
}

/** Split only missing scheduled periods; ordinary breaks within consecutive periods stay together. */
internal fun courseReminderSessions(course: CourseEntity, periods: List<PeriodEntity>): List<CourseEntity> {
    course.effectiveArrangementOrNull()?.let { return courseAlignmentFragments(course, periods) }
    if (course.hasCustomTime()) return listOf(course)
    val positions = periods.sortedBy { it.periodIndex }.map { it.periodIndex }
    val selected = course.periods.toSet()
    val groups = mutableListOf<MutableList<Int>>()
    var previousPosition = -2
    positions.forEachIndexed { position, period ->
        if (period in selected) {
            if (position != previousPosition + 1) groups += mutableListOf<Int>()
            groups.last() += period
            previousPosition = position
        }
    }
    return groups.map { course.copy(periods = it.toList()) }
}

/** A stable axis across week swipes, including seasonal bells and makeup dates. */
fun scheduleTimeAxisIntervals(state: AppState, today: LocalDate = LocalDate.now()): List<Pair<LocalTime, LocalTime>> {
    val intervals = state.courses.flatMap { course ->
        course.weeks.filter { it in 1..state.config.totalWeeks && parityMatches(course.weekParity, it) }.flatMap { week ->
            val date = scheduleWeekStartDate(state.config, week, today)
                .plusDays(scheduleWeekdayOffset(state.config, course.weekday))
            resolveCourseOccurrence(course, state.config, state.periods, state.timetableCatalog, date).segments
                .map { it.start to it.end }
        }
    }
    val adjusted = decodeScheduleAdjustments(state.config.scheduleAdjustmentsJson).flatMap { adjustment ->
        coursesForDate(state, LocalDate.parse(adjustment.date)).flatMap { course ->
            courseTimeSegments(course, state.periods).map { it.start to it.end }
        }
    }
    return (intervals + adjusted).distinct()
}
