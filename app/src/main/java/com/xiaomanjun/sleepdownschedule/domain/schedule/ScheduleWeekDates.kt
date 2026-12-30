package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import java.time.LocalDate
import java.time.LocalTime

/** Stored weekdays remain ISO 1..7; this only maps them into a schedule's week. */
fun scheduleWeekdayOffset(config: ScheduleConfigEntity, weekday: Int): Long =
    scheduleWeekdayOffset(config.weekStartsOnSunday, weekday)

fun scheduleCalendarWeekStart(config: ScheduleConfigEntity, date: LocalDate): LocalDate =
    scheduleCalendarWeekStart(config.weekStartsOnSunday, date)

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
    today: LocalDate = LocalDate.now(),
): ScheduleTermState = computeScheduleTermState(
    autoCurrentWeek = config.autoCurrentWeek,
    termStartDate = config.termStartDate,
    totalWeeks = config.totalWeeks,
    weekStartsOnSunday = config.weekStartsOnSunday,
    today = today,
)

internal fun ScheduleConfigEntity.withDerivedScheduleTermState(
    today: LocalDate = LocalDate.now(),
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
    today: LocalDate = LocalDate.now(),
): Int {
    val safeTotal = totalWeeks.coerceIn(1, 60)
    val safeManual = manualCurrentWeek.coerceIn(1, safeTotal)
    if (!autoCurrentWeek || parseScheduleDate(termStartDate) == null) return safeManual
    val automaticConfig = baseConfig.copy(
        totalWeeks = safeTotal,
        currentWeek = safeManual,
        termStartDate = termStartDate?.trim()?.ifBlank { null },
        autoCurrentWeek = true,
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
    today: LocalDate = LocalDate.now(),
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

fun scheduleWeekStartDate(
    config: ScheduleConfigEntity,
    displayWeek: Int,
    today: LocalDate = LocalDate.now(),
): LocalDate = computeScheduleWeekStartDate(
    autoCurrentWeek = config.autoCurrentWeek,
    termStartDate = config.termStartDate,
    currentWeek = config.currentWeek,
    totalWeeks = config.totalWeeks,
    weekStartsOnSunday = config.weekStartsOnSunday,
    displayWeek = displayWeek,
    today = today,
)
