package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.icons.CouiIcons
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.rememberAiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentWindowIconButton
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation
import com.xiaomanjun.sleepdownschedule.glass.GlassTransitionEnvelope
import com.xiaomanjun.sleepdownschedule.glass.GlassTransitionGeometry
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.glassMorphHost
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.TopAssistantSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.animateTopAssistantCameraReturn
import com.xiaomanjun.sleepdownschedule.glass.ui.assistantMorphBounds
import com.xiaomanjun.sleepdownschedule.glass.ui.fixedAssistantContentSize
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberTopAssistantMotion
import com.xiaomanjun.sleepdownschedule.glass.ui.topAssistantBezierSpec
import com.xiaomanjun.sleepdownschedule.glass.ui.topAssistantCameraReturnRect
import com.xiaomanjun.sleepdownschedule.glass.ui.topAssistantMorphRect
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_EXIT_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BACKGROUND_OPEN_DURATION
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundExitEasing
import com.xiaomanjun.sleepdownschedule.transition.legacy.BackgroundOpenEasing
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

private data class HomeAssistantReturnFrame(
    val contentBounds: Rect,
    val materialBounds: Rect,
    val cornerRadius: Float,
)

@Composable
internal fun DayAgentConversationDialog(
    state: AppState,
    backdrop: Backdrop?,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    repository: DayAgentRepository,
    initialText: String,
    initialQuestion: String?,
    sourceBounds: Rect,
    sourceCornerRadius: Dp,
    sourceVisual: DayAgentCardVisual,
    sourceForeground: Color,
    sourceActivityAccent: Color,
    sourceGlassTokens: GlassTokens,
    backgroundMotionState: DayAgentBackgroundMotionState,
    onAgentAction: AgentActionHandler,
    onOverlayReady: () -> Unit,
    onPrepareDismiss: () -> Unit,
    onDismiss: () -> Unit,
    homePresentation: Boolean = false,
    homeCameraDock: Rect? = null,
    homeInitiallyFullScreen: Boolean = false,
    onWeatherClick: (() -> Unit)? = null,
    onImportFile: ((List<android.net.Uri>) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var inputCapsuleBounds by remember { mutableStateOf(Rect.Zero) }
    var pendingCapsulesHeightPx by remember { mutableIntStateOf(0) }
    var textInputBounds by remember { mutableStateOf(Rect.Zero) }
    var closing by remember { mutableStateOf(false) }
    val dialogContext = LocalContext.current
    DayAgentHostWindowEffect(homePresentation)

    val backgroundRun by remember(state.config.id, facts.date) {
        DayAgentRunCoordinator.observe(state.config.id, facts.date)
    }.collectAsStateWithLifecycle()
    val streamingText = backgroundRun.streamingText
    val sending = backgroundRun.running
    val queuedInputs by remember(state.config.id, facts.date) {
        DayAgentRunCoordinator.observeInputs(state.config.id, facts.date)
    }.collectAsStateWithLifecycle()
    val controller = rememberDayAgentConversationController(
        context = dialogContext,
        scheduleId = state.config.id,
        date = facts.date,
        repository = repository,
        scope = scope,
        initialSending = sending,
    )
    val runStatuses = backgroundRun.statuses
    val error = backgroundRun.error
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val effectiveFreeAiQuota = freeAiQuotaState ?: remember(dialogContext) {
        FreeAiQuotaStore.current(dialogContext)
    }
    val isManagedFreeAi = AiProviderPresets.isManagedFreeId(controller.agentAiSettings.profile.id)
    val freeChatQuotaBucket = if (isManagedFreeAi) effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.CHAT) else null
    val runtimePickerState = rememberAiRuntimePickerState()
    val expansion = remember { Animatable(0f) }
    var sourceOverlayReady by remember { mutableStateOf(false) }
    val homeMotion = rememberTopAssistantMotion()
    val homeReturnProgress = remember { Animatable(0f) }
    var homeReturnFrame by remember { mutableStateOf<HomeAssistantReturnFrame?>(null) }
    val fullMotion = rememberTopAssistantMotion(if (homeInitiallyFullScreen) 1f else 0f)
    var homeFullScreen by remember { mutableStateOf(homeInitiallyFullScreen) }
    val fullConversationLayout by remember(fullMotion) {
        derivedStateOf { fullMotion.drop.value >= 0.46f }
    }
    var homeEntranceFinished by remember { mutableStateOf(false) }
    var fullScreenMotionFinished by remember { mutableStateOf(homeInitiallyFullScreen) }
    val homeResponseMotion = remember { Animatable(0f) }
    var homeAnswerHeightPx by remember { mutableIntStateOf(0) }
    val homeReplyHeight = remember { Animatable(0f) }
    var fullPullDistance by remember { mutableFloatStateOf(0f) }
    var fullPullArmed by remember { mutableStateOf(false) }
    var fullPullHapticSent by remember { mutableStateOf(false) }
    var fullPullReturnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(homeFullScreen) {
        val expanding = homeFullScreen
        fullScreenMotionFinished = false
        if (!expanding) controller.attachmentMenuExpanded = false
        val target = if (expanding) 1f else 0f
        if (fullMotion.drop.value != target || fullMotion.spread.value != target) {
            fullMotion.animateTo(target, overshoot = false)
        }
        fullScreenMotionFinished = expanding
    }
    LaunchedEffect(controller.homeResponseVisible) {
        val target = if (controller.homeResponseVisible) 1f else 0f
        homeResponseMotion.animateTo(target, topAssistantBezierSpec(homeResponseMotion.value, target, vertical = true))
    }
    val conversationListState = rememberLazyListState()
    val foreground = if (homePresentation) Color.White else LocalAdaptiveGlass.current.contentColor
    val answerTextStyle = if (homePresentation) MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp, lineHeight = 24.sp
    ) else MaterialTheme.typography.bodyMedium
    val agentCardContentBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "day-agent-card-content"
    )
    val agentInputBackdrop = if (backdrop != null) {
        rememberGlassCombinedBackdrop(backdrop, agentCardContentBackdrop)
    } else null
    val density = LocalDensity.current
    val liveAdaptiveMetrics = rememberHomeAdaptiveMetrics()
    // Keep one valid geometry snapshot for the lifetime of this overlay. Some devices briefly
    // publish transitional window bounds while focus moves between apps or system pickers.
    val adaptiveMetrics = if (homePresentation) liveAdaptiveMetrics else remember { liveAdaptiveMetrics }
    val windowWidth = adaptiveMetrics.screenWidth
    val windowHeight = adaptiveMetrics.screenHeight
    val layout = rememberDayAgentDialogLayout(adaptiveMetrics, sourceBounds, sourceCornerRadius, homePresentation)
    val anchoredTabletConversation = layout.anchoredTabletConversation
    val sourceRect = layout.sourceRect
    val targetRect = layout.targetRect
    val sourceRadiusPx = layout.sourceRadiusPx
    val targetRadiusPx = layout.targetRadiusPx
    val answerWidth = layout.answerWidth
    val answerMaxHeight = layout.answerMaxHeight
    val inputInsets = rememberFloatingInputInsets()
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val deviceCornerPx = deviceScreenCornerRadiusPx()
    val compactHomeInput = homePresentation && !homeFullScreen
    val homeEdgeInset = 8.dp
    val homeExpandedWidth = if (adaptiveMetrics.isLargeScreen) windowWidth * 0.5f else windowWidth
    val homeWidth = if (adaptiveMetrics.isLargeScreen) homeExpandedWidth else windowWidth - homeEdgeInset * 2f
    // Concentric with the display corners: equal top/side spacing, lens inside the black cap.
    val homeTop = homeEdgeInset
    var composerTextHeightPx by remember { mutableIntStateOf(0) }
    val composerTextHeight = with(density) { composerTextHeightPx.toDp() }
    val homeInputTargetHeight = maxOf(56.dp, composerTextHeight + 24.dp)
    val homeInputHeight by animateDpAsState(homeInputTargetHeight,
        tween(180, easing = CubicBezierEasing(0.20f, 0.72f, 0.26f, 1f)), label = "agent-composer-height")
    // Lift the input into the camera cap instead of reserving a separate status-bar row.
    val homeInputTop = homeTop + 8.dp
    val homeCapsuleHeight = homeInputHeight + 16.dp
    val homeAvailableBottom = windowHeight - inputInsets.bottom - 8.dp
    val homeTopBarHeight = SleepDownDesignTokens.SecondaryPage.CompactTopBarHeight
    val homeWindowButtonSize = SleepDownDesignTokens.SecondaryPage.BackButtonSize
    val homeHandleHeight = 32.dp
    val homeResponseTop = maxOf(20.dp, adaptiveMetrics.safeTop - homeTop + 4.dp)
    val homeAnswerLimit = minOf(
        windowHeight * 0.52f,
        homeAvailableBottom - homeTop - homeResponseTop - homeHandleHeight
    ).coerceAtLeast(1.dp)
    val homeHasReply = controller.homeResponseVisible
    // The compact result shows this answer; the full page retains the shared, complete history.
    val visibleMessages = if (homePresentation && !fullConversationLayout) {
        remember(messages, controller.homeResponseStartId) {
            messages.drop(messages.indexOfLast { it.role == "user" } + 1)
                .filter { it.role == "assistant" && it.id > controller.homeResponseStartId }
        }
    } else messages
    val homeReplyTarget = with(density) {
        if (homeHasReply) {
            val answerHeight = homeAnswerHeightPx.toFloat()
                .coerceIn(0f, homeAnswerLimit.toPx())
            (homeResponseTop.toPx() + answerHeight + homeHandleHeight.toPx() - homeCapsuleHeight.toPx()).coerceAtLeast(0f)
        }
        else 0f
    }
    LaunchedEffect(homePresentation, homeReplyTarget, homeFullScreen) {
        if (homePresentation && !homeFullScreen) homeReplyHeight.animateTo(
            homeReplyTarget, tween(150, easing = CubicBezierEasing(0.16f, 0.80f, 0.24f, 1f))
        )
    }
    fun homeCompactRect() = with(density) {
        val left = (windowWidth - homeWidth).toPx() / 2f
        val replyHeight = homeReplyHeight.value.coerceIn(0f, homeAnswerLimit.toPx() + homeHandleHeight.toPx())
        Rect(left, homeTop.toPx(), left + homeWidth.toPx(), (homeTop + homeCapsuleHeight).toPx() + replyHeight)
    }
    val homeFullRect = with(density) {
        val left = (windowWidth - homeExpandedWidth).toPx() / 2f
        Rect(left, 0f, left + homeExpandedWidth.toPx(), windowHeight.toPx())
    }
    // Reading width may remain compact on tablets; the material always covers the window.
    val homeMaterialFullRect = with(density) { Rect(0f, 0f, windowWidth.toPx(), windowHeight.toPx()) }
    val homeFinalWidth = if (fullConversationLayout) homeExpandedWidth else homeWidth
    val homeFullScreenSettled = homePresentation && homeFullScreen && !closing &&
        homeEntranceFinished && fullScreenMotionFinished
    // Text always measures in the final viewport; only the outside reveal changes each frame.
    val homeFinalHeight = if (fullConversationLayout) windowHeight else maxOf(
        homeCapsuleHeight, homeResponseTop + homeAnswerLimit + homeHandleHeight
    )
    val homeComposerWidth = minOf(homeExpandedWidth - 16.dp, homeWidth - 8.dp)
    val homeSurfaceEnvelope = remember(homeMaterialFullRect, sourceRect, density.density) {
        GlassTransitionEnvelope.covering(listOf(
            GlassTransitionGeometry(sourceRect, 0f), GlassTransitionGeometry(homeMaterialFullRect, 0f)
        ), with(density) { 56.dp.toPx() })
    }
    val homeInputLightInset = rememberUpdatedState(with(density) {
        Offset((windowWidth - homeWidth).toPx() / 2f + (homeWidth - homeComposerWidth).toPx() / 2f,
            homeInputTop.toPx()) - homeSurfaceEnvelope.boundsInRoot.topLeft
    })
    val homeInputLightRadius = rememberUpdatedState(with(density) { minOf(homeWidth, homeCapsuleHeight).toPx() * 1.5f })
    val homeInputInteraction = remember(scope, density.density) {
        InteractiveHighlight(
            animationScope = scope,
            position = { _, pointer -> pointer + homeInputLightInset.value },
            radius = { homeInputLightRadius.value },
            ambientAlpha = 0.035f,
            spotAlpha = 0.10f,
            pressProgressAnimationSpec = tween(320, easing = CubicBezierEasing(0.32f, 0f, 0.24f, 1f)),
            positionAnimationSpec = tween(260, easing = CubicBezierEasing(0.22f, 0.65f, 0.28f, 1f))
        )
    }
    fun homeComposerTopPx(): Float = with(density) {
        val p = fullMotion.drop.value.coerceIn(0f, 1f)
        val compactY = homeInputTop.toPx()
        val fullY = windowHeight.toPx() - inputInsets.bottomPx - 8.dp.toPx() - homeInputHeight.toPx()
        compactY + (fullY - compactY) * p
    }
    fun dayShellShape(): Shape {
        val sizeProgress = agentMorphSizeProgress(expansion.value.coerceIn(0f, 1f), closing)
        val corner = agentSmoothStep(0.04f, 0.90f, sizeProgress)
        val radius = sourceRadiusPx + (targetRadiusPx - sourceRadiusPx) * corner
        return RoundedRectangle(with(density) { radius.toDp() })
    }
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
    fun conversationGeometry(): Rect {
        if (!homePresentation) {
            val raw = expansion.value.coerceIn(0f, 1f)
            return agentMorphGeometry(sourceRect, targetRect,
                agentMorphPositionProgress(raw, closing), agentMorphSizeProgress(raw, closing),
                with(density) { adaptiveMetrics.animationArc.toPx() })
        }
        homeReturnFrame?.let {
            return topAssistantCameraReturnRect(it.contentBounds, homeCameraDock ?: sourceRect,
                homeReturnProgress.value)
        }
        if (homeFullScreenSettled) return homeFullRect
        val destination = topAssistantMorphRect(homeCompactRect(), homeFullRect, fullMotion.drop.value, fullMotion.spread.value)
            .let { it.copy(bottom = it.bottom + fullPullDistance * (1f - fullMotion.drop.value.coerceIn(0f, 1f))) }
        return topAssistantMorphRect(sourceRect, destination, homeMotion.drop.value, homeMotion.spread.value)
    }
    fun homeShellRadiusPx(): Float = with(density) {
        if (homeFullScreenSettled) return@with 0f
        val geometry = conversationGeometry()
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
        (originRadius + (targetRadius - originRadius) * open)
            .coerceAtMost(maxRadius)
    }
    fun homeShellShape(): Shape = RoundedRectangle(with(density) { homeShellRadiusPx().toDp() })
    fun settleFullPull(commit: Boolean) {
        if (commit && fullPullArmed) {
            keyboard?.hide()
            homeFullScreen = true
        }
        fullPullArmed = false
        fullPullReturnJob?.cancel()
        fullPullReturnJob = scope.launch {
            androidx.compose.animation.core.AnimationState(fullPullDistance).animateTo(
                0f, tween(320, easing = CubicBezierEasing(0.20f, 0.72f, 0.26f, 1f))
            ) { fullPullDistance = value }
        }
    }
    fun homeMaterialBounds(): Rect {
        homeReturnFrame?.let {
            return topAssistantCameraReturnRect(it.materialBounds, homeCameraDock ?: sourceRect,
                homeReturnProgress.value)
        }
        if (homeFullScreenSettled) return homeMaterialFullRect
        val destination = topAssistantMorphRect(homeCompactRect(), homeMaterialFullRect,
            fullMotion.drop.value, fullMotion.spread.value).let {
            it.copy(bottom = it.bottom + fullPullDistance * (1f - fullMotion.drop.value.coerceIn(0f, 1f)))
        }
        return topAssistantMorphRect(sourceRect, destination, homeMotion.drop.value, homeMotion.spread.value)
    }
    val homeGeometry = rememberUpdatedState<() -> GlassTransitionGeometry> {
        GlassTransitionGeometry(homeMaterialBounds(), homeShellRadiusPx().coerceAtLeast(0f))
    }
    val homeSurfaceAllocation = remember(homeSurfaceEnvelope) {
        GlassMorphAllocation(
            homeSurfaceEnvelope,
            geometry = { homeGeometry.value() }, paddingPx = with(density) { 56.dp.toPx() }
        )
    }
    val homeSurfaceBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "home-agent-surface")
    val homeFinishedBackdrop = rememberGlassCombinedBackdrop(homeSurfaceBackdrop, agentCardContentBackdrop)
    val composerBackdrop = if (homePresentation) homeFinishedBackdrop else agentInputBackdrop
    val homeExpandGesture = Modifier.assistantPullGesture(
        enabled = homePresentation && !homeFullScreen && !closing,
        canStart = { position ->
            val handleTop = conversationGeometry().height - with(density) { homeHandleHeight.toPx() }
            // The rightmost send/stop control owns a gesture that starts on it.
            val onSend = !homeHasReply && position.x >= with(density) { (homeComposerWidth - 56.dp).toPx() }
            !onSend && (!homeHasReply || position.y >= handleTop || (!conversationListState.canScrollBackward &&
                position.y > with(density) { homeResponseTop.toPx() }))
        },
        onStart = { fullPullReturnJob?.cancel(); fullPullHapticSent = false },
        onDistance = {
            fullPullDistance = assistantPullDistance(it, with(density) { 100.dp.toPx() })
            val crossed = fullPullDistance >= with(density) { 48.dp.toPx() }
            if (crossed && !fullPullHapticSent) {
                fullPullHapticSent = true
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            }
            fullPullArmed = crossed
        },
        onRelease = ::settleFullPull
    )
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        controller.handlePickedImages(uris)
    }
    DisposableEffect(state.config.id, facts.date) {
        DayAgentRunCoordinator.setConversationVisible(
            state.config.id,
            facts.date,
            true
        )
        onDispose {
            DayAgentRunCoordinator.setConversationVisible(
                state.config.id,
                facts.date,
                false
            )
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        DayAgentRunCoordinator.setConversationVisible(
            state.config.id,
            facts.date,
            true
        )
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        DayAgentRunCoordinator.setConversationVisible(
            state.config.id,
            facts.date,
            false
        )
        if (!closing) {
            scope.launch {
                expansion.snapTo(1f)
                if (!anchoredTabletConversation && !homePresentation) {
                    backgroundMotionState.progress.snapTo(1f)
                    backgroundMotionState.backgroundZoom.snapTo(DayAgentBackgroundZoomRestScale)
                }
            }
        }
    }
    fun dismissAnimated(afterDismiss: (() -> Unit)? = null) {
        if (closing) return
        if (homePresentation) {
            homeReturnFrame = HomeAssistantReturnFrame(conversationGeometry(), homeMaterialBounds(), homeShellRadiusPx())
        }
        closing = true
        keyboard?.hide()
        // Give the host a closing hook, but keep the real source card hidden until the overlay
        // has fully returned. Showing it here creates a second stationary card under the Morph.
        onPrepareDismiss()
        scope.launch {
            coroutineScope {
                launch {
                    if (homePresentation) {
                        launch { homeReturnProgress.animateTopAssistantCameraReturn() }
                        expansion.animateTo(0f, tween(260))
                    } else expansion.animateTo(
                        0f,
                        tween(AgentMorphCloseDurationMillis, easing = LinearEasing)
                    )
                }
                if (!anchoredTabletConversation && !homePresentation) {
                    launch {
                        backgroundMotionState.progress.animateTo(
                            0f,
                            tween(BACKGROUND_EXIT_DURATION, easing = BackgroundExitEasing)
                        )
                    }
                }
                // Mirror the open: the background keeps easing back after the card has
                // collapsed, so closing reads as the home surface settling home rather
                // than snapping with the card.
                if (!anchoredTabletConversation && !homePresentation) {
                    launch {
                        backgroundMotionState.backgroundZoom.animateTo(
                            1f,
                            tween(
                                DayAgentBackgroundZoomCloseDurationMillis,
                                easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f)
                            )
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

    val importFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty() && onImportFile != null) dismissAnimated { onImportFile(uris) }
    }

    fun send(questionOverride: String? = null) {
        controller.send(
            sending = sending,
            messages = messages,
            facts = facts,
            homePresentation = homePresentation,
            hideKeyboard = { keyboard?.hide() },
            questionOverride = questionOverride,
        )
    }

    fun recallUserMessage(messageId: Long) {
        controller.recallUserMessage(
            messageId = messageId,
            facts = facts,
            homePresentation = homePresentation,
            compactHomeInput = compactHomeInput,
            onFocusInput = {
                focusRequester.requestFocus()
                keyboard?.show()
            },
        )
    }

    fun toggleSend() {
        controller.toggleSend(
            sending = sending,
            messages = messages,
            facts = facts,
            homePresentation = homePresentation,
            hideKeyboard = { keyboard?.hide() },
        )
    }

    val streamingParts = remember(streamingText) { agentMessageParts(streamingText) }

    val overlayVisible = remember { mutableStateOf(true) }
    LaunchedEffect(queuedInputs.isEmpty(), controller.imageAttachments.isEmpty()) {
        if (queuedInputs.isEmpty() && controller.imageAttachments.isEmpty()) pendingCapsulesHeightPx = 0
    }
    PopupLayout(
        visible = overlayVisible,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableWindowDim = false,
        enableBackHandler = false,
        renderInRootScaffold = true
    ) {
          BackHandler {
              if (homePresentation && controller.attachmentMenuExpanded) controller.attachmentMenuExpanded = false
              else if (homePresentation && imeBottomPx > 0) keyboard?.hide()
              else if (homePresentation && homeFullScreen) homeFullScreen = false
              else dismissAnimated()
          }
          Box(Modifier.fillMaxSize().then(inputInsets.viewportModifier)) {
              Box(
                  Modifier
                      .fillMaxSize()
                      .clickable(
                          interactionSource = remember { MutableInteractionSource() },
                          indication = null,
                          onClick = ::dismissAnimated
                      )
              ) {
            if (homePresentation) Box(
                (if (homeFullScreenSettled) Modifier.matchParentSize() else Modifier.glassMorphHost(homeSurfaceAllocation))
                    .glassBackdropProducer(homeSurfaceBackdrop)
            ) {
                TopAssistantSurface(
                    backdrop, state.config, androidx.compose.ui.graphics.RectangleShape,
                    useGlowMaterial = true,
                    nativeFollowLightIntensityScale = if (controller.homeResponseVisible && !homeFullScreen) 0.45f else 1f,
                    // The window-sized shell is already blurred. Keep its full-screen
                    // capture at half resolution, with the radius in screen pixels.
                    backdropSampleScale = 0.5f,
                    modifier = Modifier.matchParentSize(),
                    morphAllocation = homeSurfaceAllocation.takeUnless { homeFullScreenSettled },
                    shapeProvider = if (homeFullScreenSettled) null else ::homeShellShape,
                    edgeEffectsEnabled = !homeFullScreenSettled,
                    refractionEnabled = !closing && !homeFullScreen && !fullMotion.drop.isRunning,
                    surfaceFrame = {
                        ((homeInputTop - homeTop) * (1f - fullMotion.drop.value.coerceIn(0f, 1f))) to
                            (0.04f + 0.40f * (1f - homeResponseMotion.value.coerceIn(0f, 1f)) *
                                (1f - fullMotion.drop.value.coerceIn(0f, 1f)))
                    },
                    interactiveHighlight = homeInputInteraction.takeIf { compactHomeInput && !controller.homeResponseVisible }
                )
            }
            Box(
                modifier = Modifier
                    .offset {
                        val geometry = conversationGeometry()
                        IntOffset(geometry.left.roundToInt(), geometry.top.roundToInt())
                    }
                    .assistantMorphBounds(::conversationGeometry)
                    .then(homeExpandGesture)
                     .graphicsLayer {
                         val raw = expansion.value.coerceIn(0f, 1f)
                         val sizeProgress = agentMorphSizeProgress(raw, closing)
                          alpha = when {
                              anchoredTabletConversation -> agentSmoothStep(0.08f, 0.26f, sizeProgress)
                              !homePresentation && !sourceOverlayReady -> 0f
                              else -> 1f
                          }
                          shape = if (homePresentation) homeShellShape() else dayShellShape()
                         clip = !homeFullScreenSettled &&
                             (!homePresentation || controller.homeResponseVisible || homeFullScreen || homeMotion.drop.isRunning)
                     }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    // Record only the expanded card. Inputs below sample this plus the base home
                    // layer; they must never fall through to wallpaper-only sampling.
                    .glassBackdropProducer(agentCardContentBackdrop)
             ) {
                if (!homePresentation) {
                    DayAgentDialogMaterial(
                        backdrop = backdrop,
                        config = state.config,
                        modifier = Modifier.matchParentSize(),
                        sourceCornerRadius = sourceCornerRadius,
                        shape = ::dayShellShape,
                        sourceTokens = sourceGlassTokens,
                        expansion = expansion.asState()
                    ) {
                        if (!anchoredTabletConversation) {
                            // Draw the compact accent in the shell's live bounds throughout the handoff.
                            Box(Modifier.fillMaxSize()
                                .graphicsLayer { alpha = daySourceAlpha() }
                                .dayAgentCardSurface(sourceVisual, sourceActivityAccent, RectangleShape,
                                    LocalNativeMaterialSurfaceActive.current))
                        }
                    }
                }
                if (!homePresentation && !anchoredTabletConversation) {
                    DayAgentCardVisualContent(
                        visual = sourceVisual,
                        foreground = sourceForeground,
                        activityAccent = sourceActivityAccent,
                        drawSurface = false,
                        modifier = Modifier
                            .fixedAssistantContentSize(
                                with(density) { sourceRect.width.toDp() },
                                with(density) { sourceRect.height.toDp() }
                            )
                            .graphicsLayer {
                                val raw = expansion.value.coerceIn(0f, 1f)
                                 alpha = daySourceAlpha()
                                val blurPx = 5.dp.toPx() * agentSmoothStep(0f, 0.56f, raw)
                                compositingStrategy = CompositingStrategy.Offscreen
                                renderEffect = if (blurPx > 0.01f) {
                                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                } else null
                            }
                    )
                }
                  if (!homePresentation || controller.homeResponseVisible || fullConversationLayout) Column(
                      Modifier
                          .then(if (homePresentation) Modifier.fixedAssistantContentSize(homeFinalWidth, homeFinalHeight)
                              else Modifier.fixedAssistantContentSize(answerWidth, answerMaxHeight))
                          .graphicsLayer {
                              val raw = expansion.value.coerceIn(0f, 1f)
                              alpha = if (closing) {
                                  // Crossfade to the final compact card while the Dialog is still
                                  // the uppermost window. At the real-card handoff (0.32), no
                                  // clipped conversation content remains.
                                  agentSmoothStep(0.32f, 0.56f, raw)
                              } else {
                                  agentSmoothStep(0.10f, 0.38f, raw)
                              }
                              if (homePresentation) alpha *= homeConversationAlpha()
                              val blurPx = 5.dp.toPx() * (
                                  1f - agentSmoothStep(0.38f, 0.92f, raw)
                              )
                              compositingStrategy = if (blurPx > 0.01f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                              renderEffect = if (blurPx > 0.01f) {
                                  BlurEffect(blurPx, blurPx, TileMode.Clamp)
                              } else null
                          }
                          .padding(
                              start = if (homePresentation) 22.dp else 16.dp,
                              top = if (homePresentation) {
                                  if (fullConversationLayout) 0.dp else homeResponseTop
                              } else 16.dp,
                              end = if (homePresentation) 22.dp else 16.dp,
                              bottom = if (homePresentation && fullConversationLayout)
                                  0.dp
                                  else if (homePresentation) homeHandleHeight else 0.dp
                          ),
                     verticalArrangement = Arrangement.spacedBy(if (homePresentation && !fullConversationLayout) 0.dp else 10.dp)
                  ) {
                      DayAgentConversationTranscript(
                          dialogContext = dialogContext,
                          controller = controller,
                          config = state.config,
                          facts = facts,
                          messages = messages,
                          visibleMessages = visibleMessages,
                          backgroundRun = backgroundRun,
                          streamingText = streamingText,
                          streamingAnswer = streamingParts.answer,
                          initialText = initialText,
                          sourceVisual = sourceVisual,
                          sourceActivityAccent = sourceActivityAccent,
                          foreground = foreground,
                          answerTextStyle = answerTextStyle,
                          backdrop = backdrop,
                          freeChatQuotaBucket = freeChatQuotaBucket,
                          conversationListState = conversationListState,
                          adaptiveMetrics = adaptiveMetrics,
                          inputInsets = inputInsets,
                          homePresentation = homePresentation,
                          fullConversationLayout = fullConversationLayout,
                          anchoredTabletConversation = anchoredTabletConversation,
                          homeTopBarHeight = homeTopBarHeight,
                          homeInputHeight = homeInputHeight,
                          homeAnswerLimit = homeAnswerLimit,
                          pendingCapsulesHeightPx = pendingCapsulesHeightPx,
                          onHomeAnswerHeightChanged = { homeAnswerHeightPx = it },
                          onWeatherClick = onWeatherClick,
                          onRecallUserMessage = ::recallUserMessage,
                          onAgentAction = onAgentAction,
                          onDismissAnimated = ::dismissAnimated,
                      )
                 }
                DayAgentConversationAccessories(
                    conversationListState = conversationListState,
                    scope = scope,
                    composerBackdrop = composerBackdrop,
                    foreground = foreground,
                    inputInsets = inputInsets,
                    homePresentation = homePresentation,
                    fullConversationLayout = fullConversationLayout,
                    anchoredTabletConversation = anchoredTabletConversation,
                    homeFullScreen = homeFullScreen,
                    homeHasReply = homeHasReply,
                    closing = closing,
                    homeInputHeight = homeInputHeight,
                    homeHandleHeight = homeHandleHeight,
                    pendingCapsulesHeightPx = pendingCapsulesHeightPx,
                    homeResponseProgress = { homeResponseMotion.value },
                    onExpandFullScreen = { keyboard?.hide(); homeFullScreen = true },
                    onDismissAnimated = { dismissAnimated() },
                )
            }

              // Later siblings sample the finished card, never the wallpaper or themselves.
              if (!homePresentation || homeFullScreen) Box(
                  Modifier.offset {
                      val frame = conversationGeometry()
                      IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
                  }.assistantMorphBounds(::conversationGeometry).graphicsLayer {
                      shape = if (homePresentation) homeShellShape() else RoundedCornerShape(32.dp)
                      clip = !homeFullScreenSettled
                      alpha = if (homePresentation) fullMotion.drop.value.coerceIn(0f, 1f) *
                          (if (closing) 1f - agentSmoothStep(0.06f, 0.45f, homeReturnProgress.value)
                            else homeMotion.drop.value.coerceIn(0f, 1f))
                          else agentSmoothStep(0.38f, 0.92f, expansion.value)
                  }
              ) {
                  ProgressiveBackdropBlur(
                      backdrop = if (homePresentation) homeFinishedBackdrop else agentCardContentBackdrop,
                      modifier = if (homePresentation) Modifier.align(Alignment.BottomCenter) else Modifier,
                      tintColor = if (homePresentation) Color.Black else sourceForeground,
                      height = if (homePresentation)
                          inputInsets.bottom +
                              homeInputHeight + 72.dp else 52.dp,
                      blurRadius = 9.dp,
                      tintIntensity = 0f,
                      direction = if (homePresentation) ProgressiveBlurDirection.BottomToTop
                          else ProgressiveBlurDirection.TopToBottom,
                      topMaskFadeStart = 0.20f,
                      radiusFadeStart = 0.10f,
                      fallbackTintStops = listOf(0f to Color.Black.copy(alpha = 0.10f), 1f to Color.Transparent)
                  )
                  if (homePresentation) {
                      Box(
                          Modifier.align(Alignment.TopEnd).padding(
                              top = adaptiveMetrics.safeTop + (homeTopBarHeight - 48.dp) / 2f,
                              end = SleepDownDesignTokens.SecondaryPage.HorizontalPadding - (48.dp - homeWindowButtonSize) / 2f
                          )
                      ) {
                          AgentWindowIconButton(
                              backdrop = homeFinishedBackdrop, config = state.config, collapse = true,
                              onClick = { keyboard?.hide(); homeFullScreen = false }
                          )
                      }
                  }
                  else Row(
                      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                      verticalAlignment = Alignment.CenterVertically
                  ) {
                      Row(
                          modifier = Modifier.weight(1f),
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                          verticalAlignment = Alignment.CenterVertically
                      ) {
                          Icon(
                              imageVector = CouiIcons.Filled.AI,
                              contentDescription = null,
                              modifier = Modifier.size(18.dp),
                              tint = Color.Unspecified
                          )
                          Text("AI 助理", color = foreground, fontWeight = FontWeight.SemiBold)
                      }
                      Text(controller.providerName, color = foreground.copy(alpha = 0.58f), style = MaterialTheme.typography.labelSmall)
                  }
              }


              val composerVisible by remember(homePresentation, controller.homeResponseVisible, homeFullScreen) { derivedStateOf {
                  !homePresentation || !controller.homeResponseVisible || homeFullScreen ||
                      homeResponseMotion.isRunning || fullMotion.drop.isRunning ||
                      homeResponseMotion.value < 1f || fullMotion.drop.value > 0.001f
              } }
              DayAgentComposerBar(
                  controller = controller,
                  config = state.config,
                  facts = facts,
                  messages = messages,
                  queuedInputs = queuedInputs,
                  sending = sending,
                  composerVisible = composerVisible,
                  homePresentation = homePresentation,
                  compactHomeInput = compactHomeInput,
                  anchoredTabletConversation = anchoredTabletConversation,
                  homeHasReply = homeHasReply,
                  composerBackdrop = composerBackdrop,
                  agentInputBackdrop = agentInputBackdrop,
                  foreground = foreground,
                  homeInputHeight = homeInputHeight,
                  homeComposerWidth = homeComposerWidth,
                  windowWidth = windowWidth,
                  answerWidth = answerWidth,
                  targetRect = targetRect,
                  inputInsets = inputInsets,
                  focusRequester = focusRequester,
                  runtimePickerState = runtimePickerState,
                  homeInputInteraction = homeInputInteraction,
                  homeExpandGesture = homeExpandGesture,
                  inputCapsuleBounds = inputCapsuleBounds,
                  onInputCapsuleBoundsChanged = { inputCapsuleBounds = it },
                  textInputBounds = textInputBounds,
                  onTextInputBoundsChanged = { textInputBounds = it },
                  pendingCapsulesHeightPx = pendingCapsulesHeightPx,
                  onPendingCapsulesHeightChanged = { pendingCapsulesHeightPx = it },
                  onComposerTextHeightChanged = { composerTextHeightPx = it },
                  homeDropProgress = { homeMotion.drop.value },
                  fullDropProgress = { fullMotion.drop.value },
                  homeResponseProgress = { homeResponseMotion.value },
                  expansionProgress = { expansion.value },
                  homeComposerTopPx = ::homeComposerTopPx,
                  conversationGeometry = ::conversationGeometry,
                  hasImportFileAction = onImportFile != null,
                  onPickImage = { imagePicker.launch("image/*") },
                  onPickImportFile = { importFilePicker.launch(arrayOf("*/*")) },
                  onSend = { send() },
                  onToggleSend = ::toggleSend,
                  onRecallUserMessage = ::recallUserMessage,
              )
                }
          LaunchedEffect(closing) {
               if (closing) return@LaunchedEffect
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
                     } else expansion.animateTo(
                          1f,
                          tween(AgentMorphOpenDurationMillis, easing = LinearEasing)
                     )
                 }
                  if (!anchoredTabletConversation && !homePresentation) {
                      launch {
                          backgroundMotionState.progress.animateTo(
                              1f,
                              tween(BACKGROUND_OPEN_DURATION, easing = BackgroundOpenEasing)
                          )
                      }
                  }
                 // The background depth trails the card on a longer ease-out so it keeps
                 // receding after the card has opened — the inertial pull on the home surface.
                  if (!anchoredTabletConversation && !homePresentation) {
                      launch {
                          backgroundMotionState.backgroundZoom.animateTo(
                              DayAgentBackgroundZoomRestScale,
                              tween(
                                  DayAgentBackgroundZoomOpenDurationMillis,
                                  easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f)
                              )
                          )
                      }
                  }
             }
              if (closing) return@LaunchedEffect
              if (!homePresentation || (!controller.homeResponseVisible && !homeFullScreen)) {
                 focusRequester.requestFocus()
                 keyboard?.show()
             }
             initialQuestion?.takeIf { it.isNotBlank() }?.let(::send)
         }
       LaunchedEffect(messages.size, streamingText.length, runStatuses, error, fullConversationLayout) {
           if (!homePresentation || fullConversationLayout) return@LaunchedEffect
           withFrameNanos { }
           val lastIndex = conversationListState.layoutInfo.totalItemsCount - 1
           if (lastIndex >= 0) {
               conversationListState.scrollToItem(lastIndex, Int.MAX_VALUE)
           }
       }
          }
      }
 }
