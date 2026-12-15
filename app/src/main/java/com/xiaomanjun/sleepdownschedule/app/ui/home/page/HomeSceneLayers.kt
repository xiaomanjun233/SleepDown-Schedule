package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeOverlayDepth
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneRecorder
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundZoomRestScale
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentHomeBackdropBlur
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeAssistantStage
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeAssistantState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeBackgroundBlurLayer
import com.xiaomanjun.sleepdownschedule.feature.home.HomeBackgroundZoomLayer
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState

/** The schedule manager sits inside zoom but outside recording and blur. */
@Composable
internal fun HomeSceneLayers(
    depth: HomeOverlayDepth,
    homeAssistant: HomeAssistantState,
    dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    assistantPullOffset: () -> Float,
    homeDeviceCornerPx: Float,
    courseShortcuts: CourseShortcutController,
    courseOverlapPreview: ScheduleOverlapController,
    pickerState: SchedulePickerState,
    recorder: HomeSceneRecorder,
    motion: HomePageMotion,
    frozen: Boolean,
    key: String,
    scheduleId: Int,
    prompts: HomeLaunchPrompts,
    manager: @Composable BoxScope.() -> Unit,
    page: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                translationY = assistantPullOffset()
                shape = RoundedRectangle(homeDeviceCornerPx.toDp())
                clip = translationY != 0f
                val zoom = dayAgentBackgroundMotionState.backgroundZoom.value
                val depthProgress =
                    ((1f - zoom) / (1f - DayAgentBackgroundZoomRestScale)).coerceIn(0f, 1f)
                scaleX = zoom
                scaleY = zoom
                val blurPx = if (homeAssistant.visible) 0f
                    else with(density) { DayAgentHomeBackdropBlur.toPx() } * depthProgress
                renderEffect = if (blurPx > 0.001f) {
                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                } else null
            }
    ) {
        // The live home surface owns shared depth for source-anchored overlays. Consumers render
        // outside this layer and compensate through rememberScreenScaledBackdrop, keeping the
        // liquid sampling coordinates aligned without blurring the foreground panel itself.
        HomeBackgroundZoomLayer(
            zoom = depth.zoom,
            dimProgress = { maxOf(depth.blur(), courseShortcuts.dimProgress, courseOverlapPreview.backgroundBlurProgress) },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            HomeBackgroundBlurLayer(
                blurProgress = { maxOf(depth.blur(), courseShortcuts.backgroundProgress, courseOverlapPreview.backgroundBlurProgress) },
                useFrozenHomeScene = { frozen && !motion.sidebar.moving },
                retainedScene = recorder.layer,
                replayUnblurredScene = homeAssistant.stage == HomeAssistantStage.Conversation,
                // The settled manager covers the entire page. The recorder can still prepare
                // a different schedule for a preview, without drawing Home behind the manager.
                sceneVisible = { pickerState.phase !is CustomizeUiState.Picker },
                prepareScene = { freeze ->
                    recorder.prepare(this, freeze, prompts.ready, motion, scheduleId, key)
                },
                modifier = Modifier.fillMaxSize()
            ) {
                Box(Modifier.fillMaxSize(), content = page)
            }
            manager()
        }
    }
}
