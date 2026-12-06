package com.xiaomanjun.sleepdownschedule.feature.home.day

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.core.graphics.get
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.feature.course.editor.compactWeekdaySelectionLabel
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
    val weekLabel = when (destinationWeek) {
        null -> ""
        targetWeek -> "第${targetWeek}周 · "
        else -> "第${targetWeek}周 → 第${destinationWeek}周 · "
    }
    LiquidAlertDialog(
        title = "应用修改",
        message = "“$courseName”\n$weekLabel${compactWeekdaySelectionLabel(weekdays)}",
        actions = buildList {
            if (destinationWeek != null) {
                val label = if (destinationWeek == targetWeek) "仅本周" else "仅本次"
                add(LiquidAlertAction(label, LiquidAlertActionStyle.Primary, onClick = onSingle))
            }
            add(LiquidAlertAction("应用全部", LiquidAlertActionStyle.Secondary, onClick = onAll))
            add(LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel, onClick = onCancel))
        },
        config = config,
        onDismissRequest = onCancel
    )
}

@Composable
fun CourseConflictRetentionDialog(
    course: CourseEntity,
    conflictWeeks: List<Int>,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onKeepTemporarily: () -> Unit,
    onReturn: () -> Unit,
    retentionMessage: String? = null
) {
    val weekSummary = conflictWeeks.take(4).joinToString("、") { "第${it}周" } +
        if (conflictWeeks.size > 4) "等${conflictWeeks.size}周" else ""
    LiquidAlertDialog(
        title = "检测到课程冲突",
        message = retentionMessage
            ?: "“${course.name}”在${weekSummary}与其他课程重合。可以暂时保留；保存后会跳到首个冲突周，点课程上的“冲突”即可移到最近空位。",
        actions = listOf(
            LiquidAlertAction("暂时保留", LiquidAlertActionStyle.Primary, onClick = onKeepTemporarily),
            LiquidAlertAction("返回修改", LiquidAlertActionStyle.Cancel, onClick = onReturn)
        ),
        config = config,
        onDismissRequest = onReturn
    )
}

@Composable
fun ApplyCourseDeleteDialog(
    course: CourseEntity,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSingle: () -> Unit,
    onAll: () -> Unit,
    onCancel: () -> Unit,
    targetWeek: Int = effectiveCurrentWeek(config)
) {
    val singleAllowed = courseEditorHasOccurrence(course, targetWeek)
    LiquidAlertDialog(
        title = "删除课程",
        message = if (singleAllowed) {
            "“${course.name}”\n本次：${courseEditorOccurrenceLabel(course, targetWeek, config)}"
        } else {
            "将删除“${course.name}”的全部排课。"
        },
        actions = buildList {
            if (singleAllowed) {
                add(LiquidAlertAction("删除本次", LiquidAlertActionStyle.Destructive, onClick = onSingle))
            }
            add(LiquidAlertAction("删除全部", LiquidAlertActionStyle.Destructive, onClick = onAll))
            add(LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel, onClick = onCancel))
        },
        config = config,
        onDismissRequest = onCancel
    )
}
