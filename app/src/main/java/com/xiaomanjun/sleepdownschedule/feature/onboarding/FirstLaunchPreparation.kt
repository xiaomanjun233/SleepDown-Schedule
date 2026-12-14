package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.content.Context
import android.os.Build
import android.os.Trace
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import kotlin.math.roundToInt
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiShaderWarmup
import com.itos.coui.search.CouiSearchBarState
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.core.ui.settings.CouiSettingsRootScaffold
import com.xiaomanjun.sleepdownschedule.core.ui.settings.CouiSettingsSearch
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.home.CouiHomeDock
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockTab
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchClip
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchPane
import com.xiaomanjun.sleepdownschedule.feature.home.HomeTopGradientBlur
import com.xiaomanjun.sleepdownschedule.feature.home.dayHomeTopGradientHeight
import com.xiaomanjun.sleepdownschedule.feature.home.dayHomeFullBlurHeight
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewMode
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeDateTitle
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeScreen
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.dockUnderlaySource
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberDockUnderlay
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import com.xiaomanjun.sleepdownschedule.glass.awaitGlassFrameCommit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun firstLaunchPreparationStamp(context: Context): File =
    File(context.codeCacheDir, "first-launch-ui-v8-${Build.FINGERPRINT.hashCode().toUInt().toString(16)}.stamp")

private const val SceneWatchdogMillis = 4_000L
private const val FirstLaunchPreparationLimitMillis = 22_000L
private const val InterruptedMotionSampleMillis = 65L
// Keyframes covering every branch of drawInlineHomeRevealCard (veil, halo/rim, mid-morph, handoff).
private val FirstLaunchHomeRevealSamples = listOf(0.02f, 0.14f, 0.36f, 0.68f, 0.92f, 1.0f)
// EduSearch + SettingsSearch each run 1 full open/close cycle -> 2 total cycles of Coui SearchBar.
internal const val FirstLaunchSearchCycleCount = 1

// Representative guided steps covering every distinct shader/control family (features, cards/switches, tabs/search).
private val FirstLaunchGuidedSteps = listOf(
    OnboardingStep.Features,
    OnboardingStep.StyleSetup,
    OnboardingStep.ImportContent,
)

// Covers every unique screen & transition with 2 hits per pair (1 settled + 1 fast mid-spring bounce)
// to warm both GPU shaders and Launch-1 ART Baseline JIT without timing out before SettingsSearch.
private val FirstLaunchTabSteps: List<Pair<HomeDockTab, Boolean>> = listOf(
    HomeDockTab.Day to true,
    HomeDockTab.Settings to true,
    HomeDockTab.Day to true,
    HomeDockTab.Settings to false,
    HomeDockTab.Day to false,
    HomeDockTab.Week to true,
    HomeDockTab.Day to false,
    HomeDockTab.Week to false,
    HomeDockTab.Settings to true,
    HomeDockTab.Week to false,
    HomeDockTab.Settings to true,
)

internal class FirstLaunchGuideRehearsal(val pagerState: PagerState) {
    var step by mutableStateOf(OnboardingStep.Agreement)
    var settledStep by mutableStateOf<OnboardingStep?>(null)
    var settledIllustration by mutableStateOf<Int?>(null)
    var showEducation by mutableStateOf(false)
    var searchExpanded by mutableStateOf(false)
    var searchState by mutableStateOf<CouiSearchBarState?>(null)
}

/**
 * Draw before the opaque welcome backdrop. The real UI uses throwaway navigation and input state
 * while this rehearsal runs in the same window.
 */
