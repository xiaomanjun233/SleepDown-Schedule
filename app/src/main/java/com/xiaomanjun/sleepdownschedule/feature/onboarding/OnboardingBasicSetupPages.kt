package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconStyle
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationMode
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationModes
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdatePreferences
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.LocalTime

/**
 * Step 4: Standard COUI settings layout for basic appearance & layout preferences:
 * - Launcher icon style (`看板娘` vs `简约`)
 * - Default home view (`日视图` vs `周视图`, aligned with `SettingsThemeModeUi`)
 */
@Composable
internal fun OnboardingPreferencesSetupPage(
    title: String,
    reducedMotion: Boolean,
    config: ScheduleConfigEntity,
    onUpdateGeneralConfig: (ScheduleConfigEntity) -> Unit,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var iconStyle by remember(context) { mutableStateOf(AppIconManager.currentStyle(context)) }
    val normalizedHomeMode = if (config.defaultHomeMode == HomeStartMode.WEEK) {
        HomeStartMode.WEEK
    } else {
        HomeStartMode.DAY
    }
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.PreferencesSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        // Group 1: Launcher Icon Style
        CouiGroup(
            title = "应用图标",
            footer = "选择桌面图标外观，返回桌面后自动生效",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconStyleChoiceOption(
                    label = AppIconStyle.KANBAN.label,
                    iconRes = R.mipmap.ic_launcher_kanban_light,
                    selected = iconStyle == AppIconStyle.KANBAN,
                    onClick = {
                        iconStyle = AppIconStyle.KANBAN
                        AppIconManager.setStyle(context, AppIconStyle.KANBAN)
                    },
                    modifier = Modifier.weight(1f),
                )
                IconStyleChoiceOption(
                    label = AppIconStyle.MINIMAL.label,
                    iconRes = R.mipmap.ic_launcher_light,
                    selected = iconStyle == AppIconStyle.MINIMAL,
                    onClick = {
                        iconStyle = AppIconStyle.MINIMAL
                        AppIconManager.setStyle(context, AppIconStyle.MINIMAL)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Group 2: Default Home View
        CouiGroup(
            title = "首页默认视图",
            footer = "进入应用后默认展示的课表视图，随时可在「设置 → 通用设置」切换",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeViewChoiceOption(
                    label = "日视图",
                    isWeek = false,
                    selected = normalizedHomeMode == HomeStartMode.DAY,
                    onClick = { onUpdateGeneralConfig(config.copy(defaultHomeMode = HomeStartMode.DAY)) },
                    modifier = Modifier.weight(1f),
                )
                HomeViewChoiceOption(
                    label = "周视图",
                    isWeek = true,
                    selected = normalizedHomeMode == HomeStartMode.WEEK,
                    onClick = { onUpdateGeneralConfig(config.copy(defaultHomeMode = HomeStartMode.WEEK)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun IconStyleChoiceOption(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiTheme.colorSchemeFor(false)
    val labelColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "icon-label-$label",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = "图标风格 $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier
                .size(58.dp)
                .clip(CouiShape(15.dp, 2f)),
        )
        Spacer(Modifier.height(16.dp))
        BasicText(
            text = label,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = labelColor,
            ),
        )
        Spacer(Modifier.height(10.dp))
        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}

@Composable
private fun HomeViewChoiceOption(
    label: String,
    isWeek: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiTheme.colorSchemeFor(false)
    val labelColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "view-label-$label",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = "默认视图 $label" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Matches SettingsThemeModeUi exact 70.dp / 180:392 native vector phone preview
        Image(
            painter = painterResource(
                if (isWeek) R.drawable.theme_preview_week_light else R.drawable.theme_preview_day_light,
            ),
            contentDescription = null,
            modifier = Modifier
                .widthIn(max = 70.dp)
                .fillMaxWidth()
                .aspectRatio(180f / 392f),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(Modifier.height(20.dp))
        BasicText(
            text = label,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = labelColor,
            ),
        )
        Spacer(Modifier.height(10.dp))
        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}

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

/**
 * Step 6: Dedicated AI Assistant switch and usage-habit preferences
 * (Today AI card, Week pull-down assistant, and long-term memory).
 */
@Composable
internal fun OnboardingAiSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    preparing: Boolean = false,
) {
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()

    var aiEnabled by remember(context, preparing) {
        val configured = !preparing && AiImportSettingsStore.load(context).profile.id != AiProviderPresets.none.id
        val freeAiEnabled = !AiImportSettingsStore.isManagedFreeDeclined(context)
        mutableStateOf(configured || freeAiEnabled)
    }
    var todayCardEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isEnabled(context)) }
    var weekPullEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isWeekAssistantEnabled(context)) }
    var memoryEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isMemoryEnabled(context)) }

    OnboardingScrollableStepPage(
        step = OnboardingStep.AiSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "AI 服务",
            footer = "默认启用每日免费 AI，随时可在「设置 → AI 设置」切换模型或填写自有 Key",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiSwitchItem(
                icon = {
                    Icon(
                        imageVector = CouiIcons.Filled.AI,
                        contentDescription = null,
                        tint = OnboardingTokens.AccentBlue,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = "开启 AI 助手",
                summary = if (aiEnabled) {
                    "已启用，支持自然语言查课、调课与智能导课"
                } else {
                    "已关闭，仅保留本地离线课表计算"
                },
                checked = aiEnabled,
                onCheckedChange = { enabled ->
                    aiEnabled = enabled
                    if (enabled) {
                        if (AiImportSettingsStore.hasUserConfiguredApiKey(context)) {
                            AiImportSettingsStore.activateAvailableSettings(context)
                        } else {
                            AiImportSettingsStore.enableManagedFreeAi(context)
                        }
                    } else {
                        AiImportSettingsStore.declineManagedFreeAi(context)
                        AiImportSettingsStore.save(context, AiImportSettings(AiProviderPresets.none, ""))
                    }
                    DayAgentPreferences.setEnabled(context, enabled && todayCardEnabled, markDecided = true)
                },
            )
        }

        CouiGroup(
            title = "AI 使用习惯",
            footer = "可根据个人习惯随时在「设置 → 今日 AI 助理」重新调整；日视图默认展示助理卡片，不再弹窗询问",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = "日视图 AI 助理卡片",
                summary = "在今日页面显示下节课倒计时与对话入口",
                checked = todayCardEnabled,
                enabled = aiEnabled,
                onCheckedChange = { enabled ->
                    todayCardEnabled = enabled
                    DayAgentPreferences.setEnabled(context, enabled, markDecided = true)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = "周视图下拉呼出助理",
                summary = "在周视图顶栏下拉快速打开全屏 AI 对话",
                checked = weekPullEnabled,
                enabled = aiEnabled && todayCardEnabled,
                onCheckedChange = { enabled ->
                    weekPullEnabled = enabled
                    DayAgentPreferences.setWeekAssistantEnabled(context, enabled)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = "记住我的偏好与习惯",
                summary = "允许助理跨对话记住你的作息与常用调整习惯",
                checked = memoryEnabled,
                enabled = aiEnabled && todayCardEnabled,
                onCheckedChange = { enabled ->
                    memoryEnabled = enabled
                    DayAgentPreferences.setMemoryEnabled(context, enabled)
                },
            )
        }
    }
}

/**
 * Step 7: Dedicated runtime & optional system permissions onboarding step
 * covering Notifications, Coarse Location (for Weather), Exact Alarms, and Auto-DND policy.
 */
@Composable
internal fun OnboardingPermissionSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()

    fun checkNotification(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun checkCoarseLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun checkExactAlarm(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun checkDndPolicy(): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    var hasNotificationPermission by remember(context) { mutableStateOf(checkNotification()) }
    var hasLocationPermission by remember(context) { mutableStateOf(checkCoarseLocation()) }
    var hasExactAlarmPermission by remember(context) { mutableStateOf(checkExactAlarm()) }
    var hasDndPermission by remember(context) { mutableStateOf(checkDndPolicy()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = checkNotification()
        hasLocationPermission = checkCoarseLocation()
        hasExactAlarmPermission = checkExactAlarm()
        hasDndPermission = checkDndPolicy()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || checkNotification()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val ok = granted || checkCoarseLocation()
        hasLocationPermission = ok
        if (ok) {
            DayAgentPreferences.setWeatherEnabled(context, true)
        }
    }

    OnboardingScrollableStepPage(
        step = OnboardingStep.PermissionSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "核心功能权限",
            footer = "所有权限均按需本地使用；可在此集中授权，也可稍后开启某项功能时再授权",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiValueRow(
                title = "通知权限",
                summary = "用于按时推送上课提醒、明日睡前提醒与实时活动",
                value = if (hasNotificationPermission) "已授权" else "去授权",
                onClick = {
                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= 33) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = "位置权限（今日天气）",
                summary = "仅读取系统大致位置查询附近天气并缓存在本机",
                value = if (hasLocationPermission) "已授权" else "去授权",
                onClick = {
                    if (!hasLocationPermission) {
                        locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                    }
                },
            )
        }

        CouiGroup(
            title = "增强体验（可选）",
            footer = "若暂不需要精确整点唤醒或上课自动勿扰，可直接点击「继续」进入下一步",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiValueRow(
                title = "精确闹钟与提醒",
                summary = "确保课前倒计时、实时活动与睡前提醒在后台准时触发",
                value = if (hasExactAlarmPermission) "已允许" else "去设置",
                onClick = {
                    if (Build.VERSION.SDK_INT >= 31) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    .setData(Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = "勿扰权限（上课自动勿扰）",
                summary = "仅用于在你授权后通过系统规则自动开启或恢复勿扰状态",
                value = if (hasDndPermission) "已授权" else "去设置",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                },
            )
        }
    }
}

/**
 * Step 8 (New Users Only): Lets users choose whether to import their first timetable now or skip
 * cleanly into Home, alongside a read-only overview of SleepDown's supported import channels.
 */
@Composable
internal fun OnboardingImportSetupPage(
    title: String,
    reducedMotion: Boolean,
    wantImport: Boolean,
    onSelectWantImport: (Boolean) -> Unit,
    hasExistingCourses: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.ImportSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "是否现在导入课表",
            footer = "随时也可以在进入首页后，点击右下角「+」按钮添加或导入课表",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            if (hasExistingCourses) {
                CouiItem(
                    title = {
                        CouiText(
                            text = "已导入第一张课表",
                            kind = CouiTextKind.ItemTitle,
                            color = OnboardingTokens.AccentBlue,
                        )
                    },
                    summary = {
                        CouiText(
                            text = "课程数据已就绪，可直接点击「完成设置」进入课表",
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    },
                    dark = false,
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                )
            } else {
                OnboardingRadioOptionItem(
                    title = "立即导入第一张课表",
                    badge = "推荐",
                    summary = "下一步将引导你通过教务登录、AI 识别或口令导入课表",
                    selected = wantImport,
                    onClick = { onSelectWantImport(true) },
                )
                CouiDivider(color = pageColors.divider)
                OnboardingRadioOptionItem(
                    title = "暂不导入，先进入课表",
                    badge = null,
                    summary = "先体验空白课表，稍后可从首页右下角「+」随时导入或手动添加",
                    selected = !wantImport,
                    onClick = { onSelectWantImport(false) },
                )
            }
        }

        CouiGroup(
            title = "支持多种导入方式",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_school_import,
                title = "教务系统一键导入",
                summary = "支持 80+ 所高校教务系统，登录后自动同步课表与作息",
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_ai_import,
                title = "AI 智能识别导入",
                summary = "支持课表截图、PDF、Excel 与文本，自动整理节次与周次",
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_share_schedule,
                title = "口令与 ICS 日历",
                summary = "兼容 SleepDown、WakeUp、星链分享口令及 ICS 文件",
            )
        }
    }
}

@Composable
private fun ImportCapabilityInfoRow(
    iconRes: Int,
    title: String,
    summary: String,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = OnboardingTokens.AccentBlue,
                modifier = Modifier.size(22.dp),
            )
        },
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = pageColors.title,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
        },
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}

