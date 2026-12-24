package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle

import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CenteredDialogContentTransition
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlInputDialog
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import java.time.LocalTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.CoursePeriodTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.matchingPeriodIndicesForCourseClock
import kotlin.math.max
import kotlinx.coroutines.flow.map
import top.yukonga.miuix.kmp.squircle.squircleSurface

internal sealed interface CourseEditorPickerRequest {
    val title: String

    data class Input(
        override val title: String,
        val field: CourseField,
        val initialValue: String,
        val onConfirm: (String) -> Unit,
    ) : CourseEditorPickerRequest

    data class Wheel(
        override val title: String,
        val labels: List<String>,
        val startIndex: Int,
        val endIndex: Int? = null,
        val onConfirm: (Int, Int?) -> Unit
    ) : CourseEditorPickerRequest

    data class Grid(
        override val title: String,
        val labels: List<String>,
        val selectedIndices: Set<Int>,
        val preferredColumns: Int,
        val presets: List<GridPreset> = emptyList(),
        val requireSelection: Boolean = false,
        val singleChoice: Boolean = false,
        val onConfirm: (Set<Int>) -> Unit
    ) : CourseEditorPickerRequest

    data class GridPreset(val label: String, val indices: Set<Int>)

    data class Period(
        override val title: String,
        val labels: List<String>,
        val startIndex: Int,
        val endIndex: Int,
        val endIndexUpperBound: Int,
        val customStartTime: String?,
        val customEndTime: String?,
        val regularStartTime: String?,
        val regularEndTime: String?,
        val periodIndices: List<Int>,
        val availablePeriodIndices: List<Int>,
        val customPeriodTimes: String?,
        val customTimeMatchesPeriods: Boolean = false,
        val minimumStartTime: LocalTime? = null,
        val onConfirmPeriods: (Int, Int) -> Unit,
        val onConfirmCustomTime: (String, String) -> Unit,
        val onConfirmLessonTimes: (List<CoursePeriodTime>) -> Unit
    ) : CourseEditorPickerRequest
}

private enum class CourseEditorTimeMode { Periods, Range, Lessons }

internal data class PeriodPickerSelectionBounds(
    val startIndex: Int,
    val endIndex: Int,
    val endIndexUpperBound: Int
)

internal fun boundedPeriodPickerSelection(
    startIndex: Int,
    endIndex: Int,
    requestedEndIndexUpperBound: Int,
    labelsLastIndex: Int
): PeriodPickerSelectionBounds {
    val safeLastIndex = labelsLastIndex.coerceAtLeast(0)
    val safeUpperBound = requestedEndIndexUpperBound.coerceIn(0, safeLastIndex)
    val safeStart = startIndex.coerceIn(0, safeUpperBound)
    return PeriodPickerSelectionBounds(
        startIndex = safeStart,
        endIndex = endIndex.coerceIn(safeStart, safeUpperBound),
        endIndexUpperBound = safeUpperBound
    )
}

@Composable
internal fun <T> DialogMultiGridSelector(
    field: CourseField,
    values: List<T>,
    selected: Set<T>,
    displayValue: String,
    preferredColumns: Int,
    onSelected: (Set<T>) -> Unit,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit,
    label: (T) -> String
) {
    val strings = LocalContext.current.resources
    if (values.isEmpty()) return
    val selectedIndices = values.indices.filterTo(linkedSetOf()) { values[it] in selected }
    CourseEditorCard(
        field = field,
        value = displayValue,
        onClick = {
            onOpenPicker(
                CourseEditorPickerRequest.Grid(
                    title = strings.getString(R.string.course_choose, strings.getString(field.label)),
                    labels = values.map(label),
                    selectedIndices = selectedIndices,
                    preferredColumns = preferredColumns,
                    onConfirm = { indices ->
                        onSelected(indices.sorted().mapTo(linkedSetOf()) { values[it] })
                    }
                )
            )
        }
    )
}

