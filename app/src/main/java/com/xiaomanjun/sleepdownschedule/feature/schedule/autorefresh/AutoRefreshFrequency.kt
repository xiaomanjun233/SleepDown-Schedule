package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

internal object AutoRefreshFrequency {
    const val DailyMinutes = 24L * 60L
    const val ThreeDayMinutes = 3L * DailyMinutes
    const val WeeklyMinutes = 7L * DailyMinutes
    const val TwoWeekMinutes = 14L * DailyMinutes
    val options = listOf("仅手动", "每次打开应用", "每 1 天", "每 3 天", "每 7 天", "每 14 天")
    private val intervals = listOf(DailyMinutes, ThreeDayMinutes, WeeklyMinutes, TwoWeekMinutes)

    // Preserve whether automation was enabled, but retire the old sub-day intervals.
    fun normalize(minutes: Long): Long = when {
        minutes in intervals -> minutes
        minutes >= WeeklyMinutes -> WeeklyMinutes
        else -> DailyMinutes
    }

    fun selectedIndex(automatic: Boolean, minutes: Long, checkOnOpen: Boolean): Int = when {
        !automatic -> 0
        checkOnOpen -> 1
        else -> intervals.indexOf(normalize(minutes)) + 2
    }

    fun applySelection(profile: AutoRefreshScheduleProfile, index: Int): AutoRefreshScheduleProfile =
        profile.copy(
            automatic = index != 0,
            checkOnOpen = index == 1,
            frequencyMinutes = intervals.getOrNull(index - 2) ?: profile.frequencyMinutes
        )
}
