package com.xiaomanjun.sleepdownschedule.feature.settings

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRestorePreviewScreen
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRestoreSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.backup.webdav.WebDavSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.feedback.FeedbackScreen
import com.xiaomanjun.sleepdownschedule.feature.schedule.manager.ScheduleManagerScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.about.AutoUpdateSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.about.ChangelogSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.about.ColorOsAboutSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.about.SoftwareUpdateSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetCustomizationScreen
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.AutoUpdateSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.VisualEffectsSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

/**
 * On-demand slice accessors so standalone Activity hosts only subscribe to the narrow slice
 * needed by General / LiquidGlass / GlowMaterials / AutoUpdate without collecting full AppState.
 */
@Stable
internal class SettingsPageSlices(
    val generalSlice: @Composable () -> GeneralSettingsSlice,
    val onUpdateGeneralSlice: (GeneralSettingsSlice) -> Unit,
    val visualEffectsSlice: @Composable () -> VisualEffectsSettingsSlice,
    val onUpdateBlurScale: (Float) -> Unit,
    val themeSlice: @Composable () -> AppThemeSlice,
    val autoUpdateSlice: @Composable () -> AutoUpdateSettingsSlice,
    val onUpdateAutoCheck: (Boolean) -> Unit
)

@Stable
internal data class SettingsPageExitBridge(
    val exitCommitRequest: Int = 0,
    val onExitCommitFinished: (Boolean) -> Unit = {},
    val onExitInterceptionChange: (Boolean) -> Unit = {}
)

@Stable
internal class SettingsSchedulePageHost(
    val scheduleEditState: AppState,
    val scheduleEditReady: Boolean = true,
    val retainedScheduleDraft: ScheduleSettingsDraft? = null,
    val periodSchemeReturnRequest: Int = 0,
    val onSaveSchedule: (ScheduleConfigEntity, List<PeriodEntity>) -> Unit,
    val onOpenAdjustments: ((ScheduleConfigEntity) -> Unit)? = null,
    val specialCourseEditor: (@Composable () -> Unit)? = null,
    val renderScheduleAdjustments: @Composable () -> Unit = {}
)

@Stable
internal data class SettingsScheduleManagerActions(
    val onCreateSchedule: (String) -> Unit = {},
    val onActivateSchedule: (Int, (() -> Unit)?) -> Unit = { _, _ -> },
    val onRenameSchedule: (Int, String) -> Unit = { _, _ -> },
    val onDeleteSchedule: (Int) -> Unit = {}
)

@Stable
internal data class SettingsPageDispatchActions(
    val onOpenPage: (SettingsPage) -> Unit,
    val onOpenRootPage: (SettingsPage) -> Unit = onOpenPage,
    val onUpdateNotifications: (ScheduleConfigEntity) -> Unit,
    val onPreviewLiveUpdate: (ScheduleConfigEntity) -> Unit,
    val onWidgetEditorVisibilityChange: (Boolean) -> Unit = {},
    val backupPreviewUri: Uri? = null,
    val onOpenBackupPreview: (Uri) -> Unit = {},
    val showUpdateNotes: Boolean = false,
    val onOpenUpdateNotes: () -> Unit = {},
    val autoRefreshWarehouseRequest: Int = 0,
    val renderFeedbackInHost: Boolean = true,
    val onFeedbackBack: (() -> Unit)? = null
)

/**
 * Single source of truth for dispatching every [SettingsPage] across both the tablet split-pane
 * host (`SettingsScreen`) and standalone Activity host (`SettingsDetailActivityHost`), while
 * keeping explicit host-owned hooks for Schedule/SpecialCourses/Adjustments/Feedback and slice
 * subscriptions.
 */