@Composable
internal fun DialogPeriodSelector(
    values: List<Int>,
    periods: List<PeriodEntity>,
    start: Int,
    end: Int,
    customStartTime: String?,
    customEndTime: String?,
    customPeriodTimes: String?,
    selectedPeriodIndices: List<Int>,
    onRangeSelected: (Int, Int) -> Unit,
    onCustomTimeSelected: (String, String) -> Unit,
    onLessonTimesSelected: (List<CoursePeriodTime>) -> Unit,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit,
    label: (Int) -> String
) {
    val strings = LocalContext.current.resources
    val safeValues = remember(values) { values.distinct().sorted().ifEmpty { listOf(1) } }
    val startIndex = safeValues.indexOf(start).takeIf { it >= 0 } ?: 0
    val endIndex = (safeValues.indexOf(end).takeIf { it >= 0 } ?: startIndex).coerceAtLeast(startIndex)
    val customRange = remember(customStartTime, customEndTime) {
        val parsedStart = customStartTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val parsedEnd = customEndTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (parsedStart != null && parsedEnd != null && parsedEnd.isAfter(parsedStart)) {
            parsedStart to parsedEnd
        } else {
            null
        }
    }
    // Imported exact clocks remain the saved source. Use the same display classification
    // as the timetable for every provider, including rows saved before this upgrade.
    val matchingIndices = remember(customStartTime, customEndTime, customPeriodTimes, selectedPeriodIndices, periods, safeValues) {
        matchingPeriodIndicesForCourseClock(customStartTime, customEndTime, customPeriodTimes,
            selectedPeriodIndices, periods).takeIf { indices -> indices.all { it in safeValues } }.orEmpty()
    }
    val displayStartIndex = matchingIndices.firstOrNull()?.let(safeValues::indexOf) ?: startIndex
    val displayEndIndex = matchingIndices.lastOrNull()?.let(safeValues::indexOf) ?: endIndex
    CourseEditorCard(
        field = CourseField.Period,
        value = customRange?.takeIf { matchingIndices.isEmpty() }?.let { (customStart, customEnd) -> "$customStart - $customEnd" }
            ?: if (matchingIndices.isEmpty() && (start !in safeValues || end !in safeValues)) strings.getString(R.string.course_choose_time)
            else if (displayStartIndex == displayEndIndex) label(safeValues[displayStartIndex])
            else strings.getString(R.string.course_range, safeValues[displayStartIndex], safeValues[displayEndIndex]),
        onClick = {
            onOpenPicker(
                CourseEditorPickerRequest.Period(
                    title = strings.getString(R.string.course_choose_period),
                    labels = safeValues.map(label),
                    startIndex = displayStartIndex,
                    endIndex = displayEndIndex,
                    endIndexUpperBound = safeValues.lastIndex,
                    customStartTime = customRange?.first?.toString(),
                    customEndTime = customRange?.second?.toString(),
                    regularStartTime = periods.firstOrNull { it.periodIndex == safeValues[displayStartIndex] }?.startTime,
                    regularEndTime = periods.firstOrNull { it.periodIndex == safeValues[displayEndIndex] }?.endTime,
                    periodIndices = selectedPeriodIndices.distinct().sorted(),
                    availablePeriodIndices = safeValues,
                    customPeriodTimes = customPeriodTimes,
                    customTimeMatchesPeriods = matchingIndices.isNotEmpty(),
                    minimumStartTime = courseClockOrigin(periods),
                    onConfirmPeriods = { selectedStart, selectedEnd ->
                        onRangeSelected(safeValues[selectedStart], safeValues[selectedEnd])
                    },
                    onConfirmCustomTime = onCustomTimeSelected,
                    onConfirmLessonTimes = onLessonTimesSelected
                )
            )
        }
    )
}

