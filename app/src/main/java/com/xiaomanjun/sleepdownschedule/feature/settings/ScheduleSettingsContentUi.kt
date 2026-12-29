package com.xiaomanjun.sleepdownschedule.feature.settings
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.DockScrollPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsFloatingActionArea
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsLiveUpdateChipTextRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsMinutePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTimePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.feature.settings.experimental.ExperimentalNotificationChoiceRow
import com.xiaomanjun.sleepdownschedule.feature.settings.experimental.ExperimentalNotificationDetails
import com.xiaomanjun.sleepdownschedule.feature.settings.experimental.ExperimentalNotificationPreview
import com.xiaomanjun.sleepdownschedule.feature.settings.experimental.rememberExperimentalNotificationUiState
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdatePreferences
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import java.time.LocalTime

@Composable
internal fun ScheduleNotificationSettingsContent(
    state: AppState,
    backdrop: Backdrop?,
    leadMinutes: String,
    onLeadMinutesChange: (String) -> Unit,
    notificationsEnabled: Boolean,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    notificationMode: NotificationMode,
    onNotificationModeChange: (NotificationMode) -> Unit,
    liveUpdateChipTextMode: LiveUpdateChipTextMode,
    onLiveUpdateChipTextModeChange: (LiveUpdateChipTextMode) -> Unit,
    liveUpdateActionsEnabled: Boolean,
    onLiveUpdateActionsEnabledChange: (Boolean) -> Unit,
    onPreviewLiveUpdate: (ScheduleConfigEntity) -> Unit,
) {
    val appContext = LocalContext.current
    val experimentalNotifications = rememberExperimentalNotificationUiState(notificationMode)
    var livePreferences by remember(appContext) {
        mutableStateOf(LiveUpdatePreferences.read(appContext))
    }
    fun updateLivePreferences(update: () -> Unit) {
        update()
        livePreferences = LiveUpdatePreferences.read(appContext)
        NotificationScheduler.requestReschedule(appContext)
    }
    val topPadding = detailContentTopPadding()
    val previewPageColor = settingsPageBackground(state.config)
    val previewBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "notification-settings-body") {
        drawRect(previewPageColor)
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        SleepDownSecondaryPageList(
            modifier = Modifier.fillMaxSize().glassBackdropProducer(previewBackdrop),
            contentTopPadding = topPadding,
            contentBottomPadding = DockScrollPadding,
        ) {
            item(key = "course-quiet-settings") {
                CourseQuietSettingsGroup(backdrop, state.config)
            }
            item(key = "notification-options") {
                GlassPreferenceSection(stringResource(R.string.notif_section_pre_class)) {
                    SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                        SettingsToggleRow(
                            title = stringResource(R.string.notif_course_reminder),
                            subtitle = "",
                            checked = notificationsEnabled,
                            backdrop = backdrop,
                            onCheckedChange = onNotificationsEnabledChange
                        )
                        SettingsDivider()
                        SettingsMinutePickerRow(
                            title = stringResource(R.string.notif_lead_time),
                            value = leadMinutes.toIntOrNull() ?: state.config.notificationLeadMinutes,
                            onValueChange = { onLeadMinutesChange(it.toString()) },
                            backdrop = backdrop,
                            config = state.config,
                            enabled = notificationsEnabled
                        )
                        SettingsDivider()
                        ExperimentalNotificationChoiceRow(
                            state = experimentalNotifications,
                            notificationMode = notificationMode,
                            config = state.config,
                            backdrop = backdrop,
                            onNotificationModeChange = onNotificationModeChange
                        )
                        if (experimentalNotifications.allowsLiveUpdateOptions(notificationMode) &&
                            !experimentalNotifications.superIslandEnabled) {
                            SettingsDivider()
                            SettingsLiveUpdateChipTextRow(
                                liveUpdateChipTextMode,
                                backdrop,
                                state.config,
                                onLiveUpdateChipTextModeChange
                            )
                        }
                    }
                }
            }
            item(key = "notification-exam-todo") {
                GlassPreferenceSection(stringResource(R.string.notif_section_exam_todo)) {
                    SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                        SettingsToggleRow(
                            title = stringResource(R.string.notif_exam_reminder),
                            subtitle = stringResource(R.string.notif_exam_reminder_summary),
                            checked = livePreferences.examReminderEnabled,
                            backdrop = backdrop,
                            onCheckedChange = { enabled ->
                                updateLivePreferences {
                                    LiveUpdatePreferences.setExamReminderEnabled(appContext, enabled)
                                }
                            }
                        )
                        SettingsDivider()
                        SettingsMinutePickerRow(
                            title = stringResource(R.string.notif_exam_lead_time),
                            value = livePreferences.examLeadMinutes,
                            onValueChange = { minutes ->
                                updateLivePreferences {
                                    LiveUpdatePreferences.setExamLeadMinutes(appContext, minutes)
                                }
                            },
                            backdrop = backdrop,
                            config = state.config,
                            enabled = livePreferences.examReminderEnabled,
                            range = 0..180
                        )
                        SettingsDivider()
                        SettingsInfoRow(
                            title = stringResource(R.string.notif_todo_reminder_title),
                            body = stringResource(R.string.notif_todo_reminder_hint),
                        )
                    }
                }
            }
            if (experimentalNotifications.hasDetails) {
                item(key = "notification-experimental") {
                    ExperimentalNotificationDetails(
                        state = experimentalNotifications,
                        appState = state,
                        backdrop = backdrop
                    )
                }
            }
            if (experimentalNotifications.allowsLiveUpdateOptions(notificationMode)) {
                val anyLiveToggleEnabled = notificationsEnabled ||
                    livePreferences.examReminderEnabled ||
                    state.courses.any { it.itemType == CourseItemType.TODO && it.reminderEnabled }
                item(key = "notification-live-course") {
                    GlassPreferenceSection(
                        stringResource(
                            if (experimentalNotifications.superIslandEnabled) R.string.notif_section_course_island
                            else R.string.notif_section_course_live
                        )
                    ) {
                        SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                            SettingsToggleRow(
                                title = stringResource(
                                    if (experimentalNotifications.superIslandEnabled) R.string.notif_island_actions
                                    else R.string.notif_live_actions
                                ),
                                subtitle = stringResource(R.string.notif_live_actions_summary),
                                checked = liveUpdateActionsEnabled,
                                backdrop = backdrop,
                                enabled = anyLiveToggleEnabled,
                                onCheckedChange = onLiveUpdateActionsEnabledChange
                            )
                            SettingsDivider()
                            SettingsToggleRow(
                                title = stringResource(
                                    if (experimentalNotifications.superIslandEnabled) R.string.notif_in_class_island
                                    else R.string.notif_in_class_live
                                ),
                                subtitle = stringResource(R.string.notif_in_class_summary),
                                checked = livePreferences.duringClassEnabled,
                                backdrop = backdrop,
                                enabled = anyLiveToggleEnabled,
                                onCheckedChange = { enabled ->
                                    updateLivePreferences {
                                        LiveUpdatePreferences.setDuringClassEnabled(appContext, enabled)
                                    }
                                }
                            )
                            SettingsDivider()
                            SettingsToggleRow(
                                title = stringResource(R.string.notif_break_reminder),
                                subtitle = stringResource(R.string.notif_break_summary),
                                checked = livePreferences.breakStatusEnabled,
                                backdrop = backdrop,
                                enabled = notificationsEnabled && livePreferences.duringClassEnabled,
                                onCheckedChange = { enabled ->
                                    updateLivePreferences {
                                        LiveUpdatePreferences.setBreakStatusEnabled(appContext, enabled)
                                    }
                                }
                            )
                        }
                    }
                }
                item(key = "notification-tomorrow") {
                    GlassPreferenceSection(stringResource(R.string.notif_section_tomorrow)) {
                        SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                            SettingsToggleRow(
                                title = stringResource(R.string.notif_bedtime_reminder),
                                subtitle = stringResource(R.string.notif_bedtime_summary),
                                checked = livePreferences.tomorrowReminderEnabled,
                                backdrop = backdrop,
                                enabled = notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    updateLivePreferences {
                                        LiveUpdatePreferences.setTomorrowReminderEnabled(appContext, enabled)
                                    }
                                }
                            )
                            SettingsDivider()
                            SettingsTimePickerRow(
                                title = stringResource(R.string.notif_reminder_time),
                                value = livePreferences.tomorrowReminderTime.toString(),
                                onValueChange = { value ->
                                    val time = runCatching { LocalTime.parse(value) }.getOrNull()
                                        ?: return@SettingsTimePickerRow
                                    updateLivePreferences {
                                        LiveUpdatePreferences.setTomorrowReminderTime(appContext, time)
                                    }
                                },
                                backdrop = backdrop,
                                config = state.config,
                                enabled = notificationsEnabled && livePreferences.tomorrowReminderEnabled
                            )
                        }
                    }
                }
            }
            item(key = "notification-live-settings") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsInfoRow(
                        title = stringResource(R.string.notif_system_permissions),
                        body = stringResource(R.string.notif_system_permissions_body)
                    )
                    SettingsDivider()
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsActionButton(
                            stringResource(R.string.notif_system_settings_btn),
                            backdrop,
                            onClick = {
                                val intent = if (experimentalNotifications.superIslandEnabled) {
                                    NotificationScheduler.notificationSettingsIntent(appContext)
                                } else {
                                    NotificationScheduler.promotedNotificationSettingsIntent(appContext)
                                        ?: NotificationScheduler.notificationSettingsIntent(appContext)
                                }
                                appContext.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f),
                            monochrome = true
                        )
                        SettingsActionButton(
                            stringResource(R.string.notif_background_btn),
                            backdrop,
                            onClick = {
                                // 系统后台入口各不相同，统一打开本应用的权限管理页
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", appContext.packageName, null)
                                )
                                appContext.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f),
                            monochrome = true
                        )
                    }
                }
            }
        }
        SettingsFloatingActionArea(previewPageColor, appUsesDarkTheme(state.config)) { modifier ->
            ExperimentalNotificationPreview(
                state = experimentalNotifications,
                config = state.config,
                backdrop = previewBackdrop,
                notificationsEnabled = notificationsEnabled,
                leadMinutes = leadMinutes,
                notificationMode = notificationMode,
                liveUpdateChipTextMode = liveUpdateChipTextMode,
                liveUpdateActionsEnabled = liveUpdateActionsEnabled,
                onPreviewLiveUpdate = onPreviewLiveUpdate,
                modifier = modifier
            )
        }
    }
}

