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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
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

internal data class HomeAssistantReturnFrame(
    val contentBounds: Rect,
    val materialBounds: Rect,
    val cornerRadius: Float,
)

@Immutable
internal data class DayAgentDialogSourceAppearance(
    val bounds: Rect,
    val cornerRadius: Dp,
    val visual: DayAgentCardVisual,
    val foreground: Color,
    val activityAccent: Color,
    val glassTokens: GlassTokens,
)

@Stable
private class DayAgentDialogComposerBoundsState {
    var inputCapsuleBounds by mutableStateOf(Rect.Zero)
    var pendingCapsulesHeightPx by mutableIntStateOf(0)
    var textInputBounds by mutableStateOf(Rect.Zero)
    var composerTextHeightPx by mutableIntStateOf(0)

    fun update(capsule: Rect?, text: Rect?, capsulesHeight: Int?, composerHeight: Int?) {
        if (capsule != null) inputCapsuleBounds = capsule
        if (text != null) textInputBounds = text
        if (capsulesHeight != null) pendingCapsulesHeightPx = capsulesHeight
        if (composerHeight != null) composerTextHeightPx = composerHeight
    }

    fun clearPendingCapsulesHeight() {
        pendingCapsulesHeightPx = 0
    }
}

@Composable
internal fun DayAgentConversationDialog(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    repository: DayAgentRepository,
    initialText: String,
    initialQuestion: String?,
    source: DayAgentDialogSourceAppearance,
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
    val composerBounds = remember { DayAgentDialogComposerBoundsState() }
    val dialogContext = LocalContext.current

    val backgroundRun by remember(config.id, facts.date) {
        DayAgentRunCoordinator.observe(config.id, facts.date)
    }.collectAsStateWithLifecycle()
    val streamingText = backgroundRun.streamingText
    val sending = backgroundRun.running
    val queuedInputs by remember(config.id, facts.date) {
        DayAgentRunCoordinator.observeInputs(config.id, facts.date)
    }.collectAsStateWithLifecycle()
    val controller = rememberDayAgentConversationController(
        context = dialogContext,
        scheduleId = config.id,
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
    val homeMotion = rememberTopAssistantMotion()
    val fullMotion = rememberTopAssistantMotion(if (homeInitiallyFullScreen) 1f else 0f)
    val presentation = remember(scope, homePresentation, homeInitiallyFullScreen, backgroundMotionState) {
        DayAgentDialogPresentationState(
            scope = scope,
            homePresentation = homePresentation,
            homeInitiallyFullScreen = homeInitiallyFullScreen,
            homeMotion = homeMotion,
            fullMotion = fullMotion,
            backgroundMotionState = backgroundMotionState,
        )
    }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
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
    val layout = rememberDayAgentDialogLayout(adaptiveMetrics, source.bounds, source.cornerRadius, homePresentation)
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
    val compactHomeInput = presentation.compactHomeInput()
    val homeEdgeInset = 8.dp
    val homeExpandedWidth = if (adaptiveMetrics.isLargeScreen) windowWidth * 0.5f else windowWidth
    val homeWidth = if (adaptiveMetrics.isLargeScreen) homeExpandedWidth else windowWidth - homeEdgeInset * 2f
    // Concentric with the display corners: equal top/side spacing, lens inside the black cap.
    val homeTop = homeEdgeInset
    val composerTextHeight = with(density) { composerBounds.composerTextHeightPx.toDp() }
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
    val visibleMessages = if (homePresentation && !presentation.fullConversationLayout) {
        remember(messages, controller.homeResponseStartId) {
            messages.drop(messages.indexOfLast { it.role == "user" } + 1)
                .filter { it.role == "assistant" && it.id > controller.homeResponseStartId }
        }
    } else messages
    val homeReplyTarget = with(density) {
        if (homeHasReply) {
            val answerHeight = presentation.homeAnswerHeightPx.toFloat().coerceIn(0f, homeAnswerLimit.toPx())
            (homeResponseTop.toPx() + answerHeight + homeHandleHeight.toPx() - homeCapsuleHeight.toPx()).coerceAtLeast(0f)
        } else 0f
    }
    fun homeCompactRect() = presentation.homeCompactRect(
        density, windowWidth, homeWidth, homeTop, homeCapsuleHeight, homeAnswerLimit, homeHandleHeight
    )
    val homeFullRect = with(density) {
        val left = (windowWidth - homeExpandedWidth).toPx() / 2f
        Rect(left, 0f, left + homeExpandedWidth.toPx(), windowHeight.toPx())
    }
    // Reading width may remain compact on tablets; the material always covers the window.
    val homeMaterialFullRect = with(density) { Rect(0f, 0f, windowWidth.toPx(), windowHeight.toPx()) }
    val homeFinalWidth = if (presentation.fullConversationLayout) homeExpandedWidth else homeWidth
    val homeFullScreenSettled = presentation.isHomeFullScreenSettled()
    // Text always measures in the final viewport; only the outside reveal changes each frame.
    val homeFinalHeight = if (presentation.fullConversationLayout) windowHeight else maxOf(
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
    fun homeComposerTopPx(): Float = presentation.homeComposerTopPx(
        density, homeInputTop, windowHeight, inputInsets, homeInputHeight
    )
    fun dayShellShape(): Shape = presentation.dayShellShape(density, sourceRadiusPx, targetRadiusPx)
    fun conversationGeometry(): Rect = presentation.conversationGeometry(
        density, adaptiveMetrics, sourceRect, targetRect, homeCameraDock, homeCompactRect(), homeFullRect
    )
    fun homeShellRadiusPx(): Float = presentation.homeShellRadiusPx(
        density, conversationGeometry(), homeCapsuleHeight, deviceCornerPx, sourceRadiusPx, sourceRect
    )
    fun homeShellShape(): Shape = RoundedRectangle(with(density) { homeShellRadiusPx().toDp() })
    fun homeMaterialBounds(): Rect = presentation.homeMaterialBounds(
        sourceRect, homeCameraDock, homeCompactRect(), homeMaterialFullRect
    )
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
        enabled = homePresentation && !presentation.homeFullScreen && !presentation.closing,
        canStart = { position ->
            presentation.canStartPullToExpand(
                position = position,
                density = density,
                geometryHeight = conversationGeometry().height,
                homeHandleHeight = homeHandleHeight,
                homeComposerWidth = homeComposerWidth,
                homeResponseTop = homeResponseTop,
                homeHasReply = homeHasReply,
                canScrollBackward = conversationListState.canScrollBackward,
            )
        },
        onStart = presentation::onPullStart,
        onDistance = { presentation.onPullDistance(it, density, haptic) },
        onRelease = { commit -> presentation.settleFullPull(commit) { keyboard?.hide() } }
    )
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        controller.handlePickedImages(uris)
    }
    DayAgentDialogLifecycleBridge(
        scheduleId = config.id,
        date = facts.date,
        homePresentation = homePresentation,
        anchoredTabletConversation = anchoredTabletConversation,
        presentation = presentation,
    )
    fun dismissAnimated(afterDismiss: (() -> Unit)? = null) {
        presentation.dismissAnimated(
            anchoredTabletConversation = anchoredTabletConversation,
            captureReturnFrame = { HomeAssistantReturnFrame(conversationGeometry(), homeMaterialBounds(), homeShellRadiusPx()) },
            hideKeyboard = { keyboard?.hide() },
            onPrepareDismiss = onPrepareDismiss,
            onDismiss = onDismiss,
            afterDismiss = afterDismiss,
        )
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
        if (queuedInputs.isEmpty() && controller.imageAttachments.isEmpty()) {
            composerBounds.clearPendingCapsulesHeight()
        }
    }
    val dialogStyle = DayAgentDialogStyle(
        config = config,
        foreground = foreground,
        answerTextStyle = answerTextStyle,
        backdrop = backdrop,
        composerBackdrop = composerBackdrop,
        agentInputBackdrop = agentInputBackdrop,
        homePresentation = homePresentation,
        compactHomeInput = compactHomeInput,
        fullConversationLayout = presentation.fullConversationLayout,
        anchoredTabletConversation = anchoredTabletConversation,
        homeFullScreen = presentation.homeFullScreen,
        homeHasReply = homeHasReply,
        closing = presentation.closing,
    )
    val dialogGeometry = DayAgentDialogGeometry(
        adaptiveMetrics = adaptiveMetrics,
        inputInsets = inputInsets,
        windowWidth = windowWidth,
        answerWidth = answerWidth,
        targetRect = targetRect,
        homeTopBarHeight = homeTopBarHeight,
        homeInputHeight = homeInputHeight,
        homeComposerWidth = homeComposerWidth,
        homeAnswerLimit = homeAnswerLimit,
        homeHandleHeight = homeHandleHeight,
        pendingCapsulesHeightPx = composerBounds.pendingCapsulesHeightPx,
    )
    val dialogMotion = DayAgentDialogMotion(
        homeDropProgress = { homeMotion.drop.value },
        fullDropProgress = { fullMotion.drop.value },
        homeResponseProgress = { presentation.homeResponseMotion.value },
        expansionProgress = { presentation.expansion.value },
        homeComposerTopPx = ::homeComposerTopPx,
        conversationGeometry = ::conversationGeometry,
    )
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
              else if (homePresentation && presentation.homeFullScreen) presentation.homeFullScreen = false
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
                    backdrop, config, androidx.compose.ui.graphics.RectangleShape,
                    useGlowMaterial = true,
                    nativeFollowLightIntensityScale = if (controller.homeResponseVisible && !presentation.homeFullScreen) 0.45f else 1f,
                    // The window-sized shell is already blurred. Keep its full-screen
                    // capture at half resolution, with the radius in screen pixels.
                    backdropSampleScale = 0.5f,
                    modifier = Modifier.matchParentSize(),
                    morphAllocation = homeSurfaceAllocation.takeUnless { homeFullScreenSettled },
                    shapeProvider = if (homeFullScreenSettled) null else ::homeShellShape,
                    edgeEffectsEnabled = !homeFullScreenSettled,
                    refractionEnabled = !presentation.closing && !presentation.homeFullScreen && !fullMotion.drop.isRunning,
                    surfaceFrame = {
                        ((homeInputTop - homeTop) * (1f - fullMotion.drop.value.coerceIn(0f, 1f))) to
                            (0.04f + 0.40f * (1f - presentation.homeResponseMotion.value.coerceIn(0f, 1f)) *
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
                         val raw = presentation.expansion.value.coerceIn(0f, 1f)
                         val sizeProgress = agentMorphSizeProgress(raw, presentation.closing)
                          alpha = when {
                              anchoredTabletConversation -> agentSmoothStep(0.08f, 0.26f, sizeProgress)
                              !homePresentation && !presentation.sourceOverlayReady -> 0f
                              else -> 1f
                          }
                          shape = if (homePresentation) homeShellShape() else dayShellShape()
                         clip = !homeFullScreenSettled &&
                             (!homePresentation || controller.homeResponseVisible || presentation.homeFullScreen || homeMotion.drop.isRunning)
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
                        config = config,
                        modifier = Modifier.matchParentSize(),
                        sourceCornerRadius = source.cornerRadius,
                        shape = ::dayShellShape,
                        sourceTokens = source.glassTokens,
                        expansion = presentation.expansion.asState()
                    ) {
                        if (!anchoredTabletConversation) {
                            // Draw the compact accent in the shell's live bounds throughout the handoff.
                            Box(Modifier.fillMaxSize()
                                .graphicsLayer { alpha = presentation.daySourceAlpha() }
                                .dayAgentCardSurface(source.visual, source.activityAccent, RectangleShape,
                                    LocalNativeMaterialSurfaceActive.current))
                        }
                    }
                }
                if (!homePresentation && !anchoredTabletConversation) {
                    DayAgentCardVisualContent(
                        visual = source.visual,
                        foreground = source.foreground,
                        activityAccent = source.activityAccent,
                        drawSurface = false,
                        modifier = Modifier
                            .fixedAssistantContentSize(
                                with(density) { sourceRect.width.toDp() },
                                with(density) { sourceRect.height.toDp() }
                            )
                            .graphicsLayer {
                                val raw = presentation.expansion.value.coerceIn(0f, 1f)
                                 alpha = presentation.daySourceAlpha()
                                val blurPx = 5.dp.toPx() * agentSmoothStep(0f, 0.56f, raw)
                                compositingStrategy = CompositingStrategy.Offscreen
                                renderEffect = if (blurPx > 0.01f) {
                                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                } else null
                            }
                    )
                }
                  if (!homePresentation || controller.homeResponseVisible || presentation.fullConversationLayout) Column(
                      Modifier
                          .then(if (homePresentation) Modifier.fixedAssistantContentSize(homeFinalWidth, homeFinalHeight)
                              else Modifier.fixedAssistantContentSize(answerWidth, answerMaxHeight))
                          .graphicsLayer {
                              val raw = presentation.expansion.value.coerceIn(0f, 1f)
                              alpha = if (presentation.closing) {
                                  // Crossfade to the final compact card while the Dialog is still
                                  // the uppermost window. At the real-card handoff (0.32), no
                                  // clipped conversation content remains.
                                  agentSmoothStep(0.32f, 0.56f, raw)
                              } else {
                                  agentSmoothStep(0.10f, 0.38f, raw)
                              }
                              if (homePresentation) alpha *= presentation.homeConversationAlpha()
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
                                  if (presentation.fullConversationLayout) 0.dp else homeResponseTop
                              } else 16.dp,
                              end = if (homePresentation) 22.dp else 16.dp,
                              bottom = if (homePresentation && presentation.fullConversationLayout)
                                  0.dp
                                  else if (homePresentation) homeHandleHeight else 0.dp
                          ),
                     verticalArrangement = Arrangement.spacedBy(if (homePresentation && !presentation.fullConversationLayout) 0.dp else 10.dp)
                  ) {
                      DayAgentConversationTranscript(
                          dialogContext = dialogContext,
                          controller = controller,
                          style = dialogStyle,
                          geometry = dialogGeometry,
                          facts = facts,
                          messages = messages,
                          visibleMessages = visibleMessages,
                          backgroundRun = backgroundRun,
                          streamingAnswer = streamingParts.answer,
                          initialText = initialText,
                          sourceVisual = source.visual,
                          sourceActivityAccent = source.activityAccent,
                          freeChatQuotaBucket = freeChatQuotaBucket,
                          conversationListState = conversationListState,
                          onHomeAnswerHeightChanged = { presentation.homeAnswerHeightPx = it },
                          onWeatherClick = onWeatherClick,
                          onRecallUserMessage = ::recallUserMessage,
                          onAgentAction = onAgentAction,
                          onDismissAnimated = ::dismissAnimated,
                      )
                 }
                DayAgentConversationAccessories(
                    conversationListState = conversationListState,
                    scope = scope,
                    style = dialogStyle,
                    geometry = dialogGeometry,
                    motion = dialogMotion,
                    onExpandFullScreen = { keyboard?.hide(); presentation.homeFullScreen = true },
                    onDismissAnimated = { dismissAnimated() },
                )
            }

              // Later siblings sample the finished card, never the wallpaper or themselves.
              if (!homePresentation || presentation.homeFullScreen) {
                  DayAgentTopChromeOverlay(
                      config = config,
                      homePresentation = homePresentation,
                      homeFullScreenSettled = homeFullScreenSettled,
                      foreground = foreground,
                      sourceForeground = source.foreground,
                      providerName = controller.providerName,
                      adaptiveMetrics = adaptiveMetrics,
                      inputInsets = inputInsets,
                      homeInputHeight = homeInputHeight,
                      homeTopBarHeight = homeTopBarHeight,
                      homeWindowButtonSize = homeWindowButtonSize,
                      homeFinishedBackdrop = homeFinishedBackdrop,
                      agentCardContentBackdrop = agentCardContentBackdrop,
                      presentation = presentation,
                      conversationGeometry = ::conversationGeometry,
                      homeShellShape = ::homeShellShape,
                      onCollapseFullScreen = { keyboard?.hide(); presentation.homeFullScreen = false },
                  )
              }

              val composerVisible by remember(homePresentation, controller.homeResponseVisible, presentation.homeFullScreen) { derivedStateOf {
                  !homePresentation || !controller.homeResponseVisible || presentation.homeFullScreen ||
                      presentation.homeResponseMotion.isRunning || fullMotion.drop.isRunning ||
                      presentation.homeResponseMotion.value < 1f || fullMotion.drop.value > 0.001f
              } }
              DayAgentComposerBar(
                  controller = controller,
                  style = dialogStyle,
                  geometry = dialogGeometry,
                  motion = dialogMotion,
                  facts = facts,
                  messages = messages,
                  queuedInputs = queuedInputs,
                  sending = sending,
                  composerVisible = composerVisible,
                  focusRequester = focusRequester,
                  runtimePickerState = runtimePickerState,
                  homeInputInteraction = homeInputInteraction,
                  homeExpandGesture = homeExpandGesture,
                  inputCapsuleBounds = composerBounds.inputCapsuleBounds,
                  textInputBounds = composerBounds.textInputBounds,
                  onBoundsChanged = composerBounds::update,
                  hasImportFileAction = onImportFile != null,
                  onPickImage = { imagePicker.launch("image/*") },
                  onPickImportFile = { importFilePicker.launch(arrayOf("*/*")) },
                  onSend = { send() },
                  onToggleSend = ::toggleSend,
                  onRecallUserMessage = ::recallUserMessage,
              )
                }
          DayAgentDialogMotionAndFocusEffects(
              homePresentation = homePresentation,
              anchoredTabletConversation = anchoredTabletConversation,
              presentation = presentation,
              controller = controller,
              fullMotion = fullMotion,
              homeReplyTarget = homeReplyTarget,
              focusRequester = focusRequester,
              keyboard = keyboard,
              initialQuestion = initialQuestion,
              conversationListState = conversationListState,
              messageCount = messages.size,
              streamingTextLength = streamingText.length,
              runStatuses = runStatuses,
              error = error,
              onOverlayReady = onOverlayReady,
              onSendInitialQuestion = ::send,
          )
       }
          }
      }

