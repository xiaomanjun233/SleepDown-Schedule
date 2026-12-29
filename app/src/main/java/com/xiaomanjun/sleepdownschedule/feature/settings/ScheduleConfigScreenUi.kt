package com.xiaomanjun.sleepdownschedule.feature.settings
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.identity.OpenScheduleWeekExtra
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.core.locale.weeksLabel
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerContent
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesOutsideShortenedTerm
import com.xiaomanjun.sleepdownschedule.feature.course.editor.compactWeekSelectionLabel
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorScopeDescription
import com.xiaomanjun.sleepdownschedule.transition.legacy.ScheduleCustomizeIdExtra
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

internal class ScheduleSettingsDraft(config: ScheduleConfigEntity) {
    var original by mutableStateOf(config)
    var config by mutableStateOf(config)
    var totalWeeks by mutableStateOf(config.totalWeeks.toString())

    val dirty: Boolean get() = config != original || totalWeeks != original.totalWeeks.toString()

    fun reset(config: ScheduleConfigEntity) {
        original = config
        this.config = config
        totalWeeks = config.totalWeeks.toString()
    }
}

@Composable
internal fun ScheduleConfigScreen(
    state: AppState,
    backdrop: Backdrop?,
    section: SettingsSection,
    onSave: (ScheduleConfigEntity, List<PeriodEntity>) -> Unit,
    onPreviewLiveUpdate: (ScheduleConfigEntity) -> Unit,
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {},
    onExitInterceptionChange: (Boolean) -> Unit = {},
    retainedDraft: ScheduleSettingsDraft? = null,
    onOpenSchedulePage: ((SettingsPage) -> Unit)? = null,
    onOpenAdjustments: ((ScheduleConfigEntity) -> Unit)? = null,
) {
    val context = LocalContext.current
    val repository = remember(context) { context.scheduleData.repository }
    val scope = rememberCoroutineScope()
    val id = state.config.id
    val visualConfig = settingsVisualConfig(state.config)
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    val editing = retainedDraft ?: remember(id, section) { ScheduleSettingsDraft(state.config) }
    var original by editing::original
    var draft by editing::config
    var totalWeeks by editing::totalWeeks
    var adjustments by remember(id) { mutableStateOf(state.config.scheduleAdjustmentsJson) }
    var error by remember(id, section) { mutableStateOf<String?>(null) }
    var saving by remember(id) { mutableStateOf(false) }
    var askToSave by remember(id) { mutableStateOf(false) }
    var confirmShortening by remember(id) { mutableStateOf(false) }
    var choosingNewTerm by remember { mutableStateOf(false) }

    val dirty = editing.dirty
    LaunchedEffect(state.config) {
        if (!dirty) editing.reset(state.config)
    }
    LaunchedEffect(state.config.scheduleAdjustmentsJson) { adjustments = state.config.scheduleAdjustmentsJson }
    LaunchedEffect(section, dirty, saving, choosingNewTerm) {
        onExitInterceptionChange(choosingNewTerm || shouldInterceptSettingsBack(section, dirty, saving))
    }
    DisposableEffect(Unit) { onDispose { onExitInterceptionChange(false) } }

    fun saveNotifications() {
        val updated = state.config.copy(
            notificationLeadMinutes = draft.notificationLeadMinutes,
            notificationsEnabled = draft.notificationsEnabled,
            notificationMode = draft.notificationMode,
            liveUpdateChipTextMode = draft.liveUpdateChipTextMode,
            liveUpdateActionsEnabled = draft.liveUpdateActionsEnabled,
        )
        onSave(updated, state.periods)
        original = updated
        draft = updated
    }

    fun saveSchedule(shorteningConfirmed: Boolean = false) {
        if (saving) return
        val weeks = totalWeeks.toIntOrNull()
        if (weeks == null || weeks !in 1..60) {
            error = context.getString(R.string.schedule_total_weeks_range_error)
            onExitCommitFinished(false)
            return
        }
        if (!shorteningConfirmed && coursesOutsideShortenedTerm(state.courses, id, original.totalWeeks, weeks).isNotEmpty()) {
            confirmShortening = true
            return
        }
        val updated = draft.copy(totalWeeks = weeks, currentWeek = original.currentWeek.coerceIn(1, weeks), autoCurrentWeek = true)
        saving = true
        error = null
        scope.launch {
            try {
                repository.saveConfigChanges(original, updated)
                val saved = repository.scheduleSnapshot(id)
                original = saved.config
                draft = saved.config
                totalWeeks = saved.config.totalWeeks.toString()
                onSave(saved.config, saved.periods)
                onExitCommitFinished(true)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failure.message ?: context.getString(R.string.schedule_save_failed)
                onExitCommitFinished(false)
            } finally {
                saving = false
            }
        }
    }

    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest <= 0) return@LaunchedEffect
        if (saving || choosingNewTerm) {
            onExitCommitFinished(false)
            return@LaunchedEffect
        }
        if (section == SettingsSection.Notifications) {
            if (dirty) saveNotifications()
            onExitCommitFinished(true)
        } else if (dirty) {
            askToSave = true
        } else {
            onExitCommitFinished(true)
        }
    }
    LaunchedEffect(section, draft) {
        if (section == SettingsSection.Notifications && dirty) saveNotifications()
    }

    if (section == SettingsSection.Notifications) {
        ScheduleNotificationSettingsContent(
            state = state.copy(config = visualConfig),
            backdrop = backdrop,
            leadMinutes = draft.notificationLeadMinutes.toString(),
            onLeadMinutesChange = { value -> draft = draft.copy(notificationLeadMinutes = value.toIntOrNull() ?: draft.notificationLeadMinutes) },
            notificationsEnabled = draft.notificationsEnabled,
            onNotificationsEnabledChange = { draft = draft.copy(notificationsEnabled = it) },
            notificationMode = draft.notificationMode,
            onNotificationModeChange = { draft = draft.copy(notificationMode = it) },
            liveUpdateChipTextMode = draft.liveUpdateChipTextMode,
            onLiveUpdateChipTextModeChange = { draft = draft.copy(liveUpdateChipTextMode = it) },
            liveUpdateActionsEnabled = draft.liveUpdateActionsEnabled,
            onLiveUpdateActionsEnabledChange = { draft = draft.copy(liveUpdateActionsEnabled = it) },
            onPreviewLiveUpdate = onPreviewLiveUpdate,
        )
        return
    }

    fun openSchedulePage(page: SettingsPage) {
        if (saving) return
        if (dirty) {
            error = context.getString(R.string.schedule_save_or_discard_first)
            return
        }
        if (onOpenSchedulePage != null) {
            onOpenSchedulePage(page)
        } else {
            context.startActivity(AppComponentNames.intentFor(context, AppComponentNames.SettingsDetailActivity)
                .putExtra("settings_page", page.name).putExtra(ScheduleCustomizeIdExtra, id))
        }
    }

    val preview = draft.copy(totalWeeks = (totalWeeks.toIntOrNull() ?: original.totalWeeks).coerceIn(1, 60),
        autoCurrentWeek = true, scheduleAdjustmentsJson = adjustments)
    ScheduleSettingsContent(
        state = state.copy(config = visualConfig),
        backdrop = backdrop,
        draftConfig = preview,
        totalWeeks = totalWeeks,
        onTotalWeeksChange = { totalWeeks = it },
        currentWeek = effectiveCurrentWeek(preview).toString(),
        onWeekStartsOnSundayChange = { draft = draft.copy(weekStartsOnSunday = it) },
        onHideEmptyWeekendsChange = { draft = draft.copy(hideEmptyWeekends = it) },
        onShowNonCurrentWeekCoursesChange = { draft = draft.copy(showNonCurrentWeekCourses = it) },
        onTermStartDateChange = { draft = draft.copy(termStartDate = it.ifBlank { null }) },
        onStartNewTerm = { if (!saving) choosingNewTerm = true },
        scheduleAdjustmentsJson = adjustments,
        onScheduleAdjustmentsChange = { adjustments = it },
        onOpenScheduleAdjustments = onOpenAdjustments?.let { open -> { if (!saving) open(preview) } },
        onOpenPeriodSchemes = { openSchedulePage(SettingsPage.PeriodSchemes) },
        onOpenSpecialCourses = { openSchedulePage(SettingsPage.SpecialCourses) },
        error = error,
    )

    if (choosingNewTerm) {
        NewTermDateDialog(
            config = visualConfig,
            onDismiss = { choosingNewTerm = false },
            onCreate = { date ->
                val weeks = requireNotNull(totalWeeks.toIntOrNull()?.takeIf { it in 1..60 }) {
                    context.getString(R.string.schedule_total_weeks_range_error)
                }
                repository.createNewTerm(original, draft.copy(totalWeeks = weeks), date)
            },
            onCreated = { scheduleId ->
                context.startActivity(AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(OpenScheduleWeekExtra, scheduleId))
            },
        )
    }

    if (askToSave) {
        LiquidAlertDialog(
            title = stringResource(R.string.schedule_save_prompt_title),
            message = stringResource(R.string.schedule_save_prompt_message),
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.schedule_save_and_exit), LiquidAlertActionStyle.Primary) {
                    askToSave = false
                    saveSchedule()
                },
                LiquidAlertAction(stringResource(R.string.ui_dont_save), LiquidAlertActionStyle.Destructive) {
                    askToSave = false
                    editing.reset(state.config)
                    onExitCommitFinished(true)
                },
                LiquidAlertAction(stringResource(R.string.ui_continue_editing), LiquidAlertActionStyle.Cancel) {
                    askToSave = false
                    onExitCommitFinished(false)
                }
            ),
            config = visualConfig,
            onDismissRequest = {
                askToSave = false
                onExitCommitFinished(false)
            },
        )
    }

    if (confirmShortening) {
        val weeks = requireNotNull(totalWeeks.toIntOrNull())
        val affected = coursesOutsideShortenedTerm(state.courses, id, original.totalWeeks, weeks)
        val resources = context.resources
        fun cancel() {
            confirmShortening = false
            onExitCommitFinished(false)
        }
        LiquidAlertDialog(
            title = stringResource(R.string.schedule_shorten_term_title, weeks),
            message = stringResource(R.string.schedule_shorten_term_header, affected.size) + "\n\n" +
                affected.joinToString("\n\n") { course ->
                    val hidden = course.copy(weeks = course.weeks.filter { it > weeks })
                    "${course.name} · ${resources.weeksLabel(hidden.weeks)}\n${courseEditorScopeDescription(listOf(hidden), state.config, resources)}"
                },
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.ui_continue_editing), LiquidAlertActionStyle.Cancel) { cancel() },
                LiquidAlertAction(stringResource(R.string.schedule_shorten_term_confirm), LiquidAlertActionStyle.Primary) {
                    confirmShortening = false
                    saveSchedule(shorteningConfirmed = true)
                },
            ),
            config = visualConfig,
            onDismissRequest = ::cancel,
        )
    }
}

