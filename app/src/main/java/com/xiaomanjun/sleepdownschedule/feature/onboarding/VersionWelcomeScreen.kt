package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.animation.ValueAnimator
import android.os.Build
import android.view.View
import androidx.compose.ui.geometry.Rect
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.xiaomanjun.sleepdownschedule.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiCoveredWindowShaderWarmup
import com.itos.coui.effect.CouiCriticalShaderWarmup
import com.itos.coui.effect.CouiShaderWarmup
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassCoveredShaderWarmup
import com.xiaomanjun.sleepdownschedule.glass.GlassShaderWarmup
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
private fun rememberWelcomeReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        !ValueAnimator.areAnimatorsEnabled() ||
            context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
}

private enum class OnboardingShell {
    Opening,
    GuidedSteps,
    Ready,
}

private val OnboardingClockSaver = Saver<Animatable<Float, AnimationVector1D>, Float>(
    save = { it.value },
    restore = { Animatable(it) },
)

internal fun onboardingShellEnter(forward: Boolean, reducedMotion: Boolean): EnterTransition {
    val duration = if (reducedMotion) 0 else 360
    val delay = if (reducedMotion) 0 else 60
    val easing = OnboardingTokens.TransitionEasing
    return fadeIn(tween(duration, delay, easing)) +
        scaleIn(tween(duration, delay, easing), initialScale = if (forward) 0.95f else 1.04f) +
        slideInVertically(tween(duration, delay, easing)) { height -> if (forward) height / 18 else -height / 18 }
}

internal fun onboardingShellExit(forward: Boolean, reducedMotion: Boolean): ExitTransition {
    val duration = if (reducedMotion) 0 else 250
    val easing = OnboardingTokens.TransitionEasing
    return fadeOut(tween(duration, easing = easing)) +
        scaleOut(tween(duration, easing = easing), targetScale = if (forward) 1.05f else 0.95f) +
        slideOutVertically(tween(duration, easing = easing)) { height -> if (forward) -height / 18 else height / 18 }
}

