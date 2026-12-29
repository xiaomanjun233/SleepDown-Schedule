package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import kotlinx.coroutines.delay

/** A closing dialog retains its own payload until the exit animation has completed. */
internal class HomeDialogState {
    var request by mutableStateOf<HomeDialog?>(null)
    var rendered by mutableStateOf<HomeDialog?>(null)
        private set
    var visible by mutableStateOf(false)
        private set

    val blocksInput get() = request != null || rendered != null

    fun dismiss() {
        visible = false
        request = null
    }

    fun edit(originals: List<CourseEntity>, editedCourses: List<CourseEntity>, week: Int) {
        request = HomeDialog.ApplyCourseEdit(
            original = originals.first(),
            edited = editedCourses.first(),
            targetWeek = week,
            originals = originals,
            editedCourses = editedCourses
        )
    }

    fun delete(courses: List<CourseEntity>, week: Int) {
        request = HomeDialog.ApplyCourseDelete(courses.first(), week, courses.toList())
    }

    @Composable
    fun RetainDuringExit() {
        LaunchedEffect(request) {
            val next = request
            if (next != null) {
                rendered = next
                visible = true
            } else if (rendered != null) {
                visible = false
                delay(320)
                rendered = null
            }
        }
    }
}
