package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeDockGlassBlur
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeDockGlassLensAmount
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeDockGlassLensHeight
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassSelectedAccentColor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassSurfaceColor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeBlur
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeGlassSurfaceAlpha
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassPill

/** Both materials and the onboarding rehearsal use this navigation order. */
internal enum class HomeDockTab(val icon: Int, val label: String, val showsImport: Boolean) {
    Day(R.drawable.ic_day_view, "今日", true),
    Week(R.drawable.ic_week_view, "课程表", true),
    Settings(R.drawable.ic_settings, "设置", false)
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
    onSelect: (Int) -> Unit
) {
    val tabs = HomeDockTab.entries
    if (backdrop == null) {
        GlassPill(backdrop = null, config = config, modifier = modifier) {
            Row(Modifier.height(54.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, tab ->
                    DockItem(selectedIndex == index, null, config, tab.icon, tab.label) { onSelect(index) }
                }
            }
        }
        return
    }
    LiquidBottomTabs(
        selectedTabIndex = { selectedIndex }, onTabSelected = onSelect,
        backdrop = backdrop, tabsCount = tabs.size, modifier = modifier,
        containerHeight = 54.dp, indicatorHeight = 46.dp,
        blurRadius = homeChromeBlur(HomeDockGlassBlur, config),
        containerAlpha = homeChromeGlassSurfaceAlpha(lightGlass),
        lensHeight = HomeDockGlassLensHeight, lensAmount = HomeDockGlassLensAmount,
        indicatorWidthOverflow = 8.dp, indicatorHeightOverflow = 4.dp,
        indicatorLensHeight = 12.dp, indicatorLensAmount = 17.dp,
        officialHighlightAlpha = 0.07f, officialShadowAlpha = 0.05f, officialInnerShadowAlpha = 0.08f,
        chromaticAberrationEnabled = true, isLightThemeOverride = lightGlass,
        lightContainerColor = HomeLightGlassSurfaceColor, lightAccentColor = HomeLightGlassSelectedAccentColor,
        useOfficialGlassParameters = true, containerSurfaceEnabled = containerSurfaceEnabled
    ) {
        tabs.forEachIndexed { index, tab ->
            LiquidBottomTab(onClick = { onSelect(index) }) {
                DockTabContent(tab.icon, tab.label, if (tab == HomeDockTab.Settings) 24.dp else 23.dp,
                    selected = selectedIndex == index)
            }
        }
    }
}
