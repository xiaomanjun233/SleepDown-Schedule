package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorMotion
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSession
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayRequest
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.feature.home.shouldUseStagedHomeOverlayBlur
import com.xiaomanjun.sleepdownschedule.feature.home.stagedHomeOverlayBlurProgress
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeOverlayDepthProgress
import com.xiaomanjun.sleepdownschedule.ui.designsystem.isLandscapeMenuWindow

/** Read motion at layer time so a drag does not recompose the page for every pixel. */
internal class HomeOverlayDepth(val zoom: () -> Float, val blur: () -> Float)

@Composable
internal fun homeOverlayDepth(
    courseEditorSessions: List<CourseEditorSession>,
    courseOverlapPreview: ScheduleOverlapController,
    homeAnchoredMorphState: HomeAnchoredMorphState,
    activeHomeAnchoredOverlay: HomeAnchoredOverlayKind?,
    homeAnchoredOverlayRequest: HomeAnchoredOverlayRequest?,
    personalizationSession: PersonalizationSession,
    previewProgress: State<Float>,
    preserveHomeOverlayMotion: Boolean
): HomeOverlayDepth {
    val personalizationPreviewProgress by previewProgress
    val homeOverlayBackgroundZoom: () -> Float = {
        if (personalizationPreviewProgress > 0.001f) {
            val zoom = homeAnchoredMorphState.backgroundZoom.value
            1f + (zoom - 1f) * (1f - personalizationPreviewProgress)
        } else {
            maxOf(
                courseEditorSessions.filter { it.visible }.maxOfOrNull { it.motion.backgroundZoom.value } ?: 1f,
                homeAnchoredMorphState.backgroundZoom.value,
                1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) * courseOverlapPreview.backgroundZoomProgress
            )
        }
    }
    val substantialHomeAnchoredCoverage =
        activeHomeAnchoredOverlay == HomeAnchoredOverlayKind.Personalize &&
            (
                homeAnchoredOverlayRequest?.kind == HomeAnchoredOverlayKind.Personalize ||
                    homeAnchoredMorphState.phase != HomeAnchoredOverlayPhase.Idle
                )
    val substantialCourseEditorCoverage =
        courseEditorSessions.any { it.visible }
    val legacyHomeOverlayBackgroundBlurProgress: () -> Float = {
        val legacyDepth = homeOverlayDepthProgress(homeOverlayBackgroundZoom(), CourseEditorMotion.BackgroundZoomOpenScale)
        val previewActive = personalizationSession.sliderKey != null ||
            personalizationPreviewProgress > 0.001f
        val substantialOverlayActive = substantialCourseEditorCoverage || substantialHomeAnchoredCoverage
        if (!shouldUseStagedHomeOverlayBlur(previewActive, substantialOverlayActive)) {
            legacyDepth
        } else when {
            substantialCourseEditorCoverage -> courseEditorSessions.maxOf { session ->
                stagedHomeOverlayBlurProgress(
                    legacyDepthProgress = legacyDepth,
                    morphProgress = session.motion.progress.value,
                )
            }
            substantialHomeAnchoredCoverage &&
                homeAnchoredMorphState.phase != HomeAnchoredOverlayPhase.Idle ->
                stagedHomeOverlayBlurProgress(
                    legacyDepthProgress = legacyDepth,
                    morphProgress = homeAnchoredMorphState.progress.value,
                )
            else -> legacyDepth
        }
    }
    val landscapeWindow = isLandscapeMenuWindow()
    val homeOverlayBackgroundBlurProgress: () -> Float = {
        val activeDepth = if (landscapeWindow && !preserveHomeOverlayMotion) {
            courseEditorSessions.maxOfOrNull { it.motion.progress.value } ?: 0f
        } else legacyHomeOverlayBackgroundBlurProgress()
        maxOf(activeDepth, courseEditorSessions.maxOfOrNull { it.request?.sourceHandoff?.backgroundDepth ?: 0f } ?: 0f)
    }
    return remember(homeOverlayBackgroundZoom, homeOverlayBackgroundBlurProgress) {
        HomeOverlayDepth(homeOverlayBackgroundZoom, homeOverlayBackgroundBlurProgress)
    }
}
