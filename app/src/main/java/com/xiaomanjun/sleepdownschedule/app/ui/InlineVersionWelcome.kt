package com.xiaomanjun.sleepdownschedule.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Trace
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.EduImportActivity
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.PendingImportSetupStore
import com.xiaomanjun.sleepdownschedule.domain.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.onboarding.OnboardingPageCanvas
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeMode
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeScreen
import com.xiaomanjun.sleepdownschedule.feature.onboarding.defaultInlineHomeRevealSource
import com.xiaomanjun.sleepdownschedule.feature.onboarding.drawInlineHomeRevealCard
import com.xiaomanjun.sleepdownschedule.feature.onboarding.inlineHomeRevealAuroraBrush
import com.xiaomanjun.sleepdownschedule.glass.awaitGlassFrameCommit
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private data class WelcomeExit(val boundsInWindow: Rect?, val openImport: Boolean)
private const val InlineNoticeQuietMillis = 1_500L
private const val InlineHomeRevealMillis = 520
// Unhurried launch out of the capsule with a long, smooth decelerating cushion into screen corners.
private val InlineHomeRevealEasing = CubicBezierEasing(0.24f, 0.48f, 0.20f, 1f)

@Composable
internal fun rememberInlineNoticeReady(noticeId: Long?, homeIdle: Boolean): Boolean {
    val view = LocalView.current
    var ready by remember(noticeId) { mutableStateOf(false) }
    LaunchedEffect(noticeId, homeIdle, view) {
        if (noticeId == null || !homeIdle || ready) return@LaunchedEffect
        withFrameNanos { }
        withTimeoutOrNull(120L) { view.awaitGlassFrameCommit() }
        delay(InlineNoticeQuietMillis)
        if (Build.VERSION.SDK_INT >= 29) Trace.beginSection("SleepDown.Onboarding.NoticeReady")
        try {
            ready = true
        } finally {
            if (Build.VERSION.SDK_INT >= 29) Trace.endSection()
        }
    }
    return ready
}

