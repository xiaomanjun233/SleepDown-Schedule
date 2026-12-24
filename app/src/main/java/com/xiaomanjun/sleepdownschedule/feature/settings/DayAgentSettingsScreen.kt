package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.xiaomanjun.sleepdownschedule.ui.settings.settingsPreferencePadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportHistoryStore
import kotlin.math.max
import kotlin.math.min

@Composable
fun DayAgentSettingsScreen(state: AppState, backdrop: Backdrop?) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DayAgentPreferences.isEnabled(context)) }
    var weekAssistantEnabled by remember { mutableStateOf(DayAgentPreferences.isWeekAssistantEnabled(context)) }
    var weatherEnabled by remember { mutableStateOf(DayAgentPreferences.isWeatherEnabled(context)) }
    var memoryEnabled by remember { mutableStateOf(DayAgentPreferences.isMemoryEnabled(context)) }
    var memoryText by remember { mutableStateOf(DayAgentPreferences.memory(context)) }
    var memoryDraft by remember { mutableStateOf(memoryText) }
    var showMemoryEditor by remember { mutableStateOf(false) }
    var historyRetentionDays by remember { mutableIntStateOf(AiImportHistoryStore.retentionDays(context)) }
    var historyMessage by remember { mutableStateOf<String?>(null) }
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    val topPadding = detailContentTopPadding()

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding()
    ) {
        item {
            GlassPreferenceSection(context.getString(R.string.settings_detail_assistant)) {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsInfoRow(
                        context.getString(R.string.settings_detail_assistant),
                        context.getString(R.string.settings_detail_assistant_summary)
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = context.getString(R.string.settings_detail_enable_assistant),
                        subtitle = context.getString(R.string.settings_detail_enable_assistant_summary),
                        checked = enabled,
                        backdrop = backdrop,
                        onCheckedChange = {
                            enabled = it
                            DayAgentPreferences.setEnabled(context, it)
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = context.getString(R.string.settings_detail_week_assistant),
                        subtitle = context.getString(R.string.settings_detail_week_assistant_summary),
                        checked = weekAssistantEnabled,
                        backdrop = backdrop,
                        enabled = enabled,
                        onCheckedChange = {
                            weekAssistantEnabled = it
                            DayAgentPreferences.setWeekAssistantEnabled(context, it)
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = context.getString(R.string.settings_detail_weather),
                        subtitle = context.getString(R.string.settings_detail_weather_summary),
                        checked = weatherEnabled,
                        backdrop = backdrop,
                        enabled = enabled,
                        onCheckedChange = {
                            weatherEnabled = it
                            DayAgentPreferences.setWeatherEnabled(context, it)
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = context.getString(R.string.settings_detail_memory),
                        subtitle = context.getString(R.string.settings_detail_memory_summary),
                        checked = memoryEnabled,
                        backdrop = backdrop,
                        onCheckedChange = {
                            memoryEnabled = it
                            DayAgentPreferences.setMemoryEnabled(context, it)
                        }
                    )
                    SettingsDivider()
                    SettingsNavigationRow(
                        title = context.getString(R.string.settings_detail_view_edit_memory),
                        subtitle = memoryText
                            .lineSequence()
                            .firstOrNull { it.isNotBlank() }
                            ?.take(42)
                            ?: context.getString(R.string.settings_detail_no_memory),
                        badgeText = if (memoryEnabled) context.getString(R.string.settings_detail_enabled) else context.getString(R.string.settings_detail_disabled),
                        onClick = {
                            memoryDraft = DayAgentPreferences.memory(context)
                            showMemoryEditor = true
                        }
                    )
                }
            }
        }
        item {
            GlassPreferenceSection(context.getString(R.string.settings_detail_import_history)) {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SleepDownLiquidDropdownPreference(
                        items = listOf(7, 30, 90).map { context.getString(R.string.settings_detail_retention_days, it) } + context.getString(R.string.settings_detail_retention_never),
                        selectedIndex = AiImportHistoryStore.retentionOptions.indexOf(historyRetentionDays).coerceAtLeast(1),
                        title = context.getString(R.string.settings_detail_auto_clear_history),
                        backdrop = backdrop,
                        config = state.config,
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = settingsPreferencePadding(),
                        maxHeight = 260.dp,
                        onExpandedChange = {},
                        onSelectedIndexChange = { index ->
                            historyRetentionDays = AiImportHistoryStore.retentionOptions[
                                index.coerceIn(AiImportHistoryStore.retentionOptions.indices)
                            ]
                            AiImportHistoryStore.setRetentionDays(context, historyRetentionDays)
                            historyMessage = if (historyRetentionDays == 0) {
                                context.getString(R.string.settings_detail_history_never_clear)
                            } else {
                                context.getString(R.string.settings_detail_history_clear_after, historyRetentionDays)
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = context.getString(R.string.settings_detail_clear_import_history),
                        subtitle = context.getString(R.string.settings_detail_clear_import_history_summary),
                        buttonText = context.getString(R.string.settings_detail_clear),
                        iconRes = R.drawable.ic_delete_history,
                        backdrop = backdrop,
                        destructive = true,
                        onClick = {
                            AiImportHistoryStore.clear(context)
                            historyMessage = context.getString(R.string.settings_detail_history_cleared)
                        }
                    )
                    historyMessage?.let {
                        SettingsDivider()
                        Text(
                            it,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    SleepDownPickerDialog(
        show = showMemoryEditor,
        title = context.getString(R.string.settings_detail_assistant_memory),
        contentPadding = com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding,
        onDismissRequest = { showMemoryEditor = false },
        config = state.config,
        adjustForIme = true,
        actions = listOf(
            LiquidAlertAction(context.getString(R.string.settings_detail_clear), LiquidAlertActionStyle.Destructive, dismissOnClick = false) { memoryDraft = "" },
            LiquidAlertAction(context.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel) { showMemoryEditor = false },
            LiquidAlertAction(context.getString(R.string.action_save), LiquidAlertActionStyle.Primary) {
                DayAgentPreferences.saveMemory(context, memoryDraft)
                memoryText = DayAgentPreferences.memory(context)
                memoryDraft = memoryText
                showMemoryEditor = false
            }
        )
    ) {
        Text(
            context.getString(R.string.settings_detail_memory_editor_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DialogCapsuleField(
            value = memoryDraft,
            onValueChange = { memoryDraft = it.take(1200) },
            config = state.config,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp),
            placeholder = context.getString(R.string.settings_detail_memory_placeholder),
            minLines = 6,
        )
        Text(
            context.getString(R.string.settings_detail_memory_length, memoryDraft.length),
            modifier = Modifier.align(Alignment.End),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

    }
}
