package com.xiaomanjun.sleepdownschedule.feature.onboarding

import com.xiaomanjun.sleepdownschedule.R
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.dialog.SingleChoiceDialog as CouiSingleChoiceDialog
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.couiPickerSelectionLines
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationMode
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationModes
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdatePreferences
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.LocalTime

private val OnboardingChipTextModes = listOf(
    LiveUpdateChipTextMode.LOCATION,
    LiveUpdateChipTextMode.COUNTDOWN,
    LiveUpdateChipTextMode.NORMAL,
)

private fun chipTextModeLabel(mode: LiveUpdateChipTextMode, strings: android.content.res.Resources): String = when (mode) {
    LiveUpdateChipTextMode.LOCATION -> strings.getString(R.string.course_location)
    LiveUpdateChipTextMode.COUNTDOWN -> strings.getString(R.string.guide_countdown)
    LiveUpdateChipTextMode.SHORT, LiveUpdateChipTextMode.NORMAL -> strings.getString(R.string.course_name)
}

private fun notificationModeSummary(mode: ExperimentalNotificationMode, strings: android.content.res.Resources): String = when (mode) {
    ExperimentalNotificationMode.STANDARD -> strings.getString(R.string.guide_standard_hint)
    ExperimentalNotificationMode.LIVE_UPDATE -> strings.getString(R.string.guide_live_hint)
    ExperimentalNotificationMode.FLUID_CLOUD -> strings.getString(R.string.guide_cloud_hint)
    ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE -> strings.getString(R.string.guide_cloud_live)
    ExperimentalNotificationMode.YOYO_LIVE_UPDATE -> strings.getString(R.string.guide_yoyo_live)
    ExperimentalNotificationMode.SUPER_ISLAND -> strings.getString(R.string.guide_island_hint)
}

private fun formatLocalTime(time: LocalTime): String = "%02d:%02d".format(time.hour, time.minute)

/**
 * Step 5: Detailed COUI settings for course notifications, live activities / vendor modes,
 * tomorrow bedtime reminder, and a simple AI assistant on/off toggle.
 */
