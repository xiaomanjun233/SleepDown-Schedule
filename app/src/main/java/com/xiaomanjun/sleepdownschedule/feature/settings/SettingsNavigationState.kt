package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.map

internal const val SettingsDetailPageExtra = "settings_page"

enum class SettingsSection { Schedule, Notifications }
enum class SettingsPage { Root, General, LiquidGlass, GlowMaterials, Widgets, AiImport, DayAgent, Schedule, PeriodSchemes, SpecialCourses, AutoRefreshSchedule, Notifications, ScheduleManager, BackupRestore, WebDav, BackupPreview, About, Changelog, Donate, PrivacyPolicy, SoftwareUpdate, AutoUpdate, ScheduleAdjustments, Feedback }

internal fun SettingsPage.title(): String = when (this) {
    SettingsPage.Root -> "设置"
    SettingsPage.General -> "通用设置"
    SettingsPage.LiquidGlass -> "液态玻璃调节"
    SettingsPage.GlowMaterials -> "质感视效"
    SettingsPage.Widgets -> "小组件设置"
    SettingsPage.AiImport -> "AI 设置"
    SettingsPage.DayAgent -> "AI 助理"
    SettingsPage.Schedule -> "课表设置"
    SettingsPage.PeriodSchemes -> "作息管理"
    SettingsPage.SpecialCourses -> "特殊课程"
    SettingsPage.ScheduleAdjustments -> "调休课表"
    SettingsPage.AutoRefreshSchedule -> "自动刷新课表"
    SettingsPage.Notifications -> "通知设置"
    SettingsPage.ScheduleManager -> "多课表管理"
    SettingsPage.BackupRestore -> "备份与恢复"
    SettingsPage.WebDav -> "WebDAV 备份"
    SettingsPage.BackupPreview -> "恢复预览"
    SettingsPage.About -> "关于应用"
    SettingsPage.Changelog -> "更新日志"
    SettingsPage.SoftwareUpdate -> "软件更新"
    SettingsPage.AutoUpdate -> "自动更新设置"
    SettingsPage.Feedback -> "问题反馈"
    SettingsPage.Donate -> "捐赠支持"
	SettingsPage.PrivacyPolicy -> "隐私政策"
}

internal fun SettingsPage.usesPersistentCenteredSettingsTitle(): Boolean = when (this) {
    SettingsPage.LiquidGlass,
    SettingsPage.GlowMaterials,
    SettingsPage.Widgets,
    SettingsPage.PeriodSchemes,
    SettingsPage.SpecialCourses,
    SettingsPage.AutoRefreshSchedule,
    SettingsPage.About,
	SettingsPage.Changelog,
    SettingsPage.SoftwareUpdate,
    SettingsPage.Feedback,
    SettingsPage.AutoUpdate,
	SettingsPage.PrivacyPolicy -> true
    else -> false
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