@Composable
internal fun VersionWelcomeScreen(
    opening: Boolean,
    onLightBackground: (Boolean) -> Unit,
    onContinue: (View?) -> Unit,
    onPrepareHome: () -> Unit = {},
    onPrepareHomeReveal: (Boolean) -> Unit = {},
    onRevealHome: ((Rect?, Boolean) -> Unit)? = null,
    mode: VersionWelcomeMode = VersionWelcomeMode.ColorOsOnboarding,
    prepareFirstLaunch: Boolean = false,
    initialConfig: ScheduleConfigEntity = defaultConfig(),
    hasExistingCourses: Boolean = false,
    onSaveGeneralConfig: (ScheduleConfigEntity) -> Unit = {},
    onSaveNotificationConfig: (ScheduleConfigEntity) -> Unit = {},
    onContinueAndImport: ((View?) -> Unit)? = null,
    importState: AppState = AppState(),
    onCommitImportDraft: (
        draft: ImportDraft,
        createNew: Boolean,
        onFailure: (Throwable) -> Unit,
        onSuccess: (Int) -> Unit,
    ) -> Unit = { _, _, _, _ -> },
    onLaunchEduAdapter: (EduAdapter) -> Unit = {},
    onDecline: () -> Unit = {},
) {
    val strings = LocalContext.current.resources
    val reducedMotion = rememberWelcomeReducedMotion()
    if (mode == VersionWelcomeMode.ClassicUpdateWelcome) {
        ClassicVersionWelcomeStage(
            opening = opening,
            reducedMotion = reducedMotion,
            onLightBackground = onLightBackground,
            onContinue = onContinue,
            onPrepareHome = onPrepareHome,
        )
        return
    }

    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val reviewOnly = rememberSaveable {
        OnboardingConsentStore.hasPreviouslyCompleted(context) && !OnboardingConsentStore.hasPrivacyConsent(context)
    }
    var reportInstallation by rememberSaveable { mutableStateOf(OnboardingConsentStore.reportsInstallation(context)) }
    var step by rememberSaveable {
        mutableStateOf(if (reviewOnly) OnboardingStep.Agreement else OnboardingStep.Welcome)
    }
    var wantImport by rememberSaveable { mutableStateOf(true) }
    var openImportAfterOnboarding by rememberSaveable { mutableStateOf(false) }
    var importContentFooter by remember { mutableStateOf(OnboardingImportFooterState(context.getString(R.string.guide_choose_file))) }
    val featurePagerState = rememberPagerState(pageCount = { OnboardingFeatureCards.size })
    val scope = rememberCoroutineScope()
    var draftConfig by remember { mutableStateOf(initialConfig) }
    var hasLocalConfigEdits by remember { mutableStateOf(false) }
    LaunchedEffect(initialConfig) {
        if (!hasLocalConfigEdits) {
            draftConfig = initialConfig
        }
    }
    LaunchedEffect(hasExistingCourses, step) {
        if (hasExistingCourses && (step == OnboardingStep.ImportSetup || step == OnboardingStep.ImportContent)) {
            openImportAfterOnboarding = false
            step = OnboardingStep.Ready
        }
    }
    val updateGeneralConfig: (ScheduleConfigEntity) -> Unit = { next ->
        draftConfig = next
        hasLocalConfigEdits = true
        onSaveGeneralConfig(next)
    }
    val updateNotificationConfig: (ScheduleConfigEntity) -> Unit = { next ->
        draftConfig = next
        hasLocalConfigEdits = true
        onSaveNotificationConfig(next)
    }

    val totalOpeningMillis = maxOf(OnboardingMorphEndMillis + 80f, OnboardingRippleEndMillis + 40f)
    val openingClock = rememberSaveable(saver = OnboardingClockSaver) {
        Animatable(if (reducedMotion) totalOpeningMillis else 0f)
    }
    val openingSettled by remember(openingClock, totalOpeningMillis) {
        derivedStateOf { openingClock.value >= totalOpeningMillis }
    }
    val preparationStamp = remember(context, prepareFirstLaunch, reducedMotion) {
        if (prepareFirstLaunch && !reducedMotion && Build.VERSION.SDK_INT >= 33) {
            runCatching { firstLaunchPreparationStamp(context).takeUnless { it.exists() } }.getOrNull()
        } else null
    }
    var firstLaunchUiReady by remember(preparationStamp) {
        mutableStateOf(preparationStamp == null || step != OnboardingStep.Welcome)
    }
    val preparationPending = !firstLaunchUiReady && step == OnboardingStep.Welcome
    var finalPreparationPhase by remember(preparationStamp) { mutableStateOf(false) }
    var criticalWarmupReady by remember(context, preparationStamp) {
        mutableStateOf(preparationStamp == null || !CouiShaderWarmup.needsCriticalWarmup(context))
    }
    val usesCouiControls = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val warmupDarkTheme = com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme(draftConfig)
    var onDemandCouiDone by remember(usesCouiControls) { mutableStateOf(false) }
    var onDemandGlassDone by remember(usesCouiControls) { mutableStateOf(false) }
    var iconWaveOrigin by remember { mutableStateOf(Offset.Unspecified) }
    var tapRippleOrigin by remember { mutableStateOf(Offset.Unspecified) }
    val tapRippleProgress = remember { Animatable(1f) }
    val triggerTapRipple: (Offset) -> Unit = { origin ->
        if (!reducedMotion && !opening && !preparationPending) {
            tapRippleOrigin = origin
            scope.launch {
                tapRippleProgress.snapTo(0f)
                tapRippleProgress.animateTo(1f, tween(1_420, easing = LinearEasing))
            }
        }
    }
    LaunchedEffect(lifecycle, openingClock, totalOpeningMillis, reducedMotion, opening) {
        if (opening) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val remaining = (totalOpeningMillis - openingClock.value).roundToInt()
            if (remaining > 0) {
                if (reducedMotion) openingClock.snapTo(totalOpeningMillis)
                else openingClock.animateTo(totalOpeningMillis, tween(remaining, easing = LinearEasing))
            }
        }
    }

    val lightBackgroundReady by remember(openingClock, step) {
        derivedStateOf { step != OnboardingStep.Welcome || openingClock.value >= OnboardingBloomMillis * 0.65f }
    }
    LaunchedEffect(lightBackgroundReady) { onLightBackground(lightBackgroundReady) }

    var lightPhase by remember { mutableFloatStateOf(0f) }
    val preparingScene = preparationPending && openingSettled && !opening &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val openingMessage = when {
        !preparingScene -> OnboardingOpeningMessage.Greeting
        finalPreparationPhase -> OnboardingOpeningMessage.StillPreparing
        else -> OnboardingOpeningMessage.Preparing
    }
    val inlineReady = onRevealHome != null && step == OnboardingStep.Ready
    LaunchedEffect(lifecycle, reducedMotion, opening, preparingScene, inlineReady) {
        if (reducedMotion || opening || preparingScene || inlineReady) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = withFrameNanos { it }
            while (true) {
                withFrameNanos { time ->
                    val deltaNanos = (time - previous).coerceAtLeast(0L)
                    lightPhase = (lightPhase + deltaNanos / (WelcomeLightBreathMillis * 1_000_000f)) % 1f
                    previous = time
                }
            }
        }
    }

    val navigateBack: () -> Unit = {
        if (!opening) {
            when (step) {
                OnboardingStep.Welcome -> onDecline()
                OnboardingStep.Language -> step = OnboardingStep.Welcome
                OnboardingStep.Agreement -> if (reviewOnly) onDecline() else step = OnboardingStep.Language
                OnboardingStep.Features -> {
                    if (featurePagerState.currentPage > 0) {
                        scope.launch { featurePagerState.animateScrollToPage(featurePagerState.currentPage - 1) }
                    } else {
                        step = OnboardingStep.Agreement
                    }
                }
                OnboardingStep.StyleSetup -> step = OnboardingStep.Features
                OnboardingStep.PreferencesSetup -> step = OnboardingStep.StyleSetup
                OnboardingStep.ServiceSetup -> step = OnboardingStep.PreferencesSetup
                OnboardingStep.AiSetup -> step = OnboardingStep.ServiceSetup
                OnboardingStep.PermissionSetup -> step = OnboardingStep.AiSetup
                OnboardingStep.ImportSetup -> step = OnboardingStep.PermissionSetup
                OnboardingStep.ImportContent -> step = OnboardingStep.ImportSetup
                OnboardingStep.Ready -> step = if (reviewOnly) {
                    OnboardingStep.Agreement
                } else if (hasExistingCourses) {
                    OnboardingStep.PermissionSetup
                } else {
                    OnboardingStep.ImportSetup
                }
            }
        }
    }

    BackHandler(onBack = navigateBack)

    val shell = when (step) {
        OnboardingStep.Welcome -> OnboardingShell.Opening
        OnboardingStep.Ready -> OnboardingShell.Ready
        else -> OnboardingShell.GuidedSteps
    }
    val shellTransition = updateTransition(shell, label = "onboarding-shell")
    val latestPrepareHome by rememberUpdatedState(onPrepareHome)
    val latestPrepareHomeReveal by rememberUpdatedState(onPrepareHomeReveal)
    val canPrepareHome = step !in listOf(OnboardingStep.Welcome, OnboardingStep.Language, OnboardingStep.Agreement)
    LaunchedEffect(shell, shellTransition, canPrepareHome) {
        latestPrepareHomeReveal(shell == OnboardingShell.Ready)
        if (canPrepareHome) {
            // Inline onboarding mounts the timetable here. Let the new shell settle first.
            snapshotFlow { shellTransition.currentState == shell && !shellTransition.isRunning }.first { it }
            repeat(2) { withFrameNanos { } }
            latestPrepareHome()
        }
    }

    val targetHalo = if (shell == OnboardingShell.GuidedSteps) 0.14f else 1f
    val haloStrength by animateFloatAsState(
        targetValue = targetHalo,
        animationSpec = if (reducedMotion) tween(0) else tween(460, easing = OnboardingTokens.TransitionEasing),
        label = "onboarding-shared-halo",
    )

    val sharedGlassBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Background, "onboarding-shared-glass")
    val sharedCouiBackdrop = rememberCouiBackdrop(diagnosticName = "onboarding-shared-coui")
    val glassEnabled = Build.VERSION.SDK_INT >= 31 && !opening &&
        (shell == OnboardingShell.Opening || shell == OnboardingShell.Ready)
    val guidedContent: @Composable (CouiBackdrop, Boolean) -> Unit = { backdrop, preparing ->
        val activeStep = when (step) {
            OnboardingStep.Welcome -> OnboardingStep.Language
            OnboardingStep.Ready -> OnboardingStep.Agreement
            else -> step
        }
        val title = when (activeStep) {
            OnboardingStep.Language -> context.getString(R.string.language_title)
            OnboardingStep.Agreement -> strings.getString(R.string.guide_agreement)
            OnboardingStep.Features -> strings.getString(R.string.guide_meet)
            OnboardingStep.StyleSetup -> strings.getString(R.string.guide_choose_style)
            OnboardingStep.PreferencesSetup -> strings.getString(R.string.guide_appearance)
            OnboardingStep.ServiceSetup -> strings.getString(R.string.guide_live)
            OnboardingStep.AiSetup -> strings.getString(R.string.guide_assistant_prefs)
            OnboardingStep.PermissionSetup -> strings.getString(R.string.guide_permissions)
            OnboardingStep.ImportSetup -> strings.getString(R.string.guide_first_schedule)
            OnboardingStep.ImportContent -> strings.getString(R.string.home_import)
            else -> ""
        }
        val progress = when (activeStep) {
            OnboardingStep.Language -> 0.07f
            OnboardingStep.Agreement -> 0.14f
            OnboardingStep.Features -> 0.25f + 0.14f * ((featurePagerState.currentPage + 1f) / OnboardingFeatureCards.size)
            OnboardingStep.StyleSetup -> 0.48f
            OnboardingStep.PreferencesSetup -> 0.60f
            OnboardingStep.ServiceSetup -> 0.72f
            OnboardingStep.AiSetup -> 0.80f
            OnboardingStep.PermissionSetup -> if (hasExistingCourses) 0.94f else 0.88f
            OnboardingStep.ImportSetup -> 0.93f
            OnboardingStep.ImportContent -> 0.97f
            else -> 1f
        }
        val persistAiDefaultIfEnabled: () -> Unit = {
            if (!AiImportSettingsStore.isManagedFreeDeclined(context) &&
                AiImportSettingsStore.load(context).profile.id == AiProviderPresets.none.id &&
                !AiImportSettingsStore.hasUserConfiguredApiKey(context)
            ) {
                AiImportSettingsStore.enableManagedFreeAi(context)
            }
            if (!DayAgentPreferences.hasDecision(context)) {
                DayAgentPreferences.setEnabled(
                    context,
                    enabled = DayAgentPreferences.isEnabled(context),
                    markDecided = true,
                )
            }
        }
        val primaryButton = when (activeStep) {
            OnboardingStep.Language -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_continue),
                onClick = { step = OnboardingStep.Agreement },
            )
            OnboardingStep.Agreement -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_agree),
                onClick = {
                    OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation)
                    step = if (reviewOnly) OnboardingStep.Ready else OnboardingStep.Features
                },
            )
            OnboardingStep.Features -> {
                val hasNextCard = featurePagerState.currentPage < OnboardingFeatureCards.lastIndex
                OnboardingButtonSpec(
                    label = if (hasNextCard) strings.getString(R.string.guide_next) else strings.getString(R.string.guide_continue),
                    onClick = {
                        if (hasNextCard) {
                            scope.launch {
                                featurePagerState.animateScrollToPage(featurePagerState.currentPage + 1)
                            }
                        } else {
                            step = OnboardingStep.StyleSetup
                        }
                    },
                )
            }
            OnboardingStep.StyleSetup -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_continue),
                onClick = { step = OnboardingStep.PreferencesSetup },
            )
            OnboardingStep.PreferencesSetup -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_continue),
                onClick = { step = OnboardingStep.ServiceSetup },
            )
            OnboardingStep.ServiceSetup -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_continue),
                onClick = { step = OnboardingStep.AiSetup },
            )
            OnboardingStep.AiSetup -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_continue),
                onClick = {
                    persistAiDefaultIfEnabled()
                    step = OnboardingStep.PermissionSetup
                },
            )
            OnboardingStep.PermissionSetup -> OnboardingButtonSpec(
                label = if (hasExistingCourses) strings.getString(R.string.guide_finish) else strings.getString(R.string.guide_continue),
                onClick = {
                    persistAiDefaultIfEnabled()
                    if (hasExistingCourses) {
                        openImportAfterOnboarding = false
                        step = OnboardingStep.Ready
                    } else {
                        step = OnboardingStep.ImportSetup
                    }
                },
            )
            OnboardingStep.ImportSetup -> OnboardingButtonSpec(
                label = if (hasExistingCourses || !wantImport) strings.getString(R.string.guide_finish) else strings.getString(R.string.guide_import_now),
                onClick = {
                    if (hasExistingCourses || !wantImport) {
                        openImportAfterOnboarding = false
                        step = OnboardingStep.Ready
                    } else {
                        step = OnboardingStep.ImportContent
                    }
                },
            )
            OnboardingStep.ImportContent -> OnboardingButtonSpec(
                label = importContentFooter.label,
                enabled = importContentFooter.enabled,
                onClick = importContentFooter.onClick,
            )
            else -> OnboardingButtonSpec(strings.getString(R.string.guide_continue), {})
        }
        val skipAllRemainingSteps: () -> Unit = {
            persistAiDefaultIfEnabled()
            openImportAfterOnboarding = false
            step = OnboardingStep.Ready
        }
        val secondaryButton = when (activeStep) {
            OnboardingStep.Language -> null
            OnboardingStep.Agreement -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_decline),
                onClick = {
                    OnboardingConsentStore.revokePrivacyConsent(context)
                    onDecline()
                },
            )
            else -> OnboardingButtonSpec(
                label = strings.getString(R.string.guide_skip),
                onClick = skipAllRemainingSteps,
            )
        }

        OnboardingStepScaffold(
            step = activeStep,
            title = title,
            progressFraction = progress,
            reducedMotion = reducedMotion,
            topBarBackdrop = backdrop,
            primaryButton = if (preparing) primaryButton.copy(onClick = {}) else primaryButton,
            secondaryButton = if (preparing) secondaryButton?.copy(onClick = {}) else secondaryButton,
            onBack = if (preparing) ({}) else navigateBack,
            manageWindowInsets = !preparing,
        ) { contentStep, onHeaderCollapseChanged ->
            when (contentStep) {
                OnboardingStep.Language -> OnboardingLanguagePage(
                    title = context.getString(R.string.language_title),
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.Agreement -> OnboardingAgreementPage(
                    title = strings.getString(R.string.guide_agreement),
                    reportInstallation = reportInstallation,
                    onReportingChanged = { reportInstallation = it },
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.Features -> OnboardingFeaturesPage(
                    title = strings.getString(R.string.guide_meet),
                    pagerState = featurePagerState,
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.StyleSetup -> OnboardingStyleSetupPage(
                    title = strings.getString(R.string.guide_choose_style),
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.PreferencesSetup -> OnboardingPreferencesSetupPage(
                    title = strings.getString(R.string.guide_appearance),
                    reducedMotion = reducedMotion,
                    config = draftConfig,
                    onUpdateGeneralConfig = if (preparing) ({}) else updateGeneralConfig,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ServiceSetup -> OnboardingServiceSetupPage(
                    title = strings.getString(R.string.guide_live),
                    reducedMotion = reducedMotion,
                    config = draftConfig,
                    onUpdateNotificationConfig = if (preparing) ({}) else updateNotificationConfig,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.AiSetup -> OnboardingAiSetupPage(
                    title = strings.getString(R.string.guide_assistant_prefs),
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                    preparing = preparing,
                )
                OnboardingStep.PermissionSetup -> OnboardingPermissionSetupPage(
                    title = strings.getString(R.string.guide_permissions),
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ImportSetup -> OnboardingImportSetupPage(
                    title = strings.getString(R.string.guide_first_schedule),
                    reducedMotion = reducedMotion,
                    wantImport = wantImport,
                    onSelectWantImport = { if (!preparing) wantImport = it },
                    hasExistingCourses = hasExistingCourses,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ImportContent -> OnboardingImportContentPage(
                    title = strings.getString(R.string.home_import),
                    reducedMotion = reducedMotion,
                    searchBackdrop = backdrop,
                    state = importState,
                    hasExistingCourses = hasExistingCourses,
                    onCommitImportDraft = if (preparing) ({ _, _, _, _ -> }) else onCommitImportDraft,
                    onLaunchEduAdapter = if (preparing) ({}) else onLaunchEduAdapter,
                    onFinished = {
                        if (!preparing) {
                            openImportAfterOnboarding = false
                            step = OnboardingStep.Ready
                        }
                    },
                    onFooterStateChanged = { if (!preparing) importContentFooter = it },
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                else -> Unit
            }
        }
    }
    val latestGuidedContent by rememberUpdatedState(guidedContent)
    val guidedPage = remember {
        movableContentOf<CouiBackdrop, Boolean> { backdrop, preparing ->
            latestGuidedContent(backdrop, preparing)
        }
    }

    CouiTheme(darkTheme = false) {
        ProvideCouiMenuBackdrop(isolateContent = false, recordWhenIdle = false) { windowSource ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(windowSource)
                .onboardingBloomWarp(
                    bloomProgress = {
                        if (reducedMotion || shell != OnboardingShell.Opening) 1f
                        else segment(openingClock.value, 0f, OnboardingBloomMillis)
                    },
                    rippleProgress = {
                        if (reducedMotion || shell != OnboardingShell.Opening) 1f
                        else segment(openingClock.value, OnboardingRippleStartMillis, OnboardingRippleEndMillis)
                    },
                    waveOrigin = { iconWaveOrigin },
                    tapRippleOrigin = { tapRippleOrigin },
                    tapRippleProgress = {
                        if (reducedMotion || shell != OnboardingShell.Opening) 1f
                        else tapRippleProgress.value
                    },
                    reducedMotion = reducedMotion,
                ),
        ) {
            val runOnDemandCoui = Build.VERSION.SDK_INT >= 33 && !preparingScene && !opening &&
                lifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
                usesCouiControls && !onDemandCouiDone && CouiShaderWarmup.needsWindowWarmup(context)
            val runOnDemandGlass = Build.VERSION.SDK_INT >= 33 && !preparingScene && !opening &&
                lifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
                !usesCouiControls && !onDemandGlassDone && GlassShaderWarmup.needsWarmup(context)
            // Warmup runs behind the opaque shared backdrop at full alpha=1f so HWUI/Skia compiles
            // the exact VkPipelines cleanly with zero visible pixels and zero zero-alpha culling.
            if (Build.VERSION.SDK_INT >= 33 && preparingScene && !criticalWarmupReady) {
                CouiCriticalShaderWarmup(
                    extraEffects = remember { listOfNotNull(createOnboardingBloomWarpWarmupEffect()) },
                    occludedByHost = true,
                    onFinished = { criticalWarmupReady = true },
                )
            }
            if (Build.VERSION.SDK_INT >= 33 && preparingScene && criticalWarmupReady && preparationStamp != null) {
                FirstLaunchPreparation(
                    darkTheme = warmupDarkTheme,
                    usesCouiControls = usesCouiControls,
                    prepareHomeReveal = onRevealHome != null,
                    stamp = preparationStamp,
                    onFinalPhase = { finalPreparationPhase = true },
                    onFinished = { firstLaunchUiReady = true },
                )
            } else if (runOnDemandCoui) {
                // On-demand warmup when user switches into Glow mode during onboarding.
                CouiCoveredWindowShaderWarmup(
                    darkTheme = warmupDarkTheme,
                    onFinished = { onDemandCouiDone = true },
                )
            } else if (runOnDemandGlass) {
                // On-demand warmup when user switches into Liquid Glass mode during onboarding.
                GlassCoveredShaderWarmup(
                    darkTheme = warmupDarkTheme,
                    onFinished = { onDemandGlassDone = true },
                )
            }

            // Single shared sibling underlay: eliminates any screen-edge seam across shells
            // and safely feeds both COUI TopAppBarButton and illuminated capsule buttons.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .couiBackdrop(sharedCouiBackdrop)
                    .glassBackdropProducer(sharedGlassBackdrop, enabled = glassEnabled)
                    .onboardingSharedBackdrop(
                        bloomProgress = {
                            if (reducedMotion || shell != OnboardingShell.Opening) 1f
                            else segment(openingClock.value, 0f, OnboardingBloomMillis)
                        },
                        rippleProgress = {
                            if (reducedMotion || shell != OnboardingShell.Opening) 1f
                            else segment(openingClock.value, OnboardingRippleStartMillis, OnboardingRippleEndMillis)
                        },
                        waveOrigin = { iconWaveOrigin },
                        tapRippleOrigin = { tapRippleOrigin },
                        tapRippleProgress = {
                            if (reducedMotion || shell != OnboardingShell.Opening) 1f
                            else tapRippleProgress.value
                        },
                        haloStrength = { haloStrength },
                        lightPhase = { lightPhase },
                        coverPreparation = preparingScene || runOnDemandCoui || runOnDemandGlass ||
                            (onRevealHome != null && shell == OnboardingShell.Ready),
                    ),
            )

            // Seamless depth-glide & crossfade over the continuous shared backdrop
            if (!preparationPending && !reducedMotion && openingSettled && !opening && shell == OnboardingShell.Opening &&
                shellTransition.currentState == shell && !shellTransition.isRunning
            ) {
                // Precompose the first guided page without placing it or exposing any input.
                Layout(
                    content = { guidedPage(sharedCouiBackdrop, true) },
                    modifier = Modifier.clearAndSetSemantics {},
                ) { _, _ -> layout(0, 0) {} }
            }
            shellTransition.AnimatedContent(
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = onboardingShellEnter(forward, reducedMotion)
                    val exit = onboardingShellExit(forward, reducedMotion)
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
            ) { activeShell ->
                when (activeShell) {
                    OnboardingShell.Opening -> OnboardingOpeningStage(
                        opening = opening,
                        message = openingMessage,
                        continueBlocked = preparationPending,
                        reducedMotion = reducedMotion,
                        elapsedMillis = { openingClock.value },
                        sharedBackdrop = sharedGlassBackdrop.takeIf { glassEnabled },
                        onIconCenterPositioned = { iconWaveOrigin = it },
                        onBackgroundRipple = triggerTapRipple,
                        onAdvanceToSteps = { step = OnboardingStep.Language },
                    )

                    OnboardingShell.GuidedSteps -> guidedPage(sharedCouiBackdrop, false)

                    OnboardingShell.Ready -> OnboardingReadyStage(
                        opening = opening,
                        reducedMotion = reducedMotion,
                        sharedBackdrop = sharedGlassBackdrop.takeIf { glassEnabled },
                        onReveal = onRevealHome?.let { reveal ->
                            { bounds -> reveal(bounds, openImportAfterOnboarding) }
                        },
                        onContinue = { source ->
                            if (openImportAfterOnboarding && onContinueAndImport != null) {
                                onContinueAndImport(source)
                            } else {
                                onContinue(source)
                            }
                        },
                    )
                }
            }
        }
        }
    }
}
