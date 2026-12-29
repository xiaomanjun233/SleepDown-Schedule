package com.xiaomanjun.sleepdownschedule.feature.course.card

import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color as ComposeColor
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass

@Composable
fun homeForegroundColor(config: ScheduleConfigEntity): ComposeColor {
    if (!config.hasAnyWallpaper()) return MaterialTheme.colorScheme.onBackground
    return LocalAdaptiveGlass.current.contentColor
}
