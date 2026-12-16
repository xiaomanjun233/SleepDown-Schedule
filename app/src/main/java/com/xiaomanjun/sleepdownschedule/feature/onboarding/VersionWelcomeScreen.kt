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
import androidx.core.os.trace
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
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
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
    var step by rememberSaveable { mutableStateOf(OnboardingStep.Welcome) }
    var wantImport by rememberSaveable { mutableStateOf(true) }
    var openImportAfterOnboarding by rememberSaveable { mutableStateOf(false) }
    var importContentFooter by remember { mutableStateOf(OnboardingImportFooterState()) }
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
    var guidedPagePrepared by remember { mutableStateOf(false) }
    val preparationPending = !firstLaunchUiReady && step == OnboardingStep.Welcome
    var finalPreparationPhase by remember(preparationStamp) { mutableStateOf(false) }
    val agreementPage = remember(reducedMotion) {
        movableContentOf<(Float) -> Unit> { onHeaderCollapseChanged ->
            trace("SleepDown Onboarding.agreementContent") {
                OnboardingAgreementPage(
                    title = "协议与声明",
                    reducedMotion = reducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
            }
        }
    }
    var criticalWarmupReady by remember(context, preparationStamp) {
        mutableStateOf(preparationStamp == null || !CouiShaderWarmup.needsCriticalWarmup(context))
    }
    val prepareHomeShaders = onRevealHome != null &&
        com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    var homeShadersAttempted by remember(preparationStamp) { mutableStateOf(false) }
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
                OnboardingStep.Agreement -> step = OnboardingStep.Welcome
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
                OnboardingStep.Ready -> step = if (hasExistingCourses) {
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
    LaunchedEffect(shell, shellTransition) {
        latestPrepareHomeReveal(shell == OnboardingShell.Ready)
        if (shell != OnboardingShell.Opening) {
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
    val guidedContent: @Composable (CouiBackdrop, Boolean, FirstLaunchGuideRehearsal?) -> Unit = { backdrop, preparing, rehearsal ->
        val renderedStep = rehearsal?.step ?: step
        val pagerState = rehearsal?.pagerState ?: featurePagerState
        val activeStep = if (renderedStep in listOf(
                OnboardingStep.Agreement,
                OnboardingStep.Features,
                OnboardingStep.StyleSetup,
                OnboardingStep.PreferencesSetup,
                OnboardingStep.ServiceSetup,
                OnboardingStep.AiSetup,
                OnboardingStep.PermissionSetup,
                OnboardingStep.ImportSetup,
                OnboardingStep.ImportContent,
            )
        ) {
            renderedStep
        } else {
            OnboardingStep.Agreement
        }
        val title = when (activeStep) {
            OnboardingStep.Agreement -> "协议与声明"
            OnboardingStep.Features -> "认识 SleepDown"
            OnboardingStep.StyleSetup -> "选择视觉风格"
            OnboardingStep.PreferencesSetup -> "外观与视图"
            OnboardingStep.ServiceSetup -> "通知与实时活动"
            OnboardingStep.AiSetup -> "AI 助手与习惯"
            OnboardingStep.PermissionSetup -> "权限授权"
            OnboardingStep.ImportSetup -> "导入你的第一张课表"
            OnboardingStep.ImportContent -> "导入课表"
            else -> ""
        }
        val progress = when (activeStep) {
            OnboardingStep.Agreement -> 0.14f
            OnboardingStep.Features -> 0.25f + 0.14f * ((pagerState.currentPage + 1f) / OnboardingFeatureCards.size)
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
            OnboardingStep.Agreement -> OnboardingButtonSpec(
                label = "同意并继续",
                onClick = { step = OnboardingStep.Features },
            )
            OnboardingStep.Features -> {
                val hasNextCard = pagerState.currentPage < OnboardingFeatureCards.lastIndex
                OnboardingButtonSpec(
                    label = if (hasNextCard) "下一个" else "继续",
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
                label = "继续",
                onClick = { step = OnboardingStep.PreferencesSetup },
            )
            OnboardingStep.PreferencesSetup -> OnboardingButtonSpec(
                label = "继续",
                onClick = { step = OnboardingStep.ServiceSetup },
            )
            OnboardingStep.ServiceSetup -> OnboardingButtonSpec(
                label = "继续",
                onClick = { step = OnboardingStep.AiSetup },
            )
            OnboardingStep.AiSetup -> OnboardingButtonSpec(
                label = "继续",
                onClick = {
                    persistAiDefaultIfEnabled()
                    step = OnboardingStep.PermissionSetup
                },
            )
            OnboardingStep.PermissionSetup -> OnboardingButtonSpec(
                label = if (hasExistingCourses) "完成设置" else "继续",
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
                label = if (hasExistingCourses || !wantImport) "完成设置" else "立即导入",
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
                label = when (rehearsal?.showEducation) {
                    true -> "更新高校列表"
                    false -> "选择文件导入"
                    null -> importContentFooter.label
                },
                enabled = rehearsal != null || importContentFooter.enabled,
                onClick = importContentFooter.onClick,
            )
            else -> OnboardingButtonSpec("继续", {})
        }
        val skipAllRemainingSteps: () -> Unit = {
            persistAiDefaultIfEnabled()
            openImportAfterOnboarding = false
            step = OnboardingStep.Ready
        }
        val secondaryButton = when (activeStep) {
            OnboardingStep.Agreement -> OnboardingButtonSpec(
                label = "不同意",
                onClick = onDecline,
            )
            else -> OnboardingButtonSpec(
                label = "跳过",
                onClick = skipAllRemainingSteps,
            )
        }

        val stepReducedMotion = reducedMotion || rehearsal != null
        OnboardingStepScaffold(
            step = activeStep,
            title = title,
            progressFraction = progress,
            reducedMotion = stepReducedMotion,
            topBarBackdrop = backdrop,
            primaryButton = if (preparing) primaryButton.copy(onClick = {}) else primaryButton,
            secondaryButton = if (preparing) secondaryButton.copy(onClick = {}) else secondaryButton,
            onBack = if (preparing) ({}) else navigateBack,
            manageWindowInsets = !preparing,
            onStepSettled = rehearsal?.let { preview -> { preview.settledStep = it } },
        ) { contentStep, onHeaderCollapseChanged ->
            when (contentStep) {
                OnboardingStep.Agreement -> agreementPage(onHeaderCollapseChanged)
                OnboardingStep.Features -> OnboardingFeaturesPage(
                    title = "认识 SleepDown",
                    pagerState = pagerState,
                    reducedMotion = stepReducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                    onIllustrationSettled = rehearsal?.let { preview -> { preview.settledIllustration = it } },
                )
                OnboardingStep.StyleSetup -> OnboardingStyleSetupPage(
                    title = "选择视觉风格",
                    reducedMotion = stepReducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.PreferencesSetup -> OnboardingPreferencesSetupPage(
                    title = "外观与视图",
                    reducedMotion = stepReducedMotion,
                    config = draftConfig,
                    onUpdateGeneralConfig = if (preparing) ({}) else updateGeneralConfig,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ServiceSetup -> OnboardingServiceSetupPage(
                    title = "通知与实时活动",
                    reducedMotion = stepReducedMotion,
                    config = draftConfig,
                    onUpdateNotificationConfig = if (preparing) ({}) else updateNotificationConfig,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.AiSetup -> OnboardingAiSetupPage(
                    title = "AI 助手与习惯",
                    reducedMotion = stepReducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                    preparing = preparing,
                )
                OnboardingStep.PermissionSetup -> OnboardingPermissionSetupPage(
                    title = "权限授权",
                    reducedMotion = stepReducedMotion,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ImportSetup -> OnboardingImportSetupPage(
                    title = "导入你的第一张课表",
                    reducedMotion = stepReducedMotion,
                    wantImport = wantImport,
                    onSelectWantImport = { if (!preparing) wantImport = it },
                    hasExistingCourses = hasExistingCourses,
                    onHeaderCollapseChanged = onHeaderCollapseChanged,
                )
                OnboardingStep.ImportContent -> OnboardingImportContentPage(
                    title = "导入课表",
                    reducedMotion = stepReducedMotion,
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
                    rehearsal = rehearsal,
                )
                else -> Unit
            }
        }
    }
    val latestGuidedContent by rememberUpdatedState(guidedContent)
    val guidedPage = remember {
        movableContentOf<CouiBackdrop, Boolean, FirstLaunchGuideRehearsal?> { backdrop, preparing, rehearsal ->
            latestGuidedContent(backdrop, preparing, rehearsal)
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
                if (prepareHomeShaders && !homeShadersAttempted) {
                    CouiCoveredWindowShaderWarmup(
                        darkTheme = com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme(draftConfig),
                        onFinished = { homeShadersAttempted = true },
                    )
                } else {
                    FirstLaunchPreparation(
                        config = draftConfig,
                        stamp = preparationStamp,
                        onFinalPhase = { finalPreparationPhase = true },
                        onFinished = { prepared ->
                            guidedPagePrepared = prepared
                            firstLaunchUiReady = true
                        },
                        guided = { backdrop, rehearsal -> guidedPage(backdrop, true, rehearsal) },
                    )
                }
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
                        coverPreparation = preparingScene || (onRevealHome != null && shell == OnboardingShell.Ready),
                    ),
            )

            // Seamless depth-glide & crossfade over the continuous shared backdrop
            if (!preparationPending && !reducedMotion && openingSettled && !opening && shell == OnboardingShell.Opening &&
                shellTransition.currentState == shell && !shellTransition.isRunning
            ) {
                // Prepare the real consent content while the intro is settled. AnimatedContent
                // moves it into the guided page on Continue; it has no layout or input here.
                Layout(
                    content = {
                        if (guidedPagePrepared) guidedPage(sharedCouiBackdrop, true, null)
                        else agreementPage {}
                    },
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
                        onAdvanceToSteps = { step = OnboardingStep.Agreement },
                    )

                    OnboardingShell.GuidedSteps -> guidedPage(sharedCouiBackdrop, false, null)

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
