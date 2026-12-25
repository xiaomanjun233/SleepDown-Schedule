package com.xiaomanjun.sleepdownschedule.feature.settings.experimental

import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationModes
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationMode
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsChoiceRow
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseDiagnostics
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseExperiment
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything behind these few settings hooks can be removed from a store build as one feature. */
internal class ExperimentalNotificationUiState(
    private val context: Context,
    notificationMode: NotificationMode
) {
    var selected by mutableStateOf(ExperimentalNotificationModes.selected(context, notificationMode))
        private set
    var testResult by mutableStateOf<ColorOSCourseDiagnostics?>(null)
    var testActive by mutableStateOf(
        BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES && ColorOSCourseExperiment.hasActiveTestPreview(context)
    )
        private set

    val cloudEnabled: Boolean get() = selected == ExperimentalNotificationMode.FLUID_CLOUD ||
        selected == ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE ||
        selected == ExperimentalNotificationMode.YOYO_LIVE_UPDATE
    val parallelLiveUpdate: Boolean get() =
        selected == ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE ||
            selected == ExperimentalNotificationMode.YOYO_LIVE_UPDATE
    val superIslandEnabled: Boolean get() = selected == ExperimentalNotificationMode.SUPER_ISLAND
    val hasDetails: Boolean get() = BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES && (cloudEnabled || superIslandEnabled)

    fun allowsLiveUpdateOptions(baseMode: NotificationMode): Boolean =
        baseMode == NotificationMode.LIVE_UPDATE && (!cloudEnabled || parallelLiveUpdate)

    fun select(
        choice: ExperimentalNotificationMode,
        currentBaseMode: NotificationMode,
        onBaseModeChange: (NotificationMode) -> Unit
    ) {
        if (choice == selected) return
        val baseMode = ExperimentalNotificationModes.activate(context, choice)
        selected = choice
        testActive = false
        testResult = null
        if (choice == ExperimentalNotificationMode.FLUID_CLOUD) {
            NotificationScheduler.cancelCurrentLiveUpdate(context, null, null)
        }
        onBaseModeChange(baseMode)
        // A changed base mode is written asynchronously; its writer refreshes the island after
        // persistence. When the base mode is unchanged, the vendor selection needs its own refresh.
        if (baseMode == currentBaseMode) NotificationScheduler.requestReschedule(context)
    }

    fun cancelTest() {
        ColorOSCourseExperiment.cancelTestPreview(context)
        testActive = false
        testResult = null
    }

    suspend fun runTest() {
        testResult = ColorOSCourseExperiment.testFluidCloud(context)
        testActive = ColorOSCourseExperiment.hasActiveTestPreview(context)
    }
}

@Composable
internal fun rememberExperimentalNotificationUiState(
    notificationMode: NotificationMode
): ExperimentalNotificationUiState {
    val context = LocalContext.current.applicationContext
    return remember(context, notificationMode) {
        ExperimentalNotificationUiState(context, notificationMode)
    }
}

@Composable
internal fun ExperimentalNotificationChoiceRow(
    state: ExperimentalNotificationUiState,
    notificationMode: NotificationMode,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    onNotificationModeChange: (NotificationMode) -> Unit
) {
    if (BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES && ExperimentalNotificationModes.available().size > 2) {
        ExperimentalNotificationSettingsRow(
            selected = state.selected,
            backdrop = backdrop,
            config = config,
            onSelected = { state.select(it, notificationMode, onNotificationModeChange) }
        )
    } else {
        SettingsChoiceRow(LocalContext.current.getString(R.string.exp_notification_style), notificationMode, backdrop, config, onNotificationModeChange)
    }
}

@Composable
internal fun ExperimentalNotificationDetails(
    state: ExperimentalNotificationUiState,
    appState: AppState,
    backdrop: Backdrop?
) {
    when {
        state.cloudEnabled -> ColorOSCourseSettingsSection(state = appState, backdrop = backdrop)
        state.superIslandEnabled -> XiaomiSuperIslandSettingsSection(appState.config, backdrop)
    }
}

