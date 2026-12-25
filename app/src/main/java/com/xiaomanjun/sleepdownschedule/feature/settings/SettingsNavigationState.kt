package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.map
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

enum class SettingsSection { Schedule, Notifications }

@androidx.compose.runtime.Composable
internal fun SettingsPage.title(): String = androidx.compose.ui.res.stringResource(titleResource())

@androidx.annotation.StringRes
internal fun SettingsPage.titleResource(): Int = when (this) {
    SettingsPage.Root -> R.string.settings_root
    SettingsPage.General -> R.string.settings_general
    SettingsPage.LiquidGlass -> R.string.settings_liquid_glass
    SettingsPage.GlowMaterials -> R.string.settings_glow_materials
    SettingsPage.Widgets -> R.string.settings_widgets
    SettingsPage.AiImport -> R.string.settings_ai_import
    SettingsPage.DayAgent -> R.string.settings_day_agent
    SettingsPage.Schedule -> R.string.settings_schedule
    SettingsPage.PeriodSchemes -> R.string.settings_period_schemes
    SettingsPage.SpecialCourses -> R.string.settings_special_courses
    SettingsPage.ScheduleAdjustments -> R.string.settings_schedule_adjustments
    SettingsPage.AutoRefreshSchedule -> R.string.settings_auto_refresh_schedule
    SettingsPage.Notifications -> R.string.settings_notifications
    SettingsPage.BackupRestore -> R.string.settings_backup_restore
    SettingsPage.WebDav -> R.string.settings_web_dav
    SettingsPage.BackupPreview -> R.string.settings_backup_preview
    SettingsPage.About -> R.string.settings_about
    SettingsPage.Changelog -> R.string.settings_changelog
    SettingsPage.SoftwareUpdate -> R.string.settings_software_update
    SettingsPage.AutoUpdate -> R.string.settings_auto_update
    SettingsPage.Feedback -> R.string.settings_feedback
    SettingsPage.Donate -> R.string.settings_donate
	SettingsPage.PrivacyPolicy -> R.string.settings_privacy_policy
}


internal data class TabletSettingsNavigationState(
    val rootPage: SettingsPage = SettingsPage.General,
    val detailPages: List<SettingsPage> = emptyList()
) {
    val displayedPage: SettingsPage
        get() = detailPages.lastOrNull() ?: rootPage

    fun selectRoot(page: SettingsPage): TabletSettingsNavigationState = copy(
        rootPage = page.takeUnless { it == SettingsPage.Root } ?: SettingsPage.General,
        detailPages = emptyList()
    )

    fun pushDetail(page: SettingsPage): TabletSettingsNavigationState =
        if (page == displayedPage) this else copy(detailPages = detailPages + page)

    fun popDetail(): TabletSettingsNavigationState =
        if (detailPages.isEmpty()) this else copy(detailPages = detailPages.dropLast(1))
}

internal val TabletSettingsNavigationStateSaver = listSaver<TabletSettingsNavigationState, String>(
    save = { state -> listOf(state.rootPage.name) + state.detailPages.map(SettingsPage::name) },
    restore = { names ->
        val root = names.firstOrNull()
            ?.let { runCatching { SettingsPage.valueOf(it) }.getOrNull() }
            ?.takeUnless { it == SettingsPage.Root }
            ?: SettingsPage.General
        val details = names.drop(1).mapNotNull { name ->
            runCatching { SettingsPage.valueOf(name) }.getOrNull()
        }
        TabletSettingsNavigationState(rootPage = root, detailPages = details)
    }
)