@RequiresApi(33)
@Composable
internal fun FirstLaunchPreparation(
    config: ScheduleConfigEntity,
    stamp: File,
    onFinalPhase: () -> Unit,
    onFinished: (agreementPrepared: Boolean) -> Unit,
    guided: @Composable (CouiBackdrop, FirstLaunchGuideRehearsal) -> Unit,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val reportFinished by rememberUpdatedState(onFinished)
    val reportFinalPhase by rememberUpdatedState(onFinalPhase)
    val guideVisibility = remember { MutableTransitionState(false) }
    val featurePager = rememberPagerState(pageCount = { OnboardingFeatureCards.size })
    val rehearsal = remember(featurePager) { FirstLaunchGuideRehearsal(featurePager) }
    var showReady by remember { mutableStateOf(false) }
    val readyTransition = updateTransition(showReady, label = "first-launch-guide-shell")
    var readyFinished by remember { mutableStateOf(false) }
    var dockSelection by remember { mutableStateOf<HomeDockTab?>(null) }
    var renderedTab by remember { mutableStateOf<HomeDockTab?>(null) }
    var homeMode by remember { mutableStateOf(HomeMode.Day) }
    var displayWeek by remember { mutableIntStateOf(1) }
    var settledWeek by remember { mutableIntStateOf(1) }
    val rootMotion = rememberHomeSwitchMotion(
        dockSelection == HomeDockTab.Settings, "first-launch-home-settings",
    )
    val modeMotion = rememberHomeSwitchMotion(homeMode == HomeMode.Week, "first-launch-day-week")
    var attachmentSettled by remember { mutableStateOf<Boolean?>(null) }
    val phoneDock = !rememberHomeAdaptiveMetrics().isLargeScreen && LocalVisualEffects.current.usesCouiDock
    var dockAvailable by remember(phoneDock) { mutableStateOf(phoneDock) }
    var settingsSearchExpanded by remember { mutableStateOf(false) }
    val settingsSearchState = rememberCouiSearchBarState(settingsSearchExpanded)
    val rehearsalRevealLayer = rememberGraphicsLayer()
    var rehearsalRevealLayerReady by remember { mutableStateOf(false) }
    var recordHomeRevealLayer by remember { mutableStateOf(false) }
    var homeRevealPreviewProgress by remember { mutableStateOf<Float?>(null) }
    val screenCornerPx = deviceScreenCornerRadiusPx()

    LaunchedEffect(view, stamp, phoneDock) {
        if (!view.isHardwareAccelerated) {
            reportFinished(false)
            return@LaunchedEffect
        }
        suspend fun awaitDraw(ready: () -> Boolean): Boolean = withTimeoutOrNull(SceneWatchdogMillis) {
            snapshotFlow(ready).first { it }
            view.awaitPreparationFrame()
        } == true

        suspend fun awaitMotionSample(ready: () -> Boolean): Boolean = withTimeoutOrNull(SceneWatchdogMillis) {
            snapshotFlow(ready).first { it }
            delay(InterruptedMotionSampleMillis)
            view.awaitPreparationFrame()
        } == true

        suspend fun rehearseSearch(
            state: () -> CouiSearchBarState?,
            setExpanded: (Boolean) -> Unit,
            traceCounter: String,
        ): Boolean {
            suspend fun renderTarget(expanded: Boolean, settle: Boolean): Boolean {
                setExpanded(expanded)
                if (settle) return awaitDraw { state()?.let { it.expanded == expanded && !it.running } == true }
                return awaitMotionSample { state()?.expanded == expanded }
            }
            repeat(FirstLaunchSearchCycleCount) { cycle ->
                if (!renderTarget(expanded = true, settle = cycle == 0)) return false
                if (!renderTarget(expanded = false, settle = cycle == 0 || cycle == FirstLaunchSearchCycleCount - 1)) {
                    return false
                }
                Trace.setCounter(traceCounter, cycle + 1L)
            }
            return true
        }

        suspend fun rehearseAll(): Boolean {
            guideVisibility.targetState = true
            var complete = awaitDraw {
                guideVisibility.currentState && guideVisibility.isIdle && rehearsal.settledStep == OnboardingStep.Agreement
            }
            for (step in FirstLaunchGuidedSteps) {
                rehearsal.step = step
                complete = awaitDraw { rehearsal.settledStep == step } && complete
                if (step == OnboardingStep.Features) {
                    for (page in OnboardingFeatureCards.indices) {
                        val illustration = withTimeoutOrNull(SceneWatchdogMillis) {
                            if (page != featurePager.currentPage) featurePager.scrollToPage(page)
                            snapshotFlow { rehearsal.settledIllustration == page }.first { it }
                            view.awaitPreparationFrame()
                        } == true
                        if (illustration) Trace.setCounter("SleepDown.Onboarding.PreviewIllustration", page + 1L)
                        complete = illustration && complete
                    }
                } else if (step == OnboardingStep.ImportContent) {
                    rehearsal.showEducation = true
                    complete = awaitDraw { rehearsal.searchState != null } && complete
                    complete = rehearseSearch(
                        state = { rehearsal.searchState },
                        setExpanded = { rehearsal.searchExpanded = it },
                        traceCounter = "SleepDown.Onboarding.PreviewEduSearch",
                    ) && complete
                    rehearsal.searchExpanded = false
                }
                Trace.setCounter("SleepDown.Onboarding.PreviewStep", step.ordinal.toLong())
            }

            showReady = true
            complete = awaitDraw { readyTransition.currentState && !readyTransition.isRunning && readyFinished } && complete
            rehearsal.step = OnboardingStep.Agreement
            showReady = false
            val returnedToAgreement = awaitDraw {
                !readyTransition.currentState && !readyTransition.isRunning && rehearsal.settledStep == OnboardingStep.Agreement
            }
            complete = returnedToAgreement && complete
            reportFinalPhase()

            if (Build.VERSION.SDK_INT >= 34) {
                suspend fun drawTab(selection: HomeDockTab, settle: Boolean = true): Boolean {
                    val settingsSelected = selection == HomeDockTab.Settings
                    if ((dockSelection == HomeDockTab.Settings) != settingsSelected || dockSelection == null) {
                        attachmentSettled = null
                    }
                    if (!settingsSelected) homeMode = if (selection == HomeDockTab.Day) HomeMode.Day else HomeMode.Week
                    dockSelection = selection
                    if (!settle) return awaitMotionSample { renderedTab == selection }
                    return awaitDraw {
                        !rootMotion.moving && !modeMotion.moving &&
                            rootMotion.progress.value == (if (settingsSelected) 1f else 0f) &&
                            modeMotion.progress.value == (if (homeMode == HomeMode.Week) 1f else 0f) &&
                            (!dockAvailable || attachmentSettled == !settingsSelected)
                    }
                }
                suspend fun rehearseTabs(): Boolean {
                    var tabSwitches = 0L
                    var dockSwitches = 0L
                    var weeksRehearsed = false
                    for ((index, step) in FirstLaunchTabSteps.withIndex()) {
                        val (tab, settle) = step
                        val previous = dockSelection
                        val changesAttachment =
                            previous != null && (previous == HomeDockTab.Settings) != (tab == HomeDockTab.Settings)
                        if (!drawTab(tab, settle = settle)) return false
                        if (index > 0) {
                            Trace.setCounter("SleepDown.Onboarding.PreviewHomeSwitch", ++tabSwitches)
                            if (dockAvailable && changesAttachment) {
                                Trace.setCounter("SleepDown.Onboarding.PreviewDockSwitch", ++dockSwitches)
                            }
                        }
                        if (!weeksRehearsed && tab == HomeDockTab.Week && settle) {
                            displayWeek = 2
                            complete = awaitDraw { settledWeek == 2 } && complete
                            weeksRehearsed = true
                        }
                    }
                    return true
                }
                val tabsPrepared = rehearseTabs()
                if (tabsPrepared && dockAvailable) CouiShaderWarmup.recordDockPreparation(context)
                complete = tabsPrepared && complete
                if (dockSelection != HomeDockTab.Settings) {
                    complete = drawTab(HomeDockTab.Settings) && complete
                }
                complete = rehearseSearch(
                    state = { settingsSearchState },
                    setExpanded = { settingsSearchExpanded = it },
                    traceCounter = "SleepDown.Onboarding.PreviewSettingsSearch",
                ) && complete

                // Rehearse the exact inline capsule-to-Home card morph and 1:1 handoff behind the
                // opaque welcome backdrop so Launch 1's final entry has warm Vulkan & JIT pipelines.
                if (drawTab(HomeDockTab.Day, settle = true)) {
                    recordHomeRevealLayer = true
                    val layerCaptured = awaitDraw { rehearsalRevealLayerReady }
                    if (layerCaptured) {
                        var revealSteps = 0L
                        for (sample in FirstLaunchHomeRevealSamples) {
                            homeRevealPreviewProgress = sample
                            if (view.awaitPreparationFrame()) {
                                Trace.setCounter("SleepDown.Onboarding.PreviewHomeReveal", ++revealSteps)
                            }
                        }
                    }
                    homeRevealPreviewProgress = null
                    recordHomeRevealLayer = false
                    rehearsalRevealLayer.clip = false
                    rehearsalRevealLayer.setRectOutline()
                    rehearsalRevealLayer.compositingStrategy = CompositingStrategy.Auto
                }
            }

            if (complete) {
                withContext(Dispatchers.IO) { runCatching { stamp.createNewFile() } }
            }
            return returnedToAgreement
        }
        val cookie = System.identityHashCode(guideVisibility)
        val label = "SleepDown Onboarding.firstLaunchPreparation"
        Trace.beginAsyncSection(label, cookie)
        val agreementPrepared = try {
            withTimeoutOrNull(FirstLaunchPreparationLimitMillis) { rehearseAll() } ?: false
        } finally {
            Trace.endAsyncSection(label, cookie)
        }
        reportFinished(agreementPrepared)
    }

    val guideBackdrop = rememberCouiBackdrop(diagnosticName = "first-launch-guide")
    val readyBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Background, "first-launch-ready")
    Box(
        Modifier.fillMaxSize()
            .focusProperties { canFocus = false }
            .clearAndSetSemantics { hideFromAccessibility() },
    ) {
        Box(
            Modifier.matchParentSize()
                .couiBackdrop(guideBackdrop)
                .glassBackdropProducer(readyBackdrop, enabled = showReady)
                .onboardingSharedBackdrop(bloomProgress = { 1f }, haloStrength = { if (showReady) 1f else 0.14f }, lightPhase = { 0f }),
        )
        AnimatedVisibility(
            visibleState = guideVisibility,
            modifier = Modifier.matchParentSize(),
            enter = onboardingShellEnter(forward = true, reducedMotion = true),
            exit = ExitTransition.None,
            label = "first-launch-agreement",
        ) {
            readyTransition.AnimatedContent(
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    (onboardingShellEnter(targetState, reducedMotion = true) togetherWith
                        onboardingShellExit(targetState, reducedMotion = true)).using(SizeTransform(clip = false))
                },
            ) { ready ->
                if (ready) {
                    OnboardingReadyStage(
                        opening = false,
                        reducedMotion = false,
                        sharedBackdrop = readyBackdrop,
                        rehearsalPreview = true,
                        onEntranceFinished = { readyFinished = true },
                        onContinue = {},
                    )
                } else guided(guideBackdrop, rehearsal)
            }
        }
        dockSelection?.let { selection ->
            val dark = appUsesDarkTheme(config)
            val dockBackdrop = rememberDockUnderlay()
            val visuals = remember {
                VisualEffectsState(VisualEffectMode.ColorOsGlow, VisualEffectMode.ColorOsGlow, couiKitAvailable = true)
            }
            CouiTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalVisualEffects provides visuals) {
                    SideEffect { renderedTab = selection }
                    Box(
                        Modifier.fillMaxSize()
                            .then(
                                if (recordHomeRevealLayer) {
                                    Modifier.drawWithContent {
                                        val frameSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                        if (frameSize.width <= 0 || frameSize.height <= 0) {
                                            drawContent()
                                            return@drawWithContent
                                        }
                                        if (homeRevealPreviewProgress == null) {
                                            rehearsalRevealLayer.clip = false
                                            rehearsalRevealLayer.setRectOutline()
                                            rehearsalRevealLayer.compositingStrategy = CompositingStrategy.Offscreen
                                            rehearsalRevealLayer.record(size = frameSize) {
                                                this@drawWithContent.drawContent()
                                            }
                                            if (!rehearsalRevealLayerReady) rehearsalRevealLayerReady = true
                                            drawLayer(rehearsalRevealLayer)
                                        }
                                    }
                                } else Modifier
                            )
                            .dockUnderlaySource(dockBackdrop)
                            .background(if (dark) Color(0xFF161618) else OnboardingTokens.PageBackground),
                    ) {
                        HomeSwitchPane(rootMotion, secondary = false, modifier = Modifier.fillMaxSize(),
                            pageClip = HomeSwitchClip.Page, retainContent = true) {
                            RehearseTimetable(config, homeMode, modeMotion, displayWeek) { settledWeek = it }
                        }
                        HomeSwitchPane(rootMotion, secondary = true, modifier = Modifier.fillMaxSize(),
                            pageClip = HomeSwitchClip.Page, retainContent = true) {
                            RehearseSettingsSearch(config, settingsSearchExpanded, settingsSearchState)
                        }
                    }
                    if (phoneDock && !CouiHomeDock(
                            selectedIndex = selection.ordinal,
                            dark = dark,
                            dockDark = dark,
                            dockForeground = null,
                            dockSampleBrightness = 1f,
                            buttonHidden = false,
                            config = config,
                            backdrop = dockBackdrop,
                            onSelect = {},
                            onOpenMenu = {},
                            onAttachmentSettled = { attachmentSettled = it },
                        )
                    ) SideEffect { dockAvailable = false }
                    if (homeRevealPreviewProgress != null && rehearsalRevealLayerReady) {
                        Box(
                            Modifier.fillMaxSize().drawWithCache {
                                val viewport = Rect(Offset.Zero, size)
                                val source = defaultInlineHomeRevealSource(size, density)
                                val auroraBrush = inlineHomeRevealAuroraBrush(size)
                                val borderStroke = Stroke(width = 1.dp.toPx())
                                onDrawBehind {
                                    val p = homeRevealPreviewProgress ?: return@onDrawBehind
                                    drawInlineHomeRevealCard(
                                        viewport = viewport,
                                        source = source,
                                        progress = p,
                                        screenCornerPx = screenCornerPx,
                                        auroraBrush = auroraBrush,
                                        borderStroke = borderStroke,
                                        homeLayer = rehearsalRevealLayer,
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RehearseSettingsSearch(config: ScheduleConfigEntity, expanded: Boolean, searchState: CouiSearchBarState) {
    CouiSettingsRootScaffold(
        title = "设置",
        config = config,
        search = CouiSettingsSearch(
            query = "", expanded = expanded, onQueryChange = {}, onExpandedChange = {}, requestInputFocus = false,
        ),
        rootSearchState = searchState,
    ) { padding, _, list, _, _ ->
        LazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            items(8) { item ->
                BasicText(
                    text = if (item % 2 == 0) "通用" else "课程表",
                    modifier = Modifier.homeSwitchGroup().padding(horizontal = 20.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                )
            }
        }
    }
}

@Composable
private fun RehearseTimetable(
    config: ScheduleConfigEntity,
    mode: HomeMode,
    motion: HomeSwitchMotion,
    week: Int,
    onWeekSettled: (Int) -> Unit,
) {
    val termStart = remember {
        LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusWeeks(2)
    }
    val state = remember(config, termStart) {
        val courses = List(6) { index ->
            CourseEntity(
                id = index.toLong() + 1,
                name = "课程",
                teacher = null,
                location = "教室",
                weekday = index % 3 + 1,
                periods = listOf(index * 2 + 1),
                weeks = listOf(1, 2),
                weekParity = WeekParity.ALL,
                note = null,
                scheduleId = config.id,
            )
        }
        AppState(
            courses = courses,
            allCourses = courses,
            config = config.copy(
                totalWeeks = 3, currentWeek = 1, termStartDate = termStart.toString(),
                autoCurrentWeek = false, scheduleAdjustmentsJson = "",
            ),
            periods = defaultPeriods(config.id),
            loaded = true,
        )
    }
    val date = termStart.plusWeeks((week - 1).toLong())
    val metrics = rememberHomeAdaptiveMetrics()
    val contentBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "first-launch-timetable")
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().glassBackdropProducer(contentBackdrop, enabled = mode == HomeMode.Day)) {
            HomeScreen(
                state = state,
                personalizationPreviewState = remember { PersonalizationPreviewState() },
                mode = mode,
                dayViewMode = DayViewMode.STANDARD,
                adaptiveMetrics = metrics,
                weekCardHeight = 68.dp,
                displayWeek = week,
                displayDate = date,
                backdrop = null,
                onSwipeWeek = {},
                onSwipeDay = {},
                onContentUnderTopBarChange = {},
                onWeekJumpSettled = onWeekSettled,
                dayAgentBackgroundMotionState = remember { DayAgentBackgroundMotionState() },
                onCourseClick = { _, _, _ -> },
                weekEditInteractionEnabled = false,
                modeMotion = motion,
                versionWelcomeVisible = true,
            )
        }
        if (mode == HomeMode.Day) HomeTopGradientBlur(
            config = config,
            backdrop = contentBackdrop,
            height = dayHomeTopGradientHeight(metrics),
            fullBlurHeight = dayHomeFullBlurHeight(metrics),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.padding(start = 16.dp, top = metrics.safeTop + 8.dp)) {
            HomeDateTitle(
                state = state,
                mode = mode,
                displayDate = date,
                displayWeek = week,
                dateRangeEnd = date.plusDays(6).takeIf { mode == HomeMode.Week },
                beforeScheduleTerm = false,
                afterScheduleTerm = false,
                showWeather = false,
                onReturnToday = {},
            )
        }
    }
}

@RequiresApi(29)
private suspend fun View.awaitPreparationFrame(): Boolean {
    withFrameNanos { }
    return awaitGlassFrameCommit()
}
