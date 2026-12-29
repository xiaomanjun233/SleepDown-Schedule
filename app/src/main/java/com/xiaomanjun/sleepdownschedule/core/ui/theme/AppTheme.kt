package com.xiaomanjun.sleepdownschedule.core.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice

fun systemUsesDarkTheme(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

@Composable
fun appUsesDarkTheme(theme: AppThemeSlice): Boolean {
    val systemDark = isSystemInDarkTheme()
    return if (theme.followSystemDarkMode) systemDark else theme.darkMode
}

@Composable
fun appUsesDarkTheme(config: ScheduleConfigEntity): Boolean =
    appUsesDarkTheme(config.toThemeSlice())