@Composable
internal fun OnboardingServiceSetupPage(
    title: String,
    reducedMotion: Boolean,
    config: ScheduleConfigEntity,
    onUpdateNotificationConfig: (ScheduleConfigEntity) -> Unit,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()
    val windowBackdrop = rememberCouiWindowBackdrop()
    val dialogMaterial = if (windowBackdrop != null && CouiDialogDefaults.isMaterialSupported()) {
        CouiDialogDefaults.material(false)
    } else null

    var hasNotificationPermission by remember(context) {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    val availableNotificationModes = remember { ExperimentalNotificationModes.available() }
    var selectedNotificationMode by remember(context, config.notificationMode) {
        mutableStateOf(ExperimentalNotificationModes.selected(context, config.notificationMode))
    }
    val superIslandEnabled = selectedNotificationMode == ExperimentalNotificationMode.SUPER_ISLAND
    val cloudEnabled = selectedNotificationMode == ExperimentalNotificationMode.FLUID_CLOUD ||
        selectedNotificationMode == ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE ||
        selectedNotificationMode == ExperimentalNotificationMode.YOYO_LIVE_UPDATE
    val parallelLiveUpdate = selectedNotificationMode == ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE ||
        selectedNotificationMode == ExperimentalNotificationMode.YOYO_LIVE_UPDATE
    val allowsLiveUpdate = config.notificationMode == NotificationMode.LIVE_UPDATE &&
        (!cloudEnabled || parallelLiveUpdate)
    val liveControlsEnabled = config.notificationsEnabled && allowsLiveUpdate

    var livePreferences by remember(context) {
        mutableStateOf(LiveUpdatePreferences.read(context))
    }
    fun updateLivePreferences(update: () -> Unit) {
        update()
        livePreferences = LiveUpdatePreferences.read(context)
        NotificationScheduler.requestReschedule(context)
    }

    var showLeadMinutesDialog by remember { mutableStateOf(false) }
    var pickerLeadMinutes by remember(config.notificationLeadMinutes, showLeadMinutesDialog) {
        mutableIntStateOf(config.notificationLeadMinutes.coerceIn(0, 180))
    }
    var showNotificationModeDialog by remember { mutableStateOf(false) }
    var showChipTextModeDialog by remember { mutableStateOf(false) }
    var showTomorrowTimeDialog by remember { mutableStateOf(false) }
    var pickerHour by remember(livePreferences.tomorrowReminderTime, showTomorrowTimeDialog) {
        mutableIntStateOf(livePreferences.tomorrowReminderTime.hour)
    }
    var pickerMinute by remember(livePreferences.tomorrowReminderTime, showTomorrowTimeDialog) {
        mutableIntStateOf(livePreferences.tomorrowReminderTime.minute)
    }

    OnboardingScrollableStepPage(
        step = OnboardingStep.ServiceSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        // Group 1: Course Notification & Style
        CouiGroup(
            title = strings.getString(R.string.guide_reminder),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiSwitchItem(
                icon = {
                    Icon(
                        imageVector = CouiIcons.Filled.Bell,
                        contentDescription = null,
                        tint = OnboardingTokens.AccentBlue,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = strings.getString(R.string.guide_reminder_enable),
                summary = when {
                    !config.notificationsEnabled -> strings.getString(R.string.guide_reminder_off)
                    hasNotificationPermission -> strings.getString(R.string.guide_reminder_on)
                    else -> strings.getString(R.string.guide_reminder_grant)
                },
                checked = config.notificationsEnabled,
                onCheckedChange = { enabled ->
                    onUpdateNotificationConfig(config.copy(notificationsEnabled = enabled))
                    if (enabled && Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )

            if (config.notificationsEnabled && Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission) {
                CouiDivider(color = pageColors.divider)
                CouiItem(
                    title = {
                        CouiText(
                            text = strings.getString(R.string.guide_grant_notifications),
                            kind = CouiTextKind.ItemTitle,
                            color = OnboardingTokens.AccentBlue,
                        )
                    },
                    trailing = {
                        Icon(
                            imageVector = CouiIcons.Next,
                            contentDescription = null,
                            tint = OnboardingTokens.AccentBlue.copy(alpha = 0.72f),
                            modifier = Modifier.size(width = 11.dp, height = 20.dp),
                        )
                    },
                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    dark = false,
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
                )
            }

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = strings.getString(R.string.guide_lead),
                summary = strings.getString(R.string.guide_lead_hint),
                value = strings.getString(R.string.duration_minutes, config.notificationLeadMinutes.coerceIn(0, 180)),
                enabled = config.notificationsEnabled,
                onClick = { showLeadMinutesDialog = true },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = strings.getString(R.string.guide_notification_style),
                summary = notificationModeSummary(selectedNotificationMode, strings),
                value = strings.getString(selectedNotificationMode.labelRes),
                enabled = config.notificationsEnabled,
                onClick = { showNotificationModeDialog = true },
            )
        }

        // Group 2: Live Activity / Super Island granular switches
        CouiGroup(
            title = if (superIslandEnabled) strings.getString(R.string.guide_island) else strings.getString(R.string.option_live),
            footer = when {
                !config.notificationsEnabled -> strings.getString(R.string.guide_enable_first)
                !allowsLiveUpdate -> strings.getString(R.string.guide_choose_live)
                else -> null
            },
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = if (superIslandEnabled) strings.getString(R.string.guide_reminder_actions) else strings.getString(R.string.guide_live_actions),
                summary = strings.getString(R.string.guide_actions_hint),
                checked = config.liveUpdateActionsEnabled,
                enabled = liveControlsEnabled,
                onCheckedChange = { enabled ->
                    onUpdateNotificationConfig(config.copy(liveUpdateActionsEnabled = enabled))
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = if (superIslandEnabled) strings.getString(R.string.guide_during_island) else strings.getString(R.string.guide_during_live),
                summary = strings.getString(R.string.guide_during_hint),
                checked = livePreferences.duringClassEnabled,
                enabled = liveControlsEnabled,
                onCheckedChange = { enabled ->
                    updateLivePreferences {
                        LiveUpdatePreferences.setDuringClassEnabled(context, enabled)
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_break),
                summary = strings.getString(R.string.guide_break_hint),
                checked = livePreferences.breakStatusEnabled,
                enabled = liveControlsEnabled && livePreferences.duringClassEnabled,
                onCheckedChange = { enabled ->
                    updateLivePreferences {
                        LiveUpdatePreferences.setBreakStatusEnabled(context, enabled)
                    }
                },
            )

            if (!superIslandEnabled) {
                CouiDivider(color = pageColors.divider)
                val normalizedChipMode = if (config.liveUpdateChipTextMode == LiveUpdateChipTextMode.SHORT) {
                    LiveUpdateChipTextMode.NORMAL
                } else {
                    config.liveUpdateChipTextMode
                }
                OnboardingCouiValueRow(
                    title = strings.getString(R.string.guide_capsule),
                    summary = strings.getString(R.string.guide_capsule_hint),
                    value = chipTextModeLabel(normalizedChipMode, strings),
                    enabled = liveControlsEnabled,
                    onClick = { showChipTextModeDialog = true },
                )
            }
        }

        // Group 3: Tomorrow Course Bedtime Reminder
        CouiGroup(
            title = strings.getString(R.string.guide_tomorrow),
            footer = strings.getString(R.string.guide_notifications_later),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_bedtime),
                summary = strings.getString(R.string.guide_bedtime_hint),
                checked = livePreferences.tomorrowReminderEnabled,
                enabled = liveControlsEnabled,
                onCheckedChange = { enabled ->
                    updateLivePreferences {
                        LiveUpdatePreferences.setTomorrowReminderEnabled(context, enabled)
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = strings.getString(R.string.guide_bedtime_time),
                summary = strings.getString(R.string.guide_bedtime_time_hint),
                value = formatLocalTime(livePreferences.tomorrowReminderTime),
                enabled = liveControlsEnabled && livePreferences.tomorrowReminderEnabled,
                onClick = { showTomorrowTimeDialog = true },
            )
        }
    }

    // Notification Style SingleChoiceDialog
    CouiSingleChoiceDialog(
        visible = showNotificationModeDialog,
        title = strings.getString(R.string.guide_notification_style),
        items = availableNotificationModes.map { mode ->
            CouiSingleChoiceItem(
                value = mode,
                text = if (mode.experimental) "${strings.getString(mode.labelRes)} · ${strings.getString(R.string.settings_experimental)}" else strings.getString(mode.labelRes),
            )
        },
        selectedValue = selectedNotificationMode,
        onItemSelected = { choice ->
            val nextBaseMode = ExperimentalNotificationModes.activate(context, choice)
            selectedNotificationMode = choice
            if (choice == ExperimentalNotificationMode.FLUID_CLOUD) {
                NotificationScheduler.cancelCurrentLiveUpdate(context, null, null)
            }
            onUpdateNotificationConfig(config.copy(notificationMode = nextBaseMode))
            if (nextBaseMode == config.notificationMode) {
                NotificationScheduler.requestReschedule(context)
            }
            showNotificationModeDialog = false
        },
        onDismissRequest = { showNotificationModeDialog = false },
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = strings.getString(R.string.action_cancel),
                    style = CouiDialogActionStyle.Secondary,
                    onClick = { showNotificationModeDialog = false },
                ),
            ),
        ),
        backdrop = windowBackdrop,
        dark = false,
        material = dialogMaterial,
    )

    // Capsule Chip Text Mode SingleChoiceDialog
    val selectedChipMode = if (config.liveUpdateChipTextMode == LiveUpdateChipTextMode.SHORT) {
        LiveUpdateChipTextMode.NORMAL
    } else {
        config.liveUpdateChipTextMode
    }
    CouiSingleChoiceDialog(
        visible = showChipTextModeDialog,
        title = strings.getString(R.string.guide_capsule),
        items = OnboardingChipTextModes.map { mode ->
            CouiSingleChoiceItem(value = mode, text = chipTextModeLabel(mode, strings))
        },
        selectedValue = selectedChipMode,
        onItemSelected = { mode ->
            onUpdateNotificationConfig(config.copy(liveUpdateChipTextMode = mode))
            showChipTextModeDialog = false
        },
        onDismissRequest = { showChipTextModeDialog = false },
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = strings.getString(R.string.action_cancel),
                    style = CouiDialogActionStyle.Secondary,
                    onClick = { showChipTextModeDialog = false },
                ),
            ),
        ),
        backdrop = windowBackdrop,
        dark = false,
        material = dialogMaterial,
    )

    // Lead Minutes WheelPicker Dialog
    CouiDialog(
        visible = showLeadMinutesDialog,
        title = strings.getString(R.string.guide_lead),
        onDismissRequest = { showLeadMinutesDialog = false },
        dismissAction = CouiDialogAction(
            text = strings.getString(R.string.action_cancel),
            style = CouiDialogActionStyle.Secondary,
            onClick = { showLeadMinutesDialog = false },
        ),
        confirmAction = CouiDialogAction(
            text = strings.getString(R.string.action_ok),
            style = CouiDialogActionStyle.Primary,
            colors = CouiDialogDefaults.primaryActionColors(OnboardingTokens.AccentBlue),
            onClick = {
                onUpdateNotificationConfig(config.copy(notificationLeadMinutes = pickerLeadMinutes))
                showLeadMinutesDialog = false
            },
        ),
        backdrop = windowBackdrop,
        dark = false,
        material = dialogMaterial,
    ) {
        val scheme = CouiTheme.colorSchemeFor(false)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .couiPickerSelectionLines(scheme.outlineVariant, 16.dp)
                .padding(vertical = CouiPickerDefaults.padding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelPicker(
                modifier = Modifier.fillMaxWidth(),
                value = pickerLeadMinutes,
                onValueChange = { pickerLeadMinutes = it },
                valueRange = 0..180,
                label = strings.getString(R.string.guide_minute_unit),
                dark = false,
                wrap = false,
                repeatIntervalMillis = 100,
                formatter = { strings.getString(R.string.guide_minutes_short, it) },
            )
        }
    }

    // Tomorrow Reminder Time WheelPicker Dialog
    CouiDialog(
        visible = showTomorrowTimeDialog,
        title = strings.getString(R.string.guide_bedtime_time),
        onDismissRequest = { showTomorrowTimeDialog = false },
        dismissAction = CouiDialogAction(
            text = strings.getString(R.string.action_cancel),
            style = CouiDialogActionStyle.Secondary,
            onClick = { showTomorrowTimeDialog = false },
        ),
        confirmAction = CouiDialogAction(
            text = strings.getString(R.string.action_ok),
            style = CouiDialogActionStyle.Primary,
            colors = CouiDialogDefaults.primaryActionColors(OnboardingTokens.AccentBlue),
            onClick = {
                updateLivePreferences {
                    LiveUpdatePreferences.setTomorrowReminderTime(context, LocalTime.of(pickerHour, pickerMinute))
                }
                showTomorrowTimeDialog = false
            },
        ),
        backdrop = windowBackdrop,
        dark = false,
        material = dialogMaterial,
    ) {
        val scheme = CouiTheme.colorSchemeFor(false)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .couiPickerSelectionLines(scheme.outlineVariant, 16.dp)
                .padding(vertical = CouiPickerDefaults.padding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelPicker(
                modifier = Modifier.width(CouiPickerDefaults.columnWidth),
                value = pickerHour,
                onValueChange = { pickerHour = it },
                valueRange = 0..23,
                label = strings.getString(R.string.guide_hours),
                dark = false,
                formatter = { "%02d".format(it) },
            )
            WheelPicker(
                modifier = Modifier.width(CouiPickerDefaults.columnWidth),
                value = pickerMinute,
                onValueChange = { pickerMinute = it },
                valueRange = 0..59,
                label = strings.getString(R.string.guide_minute_unit),
                dark = false,
                repeatIntervalMillis = 100,
                formatter = { "%02d".format(it) },
            )
        }
    }
}
