package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.ImportedTimetablePlan

internal fun preserveTimingForAutoRefresh(
    currentConfig: ScheduleConfigEntity,
    currentPeriods: List<PeriodEntity>,
    fetched: ImportDraft
): ImportDraft {
    require(currentPeriods.isNotEmpty()) { "当前课表没有作息节次，请手动导入并核对作息" }
    val preview = fetched.timingPreviewState()
    val courses = fetched.courses.flatMap { value ->
        val source = captureOriginalPeriodTimes(value, fetched.periods)
        val byClock = source.weeks.filter { parityMatches(source.weekParity,it) }.groupBy { week ->
            val date = scheduleWeekStartDate(fetched.config,week).plusDays(scheduleWeekdayOffset(fetched.config,source.weekday))
            val actual = resolveCourseOccurrence(source,preview.config,preview.periods,preview.timetableCatalog,date)
            require(actual.reviewReason == null) { actual.reviewReason.orEmpty() }
            actual.segments
        }
        byClock.map { (times,weeks) ->
            val old = courseTimeSegments(source.copy(independentPeriodSchemeId=null),currentPeriods)
            if (source.independentPeriodSchemeId == null && times == old && fetched.timetablePlan.dateTimetables.isEmpty())
                source.copy(weeks=weeks,weekParity=WeekParity.ALL)
            else source.copy(weeks=weeks,weekParity=WeekParity.ALL,independentPeriodSchemeId=null,
                customStartTime=times.minOf { it.start }.toString(),customEndTime=times.maxOf { it.end }.toString(),
                customPeriodTimes=encodeCoursePeriodTimes(times).takeIf { source.periods.isNotEmpty() &&
                    !(source.customPeriodTimes.isNullOrBlank() && source.customStartTime != null) })
        }
    }
    return fetched.copy(courses=courses,
        config=currentConfig.copy(totalWeeks=fetched.config.totalWeeks,
            currentWeek=currentConfig.currentWeek.coerceIn(1,fetched.config.totalWeeks),
            termStartDate=fetched.config.termStartDate ?: currentConfig.termStartDate),
        periods=currentPeriods,timetablePlan=ImportedTimetablePlan())
}
