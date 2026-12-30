package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.model.DockAlignment
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconMode
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconStyle
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewMode
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewStyle
import kotlinx.coroutines.flow.map

@Composable
fun SettingsAppIconStyleRow(
    selected: AppIconStyle,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (AppIconStyle) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = AppIconStyle.entries
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    SleepDownLiquidDropdownPreference(
        items = options.map { strings.getString(it.labelRes) },
        selectedIndex = selectedIndex,
        title = strings.getString(R.string.settings_icon_style),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        maxHeight = 260.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelected) }
    )
}

@Composable
fun SettingsAppIconModeRow(
    selected: AppIconMode,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (AppIconMode) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = AppIconMode.entries
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    SleepDownLiquidDropdownPreference(
        items = options.map { strings.getString(it.labelRes) },
        selectedIndex = selectedIndex,
        title = strings.getString(R.string.settings_icon_theme),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        maxHeight = 260.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelected) }
    )
}

@Composable
fun SettingsHomeStartModeRow(
    selected: HomeStartMode,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (HomeStartMode) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = listOf(HomeStartMode.DAY, HomeStartMode.WEEK)
    val normalizedSelected = if (selected == HomeStartMode.TWO_DAY) HomeStartMode.DAY else selected
    SleepDownLiquidDropdownPreference(
        items = listOf(strings.getString(R.string.settings_day), strings.getString(R.string.settings_week)),
        selectedIndex = options.indexOf(normalizedSelected).coerceAtLeast(0),
        title = strings.getString(R.string.settings_default_home),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        maxHeight = 240.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelected) }
    )
}

@Composable
internal fun SettingsDayViewModeRow(
    selected: DayViewMode,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (DayViewMode) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = DayViewMode.entries
    SleepDownLiquidDropdownPreference(
        items = listOf(strings.getString(R.string.settings_default), strings.getString(R.string.settings_two_day)),
        selectedIndex = options.indexOf(selected).coerceAtLeast(0),
        title = strings.getString(R.string.settings_day_style),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        maxHeight = 220.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelected) }
    )
}

@Composable
internal fun SettingsWeekViewStyleRow(
    selected: WeekViewStyle,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (WeekViewStyle) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = WeekViewStyle.entries
    SleepDownLiquidDropdownPreference(
        items = listOf(strings.getString(R.string.settings_normal), strings.getString(R.string.settings_boundless)),
        selectedIndex = options.indexOf(selected).coerceAtLeast(0),
        title = strings.getString(R.string.settings_week_style),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        maxHeight = 220.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelected) }
    )
}
