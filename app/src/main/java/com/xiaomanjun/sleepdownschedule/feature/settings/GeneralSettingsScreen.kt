package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.HomeStartMode
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewPreferences
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewPreferences
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference

@Composable
fun GeneralSettingsScreen(
    slice: GeneralSettingsSlice,
    backdrop: Backdrop?,
    onUpdateSlice: (GeneralSettingsSlice) -> Unit,
    onOpenLiquidGlass: () -> Unit = {},
    onOpenGlowMaterials: () -> Unit = {},
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {},
    onCommitAndExit: ((GeneralSettingsSlice, (Boolean) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val topPadding = detailContentTopPadding()
    val effects = LocalVisualEffects.current
    val visualPreferences = remember(context) { VisualEffectsPreferences.get(context) }
    var draft by remember(slice.scheduleId) { mutableStateOf(slice) }
    var hasLocalEdits by remember(slice.scheduleId) { mutableStateOf(false) }
    var dayViewMode by remember(context, slice.scheduleId) {
        mutableStateOf(
            DayViewPreferences.mode(
                context = context,
                legacyTwoDay = slice.defaultHomeMode == HomeStartMode.TWO_DAY
            )
        )
    }
    var weekViewStyle by remember(context, slice.scheduleId) {
        mutableStateOf(WeekViewPreferences.style(context))
    }
    var appIconMode by remember(context) {
        mutableStateOf(AppIconManager.currentMode(context))
    }
    var appIconStyle by remember(context) {
        mutableStateOf(AppIconManager.currentStyle(context))
    }
    LaunchedEffect(slice) {
        if (hasLocalEdits) {
            if (draft == slice) hasLocalEdits = false
        } else {
            draft = slice
        }
    }
    val visualConfig = settingsVisualConfig(draft.toVisualConfig())
    fun applyChange(next: GeneralSettingsSlice) {
        draft = next
        hasLocalEdits = true
        onUpdateSlice(next)
    }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest > 0) {
            if (onCommitAndExit != null) {
                onCommitAndExit(draft, onExitCommitFinished)
            } else {
                if (hasLocalEdits) onUpdateSlice(draft)
                onExitCommitFinished(true)
            }
        }
    }
    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding()
    ) {
        item(key = "general-appearance") {
            GlassPreferenceSection("外观") {
                SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                    val effectiveDarkMode = appUsesDarkTheme(draft.toThemeSlice())
                    SettingsThemeModeOptions(
                        darkMode = effectiveDarkMode,
                        defaultHomeMode = draft.defaultHomeMode,
                        onSelected = { applyChange(draft.copy(darkMode = it, followSystemDarkMode = false)) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "跟随系统",
                        subtitle = "",
                        checked = draft.followSystemDarkMode,
                        backdrop = backdrop,
                        onCheckedChange = {
                            applyChange(draft.copy(followSystemDarkMode = it, darkMode = effectiveDarkMode))
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "个性化取色",
                        subtitle = "从壁纸提取控件颜色，关闭后使用默认蓝色",
                        checked = LocalPersonalizedAccentEnabled.current,
                        backdrop = backdrop,
                        onCheckedChange = visualPreferences::setPersonalizedAccentEnabled
                    )
                    SettingsDivider()
                    SleepDownLiquidDropdownPreference(
                        title = "视觉风格",
                        summary = if (effects.usesGlowMaterials) "凝光质感与轮廓光效" else "液态玻璃折射与模糊效果",
                        items = listOf(VisualEffectMode.LiquidGlass.label, VisualEffectMode.Glow.label),
                        selectedIndex = if (effects.selectedMode == VisualEffectMode.Glow) 1 else 0,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelectedIndexChange = { index ->
                            val mode = if (index == 1) VisualEffectMode.Glow else VisualEffectMode.LiquidGlass
                            effects.selectMode(mode)
                        }
                    )
                    if (!effects.usesGlowMaterials) {
                    SettingsDivider()
                    SleepDownLiquidDropdownPreference(
                        title = "视效档位",
                        summary = when (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.level) {
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.QUALITY -> "完整呈现玻璃模糊与光影效果"
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.PERFORMANCE -> "保留基础模糊效果，兼顾流畅度与功耗"
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.SUPER_PERFORMANCE -> "关闭动态模糊与光影，优先保证流畅"
                        },
                        items = listOf("质感优先", "均衡", "流畅优先"),
                        selectedIndex = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.level.ordinal,
                        backdrop = backdrop, config = visualConfig,
                        onSelectedIndexChange = {
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.setLevel(
                                context, com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.entries[it]
                            )
                        }
                    )
                    }
                    if (!effects.usesGlowMaterials &&
                        !com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.isSuperPerformance) {
                        SettingsDivider()
                        SettingsNavigationRow(
                            title = "液态玻璃调节",
                            subtitle = "调整通透度与模糊度",
                            onClick = onOpenLiquidGlass
                        )
                    } else if (effects.usesGlowMaterials) {
                        SettingsDivider()
                        SettingsNavigationRow(
                            title = "质感视效",
                            subtitle = "视觉模糊与流光轮廓",
                            onClick = onOpenGlowMaterials
                        )
                    }
                    SettingsDivider()
                    SettingsAppIconStyleRow(
                        selected = appIconStyle,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelected = { style ->
                            appIconStyle = style
                            AppIconManager.setStyle(context, style)
                        }
                    )
                    SettingsDivider()
                    SettingsAppIconModeRow(
                        selected = appIconMode,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelected = { mode ->
                            appIconMode = mode
                            AppIconManager.setMode(context, mode)
                        }
                    )
                }
            }
        }
        item(key = "general-navigation-layout") {
            GlassPreferenceSection("导航与布局") {
                SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                    SettingsHomeStartModeRow(
                        selected = draft.defaultHomeMode,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelected = { applyChange(draft.copy(defaultHomeMode = it)) }
                    )
                    SettingsDivider()
                    SettingsDayViewModeRow(
                        selected = dayViewMode,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelected = { mode ->
                            dayViewMode = mode
                            DayViewPreferences.setMode(context, mode)
                            if (draft.defaultHomeMode == HomeStartMode.TWO_DAY) {
                                applyChange(draft.copy(defaultHomeMode = HomeStartMode.DAY))
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsWeekViewStyleRow(
                        selected = weekViewStyle,
                        backdrop = backdrop,
                        config = visualConfig,
                        onSelected = { style ->
                            weekViewStyle = style
                            WeekViewPreferences.setStyle(context, style)
                        }
                    )
                }
            }
        }
        item(key = "general-system-behavior") {
            GlassPreferenceSection("系统行为") {
                SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = "隐藏后台卡片",
                        subtitle = "切换至后台时，不在最近任务中显示卡片",
                        checked = draft.hideFromRecents,
                        backdrop = backdrop,
                        onCheckedChange = { applyChange(draft.copy(hideFromRecents = it)) }
                    )
                }
            }
        }
    }
}
