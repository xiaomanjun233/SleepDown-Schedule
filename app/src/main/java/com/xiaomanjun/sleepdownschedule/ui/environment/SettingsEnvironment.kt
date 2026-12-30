package com.xiaomanjun.sleepdownschedule.ui.environment

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

/** Settings hosts provide these values to shared controls and secondary pages. */
internal val LocalCouiSettingsEnabled = staticCompositionLocalOf { false }
internal val LocalCouiSettingsListLayout = staticCompositionLocalOf { false }
internal val LocalCouiSettingsContentPadding = staticCompositionLocalOf<PaddingValues?> { null }
// A page can temporarily move its chrome away while an in-place editor owns navigation.
internal val LocalSettingsEditorProgress = compositionLocalOf<MutableFloatState?> { null }

@Composable
fun settingsVisualConfig(config: ScheduleConfigEntity): ScheduleConfigEntity {
    return config.copy(
        wallpaperUri = null,
        wallpaperBrightness = 1f,
        homeTextLight = appUsesDarkTheme(config),
        defaultWallpaperStyle = DefaultWallpaperStyle.NONE
    )
}
