package com.xiaomanjun.sleepdownschedule.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice

@Composable
fun appUsesDarkTheme(theme: AppThemeSlice): Boolean {
    val systemDark = isSystemInDarkTheme()
    return if (theme.followSystemDarkMode) systemDark else theme.darkMode
}

@Composable
fun appUsesDarkTheme(config: ScheduleConfigEntity): Boolean =
    appUsesDarkTheme(config.toThemeSlice())
