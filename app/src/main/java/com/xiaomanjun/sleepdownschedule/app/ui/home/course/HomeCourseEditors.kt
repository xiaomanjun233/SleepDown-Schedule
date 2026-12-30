package com.xiaomanjun.sleepdownschedule.app.ui.home.course

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeOverlayBackdrops
import com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorContainerOverlayHost
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorWeekLandingBounds
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.domain.schedule.weekCourseBuckets
import com.xiaomanjun.sleepdownschedule.feature.home.week.weekPresentationWeekdays
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Retain each keyed form until its closing flight is idle, including interrupted returns. */
@Composable
internal fun HomeCourseEditors(
    currentSchedule: State<AppState>,
    editing: HomeCourseEditing,
    overlays: HomeOverlayBackdrops,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    homeSidebarState: HomeSidebarState,
    weekCardHeight: Float,
    appScope: CoroutineScope,
    displayWeek: () -> Int,
    onDisplayWeekChange: (Int) -> Unit,
    dayMode: () -> Boolean,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onAddCourses: (courses: List<CourseEntity>, scheduleId: Int, onResult: (Boolean) -> Unit) -> Unit,
    onCopyCourses: (courses: List<CourseEntity>, onResult: (Boolean) -> Unit) -> Unit,
    onSave: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onDelete: (List<CourseEntity>, Int?) -> Unit
) {
    val density = LocalDensity.current
    val state by currentSchedule
    val courseEditorSessions = editing.registry.sessions
    SleepDownSettingsTheme(settingsVisualConfig(state.config)) {
        courseEditorSessions.toList().forEach { editorSession ->
            key(editorSession) {
                // The Kit shell draws in Compose, so it can use the same live layer and movement hit
                // routing as the liquid shell. Re-recording the whole editor delayed each reversal.
                CourseEditorContainerOverlayHost(
                    request = editorSession.request,
                    state = state,
                    backdrop = overlays.editor,
                    sourceCardBackdrop = overlays.editorSource,
                    config = state.config,
                    adaptiveMetrics = homeAdaptiveMetrics,
                    modifier = Modifier.zIndex(if (editorSession === editing.registry.active) 100f else 99f),
                    contentInsets = PaddingValues(
                        start = homeSidebarState.targetContentInset,
                        top = homeSidebarState.targetContentTopInset,
                        end = homeSidebarState.endInset
                    ),
                    restoreCreationSource = editing.addition.editorOwnsPreview,
                    awaitOpeningGate = awaitHomeBackgroundFrame,
                    onDismissRequest = { editorSession.request = null },
                    onCreate = { courses, onResult ->
                        val source = editorSession.request
                        val first = courses.firstOrNull()
                        if (source?.creating != true || first == null) {
                            onResult(false)
                        } else {
                            onAddCourses(courses, source.course.scheduleId) { success ->
                                onResult(success)
                                if (success && editorSession.request === source) {
                                    editing.addition.clear()
                                    editorSession.request = null
                                }
                            }
                        }
                    },
                    onCopy = { courses, onResult ->
                        val sourceRequest = editorSession.request
                        onCopyCourses(courses) { success ->
                            onResult(success)
                            if (success && editorSession.request === sourceRequest) {
                                val destination = courses.first()
                                appScope.launch {
                                    val visibleWeeks = destination.weeks.filter {
                                        weekCourseBuckets(listOf(destination), it).visibleCourses.isNotEmpty()
                                    }
                                    val destinationWeek = sourceRequest?.targetWeek?.takeIf { it in visibleWeeks }
                                        ?: visibleWeeks.firstOrNull() ?: displayWeek()
                                    val targetBuckets = weekCourseBuckets(state.courses + courses, destinationWeek, state.config)
                                    val weekdays = weekPresentationWeekdays(targetBuckets, state.courses + courses, state.config, destinationWeek)
                                    val destinationBounds = sourceRequest?.sourceGrid?.reveal(destination, weekdays)
                                        ?: sourceRequest?.sourceBoundsInRoot?.let { source ->
                                            courseEditorWeekLandingBounds(
                                                source, sourceRequest.course, destination,
                                                state.periods.map { it.periodIndex },
                                                with(density) { weekCardHeight.dp.toPx() },
                                                with(density) { 4.dp.toPx() }
                                            )
                                        }
                                    if (editorSession.request === sourceRequest) {
                                        onDisplayWeekChange(destinationWeek)
                                        editorSession.motion.retractTo(destinationBounds, destination)
                                        editorSession.request = null
                                    }
                                }
                            }
                        }
                    },
                    onSave = onSave,
                    onDelete = onDelete,
                    motionState = editorSession.motion,
                    pageSync = editorSession.pageSync,
                    onMovingCourseTap = { position -> editing.movingTap(position, displayWeek(), dayMode()) },
                    onRenderedCourseIdChange = {
                        editorSession.renderedCourseId = it
                        editing.flights.frozen = courseEditorSessions.any { it.visible }
                    },
                    onPhaseChange = { phase ->
                        if (phase == CourseEditorOverlayPhase.Idle) {
                            if (editorSession.retainedRequest?.creating == true) editing.addition.returnFromEditor()
                            editing.registry.finish(editorSession)
                            editing.flights.frozen = courseEditorSessions.any { it.visible }
                        }
                    }
                )
            }
        }
    }
}
