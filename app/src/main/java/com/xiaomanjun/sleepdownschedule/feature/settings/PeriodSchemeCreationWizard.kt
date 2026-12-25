package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.model.*
import java.time.LocalDate
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog

private enum class CreationPickerPage(val titleRes: Int, val step: Int? = null) {
    DETAILS(com.xiaomanjun.sleepdownschedule.R.string.ui_period_create, 1),
    STRUCTURE(com.xiaomanjun.sleepdownschedule.R.string.ui_period_structure, 2),
    TIMING(com.xiaomanjun.sleepdownschedule.R.string.ui_class_time, 3),
    COUNTS(com.xiaomanjun.sleepdownschedule.R.string.ui_period_counts),
    DURATION(com.xiaomanjun.sleepdownschedule.R.string.ui_class_duration),
    BREAK(com.xiaomanjun.sleepdownschedule.R.string.ui_break_duration),
}

private fun creationStarts(session: PeriodTimelineSession): Map<PeriodDayPart, Int> {
    val scheme = session.active.scheme
    return PeriodDayPart.entries.associateWith { part ->
        if (session.config.periodCount(part) > 0) timelinePartAnchorMinute(session.config, session.active, part)
        else parseMinuteOfDay(when (part) {
            PeriodDayPart.MORNING -> scheme.morningStartTime
            PeriodDayPart.NOON -> scheme.noonStartTime
            PeriodDayPart.AFTERNOON -> scheme.afternoonStartTime
            PeriodDayPart.EVENING -> scheme.eveningStartTime
        }) ?: 0
    }
}

