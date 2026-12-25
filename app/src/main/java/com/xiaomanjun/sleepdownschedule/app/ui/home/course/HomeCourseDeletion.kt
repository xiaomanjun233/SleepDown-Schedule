package com.xiaomanjun.sleepdownschedule.app.ui.home.course

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseRemovalDurationMillis
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseRemovalMotion
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.HomeMode

/**
 * Owns optimistic course-deletion fade preview, failure rollback when persistence fails,
 * schedule/tab-switch cleanup, and exit animation completion in one place.
 */
@Stable
internal class HomeCourseDeletionState(
    private val deleteAll: (List<CourseEntity>, onFailure: () -> Unit) -> Unit,
    private val deleteSingleWeek: (List<CourseEntity>, Int, onFailure: () -> Unit) -> Unit,
) {
    var active by mutableStateOf<CourseRemovalMotion?>(null)
        private set

    fun delete(
        courses: List<CourseEntity>,
        week: Int?,
        onDispatched: () -> Unit,
    ) {
        val removal = CourseRemovalMotion(courses, week)
        active = removal
        val onFailure = { if (active === removal) active = null }
        if (week == null) deleteAll(courses, onFailure)
        else deleteSingleWeek(courses, week, onFailure)
        onDispatched()
    }

    fun applyTo(retainedState: AppState): AppState {
        val removal = active ?: return retainedState
        return retainedState.copy(courses = removal.retainIn(retainedState.courses))
    }

    @Composable
    fun Observe(
        screen: Screen,
        homeMode: HomeMode,
        scheduleId: Int,
        liveCourses: List<CourseEntity>,
        homeBackgroundFreezeActive: Boolean,
        dialogRendered: Boolean,
        editingCourseId: Long?,
    ) {
        LaunchedEffect(screen, homeMode, scheduleId) { active = null }
        val removal = active
        val ready = removal != null &&
            removal.appliedTo(liveCourses) &&
            !homeBackgroundFreezeActive &&
            !dialogRendered &&
            editingCourseId == null
        LaunchedEffect(removal, ready) {
            if (removal != null && ready) {
                removal.progress.animateTo(1f, tween(CourseRemovalDurationMillis, easing = LinearEasing))
                if (active === removal) active = null
            }
        }
    }
}

@Composable
internal fun rememberHomeCourseDeletionState(
    deleteAll: (List<CourseEntity>, () -> Unit) -> Unit,
    deleteSingleWeek: (List<CourseEntity>, Int, () -> Unit) -> Unit,
): HomeCourseDeletionState = remember(deleteAll, deleteSingleWeek) {
    HomeCourseDeletionState(deleteAll, deleteSingleWeek)
}