@Composable
internal fun <T> DialogSingleWheelSelector(
    field: CourseField,
    values: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit,
    label: (T) -> String
) {
    val strings = LocalContext.current.resources
    val safeValues = values.ifEmpty { return }
    val selectedIndex = safeValues.indexOf(selected).coerceAtLeast(0)
    CourseEditorCard(
        field = field,
        value = label(safeValues[selectedIndex]),
        onClick = {
            onOpenPicker(
                CourseEditorPickerRequest.Wheel(
                    title = strings.getString(R.string.course_choose, strings.getString(field.label)),
                    labels = safeValues.map(label),
                    startIndex = selectedIndex,
                    onConfirm = { index, _ -> onSelected(safeValues[index]) }
                )
            )
        }
    )
}

@Composable
internal fun CourseEditorPickerOverlay(
    show: Boolean,
    request: CourseEditorPickerRequest,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit
) {
    val strings = LocalContext.current.resources
    val input = request as? CourseEditorPickerRequest.Input
    if (input != null) {
        val initialText = input.initialValue
        ControlInputDialog(
            show = show,
            title = request.title,
            initialValue = initialText,
            dark = appUsesDarkTheme(config),
            placeholder = strings.getString(input.field.label),
            confirmEnabled = { text -> when (input.field) {
                CourseField.Name -> text.isNotBlank()
                CourseField.Credit -> isValidCourseCredit(text)
                else -> true
            } },
            feedback = { text -> when {
                input.field == CourseField.Name && text.isBlank() && initialText.isNotEmpty() ->
                    strings.getString(R.string.course_name_empty)
                input.field == CourseField.Credit && text.isNotBlank() && !isValidCourseCredit(text) ->
                    strings.getString(R.string.course_credit_invalid)
                else -> null
            } },
            onDismiss = onDismiss,
            onDismissFinished = onDismissFinished,
            onConfirm = input.onConfirm,
        )
        return
    }
    // This picker owns its theme-tinted sheet, so its foreground follows that surface instead of
    // the wallpaper sampled by the page below it.
    val dark = appUsesDarkTheme(config)
    val coui = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val pickerContentColor = if (dark) ComposeColor.White else ComposeColor(0xFF111111)
    val wheelRequest = request as? CourseEditorPickerRequest.Wheel
    val gridRequest = request as? CourseEditorPickerRequest.Grid
    val periodRequest = request as? CourseEditorPickerRequest.Period
    val periodBounds = remember(periodRequest) {
        periodRequest?.let {
            boundedPeriodPickerSelection(
                startIndex = it.startIndex,
                endIndex = it.endIndex,
                requestedEndIndexUpperBound = it.endIndexUpperBound,
                labelsLastIndex = it.labels.lastIndex
            )
        }
    }
    var startIndex by remember(request) {
        mutableIntStateOf(
            wheelRequest?.startIndex?.coerceIn(wheelRequest.labels.indices)
                ?: periodBounds?.startIndex
                ?: 0
        )
    }
    var endIndex by remember(request) {
        mutableIntStateOf(
            wheelRequest?.let {
                (it.endIndex ?: it.startIndex).coerceIn(it.labels.indices).coerceAtLeast(startIndex)
            } ?: periodBounds?.endIndex
                ?: 0
        )
    }
    var selectedIndices by remember(request) {
        mutableStateOf(gridRequest?.selectedIndices.orEmpty())
    }
    var timeMode by remember(request) {
        mutableStateOf(when {
            periodRequest?.customTimeMatchesPeriods == true -> CourseEditorTimeMode.Periods
            !periodRequest?.customPeriodTimes.isNullOrBlank() &&
                parseCoursePeriodTimes(periodRequest.customPeriodTimes).map { it.index } == periodRequest.periodIndices -> CourseEditorTimeMode.Lessons
            periodRequest?.customStartTime != null && periodRequest.customEndTime != null -> CourseEditorTimeMode.Range
            else -> CourseEditorTimeMode.Periods
        })
    }
    val initialCustomStart = remember(request) {
        (periodRequest?.customStartTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: periodRequest?.regularStartTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: LocalTime.of(8, 0)).let { maxOf(it, periodRequest?.minimumStartTime ?: LocalTime.MIN) }
    }
    val initialCustomEnd = remember(request) {
        periodRequest?.customEndTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: periodRequest?.regularEndTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: initialCustomStart.plusMinutes(45)
    }
    var startHour by remember(request) { mutableIntStateOf(initialCustomStart.hour) }
    var startMinute by remember(request) { mutableIntStateOf(initialCustomStart.minute) }
    var endHour by remember(request) { mutableIntStateOf(initialCustomEnd.hour) }
    var endMinute by remember(request) { mutableIntStateOf(initialCustomEnd.minute) }
    var lessonClock by remember(request) { mutableStateOf(initialCourseLessonClockDraft(
        initialCustomStart, periodRequest?.periodIndices.orEmpty(), periodRequest?.customPeriodTimes
    )) }
    var timeError by remember(request) { mutableStateOf<String?>(null) }
    SleepDownPickerDialog(
        show = show,
        title = request.title,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        config = config,
        contentPadding = if (request is CourseEditorPickerRequest.Wheel) PaddingValues(0.dp)
            else com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding,
        actions = listOf(
            LiquidAlertAction(strings.getString(R.string.action_cancel),
                LiquidAlertActionStyle.Cancel, enabled = true,
                dismissOnClick = false, onClick = action@{
                    onDismiss()
                }),
            LiquidAlertAction(strings.getString(R.string.action_ok),
                LiquidAlertActionStyle.Primary,
                enabled = gridRequest?.requireSelection != true || selectedIndices.isNotEmpty(),
                dismissOnClick = false, onClick = action@{
                    when (request) {
                        is CourseEditorPickerRequest.Input -> return@action
                        is CourseEditorPickerRequest.Wheel -> request.onConfirm(
                            startIndex,
                            endIndex.takeIf { request.endIndex != null }
                        )
                        is CourseEditorPickerRequest.Grid -> request.onConfirm(selectedIndices)
                        is CourseEditorPickerRequest.Period -> {
                            if (timeMode == CourseEditorTimeMode.Lessons) {
                                val times = try { lessonClock.times(request.periodIndices, request.availablePeriodIndices) }
                                catch (error: IllegalArgumentException) {
                                    timeError = error.message
                                    return@action
                                }
                                customCourseStartError(times.first().start.toString(), encodeCoursePeriodTimes(times), request.minimumStartTime)?.let {
                                    timeError = it
                                    return@action
                                }
                                request.onConfirmLessonTimes(times)
                            } else if (timeMode == CourseEditorTimeMode.Range) {
                                val start = LocalTime.of(startHour, startMinute)
                                val end = LocalTime.of(endHour, endMinute)
                                customCourseStartError(start.toString(), null, request.minimumStartTime)?.let {
                                    timeError = it
                                    return@action
                                }
                                if (!end.isAfter(start)) {
                                    timeError = strings.getString(R.string.course_time_order)
                                    return@action
                                }
                                if (start != initialCustomStart || end != initialCustomEnd || request.customStartTime == null || !request.customPeriodTimes.isNullOrBlank()) {
                                    request.onConfirmCustomTime(start.toString(), end.toString())
                                }
                            } else {
                                // Merely opening/confirming a matching imported clock must not
                                // erase its original campus/building time or source numbering.
                                if (!request.customTimeMatchesPeriods || startIndex != request.startIndex || endIndex != request.endIndex) {
                                    request.onConfirmPeriods(startIndex, endIndex)
                                }
                            }
                        }
                    }
                    onDismiss()
                })
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides pickerContentColor) {
        Column(
            modifier = Modifier.wrapContentHeight().then(if (coui) Modifier else Modifier.padding(2.dp)),
            verticalArrangement = Arrangement.spacedBy(
                SleepDownDesignTokens.QuickSheet.PickerContentSpacing
            )
        ) {
            if (periodRequest != null) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    com.xiaomanjun.sleepdownschedule.ui.settings.LiquidOptionTabs(
                        selectedIndex = timeMode.ordinal,
                        labels = listOf(strings.getString(R.string.course_by_period), strings.getString(R.string.course_custom_time), strings.getString(R.string.course_by_lesson)),
                        backdrop = backdrop, config = config, width = maxWidth,
                        followAppTheme = true
                    ) { index ->
                        timeMode = CourseEditorTimeMode.entries[index]
                        timeError = null
                    }
                }
            }
            CenteredDialogContentTransition(
                targetState = timeMode,
                modifier = Modifier.fillMaxWidth(),
                label = "course-editor-picker-style"
            ) { displayedTimeMode ->
            if (wheelRequest != null) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.15f
                    val pickerTextStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title1.copy(
                        color = pickerContentColor,
                        fontSize = if (compact) 23.sp else 28.sp
                    )
                    val pickerColors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                        selectedTextColor = pickerContentColor,
                        unselectedTextColor = pickerContentColor.copy(alpha = 0.34f),
                        disabledSelectedTextColor = pickerContentColor.copy(alpha = 0.55f),
                        disabledUnselectedTextColor = pickerContentColor.copy(alpha = 0.22f)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)) {
                        com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                            value = startIndex,
                            onValueChange = {
                                startIndex = it
                                if (wheelRequest.endIndex != null && endIndex < it) endIndex = it
                            },
                            range = if (wheelRequest.endIndex != null) 0..endIndex else wheelRequest.labels.indices,
                            visibleItemCount = 3,
                            label = { wheelRequest.labels[it] },
                            colors = pickerColors,
                            textStyle = pickerTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        if (wheelRequest.endIndex != null) {
                            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                                value = endIndex,
                                onValueChange = { endIndex = it },
                                range = startIndex..wheelRequest.labels.lastIndex,
                                visibleItemCount = 3,
                                label = { wheelRequest.labels[it] },
                                colors = pickerColors,
                                textStyle = pickerTextStyle,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else if (periodRequest != null) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.10f
                    val pickerTextStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title1.copy(
                        color = pickerContentColor,
                        fontSize = if (compact) 19.sp else 24.sp
                    )
                    val pickerColors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                        selectedTextColor = pickerContentColor,
                        unselectedTextColor = pickerContentColor.copy(alpha = 0.34f),
                        disabledSelectedTextColor = pickerContentColor.copy(alpha = 0.55f),
                        disabledUnselectedTextColor = pickerContentColor.copy(alpha = 0.22f)
                    )
                    if (displayedTimeMode == CourseEditorTimeMode.Lessons) {
                        CourseLessonClockPicker(lessonClock, periodRequest.periodIndices, periodRequest.availablePeriodIndices, periodRequest.minimumStartTime, backdrop,
                            config) {
                            lessonClock = it
                            timeError = null
                        }
                    } else if (displayedTimeMode == CourseEditorTimeMode.Range) {
                        if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) {
                            Column {
                                Text(strings.getString(R.string.course_start), color = pickerContentColor)
                                val minimum = periodRequest.minimumStartTime?.let { it.hour * 60 + it.minute } ?: 0
                                com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTimePickerContent(
                                    startHour * 60 + startMinute, minimum..1439) {
                                    startHour = it / 60; startMinute = it % 60; timeError = null
                                }
                                Text(strings.getString(R.string.course_end), color = pickerContentColor)
                                com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTimePickerContent(
                                    endHour * 60 + endMinute, 0..1439) {
                                    endHour = it / 60; endMinute = it % 60; timeError = null
                                }
                            }
                        } else Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(strings.getString(R.string.course_start), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = pickerContentColor.copy(alpha = 0.62f))
                                Text(strings.getString(R.string.course_end), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = pickerContentColor.copy(alpha = 0.62f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
                            ) {
                            listOf(
                                Triple(startHour, (periodRequest.minimumStartTime?.hour ?: 0)..23, { value: Int ->
                                    startHour = value
                                    if (value == periodRequest.minimumStartTime?.hour) startMinute = maxOf(startMinute, periodRequest.minimumStartTime?.minute ?: 0)
                                    timeError = null }),
                                Triple(startMinute, (if (startHour == periodRequest.minimumStartTime?.hour) periodRequest.minimumStartTime?.minute ?: 0 else 0)..59,
                                    { value: Int -> startMinute = value; timeError = null }),
                                Triple(endHour, 0..23, { value: Int -> endHour = value; timeError = null }),
                                Triple(endMinute, 0..59, { value: Int -> endMinute = value; timeError = null })
                            ).forEachIndexed { index, (value, range, onValueChange) ->
                                com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                                    value = value,
                                    onValueChange = onValueChange,
                                    range = range,
                                    visibleItemCount = 3,
                                    label = { it.toString().padStart(2, '0') + if (index % 2 == 0) strings.getString(R.string.course_hour) else strings.getString(R.string.course_minute) },
                                    wrapAround = index % 2 == 1,
                                    colors = pickerColors,
                                    textStyle = pickerTextStyle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)
                        ) {
                            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                                value = startIndex,
                                onValueChange = {
                                    startIndex = it
                                    if (endIndex < it) endIndex = it
                                },
                                range = 0..endIndex,
                                visibleItemCount = 3,
                                label = { periodRequest.labels[it] },
                                colors = pickerColors,
                                textStyle = pickerTextStyle,
                                modifier = Modifier.weight(1f)
                            )
                            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                                value = endIndex,
                                onValueChange = { endIndex = it },
                                range = startIndex..(periodBounds?.endIndexUpperBound
                                    ?: periodRequest.labels.lastIndex),
                                visibleItemCount = 3,
                                label = { periodRequest.labels[it] },
                                colors = pickerColors,
                                textStyle = pickerTextStyle,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                timeError?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            } else if (gridRequest != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (gridRequest.presets.isNotEmpty()) {
                        val selectedPreset = gridRequest.presets.firstOrNull { it.indices == selectedIndices }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            gridRequest.presets.forEach { preset ->
                                CourseEditorSelectionCell(
                                    label = preset.label,
                                    selected = selectedPreset == preset,
                                    contentColor = pickerContentColor,
                                    dark = dark,
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    onClick = { selectedIndices = preset.indices },
                                )
                            }
                        }
                    }
                    CourseEditorSelectionGrid(
                        labels = gridRequest.labels,
                        selectedIndices = selectedIndices,
                        preferredColumns = gridRequest.preferredColumns,
                        singleChoice = gridRequest.singleChoice,
                        contentColor = pickerContentColor,
                        dark = dark,
                        onSelectionChange = { selectedIndices = it }
                    )
                }
            }
            }

        }
        }
    }
}

