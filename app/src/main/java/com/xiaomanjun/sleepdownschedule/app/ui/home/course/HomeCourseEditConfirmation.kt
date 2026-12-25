package com.xiaomanjun.sleepdownschedule.app.ui.home.course

import androidx.compose.runtime.*
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorApplyAllScope
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorWeekScope
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.day.ApplyCourseEditDialog
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity

@Composable
internal fun HomeCourseEditConfirmation(
    dialog: HomeDialog.ApplyCourseEdit,
    state: AppState,
    visible: Boolean,
    onApplyCourseEdit: (
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int?,
        destinationWeek: Int?,
        onFinished: (Boolean) -> Unit,
    ) -> Unit,
    onCancel: () -> Unit,
    onSaved: (Int?) -> Unit,
) {
    val allScope = courseEditorApplyAllScope(dialog.originals, dialog.editedCourses, state.courses)
    val weekScope = courseEditorWeekScope(dialog.originals, dialog.editedCourses, dialog.targetWeek)
    var saving by remember(dialog) { mutableStateOf(false) }
    fun save(originals: List<CourseEntity>, edited: List<CourseEntity>, destination: Int?) {
        if (saving || !visible) return
        saving = true
        onApplyCourseEdit(originals, edited, destination?.let { dialog.targetWeek }, destination) { success ->
            saving = false
            if (success) onSaved(destination)
        }
    }
    ApplyCourseEditDialog(
        courseName = dialog.original.name,
        weekdays = dialog.editedCourses.map(CourseEntity::weekday),
        config = state.config,
        targetWeek = dialog.targetWeek,
        destinationWeek = weekScope?.destinationWeek,
        onSingle = { weekScope?.let { save(it.originals, dialog.editedCourses, it.destinationWeek) } },
        onAll = { save(allScope.originals, allScope.edited, null) },
        onCancel = { if (!saving) onCancel() }
    )
}
