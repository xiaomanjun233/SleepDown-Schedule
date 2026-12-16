package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

private fun chipTextModeLabel(mode: LiveUpdateChipTextMode): String = when (mode) {
    LiveUpdateChipTextMode.LOCATION -> "地点"
    LiveUpdateChipTextMode.COUNTDOWN -> "倒计时"
    LiveUpdateChipTextMode.SHORT, LiveUpdateChipTextMode.NORMAL -> "课程名称"
}

private fun notificationModeSummary(mode: ExperimentalNotificationMode): String = when (mode) {
    ExperimentalNotificationMode.STANDARD -> "常规系统通知，课前按时弹窗提醒"
    ExperimentalNotificationMode.LIVE_UPDATE -> "系统实时活动通知，锁屏与状态栏持续展示课程进度"
    ExperimentalNotificationMode.FLUID_CLOUD -> "通过系统流体云胶囊显示课前提醒"
    ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE -> "流体云负责课前提醒，实时活动负责课中与课间状态"
    ExperimentalNotificationMode.YOYO_LIVE_UPDATE -> "YOYO 建议负责课前提醒，实时活动负责课中与课间状态"
    ExperimentalNotificationMode.SUPER_ISLAND -> "通过小米超级岛焦点通知实时展示课程进度"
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
            title = "课程提醒",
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
                title = "开启上课提醒通知",
                summary = when {
                    !config.notificationsEnabled -> "已关闭，可随时在「设置 → 课程提醒」开启"
                    hasNotificationPermission -> "已开启，按时推送课前提醒与实况状态"
                    else -> "已开启，请授予系统通知权限以便按时提醒"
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
                            text = "授予系统通知权限",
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
                title = "提前提醒时间",
                summary = "课前多久发出提醒",
                value = "${config.notificationLeadMinutes.coerceIn(0, 180)} 分钟",
                enabled = config.notificationsEnabled,
                onClick = { showLeadMinutesDialog = true },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = "通知样式",
                summary = notificationModeSummary(selectedNotificationMode),
                value = selectedNotificationMode.label,
                enabled = config.notificationsEnabled,
                onClick = { showNotificationModeDialog = true },
            )
        }

        // Group 2: Live Activity / Super Island granular switches
        CouiGroup(
            title = if (superIslandEnabled) "课程超级岛" else "实时活动",
            footer = when {
                !config.notificationsEnabled -> "请先开启「开启上课提醒通知」"
                !allowsLiveUpdate -> "将「通知样式」设为「实时活动」等实况样式后，以下细分项将生效"
                else -> null
            },
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = if (superIslandEnabled) "提醒按钮" else "实时活动按钮",
                summary = "在通知中显示「取消提醒」和「开启勿扰」",
                checked = config.liveUpdateActionsEnabled,
                enabled = liveControlsEnabled,
                onCheckedChange = { enabled ->
                    onUpdateNotificationConfig(config.copy(liveUpdateActionsEnabled = enabled))
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = if (superIslandEnabled) "上课中超级岛" else "上课中实时活动",
                summary = "上课时显示当前课程与距下课倒计时",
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
                title = "课间提醒",
                summary = "课间显示距下节课开始的倒计时",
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
                    title = "胶囊显示内容",
                    summary = "状态栏实况胶囊优先展示的课程信息",
                    value = chipTextModeLabel(normalizedChipMode),
                    enabled = liveControlsEnabled,
                    onClick = { showChipTextModeDialog = true },
                )
            }
        }

        // Group 3: Tomorrow Course Bedtime Reminder
        CouiGroup(
            title = "明日课程",
            footer = "通知权限可在后面的「权限授权」步骤集中开启，或在「设置 → 课程提醒」随时调整",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = "明日课程睡前提醒",
                summary = "明天有课时，在指定时间发送次日课程提醒",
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
                title = "睡前提醒时间",
                summary = "次日课程通知的每日推送时刻",
                value = formatLocalTime(livePreferences.tomorrowReminderTime),
                enabled = liveControlsEnabled && livePreferences.tomorrowReminderEnabled,
                onClick = { showTomorrowTimeDialog = true },
            )
        }
    }

    // Notification Style SingleChoiceDialog
    CouiSingleChoiceDialog(
        visible = showNotificationModeDialog,
        title = "通知样式",
        items = availableNotificationModes.map { mode ->
            CouiSingleChoiceItem(
                value = mode,
                text = if (mode.badgeText != null) "${mode.label}（${mode.badgeText}）" else mode.label,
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
                    text = "取消",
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
        title = "胶囊显示内容",
        items = OnboardingChipTextModes.map { mode ->
            CouiSingleChoiceItem(value = mode, text = chipTextModeLabel(mode))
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
                    text = "取消",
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
        title = "提前提醒时间",
        onDismissRequest = { showLeadMinutesDialog = false },
        dismissAction = CouiDialogAction(
            text = "取消",
            style = CouiDialogActionStyle.Secondary,
            onClick = { showLeadMinutesDialog = false },
        ),
        confirmAction = CouiDialogAction(
            text = "确定",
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
                modifier = Modifier.width(120.dp),
                value = pickerLeadMinutes,
                onValueChange = { pickerLeadMinutes = it },
                valueRange = 0..180,
                label = "分钟",
                dark = false,
                wrap = false,
                repeatIntervalMillis = 100,
                formatter = { "${it}分钟" },
            )
        }
    }

    // Tomorrow Reminder Time WheelPicker Dialog
    CouiDialog(
        visible = showTomorrowTimeDialog,
        title = "睡前提醒时间",
        onDismissRequest = { showTomorrowTimeDialog = false },
        dismissAction = CouiDialogAction(
            text = "取消",
            style = CouiDialogActionStyle.Secondary,
            onClick = { showTomorrowTimeDialog = false },
        ),
        confirmAction = CouiDialogAction(
            text = "确定",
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
                label = "小时",
                dark = false,
                formatter = { "%02d".format(it) },
            )
            WheelPicker(
                modifier = Modifier.width(CouiPickerDefaults.columnWidth),
                value = pickerMinute,
                onValueChange = { pickerMinute = it },
                valueRange = 0..59,
                label = "分钟",
                dark = false,
                repeatIntervalMillis = 100,
                formatter = { "%02d".format(it) },
            )
        }
    }
}
