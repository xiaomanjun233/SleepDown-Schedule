package com.xiaomanjun.sleepdownschedule.model

import androidx.compose.runtime.Immutable

/** Minimal theme slice for window chrome and root Material theme without observing 60+ unrelated config fields. */
@Immutable
data class AppThemeSlice(
    val followSystemDarkMode: Boolean = true,
    val darkMode: Boolean = false,
    val wallpaperUri: String? = null,
)

/** Fields owned by the General settings page. */
@Immutable
data class GeneralSettingsSlice(
    val followSystemDarkMode: Boolean = true,
    val darkMode: Boolean = false,
    val dockAlignment: DockAlignment = DockAlignment.CENTER,
    val defaultWallpaperStyle: DefaultWallpaperStyle = DefaultWallpaperStyle.NONE,
    val defaultHomeMode: HomeStartMode = HomeStartMode.WEEK,
    val hideFromRecents: Boolean = false,
    val autoCheckUpdates: Boolean = true,
)

/** Fields owned by the Notification settings page. */
@Immutable
data class NotificationSettingsSlice(
    val notificationsEnabled: Boolean = true,
    val notificationMode: NotificationMode = NotificationMode.STANDARD,
    val notificationLeadMinutes: Int = 10,
    val liveUpdateChipTextMode: LiveUpdateChipTextMode = LiveUpdateChipTextMode.LOCATION,
    val liveUpdateActionsEnabled: Boolean = true,
)

/** Calendar and semester timing slice for date/week calculations and header display. */
@Immutable
data class ScheduleTermSlice(
    val scheduleId: Int = 1,
    val totalWeeks: Int = 20,
    val currentWeek: Int = 1,
    val termStartDate: String? = null,
    val autoCurrentWeek: Boolean = true,
    val termState: ScheduleTermState = ScheduleTermState.MANUAL,
    val weekStartsOnSunday: Boolean = false,
)

/** Home chrome layout and readability slice. */
@Immutable
data class HomeChromeSlice(
    val homeTextLight: Boolean = false,
    val homeChromeBlurScale: Float = DefaultHomeChromeBlurScale,
    val dockAlignment: DockAlignment = DockAlignment.CENTER,
    val defaultHomeMode: HomeStartMode = HomeStartMode.WEEK,
    val hideEmptyWeekends: Boolean = false,
    val showNonCurrentWeekCourses: Boolean = false,
)

fun ScheduleConfigEntity.toThemeSlice(): AppThemeSlice = AppThemeSlice(
    followSystemDarkMode = followSystemDarkMode,
    darkMode = darkMode,
    wallpaperUri = wallpaperUri,
)

fun ScheduleConfigEntity.toGeneralSettingsSlice(): GeneralSettingsSlice = GeneralSettingsSlice(
    followSystemDarkMode = followSystemDarkMode,
    darkMode = darkMode,
    dockAlignment = dockAlignment,
    defaultWallpaperStyle = defaultWallpaperStyle,
    defaultHomeMode = defaultHomeMode,
    hideFromRecents = hideFromRecents,
    autoCheckUpdates = autoCheckUpdates,
)

fun ScheduleConfigEntity.applying(slice: GeneralSettingsSlice): ScheduleConfigEntity = copy(
    followSystemDarkMode = slice.followSystemDarkMode,
    darkMode = slice.darkMode,
    dockAlignment = slice.dockAlignment,
    defaultWallpaperStyle = slice.defaultWallpaperStyle,
    defaultHomeMode = slice.defaultHomeMode,
    hideFromRecents = slice.hideFromRecents,
    autoCheckUpdates = slice.autoCheckUpdates,
)

fun ScheduleConfigEntity.toNotificationSettingsSlice(): NotificationSettingsSlice = NotificationSettingsSlice(
    notificationsEnabled = notificationsEnabled,
    notificationMode = notificationMode,
    notificationLeadMinutes = notificationLeadMinutes,
    liveUpdateChipTextMode = liveUpdateChipTextMode,
    liveUpdateActionsEnabled = liveUpdateActionsEnabled,
)

fun ScheduleConfigEntity.applying(slice: NotificationSettingsSlice): ScheduleConfigEntity = copy(
    notificationsEnabled = slice.notificationsEnabled,
    notificationMode = slice.notificationMode,
    notificationLeadMinutes = slice.notificationLeadMinutes,
    liveUpdateChipTextMode = slice.liveUpdateChipTextMode,
    liveUpdateActionsEnabled = slice.liveUpdateActionsEnabled,
)

fun ScheduleConfigEntity.toTermSlice(): ScheduleTermSlice = ScheduleTermSlice(
    scheduleId = id,
    totalWeeks = totalWeeks,
    currentWeek = currentWeek,
    termStartDate = termStartDate,
    autoCurrentWeek = autoCurrentWeek,
    termState = termState,
    weekStartsOnSunday = weekStartsOnSunday,
)

fun ScheduleConfigEntity.toHomeChromeSlice(): HomeChromeSlice = HomeChromeSlice(
    homeTextLight = homeTextLight,
    homeChromeBlurScale = homeChromeBlurScale,
    dockAlignment = dockAlignment,
    defaultHomeMode = defaultHomeMode,
    hideEmptyWeekends = hideEmptyWeekends,
    showNonCurrentWeekCourses = showNonCurrentWeekCourses,
)
