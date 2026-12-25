package com.xiaomanjun.sleepdownschedule.domain.festive

import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDateSchedule
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidayIndex
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidaySummary
import java.time.LocalDate

data class LunarDate(
    val month: Int,
    val day: Int,
    val isLeapMonth: Boolean = false,
)

fun interface LunarCalendarResolver {
    fun toLunar(date: LocalDate): LunarDate?
}

/** Pure-JVM holiday window evaluator supporting solar wrap, lunar wrap, leap-month guard, and year overrides. */
object FestiveDateMatcher {
    fun resolveActiveHoliday(
        index: FestiveHolidayIndex,
        today: LocalDate,
        lunarResolver: LunarCalendarResolver,
    ): FestiveHolidaySummary? = index.holidays
        .filter { matches(it.schedule, today, lunarResolver) }
        .maxWithOrNull(compareBy<FestiveHolidaySummary> { it.priority }.thenBy { it.id })

    fun nextUpcomingHoliday(
        index: FestiveHolidayIndex,
        today: LocalDate,
        lunarResolver: LunarCalendarResolver,
        maxLookaheadDays: Int = 366,
    ): FestiveHolidaySummary? {
        if (index.holidays.isEmpty()) return null
        for (offset in 1..maxLookaheadDays) {
            val candidate = today.plusDays(offset.toLong())
            val hit = resolveActiveHoliday(index, candidate, lunarResolver)
            if (hit != null) return hit
        }
        return null
    }

    fun matches(
        schedule: FestiveDateSchedule,
        date: LocalDate,
        lunarResolver: LunarCalendarResolver,
    ): Boolean = when (schedule) {
        is FestiveDateSchedule.SolarRange -> matchesMonthDayRange(
            month = date.monthValue,
            day = date.dayOfMonth,
            startMonth = schedule.startMonth,
            startDay = schedule.startDay,
            endMonth = schedule.endMonth,
            endDay = schedule.endDay,
        )
        is FestiveDateSchedule.LunarRange -> {
            val override = schedule.overrides[date.year]
            if (override != null) {
                !date.isBefore(override.first) && !date.isAfter(override.second)
            } else {
                val lunar = lunarResolver.toLunar(date) ?: return false
                if (lunar.isLeapMonth) return false
                matchesMonthDayRange(
                    month = lunar.month,
                    day = lunar.day,
                    startMonth = schedule.startMonth,
                    startDay = schedule.startDay,
                    endMonth = schedule.endMonth,
                    endDay = schedule.endDay,
                )
            }
        }
        is FestiveDateSchedule.ExactDates -> date in schedule.dates
    }

    private fun matchesMonthDayRange(
        month: Int,
        day: Int,
        startMonth: Int,
        startDay: Int,
        endMonth: Int,
        endDay: Int,
    ): Boolean {
        val current = month * 100 + day
        val start = startMonth * 100 + startDay
        val end = endMonth * 100 + endDay
        return if (start <= end) {
            current in start..end
        } else {
            // Year-wrapping window (e.g. 12/31..01/03 or lunar 12/28..01/07)
            current >= start || current <= end
        }
    }
}
