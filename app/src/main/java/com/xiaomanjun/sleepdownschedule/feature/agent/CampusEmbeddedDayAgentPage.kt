package com.xiaomanjun.sleepdownschedule.feature.agent

import android.Manifest
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.CouiGradientDirection
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.couiToolbarFeedback
import com.itos.coui.effect.drawCouiGradientBackdrop
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.icons.CouiIcons
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LocalCouiToolbarBackdrop
import com.itos.coui.topappbar.TopAppBar
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.rememberGlassWindowBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ProvideGlowControlMaterialsIfAvailable
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberHapticOverscrollFactory
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.rememberAiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.ComposerFocus
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownPopupHost
import java.time.LocalDateTime

private val EmbeddedAgentNeutralScheme = CouiPresets.Dark.copy(
    background = Color.Transparent,
    surface = Color.Transparent,
    card = Color.Transparent,
    container = Color.Transparent,
    onSurface = Color(0xF0FFFFFF),
    onSurfaceVariant = Color(0xADFFFFFF),
    outlineVariant = Color(0x2AFFFFFF),
    accent = Color(0xFFEAEAEA),
    onAccent = Color(0xE6000000),
    accentOnSurface = Color(0xF0FFFFFF),
)

/**
 * Full-screen Day Agent conversation hosted inside Campus Control Center's shared card-to-page
 * morph container so expanding/collapsing matches all other Campus Life cards identically.
 */