@Composable
private fun CourseEditorSelectionGrid(
    labels: List<String>,
    selectedIndices: Set<Int>,
    preferredColumns: Int,
    singleChoice: Boolean,
    contentColor: ComposeColor,
    dark: Boolean,
    onSelectionChange: (Set<Int>) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestSelection by rememberUpdatedState(selectedIndices)
    val latestOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val density = LocalDensity.current
    val coui = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val gap = if (coui && preferredColumns >= 7) 4.dp else 8.dp
    val cellHeight = if (coui) com.itos.coui.dialog.CouiDialogDefaults.buttonHeight * density.fontScale.coerceAtLeast(1f) else 48.dp
    BoxWithConstraints(Modifier.fillMaxWidth().wrapContentHeight()) {
        val minimumCellWidth = if (preferredColumns >= 7)
            (if (coui) 36.dp * density.fontScale.coerceAtLeast(1f) else 38.dp) else 50.dp
        val columns = minOf(
            preferredColumns.coerceAtLeast(1),
            maxOf(3, ((maxWidth + gap) / (minimumCellWidth + gap)).toInt())
        )
        val rowCount = (labels.size + columns - 1) / columns
        val gridHeight = cellHeight * rowCount + gap * (rowCount - 1).coerceAtLeast(0)
        val gapPx = with(density) { gap.toPx() }
        val cellHeightPx = with(density) { cellHeight.toPx() }

        fun toggle(index: Int) {
            val next = if (singleChoice) setOf(index) else latestSelection.toMutableSet().apply {
                if (!add(index)) remove(index)
            }
            latestOnSelectionChange(next)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(gridHeight)
                .pointerInput(labels, columns, gapPx, cellHeightPx, singleChoice) {
                    var gestureSelection = mutableSetOf<Int>()
                    var selectMode = true
                    var lastIndex = -1

                    fun indexAt(position: Offset): Int? {
                        if (position.x < 0f || position.y < 0f) return null
                        val cellWidth = (size.width - gapPx * (columns - 1)) / columns
                        val columnStride = cellWidth + gapPx
                        val rowStride = cellHeightPx + gapPx
                        val column = (position.x / columnStride).toInt()
                        val row = (position.y / rowStride).toInt()
                        if (column !in 0 until columns || row !in 0 until rowCount) return null
                        if (position.x - column * columnStride > cellWidth) return null
                        if (position.y - row * rowStride > cellHeightPx) return null
                        return (row * columns + column).takeIf(labels.indices::contains)
                    }

                    fun applyDragIndex(index: Int) {
                        if (index == lastIndex) return
                        lastIndex = index
                        if (singleChoice) return toggle(index)
                        if (selectMode) gestureSelection.add(index) else gestureSelection.remove(index)
                        latestOnSelectionChange(gestureSelection.toSet())
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    detectDragGestures(
                        onDragStart = { position ->
                            gestureSelection = latestSelection.toMutableSet()
                            lastIndex = -1
                            indexAt(position)?.let { index ->
                                selectMode = index !in gestureSelection
                                applyDragIndex(index)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            indexAt(change.position)?.let(::applyDragIndex)
                        }
                    )
                }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                labels.chunked(columns).forEachIndexed { rowIndex, rowLabels ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        rowLabels.forEachIndexed { columnIndex, label ->
                            val index = rowIndex * columns + columnIndex
                            val selected = index in selectedIndices
                            CourseEditorSelectionCell(
                                label = label,
                                selected = selected,
                                contentColor = contentColor,
                                dark = dark,
                                modifier = Modifier.weight(1f).height(cellHeight),
                                onClick = { toggle(index) }
                            )
                        }
                        repeat(columns - rowLabels.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseEditorSelectionCell(
    label: String,
    selected: Boolean,
    contentColor: ComposeColor,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val baseColor = when {
        selected -> MaterialTheme.colorScheme.primary
        dark -> ComposeColor.White.copy(alpha = 0.12f)
        else -> ComposeColor.Black.copy(alpha = 0.07f)
    }
    val pressedColor = baseColor.copy(
        red = baseColor.red * 0.78f,
        green = baseColor.green * 0.78f,
        blue = baseColor.blue * 0.78f
    )
    val surfaceColor by animateColorAsState(
        targetValue = if (pressed) pressedColor else baseColor,
        animationSpec = tween(durationMillis = if (pressed) 70 else 150),
        label = "course-editor-cell-press"
    )
    Box(
        modifier = modifier
            .squircleSurface(color = surfaceColor, cornerRadius = 12.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else contentColor.copy(alpha = 0.78f),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
