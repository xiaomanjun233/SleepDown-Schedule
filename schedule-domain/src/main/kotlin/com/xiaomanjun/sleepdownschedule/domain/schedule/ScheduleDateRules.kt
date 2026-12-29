package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.CoursePeriodTime
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Stored weekdays remain ISO 1..7; this only maps them into a schedule's week. */
fun scheduleWeekdayOffset(weekStartsOnSunday: Boolean, weekday: Int): Long =
    (if (weekStartsOnSunday) weekday % 7 else weekday - 1).toLong()

fun scheduleCalendarWeekStart(weekStartsOnSunday: Boolean, date: LocalDate): LocalDate =
    date.minusDays(scheduleWeekdayOffset(weekStartsOnSunday, date.dayOfWeek.value))

fun parseScheduleDate(value: String?): LocalDate? {
    val text = value?.trim().orEmpty()
    if (text.isBlank()) return null
    val normalized = text.replace('.', '-').replace('/', '-')
    return runCatching { LocalDate.parse(normalized) }.getOrNull()
}

fun formatScheduleDate(date: LocalDate): String {
    return DateTimeFormatter.ofPattern("yyyy.MM.dd").format(date)
}

fun DayOfWeek.toChineseWeekday(): Int = when (this) {
    DayOfWeek.MONDAY -> 1
    DayOfWeek.TUESDAY -> 2
    DayOfWeek.WEDNESDAY -> 3
    DayOfWeek.THURSDAY -> 4
    DayOfWeek.FRIDAY -> 5
    DayOfWeek.SATURDAY -> 6
    DayOfWeek.SUNDAY -> 7
}

fun parityMatches(parity: WeekParity, week: Int): Boolean = when (parity) {
    WeekParity.ALL -> true
    WeekParity.ODD -> week % 2 == 1
    WeekParity.EVEN -> week % 2 == 0
}

fun parityLabel(parity: WeekParity): String = when (parity) {
    WeekParity.ALL -> "每周"
    WeekParity.ODD -> "单周"
    WeekParity.EVEN -> "双周"
}

fun computeScheduleTermState(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
    today: LocalDate,
): ScheduleTermState {
    if (!autoCurrentWeek) return ScheduleTermState.MANUAL
    val startDate = parseScheduleDate(termStartDate) ?: return ScheduleTermState.INVALID
    if (today.isBefore(startDate)) return ScheduleTermState.UPCOMING
    val firstWeekStart = scheduleCalendarWeekStart(weekStartsOnSunday, startDate)
    val endDate = firstWeekStart.plusWeeks(totalWeeks.coerceAtLeast(1).toLong()).minusDays(1)
    return if (today.isAfter(endDate)) ScheduleTermState.ENDED else ScheduleTermState.ACTIVE
}

fun computeScheduleTermEndDate(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
): LocalDate? {
    if (!autoCurrentWeek || termStartDate.isNullOrBlank()) return null
    val startDate = parseScheduleDate(termStartDate) ?: return null
    val firstWeekStart = scheduleCalendarWeekStart(weekStartsOnSunday, startDate)
    return firstWeekStart.plusWeeks(totalWeeks.coerceAtLeast(1).toLong()).minusDays(1)
}

fun computeEffectiveCurrentWeek(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    currentWeek: Int,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
    today: LocalDate,
): Int {
    val safeTotalWeeks = totalWeeks.coerceAtLeast(1)
    if (!autoCurrentWeek || termStartDate.isNullOrBlank()) return currentWeek.coerceIn(1, safeTotalWeeks)
    val startDate = parseScheduleDate(termStartDate) ?: return currentWeek.coerceIn(1, safeTotalWeeks)
    val start = scheduleCalendarWeekStart(weekStartsOnSunday, startDate)
    val days = ChronoUnit.DAYS.between(start, today)
    val calculated = (Math.floorDiv(days, 7L) + 1).toInt()
    return calculated.coerceIn(1, safeTotalWeeks)
}

/** Returns null outside the actual teaching-term date range instead of folding into week 1/N. */
fun computeScheduleWeekForDateOrNull(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    currentWeek: Int,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
    date: LocalDate,
): Int? {
    if (!autoCurrentWeek || termStartDate.isNullOrBlank()) {
        return computeEffectiveCurrentWeek(
            autoCurrentWeek,
            termStartDate,
            currentWeek,
            totalWeeks,
            weekStartsOnSunday,
            date,
        )
    }
    val startDate = parseScheduleDate(termStartDate) ?: return computeEffectiveCurrentWeek(
        autoCurrentWeek,
        termStartDate,
        currentWeek,
        totalWeeks,
        weekStartsOnSunday,
        date,
    )
    val endDate = computeScheduleTermEndDate(
        autoCurrentWeek,
        termStartDate,
        totalWeeks,
        weekStartsOnSunday,
    ) ?: return computeEffectiveCurrentWeek(
        autoCurrentWeek,
        termStartDate,
        currentWeek,
        totalWeeks,
        weekStartsOnSunday,
        date,
    )
    if (date.isBefore(startDate) || date.isAfter(endDate)) return null
    val firstWeekStart = scheduleCalendarWeekStart(weekStartsOnSunday, startDate)
    return (ChronoUnit.DAYS.between(firstWeekStart, date) / 7L + 1L).toInt()
        .takeIf { it in 1..totalWeeks.coerceAtLeast(1) }
}

