package com.xiaomanjun.sleepdownschedule.app.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorContainerOverlayHost
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorFlightRegistry
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSessions
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorWeekLandingBounds
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.day.weekCourseBuckets
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseAddition
import com.xiaomanjun.sleepdownschedule.feature.home.week.weekPresentationWeekdays
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassMiuixSettingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Retain each keyed form until its closing flight is idle, including interrupted returns. */
@Composable
internal fun HomeCourseEditors(
    currentSchedule: State<AppState>,
    courseEditorSessionRegistry: CourseEditorSessions,
    courseEditorFlightRegistry: CourseEditorFlightRegistry,
    overlays: HomeOverlayBackdrops,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    homeSidebarState: HomeSidebarState,
    weekCourseAddition: WeekCourseAddition,
    weekCardHeight: Float,
    viewModel: ScheduleViewModel,
    appScope: CoroutineScope,
    displayWeek: () -> Int,
    onDisplayWeekChange: (Int) -> Unit,
    dayMode: () -> Boolean,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onSave: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onDelete: (List<CourseEntity>, Int?) -> Unit
) {
    val density = LocalDensity.current
    val state by currentSchedule
    val courseEditorSessions = courseEditorSessionRegistry.sessions
    GlassMiuixSettingsTheme(settingsVisualConfig(state.config)) {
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
                    modifier = Modifier.zIndex(if (editorSession === courseEditorSessionRegistry.active) 100f else 99f),
                    contentInsets = PaddingValues(
                        start = homeSidebarState.targetContentInset,
                        top = homeSidebarState.targetContentTopInset,
                        end = homeSidebarState.endInset
                    ),
                    restoreCreationSource = weekCourseAddition.editorOwnsPreview,
                    awaitOpeningGate = awaitHomeBackgroundFrame,
                    onDismissRequest = { editorSession.request = null },
                    onCreate = { courses, onResult ->
                        val source = editorSession.request
                        val first = courses.firstOrNull()
                        if (source?.creating != true || first == null) {
                            onResult(false)
                        } else {
                            viewModel.addCourses(courses, source.course.scheduleId) { success ->
                                onResult(success)
                                if (success && editorSession.request === source) {
                                    weekCourseAddition.clear()
                                    editorSession.request = null
                                }
                            }
                        }
                    },
                    onCopy = { courses, onResult ->
                        val sourceRequest = editorSession.request
                        viewModel.copyCourses(courses) { success ->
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
                    onMovingCourseTap = { position ->
                        val original = courseEditorSessionRegistry.atOriginalAnchor(position)
                        if (!courseEditorFlightRegistry.tapGate.allowed) true
                        else if (original != null) {
                            val id = (original.request ?: original.retainedRequest)?.course?.id
                            if (id != null && courseEditorSessionRegistry.canSelect(id)) {
                                if (original.request != null) original.request = null
                                else courseEditorSessionRegistry.reopen(original)
                            }
                            true
                        } else courseEditorFlightRegistry.openTargetAt(position, displayWeek(), day = dayMode())
                    },
                    onRenderedCourseIdChange = {
                        editorSession.renderedCourseId = it
                        courseEditorFlightRegistry.frozen = courseEditorSessions.any { it.visible }
                    },
                    onPhaseChange = { phase ->
                        if (phase == CourseEditorOverlayPhase.Idle) {
                            if (editorSession.retainedRequest?.creating == true) weekCourseAddition.returnFromEditor()
                            courseEditorSessionRegistry.finish(editorSession)
                            courseEditorFlightRegistry.frozen = courseEditorSessions.any { it.visible }
                        }
                    }
                )
            }
        }
    }
}