@Composable
internal fun ExperimentalNotificationPreview(
    state: ExperimentalNotificationUiState,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    modifier: Modifier,
    notificationsEnabled: Boolean,
    leadMinutes: String,
    notificationMode: NotificationMode,
    liveUpdateChipTextMode: LiveUpdateChipTextMode,
    liveUpdateActionsEnabled: Boolean,
    onPreviewLiveUpdate: (ScheduleConfigEntity) -> Unit
) {
    val strings = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var needsIslandPrivilege by remember { mutableStateOf(false) }
    var islandTestRunning by remember { mutableStateOf(false) }
    var islandTestMessage by remember { mutableStateOf<String?>(null) }
    var lastIslandPostAt by remember { mutableStateOf(0L) }
    LaunchedEffect(islandTestMessage) {
        if (islandTestMessage != null) {
            delay(8_000L)
            islandTestMessage = null
        }
    }
    val deletingTest = state.cloudEnabled && state.testActive
    SettingsActionButton(
        label = when {
            islandTestRunning -> strings.getString(R.string.exp_preview_sending_island)
            state.superIslandEnabled && islandTestMessage != null -> islandTestMessage!!
            deletingTest -> strings.getString(R.string.exp_preview_delete_test)
            state.selected == ExperimentalNotificationMode.YOYO_LIVE_UPDATE -> strings.getString(R.string.exp_preview_test_yoyo_live)
            state.selected == ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE -> strings.getString(R.string.exp_preview_test_fluid_live)
            state.cloudEnabled -> strings.getString(R.string.exp_preview_test_fluid)
            state.superIslandEnabled -> strings.getString(R.string.exp_preview_test_island)
            else -> strings.getString(R.string.exp_preview_test_live)
        },
        backdrop = backdrop,
        glowing = true,
        destructive = deletingTest,
        badgeText = if (!deletingTest && state.selected.experimental) strings.getString(R.string.settings_experimental) else null,
        onClick = {
            if (islandTestRunning) return@SettingsActionButton
            if (state.superIslandEnabled && !XiaomiSuperIsland.hasPrivilege(context)) {
                needsIslandPrivilege = true
                return@SettingsActionButton
            }
            if (state.superIslandEnabled) {
                if (android.os.SystemClock.elapsedRealtime() - lastIslandPostAt < 8_000L) {
                    islandTestMessage = strings.getString(R.string.exp_preview_cooldown)
                    return@SettingsActionButton
                }
                islandTestRunning = true
                islandTestMessage = null
                scope.launch {
                    try {
                        val (result, focusPermission) = withContext(Dispatchers.IO) {
                            val focusPermission = XiaomiSuperIsland.focusPermission(context)
                            val result = NotificationScheduler.showLiveUpdatePreview(context, config.copy(
                                notificationsEnabled = notificationsEnabled,
                                notificationLeadMinutes = leadMinutes.toIntOrNull() ?: config.notificationLeadMinutes,
                                notificationMode = NotificationMode.LIVE_UPDATE,
                                liveUpdateChipTextMode = liveUpdateChipTextMode,
                                liveUpdateActionsEnabled = liveUpdateActionsEnabled
                            ))
                            result to focusPermission
                        }
                        islandTestMessage = strings.getString(
                            when (result) {
                                NotificationScheduler.LiveUpdatePreviewResult.POSTED -> {
                                    lastIslandPostAt = android.os.SystemClock.elapsedRealtime()
                                    when (focusPermission) {
                                        true -> R.string.exp_preview_sent_focus_on
                                        false -> R.string.exp_preview_sent_focus_off
                                        null -> R.string.exp_preview_sent_focus_unknown
                                    }
                                }
                                NotificationScheduler.LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE -> R.string.exp_preview_notif_unavailable
                                NotificationScheduler.LiveUpdatePreviewResult.VENDOR_HANDLES_PREVIEW -> R.string.exp_preview_vendor_handles
                                NotificationScheduler.LiveUpdatePreviewResult.DELIVERY_FAILED -> R.string.exp_preview_island_failed
                                NotificationScheduler.LiveUpdatePreviewResult.ISLAND_PRIVILEGE_REQUIRED -> R.string.exp_preview_island_need_priv
                                NotificationScheduler.LiveUpdatePreviewResult.ISLAND_FOCUS_REQUIRED -> R.string.exp_preview_island_need_focus
                            }
                        )
                    } catch (error: Exception) {
                        android.util.Log.e("SleepDownLiveUpdate", "island preview failed", error)
                        islandTestMessage = strings.getString(R.string.exp_preview_send_failed)
                    } finally {
                        islandTestRunning = false
                    }
                }
            } else if (state.cloudEnabled) {
                if (state.testActive) {
                    state.cancelTest()
                } else {
                    scope.launch { state.runTest() }
                    if (state.parallelLiveUpdate) {
                        onPreviewLiveUpdate(config.copy(
                            notificationsEnabled = notificationsEnabled,
                            notificationMode = NotificationMode.LIVE_UPDATE,
                            liveUpdateActionsEnabled = liveUpdateActionsEnabled
                        ))
                    }
                }
            } else {
                onPreviewLiveUpdate(config.copy(
                    notificationsEnabled = notificationsEnabled,
                    notificationLeadMinutes = leadMinutes.toIntOrNull() ?: config.notificationLeadMinutes,
                    notificationMode = notificationMode,
                    liveUpdateChipTextMode = liveUpdateChipTextMode,
                    liveUpdateActionsEnabled = liveUpdateActionsEnabled
                ))
            }
        },
        modifier = modifier
    )
    if (needsIslandPrivilege) {
        LiquidAlertDialog(
            title = strings.getString(R.string.exp_preview_need_auth_title),
            message = strings.getString(R.string.exp_preview_need_auth_message),
            actions = listOf(LiquidAlertAction(strings.getString(R.string.ui_got_it), LiquidAlertActionStyle.Primary) {
                needsIslandPrivilege = false
            }),
            config = config,
            onDismissRequest = { needsIslandPrivilege = false }
        )
    }
    state.testResult?.let { result ->
        val success = result.proxyProviderAccessible && result.proxyVersionSupported && result.exportValid
        LiquidAlertDialog(
            title = strings.getString(
                if (success) R.string.exp_preview_test_requested_title
                else R.string.exp_preview_test_not_ready_title
            ),
            message = strings.getString(
                when {
                    result.officialWakeUpConflict -> R.string.exp_preview_wakeup_conflict_msg
                    !result.proxyIsSleepDown -> R.string.exp_preview_install_component_msg
                    !result.proxyVersionSupported -> R.string.exp_preview_update_component_msg
                    !result.proxyProviderAccessible -> R.string.exp_preview_connect_component_msg
                    !result.exportValid -> R.string.exp_preview_export_failed_msg
                    else -> R.string.exp_preview_test_created_msg
                }
            ),
            actions = listOf(
                LiquidAlertAction(strings.getString(R.string.ui_done), LiquidAlertActionStyle.Primary) { state.testResult = null }
            ),
            config = config,
            onDismissRequest = { state.testResult = null }
        )
    }
}
