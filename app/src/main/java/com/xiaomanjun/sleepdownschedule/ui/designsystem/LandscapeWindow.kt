package com.xiaomanjun.sleepdownschedule.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
/** Configuration remains the Activity's window orientation inside a separate Dialog window. */
@Composable
internal fun isLandscapeMenuWindow(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > configuration.screenHeightDp
}
