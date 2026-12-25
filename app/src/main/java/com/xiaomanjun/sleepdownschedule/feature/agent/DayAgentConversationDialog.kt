package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.shapes.RoundedRectangle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.overlay.AppOverlayEntry
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.providerLabel
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.rememberAiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.ComposerFocus
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.assistantMorphBounds
import com.xiaomanjun.sleepdownschedule.glass.ui.fixedAssistantContentSize
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import kotlin.math.roundToInt

internal data class DayAgentDialogSourceAppearance(
    val bounds: Rect,
    val cornerRadius: Dp,
    val visual: DayAgentCardVisual,
    val foreground: Color,
    val activityAccent: Color,
    val glassTokens: GlassTokens,
    val foregroundLayer: CardForeground? = null,
)

@Stable
private class DayAgentDialogComposerBoundsState {
    var inputCapsuleBounds by mutableStateOf(Rect.Zero)
    var pendingCapsulesHeightPx by mutableIntStateOf(0)
    var composerHeightPx by mutableIntStateOf(0)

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
    onWeatherClick: (() -> Unit)? = null,
    onImportFile: ((List<android.net.Uri>) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val composerFocus = remember { ComposerFocus() }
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
    )
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val effectiveFreeAiQuota = freeAiQuotaState ?: remember(dialogContext) {
        FreeAiQuotaStore.current(dialogContext)
    }
    val isManagedFreeAi = AiProviderPresets.isManagedFreeId(controller.agentAiSettings.profile.id)
    val freeChatQuotaBucket = if (isManagedFreeAi) effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.CHAT) else null
    val runtimePickerState = rememberAiRuntimePickerState()
    val presentation = remember(scope, backgroundMotionState) {
        DayAgentDialogPresentationState(
            scope = scope,
            backgroundMotionState = backgroundMotionState,
        )
    }
    val conversationListState = rememberLazyListState()
    val foreground = LocalAdaptiveGlass.current.contentColor
    val answerTextStyle = MaterialTheme.typography.bodyMedium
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
    val adaptiveMetrics = remember { liveAdaptiveMetrics }
    val windowWidth = adaptiveMetrics.screenWidth
    val layout = rememberDayAgentDialogLayout(adaptiveMetrics, source.bounds, source.cornerRadius)
    val anchoredTabletConversation = layout.anchoredTabletConversation
    val sourceRect = layout.sourceRect
    val targetRect = layout.targetRect
    val sourceRadiusPx = layout.sourceRadiusPx
    val targetRadiusPx = layout.targetRadiusPx
    val answerWidth = layout.answerWidth
    val answerMaxHeight = layout.answerMaxHeight
    val inputInsets = rememberFloatingInputInsets()
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    fun dayShellShape(): Shape = presentation.dayShellShape(density, sourceRadiusPx, targetRadiusPx)
    fun conversationGeometry(): Rect = presentation.conversationGeometry(
        density, adaptiveMetrics, sourceRect, targetRect
    )

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        controller.handlePickedImages(uris)
    }
    DayAgentDialogLifecycleBridge(
        scheduleId = config.id,
        date = facts.date,
        anchoredTabletConversation = anchoredTabletConversation,
        presentation = presentation,
    )
    fun dismissAnimated(afterDismiss: (() -> Unit)? = null) {
        presentation.dismissAnimated(
            anchoredTabletConversation = anchoredTabletConversation,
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
            facts = facts,
            questionOverride = questionOverride,
        )
    }

    fun recallUserMessage(messageId: Long) {
        controller.recallUserMessage(
            messageId = messageId,
            facts = facts,
            onFocusInput = composerFocus::request,
        )
    }

    fun toggleSend() {
        controller.toggleSend(
            sending = sending,
            facts = facts,
        )
    }

    val streamingParts = remember(streamingText) { agentMessageParts(streamingText) }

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
        composerBackdrop = agentInputBackdrop,
        agentInputBackdrop = agentInputBackdrop,
        fullPageStyle = false,
        anchoredTabletConversation = anchoredTabletConversation,
    )
    val dialogGeometry = DayAgentDialogGeometry(
        adaptiveMetrics = adaptiveMetrics,
        inputInsets = inputInsets,
        windowWidth = windowWidth,
        answerWidth = answerWidth,
        targetRect = targetRect,
        composerOverlap = with(density) {
            val capsule = composerBounds.inputCapsuleBounds
            if (capsule.isEmpty) 0.dp else {
                val top = capsule.top - composerBounds.pendingCapsulesHeightPx
                (targetRect.bottom - top).coerceIn(0f, targetRect.height.coerceAtLeast(0f)).toDp()
            }
        },
        fullPageTopBarHeight = 0.dp,
        fullPageInputHeight = 0.dp,
        fullPageComposerWidth = answerWidth,
        pendingCapsulesHeightPx = composerBounds.pendingCapsulesHeightPx,
    )
    val dialogMotion = DayAgentDialogMotion(
        expansionProgress = { presentation.expansion.value },
        fullPageComposerTopPx = { 0f },
    )
    AppOverlayEntry(
        visible = true,
        renderInRootScaffold = true,
    ) {
        BackHandler {
            if (imeBottomPx > 0) keyboard?.hide()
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
                Box(
                    modifier = Modifier
                        .offset {
                            val geometry = conversationGeometry()
                            IntOffset(geometry.left.roundToInt(), geometry.top.roundToInt())
                        }
                        .assistantMorphBounds(::conversationGeometry)
                        .graphicsLayer {
                            val raw = presentation.expansion.value.coerceIn(0f, 1f)
                            val sizeProgress = agentMorphSizeProgress(raw, presentation.closing)
                            alpha = when {
                                anchoredTabletConversation -> agentSmoothStep(0.08f, 0.26f, sizeProgress)
                                !presentation.sourceOverlayReady -> 0f
                                else -> 1f
                            }
                            shape = dayShellShape()
                            clip = true
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    // The scroll-to-latest button samples the completed card. Recording it here
                    // would create a RenderNode cycle as soon as the list can scroll forward.
                    Box(Modifier.matchParentSize().glassBackdropProducer(agentCardContentBackdrop)) {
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
                                DayAgentMorphCard(
                                    source, presentation, sourceRadiusPx, targetRadiusPx
                                )
                            }
                        }
                        Column(
                            Modifier
                                .fixedAssistantContentSize(answerWidth, answerMaxHeight)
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
                                    val blurPx = 5.dp.toPx() * (
                                        1f - agentSmoothStep(0.38f, 0.92f, raw)
                                    )
                                    compositingStrategy = if (blurPx > 0.01f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                                    renderEffect = if (blurPx > 0.01f) {
                                        BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                    } else null
                                }
                                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 0.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DayAgentConversationTranscript(
                                dialogContext = dialogContext,
                                controller = controller,
                                style = dialogStyle,
                                geometry = dialogGeometry,
                                facts = facts,
                                messages = messages,
                                backgroundRun = backgroundRun,
                                streamingAnswer = streamingParts.answer,
                                initialText = initialText,
                                sourceVisual = source.visual,
                                sourceActivityAccent = source.activityAccent,
                                freeChatQuotaBucket = freeChatQuotaBucket,
                                conversationListState = conversationListState,
                                onWeatherClick = onWeatherClick,
                                onRecallUserMessage = ::recallUserMessage,
                                onAgentAction = onAgentAction,
                                onDismissAnimated = ::dismissAnimated,
                            )
                        }
                    }
                    DayAgentConversationAccessories(
                        conversationListState = conversationListState,
                        scope = scope,
                        style = dialogStyle,
                        geometry = dialogGeometry,
                    )
                }

                // Later siblings sample the finished card, never the wallpaper or themselves.
                DayAgentTopChromeOverlay(
                    foreground = foreground,
                    sourceForeground = source.foreground,
                    providerName = controller.agentAiSettings.profile.providerLabel(),
                    agentCardContentBackdrop = agentCardContentBackdrop,
                    presentation = presentation,
                    conversationGeometry = ::conversationGeometry,
                    dayShellShape = ::dayShellShape,
                )

                CompositionLocalProvider(
                    LocalSettingsPopupBackdrop provides agentCardContentBackdrop,
                    LocalCenteredDialogSceneBackdrop provides agentCardContentBackdrop,
                ) {
                    DayAgentComposerBar(
                        controller = controller,
                        style = dialogStyle,
                        geometry = dialogGeometry,
                        motion = dialogMotion,
                        facts = facts,
                        queuedInputs = queuedInputs,
                        sending = sending,
                        composerFocus = composerFocus,
                        runtimePickerState = runtimePickerState,
                        inputCapsuleBounds = composerBounds.inputCapsuleBounds,
                        onBoundsChanged = { composerBounds.inputCapsuleBounds = it },
                        onPendingHeightChanged = { composerBounds.pendingCapsulesHeightPx = it },
                        onHeightChanged = { composerBounds.composerHeightPx = it },
                        hasImportFileAction = onImportFile != null,
                        onPickImage = { imagePicker.launch("image/*") },
                        onPickImportFile = { importFilePicker.launch(arrayOf("*/*")) },
                        onSend = { send() },
                        onToggleSend = ::toggleSend,
                    )
                }
            }
            LaunchedEffect(presentation.closing) {
                if (presentation.closing) return@LaunchedEffect
                presentation.runEntrance(anchoredTabletConversation, onOverlayReady)
                if (presentation.closing) return@LaunchedEffect
                composerFocus.request()
                initialQuestion?.takeIf { it.isNotBlank() }?.let(::send)
            }
        }
    }
}