@Composable
internal fun SharedSettingsPageContent(
    page: SettingsPage,
    state: AppState,
    pageState: AppState = state,
    backdrop: Backdrop?,
    slices: SettingsPageSlices,
    exitBridge: SettingsPageExitBridge,
    scheduleHost: SettingsSchedulePageHost,
    scheduleManagerActions: SettingsScheduleManagerActions,
    actions: SettingsPageDispatchActions
) {
    when (page) {
        SettingsPage.Root -> SettingsRootScreen(pageState, backdrop, onPageChange = actions.onOpenRootPage)
        SettingsPage.General -> GeneralSettingsScreen(
            slice = slices.generalSlice(),
            backdrop = backdrop,
            onUpdateSlice = slices.onUpdateGeneralSlice,
            onOpenLiquidGlass = { actions.onOpenPage(SettingsPage.LiquidGlass) },
            onOpenGlowMaterials = { actions.onOpenPage(SettingsPage.GlowMaterials) },
            exitCommitRequest = exitBridge.exitCommitRequest,
            onExitCommitFinished = exitBridge.onExitCommitFinished
        )
        SettingsPage.LiquidGlass -> VisualEffectsSettingsScreen(
            slice = slices.visualEffectsSlice(),
            backdrop = backdrop,
            onUpdateBlurScale = slices.onUpdateBlurScale
        )
        SettingsPage.GlowMaterials -> GlowMaterialsSettingsScreen(
            theme = slices.themeSlice(),
            backdrop = backdrop
        )
        SettingsPage.Widgets -> WidgetCustomizationScreen(
            state = state,
            backdrop = backdrop,
            onEditorVisibilityChange = actions.onWidgetEditorVisibilityChange
        )
        SettingsPage.AiImport -> AiImportSettingsScreen(
            state = state,
            backdrop = backdrop,
            exitCommitRequest = exitBridge.exitCommitRequest,
            onExitCommitFinished = exitBridge.onExitCommitFinished
        )
        SettingsPage.DayAgent -> DayAgentSettingsScreen(state, backdrop)
        SettingsPage.Schedule -> if (!scheduleHost.scheduleEditReady) {
            SettingsPageLoadingPlaceholder()
        } else {
            key(scheduleHost.periodSchemeReturnRequest) {
                ScheduleConfigScreen(
                    state = scheduleHost.scheduleEditState,
                    backdrop = backdrop,
                    section = SettingsSection.Schedule,
                    onSave = scheduleHost.onSaveSchedule,
                    onPreviewLiveUpdate = actions.onPreviewLiveUpdate,
                    exitCommitRequest = exitBridge.exitCommitRequest,
                    onExitCommitFinished = exitBridge.onExitCommitFinished,
                    onExitInterceptionChange = exitBridge.onExitInterceptionChange,
                    retainedDraft = scheduleHost.retainedScheduleDraft,
                    onOpenSchedulePage = if (scheduleHost.retainedScheduleDraft != null) actions.onOpenPage else null,
                    onOpenAdjustments = scheduleHost.onOpenAdjustments
                )
            }
        }
        SettingsPage.ScheduleAdjustments -> scheduleHost.renderScheduleAdjustments()
        SettingsPage.PeriodSchemes -> if (!scheduleHost.scheduleEditReady) {
            SettingsPageLoadingPlaceholder()
        } else {
            PeriodSchemeManagementScreen(
                state = scheduleHost.scheduleEditState,
                backdrop = backdrop,
                exitCommitRequest = exitBridge.exitCommitRequest,
                onExitCommitFinished = exitBridge.onExitCommitFinished,
                onExitInterceptionChange = exitBridge.onExitInterceptionChange
            )
        }
        SettingsPage.SpecialCourses -> if (scheduleHost.scheduleEditReady) {
            val editor = scheduleHost.specialCourseEditor
            if (editor != null) {
                editor()
            } else {
                TimeSlotCourseManagementScreen(
                    state = scheduleHost.scheduleEditState,
                    exitCommitRequest = exitBridge.exitCommitRequest,
                    onExitCommitFinished = exitBridge.onExitCommitFinished,
                    onExitInterceptionChange = exitBridge.onExitInterceptionChange
                )
            }
        }
        SettingsPage.AutoRefreshSchedule -> AutoRefreshScheduleSettingsScreen(
            state = state,
            backdrop = backdrop,
            warehouseRefreshRequest = actions.autoRefreshWarehouseRequest
        )
        SettingsPage.Notifications -> ScheduleConfigScreen(
            state = state,
            backdrop = backdrop,
            section = SettingsSection.Notifications,
            onSave = { config, _ -> actions.onUpdateNotifications(config) },
            onPreviewLiveUpdate = actions.onPreviewLiveUpdate,
            exitCommitRequest = exitBridge.exitCommitRequest,
            onExitCommitFinished = exitBridge.onExitCommitFinished
        )
        SettingsPage.ScheduleManager -> ScheduleManagerScreen(
            state = state,
            backdrop = backdrop,
            onCreateSchedule = scheduleManagerActions.onCreateSchedule,
            onActivateSchedule = scheduleManagerActions.onActivateSchedule,
            onRenameSchedule = scheduleManagerActions.onRenameSchedule,
            onDeleteSchedule = scheduleManagerActions.onDeleteSchedule
        )
        SettingsPage.BackupRestore -> BackupRestoreSettingsScreen(
            state = pageState,
            backdrop = backdrop,
            onOpenPreview = actions.onOpenBackupPreview,
            onOpenWebDav = { actions.onOpenPage(SettingsPage.WebDav) }
        )
        SettingsPage.WebDav -> WebDavSettingsScreen(
            state = pageState,
            backdrop = backdrop,
            onOpenPreview = actions.onOpenBackupPreview
        )
        SettingsPage.BackupPreview -> if (actions.backupPreviewUri != null) {
            BackupRestorePreviewScreen(pageState, backdrop, actions.backupPreviewUri)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "没有找到要预览的备份文件，请返回后重新选择。",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsPage.About -> ColorOsAboutSettingsScreen(
            state = pageState,
            backdrop = backdrop,
            onDonate = { actions.onOpenPage(SettingsPage.Donate) },
            onPrivacyPolicy = { actions.onOpenPage(SettingsPage.PrivacyPolicy) },
            onSoftwareUpdate = { actions.onOpenPage(SettingsPage.SoftwareUpdate) }
        )
        SettingsPage.Changelog -> ChangelogSettingsScreen(pageState, backdrop)
        SettingsPage.Feedback -> if (actions.renderFeedbackInHost) {
            FeedbackScreen(pageState.config, onBack = actions.onFeedbackBack)
        }
        SettingsPage.SoftwareUpdate -> SoftwareUpdateSettingsScreen(
            state = pageState,
            backdrop = backdrop,
            showingVersionNotes = actions.showUpdateNotes,
            onOpenVersionNotes = actions.onOpenUpdateNotes
        )
        SettingsPage.AutoUpdate -> AutoUpdateSettingsScreen(
            slice = slices.autoUpdateSlice(),
            backdrop = backdrop,
            onUpdateAutoCheck = slices.onUpdateAutoCheck
        )
        SettingsPage.Donate -> DonateSettingsScreen(pageState, backdrop)
        SettingsPage.PrivacyPolicy -> PrivacyPolicySettingsScreen(pageState, backdrop)
    }
}

@Composable
private fun SettingsPageLoadingPlaceholder() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