/** A hardware-rounded capsule-to-fullscreen card morph over the already mounted Home page. */
@Composable
internal fun InlineVersionWelcome(
    activity: Activity,
    homeReady: Boolean,
    homeRevealLayer: GraphicsLayer? = null,
    state: AppState,
    viewModel: ScheduleViewModel,
    mode: VersionWelcomeMode = VersionWelcomeMode.ColorOsOnboarding,
    prepareFirstLaunch: Boolean = false,
    initialConfig: ScheduleConfigEntity = defaultConfig(),
    hasExistingCourses: Boolean = false,
    onSaveGeneralConfig: (ScheduleConfigEntity) -> Unit = {},
    onSaveNotificationConfig: (ScheduleConfigEntity) -> Unit = {},
    onPrepareHome: () -> Unit,
    onPrepareHomeReveal: (Boolean) -> Unit,
    onRevealActiveChanged: (Boolean) -> Unit = {},
    onLightBackground: (Boolean) -> Unit,
    onDecline: () -> Unit = { activity.finishAffinity() },
    onFinished: (Boolean) -> Unit,
) {
    val exitState = remember { mutableStateOf<WelcomeExit?>(null) }
    val exitLocked = remember { AtomicBoolean(false) }
    val homeFrameReadyState = remember { mutableStateOf(false) }
    val readyPageVisibleState = remember { mutableStateOf(false) }
    val homeReadyState = rememberUpdatedState(homeReady)
    val homeRevealLayerState = rememberUpdatedState(homeRevealLayer)
    var offsetInWindow by remember { mutableStateOf(Offset.Zero) }
    val reveal = remember { Animatable(0f) }
    val view = LocalView.current
    val screenCornerPx = deviceScreenCornerRadiusPx()
    val latestOnRevealActiveChanged by rememberUpdatedState(onRevealActiveChanged)
    val latestOnFinished by rememberUpdatedState(onFinished)
    fun beginExit(boundsInWindow: Rect?, openImport: Boolean) {
        if (!exitLocked.compareAndSet(false, true)) return
        exitState.value = WelcomeExit(boundsInWindow, openImport)
        onPrepareHome()
        onPrepareHomeReveal(true)
    }

    DisposableEffect(homeRevealLayer) {
        onDispose {
            homeRevealLayer?.clip = false
            homeRevealLayer?.setRectOutline()
        }
    }

    LaunchedEffect(homeReady, readyPageVisibleState.value) {
        if (!homeReady) {
            homeFrameReadyState.value = false
            return@LaunchedEffect
        }
        withFrameNanos { }
        withTimeoutOrNull(120L) { view.awaitGlassFrameCommit() }
        homeFrameReadyState.value = true
    }
    LaunchedEffect(Unit) {
        val (request, _) = snapshotFlow { exitState.value to homeFrameReadyState.value }
            .first { (req, ready) -> req != null && ready }
        val exitRequest = requireNotNull(request)
        if (exitRequest.boundsInWindow?.isEmpty == false) {
            latestOnRevealActiveChanged(true)
            val cookie = System.identityHashCode(reveal)
            if (Build.VERSION.SDK_INT >= 29) Trace.beginAsyncSection("SleepDown.Onboarding.HomeReveal", cookie)
            try {
                // Step past 0f immediately so frame 0 renders the lightweight GPU card morph
                // instead of redrawing the live Ready stage and glass backdrop.
                reveal.snapTo(0.001f)
                reveal.animateTo(1f, tween(InlineHomeRevealMillis, easing = InlineHomeRevealEasing))
            } finally {
                if (Build.VERSION.SDK_INT >= 29) Trace.endAsyncSection("SleepDown.Onboarding.HomeReveal", cookie)
            }
            // Let the fully open 1:1 Home frame commit, then hand back drawing to MainActivity's
            // frozen Home layer before tearing down the overlay so unmount and live rasterization
            // never collide on the same frame.
            repeat(2) { withFrameNanos { } }
            latestOnRevealActiveChanged(false)
            withFrameNanos { }
        }
        latestOnFinished(exitRequest.openImport)
    }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { offsetInWindow = it.positionInWindow() }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (exitLocked.get()) event.changes.forEach { it.consume() }
                    }
                }
            }
            .drawWithCache {
                val viewport = Rect(Offset.Zero, size)
                val warmSource = defaultInlineHomeRevealSource(size, density)
                val auroraBrush = inlineHomeRevealAuroraBrush(size)
                val fallbackCurtain = Path().apply { fillType = PathFillType.EvenOdd }
                val borderStroke = Stroke(width = 1.dp.toPx())
                var morphPipelineWarmed = false

                onDrawWithContent {
                    val progress = reveal.value
                    val source = exitState.value?.boundsInWindow?.translate(-offsetInWindow)
                    val homeLayer = homeRevealLayerState.value
                    if (progress <= 0f || source == null) {
                        val readyVisible = readyPageVisibleState.value
                        val homeIsReady = homeReadyState.value
                        if (Build.VERSION.SDK_INT >= 29 &&
                            readyVisible &&
                            homeIsReady &&
                            homeLayer != null &&
                            !morphPipelineWarmed
                        ) {
                            morphPipelineWarmed = true
                            // Warm both veil+halo and mid-morph RRect-clipped TextureOp branches
                            // behind the split-rect Ready backdrop so the 520ms reveal has 0 misses.
                            drawInlineHomeRevealCard(
                                viewport = viewport,
                                source = warmSource,
                                progress = 0.02f,
                                screenCornerPx = screenCornerPx,
                                auroraBrush = auroraBrush,
                                borderStroke = borderStroke,
                                homeLayer = homeLayer,
                            )
                            drawInlineHomeRevealCard(
                                viewport = viewport,
                                source = warmSource,
                                progress = 0.36f,
                                screenCornerPx = screenCornerPx,
                                auroraBrush = auroraBrush,
                                borderStroke = borderStroke,
                                homeLayer = homeLayer,
                            )
                            homeLayer.clip = false
                            homeLayer.setRectOutline()
                        }
                        drawContent()
                        return@onDrawWithContent
                    }
                    if (homeLayer != null) {
                        drawInlineHomeRevealCard(
                            viewport = viewport,
                            source = source,
                            progress = progress,
                            screenCornerPx = screenCornerPx,
                            auroraBrush = auroraBrush,
                            borderStroke = borderStroke,
                            homeLayer = homeLayer,
                        )
                    } else if (progress < 1f) {
                        val opening = Rect(
                            lerp(source.left, viewport.left, progress).coerceIn(0f, size.width),
                            lerp(source.top, viewport.top, progress).coerceIn(0f, size.height),
                            lerp(source.right, viewport.right, progress).coerceIn(0f, size.width),
                            lerp(source.bottom, viewport.bottom, progress).coerceIn(0f, size.height),
                        )
                        val startRadius = minOf(source.width, source.height) * 0.5f
                        val radius = lerp(startRadius, screenCornerPx, progress)
                            .coerceIn(0f, minOf(opening.width, opening.height) * 0.5f)
                        val curtainAlpha = ((1f - progress) / 0.10f).coerceIn(0f, 1f)
                        fallbackCurtain.rewind()
                        fallbackCurtain.fillType = PathFillType.EvenOdd
                        fallbackCurtain.addRect(viewport)
                        fallbackCurtain.addRoundRect(RoundRect(opening, CornerRadius(radius)))
                        drawPath(fallbackCurtain, OnboardingPageCanvas.copy(alpha = curtainAlpha))
                    }
                }
            }
    ) {
        VersionWelcomeScreen(
            opening = false,
            onPrepareHome = onPrepareHome,
            onPrepareHomeReveal = {
                readyPageVisibleState.value = it
                onPrepareHomeReveal(it)
            },
            onRevealHome = ::beginExit,
            onLightBackground = onLightBackground,
            mode = mode,
            prepareFirstLaunch = prepareFirstLaunch,
            initialConfig = initialConfig,
            hasExistingCourses = hasExistingCourses,
            onSaveGeneralConfig = onSaveGeneralConfig,
            onSaveNotificationConfig = onSaveNotificationConfig,
            importState = state,
            onCommitImportDraft = { draft, createNew, onFailure, onSuccess ->
                viewModel.importDraft(draft, createNew, state.config.id, onFailure = onFailure) { scheduleId ->
                    PendingImportSetupStore.put(activity, scheduleId)
                    onSuccess(scheduleId)
                }
            },
            onLaunchEduAdapter = { adapter -> launchOnboardingEduAdapter(activity, adapter) },
            onDecline = onDecline,
            onContinue = { source -> beginExit(source?.liveTransitionBoundsInActivity(activity), false) },
        )
    }
    InlineWelcomeExitBackGuard { exitState.value != null }
}

@Composable
private fun InlineWelcomeExitBackGuard(active: () -> Boolean) {
    BackHandler(enabled = active()) { }
}

internal fun launchOnboardingEduAdapter(activity: Activity, adapter: EduAdapter) {
    ActivityTransitionCoordinator.openImmediate(
        activity,
        TransitionRouteId.SchoolSelectToEduImport,
        Intent(activity, EduImportActivity::class.java).putExtra(EduAdapterExtra, adapter.toIntentKey()),
    )
}
