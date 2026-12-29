package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import com.xiaomanjun.sleepdownschedule.core.locale.rememberLanguageSelection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository
import com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import kotlinx.coroutines.launch
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewPreferences
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewPreferences
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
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
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val topPadding = detailContentTopPadding()
    val effects = LocalVisualEffects.current
    val visualPreferences = remember(context) { VisualEffectsPreferences.get(context) }
    val fallbackFestiveScope = rememberCoroutineScope()
    val festiveScope = remember(context, fallbackFestiveScope) {
        (context.applicationContext as? ApplicationScopeOwner)?.applicationScope ?: fallbackFestiveScope
    }
    val festiveSettings by remember(context) { FestiveThemePreferences.get(context).settings }
        .collectAsStateWithLifecycle()
    val festiveStatus by FestiveThemeRepository.shared.status.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        FestiveThemeRepository.shared.restoreCachedIfAllowed(context)
    }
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
        item(key = "general-language") {
            val language = rememberLanguageSelection()
            SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                SleepDownLiquidDropdownPreference(
                    title = strings.getString(R.string.language_title),
                    summary = strings.getString(R.string.language_hint),
                    items = language.labels,
                    selectedIndex = language.selected.ordinal,
                    backdrop = backdrop,
                    config = visualConfig,
                    onSelectedIndexChange = language::select
                )
            }
        }
        item(key = "general-appearance") {
            GlassPreferenceSection(strings.getString(R.string.settings_appearance)) {
                SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                    val effectiveDarkMode = appUsesDarkTheme(draft.toThemeSlice())
                    SettingsThemeModeOptions(
                        darkMode = effectiveDarkMode,
                        defaultHomeMode = draft.defaultHomeMode,
                        onSelected = { applyChange(draft.copy(darkMode = it, followSystemDarkMode = false)) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = strings.getString(R.string.settings_system),
                        subtitle = "",
                        checked = draft.followSystemDarkMode,
                        backdrop = backdrop,
                        onCheckedChange = {
                            applyChange(draft.copy(followSystemDarkMode = it, darkMode = effectiveDarkMode))
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = strings.getString(R.string.settings_accent),
                        subtitle = strings.getString(R.string.settings_accent_hint),
                        checked = LocalPersonalizedAccentEnabled.current,
                        backdrop = backdrop,
                        onCheckedChange = visualPreferences::setPersonalizedAccentEnabled
                    )
                    SettingsDivider()
                    SleepDownLiquidDropdownPreference(
                        title = strings.getString(R.string.settings_visual),
                        summary = if (effects.usesGlowMaterials) strings.getString(R.string.settings_glow_hint) else strings.getString(R.string.settings_glass_hint),
                        items = listOf(strings.getString(VisualEffectMode.LiquidGlass.labelRes), strings.getString(VisualEffectMode.Glow.labelRes)),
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
                        title = strings.getString(R.string.settings_quality),
                        summary = when (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.level) {
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.QUALITY -> strings.getString(R.string.settings_full)
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.PERFORMANCE -> strings.getString(R.string.settings_balanced)
                            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.SUPER_PERFORMANCE -> strings.getString(R.string.settings_fast)
                        },
                        items = listOf(strings.getString(R.string.settings_high), strings.getString(R.string.settings_medium), strings.getString(R.string.settings_low)),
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
                            title = strings.getString(R.string.settings_liquid_glass),
                            subtitle = strings.getString(R.string.settings_blur),
                            onClick = onOpenLiquidGlass
                        )
                    } else if (effects.usesGlowMaterials) {
                        SettingsDivider()
                        SettingsNavigationRow(
                            title = strings.getString(R.string.settings_glow_materials),
                            subtitle = strings.getString(R.string.settings_glow_detail),
                            onClick = onOpenGlowMaterials
                        )
                    }
                    SettingsDivider()
                    val isChineseLocale = strings.configuration.locales[0]?.language == "zh"
                    val festiveSubtitle = when {
                        !festiveSettings.enabled -> strings.getString(R.string.settings_festive_theme_hint)
                        festiveStatus.syncing -> strings.getString(R.string.settings_festive_theme_syncing)
                        festiveStatus.activeHolidayNameZh != null -> strings.getString(
                            R.string.settings_festive_theme_active,
                            if (isChineseLocale) festiveStatus.activeHolidayNameZh
                            else festiveStatus.activeHolidayNameEn ?: festiveStatus.activeHolidayNameZh
                        )
                        festiveStatus.nextHolidayNameZh != null -> strings.getString(
                            R.string.settings_festive_theme_next,
                            if (isChineseLocale) festiveStatus.nextHolidayNameZh
                            else festiveStatus.nextHolidayNameEn ?: festiveStatus.nextHolidayNameZh
                        )
                        else -> strings.getString(R.string.settings_festive_theme_hint)
                    }
                    SettingsToggleRow(
                        title = strings.getString(R.string.settings_festive_theme),
                        subtitle = festiveSubtitle,
                        checked = festiveSettings.enabled,
                        backdrop = backdrop,
                        onCheckedChange = { enabled ->
                            festiveScope.launch {
                                FestiveThemeRepository.shared.setEnabled(context, enabled)
                            }
                        }
                    )
                    if (festiveSettings.enabled) {
                        SettingsDivider()
                        SettingsToggleRow(
                            title = strings.getString(R.string.settings_festive_particles),
                            subtitle = strings.getString(R.string.settings_festive_particles_hint),
                            checked = festiveSettings.particlesEnabled,
                            backdrop = backdrop,
                            onCheckedChange = { enabled ->
                                FestiveThemeRepository.shared.setParticlesEnabled(context, enabled)
                            }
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
            GlassPreferenceSection(strings.getString(R.string.settings_navigation)) {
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
            GlassPreferenceSection(strings.getString(R.string.settings_system_behavior)) {
                SettingsGroup(backdrop = backdrop, config = visualConfig, modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = strings.getString(R.string.settings_recents),
                        subtitle = strings.getString(R.string.settings_recents_hint),
                        checked = draft.hideFromRecents,
                        backdrop = backdrop,
                        onCheckedChange = { applyChange(draft.copy(hideFromRecents = it)) }
                    )
                }
            }
        }
    }
}
