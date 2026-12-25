package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.icons.CouiIcons
import com.kyant.shapes.RoundedRectangle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.assistantMorphBounds
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_EXIT_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_OPEN_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundExitEasing
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundOpenEasing
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Owns open/close morph choreography and shared background depth clocks for
 * [DayAgentConversationDialog] (Today View card conversation).
 */
@Stable
internal class DayAgentDialogPresentationState(
    private val scope: CoroutineScope,
    private val backgroundMotionState: DayAgentBackgroundMotionState,
) {
    val expansion = Animatable(0f)

    var closing by mutableStateOf(false)
    var sourceOverlayReady by mutableStateOf(false)

    fun dayShellRadiusPx(sourceRadiusPx: Float, targetRadiusPx: Float): Float {
        val sizeProgress = agentMorphSizeProgress(expansion.value.coerceIn(0f, 1f), closing)
        val corner = agentSmoothStep(0.04f, 0.90f, sizeProgress)
        return sourceRadiusPx + (targetRadiusPx - sourceRadiusPx) * corner
    }

    fun dayShellShape(density: Density, sourceRadiusPx: Float, targetRadiusPx: Float): Shape =
        RoundedRectangle(with(density) { dayShellRadiusPx(sourceRadiusPx, targetRadiusPx).toDp() })

    fun daySourceAlpha(): Float {
        val progress = expansion.value.coerceIn(0f, 1f)
        return if (closing) 1f - agentSmoothStep(0.32f, 0.56f, progress)
        else 1f - agentSmoothStep(0.10f, 0.38f, progress)
    }

    fun conversationGeometry(
        density: Density,
        adaptiveMetrics: HomeAdaptiveMetrics,
        sourceRect: Rect,
        targetRect: Rect,
    ): Rect {
        val raw = expansion.value.coerceIn(0f, 1f)
        return agentMorphGeometry(
            sourceRect,
            targetRect,
            agentMorphPositionProgress(raw, closing),
            agentMorphSizeProgress(raw, closing),
            with(density) { adaptiveMetrics.animationArc.toPx() },
        )
    }

    fun dismissAnimated(
        anchoredTabletConversation: Boolean,
        hideKeyboard: () -> Unit,
        onPrepareDismiss: () -> Unit,
        onDismiss: () -> Unit,
        afterDismiss: (() -> Unit)? = null,
    ) {
        if (closing) return
        closing = true
        hideKeyboard()
        // Give the host a closing hook, but keep the real source card hidden until the overlay
        // has fully returned. Showing it here creates a second stationary card under the Morph.
        onPrepareDismiss()
        scope.launch {
            coroutineScope {
                launch {
                    expansion.animateTo(0f, tween(AgentMorphCloseDurationMillis, easing = LinearEasing))
                }
                if (!anchoredTabletConversation) {
                    launch {
                        backgroundMotionState.progress.animateTo(
                            0f,
                            tween(BACKGROUND_EXIT_DURATION, easing = BackgroundExitEasing),
                        )
                    }
                    // Mirror the open: the background keeps easing back after the card has
                    // collapsed, so closing reads as the home surface settling home rather
                    // than snapping with the card.
                    launch {
                        backgroundMotionState.backgroundZoom.animateTo(
                            1f,
                            tween(
                                DayAgentBackgroundZoomCloseDurationMillis,
                                easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f),
                            ),
                        )
                    }
                }
            }
            onDismiss()
            // Page-opening Agent actions are dispatched only after the source card has handed
            // ownership back to Home. Dispatching them at button-down left the Agent card alive
            // underneath the destination Activity/overlay for one transition.
            afterDismiss?.invoke()
        }
    }

    suspend fun runEntrance(
        anchoredTabletConversation: Boolean,
        onOverlayReady: () -> Unit,
    ) {
        if (closing) return
        backgroundMotionState.progress.snapTo(0f)
        backgroundMotionState.backgroundZoom.snapTo(1f)
        // Lay out the overlay at the source bounds and swap both owners in one frame.
        withFrameNanos { }
        onOverlayReady()
        sourceOverlayReady = true
        withFrameNanos { }
        coroutineScope {
            launch {
                expansion.animateTo(1f, tween(AgentMorphOpenDurationMillis, easing = LinearEasing))
            }
            if (!anchoredTabletConversation) {
                launch {
                    backgroundMotionState.progress.animateTo(
                        1f,
                        tween(BACKGROUND_OPEN_DURATION, easing = BackgroundOpenEasing),
                    )
                }
                // The background depth trails the card on a longer ease-out so it keeps
                // receding after the card has opened — the inertial pull on the home surface.
                launch {
                    backgroundMotionState.backgroundZoom.animateTo(
                        DayAgentBackgroundZoomRestScale,
                        tween(
                            DayAgentBackgroundZoomOpenDurationMillis,
                            easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f),
                        ),
                    )
                }
            }
        }
    }

    fun snapOnStop(anchoredTabletConversation: Boolean) {
        if (closing) return
        scope.launch {
            expansion.snapTo(1f)
            if (!anchoredTabletConversation) {
                backgroundMotionState.progress.snapTo(1f)
                backgroundMotionState.backgroundZoom.snapTo(DayAgentBackgroundZoomRestScale)
            }
        }
    }
}

/** Syncs coordinator visibility and host background snap across Android lifecycle transitions. */
@Composable
internal fun DayAgentDialogLifecycleBridge(
    scheduleId: Int,
    date: LocalDate,
    anchoredTabletConversation: Boolean,
    presentation: DayAgentDialogPresentationState,
) {
    DayAgentHostWindowEffect()
    DisposableEffect(scheduleId, date) {
        DayAgentRunCoordinator.setConversationVisible(scheduleId, date, true)
        onDispose { DayAgentRunCoordinator.setConversationVisible(scheduleId, date, false) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        DayAgentRunCoordinator.setConversationVisible(scheduleId, date, true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        DayAgentRunCoordinator.setConversationVisible(scheduleId, date, false)
        presentation.snapOnStop(anchoredTabletConversation)
    }
}

/** Renders the top progressive blur edge and header chrome sibling above the transcript card. */
@Composable
internal fun DayAgentTopChromeOverlay(
    foreground: Color,
    sourceForeground: Color,
    providerName: String,
    agentCardContentBackdrop: Backdrop,
    presentation: DayAgentDialogPresentationState,
    conversationGeometry: () -> Rect,
    dayShellShape: () -> Shape,
) {
    Box(
        Modifier.offset {
            val frame = conversationGeometry()
            IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
        }.assistantMorphBounds(conversationGeometry).graphicsLayer {
            shape = dayShellShape()
            clip = true
            alpha = agentSmoothStep(0.38f, 0.92f, presentation.expansion.value)
        }
    ) {
        ProgressiveBackdropBlur(
            backdrop = agentCardContentBackdrop,
            modifier = Modifier,
            tintColor = sourceForeground,
            height = 52.dp,
            blurRadius = 9.dp,
            tintIntensity = 0f,
            direction = ProgressiveBlurDirection.TopToBottom,
            topMaskFadeStart = 0.20f,
            radiusFadeStart = 0.10f,
            fallbackTintStops = listOf(0f to Color.Black.copy(alpha = 0.10f), 1f to Color.Transparent),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = CouiIcons.Filled.AI,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Color.Unspecified,
                )
                Text(
                    androidx.compose.ui.res.stringResource(com.xiaomanjun.sleepdownschedule.R.string.settings_day_agent),
                    color = foreground,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(providerName, color = foreground.copy(alpha = 0.58f), style = MaterialTheme.typography.labelSmall)
        }
    }
}