/** Resolves a calendar week index after the teaching term for explicit exam/todo dates. */
fun computePostTermWeekForDateOrNull(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
    date: LocalDate,
): Int? {
    if (!autoCurrentWeek || termStartDate.isNullOrBlank()) return null
    val startDate = parseScheduleDate(termStartDate) ?: return null
    val endDate = computeScheduleTermEndDate(
        autoCurrentWeek = true,
        termStartDate = termStartDate,
        totalWeeks = totalWeeks,
        weekStartsOnSunday = weekStartsOnSunday,
    ) ?: return null
    if (!date.isAfter(endDate)) return null
    val firstWeekStart = scheduleCalendarWeekStart(weekStartsOnSunday, startDate)
    return (ChronoUnit.DAYS.between(firstWeekStart, date) / 7L + 1L).toInt()
        .takeIf { it > totalWeeks.coerceAtLeast(1) }
}

fun computeScheduleWeekStartDate(
    autoCurrentWeek: Boolean,
    termStartDate: String?,
    currentWeek: Int,
    totalWeeks: Int,
    weekStartsOnSunday: Boolean,
    displayWeek: Int,
    today: LocalDate,
): LocalDate {
    val safeWeek = displayWeek.coerceAtLeast(1)
    val termStart = if (autoCurrentWeek) parseScheduleDate(termStartDate) else null
    if (termStart != null) {
        val termWeekStart = scheduleCalendarWeekStart(weekStartsOnSunday, termStart)
        return termWeekStart.plusWeeks((safeWeek - 1).toLong())
    }
    val effectiveWeek = computeEffectiveCurrentWeek(
        autoCurrentWeek,
        termStartDate,
        currentWeek,
        totalWeeks,
        weekStartsOnSunday,
        today,
    )
    return scheduleCalendarWeekStart(weekStartsOnSunday, today)
        .plusWeeks((safeWeek - effectiveWeek).toLong())
}

/**
 * Resolves the period index represented by [now] on the schedule timeline. A normal break remains
 * attached to the period that just started, up to the next period's start.
 */
fun computeCurrentTimelinePeriodIndex(
    periods: List<CoursePeriodTime>,
    now: LocalTime,
): Int? {
    val timeline = periods.sortedBy(CoursePeriodTime::start)
    val index = timeline.indexOfLast { !now.isBefore(it.start) }
    if (index < 0) return null
    val current = timeline[index]
    val nextStart = timeline.getOrNull(index + 1)?.start
    return if (now.isBefore(current.end) || (nextStart != null && now.isBefore(nextStart))) {
        current.index
    } else {
        null
    }
}

/**
 * Maps an exact-time course interval onto anchor period indices; if the interval sits completely
 * inside a break, the nearest period start is used as a stable fallback.
 */
fun computeAnchorPeriodsForTimeRange(
    start: LocalTime,
    end: LocalTime,
    periods: List<CoursePeriodTime>,
): List<Int> {
    val sorted = periods.sortedBy(CoursePeriodTime::index)
    val overlaps = sorted.filter { it.start < end && it.end > start }.map(CoursePeriodTime::index)
    if (overlaps.isNotEmpty()) return overlaps
    val startMinute = start.hour * 60 + start.minute
    return sorted.minByOrNull { period ->
        abs(period.start.hour * 60 + period.start.minute - startMinute)
    }?.let { listOf(it.index) }.orEmpty()
}

data class WeekExactTimePlacement(
    val topRows: Float,
    val heightRows: Float
)

fun computeExactTimeWeekPlacement(
    courseStart: LocalTime,
    courseEnd: LocalTime,
    periods: List<CoursePeriodTime>,
): WeekExactTimePlacement? {
    val sorted = periods.sortedBy(CoursePeriodTime::index)
    if (sorted.isEmpty()) return null

    fun position(time: LocalTime): Float {
        if (!time.isAfter(sorted.first().start)) return 0f
        sorted.forEachIndexed { index, row ->
            if (!time.isAfter(row.end)) {
                val rowMinutes = Duration.between(row.start, row.end).toMinutes().coerceAtLeast(1L)
                val elapsed = Duration.between(row.start, time).toMinutes()
                return index + (elapsed.toFloat() / rowMinutes.toFloat()).coerceIn(0f, 1f)
            }
            val nextStart = sorted.getOrNull(index + 1)?.start
            if (nextStart == null || time.isBefore(nextStart)) {
                // Breaks have no dedicated grid height. Collapse them onto the boundary between
                // two period rows while keeping every in-period minute continuously mappable.
                return (index + 1).toFloat()
            }
        }
        return sorted.size.toFloat()
    }

    val top = position(courseStart).coerceIn(0f, sorted.size.toFloat())
    val bottom = position(courseEnd).coerceIn(top, sorted.size.toFloat())
    return WeekExactTimePlacement(
        topRows = top,
        heightRows = (bottom - top).coerceAtLeast(0f),
    )
}
