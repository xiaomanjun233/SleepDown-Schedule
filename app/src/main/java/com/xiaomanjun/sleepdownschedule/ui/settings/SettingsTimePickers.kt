package com.xiaomanjun.sleepdownschedule.ui.settings

import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import com.itos.coui.picker.WheelPicker
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.couiPickerSelectionLines
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.LastMinuteOfDay
import com.xiaomanjun.sleepdownschedule.PeriodTimePickerBounds
import com.xiaomanjun.sleepdownschedule.PeriodTimeSelection
import com.xiaomanjun.sleepdownschedule.PeriodTimeSelectionAnchor
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.constrainPeriodTimeSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.domain.schedule.constrainPeriodTimeSelection
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleTime
import com.xiaomanjun.sleepdownschedule.formatScheduleDate
import com.xiaomanjun.sleepdownschedule.parseScheduleDate
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

fun showNativeDatePicker(context: Context, currentValue: String, onPicked: (String) -> Unit) {
    val date = parseScheduleDate(currentValue) ?: LocalDate.now()
    DatePickerDialog(
        context,
        { _, year, month, day ->
            onPicked(formatScheduleDate(LocalDate.of(year, month + 1, day)))
        },
        date.year,
        date.monthValue - 1,
        date.dayOfMonth
    ).show()
}

fun showNativeTimePicker(context: Context, currentValue: String, onPicked: (String) -> Unit) {
    val time = runCatching { parseScheduleTime(currentValue) }.getOrNull() ?: java.time.LocalTime.of(8, 0)
    TimePickerDialog(
        context,
        { _, hour, minute ->
            onPicked("%02d:%02d".format(hour, minute))
        },
        time.hour,
        time.minute,
        true
    ).show()
}

@Composable
fun SettingsWeekCountPickerRow(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    config: ScheduleConfigEntity,
    enabled: Boolean = true,
    compact: Boolean = false,
    range: IntRange = 1..60,
) {
    val strings = LocalContext.current.resources
    val bounded = value.coerceIn(range)
    var showPicker by remember { mutableStateOf(false) }
    var pickerWeeks by remember(bounded, showPicker) { mutableIntStateOf(bounded) }
    SettingsPickerValueRow(
        title = title,
        value = strings.getString(R.string.schedule_weeks_value, bounded),
        enabled = enabled,
        compact = compact,
        onClick = { showPicker = true }
    )
    SleepDownPickerDialog(
        show = showPicker,
        title = title,
        onDismissRequest = { showPicker = false },
        config = config,
        actions = listOf(
            LiquidAlertAction(
                strings.getString(R.string.action_cancel),
                LiquidAlertActionStyle.Cancel,
                enabled = true,
                dismissOnClick = false,
                onClick = action@{ showPicker = false }
            ),
            LiquidAlertAction(
                strings.getString(R.string.action_ok),
                LiquidAlertActionStyle.Primary,
                enabled = true,
                dismissOnClick = false,
                onClick = action@{
                    onValueChange(pickerWeeks.coerceIn(range))
                    showPicker = false
                }
            )
        )
    ) {
        val pickerContentColor = LocalContentColor.current
        SettingsNumberPicker(
            value = pickerWeeks.coerceIn(range),
            onValueChange = { pickerWeeks = it },
            range = range,
            visibleItemCount = 3,
            label = { strings.getString(R.string.schedule_weeks_value, it) },
            colors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                selectedTextColor = pickerContentColor,
                unselectedTextColor = pickerContentColor.copy(alpha = 0.34f),
                disabledSelectedTextColor = pickerContentColor.copy(alpha = 0.55f),
                disabledUnselectedTextColor = pickerContentColor.copy(alpha = 0.22f)
            ),
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                color = pickerContentColor,
                fontSize = 27.sp
            ),
            itemHeight = 46.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls)
                        CouiPickerDefaults.height + CouiPickerDefaults.padding * 2
                    else 138.dp
                )
        )
    }
}

