package com.xiaomanjun.sleepdownschedule.data.repository
import com.xiaomanjun.sleepdownschedule.domain.schedule.inferPeriodCounts
import com.xiaomanjun.sleepdownschedule.domain.schedule.totalPeriodCount
import com.xiaomanjun.sleepdownschedule.domain.schedule.withDerivedScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

internal fun normalizeConfigForSchedule(config: ScheduleConfigEntity, scheduleId: Int): ScheduleConfigEntity {
    val safeTotalWeeks = config.totalWeeks.coerceIn(1, 60)
    return config.copy(
        id = scheduleId,
        totalWeeks = safeTotalWeeks,
        currentWeek = config.currentWeek.coerceIn(1, safeTotalWeeks),
        // Keep the legacy field readable in Room/backups, but all live schedules use dates.
        // Missing opening dates retain their stored week until the user supplies the date.
        autoCurrentWeek = true,
        scheduleAdjustmentsJson = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments(
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(config.scheduleAdjustmentsJson)
        ),
        weekCardHeightDp = config.weekCardHeightDp?.coerceIn(28f, 120f),
        weekCardHeightScale = config.weekCardHeightScale
            .takeIf(Float::isFinite)
            ?.coerceIn(0.72f, 1.45f)
            ?: 1f,
        weekCardCornerProgress = config.weekCardCornerProgress
            .takeIf(Float::isFinite)
            ?.coerceIn(0f, 1f)
            ?: 0.5f
    ).withDerivedScheduleTermState()
}

internal fun configWithCountsFromPeriods(config: ScheduleConfigEntity, periods: List<PeriodEntity>): ScheduleConfigEntity {
    if (config.totalPeriodCount() == periods.size && periods.isNotEmpty()) return config
    val inferred = inferPeriodCounts(periods)
    return config.copy(
        morningPeriodCount = inferred.morning,
        noonPeriodCount = inferred.noon,
        afternoonPeriodCount = inferred.afternoon,
        eveningPeriodCount = inferred.evening
    )
}

internal fun normalizePeriodsForSchedule(periods: List<PeriodEntity>, scheduleId: Int): List<PeriodEntity> {
    return periods
        .filter { it.periodIndex > 0 }
        .distinctBy { it.periodIndex }
        .sortedBy { it.periodIndex }
        .map { it.copy(scheduleId = scheduleId) }
}

internal fun ScheduleConfigEntity.withGlobalSettingsFrom(global: ScheduleConfigEntity): ScheduleConfigEntity {
    return copy(
        followSystemDarkMode = global.followSystemDarkMode,
        darkMode = global.darkMode,
        dockAlignment = global.dockAlignment,
        defaultWallpaperStyle = global.defaultWallpaperStyle,
        defaultHomeMode = global.defaultHomeMode,
        liveUpdateActionsEnabled = global.liveUpdateActionsEnabled,
        homeChromeBlurScale = global.homeChromeBlurScale,
        hideFromRecents = global.hideFromRecents,
        autoCheckUpdates = global.autoCheckUpdates,
        notificationLeadMinutes = global.notificationLeadMinutes,
        notificationsEnabled = global.notificationsEnabled,
        notificationMode = global.notificationMode,
        liveUpdateChipTextMode = global.liveUpdateChipTextMode
    )
}
