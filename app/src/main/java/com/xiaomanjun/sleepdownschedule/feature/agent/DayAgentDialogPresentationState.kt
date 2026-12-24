package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.icons.CouiIcons
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.layout.FloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentWindowIconButton
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.TopAssistantMotion
import com.xiaomanjun.sleepdownschedule.glass.ui.animateTopAssistantCameraReturn
import com.xiaomanjun.sleepdownschedule.glass.ui.assistantMorphBounds
import com.xiaomanjun.sleepdownschedule.glass.ui.topAssistantCameraReturnRect
import com.xiaomanjun.sleepdownschedule.glass.ui.topAssistantMorphRect
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_EXIT_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_OPEN_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundExitEasing
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundOpenEasing
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Owns compact/fullscreen geometry, pull-to-expand gesture thresholds, and open/close morph
 * choreography for [DayAgentConversationDialog] using one shared set of animation clocks.
 */
@Stable
internal class DayAgentDialogPresentationState(
    private val scope: CoroutineScope,
    val homePresentation: Boolean,
    val homeInitiallyFullScreen: Boolean,
    val homeMotion: TopAssistantMotion,
    val fullMotion: TopAssistantMotion,
    private val backgroundMotionState: DayAgentBackgroundMotionState,
) {
    val expansion = Animatable(0f)
    val homeReturnProgress = Animatable(0f)
    val homeResponseMotion = Animatable(0f)
    val homeReplyHeight = Animatable(0f)

    var closing by mutableStateOf(false)
    var sourceOverlayReady by mutableStateOf(false)
    var homeReturnFrame by mutableStateOf<HomeAssistantReturnFrame?>(null)
    var homeFullScreen by mutableStateOf(homeInitiallyFullScreen)
    var homeEntranceFinished by mutableStateOf(false)
    var fullScreenMotionFinished by mutableStateOf(homeInitiallyFullScreen)
    var homeAnswerHeightPx by mutableIntStateOf(0)

    var fullPullDistance by mutableFloatStateOf(0f)
        private set
    var fullPullArmed by mutableStateOf(false)
        private set
    private var fullPullHapticSent = false
    private var fullPullReturnJob: Job? = null

    val fullConversationLayout by derivedStateOf { fullMotion.drop.value >= 0.46f }

    fun isHomeFullScreenSettled(): Boolean =
        homePresentation && homeFullScreen && !closing && homeEntranceFinished && fullScreenMotionFinished

    fun compactHomeInput(): Boolean = homePresentation && !homeFullScreen

    fun homeCompactRect(
        density: Density,
        windowWidth: Dp,
        homeWidth: Dp,
        homeTop: Dp,
        homeCapsuleHeight: Dp,
        homeAnswerLimit: Dp,
        homeHandleHeight: Dp,
    ): Rect = with(density) {
        val left = (windowWidth - homeWidth).toPx() / 2f
        val replyHeight = homeReplyHeight.value.coerceIn(0f, homeAnswerLimit.toPx() + homeHandleHeight.toPx())
        Rect(left, homeTop.toPx(), left + homeWidth.toPx(), (homeTop + homeCapsuleHeight).toPx() + replyHeight)
    }

    fun homeComposerTopPx(
        density: Density,
        homeInputTop: Dp,
        windowHeight: Dp,
        inputInsets: FloatingInputInsets,
        homeInputHeight: Dp,
    ): Float = with(density) {
        val p = fullMotion.drop.value.coerceIn(0f, 1f)
        val compactY = homeInputTop.toPx()
        val fullY = windowHeight.toPx() - inputInsets.bottomPx - 8.dp.toPx() - homeInputHeight.toPx()
        compactY + (fullY - compactY) * p
    }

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

    fun homeConversationAlpha(): Float {
        val reveal = fullMotion.drop.value.coerceIn(0f, 1f)
        // Each layout keeps its own wrapping. Switch history, padding and viewport while invisible.
        return if (fullConversationLayout) agentSmoothStep(0.46f, 0.80f, reveal)
        else (1f - agentSmoothStep(0.12f, 0.46f, reveal)) * homeResponseMotion.value.coerceIn(0f, 1f)
    }

    fun conversationGeometry(
        density: Density,
        adaptiveMetrics: HomeAdaptiveMetrics,
        sourceRect: Rect,
        targetRect: Rect,
        homeCameraDock: Rect?,
        homeCompactRect: Rect,
        homeFullRect: Rect,
    ): Rect {
        if (!homePresentation) {
            val raw = expansion.value.coerceIn(0f, 1f)
            return agentMorphGeometry(
                sourceRect,
                targetRect,
                agentMorphPositionProgress(raw, closing),
                agentMorphSizeProgress(raw, closing),
                with(density) { adaptiveMetrics.animationArc.toPx() },
            )
        }
        homeReturnFrame?.let {
            return topAssistantCameraReturnRect(it.contentBounds, homeCameraDock ?: sourceRect, homeReturnProgress.value)
        }
        if (isHomeFullScreenSettled()) return homeFullRect
        val destination = topAssistantMorphRect(homeCompactRect, homeFullRect, fullMotion.drop.value, fullMotion.spread.value)
            .let { it.copy(bottom = it.bottom + fullPullDistance * (1f - fullMotion.drop.value.coerceIn(0f, 1f))) }
        return topAssistantMorphRect(sourceRect, destination, homeMotion.drop.value, homeMotion.spread.value)
    }

    fun homeShellRadiusPx(
        density: Density,
        geometry: Rect,
        homeCapsuleHeight: Dp,
        deviceCornerPx: Float,
        sourceRadiusPx: Float,
        sourceRect: Rect,
    ): Float = with(density) {
        if (isHomeFullScreenSettled()) return@with 0f
        val maxRadius = minOf(geometry.width, geometry.height) / 2f
        homeReturnFrame?.let {
            val round = agentSmoothStep(0.04f, 0.72f, homeReturnProgress.value)
            return@with (it.cornerRadius + (maxRadius - it.cornerRadius) * round).coerceIn(0f, maxRadius)
        }
        val full = fullMotion.spread.value.coerceIn(0f, 1f)
        val compactRadius = homeCapsuleHeight.toPx() / 2f
        val targetRadius = compactRadius + (deviceCornerPx - compactRadius) * full
        val originRadius = minOf(sourceRadiusPx, sourceRect.height / 2f)
        val open = homeMotion.drop.value.coerceIn(0f, 1f)
        (originRadius + (targetRadius - originRadius) * open).coerceAtMost(maxRadius)
    }

    fun homeMaterialBounds(
        sourceRect: Rect,
        homeCameraDock: Rect?,
        homeCompactRect: Rect,
        homeMaterialFullRect: Rect,
    ): Rect {
        homeReturnFrame?.let {
            return topAssistantCameraReturnRect(it.materialBounds, homeCameraDock ?: sourceRect, homeReturnProgress.value)
        }
        if (isHomeFullScreenSettled()) return homeMaterialFullRect
        val destination = topAssistantMorphRect(
            homeCompactRect,
            homeMaterialFullRect,
            fullMotion.drop.value,
            fullMotion.spread.value,
        ).let {
            it.copy(bottom = it.bottom + fullPullDistance * (1f - fullMotion.drop.value.coerceIn(0f, 1f)))
        }
        return topAssistantMorphRect(sourceRect, destination, homeMotion.drop.value, homeMotion.spread.value)
    }

    fun canStartPullToExpand(
        position: Offset,
        density: Density,
        geometryHeight: Float,
        homeHandleHeight: Dp,
        homeComposerWidth: Dp,
        homeResponseTop: Dp,
        homeHasReply: Boolean,
        canScrollBackward: Boolean,
    ): Boolean = with(density) {
        val handleTop = geometryHeight - homeHandleHeight.toPx()
        // The rightmost send/stop control owns a gesture that starts on it.
        val onSend = !homeHasReply && position.x >= (homeComposerWidth - 56.dp).toPx()
        !onSend && (!homeHasReply || position.y >= handleTop || (!canScrollBackward && position.y > homeResponseTop.toPx()))
    }

    fun onPullStart() {
        fullPullReturnJob?.cancel()
        fullPullHapticSent = false
    }

    fun onPullDistance(rawDistance: Float, density: Density, haptic: HapticFeedback) {
        fullPullDistance = assistantPullDistance(rawDistance, with(density) { 100.dp.toPx() })
        val crossed = fullPullDistance >= with(density) { 48.dp.toPx() }
        if (crossed && !fullPullHapticSent) {
            fullPullHapticSent = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        fullPullArmed = crossed
    }

    fun settleFullPull(commit: Boolean, hideKeyboard: () -> Unit) {
        if (commit && fullPullArmed) {
            hideKeyboard()
            homeFullScreen = true
        }
        fullPullArmed = false
        fullPullReturnJob?.cancel()
        fullPullReturnJob = scope.launch {
            AnimationState(fullPullDistance).animateTo(
                0f,
                tween(320, easing = CubicBezierEasing(0.20f, 0.72f, 0.26f, 1f)),
            ) { fullPullDistance = value }
        }
    }

    fun dismissAnimated(
        anchoredTabletConversation: Boolean,
        captureReturnFrame: () -> HomeAssistantReturnFrame,
        hideKeyboard: () -> Unit,
        onPrepareDismiss: () -> Unit,
        onDismiss: () -> Unit,
        afterDismiss: (() -> Unit)? = null,
    ) {
        if (closing) return
        if (homePresentation) {
            homeReturnFrame = captureReturnFrame()
        }
        closing = true
        hideKeyboard()
        // Give the host a closing hook, but keep the real source card hidden until the overlay
        // has fully returned. Showing it here creates a second stationary card under the Morph.
        onPrepareDismiss()
        scope.launch {
            coroutineScope {
                launch {
                    if (homePresentation) {
                        launch { homeReturnProgress.animateTopAssistantCameraReturn() }
                        expansion.animateTo(0f, tween(260))
                    } else {
                        expansion.animateTo(0f, tween(AgentMorphCloseDurationMillis, easing = LinearEasing))
                    }
                }
                if (!anchoredTabletConversation && !homePresentation) {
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
                if (homePresentation) {
                    launch {
                        homeMotion.animateTo(1f, overshoot = !homeInitiallyFullScreen)
                        homeEntranceFinished = true
                    }
                    expansion.animateTo(1f, tween(320))
                } else {
                    expansion.animateTo(1f, tween(AgentMorphOpenDurationMillis, easing = LinearEasing))
                }
            }
            if (!anchoredTabletConversation && !homePresentation) {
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
            if (!anchoredTabletConversation && !homePresentation) {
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

/** Renders the top/bottom progressive blur edge and header chrome sibling above the transcript card. */
@Composable
internal fun DayAgentTopChromeOverlay(
    config: ScheduleConfigEntity,
    homePresentation: Boolean,
    homeFullScreenSettled: Boolean,
    foreground: Color,
    sourceForeground: Color,
    providerName: String,
    adaptiveMetrics: HomeAdaptiveMetrics,
    inputInsets: FloatingInputInsets,
    homeInputHeight: Dp,
    homeTopBarHeight: Dp,
    homeWindowButtonSize: Dp,
    homeFinishedBackdrop: Backdrop,
    agentCardContentBackdrop: Backdrop,
    presentation: DayAgentDialogPresentationState,
    conversationGeometry: () -> Rect,
    homeShellShape: () -> Shape,
    dayShellShape: () -> Shape,
    onCollapseFullScreen: () -> Unit,
) {
    Box(
        Modifier.offset {
            val frame = conversationGeometry()
            IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
        }.assistantMorphBounds(conversationGeometry).graphicsLayer {
            shape = if (homePresentation) homeShellShape() else dayShellShape()
            clip = !homeFullScreenSettled
            alpha = if (homePresentation) {
                presentation.fullMotion.drop.value.coerceIn(0f, 1f) *
                    (if (presentation.closing) 1f - agentSmoothStep(0.06f, 0.45f, presentation.homeReturnProgress.value)
                    else presentation.homeMotion.drop.value.coerceIn(0f, 1f))
            } else {
                agentSmoothStep(0.38f, 0.92f, presentation.expansion.value)
            }
        }
    ) {
        ProgressiveBackdropBlur(
            backdrop = if (homePresentation) homeFinishedBackdrop else agentCardContentBackdrop,
            modifier = if (homePresentation) Modifier.align(Alignment.BottomCenter) else Modifier,
            tintColor = if (homePresentation) Color.Black else sourceForeground,
            height = if (homePresentation) inputInsets.bottom + homeInputHeight + 72.dp else 52.dp,
            blurRadius = 9.dp,
            tintIntensity = 0f,
            direction = if (homePresentation) ProgressiveBlurDirection.BottomToTop else ProgressiveBlurDirection.TopToBottom,
            topMaskFadeStart = 0.20f,
            radiusFadeStart = 0.10f,
            fallbackTintStops = listOf(0f to Color.Black.copy(alpha = 0.10f), 1f to Color.Transparent),
        )
        if (homePresentation) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(
                    top = adaptiveMetrics.safeTop + (homeTopBarHeight - 48.dp) / 2f,
                    end = SleepDownDesignTokens.SecondaryPage.HorizontalPadding - (48.dp - homeWindowButtonSize) / 2f,
                )
            ) {
                AgentWindowIconButton(
                    backdrop = homeFinishedBackdrop,
                    config = config,
                    collapse = true,
                    onClick = onCollapseFullScreen,
                )
            }
        } else {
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
                    Text(androidx.compose.ui.res.stringResource(com.xiaomanjun.sleepdownschedule.R.string.settings_day_agent), color = foreground, fontWeight = FontWeight.SemiBold)
                }
                Text(providerName, color = foreground.copy(alpha = 0.58f), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