@Composable
fun SettingsDatePickerRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    enabled: Boolean = true,
    yearRange: IntRange = 2000..2100,
    initialDate: LocalDate? = null,
) {
    val strings = LocalContext.current.resources
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    var showPicker by remember { mutableStateOf(false) }
    val pickerDate = remember(value, showPicker, initialDate) {
        initialDate ?: parseScheduleDate(value) ?: LocalDate.now()
    }
    var pickerYear by remember(pickerDate, showPicker) { mutableIntStateOf(pickerDate.year) }
    var pickerMonth by remember(pickerDate, showPicker) { mutableIntStateOf(pickerDate.monthValue) }
    var pickerDay by remember(pickerDate, showPicker) { mutableIntStateOf(pickerDate.dayOfMonth) }
    SettingsPickerValueRow(
        title = title,
        value = value,
        enabled = enabled,
        onClick = { showPicker = true }
    )
    SleepDownPickerDialog(
        show = showPicker,
        title = if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) "" else strings.getString(R.string.settings_detail_select_date),
        onDismissRequest = { showPicker = false },
        config = config,
        actions = listOf(
            LiquidAlertAction(strings.getString(R.string.action_cancel),
                LiquidAlertActionStyle.Cancel, enabled = true,
                dismissOnClick = false, onClick = action@{
                    showPicker = false
                }),
            LiquidAlertAction(strings.getString(R.string.action_ok),
                LiquidAlertActionStyle.Primary, enabled = true,
                dismissOnClick = false, onClick = action@{
                    val maxDay = java.time.YearMonth.of(pickerYear, pickerMonth).lengthOfMonth()
                    onValueChange(formatScheduleDate(LocalDate.of(pickerYear, pickerMonth, pickerDay.coerceAtMost(maxDay))))
                    showPicker = false
                })
        )
    ) {
        SettingsDatePickerContent(
            year = pickerYear, month = pickerMonth, day = pickerDay,
            onYearChange = { pickerYear = it }, onMonthChange = { pickerMonth = it },
            onDayChange = { pickerDay = it }, yearRange = yearRange
        )

    }
}

/**
 * Shared date selection content for settings rows and dialogs.
 */
