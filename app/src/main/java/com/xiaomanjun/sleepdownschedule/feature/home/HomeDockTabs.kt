package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidBottomTab
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidBottomTabs
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassSelectedAccentColor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeBlur
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeGlassSurfaceAlpha
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassPill

/** Both materials and the onboarding rehearsal use this navigation order. */
internal enum class HomeDockTab(val icon: Int, @androidx.annotation.StringRes val labelRes: Int, val showsImport: Boolean) {
    Day(R.drawable.ic_day_view, R.string.home_today, true),
    Week(R.drawable.ic_week_view, R.string.home_timetable, true),
    Settings(R.drawable.ic_settings, R.string.settings_root, false)
}

/** Shared 3-tab phone Dock cells and liquid glass material. */
@Composable
internal fun HomeDockTabs(
    selectedIndex: Int,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    lightGlass: Boolean,
    modifier: Modifier = Modifier,
    containerSurfaceEnabled: Boolean = true,
    topOverlay: (@Composable BoxScope.() -> Unit)? = null,
    onSelect: (Int) -> Unit
) {
    val tabs = HomeDockTab.entries
    val dockAccent = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeDockAccent.current
        ?.let { androidx.compose.ui.graphics.Color(it) }
    if (backdrop == null) {
        Box(modifier = modifier) {
            GlassPill(backdrop = null, config = config) {
                Row(Modifier.height(56.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    tabs.forEachIndexed { index, tab ->
                        DockItem(selectedIndex == index, null, config, tab.icon, stringResource(tab.labelRes)) { onSelect(index) }
                    }
                }
            }
            if (topOverlay != null) {
                Box(Modifier.matchParentSize(), content = topOverlay)
            }
        }
        return
    }
    LiquidBottomTabs(
        selectedTabIndex = { selectedIndex }, onTabSelected = onSelect,
        backdrop = backdrop, tabsCount = tabs.size, modifier = modifier,
        containerHeight = 56.dp, indicatorHeight = 48.dp,
        blurRadius = homeChromeBlur(LiquidChrome.blur, config),
        containerAlpha = homeChromeGlassSurfaceAlpha(lightGlass),
        lensHeight = LiquidChrome.lensHeight, lensAmount = LiquidChrome.lensAmount,
        indicatorLensHeight = LiquidChrome.dockIndicatorLensHeight, indicatorLensAmount = LiquidChrome.dockIndicatorLensAmount,
        officialHighlightAlpha = 0.07f, officialShadowAlpha = 0.05f, officialInnerShadowAlpha = 0f,
        indicatorInnerShadowEnabled = false,
        chromaticAberrationEnabled = false, isLightThemeOverride = lightGlass,
        lightContainerColor = LiquidChrome.lightTint,
        lightAccentColor = dockAccent ?: HomeLightGlassSelectedAccentColor,
        darkAccentColor = dockAccent ?: androidx.compose.ui.graphics.Color(0xFF0091FF),
        useOfficialGlassParameters = true, containerSurfaceEnabled = containerSurfaceEnabled,
        topOverlay = topOverlay
    ) {
        tabs.forEachIndexed { index, tab ->
            LiquidBottomTab(onClick = { onSelect(index) }) {
                DockTabContent(tab.icon, stringResource(tab.labelRes), if (tab == HomeDockTab.Settings) 24.dp else 23.dp,
                    selected = selectedIndex == index)
            }
        }
    }
}
