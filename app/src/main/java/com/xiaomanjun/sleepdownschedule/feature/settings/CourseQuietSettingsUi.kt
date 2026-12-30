package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsMinutePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseQuietSoundMode
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.reminder.CourseQuietPreferences
import com.xiaomanjun.sleepdownschedule.feature.reminder.CourseQuietScheduler
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CourseQuietSettingsGroup(backdrop: Backdrop?, config: ScheduleConfigEntity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(CourseQuietPreferences.read(context)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hasAccess by remember { mutableStateOf(false) }
    var exactAlarms by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        exactAlarms = NotificationScheduler.canScheduleExactCourseAlarms(context)
        error = CourseQuietScheduler.lastError(context)
        settings = CourseQuietPreferences.read(context)
        // Granting policy/exact-alarm access can return to this page after the old refresh
        // stopped scheduling. Re-evaluate the current class and its next boundary now.
        if (settings.enabled) NotificationScheduler.requestReschedule(context)
    }
    fun update(next: com.xiaomanjun.sleepdownschedule.domain.schedule.CourseQuietSettings) {
        if (busy) return
        val previous = settings
        settings = next
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { CourseQuietPreferences.write(context, next) }
                error = null
                NotificationScheduler.requestReschedule(context)
            } catch (failure: Exception) {
                settings = previous
                error = failure.message ?: context.getString(R.string.schedule_save_failed)
            }
            finally { busy = false }
        }
    }
    GlassPreferenceSection(context.getString(R.string.settings_detail_auto_dnd)) {
        SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
            SettingsToggleRow(context.getString(R.string.settings_detail_class_auto_dnd), "", settings.doNotDisturbEnabled,
                backdrop, enabled = !busy, onCheckedChange = { update(settings.copy(doNotDisturbEnabled = it)) })
            SettingsDivider()
            SettingsToggleRow(context.getString(R.string.settings_detail_sound_vibrate), context.getString(R.string.settings_detail_sound_vibrate_summary), settings.soundEnabled,
                backdrop, enabled = !busy, onCheckedChange = { update(settings.copy(soundEnabled = it)) })
            AnimatedVisibility(settings.soundEnabled,
                enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    SettingsDivider()
                    SleepDownLiquidDropdownPreference(items = listOf(context.getString(R.string.settings_detail_silent), context.getString(R.string.settings_detail_vibrate)), title = context.getString(R.string.settings_detail_class_sound_mode),
                        selectedIndex = if (settings.soundMode == CourseQuietSoundMode.SILENT) 0 else 1,
                        backdrop = backdrop, config = config, enabled = !busy,
                        onSelectedIndexChange = { update(settings.copy(soundMode = if (it == 0) CourseQuietSoundMode.SILENT else CourseQuietSoundMode.VIBRATE)) })
                }
            }
            AnimatedVisibility(settings.enabled,
                enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    SettingsDivider()
                    SettingsToggleRow(
                        context.getString(R.string.settings_detail_quiet_include_exams),
                        context.getString(R.string.settings_detail_quiet_include_exams_summary),
                        settings.includeExams,
                        backdrop,
                        enabled = !busy,
                        onCheckedChange = { update(settings.copy(includeExams = it)) }
                    )
                }
            }
            SettingsDivider()
            SettingsMinutePickerRow(context.getString(R.string.settings_detail_before_class), settings.advanceMinutes, { update(settings.copy(advanceMinutes = it)) },
                backdrop, config, enabled = settings.enabled && !busy, range = 0..30)
            SettingsDivider()
            SettingsMinutePickerRow(context.getString(R.string.settings_detail_after_class), settings.delayMinutes, { update(settings.copy(delayMinutes = it)) },
                backdrop, config, enabled = settings.enabled && !busy, range = 0..30, pickerTitle = context.getString(R.string.settings_detail_restore_delay))
            if (!hasAccess) {
                SettingsDivider()
                SettingsInfoRow(context.getString(R.string.settings_detail_dnd_permission), context.getString(R.string.settings_detail_dnd_permission_summary))
                Row(Modifier.fillMaxWidth().padding(14.dp)) {
                    SettingsActionButton(context.getString(R.string.settings_detail_grant_dnd), backdrop, onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }, modifier = Modifier.fillMaxWidth(), monochrome = true)
                }
            }
            if (!exactAlarms) {
                SettingsDivider()
                SettingsInfoRow(context.getString(R.string.settings_detail_alarm_permission), context.getString(R.string.settings_detail_alarm_permission_summary))
                Row(Modifier.fillMaxWidth().padding(14.dp)) {
                    SettingsActionButton(context.getString(R.string.settings_detail_go_to_authorize), backdrop, onClick = {
                        NotificationScheduler.exactAlarmSettingsIntent(context)?.let(context::startActivity)
                    }, modifier = Modifier.fillMaxWidth(), monochrome = true)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp)) }
        }
    }
}
