package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Stored weekdays remain ISO 1..7; this only maps them into a schedule's week. */
fun scheduleWeekdayOffset(config: ScheduleConfigEntity, weekday: Int): Long =
    scheduleWeekdayOffset(config.weekStartsOnSunday, weekday)

fun scheduleCalendarWeekStart(config: ScheduleConfigEntity, date: LocalDate): LocalDate =
    scheduleCalendarWeekStart(config.weekStartsOnSunday, date)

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
    config: ScheduleConfigEntity, date: LocalDate, today: LocalDate = LocalDate.now(), gridWeek: Int? = null,
): ScheduleOccurrenceDate {
    val adjustment = scheduleAdjustmentForDate(config, date)
    val source = if (adjustment == null) date else adjustment.sourceDate?.let(LocalDate::parse)
    val regularWeek = if (gridWeek != null) gridWeek.takeIf { it in 1..config.totalWeeks.coerceAtLeast(1) }
        else scheduleWeekForDateOrNull(config, date)
    val teachingWeek = if (source != null && source != date) adjustedTeachingWeekForDate(config, source, today)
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
    return state.courses.asSequence()
        .filter { day.matches(it, keepCancelled = false) }
        .map { it.originalArrangement() }
        .toList()
        .withoutOverriddenLessons()
        .map { projectCourseArrangement(it, state.config, dayPeriods, state.timetableCatalog, date) }
        .sortedBy { courseStartTime(it, dayPeriods) ?: LocalTime.MAX }
}

private fun List<PeriodEntity>.toPeriodTimes(): List<CoursePeriodTime> = mapNotNull { period ->
    val start = runCatching { LocalTime.parse(period.startTime) }.getOrNull() ?: return@mapNotNull null
    val end = runCatching { LocalTime.parse(period.endTime) }.getOrNull() ?: return@mapNotNull null
    CoursePeriodTime(period.periodIndex, start, end)
}

/**
 * Resolves the period represented by the current point on the schedule timeline.
 * A normal break remains attached to the period that just started, up to the next
 * period's start. This keeps the marker stable for schedules whose stored end time
 * is intentionally short, while still hiding it before the first and after the last period.
 */
fun currentTimelinePeriod(periods: List<PeriodEntity>, now: LocalTime): PeriodEntity? {
    val activeIndex = computeCurrentTimelinePeriodIndex(periods.toPeriodTimes(), now) ?: return null
    return periods.firstOrNull { it.periodIndex == activeIndex }
}

fun derivedScheduleTermState(
    config: ScheduleConfigEntity,
    today: LocalDate = LocalDate.now()
): ScheduleTermState = computeScheduleTermState(
    autoCurrentWeek = config.autoCurrentWeek,
    termStartDate = config.termStartDate,
    totalWeeks = config.totalWeeks,
    weekStartsOnSunday = config.weekStartsOnSunday,
    today = today,
)

internal fun ScheduleConfigEntity.withDerivedScheduleTermState(
    today: LocalDate = LocalDate.now()
): ScheduleConfigEntity {
    val derived = derivedScheduleTermState(this, today)
    return if (termState == derived) this else copy(termState = derived)
}

fun effectiveCurrentWeek(config: ScheduleConfigEntity, today: LocalDate = LocalDate.now()): Int =
    computeEffectiveCurrentWeek(
        autoCurrentWeek = config.autoCurrentWeek,
        termStartDate = config.termStartDate,
        currentWeek = config.currentWeek,
        totalWeeks = config.totalWeeks,
        weekStartsOnSunday = config.weekStartsOnSunday,
        today = today,
    )

/**
 * Resolves the editable current-week fields through one rule shared by every settings surface.
 * In automatic mode the date is the only source of truth; otherwise the manual value is kept.
 */
fun resolveScheduleCurrentWeek(
    baseConfig: ScheduleConfigEntity,
    totalWeeks: Int,
    manualCurrentWeek: Int,
    termStartDate: String?,
    autoCurrentWeek: Boolean,
    today: LocalDate = LocalDate.now()
): Int {
    val safeTotal = totalWeeks.coerceIn(1, 60)
    val safeManual = manualCurrentWeek.coerceIn(1, safeTotal)
    if (!autoCurrentWeek || parseScheduleDate(termStartDate) == null) return safeManual
    val automaticConfig = baseConfig.copy(
        totalWeeks = safeTotal,
        currentWeek = safeManual,
        termStartDate = termStartDate?.trim()?.ifBlank { null },
        autoCurrentWeek = true
    )
    // currentWeek is persisted as the manual fallback. Before the opening date and
    // after the final teaching day there is no current teaching week to write back.
    return scheduleWeekForDateOrNull(automaticConfig, today)
        ?: safeManual
}

