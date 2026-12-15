package com.xiaomanjun.sleepdownschedule.app.ui

import android.content.Context
import android.content.Intent
import com.xiaomanjun.sleepdownschedule.SettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.ScheduleCustomizeIdExtra
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity

sealed interface Screen {
    data object Home : Screen
    data object Config : Screen
}

internal fun Context.openHomeSettingsDetail(page: SettingsPage, scheduleId: Int) {
    val intent = Intent(this, SettingsDetailActivity::class.java)
        .putExtra(SettingsDetailPageExtra, page.name)
    if (page == SettingsPage.Schedule) intent.putExtra(ScheduleCustomizeIdExtra, scheduleId)
    openRegisteredActivity(
        if (page == SettingsPage.Feedback) TransitionRouteId.SettingsToFeedback
        else TransitionRouteId.HomeToSettingsDetail,
        intent
    )
}

internal fun agentSettingsPage(value: String?): SettingsPage? = when (value) {
    "GENERAL" -> SettingsPage.General
    "LIQUID_GLASS" -> SettingsPage.LiquidGlass
    "GLOW_MATERIALS" -> SettingsPage.GlowMaterials
    "WIDGETS" -> SettingsPage.Widgets
    "AI_IMPORT" -> SettingsPage.AiImport
    "DAY_AGENT" -> SettingsPage.DayAgent
    "SCHEDULE" -> SettingsPage.Schedule
    "AUTO_REFRESH_SCHEDULE" -> SettingsPage.AutoRefreshSchedule
    "NOTIFICATIONS" -> SettingsPage.Notifications
    "SCHEDULE_MANAGER" -> SettingsPage.ScheduleManager
    "BACKUP_RESTORE" -> SettingsPage.BackupRestore
    // Keep the published protocol names while opening the corresponding full-screen page.
    "ABOUT" -> SettingsPage.About
    "CHANGELOG" -> SettingsPage.Changelog
    "DOWNLOAD" -> SettingsPage.SoftwareUpdate
    "DONATE" -> SettingsPage.Donate
    "PRIVACY_POLICY" -> SettingsPage.PrivacyPolicy
    else -> null
}

internal const val BackupPreviewUriExtra = "backup_preview_uri"
internal const val EduAdapterExtra = "edu_adapter"