@Composable
internal fun SettingsDatePickerContent(
    year: Int,
    month: Int,
    day: Int,
    onYearChange: (Int) -> Unit,
    onMonthChange: (Int) -> Unit,
    onDayChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    yearRange: IntRange = 2000..2100
) {
    val strings = LocalContext.current.resources
    val maxDay = java.time.YearMonth.of(year, month).lengthOfMonth()
    if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val calendarResources = remember(context, configuration) {
            val chinese = Configuration(configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
            context.createConfigurationContext(chinese).resources
        }
        // The calendar reads its date formats and accessibility labels from separate locals.
        CompositionLocalProvider(
            LocalConfiguration provides calendarResources.configuration,
            LocalResources provides calendarResources,
        ) {
            com.itos.coui.picker.CalendarPicker(
                modifier = modifier.fillMaxWidth(),
                value = LocalDate.of(year, month, day.coerceIn(1, maxDay)),
                minDate = LocalDate.of(yearRange.first, 1, 1),
                maxDate = LocalDate.of(yearRange.last, 12, 31),
                dark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
                accent = MaterialTheme.colorScheme.primary,
                onValueChange = { date ->
                    onYearChange(date.year)
                    onMonthChange(date.monthValue)
                    onDayChange(date.dayOfMonth)
                },
            )
        }
        return
    }
    LaunchedEffect(maxDay) {
        if (day > maxDay) onDayChange(maxDay)
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        // NumberPicker defaults to MIUIX title1. Three equal columns make a four digit year
        // ellipsize on narrow dialogs or when display/font scaling is raised. Keep the picker
        // readable without changing the dialog width: reserve more width for the year and cap
        // only this dense numeric control's effective size at the extreme DPI combinations.
        val compactPicker = maxWidth < 300.dp || fontScale > 1.12f
        val pickerTextStyle = MaterialTheme.typography.headlineSmall.copy(
            fontSize = when {
                maxWidth < 270.dp || fontScale > 1.32f -> 21.sp
                compactPicker -> 24.sp
                else -> 28.sp
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compactPicker) 4.dp else 8.dp)
        ) {
            SettingsNumberPicker(
                value = year,
                onValueChange = onYearChange,
                range = yearRange,
                visibleItemCount = 3,
                label = { if (strings.configuration.locales[0]?.language == "en") "$it" else "${it}年" },
                textStyle = pickerTextStyle,
                modifier = Modifier.weight(if (compactPicker) 1.65f else 1.5f)
            )
            SettingsNumberPicker(
                value = month,
                onValueChange = onMonthChange,
                range = 1..12,
                visibleItemCount = 3,
                label = { if (strings.configuration.locales[0]?.language == "en") "$it" else "${it}月" },
                textStyle = pickerTextStyle,
                modifier = Modifier.weight(1f)
            )
            SettingsNumberPicker(
                value = day.coerceAtMost(maxDay),
                onValueChange = onDayChange,
                range = 1..maxDay,
                visibleItemCount = 3,
                label = { if (strings.configuration.locales[0]?.language == "en") "$it" else "${it}日" },
                textStyle = pickerTextStyle,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun SettingsTimePickerRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    enabled: Boolean = true,
    minimumMinute: Int = 0,
    maximumMinute: Int = LastMinuteOfDay
) {
    val strings = LocalContext.current.resources
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    var showPicker by remember { mutableStateOf(false) }
    val initialTime = remember(value, showPicker) {
        runCatching { parseScheduleTime(value) }.getOrNull()
            ?: java.time.LocalTime.of(8, 0)
    }
    var pickerHour by remember(initialTime, showPicker) { mutableIntStateOf(initialTime.hour) }
    var pickerMinute by remember(initialTime, showPicker) { mutableIntStateOf(initialTime.minute) }
    val safeMinimum = minimumMinute.coerceIn(0, LastMinuteOfDay)
    val safeMaximum = maximumMinute.coerceIn(safeMinimum, LastMinuteOfDay)
    val selectedMinute = (pickerHour * 60 + pickerMinute).coerceIn(safeMinimum, safeMaximum)
    val selectedHour = selectedMinute / 60
    val allowedMinuteRange = minuteRangeForHour(selectedHour, safeMinimum, safeMaximum)
    SettingsPickerValueRow(title = title, value = value, enabled = enabled, onClick = { showPicker = true })
    SleepDownPickerDialog(
        show = showPicker,
        title = strings.getString(R.string.settings_detail_select_time),
        onDismissRequest = { showPicker = false },
        config = config,
        actions = listOf(
            LiquidAlertAction(strings.getString(R.string.action_cancel),
                LiquidAlertActionStyle.Cancel, enabled = true,
                dismissOnClick = false, onClick = action@{
                    showPicker = false
                }),
            LiquidAlertAction(strings.getString(R.string.action_ok),
                LiquidAlertActionStyle.Primary, enabled = true,
                dismissOnClick = false, onClick = action@{
                    onValueChange("%02d:%02d".format(selectedMinute / 60, selectedMinute % 60))
                    showPicker = false
                })
        )
    ) {
            SettingsTimePickerContent(selectedMinute, safeMinimum..safeMaximum) {
                pickerHour = it / 60
                pickerMinute = it % 60
            }

    }
}

@Composable
internal fun SettingsMinutePickerRow(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    enabled: Boolean = true,
    range: IntRange = 0..180,
    pickerTitle: String = ""
) {
    val strings = LocalContext.current.resources
    val popupBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    var showPicker by remember { mutableStateOf(false) }
    val safeValue = value.coerceIn(range)
    var pickerValue by remember(safeValue, showPicker) { mutableIntStateOf(safeValue) }
    SettingsPickerValueRow(
        title = title,
        value = strings.getString(R.string.duration_minutes, safeValue),
        enabled = enabled,
        onClick = { showPicker = true }
    )
    SleepDownPickerDialog(
        show = showPicker,
        title = pickerTitle.ifBlank { strings.getString(R.string.settings_detail_select_advance_time) },
        onDismissRequest = { showPicker = false },
        config = config,
        actions = listOf(
            LiquidAlertAction(strings.getString(R.string.action_cancel),
                LiquidAlertActionStyle.Cancel, enabled = true,
                dismissOnClick = false, onClick = action@{
                    showPicker = false
                }),
            LiquidAlertAction(strings.getString(R.string.action_ok),
                LiquidAlertActionStyle.Primary, enabled = true,
                dismissOnClick = false, onClick = action@{
                    onValueChange(pickerValue)
                    showPicker = false
                })
        )
    ) {
        SettingsMinutePickerContent(pickerValue, { pickerValue = it }, range)

    }
}

/** Shared by settings rows and the period editor; typography and wheel geometry stay identical. */
@Composable
internal fun SettingsTimePickerContent(
    value: Int, range: IntRange, modifier: Modifier = Modifier, onValueChange: (Int) -> Unit
) {
    val strings = LocalContext.current.resources
    val safeMinimum = range.first.coerceIn(0, LastMinuteOfDay)
    val safeMaximum = range.last.coerceIn(safeMinimum, LastMinuteOfDay)
    val selectedMinute = value.coerceIn(safeMinimum, safeMaximum)
    val selectedHour = selectedMinute / 60
    val allowedMinuteRange = minuteRangeForHour(selectedHour, safeMinimum, safeMaximum)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
                if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) {
                    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
                    // DemoTimePicker 的 62dp 数字列、共享选中线与 12dp 上下留白；范围仍由业务约束。
                    Row(Modifier.fillMaxWidth().couiPickerSelectionLines(MaterialTheme.colorScheme.outlineVariant, 16.dp)
                        .padding(vertical = CouiPickerDefaults.padding),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        WheelPicker(Modifier.width(CouiPickerDefaults.columnWidth), value = selectedHour,
                            onValueChange = { hour -> onValueChange(hour * 60 +
                                (selectedMinute % 60).coerceIn(minuteRangeForHour(hour, safeMinimum, safeMaximum))) },
                            valueRange = (safeMinimum / 60)..(safeMaximum / 60), label = strings.getString(R.string.settings_detail_hour), dark = dark)
                        WheelPicker(Modifier.width(CouiPickerDefaults.columnWidth), value = selectedMinute % 60,
                            onValueChange = { onValueChange(selectedHour * 60 + it) }, valueRange = allowedMinuteRange,
                            label = strings.getString(R.string.settings_detail_minute), dark = dark, wrap = allowedMinuteRange == 0..59,
                            repeatIntervalMillis = 100, formatter = { "%02d".format(it) })
                    }
                    return@BoxWithConstraints
                }
                val pickerContentColor = LocalContentColor.current
                val compact = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.15f
                val pickerTextStyle = MaterialTheme.typography.headlineSmall.copy(
                    color = pickerContentColor,
                    fontSize = if (compact) 23.sp else 28.sp
                )
                val pickerColors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                    selectedTextColor = pickerContentColor,
                    unselectedTextColor = pickerContentColor.copy(alpha = 0.34f),
                    disabledSelectedTextColor = pickerContentColor.copy(alpha = 0.55f),
                    disabledUnselectedTextColor = pickerContentColor.copy(alpha = 0.22f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)
                ) {
                    SettingsNumberPicker(
                        value = selectedHour,
                        onValueChange = { hour ->
                            val minute = (selectedMinute % 60).coerceIn(minuteRangeForHour(hour, safeMinimum, safeMaximum))
                            onValueChange(hour * 60 + minute)
                        },
                        range = (safeMinimum / 60)..(safeMaximum / 60),
                        visibleItemCount = 3,
                        label = { strings.getString(R.string.settings_detail_hour_short, it) },
                        colors = pickerColors,
                        textStyle = pickerTextStyle,
                        modifier = Modifier.weight(1f)
                    )
                    SettingsNumberPicker(
                        value = selectedMinute % 60,
                        onValueChange = { onValueChange(selectedHour * 60 + it) },
                        range = allowedMinuteRange,
                        wrapAround = allowedMinuteRange == 0..59,
                        visibleItemCount = 3,
                        label = { strings.getString(R.string.settings_detail_minute_short, it) },
                        colors = pickerColors,
                        textStyle = pickerTextStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
}

@Composable
internal fun SettingsMinutePickerContent(
    value: Int, onValueChange: (Int) -> Unit, range: IntRange, modifier: Modifier = Modifier
) {
        val strings = LocalContext.current.resources
        val pickerContentColor = LocalContentColor.current
        SettingsNumberPicker(
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            range = range,
            visibleItemCount = 3,
            label = { strings.getString(R.string.duration_minutes, it) },
            colors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                selectedTextColor = pickerContentColor,
                unselectedTextColor = pickerContentColor.copy(alpha = 0.34f),
                disabledSelectedTextColor = pickerContentColor.copy(alpha = 0.55f),
                disabledUnselectedTextColor = pickerContentColor.copy(alpha = 0.22f)
            ),
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                color = pickerContentColor,
                fontSize = 28.sp
            ),
            modifier = modifier.fillMaxWidth()
        )
}

