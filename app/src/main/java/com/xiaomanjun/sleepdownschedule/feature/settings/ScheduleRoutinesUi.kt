package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRoutines
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.R
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class RoutineCreation(val source: ScheduleRoutines, val target: ScheduleRoutines) {
    val copying: Boolean get() = source.config.id != target.config.id
}

private data class RoutineEdit(
    val source: ScheduleRoutines,
    val target: ScheduleRoutines,
    val session: PeriodTimelineSession,
    val creating: Boolean = false,
) {
    val copying: Boolean get() = source.config.id != target.config.id
}

@Composable
fun PeriodSchemeManagementScreen(
    state: AppState,
    backdrop: Backdrop?,
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {},
    onExitInterceptionChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember(context) { context.scheduleData.repository }
    val scope = rememberCoroutineScope()
    val scheduleId = state.config.id
    val config = settingsVisualConfig(state.config)
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    var routines by remember(scheduleId) { mutableStateOf<ScheduleRoutines?>(null) }
    var editing by remember(scheduleId) { mutableStateOf<RoutineEdit?>(null) }
    var editedRules by remember(scheduleId) { mutableStateOf(emptyList<TimetableDateRuleEntity>()) }
    var creation by remember(scheduleId) { mutableStateOf<RoutineCreation?>(null) }
    var pendingCopy by remember(scheduleId) { mutableStateOf<RoutineCreation?>(null) }
    var copyPickerMounted by remember(scheduleId) { mutableStateOf(false) }
    var copyPickerVisible by remember(scheduleId) { mutableStateOf(false) }
    var copyError by remember(scheduleId) { mutableStateOf<String?>(null) }
    var pendingBaselineRestore by remember(scheduleId) { mutableStateOf(false) }
    var busy by remember(scheduleId) { mutableStateOf(false) }
    var loadError by remember(scheduleId) { mutableStateOf<String?>(null) }
    var retry by remember(scheduleId) { mutableIntStateOf(0) }
    var handledExitRequest by remember { mutableIntStateOf(exitCommitRequest) }
    val sources = state.schedules.filterNot { it.id == scheduleId }

    LaunchedEffect(scheduleId, retry) {
        loadError = null
        try {
            routines = repository.loadScheduleRoutines(scheduleId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = failure.message ?: context.getString(R.string.routine_load_failed)
        }
    }
    val modalOpen = editing != null || creation != null || copyPickerMounted || pendingBaselineRestore
    SideEffect { onExitInterceptionChange(modalOpen) }
    DisposableEffect(Unit) { onDispose { onExitInterceptionChange(false) } }

    fun dismissDialog() {
        if (!busy) copyPickerVisible = false
    }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest != handledExitRequest) {
            handledExitRequest = exitCommitRequest
            if (copyPickerMounted) dismissDialog()
            else if (!modalOpen) onExitCommitFinished(true)
        }
    }
    fun publish(updated: ScheduleRoutines, message: String) {
        routines = updated
        NotificationScheduler.requestReschedule(context)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    fun prepareCopy(sourceId: Int, target: ScheduleRoutines) {
        if (busy) return
        busy = true
        copyError = null
        scope.launch {
            try {
                pendingCopy = RoutineCreation(repository.loadScheduleRoutines(sourceId), target)
                copyPickerVisible = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                copyError = failure.message ?: context.getString(R.string.routine_load_failed)
            } finally {
                busy = false
            }
        }
    }

    val current = routines
    val baselineSuggestion = remember(current) {
        current?.let {
            val regularPeriods = it.regular.times.map { bell ->
                com.xiaomanjun.sleepdownschedule.model.PeriodEntity(
                    bell.periodIndex, bell.startTime, bell.endTime, it.config.id, bell.alias
                )
            }
            com.xiaomanjun.sleepdownschedule.domain.schedule.proposeMajorityPeriodBaseline(
                courses = it.courses,
                baselinePeriods = regularPeriods,
                scheduleId = it.config.id,
            )
        }
    }
    SleepDownSecondaryPageList(
        modifier = Modifier.fillMaxSize(),
        contentTopPadding = detailContentTopPadding(),
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        if (current == null) item {
            Text(loadError ?: context.getString(R.string.routine_reading), Modifier.padding(vertical = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (loadError == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            if (loadError != null) SettingsActionButton(context.getString(R.string.routine_reload), backdrop, onClick = { retry++ })
        } else {
            item {
                val activeId = current.routineOn(LocalDate.now())
                GlassPreferenceSection(context.getString(R.string.routine_section)) {
                    SettingsGroup(backdrop, config) {
                        current.schemes.forEachIndexed { index, scheme ->
                            val id = scheme.scheme.id
                            key(id) {
                                if (index > 0) SettingsDivider()
                                SettingsNavigationRow(
                                    title = scheme.scheme.name,
                                    subtitle = routineSubtitle(context, current, id),
                                    badgeText = if (id == activeId && current.schemes.size > 1) context.getString(R.string.routine_active) else null,
                                    enabled = !modalOpen,
                                    onClick = {
                                        editedRules = current.rules
                                        editing = RoutineEdit(current, current, current.timeline(id))
                                    },
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsNavigationRow(context.getString(R.string.routine_add),
                            subtitle = if (current.rules.size >= 24) context.getString(R.string.routine_limit) else null,
                            enabled = !modalOpen && current.rules.size < 24,
                            onClick = { creation = RoutineCreation(current, current) })
                    }
                }
            }
            item {
                GlassPreferenceSection(context.getString(R.string.routine_more)) {
                    SettingsGroup(backdrop, config) {
                        SettingsNavigationRow(
                            title = context.getString(R.string.routine_copy),
                            subtitle = if (sources.isEmpty()) context.getString(R.string.routine_none_other) else null,
                            enabled = sources.isNotEmpty() && !modalOpen,
                            onClick = {
                                copyError = null
                                copyPickerMounted = true
                                copyPickerVisible = true
                            },
                        )
                        baselineSuggestion?.let { suggestion ->
                            SettingsDivider()
                            SettingsNavigationRow(
                                title = context.getString(R.string.routine_majority),
                                subtitle = context.getString(R.string.routine_majority_summary, suggestion.matchedCourseCount, suggestion.customCourseCount),
                                enabled = !modalOpen && !busy,
                                onClick = { pendingBaselineRestore = true },
                            )
                        }
                    }
                }
            }
        }
    }

    creation?.let { request ->
        PeriodSchemeCreationWizard(
            source = request.source,
            copying = request.copying,
            sourceName = sources.firstOrNull { it.id == request.source.config.id }?.name,
            backdrop = popupBackdrop,
            visualConfig = config,
            onDismiss = { creation = null },
            onCreated = { session, rules ->
                editedRules = rules
                editing = RoutineEdit(request.source, request.target, session, creating = !request.copying)
                creation = null
            },
        )
    }

    editing?.let { request ->
        val original = request.source
        val session = request.session
        val id = session.draft.activeSchemeId
        val dates = editedRules.filter { it.schemeId == id }
        PeriodSchemeEditor(
            config = config,
            request = session,
            onSaveSession = { edited ->
                val copiedTo = request.target.takeIf { request.copying }
                val updated = repository.saveScheduleRoutine(original, edited, editedRules, copyTarget = copiedTo)
                val message = when {
                    request.copying -> context.getString(R.string.routine_copied)
                    request.creating -> context.getString(R.string.routine_added)
                    else -> context.getString(R.string.routine_saved)
                }
                publish(updated, message)
            },
            onEditorFinished = { editing = null },
            exitCommitRequest = exitCommitRequest,
            hasAdditionalChanges = request.copying || request.creating || editedRules != original.rules,
            saveMessage = when {
                request.copying -> context.getString(R.string.routine_copy_save_hint)
                request.creating -> context.getString(R.string.routine_create_hint)
                else -> null
            },
            canChangeStructure = original.canChangeStructure,
            metadataContent = { sheetBackdrop, enabled ->
                SettingsGroup(backdrop = null, config = config) {
                    if (dates.isEmpty()) SettingsInfoRow(context.getString(R.string.routine_effective_date), routineSubtitle(context, original, id))
                    dates.forEachIndexed { index, rule ->
                        key(rule.position) {
                            if (index > 0) SettingsDivider()
                            SettingsDatePickerRow(context.getString(R.string.routine_start_date), rule.startDate, { value ->
                                parseScheduleDate(value)?.toString()?.let { date ->
                                    editedRules = editedRules.map { if (it.position == rule.position) it.copy(startDate = date) else it }
                                }
                            }, sheetBackdrop, config, enabled)
                            SettingsDivider()
                            SettingsDatePickerRow(context.getString(R.string.routine_end_date), rule.endDate, { value ->
                                parseScheduleDate(value)?.toString()?.let { date ->
                                    editedRules = editedRules.map { if (it.position == rule.position) it.copy(endDate = date) else it }
                                }
                            }, sheetBackdrop, config, enabled)
                        }
                    }
                }
            },
            onDeleteRoutine = if (request.copying || request.creating || id == original.regularId || id == original.gridId) null else {
                { publish(repository.deleteScheduleRoutine(original, id), context.getString(R.string.routine_deleted)) }
            },
        )
    }

    if (pendingBaselineRestore && current != null && baselineSuggestion != null) {
        LiquidAlertDialog(
            title = context.getString(R.string.routine_baseline_title),
            message = context.getString(R.string.routine_baseline_message, baselineSuggestion.matchedCourseCount, baselineSuggestion.periods.size, baselineSuggestion.customCourseCount),
            actions = listOf(
                LiquidAlertAction(context.getString(R.string.ui_cancel), LiquidAlertActionStyle.Cancel) {
                    if (!busy) pendingBaselineRestore = false
                },
                LiquidAlertAction(context.getString(R.string.routine_arrange), LiquidAlertActionStyle.Primary) {
                    if (busy) return@LiquidAlertAction
                    busy = true
                    scope.launch {
                        try {
                            val updated = repository.restoreMajorityBaseline(current)
                            pendingBaselineRestore = false
                            publish(updated, context.getString(R.string.routine_baseline_done))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            Toast.makeText(context, failure.message ?: context.getString(R.string.routine_baseline_failed), Toast.LENGTH_SHORT).show()
                        } finally {
                            busy = false
                        }
                    }
                },
            ),
            config = config,
            onDismissRequest = { if (!busy) pendingBaselineRestore = false },
        )
    }

    if (copyPickerMounted && current != null) {
        var sourceId by remember { mutableStateOf<Int?>(null) }
        SleepDownPickerDialog(
            show = copyPickerVisible,
            title = context.getString(R.string.routine_copy),
            onDismissRequest = ::dismissDialog,
            onDismissFinished = {
                copyPickerMounted = false
                creation = pendingCopy
                pendingCopy = null
            },
            config = config,
            contentPadding = PaddingValues(
                start = CouiDialogDefaults.contentPadding,
                end = CouiDialogDefaults.contentPadding,
                bottom = CouiDialogDefaults.messageBottom,
            ),
            scrollableContent = true,
            message = context.getString(R.string.routine_copy_message),
            actions = listOf(
                LiquidAlertAction(context.getString(R.string.ui_cancel), LiquidAlertActionStyle.Cancel, enabled = !busy, onClick = ::dismissDialog),
                LiquidAlertAction(
                    if (busy) context.getString(R.string.routine_read_next) else context.getString(R.string.routine_next),
                    LiquidAlertActionStyle.Primary,
                    enabled = !busy && sourceId != null,
                    dismissOnClick = false,
                ) {
                    sourceId?.let { prepareCopy(it, current) }
                },
            ),
        ) {
            val nameCounts = sources.groupingBy { it.name }.eachCount()
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.forEach { source ->
                    key(source.id) {
                        val description = routineSourceSummary(context, state, source.id)
                        val example = if ((nameCounts[source.name] ?: 0) > 1)
                            state.allCourses.firstOrNull { it.scheduleId == source.id }?.name else null
                        RoutineCopySourceOption(
                            title = source.name,
                            selected = source.id == sourceId,
                            enabled = !busy,
                            dark = appUsesDarkTheme(config),
                            description = description,
                            example = example,
                            onClick = { sourceId = source.id },
                        )
                    }
                }
            }
            copyError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun RoutineCopySourceOption(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    dark: Boolean,
    description: String,
    example: String?,
    onClick: () -> Unit,
) {
    val colors = CouiTheme.colorScheme
    val accent = MaterialTheme.colorScheme.primary
    val shape = CouiShape(18.dp, 2.5f)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = if (dark) 0.22f else 0.10f)
                else colors.onSurface.copy(alpha = if (dark) 0.08f else 0.045f))
            .border(1.dp, if (selected) accent.copy(alpha = 0.60f) else colors.onSurface.copy(alpha = 0.10f), shape)
            .couiButtonFeedback(dark, interaction, enabled)
            .selectable(selected, interaction, null, enabled, Role.RadioButton, onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CouiText(text = title, kind = CouiTextKind.ItemTitle, color = colors.onSurface, maxLines = 1)
            if (description.isNotEmpty()) {
                CouiText(text = description, kind = CouiTextKind.ItemSummary, color = colors.onSurfaceVariant, maxLines = 2)
            }
            if (example != null) {
                CouiText(text = example, kind = CouiTextKind.ItemSummary, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
        RadioButton(selected = selected, enabled = enabled, colors = CouiRadioButtonDefaults.colors(accent, dark))
    }
}

private fun routineSubtitle(context: android.content.Context, routines: ScheduleRoutines, id: Long): String {
    val dates = routines.rules.filter { it.schemeId == id }
    if (dates.isEmpty()) return when {
        id != routines.regularId -> context.getString(R.string.routine_period_baseline)
        routines.rules.isEmpty() -> context.getString(R.string.routine_always_active)
        else -> context.getString(R.string.routine_other_dates)
    }
    val first = dates.first()
    val date = if (first.startDate == first.endDate) first.startDate else context.getString(R.string.routine_date_range, first.startDate, first.endDate)
    return if (dates.size == 1) date else context.getString(R.string.routine_date_segments, date, dates.size)
}

private fun routineSourceSummary(context: android.content.Context, state: AppState, id: Int): String {
    val config = state.allConfigs.firstOrNull { it.id == id } ?: return ""
    val catalog = state.timetableCatalog
    val combo = catalog.combos.firstOrNull { it.id == config.activeTimetableComboId }
    val count = (listOfNotNull(config.activePeriodSchemeId, combo?.baseSchemeId) +
        catalog.rules.filter { it.comboId == combo?.id }.map { it.schemeId }).distinct().size.coerceAtLeast(1)
    return buildList {
        if (config.morningPeriodCount > 0) add(context.getString(R.string.routine_part_morning, config.morningPeriodCount))
        if (config.noonPeriodCount > 0) add(context.getString(R.string.routine_part_noon, config.noonPeriodCount))
        if (config.afternoonPeriodCount > 0) add(context.getString(R.string.routine_part_afternoon, config.afternoonPeriodCount))
        if (config.eveningPeriodCount > 0) add(context.getString(R.string.routine_part_evening, config.eveningPeriodCount))
        add(context.getString(R.string.routine_count, count))
    }.joinToString(" · ")
}