@Composable
internal fun CampusEmbeddedDayAgentPage(
    state: AppState,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onAgentAction: AgentActionHandler,
    onImportFile: (List<Uri>) -> Unit,
    onDismissToHome: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val config = state.config
    val now = remember { LocalDateTime.now() }
    val date = now.toLocalDate()

    val preferencesVersion by DayAgentPreferences.changes.collectAsStateWithLifecycle(0L)
    val weatherEnabled = remember(preferencesVersion) { DayAgentPreferences.isWeatherEnabled(context) }
    val repository = remember(context) { DayAgentRepository(context.applicationContext) }
    val weatherRepository = remember(context) { DayAgentWeatherRepository(context.applicationContext) }
    var weatherPermissionGranted by remember(weatherRepository) {
        mutableStateOf(weatherRepository.hasLocationPermission())
    }
    val requestWeatherPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> weatherPermissionGranted = granted }
    var weather by remember(weatherEnabled) {
        mutableStateOf(if (weatherEnabled) DayAgentWeatherStore.load(context) else null)
    }
    val aiVersion by AiImportSettingsStore.changes.collectAsStateWithLifecycle()
    val hasAi = remember(aiVersion) {
        AiImportSettingsStore.resolveAvailableSettings(context) != null ||
            AiImportSettingsStore.load(context).profile.id == AiProviderPresets.dailyFree.id
    }
    LaunchedEffect(weatherEnabled, weatherPermissionGranted, date) {
        if (weatherEnabled) weather = weatherRepository.getWeather()
        if (DayAgentRenderCache.shouldCleanup(date)) repository.cleanup(date)
    }

    val facts = remember(state.courses, state.periods, state.config, state.schedules, date, weather, now) {
        DayAgentRenderCache.facts(
            state, date, weather,
            state.schedules.firstOrNull { it.id == state.config.id }?.name,
            context,
        ).copy(now = now)
    }
    val messages by remember(repository, config.id, date) {
        repository.observeMessages(config.id, date)
    }.collectAsStateWithLifecycle(emptyList())
    val backgroundRun by remember(config.id, date) {
        DayAgentRunCoordinator.observe(config.id, date)
    }.collectAsStateWithLifecycle()
    val queuedInputs by remember(config.id, date) {
        DayAgentRunCoordinator.observeInputs(config.id, date)
    }.collectAsStateWithLifecycle()

    val freeAiChatHint = rememberFreeAiChatCardHint(hasAi)
    val presentation = rememberDayAgentPresentation(
        facts, false, true, weatherEnabled, weatherPermissionGranted, hasAi, !hasAi,
        assistantStatusHint = freeAiChatHint,
    )
    val controller = rememberDayAgentConversationController(
        context = context,
        scheduleId = config.id,
        date = date,
        repository = repository,
        scope = scope,
    )
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val effectiveFreeAiQuota = freeAiQuotaState ?: remember(context) { FreeAiQuotaStore.current(context) }
    val isManagedFreeAi = AiProviderPresets.isManagedFreeId(controller.agentAiSettings.profile.id)
    val freeChatQuotaBucket = if (isManagedFreeAi) effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.CHAT) else null
    val runtimePickerState = rememberAiRuntimePickerState()
    val composerFocus = remember { ComposerFocus() }
    val conversationListState = rememberLazyListState()
    val streamingParts = remember(backgroundRun.streamingText) { agentMessageParts(backgroundRun.streamingText) }

    var inputCapsuleBounds by remember { mutableStateOf(Rect.Zero) }
    var pendingCapsulesHeightPx by remember { mutableIntStateOf(0) }
    var composerHeightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(queuedInputs.isEmpty(), controller.imageAttachments.isEmpty()) {
        if (queuedInputs.isEmpty() && controller.imageAttachments.isEmpty()) pendingCapsulesHeightPx = 0
    }

    DayAgentHostWindowEffect()
    DisposableEffect(config.id, date) {
        DayAgentRunCoordinator.setConversationVisible(config.id, date, true)
        onDispose { DayAgentRunCoordinator.setConversationVisible(config.id, date, false) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        DayAgentRunCoordinator.setConversationVisible(config.id, date, true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        DayAgentRunCoordinator.setConversationVisible(config.id, date, false)
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        controller.handlePickedImages(uris)
    }
    val importFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            keyboard?.hide()
            onDismissToHome()
            onImportFile(uris)
        }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    BackHandler {
        when {
            controller.attachmentMenuExpanded -> controller.attachmentMenuExpanded = false
            imeBottomPx > 0 -> keyboard?.hide()
            else -> {
                keyboard?.hide()
                onBack()
            }
        }
    }

    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val materialEnabled = Build.VERSION.SDK_INT >= 31 && !superPerformance &&
        (!usesGlow || couiMaterialEnabled)
    val pageUnderlay = panelBackdrop ?: backdrop
    val panelCouiBackdrop = pageUnderlay?.let { rememberCouiGlassBackdrop(it) }
    val bodyCouiBackdrop = rememberCouiBackdrop(
        parent = panelCouiBackdrop,
        diagnosticName = "campus-agent-body",
        isolateContent = true,
    )
    val overlayBackdrop = rememberGlassWindowBackdrop(bodyCouiBackdrop)
    val overscrollFactory = rememberHapticOverscrollFactory()

    val adaptiveMetrics = rememberHomeAdaptiveMetrics()
    val inputInsets = rememberFloatingInputInsets()
    val homeInputHeight = maxOf(56.dp, with(density) { composerHeightPx.toDp() })
    val homeTopBarHeight = CouiTopAppBarDefaults.height

    fun send() {
        controller.send(
            sending = backgroundRun.running,
            facts = facts,
            hideKeyboardOnSend = true,
            hideKeyboard = { keyboard?.hide() },
        )
    }

    fun toggleSend() {
        controller.toggleSend(
            sending = backgroundRun.running,
            facts = facts,
            hideKeyboardOnSend = true,
            hideKeyboard = { keyboard?.hide() },
        )
    }

    fun recallUserMessage(messageId: Long) {
        controller.recallUserMessage(
            messageId = messageId,
            facts = facts,
            onFocusInput = composerFocus::request,
        )
    }

    CouiTheme(
        darkTheme = true,
        colorScheme = EmbeddedAgentNeutralScheme,
        materialTint = Color.Transparent,
    ) {
        ProvideGlowControlMaterialsIfAvailable {
            @OptIn(ExperimentalFoundationApi::class)
            CompositionLocalProvider(
                LocalOverscrollFactory provides overscrollFactory,
                LocalCouiMaterialEnabled provides materialEnabled,
                LocalSettingsPopupBackdrop provides overlayBackdrop,
                LocalCenteredDialogSceneBackdrop provides overlayBackdrop,
            ) {
                SleepDownPopupHost(parent = panelCouiBackdrop) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(inputInsets.viewportModifier),
                    ) {
                        val windowWidth = maxWidth
                        val windowHeight = maxHeight
                        val homeExpandedWidth = if (adaptiveMetrics.isLargeScreen) {
                            maxOf(windowWidth * 0.5f, minOf(windowWidth, 360.dp))
                        } else windowWidth
                        val topBarSideInset = if (adaptiveMetrics.isLargeScreen) {
                            ((windowWidth - homeExpandedWidth) / 2f).coerceAtLeast(0.dp)
                        } else 0.dp
                        val homeWidth = if (adaptiveMetrics.isLargeScreen) homeExpandedWidth else windowWidth - 16.dp
                        val homeComposerWidth = minOf(homeExpandedWidth - 16.dp, homeWidth - 8.dp)
                        val fullRect = with(density) {
                            Rect(0f, 0f, windowWidth.toPx(), windowHeight.toPx())
                        }
                        val answerTextStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                        )
                        val dialogStyle = DayAgentDialogStyle(
                            config = config,
                            foreground = Color.White,
                            answerTextStyle = answerTextStyle,
                            backdrop = pageUnderlay,
                            composerBackdrop = overlayBackdrop,
                            agentInputBackdrop = overlayBackdrop,
                            fullPageStyle = true,
                            anchoredTabletConversation = false,
                        )
                        val dialogGeometry = DayAgentDialogGeometry(
                            adaptiveMetrics = adaptiveMetrics,
                            inputInsets = inputInsets,
                            windowWidth = windowWidth,
                            answerWidth = homeExpandedWidth,
                            targetRect = fullRect,
                            composerOverlap = 0.dp,
                            fullPageTopBarHeight = homeTopBarHeight,
                            fullPageInputHeight = homeInputHeight,
                            fullPageComposerWidth = homeComposerWidth,
                            pendingCapsulesHeightPx = pendingCapsulesHeightPx,
                        )
                        val dialogMotion = DayAgentDialogMotion(
                            expansionProgress = { 1f },
                            fullPageComposerTopPx = {
                                with(density) { (windowHeight - inputInsets.bottom - homeInputHeight - 8.dp).toPx() }
                            },
                        )

                        // Producer: full-bleed scrolling transcript recorded into native CouiBackdrop.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (materialEnabled) Modifier.couiBackdrop(bodyCouiBackdrop) else Modifier),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = homeExpandedWidth)
                                    .fillMaxSize()
                                    .padding(horizontal = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DayAgentConversationTranscript(
                                    dialogContext = context,
                                    controller = controller,
                                    style = dialogStyle,
                                    geometry = dialogGeometry,
                                    facts = facts,
                                    messages = messages,
                                    backgroundRun = backgroundRun,
                                    streamingAnswer = streamingParts.answer,
                                    initialText = presentation.initialText,
                                    sourceVisual = presentation.visual,
                                    sourceActivityAccent = presentation.accent,
                                    freeChatQuotaBucket = freeChatQuotaBucket,
                                    conversationListState = conversationListState,
                                    onWeatherClick = if (weatherEnabled && weather == null && !weatherPermissionGranted) {
                                        { requestWeatherPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                                    } else null,
                                    onRecallUserMessage = ::recallUserMessage,
                                    onAgentAction = onAgentAction,
                                    onDismissAnimated = { after ->
                                        keyboard?.hide()
                                        onDismissToHome()
                                        after?.invoke()
                                    },
                                )
                            }
                        }

                        // Top sibling: COUI TopAppBar with native progressive blur matching Campus secondary pages.
                        ProvideCouiBackdrop(bodyCouiBackdrop) {
                            TopAppBar(
                                modifier = Modifier.align(Alignment.TopCenter),
                                contentModifier = Modifier.padding(horizontal = topBarSideInset),
                                dark = true,
                                useCouiBlur = true,
                                backdrop = bodyCouiBackdrop,
                                colors = CouiTopAppBarDefaults.colors(
                                    backgroundColor = Color.Transparent,
                                    titleColor = EmbeddedAgentNeutralScheme.onSurface,
                                    navigationIconColor = EmbeddedAgentNeutralScheme.onSurface,
                                    actionIconColor = EmbeddedAgentNeutralScheme.onSurface,
                                    dark = true,
                                ),
                                navigationIcon = {
                                    val toolbarBackdrop = LocalCouiToolbarBackdrop.current
                                    val toolbarGlassBackdrop = toolbarBackdrop?.let { rememberGlassWindowBackdrop(it) } ?: overlayBackdrop
                                    when {
                                        materialEnabled && usesGlow && Build.VERSION.SDK_INT >= 34 -> {
                                            val contourEnabled = LocalCouiContourGlowEnabled.current
                                            val contour = remember(contourEnabled) {
                                                if (contourEnabled) CouiContour(style = CouiContourStyle.MaterialCircle) else null
                                            }
                                            val paint = remember(contour) { contour?.let { Paint(Paint.ANTI_ALIAS_FLAG) } }
                                            val motion = rememberCouiTouchMotion(true)
                                            val press = rememberCouiPressMotion()
                                            val source = remember { MutableInteractionSource() }
                                            val (lightInput, drawLight) = rememberCouiSpotlight(true, SpotlightPreset.OpaqueSmall2, true)
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .graphicsLayer {
                                                        translationX = motion.translationX.value
                                                        translationY = motion.translationY.value
                                                        scaleX = motion.scaleX.value + press.scale.value - 1f
                                                        scaleY = motion.scaleY.value + press.scale.value - 1f
                                                    }
                                                    .couiTouchMotion(motion, true)
                                                    .couiPressMotion(press, true)
                                                    .then(lightInput)
                                                    .clip(CircleShape)
                                                    .drawWithCache {
                                                        val activePaint = if (contour != null && paint != null &&
                                                            size.width > 1f && size.height > 1f
                                                        ) {
                                                            paint.shader = contour.shader(
                                                                size = size,
                                                                density = this.density,
                                                                radiusPx = size.minDimension * 0.5f,
                                                                cornerWeight = 2f,
                                                                surfaceColor = Color.Transparent,
                                                                innerGlowAlpha = 0.08f,
                                                                lineAlpha = 0.44f,
                                                                effectAlpha = 1f,
                                                                lineWidthPx = 1.85f * this.density,
                                                            )
                                                            paint
                                                        } else null
                                                        onDrawWithContent {
                                                            drawRect(Color(0x8A505259))
                                                            if (activePaint != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                                                                drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, activePaint)
                                                            }
                                                            drawLight?.invoke(this)
                                                            drawContent()
                                                        }
                                                    }
                                                    .couiToolbarFeedback(true, source, true)
                                                    .clickable(source, null, role = Role.Button) {
                                                        keyboard?.hide()
                                                        onBack()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = CouiIcons.Back,
                                                    contentDescription = stringResource(R.string.action_back),
                                                    modifier = Modifier.size(24.dp),
                                                    tint = EmbeddedAgentNeutralScheme.onSurface,
                                                )
                                            }
                                        }
                                        materialEnabled && !usesGlow -> {
                                            LiquidButton(
                                                onClick = { keyboard?.hide(); onBack() },
                                                backdrop = toolbarGlassBackdrop,
                                                modifier = Modifier.size(40.dp),
                                                height = 40.dp,
                                                shape = Capsule(),
                                                surfaceColor = Color(0x45494C54),
                                                contentPadding = PaddingValues(0.dp),
                                                darkOverride = true,
                                            ) {
                                                Icon(
                                                    imageVector = CouiIcons.Back,
                                                    contentDescription = stringResource(R.string.action_back),
                                                    modifier = Modifier.size(24.dp),
                                                    tint = EmbeddedAgentNeutralScheme.onSurface,
                                                )
                                            }
                                        }
                                        else -> {
                                            val source = remember { MutableInteractionSource() }
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .couiButtonFeedback(dark = true, interactionSource = source, enabled = true)
                                                    .clickable(source, null, role = Role.Button) {
                                                        keyboard?.hide()
                                                        onBack()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = CouiIcons.Back,
                                                    contentDescription = stringResource(R.string.action_back),
                                                    modifier = Modifier.size(24.dp),
                                                    tint = EmbeddedAgentNeutralScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                },
                                title = {
                                    CouiText(
                                        text = stringResource(R.string.campus_service_ai_assistant),
                                        kind = CouiTextKind.TopBar,
                                        color = EmbeddedAgentNeutralScheme.onSurface,
                                        textAlign = TextAlign.Start,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }

                        // Bottom sibling: smooth density-scaled progressive blur behind floating composer.
                        val bottomBlurRadiusPx = with(density) { 12.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(inputInsets.bottom + homeInputHeight + 36.dp)
                                .then(
                                    if (materialEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        Modifier.drawCouiGradientBackdrop(
                                            backdrop = bodyCouiBackdrop,
                                            fadeHeightPx = 0f,
                                            referenceBlurRadiusPx = bottomBlurRadiusPx,
                                            gradientSpeed = 1.6f,
                                            direction = CouiGradientDirection.BottomToTop,
                                        )
                                    } else {
                                        Modifier.progressiveBackdropBlur(
                                            backdrop = overlayBackdrop,
                                            tintColor = Color.Transparent,
                                            blurRadius = 12.dp,
                                            tintIntensity = 0f,
                                            domain = GlassBackdropDomain.ChromeCombined,
                                            direction = ProgressiveBlurDirection.BottomToTop,
                                            fallbackTintStops = listOf(
                                                0f to Color.Transparent,
                                                1f to Color.Transparent,
                                            ),
                                        )
                                    }
                                ),
                        )

                        DayAgentConversationAccessories(
                            conversationListState = conversationListState,
                            scope = scope,
                            style = dialogStyle,
                            geometry = dialogGeometry,
                        )

                        DayAgentComposerBar(
                            controller = controller,
                            style = dialogStyle,
                            geometry = dialogGeometry,
                            motion = dialogMotion,
                            facts = facts,
                            queuedInputs = queuedInputs,
                            sending = backgroundRun.running,
                            composerFocus = composerFocus,
                            runtimePickerState = runtimePickerState,
                            inputCapsuleBounds = inputCapsuleBounds,
                            onBoundsChanged = { inputCapsuleBounds = it },
                            onPendingHeightChanged = { pendingCapsulesHeightPx = it },
                            onHeightChanged = { composerHeightPx = it },
                            hasImportFileAction = true,
                            onPickImage = { imagePicker.launch("image/*") },
                            onPickImportFile = { importFilePicker.launch(arrayOf("*/*")) },
                            onSend = ::send,
                            onToggleSend = ::toggleSend,
                        )
                    }
                }
            }
        }
    }
}