private fun minuteRangeForHour(hour: Int, minimumMinute: Int, maximumMinute: Int): IntRange {
    val lower = if (hour == minimumMinute / 60) minimumMinute % 60 else 0
    val upper = if (hour == maximumMinute / 60) maximumMinute % 60 else 59
    return lower.coerceAtMost(upper)..upper
}

@Composable
internal fun ConstrainedPeriodTimePickers(
    startMinute: Int,
    endMinute: Int,
    bounds: PeriodTimePickerBounds,
    onSelectionChange: (PeriodTimeSelection) -> Unit,
    textStyle: TextStyle,
    showSectionLabels: Boolean,
    modifier: Modifier = Modifier,
    minimumDurationMinutes: Int = 1
) {
    val foreground = LocalContentColor.current
    val strings = LocalContext.current.resources
    val pickerColors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
        selectedTextColor = foreground,
        unselectedTextColor = foreground.copy(alpha = 0.34f),
        disabledSelectedTextColor = foreground.copy(alpha = 0.55f),
        disabledUnselectedTextColor = foreground.copy(alpha = 0.22f)
    )
    val duration = minimumDurationMinutes.coerceIn(1, (bounds.maximumEndMinute - bounds.minimumStartMinute).coerceAtLeast(1))
    val selection = constrainPeriodTimeSelection(startMinute, endMinute, bounds, minimumDurationMinutes = duration)
    LaunchedEffect(selection, startMinute, endMinute) {
        if (selection.startMinute != startMinute || selection.endMinute != endMinute) {
            onSelectionChange(selection)
        }
    }
    val latestStart = selection.endMinute - duration
    val earliestEnd = selection.startMinute + duration
    val startHour = selection.startMinute / 60
    val endHour = selection.endMinute / 60
    val startMinuteRange = minuteRangeForHour(startHour, bounds.minimumStartMinute, latestStart)
    val endMinuteRange = minuteRangeForHour(endHour, earliestEnd, bounds.maximumEndMinute)

    fun updateStart(candidate: Int) {
        onSelectionChange(
            constrainPeriodTimeSelection(
                candidate,
                selection.endMinute,
                bounds,
                PeriodTimeSelectionAnchor.START,
                minimumDurationMinutes = duration
            )
        )
    }

    fun updateEnd(candidate: Int) {
        onSelectionChange(
            constrainPeriodTimeSelection(
                selection.startMinute,
                candidate,
                bounds,
                PeriodTimeSelectionAnchor.END,
                minimumDurationMinutes = duration
            )
        )
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (showSectionLabels) 14.dp else 4.dp)) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showSectionLabels) {
                Text(strings.getString(R.string.settings_detail_start_time), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth()) {
                SettingsNumberPicker(
                    value = startHour,
                    onValueChange = { hour ->
                        val minute = (selection.startMinute % 60)
                            .coerceIn(minuteRangeForHour(hour, bounds.minimumStartMinute, latestStart))
                        updateStart(hour * 60 + minute)
                    },
                    range = (bounds.minimumStartMinute / 60)..(latestStart / 60),
                    visibleItemCount = 3,
                    label = { strings.getString(R.string.settings_detail_hour_short, it) },
                    textStyle = textStyle.copy(color = foreground),
                    colors = pickerColors,
                    modifier = Modifier.weight(1f)
                )
                SettingsNumberPicker(
                    value = selection.startMinute % 60,
                    onValueChange = { updateStart(startHour * 60 + it) },
                    range = startMinuteRange,
                    wrapAround = startMinuteRange == 0..59,
                    visibleItemCount = 3,
                    label = { strings.getString(R.string.settings_detail_minute_short, it) },
                    textStyle = textStyle.copy(color = foreground),
                    colors = pickerColors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showSectionLabels) {
                Text(strings.getString(R.string.settings_detail_end_time), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth()) {
                SettingsNumberPicker(
                    value = endHour,
                    onValueChange = { hour ->
                        val minute = (selection.endMinute % 60)
                            .coerceIn(minuteRangeForHour(hour, earliestEnd, bounds.maximumEndMinute))
                        updateEnd(hour * 60 + minute)
                    },
                    range = (earliestEnd / 60)..(bounds.maximumEndMinute / 60),
                    visibleItemCount = 3,
                    label = { strings.getString(R.string.settings_detail_hour_short, it) },
                    textStyle = textStyle.copy(color = foreground),
                    colors = pickerColors,
                    modifier = Modifier.weight(1f)
                )
                SettingsNumberPicker(
                    value = selection.endMinute % 60,
                    onValueChange = { updateEnd(endHour * 60 + it) },
                    range = endMinuteRange,
                    wrapAround = endMinuteRange == 0..59,
                    visibleItemCount = 3,
                    label = { strings.getString(R.string.settings_detail_minute_short, it) },
                    textStyle = textStyle.copy(color = foreground),
                    colors = pickerColors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