@Composable
private fun NewTermDateDialog(
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onCreate: suspend (LocalDate) -> Int,
    onCreated: (Int) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var year by remember { mutableIntStateOf(today.year) }
    var month by remember { mutableIntStateOf(today.monthValue) }
    var day by remember { mutableIntStateOf(today.dayOfMonth) }
    var visible by remember { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    var failureMessage by remember { mutableStateOf<String?>(null) }
    var createdId by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun dismiss() {
        if (!creating) visible = false
    }

    SleepDownPickerDialog(
        show = visible,
        title = stringResource(R.string.schedule_start_new_term),
        message = stringResource(R.string.schedule_new_term_message),
        onDismissRequest = ::dismiss,
        onDismissFinished = {
            onDismiss()
            createdId?.let(onCreated)
        },
        config = config,
        actions = listOf(
            LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel, enabled = !creating, onClick = ::dismiss),
            LiquidAlertAction(
                stringResource(if (creating) R.string.schedule_creating else R.string.schedule_create_and_switch),
                LiquidAlertActionStyle.Primary,
                enabled = !creating,
                dismissOnClick = false,
            ) {
                if (!creating) {
                    val selectedMonth = YearMonth.of(year, month)
                    val selected = selectedMonth.atDay(day.coerceAtMost(selectedMonth.lengthOfMonth()))
                    creating = true
                    failureMessage = null
                    scope.launch {
                        try {
                            createdId = onCreate(selected)
                            visible = false
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            failureMessage = failure.message ?: context.getString(R.string.schedule_create_term_failed)
                            creating = false
                        }
                    }
                }
            },
        ),
    ) {
        SettingsDatePickerContent(
            year = year, month = month, day = day,
            onYearChange = { year = it }, onMonthChange = { month = it }, onDayChange = { day = it },
        )
        failureMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

internal fun shouldInterceptSettingsBack(
    section: SettingsSection,
    hasUnsavedChanges: Boolean,
    saveInProgress: Boolean,
): Boolean = section == SettingsSection.Schedule && (hasUnsavedChanges || saveInProgress)
