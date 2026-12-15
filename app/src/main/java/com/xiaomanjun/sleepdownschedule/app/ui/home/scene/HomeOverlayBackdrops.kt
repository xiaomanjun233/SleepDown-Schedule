package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorMotion
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSession
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberScreenScaledBackdrop

internal class HomeOverlayBackdrops(
    val editor: Backdrop?,
    val editorSource: Backdrop?,
    val overlap: Backdrop,
    val overlapCard: Backdrop,
    val anchored: Backdrop?,
    val dialog: Backdrop,
    val weekAssistant: Backdrop?,
    val dayAgent: Backdrop?
)

@Composable
internal fun rememberHomeOverlayBackdrops(
    scene: HomeSceneSources,
    homeWindow: HomeWindowGeometry,
    courseEditorSessions: List<CourseEditorSession>,
    courseOverlapPreview: ScheduleOverlapController,
    homeAnchoredMorphState: HomeAnchoredMorphState,
    previewProgress: State<Float>,
    dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    assistantPullOffset: () -> Float
): HomeOverlayBackdrops {
    // The scaled backdrops retain their draw callbacks. Read motion and coordinates on draw.
    val personalizationPreviewProgress by previewProgress
    // Sample the window-origin recorded home scene so the morph shell and the wallpaper
    // behind it stay aligned (see homeAnchoredOverlayBackdrop).
    val courseEditorBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { courseEditorSessions.filter { it.visible }.maxOfOrNull { it.motion.backgroundZoom.value } ?: 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    val courseEditorSourceBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.courseWallpaper,
        scale = { courseEditorSessions.filter { it.visible }.maxOfOrNull { it.motion.backgroundZoom.value } ?: 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    val courseOverlapBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { 1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) * courseOverlapPreview.backgroundZoomProgress },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.centeredDialog
    val courseOverlapCardBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.courseWallpaper,
        scale = { 1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) * courseOverlapPreview.backgroundZoomProgress },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.background
    // The week grid is recorded into scene.layer at the window origin (the whole
    // readable root including the top bar). Sampling that same recorded scene keeps the
    // source-anchored overlays aligned in both day and week modes; the live scene.chrome
    // producers live below the top bar, so drawing them at the root origin shifts the
    // sampled wallpaper upward by the top-bar height.
    val homeAnchoredOverlayBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = {
            val zoom = homeAnchoredMorphState.backgroundZoom.value
            1f + (zoom - 1f) * (1f - personalizationPreviewProgress)
        },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    // Android Dialog content owns a separate Compose root/window. Wrap each recorded layer in
    // screen coordinates before combining them, otherwise LayerBackdrop mixes the dialog and
    // activity window origins and samples with a decor/status-bar offset on ColorOS.
    val homeDialogBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.cachedWeek
    val weekAssistantBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { dayAgentBackgroundMotionState.backgroundZoom.value },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size },
        translation = { Offset(0f, assistantPullOffset()) }
    )
    val dayAgentBackdrop = rememberScreenScaledBackdrop(
        // TodayAgentHost is inside scene.layer: sampling that layer here would
        // make its RenderNode graph recursive. The wallpaper producer excludes the agent.
        backdrop = scene.background,
        scale = { dayAgentBackgroundMotionState.backgroundZoom.value },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    return remember(
        courseEditorBackdrop, courseEditorSourceBackdrop, courseOverlapBackdrop, courseOverlapCardBackdrop,
        homeAnchoredOverlayBackdrop, homeDialogBackdrop, weekAssistantBackdrop, dayAgentBackdrop
    ) {
        HomeOverlayBackdrops(
            courseEditorBackdrop, courseEditorSourceBackdrop, courseOverlapBackdrop, courseOverlapCardBackdrop,
            homeAnchoredOverlayBackdrop, homeDialogBackdrop, weekAssistantBackdrop, dayAgentBackdrop
        )
    }
}