fun isBeforeScheduleTerm(config: ScheduleConfigEntity, today: LocalDate = LocalDate.now()): Boolean {
    if (!config.autoCurrentWeek || config.termStartDate.isNullOrBlank()) return false
    val startDate = parseScheduleDate(config.termStartDate) ?: return false
    return today.isBefore(startDate)
}

fun scheduleTermEndDate(config: ScheduleConfigEntity): LocalDate? = computeScheduleTermEndDate(
    autoCurrentWeek = config.autoCurrentWeek,
    termStartDate = config.termStartDate,
    totalWeeks = config.totalWeeks,
    weekStartsOnSunday = config.weekStartsOnSunday,
)

fun isAfterScheduleTerm(
    config: ScheduleConfigEntity,
    today: LocalDate = LocalDate.now()
): Boolean = scheduleTermEndDate(config)?.let(today::isAfter) == true

fun scheduleTermStatusLabel(config: ScheduleConfigEntity, date: LocalDate): String? = when (derivedScheduleTermState(config, date)) {
    ScheduleTermState.UPCOMING -> "暂未开学"
    ScheduleTermState.ENDED -> "学期已结束"
    ScheduleTermState.INVALID -> if (config.termStartDate.isNullOrBlank()) "待设置开学日期" else "学期日期无效"
    else -> null
}

fun scheduleTermStatusDescription(config: ScheduleConfigEntity, date: LocalDate): String =
    when (derivedScheduleTermState(config, date)) {
        ScheduleTermState.MANUAL -> "手动设置 · 第 ${config.currentWeek.coerceIn(1, config.totalWeeks.coerceAtLeast(1))} 周"
        ScheduleTermState.UPCOMING -> "暂未开学"
        ScheduleTermState.ACTIVE -> "进行中 · 第 ${effectiveCurrentWeek(config, date)} 周"
        ScheduleTermState.ENDED -> "学期已结束"
        ScheduleTermState.INVALID -> if (config.termStartDate.isNullOrBlank()) "待设置开学日期" else "学期日期无效"
    }

/** Returns null outside the actual teaching-term date range instead of folding into week 1/N. */
fun scheduleWeekForDateOrNull(config: ScheduleConfigEntity, date: LocalDate): Int? =
    computeScheduleWeekForDateOrNull(
        autoCurrentWeek = config.autoCurrentWeek,
        termStartDate = config.termStartDate,
        currentWeek = config.currentWeek,
        totalWeeks = config.totalWeeks,
        weekStartsOnSunday = config.weekStartsOnSunday,
        date = date,
    )

internal fun postTermWeekForDateOrNull(config: ScheduleConfigEntity, date: LocalDate): Int? =
    computePostTermWeekForDateOrNull(
        autoCurrentWeek = config.autoCurrentWeek,
        termStartDate = config.termStartDate,
        totalWeeks = config.totalWeeks,
        weekStartsOnSunday = config.weekStartsOnSunday,
        date = date,
    )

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

fun scheduleWeekStartDate(
    config: ScheduleConfigEntity,
    displayWeek: Int,
    today: LocalDate = LocalDate.now()
): LocalDate = computeScheduleWeekStartDate(
    autoCurrentWeek = config.autoCurrentWeek,
    termStartDate = config.termStartDate,
    currentWeek = config.currentWeek,
    totalWeeks = config.totalWeeks,
    weekStartsOnSunday = config.weekStartsOnSunday,
    displayWeek = displayWeek,
    today = today,
)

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

/** Exact-time events outside teaching rows (including breaks) need their own visible card. */
internal fun courseNeedsSupplementaryWeekRow(course: CourseEntity, periods: List<PeriodEntity>): Boolean =
    course.hasCustomTime() && (exactTimeWeekPlacement(course, periods)?.heightRows ?: 0f) <= 0f

/**
 * Keeps exact-time courses compatible with the existing period-backed grid and notifications.
 * Every period touched by the exact interval becomes an anchor; if the interval sits completely
 * inside a break, the nearest period start is used as a stable fallback.
 */
fun courseAnchorPeriodsForTimeRange(
    start: LocalTime,
    end: LocalTime,
    periods: List<PeriodEntity>
): List<Int> = computeAnchorPeriodsForTimeRange(start, end, periods.toPeriodTimes())

internal fun exactTimeWeekPlacement(
    course: CourseEntity,
    periods: List<PeriodEntity>
): WeekExactTimePlacement? {
    val (courseStart, courseEnd) = course.customTimeRangeOrNull() ?: return null
    return computeExactTimeWeekPlacement(courseStart, courseEnd, periods.toPeriodTimes())
}
