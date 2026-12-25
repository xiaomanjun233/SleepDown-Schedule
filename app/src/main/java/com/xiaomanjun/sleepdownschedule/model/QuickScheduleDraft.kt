package com.xiaomanjun.sleepdownschedule.model

data class QuickScheduleDraft(
    val scheduleId: Int,
    val totalWeeks: Int,
    val currentWeek: Int,
    val autoCurrentWeek: Boolean,
    val hideEmptyWeekends: Boolean,
    val termStartDate: String,
    val showNonCurrentWeekCourses: Boolean = false,
    val weekStartsOnSunday: Boolean = false
)

/** Rebase only fields still equal to the saved baseline, preserving edits in the open sheet. */
internal fun rebaseQuickScheduleDraft(local: QuickScheduleDraft, before: QuickScheduleDraft, saved: QuickScheduleDraft): QuickScheduleDraft {
    require(local.scheduleId == before.scheduleId && local.scheduleId == saved.scheduleId)
    return local.copy(
        totalWeeks = if (local.totalWeeks == before.totalWeeks) saved.totalWeeks else local.totalWeeks,
        currentWeek = if (local.currentWeek == before.currentWeek) saved.currentWeek else local.currentWeek,
        autoCurrentWeek = if (local.autoCurrentWeek == before.autoCurrentWeek) saved.autoCurrentWeek else local.autoCurrentWeek,
        hideEmptyWeekends = if (local.hideEmptyWeekends == before.hideEmptyWeekends) saved.hideEmptyWeekends else local.hideEmptyWeekends,
        termStartDate = if (local.termStartDate == before.termStartDate) saved.termStartDate else local.termStartDate,
        showNonCurrentWeekCourses = if (local.showNonCurrentWeekCourses == before.showNonCurrentWeekCourses) saved.showNonCurrentWeekCourses else local.showNonCurrentWeekCourses,
        weekStartsOnSunday = if (local.weekStartsOnSunday == before.weekStartsOnSunday) saved.weekStartsOnSunday else local.weekStartsOnSunday
    )
}

/** A quick edit never owns period rows, scheme IDs or other settings. */
internal fun ScheduleConfigEntity.mergeQuickSettings(before: QuickScheduleDraft, edited: QuickScheduleDraft): ScheduleConfigEntity {
    val latest = QuickScheduleDraft(id, totalWeeks, currentWeek, autoCurrentWeek, hideEmptyWeekends,
        termStartDate.orEmpty(), showNonCurrentWeekCourses, weekStartsOnSunday)
    val merged = rebaseQuickScheduleDraft(edited, before, latest)
    val weeks = merged.totalWeeks.coerceIn(1, 60)
    return copy(
        totalWeeks = weeks,
        currentWeek = merged.currentWeek.coerceIn(1, weeks),
        autoCurrentWeek = true,
        termStartDate = merged.termStartDate.ifBlank { null },
        hideEmptyWeekends = merged.hideEmptyWeekends,
        showNonCurrentWeekCourses = merged.showNonCurrentWeekCourses,
        weekStartsOnSunday = merged.weekStartsOnSunday,
    )
}