/** The popup redraws the changing glass but reuses the card's laid-out foreground. */
@Composable
internal fun DayAgentMorphCard(
    source: DayAgentDialogSourceAppearance,
    presentation: DayAgentDialogPresentationState,
    sourceRadiusPx: Float,
    targetRadiusPx: Float
) {
    val foreground = source.foregroundLayer?.layer ?: return
    val visible by remember(presentation) { derivedStateOf { presentation.daySourceAlpha() > 0f } }
    if (!visible) return

    val density = LocalDensity.current
    val radius by remember(presentation, sourceRadiusPx, targetRadiusPx) {
        derivedStateOf { presentation.dayShellRadiusPx(sourceRadiusPx, targetRadiusPx) }
    }
    val shape = RoundedRectangle(with(density) { radius.toDp() })
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                alpha = presentation.daySourceAlpha()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .dayAgentCardSurface(source.visual, source.activityAccent, shape, LocalNativeMaterialSurfaceActive.current)
    )
    Box(
        Modifier
            .fixedAssistantContentSize(
                with(density) { source.bounds.width.toDp() },
                with(density) { source.bounds.height.toDp() }
            )
            .graphicsLayer {
                alpha = presentation.daySourceAlpha()
                val blurPx = 5.dp.toPx() * (1f - alpha)
                renderEffect = if (blurPx > 0.01f) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
            }
            .drawBehind { drawLayer(foreground) }
    )
}
