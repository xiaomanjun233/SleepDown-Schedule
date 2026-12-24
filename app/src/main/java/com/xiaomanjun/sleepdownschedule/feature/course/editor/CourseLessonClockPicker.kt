package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsMinutePickerContent
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTimePickerContent
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import java.time.LocalTime
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker as NumberPicker
import top.yukonga.miuix.kmp.basic.NumberPickerDefaults

private enum class LessonClockField(@androidx.annotation.StringRes val title: Int) {
    START(R.string.course_start_time), COUNT(R.string.course_period_count), CLASS(R.string.course_duration), BREAK(R.string.course_break_length)
}

@Composable
internal fun CourseLessonClockPicker(
    draft: CourseLessonClockDraft,
    preferredIndices: List<Int>,
    availableIndices: List<Int>,
    minimumStartTime: LocalTime?,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onChange: (CourseLessonClockDraft) -> Unit
) {
    val strings = LocalContext.current.resources
    val maximumCount = courseLessonPickerIndices(preferredIndices, availableIndices).size
    val preview = runCatching { draft.times(preferredIndices, availableIndices) }.getOrNull()
    val rowModifier = Modifier.clip(Capsule())
    var field by remember { mutableStateOf(LessonClockField.START) }
    var lessonIndex by remember { mutableStateOf<Int?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var pendingValue by remember { mutableIntStateOf(0) }

    fun open(target: LessonClockField, value: Int, index: Int? = null) {
        field = target
        lessonIndex = index
        pendingValue = if (target == LessonClockField.START)
            maxOf(value, minimumStartTime?.let { it.hour * 60 + it.minute } ?: 0) else value
        showPicker = true
    }
    fun startMinute(value: String, index: Int? = null): Int =
        (runCatching { LocalTime.parse(value) }.getOrNull()
            ?: index?.let { preview?.getOrNull(it)?.start }
            ?: runCatching { LocalTime.parse(draft.start) }.getOrNull()
            ?: LocalTime.of(8, 0)).let { it.hour * 60 + it.minute }

    Column(
        modifier = Modifier.fillMaxWidth()
            .heightIn(max = SleepDownDesignTokens.CenteredDialog.SelectionContentMaxHeight)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        SettingsPickerValueRow(strings.getString(R.string.course_start_time), draft.start, {
            open(LessonClockField.START, startMinute(draft.start))
        }, modifier = rowModifier, compact = true)
        SettingsPickerValueRow(strings.getString(R.string.course_period_count), strings.getString(R.string.course_maximum, draft.count, maximumCount), {
            open(LessonClockField.COUNT, draft.count.toIntOrNull()?.coerceIn(1, maximumCount.coerceAtLeast(1)) ?: 1)
        }, modifier = rowModifier, compact = true, enabled = maximumCount > 0, valueBelowTitle = true)
        Box(rowModifier) {
            SettingsToggleRow(strings.getString(R.string.course_individual), "", draft.individually, backdrop, compact = true) {
                onChange(draft.copy(individually = it))
            }
        }
        if (!draft.individually) {
            SettingsPickerValueRow(strings.getString(R.string.course_duration), strings.getString(R.string.duration_minutes, draft.classMinutes), {
                open(LessonClockField.CLASS, draft.classMinutes.toIntOrNull() ?: 45)
            }, modifier = rowModifier, compact = true)
            SettingsPickerValueRow(strings.getString(R.string.course_break_length), strings.getString(R.string.duration_minutes, draft.breakMinutes), {
                open(LessonClockField.BREAK, draft.breakMinutes.toIntOrNull() ?: 10)
            }, modifier = rowModifier, compact = true)
        } else {
            Text(
                strings.getString(R.string.course_time_hint),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.66f)
            )
            repeat(draft.count.toIntOrNull()?.takeIf { it in 1..maximumCount } ?: 0) { index ->
                val row = draft.lesson(index)
                HorizontalDivider(Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    color = LocalContentColor.current.copy(alpha = 0.14f))
                Text(strings.getString(R.string.course_period_item, index + 1),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.titleSmall)
                SettingsPickerValueRow(strings.getString(R.string.course_start_time), row.startOverride.ifBlank {
                    preview?.getOrNull(index)?.start?.let { strings.getString(R.string.course_auto_time, it) } ?: strings.getString(R.string.course_auto)
                }, {
                    open(LessonClockField.START, startMinute(row.startOverride, index), index)
                }, modifier = rowModifier, compact = true)
                SettingsPickerValueRow(strings.getString(R.string.course_duration), strings.getString(R.string.duration_minutes, row.classMinutes), {
                    open(LessonClockField.CLASS, row.classMinutes.toIntOrNull() ?: 45, index)
                }, modifier = rowModifier, compact = true)
                if (index < (draft.count.toIntOrNull() ?: 0) - 1) {
                    SettingsPickerValueRow(strings.getString(R.string.course_break_length), strings.getString(R.string.duration_minutes, row.breakMinutes), {
                        open(LessonClockField.BREAK, row.breakMinutes.toIntOrNull() ?: 10, index)
                    }, modifier = rowModifier, compact = true)
                }
            }
        }
        preview?.let {
            Text(
                "${it.first().start} – ${it.last().end}",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.66f)
            )
        }
    }
    // One retained secondary picker for the whole form; cancel never writes a partial value.
    SleepDownPickerDialog(
        show = showPicker,
        title = lessonIndex?.let { strings.getString(R.string.course_field, it + 1, strings.getString(field.title)) } ?: strings.getString(field.title),
        onDismissRequest = { showPicker = false },
        config = config,
        actions = listOfNotNull(
            if (field == LessonClockField.START && lessonIndex != null)
                LiquidAlertAction(strings.getString(R.string.course_auto), LiquidAlertActionStyle.Secondary) {
                    val index = requireNotNull(lessonIndex)
                    onChange(draft.withLesson(index, draft.lesson(index).copy(startOverride = "")))
                    showPicker = false
                } else null,
            LiquidAlertAction(strings.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel) { showPicker = false },
            LiquidAlertAction(strings.getString(R.string.action_ok), LiquidAlertActionStyle.Primary,
                enabled = field != LessonClockField.COUNT || maximumCount > 0) {
                val index = lessonIndex
                val time = LocalTime.of(pendingValue.coerceIn(0, 1439) / 60, pendingValue.coerceIn(0, 1439) % 60).toString()
                val updated = when (field) {
                    LessonClockField.START -> if (index == null) draft.copy(start = time)
                        else draft.withLesson(index, draft.lesson(index).copy(startOverride = time))
                    LessonClockField.COUNT -> draft.copy(count = pendingValue.coerceIn(1, maximumCount.coerceAtLeast(1)).toString())
                    LessonClockField.CLASS -> {
                        val minutes = pendingValue.coerceIn(1, 1439).toString()
                        if (index == null) draft.copy(classMinutes = minutes)
                        else draft.withLesson(index, draft.lesson(index).copy(classMinutes = minutes))
                    }
                    LessonClockField.BREAK -> {
                        val minutes = pendingValue.coerceIn(0, 1439).toString()
                        if (index == null) draft.copy(breakMinutes = minutes)
                        else draft.withLesson(index, draft.lesson(index).copy(breakMinutes = minutes))
                    }
                }
                onChange(updated)
                showPicker = false
            }
        )) {
        when (field) {
            LessonClockField.START -> {
                val firstMinute = minimumStartTime?.let { it.hour * 60 + it.minute } ?: 0
                SettingsTimePickerContent(pendingValue.coerceIn(firstMinute, 1439), firstMinute..1439) { pendingValue = it }
            }
            LessonClockField.CLASS, LessonClockField.BREAK -> SettingsMinutePickerContent(
                pendingValue, { pendingValue = it }, (if (field == LessonClockField.CLASS) 1 else 0)..1439,
                Modifier.fillMaxWidth()
            )
            LessonClockField.COUNT -> {
                val foreground = LocalContentColor.current
                if (maximumCount > 0) {
                    NumberPicker(
                        value = pendingValue.coerceIn(1, maximumCount),
                        onValueChange = { pendingValue = it },
                        range = 1..maximumCount,
                        visibleItemCount = 3,
                        label = { strings.getString(R.string.course_count, it) },
                        colors = NumberPickerDefaults.colors(
                            selectedTextColor = foreground,
                            unselectedTextColor = foreground.copy(alpha = 0.34f)
                        ),
                        textStyle = MaterialTheme.typography.titleLarge.copy(color = foreground),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else Text(strings.getString(R.string.course_no_period), color = foreground)
            }
        }

    }
}
