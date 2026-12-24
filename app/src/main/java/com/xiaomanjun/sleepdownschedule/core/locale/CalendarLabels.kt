package com.xiaomanjun.sleepdownschedule.core.locale

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.schedule.compactNumberRanges
import com.xiaomanjun.sleepdownschedule.domain.schedule.derivedScheduleTermState
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.time.LocalDate

internal fun Resources.weekdayName(day: Int): String = when (day) {
    1 -> getString(R.string.calendar_mon)
    2 -> getString(R.string.calendar_tue)
    3 -> getString(R.string.calendar_wed)
    4 -> getString(R.string.calendar_thu)
    5 -> getString(R.string.calendar_fri)
    6 -> getString(R.string.calendar_sat)
    7 -> getString(R.string.calendar_sun)
    else -> getString(R.string.calendar_weekday, day)
}

internal fun Resources.weekdayFullName(day: Int): String = when (day) {
    1 -> getString(R.string.calendar_mon_full)
    2 -> getString(R.string.calendar_tue_full)
    3 -> getString(R.string.calendar_wed_full)
    4 -> getString(R.string.calendar_thu_full)
    5 -> getString(R.string.calendar_fri_full)
    6 -> getString(R.string.calendar_sat_full)
    7 -> getString(R.string.calendar_sun_full)
    else -> getString(R.string.calendar_weekday, day)
}

internal fun Resources.daysLabel(weekdays: Collection<Int>): String =
    weekdays.filter { it in 1..7 }.distinct().sorted()
        .joinToString(getString(R.string.list_separator)) { weekdayName(it) }
        .ifEmpty { getString(R.string.course_no_selection) }

internal fun Resources.weeksLabel(
    weeks: Collection<Int>,
    emptyLabel: String = getString(R.string.course_no_selection)
): String =
    if (weeks.isEmpty()) emptyLabel
    else getString(R.string.course_week_range, compactNumberRanges(weeks, getString(R.string.list_separator)))

internal fun Resources.periodsLabel(
    periods: Collection<Int>,
    emptyLabel: String = getString(R.string.course_no_periods)
): String {
    val distinct = periods.distinct().sorted()
    if (distinct.isEmpty()) return emptyLabel
    val range = compactNumberRanges(distinct, getString(R.string.list_separator))
    return if (distinct.size == 1) getString(R.string.course_period, range)
    else getString(R.string.course_period_range, range)
}

internal fun Resources.parityLabel(parity: WeekParity): String = when (parity) {
    WeekParity.ALL -> getString(R.string.course_every)
    WeekParity.ODD -> getString(R.string.course_odd)
    WeekParity.EVEN -> getString(R.string.course_even)
}

internal fun Resources.termStatusLabel(config: ScheduleConfigEntity, date: LocalDate): String? =
    when (derivedScheduleTermState(config, date)) {
        ScheduleTermState.UPCOMING -> getString(R.string.term_status_upcoming)
        ScheduleTermState.ENDED -> getString(R.string.term_status_ended)
        ScheduleTermState.INVALID -> getString(
            if (config.termStartDate.isNullOrBlank()) R.string.term_status_missing_start
            else R.string.term_status_invalid_date
        )
        else -> null
    }

internal fun Resources.termStatusDescription(config: ScheduleConfigEntity, date: LocalDate): String =
    when (derivedScheduleTermState(config, date)) {
        ScheduleTermState.MANUAL -> getString(
            R.string.term_status_manual,
            config.currentWeek.coerceIn(1, config.totalWeeks.coerceAtLeast(1))
        )
        ScheduleTermState.UPCOMING -> getString(R.string.term_status_upcoming)
        ScheduleTermState.ACTIVE -> getString(R.string.term_status_active, effectiveCurrentWeek(config, date))
        ScheduleTermState.ENDED -> getString(R.string.term_status_ended)
        ScheduleTermState.INVALID -> getString(
            if (config.termStartDate.isNullOrBlank()) R.string.term_status_missing_start
            else R.string.term_status_invalid_date
        )
    }
