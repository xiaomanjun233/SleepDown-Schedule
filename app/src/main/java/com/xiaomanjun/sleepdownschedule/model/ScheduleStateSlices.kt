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