@Composable
private fun OnboardingCouiValueRow(
    title: String,
    summary: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        modifier = modifier.fillMaxWidth(),
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = if (enabled) pageColors.title else pageColors.disabled,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = if (enabled) pageColors.summary else pageColors.disabled,
            )
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CouiText(
                    text = value,
                    kind = CouiTextKind.ItemValue,
                    color = if (enabled) pageColors.summary else pageColors.disabled,
                )
                Icon(
                    imageVector = CouiIcons.Next,
                    contentDescription = null,
                    tint = if (enabled) pageColors.summary.copy(alpha = 0.72f) else pageColors.disabled,
                    modifier = Modifier.size(width = 11.dp, height = 20.dp),
                )
            }
        },
        onClick = onClick,
        enabled = enabled,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}

@Composable
private fun OnboardingRadioOptionItem(
    title: String,
    badge: String?,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        modifier = Modifier.semantics {
            role = Role.RadioButton
            this.selected = selected
            contentDescription = title
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(OnboardingTokens.AccentBlue.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        BasicText(
                            text = badge,
                            style = rememberCouiTextStyle(CouiTextKind.GroupFooter).copy(
                                color = OnboardingTokens.AccentBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
        },
        trailing = {
            RadioButton(
                selected = selected,
                colors = CouiRadioButtonDefaults.colors(OnboardingTokens.AccentBlue, dark = false),
            )
        },
        onClick = onClick,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}