@Composable
private fun DayAgentDialogMotionAndFocusEffects(
    homePresentation: Boolean,
    anchoredTabletConversation: Boolean,
    presentation: DayAgentDialogPresentationState,
    controller: DayAgentConversationController,
    fullMotion: com.xiaomanjun.sleepdownschedule.glass.ui.TopAssistantMotion,
    homeReplyTarget: Float,
    focusRequester: FocusRequester,
    keyboard: androidx.compose.ui.platform.SoftwareKeyboardController?,
    initialQuestion: String?,
    conversationListState: androidx.compose.foundation.lazy.LazyListState,
    messageCount: Int,
    streamingTextLength: Int,
    runStatuses: List<com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus>,
    error: String?,
    onOverlayReady: () -> Unit,
    onSendInitialQuestion: (String) -> Unit,
) {
    LaunchedEffect(presentation.homeFullScreen) {
        val expanding = presentation.homeFullScreen
        presentation.fullScreenMotionFinished = false
        if (!expanding) controller.attachmentMenuExpanded = false
        val target = if (expanding) 1f else 0f
        if (fullMotion.drop.value != target || fullMotion.spread.value != target) {
            fullMotion.animateTo(target, overshoot = false)
        }
        presentation.fullScreenMotionFinished = expanding
    }
    LaunchedEffect(controller.homeResponseVisible) {
        val target = if (controller.homeResponseVisible) 1f else 0f
        presentation.homeResponseMotion.animateTo(
            target,
            topAssistantBezierSpec(presentation.homeResponseMotion.value, target, vertical = true),
        )
    }
    LaunchedEffect(homePresentation, homeReplyTarget, presentation.homeFullScreen) {
        if (homePresentation && !presentation.homeFullScreen) {
            presentation.homeReplyHeight.animateTo(
                homeReplyTarget,
                tween(150, easing = CubicBezierEasing(0.16f, 0.80f, 0.24f, 1f)),
            )
        }
    }
    LaunchedEffect(presentation.closing) {
        if (presentation.closing) return@LaunchedEffect
        presentation.runEntrance(anchoredTabletConversation, onOverlayReady)
        if (presentation.closing) return@LaunchedEffect
        if (!homePresentation || (!controller.homeResponseVisible && !presentation.homeFullScreen)) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
        initialQuestion?.takeIf { it.isNotBlank() }?.let(onSendInitialQuestion)
    }
    LaunchedEffect(messageCount, streamingTextLength, runStatuses, error, presentation.fullConversationLayout) {
        if (!homePresentation || presentation.fullConversationLayout) return@LaunchedEffect
        withFrameNanos { }
        val lastIndex = conversationListState.layoutInfo.totalItemsCount - 1
        if (lastIndex >= 0) {
            conversationListState.scrollToItem(lastIndex, Int.MAX_VALUE)
        }
    }
}