@Composable
internal fun ScheduleSettingsContent(
    state: AppState,
    backdrop: Backdrop?,
    draftConfig: ScheduleConfigEntity,
    totalWeeks: String,
    onTotalWeeksChange: (String) -> Unit,
    currentWeek: String,
    onWeekStartsOnSundayChange: (Boolean) -> Unit,
    onHideEmptyWeekendsChange: (Boolean) -> Unit,
    onShowNonCurrentWeekCoursesChange: (Boolean) -> Unit,
    onTermStartDateChange: (String) -> Unit,
    onStartNewTerm: () -> Unit,
    scheduleAdjustmentsJson: String,
    onScheduleAdjustmentsChange: (String) -> Unit,
    onOpenScheduleAdjustments: (() -> Unit)? = null,
    onOpenPeriodSchemes: () -> Unit,
    onOpenSpecialCourses: () -> Unit,
    error: String?,
) {
    val config = state.config

    SleepDownSecondaryPageList(
        contentTopPadding = detailContentTopPadding(),
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        item {
            GlassPreferenceSection(stringResource(R.string.schedule_section_term_display)) {
                SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                    com.xiaomanjun.sleepdownschedule.ui.settings.SettingsWeekCountPickerRow(
                        title = stringResource(R.string.schedule_total_weeks),
                        value = totalWeeks.toIntOrNull()?.coerceIn(1, 60) ?: draftConfig.totalWeeks.coerceIn(1, 60),
                        onValueChange = { onTotalWeeksChange(it.toString()) },
                        config = config
                    )
                    SettingsDivider()
                    SettingsTextFieldRow(stringResource(R.string.schedule_current_week), currentWeek, {}, KeyboardType.Number, enabled = false)
                    SettingsDivider()
                    SettingsToggleRow(stringResource(R.string.schedule_week_starts_sunday), "", draftConfig.weekStartsOnSunday, backdrop,
                        onCheckedChange = onWeekStartsOnSundayChange)
                    SettingsDivider()
                    SettingsToggleRow(stringResource(R.string.schedule_hide_empty_weekends), "", draftConfig.hideEmptyWeekends, backdrop,
                        onCheckedChange = onHideEmptyWeekendsChange)
                    SettingsDivider()
                    SettingsToggleRow(stringResource(R.string.schedule_show_non_current_weeks), stringResource(R.string.schedule_show_non_current_weeks_summary),
                        draftConfig.showNonCurrentWeekCourses, backdrop, onCheckedChange = onShowNonCurrentWeekCoursesChange)
                    SettingsDivider()
                    SettingsDatePickerRow(stringResource(R.string.schedule_term_start_date), draftConfig.termStartDate.orEmpty(), onTermStartDateChange, backdrop, config)
                    SettingsDivider()
                    SettingsNavigationRow(stringResource(R.string.schedule_start_new_term), stringResource(R.string.schedule_start_new_term_summary), onClick = onStartNewTerm)
                }
            }
        }
        item {
            GlassPreferenceSection(stringResource(R.string.schedule_section_courses_routines)) {
                SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                    TimeSlotCoursesSettingsRow(config, onOpenSpecialCourses)
                    SettingsDivider()
                    ScheduleAdjustmentsSettingsRow(draftConfig, scheduleAdjustmentsJson,
                        onScheduleAdjustmentsChange, onOpenScheduleAdjustments)
                    SettingsDivider()
                    SettingsNavigationRow(stringResource(R.string.schedule_period_schemes), stringResource(R.string.schedule_period_schemes_summary), onClick = onOpenPeriodSchemes)
                }
            }
        }
        error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
    }
}