@Composable
internal fun PeriodSchemeCreationWizard(
    source: ScheduleRoutines,
    copying: Boolean,
    sourceName: String?,
    backdrop: Backdrop?,
    visualConfig: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onCreated: (PeriodTimelineSession, List<TimetableDateRuleEntity>) -> Unit,
) {
    val config = source.config
    val resources = LocalContext.current.resources
    val today = remember { LocalDate.now() }
    val startingSession = remember(source, copying) {
        source.timeline(if (copying) source.regularId else source.routineOn(today))
    }
    val active = startingSession.active
    var name by remember { mutableStateOf(if (copying) active.scheme.name else resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_new_period)) }
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf(today) }
    var allocation by remember {
        mutableStateOf(PeriodSchemeCreationState(PeriodDayPart.entries.associateWith { config.periodCount(it) }))
    }
    val enabledParts = allocation.enabledParts
    val counts = allocation.counts
    var prepared by remember { mutableStateOf(startingSession) }
    var defaultStarts by remember { mutableStateOf(creationStarts(startingSession)) }
    val initialDuration = active.scheme.classDurationMinutes.coerceIn(1, 300)
    val initialGap = active.scheme.breakDurationMinutes.coerceIn(0, initialDuration)
    var starts by remember { mutableStateOf(defaultStarts) }
    var duration by remember { mutableIntStateOf(initialDuration) }
    var gap by remember { mutableIntStateOf(initialGap) }
    var page by remember { mutableStateOf(CreationPickerPage.DETAILS) }
    var pendingCounts by remember { mutableStateOf(counts) }
    var pendingStarts by remember { mutableStateOf(starts) }
    var startsPickerMounted by remember { mutableStateOf(false) }
    var startsPickerVisible by remember { mutableStateOf(false) }
    var pendingMinutes by remember { mutableIntStateOf(duration) }
    var error by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(true) }
    var created by remember {
        mutableStateOf<Pair<PeriodTimelineSession, List<TimetableDateRuleEntity>>?>(null)
    }
    val parts = PeriodDayPart.entries.filter { it in enabledParts }
    val targetConfig = PeriodDayPart.entries.fold(config) { next, part ->
        next.withTimelineCount(part, if (part in enabledParts) counts.getValue(part) else 0)
    }
    val total = targetConfig.totalPeriodCount()
    val template = prepared.active.copy(
        scheme = prepared.active.scheme.copy(classDurationMinutes = duration, breakDurationMinutes = gap),
        overriddenPeriods = emptySet(), specialBreaks = emptyMap()
    )
    fun changeParts(value: PeriodSchemeCreationState?) {
        if (value == null) {
            error = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_creation_count_error)
            return
        }
        allocation = value
        error = null
    }
    fun back() {
        error = null
        when (page) {
            CreationPickerPage.DETAILS -> visible = false
            CreationPickerPage.STRUCTURE -> page = CreationPickerPage.DETAILS
            CreationPickerPage.TIMING, CreationPickerPage.COUNTS -> page = CreationPickerPage.STRUCTURE
            else -> page = CreationPickerPage.TIMING
        }
    }

    fun advanceDetails() {
        error = when {
            name.isBlank() && (!copying || name != active.scheme.name) -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_enter_period_name)
            !copying && startDate > endDate -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_end_before_start)
            !copying && source.rules.any { it.startDate == startDate.toString() && it.endDate == endDate.toString() } ->
                resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_date_conflict)
            else -> null
        }
        if (error == null) page = CreationPickerPage.STRUCTURE
    }

    fun advanceStructure() {
        val resized = if (targetConfig.hasSamePeriodTopology(config)) startingSession
            else if (source.canChangeStructure) resizeTimelineStructure(startingSession, targetConfig) else null
        if (resized == null) {
            error = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_layout_failed)
            return
        }
        val overrides = starts.filter { (part, start) -> start != defaultStarts[part] }
        defaultStarts = creationStarts(resized)
        starts = defaultStarts + overrides
        prepared = resized
        page = CreationPickerPage.TIMING
    }

    fun create() {
        val id = if (copying) active.scheme.id else -1L
        val seed = prepared.active
        val timingChanged = parts.any { starts[it] != defaultStarts[it] } || duration != initialDuration || gap != initialGap
        val times = if (timingChanged) {
            buildList {
                parts.forEach { part ->
                    var cursor = starts.getValue(part)
                    repeat(counts.getValue(part)) {
                        val end = cursor + duration
                        if (end > LastMinuteOfDay) {
                            error = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_daypart_overflow,
                                resources.getString(part.timelineLabelRes()))
                            return
                        }
                        add(PeriodSchemeTimeEntity(id, size + 1, timelineMinuteText(cursor), timelineMinuteText(end)))
                        cursor = end + gap
                    }
                }
            }
        } else seed.times.map { it.copy(schemeId = id) }
        val conflict = validateResolvedPeriodTimes(times)
        if (conflict != null) {
            error = conflict
            return
        }
        val requestedName = if (copying && name == active.scheme.name) name else name.trim()
        val named = seed.scheme.copy(id = id, name = requestedName)
        val createdDraft = if (!timingChanged) seed.copy(scheme = named, times = times) else PeriodSchemeDraft(
            scheme = named.copy(
                mode = PeriodSchemeMode.MANUAL,
                classDurationMinutes = duration,
                breakDurationMinutes = gap,
                morningStartTime = timelineMinuteText(starts.getValue(PeriodDayPart.MORNING)),
                noonStartTime = timelineMinuteText(starts.getValue(PeriodDayPart.NOON)),
                afternoonStartTime = timelineMinuteText(starts.getValue(PeriodDayPart.AFTERNOON)),
                eveningStartTime = timelineMinuteText(starts.getValue(PeriodDayPart.EVENING)),
            ),
            times = times,
        )
        val session = if (copying) prepared.updateActive(createdDraft)
        else prepared.copy(draft = prepared.draft.copy(schemes = prepared.draft.schemes + createdDraft, activeSchemeId = id))
        val rules = if (copying) source.rules else source.rules +
            TimetableDateRuleEntity(0, source.rules.size, id, startDate.toString(), endDate.toString())
        created = session to rules
        visible = false
    }
    SleepDownPickerDialog(
        visible, stringResource(page.titleRes),
        onDismissRequest = ::back, config = visualConfig,
        onDismissFinished = { created?.let { (session, rules) -> onCreated(session, rules) } ?: onDismiss() },
        scrollableContent = true,
        // Retain the input window's layout policy while the wizard changes pages.
        adjustForIme = true,
        contentPadding = if (page == CreationPickerPage.DURATION || page == CreationPickerPage.BREAK)
            PaddingValues(0.dp) else CouiPickerFormPadding,
        bottomActions = {
            val shownPage = page
            PeriodPickerActions(
                backdrop, visualConfig,
                onCancel = ::back,
                cancelText = when (shownPage.step) {
                    1 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cancel)
                    2, 3 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_previous_step)
                    else -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_back)
                },
                confirmText = when (shownPage.step) {
                    1, 2 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_next_step)
                    3 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_edit_period)
                    else -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_confirm)
                },
                onConfirm = {
                    error = null
                    when (shownPage) {
                        CreationPickerPage.DETAILS -> advanceDetails()
                        CreationPickerPage.STRUCTURE -> advanceStructure()
                        CreationPickerPage.TIMING -> create()
                        CreationPickerPage.COUNTS -> {
                            allocation = allocation.withCounts(pendingCounts)
                            page = CreationPickerPage.STRUCTURE
                        }
                        CreationPickerPage.DURATION -> {
                            duration = pendingMinutes
                            page = CreationPickerPage.TIMING
                        }
                        CreationPickerPage.BREAK -> {
                            gap = pendingMinutes
                            page = CreationPickerPage.TIMING
                        }
                    }
                },
            )
        },
        contentTransitionKey = page,
        smoothContentResize = true,
        contentForState = { displayed ->
            val shownPage = displayed as CreationPickerPage
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shownPage.step?.let { step ->
                    Text(
                        text = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_step_of_three, step),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                when (shownPage) {
                    CreationPickerPage.DETAILS -> SettingsGroup(backdrop = null, config = visualConfig, topSpacing = 0.dp) {
                        if (copying && sourceName != null) {
                            SettingsInfoRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_source_schedule), sourceName)
                            SettingsDivider()
                        }
                        SettingsTextFieldRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_name), name, { name = it.take(60); error = null })
                        if (!copying) {
                            SettingsDivider()
                            SettingsDatePickerRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_start_date), formatScheduleDate(startDate), { value ->
                                parseScheduleDate(value)?.let { day ->
                                    if (endDate == startDate || endDate < day) endDate = day
                                    startDate = day
                                    error = null
                                }
                            }, backdrop, visualConfig)
                            SettingsDivider()
                            SettingsDatePickerRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_end_date), formatScheduleDate(endDate), { value ->
                                parseScheduleDate(value)?.let { day -> endDate = day; error = null }
                            }, backdrop, visualConfig)
                        }
                    }
                    CreationPickerPage.STRUCTURE -> {
                        val split = PeriodDayPart.AFTERNOON in enabledParts
                        val canChange = source.canChangeStructure
                        SettingsGroup(backdrop = null, config = visualConfig, topSpacing = 0.dp) {
                            SettingsToggleRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_morning_afternoon_split), "", split, backdrop, enabled = canChange) {
                                changeParts(allocation.withSplitEnabled(it))
                            }
                            if (split) {
                                SettingsDivider()
                                SettingsToggleRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_enable_noon), "", PeriodDayPart.NOON in enabledParts, backdrop, enabled = canChange) {
                                    val part = PeriodDayPart.NOON
                                    changeParts(allocation.withEnabledParts(if (it) enabledParts + part else enabledParts - part))
                                }
                                SettingsDivider()
                                SettingsToggleRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_enable_evening), "", PeriodDayPart.EVENING in enabledParts, backdrop, enabled = canChange) {
                                    val part = PeriodDayPart.EVENING
                                    changeParts(allocation.withEnabledParts(if (it) enabledParts + part else enabledParts - part))
                                }
                            }
                            SettingsDivider()
                            SettingsPickerValueRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_counts), stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_total_periods, total), enabled = canChange, onClick = {
                                pendingCounts = counts
                                page = CreationPickerPage.COUNTS
                            })
                        }
                        if (!canChange || !targetConfig.hasSamePeriodTopology(config)) {
                            Text(
                                if (canChange) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_applies_all)
                                else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_non_contiguous),
                                modifier = Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    CreationPickerPage.TIMING -> {
                        SettingsGroup(backdrop = null, config = visualConfig, topSpacing = 0.dp) {
                            SettingsPickerValueRow(
                                stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_part_start), parts.joinToString(" · ") { timelineMinuteText(starts.getValue(it)) },
                                valueBelowTitle = parts.size > 2,
                                onClick = {
                                    pendingStarts = starts
                                    startsPickerMounted = true
                                    startsPickerVisible = true
                                },
                            )
                            SettingsDivider()
                            SettingsPickerValueRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_class_duration), stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, duration), onClick = {
                                pendingMinutes = duration
                                page = CreationPickerPage.DURATION
                            })
                            SettingsDivider()
                            SettingsPickerValueRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_break_duration), stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, gap), onClick = {
                                pendingMinutes = gap
                                page = CreationPickerPage.BREAK
                            })
                        }
                    }
                    CreationPickerPage.COUNTS -> PeriodQuickCountContent(parts, pendingCounts) { pendingCounts = it }
                    CreationPickerPage.DURATION -> PeriodQuickSingleWheel(
                        pendingMinutes, { pendingMinutes = it }, gap.coerceAtLeast(1)..300, { resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, it) }
                    )
                    CreationPickerPage.BREAK -> PeriodQuickSingleWheel(
                        pendingMinutes, { pendingMinutes = it }, 0..duration, { resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, it) }
                    )
                }
                error?.let {
                    Text(it, modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    ) {}
    // This picker owns an ordinary COUI window, independent of the wizard's input window.
    if (startsPickerMounted) {
        SleepDownPickerDialog(
            show = startsPickerVisible,
            title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_start_picker),
            onDismissRequest = { startsPickerVisible = false },
            onDismissFinished = { startsPickerMounted = false },
            config = visualConfig,
            contentPadding = CouiPickerFormPadding,
            actions = listOf(
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_back), LiquidAlertActionStyle.Cancel) { startsPickerVisible = false },
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_confirm), LiquidAlertActionStyle.Primary) {
                    starts = starts + constrainAutomaticPartStarts(prepared.config, template, pendingStarts)
                    startsPickerVisible = false
                },
            ),
        ) {
            PeriodQuickStartsContent(prepared.config, template, pendingStarts) {
                pendingStarts = pendingStarts + it
            }
        }
    }
}
