package com.xiaomanjun.sleepdownschedule.feature.home.day

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.core.graphics.get
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.core.locale.daysLabel
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorHasOccurrence
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorOccurrenceLabel

@Composable
fun ApplyCourseEditDialog(
    courseName: String,
    weekdays: List<Int>,
    config: ScheduleConfigEntity,
    targetWeek: Int,
    destinationWeek: Int?,
    onSingle: () -> Unit,
    onAll: () -> Unit,
    onCancel: () -> Unit
) {
    val strings = LocalContext.current.resources
    val weekLabel = when (destinationWeek) {
        null -> ""
        targetWeek -> strings.getString(R.string.course_week, targetWeek)
        else -> strings.getString(R.string.course_week_change, targetWeek, destinationWeek)
    }
    LiquidAlertDialog(
        title = strings.getString(R.string.course_apply),
        message = "“$courseName”\n$weekLabel${strings.daysLabel(weekdays)}",
        actions = buildList {
            if (destinationWeek != null) {
                val label = if (destinationWeek == targetWeek) strings.getString(R.string.course_this_week) else strings.getString(R.string.course_this_occurrence)
                add(LiquidAlertAction(label, LiquidAlertActionStyle.Primary, onClick = onSingle))
            }
            add(LiquidAlertAction(strings.getString(R.string.course_all), LiquidAlertActionStyle.Secondary, onClick = onAll))
            add(LiquidAlertAction(strings.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel, onClick = onCancel))
        },
        config = config,
        onDismissRequest = onCancel
    )
}

@Composable
fun ApplyCourseDeleteDialog(
    course: CourseEntity,
    config: ScheduleConfigEntity,
    onSingle: () -> Unit,
    onAll: () -> Unit,
    onCancel: () -> Unit,
    targetWeek: Int = effectiveCurrentWeek(config)
) {
    val strings = LocalContext.current.resources
    val singleAllowed = courseEditorHasOccurrence(course, targetWeek)
    LiquidAlertDialog(
        title = strings.getString(R.string.course_delete),
        message = if (singleAllowed) {
            strings.getString(R.string.course_delete_one, course.name, courseEditorOccurrenceLabel(course, targetWeek, config, strings))
        } else {
            strings.getString(R.string.course_delete_series, course.name)
        },
        actions = buildList {
            if (singleAllowed) {
                add(LiquidAlertAction(strings.getString(R.string.course_delete_occurrence), LiquidAlertActionStyle.Destructive, onClick = onSingle))
            }
            add(LiquidAlertAction(strings.getString(R.string.course_delete_all), LiquidAlertActionStyle.Destructive, onClick = onAll))
            add(LiquidAlertAction(strings.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel, onClick = onCancel))
        },
        config = config,
        onDismissRequest = onCancel
    )
}
