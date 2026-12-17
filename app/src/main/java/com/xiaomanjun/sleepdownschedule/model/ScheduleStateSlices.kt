package com.xiaomanjun.sleepdownschedule.model

import androidx.compose.runtime.Immutable

/**
 * Minimal theme slice for window chrome and root Material theme so root hosts observe only
 * dark-mode and wallpaper-accent inputs instead of all 65 fields of [ScheduleConfigEntity].
 */
@Immutable
data class AppThemeSlice(
    val followSystemDarkMode: Boolean = true,
    val darkMode: Boolean = false,
    val wallpaperUri: String? = null,
)

fun ScheduleConfigEntity.toThemeSlice(): AppThemeSlice = AppThemeSlice(
    followSystemDarkMode = followSystemDarkMode,
    darkMode = darkMode,
    wallpaperUri = wallpaperUri,
)

fun AppThemeSlice.toSettingsVisualConfig(scheduleId: Int = 1): ScheduleConfigEntity =
    defaultConfig(scheduleId).copy(
        followSystemDarkMode = followSystemDarkMode,
        darkMode = darkMode,
        wallpaperUri = null,
        defaultWallpaperStyle = DefaultWallpaperStyle.NONE,
    )

/**
 * Focused slice for General settings so unrelated course, period, notification, or wallpaper
 * updates never recompose the General settings page.
 */
@Immutable
data class GeneralSettingsSlice(
    val scheduleId: Int = 1,
    val darkMode: Boolean = false,
    val followSystemDarkMode: Boolean = true,
    val defaultHomeMode: HomeStartMode = HomeStartMode.WEEK,
    val hideFromRecents: Boolean = false,
) {
    fun toThemeSlice(): AppThemeSlice = AppThemeSlice(
        followSystemDarkMode = followSystemDarkMode,
        darkMode = darkMode,
        wallpaperUri = null,
    )

    fun toVisualConfig(): ScheduleConfigEntity = defaultConfig(scheduleId).copy(
        darkMode = darkMode,
        followSystemDarkMode = followSystemDarkMode,
        defaultHomeMode = defaultHomeMode,
        hideFromRecents = hideFromRecents,
        wallpaperUri = null,
        defaultWallpaperStyle = DefaultWallpaperStyle.NONE,
    )
}

fun ScheduleConfigEntity.toGeneralSettingsSlice(): GeneralSettingsSlice = GeneralSettingsSlice(
    scheduleId = id,
    darkMode = darkMode,
    followSystemDarkMode = followSystemDarkMode,
    defaultHomeMode = defaultHomeMode,
    hideFromRecents = hideFromRecents,
)

fun ScheduleConfigEntity.applying(slice: GeneralSettingsSlice): ScheduleConfigEntity = copy(
    darkMode = slice.darkMode,
    followSystemDarkMode = slice.followSystemDarkMode,
    defaultHomeMode = slice.defaultHomeMode,
    hideFromRecents = slice.hideFromRecents,
)

/**
 * Focused slice for Liquid Glass visual effects settings.
 */
@Immutable
data class VisualEffectsSettingsSlice(
    val scheduleId: Int = 1,
    val darkMode: Boolean = false,
    val followSystemDarkMode: Boolean = true,
    val homeChromeBlurScale: Float = DefaultHomeChromeBlurScale,
) {
    fun toThemeSlice(): AppThemeSlice = AppThemeSlice(
        followSystemDarkMode = followSystemDarkMode,
        darkMode = darkMode,
        wallpaperUri = null,
    )

    fun toPreviewConfig(blurScale: Float = homeChromeBlurScale): ScheduleConfigEntity =
        defaultConfig(scheduleId).copy(
            darkMode = darkMode,
            followSystemDarkMode = followSystemDarkMode,
            wallpaperUri = null,
            defaultWallpaperStyle = DefaultWallpaperStyle.NONE,
            dockAlignment = DockAlignment.CENTER,
            homeChromeBlurScale = blurScale,
        )
}

fun ScheduleConfigEntity.toVisualEffectsSlice(): VisualEffectsSettingsSlice =
    VisualEffectsSettingsSlice(
        scheduleId = id,
        darkMode = darkMode,
        followSystemDarkMode = followSystemDarkMode,
        homeChromeBlurScale = homeChromeBlurScale,
    )

/**
 * Focused slice for Auto-Update preferences.
 */
@Immutable
data class AutoUpdateSettingsSlice(
    val darkMode: Boolean = false,
    val followSystemDarkMode: Boolean = true,
    val autoCheckUpdates: Boolean = true,
) {
    fun toVisualConfig(): ScheduleConfigEntity = defaultConfig().copy(
        darkMode = darkMode,
        followSystemDarkMode = followSystemDarkMode,
        autoCheckUpdates = autoCheckUpdates,
        wallpaperUri = null,
        defaultWallpaperStyle = DefaultWallpaperStyle.NONE,
    )
}

fun ScheduleConfigEntity.toAutoUpdateSlice(): AutoUpdateSettingsSlice = AutoUpdateSettingsSlice(
    darkMode = darkMode,
    followSystemDarkMode = followSystemDarkMode,
    autoCheckUpdates = autoCheckUpdates,
)
