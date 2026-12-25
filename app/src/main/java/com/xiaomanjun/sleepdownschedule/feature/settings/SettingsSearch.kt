package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.res.Resources
import androidx.annotation.StringRes
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

internal data class SettingsSearchEntry(val page: SettingsPage, @StringRes val keywords: Int) {
    @get:StringRes
    val title get() = if (page == SettingsPage.Schedule) R.string.settings_current else page.titleResource()
}

private val settingsSearchEntries = listOf(
    SettingsSearchEntry(SettingsPage.General, R.string.settings_general_keywords),
    SettingsSearchEntry(SettingsPage.Widgets, R.string.settings_widgets_keywords),
    SettingsSearchEntry(SettingsPage.Schedule, R.string.settings_schedule_keywords),
    SettingsSearchEntry(SettingsPage.AutoRefreshSchedule, R.string.settings_auto_refresh_schedule_keywords),
    SettingsSearchEntry(SettingsPage.Notifications, R.string.settings_notifications_keywords),
    SettingsSearchEntry(SettingsPage.AiImport, R.string.settings_ai_import_keywords),
    SettingsSearchEntry(SettingsPage.DayAgent, R.string.settings_day_agent_keywords),
    SettingsSearchEntry(SettingsPage.BackupRestore, R.string.settings_backup_restore_keywords),
    SettingsSearchEntry(SettingsPage.Donate, R.string.settings_donate_keywords),
    SettingsSearchEntry(SettingsPage.About, R.string.settings_about_keywords),
    SettingsSearchEntry(SettingsPage.SoftwareUpdate, R.string.settings_software_update_keywords),
    SettingsSearchEntry(SettingsPage.Feedback, R.string.settings_feedback_keywords),
)

internal fun settingsSearchResults(strings: Resources, query: String): List<SettingsSearchEntry> {
    val terms = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (terms.isEmpty()) return emptyList()
    return settingsSearchEntries.filter { entry ->
        val content = strings.getString(entry.title) + " " + strings.getString(entry.keywords)
        terms.all { content.contains(it, ignoreCase = true) }
    }
}
