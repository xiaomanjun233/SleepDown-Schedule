package com.xiaomanjun.sleepdownschedule.feature.course.editor

import android.os.Build
import android.os.Trace
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.morphDismissSwipe
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.WeekCourseAdditionCorner
import com.xiaomanjun.sleepdownschedule.core.ui.layout.adaptiveWeekCardCornerRadius
import com.xiaomanjun.sleepdownschedule.core.ui.layout.contentRectPx
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizationPreview
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.feature.course.card.CourseAdjustmentBadge
import com.xiaomanjun.sleepdownschedule.feature.course.card.DayCourseCardCornerRadius
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeCornerAnchor
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation
import com.xiaomanjun.sleepdownschedule.glass.GlassMotionExperiments
import com.xiaomanjun.sleepdownschedule.glass.GlassTransitionGeometry
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphDirection
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphInput
import com.xiaomanjun.sleepdownschedule.glass.curveValues
import com.xiaomanjun.sleepdownschedule.glass.glassMorphContent
import com.xiaomanjun.sleepdownschedule.glass.glassMorphHost
import com.xiaomanjun.sleepdownschedule.glass.isAllocationEfficientFor
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.sampleGlassTransitionEnvelope
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseCreationGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.platformBlurRenderEffect
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberCrossfadeBackdrop
import com.xiaomanjun.sleepdownschedule.glass.withCurveContinuity
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeOverlayDepthProgress
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun CourseEditorContainerOverlayHost(
    request: CourseEditorOverlayRequest?,
    state: AppState,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    adaptiveMetrics: HomeAdaptiveMetrics,
    sourceCardBackdrop: Backdrop? = backdrop,
    modifier: Modifier = Modifier,
    contentInsets: PaddingValues = PaddingValues(0.dp),
    restoreCreationSource: Boolean = false,
    awaitOpeningGate: suspend () -> Unit = {},
    onDismissRequest: () -> Unit,
    onSave: (originals: List<CourseEntity>, edited: List<CourseEntity>, targetWeek: Int?) -> Unit,
    onCreate: (List<CourseEntity>, (Boolean) -> Unit) -> Unit,
    onCopy: (List<CourseEntity>, (Boolean) -> Unit) -> Unit,
    onDelete: (courses: List<CourseEntity>, targetWeek: Int?) -> Unit,
    motionState: CourseEditorMotionState,
    onMovingCourseTap: (androidx.compose.ui.geometry.Offset) -> Boolean = { false },
    onRenderedCourseIdChange: (Long?) -> Unit = {},
    onPhaseChange: (CourseEditorOverlayPhase) -> Unit = {}
) {
    val preloadContent = true
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var renderedRequest by remember { mutableStateOf<CourseEditorOverlayRequest?>(null) }
    var copySaving by remember(request) { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var editorContentMounted by remember { mutableStateOf(false) }
    var editorContentLaidOut by remember { mutableStateOf(false) }
    var sourceTaken by remember { mutableStateOf(false) }
    val progress = motionState.progress
    val latestOnRenderedCourseIdChange by rememberUpdatedState(onRenderedCourseIdChange)
    val latestOnPhaseChange by rememberUpdatedState(onPhaseChange)
    val latestAwaitOpeningGate by rememberUpdatedState(awaitOpeningGate)

    fun updatePhase(phase: CourseEditorOverlayPhase) {
        motionState.phase = phase
        latestOnPhaseChange(phase)
    }

    LaunchedEffect(request) {
        if (request != null) {
            // Reuse the same form, geometry and clock when its closing session is retargeted.
            val resuming = renderedRequest?.course?.id == request.course.id &&
                (motionState.phase == CourseEditorOverlayPhase.Closing ||
                    motionState.phase == CourseEditorOverlayPhase.Disposing)
            if (resuming) {
                renderedRequest = request
                latestOnRenderedCourseIdChange(request.course.id)
                editorContentMounted = preloadContent || editorContentMounted
            } else {
                motionState.retarget.reset()
                motionState.backgroundRetarget.reset()
                editorContentMounted = preloadContent
                editorContentLaidOut = false
                sourceTaken = false
                motionState.retractTo(null)
                val cookie = System.identityHashCode(request)
                if (Build.VERSION.SDK_INT >= 29) Trace.beginAsyncSection("SleepDown Editor.prepare", cookie)
                try {
                    updatePhase(CourseEditorOverlayPhase.Preparing)
                    renderedRequest = request
                    request.sourceHandoff?.bindProgress?.invoke { progress.value }
                    progress.snapTo(0f)
                    val initialZoom = 1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) *
                        (request.sourceHandoff?.backgroundDepth ?: 0f).coerceIn(0f, 1f)
                    motionState.backgroundZoom.snapTo(initialZoom)
                    var waitedFrames = 0
                    while (waitedFrames < 12 && (rootSize.width <= 0 || rootSize.height <= 0)) {
                        withFrameNanos { }
                        waitedFrames++
                    }
                    if (preloadContent) {
                        snapshotFlow { editorContentLaidOut }.first { it }
                    }
                    // Switch the real card and the measured shell in the same state update.
                    sourceTaken = true
                    latestOnRenderedCourseIdChange(request.course.id)
                    latestAwaitOpeningGate()
                    request.sourceHandoff?.awaitReady?.invoke()
                } finally {
                    request.sourceHandoff?.release?.invoke()
                    if (Build.VERSION.SDK_INT >= 29) Trace.endAsyncSection("SleepDown Editor.prepare", cookie)
                }
            }
            updatePhase(CourseEditorOverlayPhase.Opening)
            coroutineScope {
                launch {
                    motionState.retarget.animate(progress, 1f, CourseEditorMotion.OpenDurationMillis,
                        continuation = motionState.curveContinuity)
                }
                // The background depth (blur + zoom) trails the card on a longer, gentler
                // ease-out so it keeps settling after the card has opened — the inertial pull
                // on the home surface behind the editor.
                if (kotlin.math.abs(motionState.backgroundZoom.value - CourseEditorMotion.BackgroundZoomOpenScale) > 0.001f) {
                    launch {
                        motionState.backgroundRetarget.animate(motionState.backgroundZoom,
                            CourseEditorMotion.BackgroundZoomOpenScale, CourseEditorMotion.BackgroundZoomOpenDurationMillis,
                            CourseEditorMotion.BackgroundZoomInertialEasing,
                            if (resuming) 0 else CourseEditorMotion.BackgroundZoomDelayMillis)
                    }
                }
            }
            updatePhase(CourseEditorOverlayPhase.Open)
            if (!preloadContent) {
                withFrameNanos { }
                editorContentMounted = true
            }
        } else if (renderedRequest != null) {
            val closingRequest = renderedRequest
            val preserveBackgroundOnClose =
                closingRequest?.sourceHandoff?.shouldPreserveBackgroundOnClose?.invoke() == true
            // Native content stays with its shell through the return; inputs are blocked below.
            if (preloadContent) {
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            }
            if (!preloadContent) editorContentMounted = false
            updatePhase(CourseEditorOverlayPhase.Closing)
            coroutineScope {
                val bgJob = launch {
                    if (preserveBackgroundOnClose) {
                        snapshotFlow {
                            closingRequest?.sourceHandoff?.shouldPreserveBackgroundOnClose?.invoke() == true
                        }.first { !it }
                    }
                    motionState.backgroundRetarget.animate(
                        motionState.backgroundZoom,
                        1f,
                        CourseEditorMotion.BackgroundZoomCloseDurationMillis,
                        CourseEditorMotion.BackgroundZoomInertialEasing
                    )
                }
                motionState.retarget.animate(
                    progress,
                    0f,
                    CourseEditorMotion.CloseDurationMillis,
                    continuation = motionState.curveContinuity
                )
                if (closingRequest?.sourceHandoff?.shouldPreserveBackgroundOnClose?.invoke() == true) {
                    bgJob.cancel()
                }
            }
            motionState.backgroundZoom.snapTo(1f)
            editorContentMounted = false
            sourceTaken = false
            updatePhase(CourseEditorOverlayPhase.Disposing)
            renderedRequest = null
            latestOnRenderedCourseIdChange(null)
            motionState.retractTo(null)
            updatePhase(CourseEditorOverlayPhase.Idle)
            closingRequest?.sourceHandoff?.bindProgress?.invoke(null)
            closingRequest?.sourceHandoff?.onCloseFinished?.invoke()
        } else {
            if (motionState.phase != CourseEditorOverlayPhase.Idle || editorContentMounted || renderedRequest != null) {
                updatePhase(CourseEditorOverlayPhase.Disposing)
            }
            if (motionState.backgroundZoom.value != 1f) {
                motionState.backgroundZoom.snapTo(1f)
            }
            editorContentMounted = false
            sourceTaken = false
            latestOnRenderedCourseIdChange(null)
            motionState.retractTo(null)
            if (motionState.phase != CourseEditorOverlayPhase.Idle) {
                updatePhase(CourseEditorOverlayPhase.Idle)
            }
        }
    }

    val overlayPhase = motionState.phase
    val isOverlayActive = overlayPhase != CourseEditorOverlayPhase.Idle
    val shownRequest = request ?: renderedRequest ?: return
    val formData = remember(state.config, state.periods, state.courses, state.timetableCatalog) {
        CourseEditorFormData(
            config = state.config,
            periods = state.periods,
            courses = state.courses,
            timetableCatalog = state.timetableCatalog
        )
    }
    var contentDismissHandler by remember(shownRequest) { mutableStateOf<(() -> Unit)?>(null) }
    val onDismissHandlerChange = remember(shownRequest) {
        { handler: (() -> Unit)? -> contentDismissHandler = handler }
    }
    val dismissEditor = {
        if (!copySaving) contentDismissHandler?.invoke() ?: onDismissRequest()
    }
    val saveEditedCourse = remember(shownRequest, onSave, onCopy, onCreate) {
        { originals: List<CourseEntity>, edited: List<CourseEntity> ->
            if (shownRequest.creating) {
                if (!copySaving) {
                    copySaving = true
                    onCreate(edited.map { it.copy(id = 0, scheduleId = shownRequest.course.scheduleId) }) {
                        success -> if (!success) copySaving = false
                    }
                }
            } else if (shownRequest.copyDraft != null) {
                if (!copySaving) {
                    copySaving = true
                    onCopy(edited.map { it.copy(id = 0, scheduleId = shownRequest.copyDraft.scheduleId) }) {
                        success -> if (!success) copySaving = false
                    }
                }
            } else {
                onSave(originals, edited, shownRequest.targetWeek)
            }
        }
    }
    val deleteEditedCourse = remember(shownRequest.targetWeek, onDelete) {
        { courses: List<CourseEntity> -> onDelete(courses, shownRequest.targetWeek) }
    }
    BackHandler(enabled = isOverlayActive && request != null) {
        dismissEditor()
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val targetRect = remember(rootSize, density, adaptiveMetrics, contentInsets, layoutDirection) {
        with(density) {
            if (rootSize.width <= 0 || rootSize.height <= 0) {
                Rect.Zero
            } else if (adaptiveMetrics.isLargeScreen) {
                val window = adaptiveMetrics.contentRectPx(rootSize, density.density)
                val leftEdge = window.left + contentInsets.calculateLeftPadding(layoutDirection).toPx()
                val rightEdge = (window.right - contentInsets.calculateRightPadding(layoutDirection).toPx())
                    .coerceAtLeast(leftEdge + 1f)
                val topEdge = maxOf(window.top, (adaptiveMetrics.safeTop + contentInsets.calculateTopPadding()).toPx())
                val content = Rect(leftEdge, topEdge, rightEdge, window.bottom.coerceAtLeast(topEdge + 1f))
                val minWidth = minOf(600.dp.toPx(), content.width)
                val maxWidth = minOf(680.dp.toPx(), content.width).coerceAtLeast(minWidth)
                val maxHeight = minOf(content.height * 0.82f, 640.dp.toPx()).coerceAtLeast(
                    minOf(content.height, 420.dp.toPx())
                )
                val left = content.left + (content.width - maxWidth) / 2f
                val top = content.top + (content.height - maxHeight) / 2f
                Rect(left, top, left + maxWidth, top + maxHeight)
            } else {
                val maxWidth = minOf(rootSize.width * 0.92f, 600.dp.toPx())
                val maxHeight = minOf(rootSize.height * 0.82f, 600.dp.toPx())
                val left = (rootSize.width - maxWidth) / 2f
                val top = (rootSize.height - maxHeight) / 2f
                Rect(left, top, left + maxWidth, top + maxHeight)
            }
        }
    }
    if (targetRect == Rect.Zero) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
        )
        return
    }

    val requestedSourceBounds = if (
        overlayPhase == CourseEditorOverlayPhase.Closing ||
        overlayPhase == CourseEditorOverlayPhase.Disposing
    ) {
        motionState.closingSourceBoundsOverride ?: shownRequest.sourceBoundsInRoot
    } else {
        shownRequest.sourceBoundsInRoot
    }
    val validSource = validSourceRect(requestedSourceBounds, rootSize)
    val sourceRect = validSource ?: targetRect
    val hasSourceTransform = validSource != null
    // targetWeek is also required when a day-view course is edited, so it cannot identify
    // the visual source. Keep the source layout captured with the request instead.
    val sourceIsWeekCard = !shownRequest.sourceIsDayCard
    val dayAppearance = shownRequest.sourceDayAppearance
    val weekAppearance = shownRequest.sourceWeekAppearance?.takeIf { sourceRect == shownRequest.sourceBoundsInRoot }
    val previewCornerProgress = LocalPersonalizationPreview.current?.weekCardCornerProgress
        ?: config.weekCardCornerProgress
    val sourceCornerPx = remember(
        sourceRect,
        density,
        adaptiveMetrics,
        sourceIsWeekCard,
        shownRequest.creating,
        dayAppearance?.cornerRadius,
        weekAppearance?.cornerRadius,
        previewCornerProgress
    ) {
        with(density) {
            if (shownRequest.creating) {
                WeekCourseAdditionCorner.toPx()
            } else if (sourceIsWeekCard) {
                (weekAppearance?.cornerRadius ?: adaptiveWeekCardCornerRadius(
                    cardWidth = sourceRect.width.toDp(),
                    cardHeight = sourceRect.height.toDp(),
                    windowWidth = adaptiveMetrics.screenWidth,
                    windowHeight = adaptiveMetrics.screenHeight,
                    progress = previewCornerProgress
                )).toPx()
            } else {
                (dayAppearance?.cornerRadius ?: DayCourseCardCornerRadius).toPx()
            }
        }
    }
    // A copy can land elsewhere, but its upper/lower taper follows the opening source.
    val openingSource = validSourceRect(shownRequest.sourceBoundsInRoot, rootSize)
    val morphSpec = remember(
        sourceRect,
        targetRect,
        sourceCornerPx,
        adaptiveMetrics,
        density.density,
        hasSourceTransform,
        preloadContent
    ) {
        legacyCourseEditorMorphSpec(
            source = sourceRect,
            target = targetRect,
            sourceCornerRadiusPx = sourceCornerPx,
            targetCornerRadiusPx = with(density) { 32.dp.toPx() },
            maximumArcPx = with(density) { adaptiveMetrics.animationArc.toPx() },
            sourceBlurMaxPx = with(density) { 6.dp.toPx() },
            destinationBlurMaxPx = with(density) { 5.dp.toPx() },
            hasSourceTransform = hasSourceTransform,
            preloadedContent = preloadContent,
            earlyContentHandoff = true
        )
    }
    DisposableEffect(morphSpec, openingSource, targetRect) {
        val sampler: (Float, Boolean) -> FloatArray = { p, closing ->
            val frame = morphSpec.frame(LiquidMorphInput(sourceRect, targetRect, p,
                if (closing) LiquidMorphDirection.Closing else LiquidMorphDirection.Opening))
            val taper = openingSource?.let {
                courseEditorOpeningTaper(p, it.center.y - targetRect.center.y, targetRect.height, closing)
            } ?: 0f
            frame.curveValues(taper)
        }
        motionState.curveContinuity.bind(sampler) { current, closing ->
            val captured = Rect(current[0], current[1], current[2], current[3])
            val from = if (closing) sourceRect else captured
            val to = if (closing) captured else targetRect
            val rebased = legacyCourseEditorMorphSpec(
                from, to, if (closing) sourceCornerPx else current[4],
                if (closing) current[4] else with(density) { 32.dp.toPx() },
                with(density) { adaptiveMetrics.animationArc.toPx() },
                with(density) { 6.dp.toPx() }, with(density) { 5.dp.toPx() },
                hasSourceTransform, preloadContent, earlyContentHandoff = true)
            val frames: (Float) -> FloatArray = { p ->
                val taperVal = courseEditorOpeningTaper(p, from.center.y - to.center.y, to.height, closing)
                rebased.frame(LiquidMorphInput(from, to, p,
                    if (closing) LiquidMorphDirection.Closing else LiquidMorphDirection.Opening))
                    .curveValues(taperVal)
            }
            frames
        }
        onDispose { motionState.curveContinuity.unbind(sampler) }
    }
    val materialEnvelope = remember(morphSpec, sourceRect, targetRect) {
        // A tapered shell cannot be represented by the fixed envelope's rounded-rectangle SDF.
        if (!GlassMotionExperiments.fixedMorph || hasSourceTransform) null else {
            sampleGlassTransitionEnvelope(
                tracks = LiquidMorphDirection.entries.map { direction ->
                    { p: Float ->
                        val frame = morphSpec.frame(LiquidMorphInput(sourceRect, targetRect, p, direction))
                        GlassTransitionGeometry(frame.rect, frame.cornerRadiusPx)
                    }
                },
                steps = 256,
                effectPaddingPx = 2f
            ).takeIf { it.isAllocationEfficientFor(GlassTransitionGeometry(targetRect, 0f), 1.65f) }
        }
    }
    val closingMorph = overlayPhase == CourseEditorOverlayPhase.Closing ||
        overlayPhase == CourseEditorOverlayPhase.Disposing
    val sourceCourse = dayAppearance?.course ?: weekAppearance?.course ?: shownRequest.course
    val shellCourse = if (closingMorph) motionState.closingCourseOverride ?: sourceCourse else sourceCourse
    val sourceMuted = dayAppearance?.muted ?: weekAppearance?.muted ?: (shownRequest.sourceAdjustmentLabel == "停")
    val sourceBadge = dayAppearance?.adjustmentLabel ?: weekAppearance?.adjustmentLabel ?: shownRequest.sourceAdjustmentLabel
    val frameState = remember(morphSpec, sourceRect, targetRect, closingMorph, overlayPhase, density, motionState) {
        derivedStateOf {
            morphSpec.frame(
                LiquidMorphInput(
                    source = sourceRect,
                    target = targetRect,
                    rawProgress = progress.value.coerceIn(0f, 1f),
                    direction = if (closingMorph) LiquidMorphDirection.Closing else LiquidMorphDirection.Opening,
                    backdropScale = motionState.backgroundZoom.value,
                    backdropBlurPx = with(density) {
                        22.dp.toPx() * homeOverlayDepthProgress(motionState.backgroundZoom.value, CourseEditorMotion.BackgroundZoomOpenScale)
                    },
                    useCachedBackdrop = overlayPhase == CourseEditorOverlayPhase.Preparing ||
                        overlayPhase == CourseEditorOverlayPhase.Opening ||
                        overlayPhase == CourseEditorOverlayPhase.Closing ||
                        overlayPhase == CourseEditorOverlayPhase.Disposing
                )
            ).withCurveContinuity(motionState.curveContinuity, progress.value)
        }
    }
    val morphFrame by frameState
    val materialGeometry = remember(frameState, density) {
        derivedStateOf {
            GlassTransitionGeometry(
                morphFrame.rect,
                with(density) { morphFrame.cornerRadiusPx.coerceIn(6.dp.toPx(), 36.dp.toPx()) }
            )
        }
    }
    val fixedMaterialEligible = !shownRequest.creating &&
        com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion() &&
        com.xiaomanjun.sleepdownschedule.core.performance.effectiveAppMaterialPolicy().denseMaterials &&
        config.courseCardGlassEnabled && config.hasAnyWallpaper() &&
        backdrop != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val materialAllocation = remember(materialEnvelope, materialGeometry, overlayPhase, config.courseCardBlur, density.density, fixedMaterialEligible) {
        if (materialEnvelope == null || overlayPhase == CourseEditorOverlayPhase.Open ||
            !fixedMaterialEligible) null else {
            GlassMorphAllocation(materialEnvelope, { materialGeometry.value },
                with(density) { maxOf(config.courseCardBlur, 10f).dp.toPx() })
        }
    }
    val animatedModifier = Modifier
        .absoluteOffset {
            val animatedRect = morphFrame.rect
            IntOffset(
                animatedRect.left.roundToInt(),
                animatedRect.top.roundToInt()
            )
        }
        .layout { measurable, constraints ->
            val rect = morphFrame.rect
            val width = constraints.constrainWidth(rect.width.roundToInt().coerceAtLeast(1))
            val height = constraints.constrainHeight(rect.height.roundToInt().coerceAtLeast(1))
            val placeable = measurable.measure(Constraints.fixed(width, height))
            layout(width, height) { placeable.place(0, 0) }
        }
    val corner = remember(frameState, density, sourceIsWeekCard, sourceCornerPx, sourceRect) {
        derivedStateOf {
            with(density) {
                val radius = if (sourceIsWeekCard) morphFrame.cornerRadiusPx else {
                    courseEditorDayCornerRadius(
                        sourceCornerPx, courseEditorSourceScale(sourceRect, morphFrame.rect),
                        32.dp.toPx(), morphFrame.content.destinationContentAlpha
                    )
                }
                radius.coerceAtLeast(0f).toDp()
            }
        }
    }
    val taper = remember(openingSource, targetRect, overlayPhase, closingMorph, progress) {
        derivedStateOf {
            if (openingSource != null && (overlayPhase == CourseEditorOverlayPhase.Opening || closingMorph)) {
                motionState.curveContinuity.value(13, progress.value, courseEditorOpeningTaper(
                    progress.value.coerceIn(0f, 1f),
                    openingSource.center.y - targetRect.center.y,
                    targetRect.height,
                    closing = closingMorph
                ))
            } else 0f
        }
    }
    val shellShape = remember(corner, density.density, taper) {
        with(density) {
            CourseEditorMorphCornerShape(
                32.dp.toPx(), 32.dp.toPx(), sourceDensity = density.density,
                radiusProvider = { corner.value.toPx() }, taperProvider = { taper.value }
            )
        }
    }
    // A day card or shortcut preview starts on the wallpaper before introducing the page underlay.
    val blendedMorphBackdrop = com.xiaomanjun.sleepdownschedule.glass.ui.rememberCrossfadeBackdrop(
        source = if (hasSourceTransform &&
            (shownRequest.creating || shownRequest.sourceIsDayCard || shownRequest.sourceHandoff != null)) {
            sourceCardBackdrop
        } else backdrop,
        destination = backdrop,
        progress = { courseEditorSmoothStep(0.12f, 0.62f, morphFrame.shapeProgress) }
    )
    // A wrapper around the wallpaper breaks CourseGlassCard's shared-blur identity check.
    // Start with the clicked day card's actual input and sampling path, then hand off to
    // the screen-space scene. This also keeps stopped cards' complete material at frame 0.
    val morphBackdrop = when {
        shownRequest.sourceIsDayCard && morphFrame.shapeProgress <= 0.12f && dayAppearance != null ->
            dayAppearance.backdrop
        else -> blendedMorphBackdrop
    }
    val shortcutOwnsSource = shownRequest.sourceHandoff != null &&
        (overlayPhase == CourseEditorOverlayPhase.Idle || overlayPhase == CourseEditorOverlayPhase.Preparing)
    val morphSurfaceAlpha = if (sourceTaken && !shortcutOwnsSource) 1f else 0f
    val sourceCoverAlpha = remember(frameState, hasSourceTransform, overlayPhase) {
        derivedStateOf {
            if (hasSourceTransform) {
                when (overlayPhase) {
                    CourseEditorOverlayPhase.Preparing,
                    CourseEditorOverlayPhase.Opening,
                    CourseEditorOverlayPhase.Closing,
                    CourseEditorOverlayPhase.Disposing -> morphFrame.content.sourceAlpha
                    else -> 0f
                }
            } else 0f
        }
    }
    val showSourceCover by remember(sourceCoverAlpha) {
        derivedStateOf { sourceCoverAlpha.value > 0.001f }
    }
    val sourceMaterialBackdrop = when {
        dayAppearance != null -> dayAppearance.backdrop
        weekAppearance != null -> weekAppearance.backdrop
        else -> sourceCardBackdrop
    }
    val sourceBodyHeight = remember(frameState, sourceRect) {
        { sourceRect.height * courseEditorSourceScale(sourceRect, frameState.value.rect) }
    }
    val sourceBodyDirection = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
    val sourceBlurEffects = remember(density) {
        List(5) { step -> platformBlurRenderEffect(with(density) { (6.dp * (step / 4f)).toPx() }) }
    }
    val sourceBlurMaxPx = with(density) { 6.dp.toPx() }
    val editorFormBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "course-editor-shell"
    )
    val textColor = if (backdrop != null) {
        LocalAdaptiveGlass.current.contentColor
    } else {
        glassForegroundColor(config)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it }
            .morphDismissSwipe(isOverlayActive && overlayPhase != CourseEditorOverlayPhase.Open,
                onTapTarget = onMovingCourseTap) { dismissEditor() }
            .drawWithContent {
                val sourceClip = shownRequest.sourceClipBoundsInRoot
                    ?.takeIf { sourceRect == shownRequest.sourceBoundsInRoot }
                if (sourceClip == null || sourceClip == sourceRect || morphFrame.shapeProgress >= 0.999f) {
                    drawContent()
                } else {
                    // Keep the LazyColumn's cropped edges at the source endpoint, then release
                    // them with the morph. Geometry and text still use the full original card.
                    val rect = morphFrame.rect
                    val remaining = 1f - morphFrame.shapeProgress.coerceIn(0f, 1f)
                    clipRect(
                        left = if (sourceClip.left > sourceRect.left)
                            rect.left + (sourceClip.left - sourceRect.left) * remaining else 0f,
                        top = if (sourceClip.top > sourceRect.top)
                            rect.top + (sourceClip.top - sourceRect.top) * remaining else 0f,
                        right = if (sourceClip.right < sourceRect.right)
                            rect.right - (sourceRect.right - sourceClip.right) * remaining else size.width,
                        bottom = if (sourceClip.bottom < sourceRect.bottom)
                            rect.bottom - (sourceRect.bottom - sourceClip.bottom) * remaining else size.height
                    ) { this@drawWithContent.drawContent() }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (request != null) Modifier.clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { dismissEditor() } else Modifier)
        )
        CourseEditorAnimatedContainer(
            backdrop = morphBackdrop,
            config = config,
            course = shellCourse,
            muted = sourceMuted,
            expandedOutlineLight = shownRequest.sourceIsDayCard,
            shape = shellShape,
            progressProvider = { morphFrame.shapeProgress },
            alpha = morphSurfaceAlpha,
            surfaceAlpha = if (hasSourceTransform) {
                { 1f - sourceCoverAlpha.value }
            } else { { 1f } },
            surfaceBackdrop = editorFormBackdrop,
            modifier = when {
                materialAllocation != null -> Modifier.glassMorphHost(materialAllocation)
                shownRequest.creating && closingMorph && !restoreCreationSource -> animatedModifier.graphicsLayer {
                    val presence = courseEditorSmoothStep(0f, 0.34f, progress.value)
                    alpha = presence
                    scaleX = 0.80f + 0.20f * presence
                    scaleY = scaleX
                }
                else -> animatedModifier
            },
            morphAllocation = materialAllocation
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (materialAllocation != null) Modifier.glassMorphContent(materialAllocation) else Modifier)
                    .clip(shellShape)
            ) {
                if (editorContentMounted && (preloadContent ||
                        request != null && overlayPhase == CourseEditorOverlayPhase.Open)) {
                    key(shownRequest.course.id, shownRequest.copyDraft, shownRequest.creating) {
                        CourseEditorFormLayer(
                            targetRect = targetRect,
                            cornerProvider = remember(corner) { { corner.value } },
                            textColor = textColor,
                            formData = formData,
                            course = shownRequest.course,
                            copyDraft = shownRequest.copyDraft,
                            newCourseDraft = shownRequest.course.takeIf { shownRequest.creating },
                            contextMessage = shownRequest.contextMessage,
                            backdrop = editorFormBackdrop,
                            onDismissRequest = { if (!copySaving) onDismissRequest() },
                            onDismissHandlerChange = onDismissHandlerChange,
                            onSave = saveEditedCourse,
                            onDelete = deleteEditedCourse,
                            modifier = Modifier.courseEditorContentTaper { taper.value },
                            liveFrame = remember(frameState) { { frameState.value } },
                            interactive = overlayPhase == CourseEditorOverlayPhase.Open,
                            onContentLaidOut = { editorContentLaidOut = true }
                        )
                    }
                }
                if (showSourceCover && shownRequest.creating) {
                    CourseCreationGlass(
                        backdrop = sourceCardBackdrop ?: backdrop,
                        config = config,
                        shape = shellShape,
                        modifier = Modifier.matchParentSize().graphicsLayer { alpha = sourceCoverAlpha.value },
                    ) {
                        Box(Modifier.matchParentSize().courseEditorContentTaper { taper.value }, contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_add_course), contentDescription = null,
                                tint = glassForegroundColor(config),
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }
                } else if (showSourceCover) {
                    CourseGlassCard(
                        backdrop = sourceMaterialBackdrop,
                        config = config,
                        course = shellCourse,
                        muted = sourceMuted,
                        expandedOutlineLight = !sourceIsWeekCard,
                        followTouch = false,
                        shape = shellShape,
                        tintHeightPx = sourceBodyHeight,
                        modifier = Modifier.matchParentSize().graphicsLayer { alpha = sourceCoverAlpha.value }
                    ) {
                        Box(Modifier.fillMaxSize().courseEditorContentTaper { taper.value }) {
                            CourseEditorSourceContent(
                                course = shellCourse,
                                config = config,
                                sourceIsWide = !sourceIsWeekCard,
                                adaptiveMetrics = adaptiveMetrics,
                                adjustmentLabel = sourceBadge,
                                dayAppearance = dayAppearance,
                                weekAppearance = weekAppearance,
                                muted = sourceMuted,
                                sourceCorner = with(density) { sourceCornerPx.toDp() },
                                modifier = Modifier
                                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                                    .requiredSize(
                                        with(density) { sourceRect.width.toDp() },
                                        with(density) { sourceRect.height.toDp() }
                                    )
                                    .graphicsLayer {
                                        val scale = courseEditorSourceScale(sourceRect, morphFrame.rect)
                                        transformOrigin = TransformOrigin(0.5f, 0f)
                                        translationX = sourceBodyDirection * (morphFrame.rect.width - sourceRect.width) / 2f
                                        scaleX = scale
                                        scaleY = scale
                                        val step = (morphFrame.content.sourceBlurPx / sourceBlurMaxPx * 4f)
                                            .roundToInt().coerceIn(0, 4)
                                        renderEffect = sourceBlurEffects[step]
                                    }
                            )
                        }
                    }
                }
                if (preloadContent && overlayPhase != CourseEditorOverlayPhase.Open) {
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    })
                }
            }
        }
        if (sourceTaken && !shortcutOwnsSource && showSourceCover && sourceBadge != null) {
            // The original badge straddles the card's rounded edge. Keep its clone outside
            // the shell clip too, otherwise a stopped/makeup card starts with a cut-off badge.
            Box(animatedModifier.graphicsLayer {
                alpha = sourceCoverAlpha.value
                // Modulate the vector label directly so alpha does not crop its small outset.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.courseEditorContentTaper { taper.value }) {
                val badgeSourceModifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(with(density) { sourceRect.width.toDp() }, with(density) { sourceRect.height.toDp() })
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationX = sourceBodyDirection * (morphFrame.rect.width - sourceRect.width) / 2f
                        scaleX = courseEditorSourceScale(sourceRect, morphFrame.rect)
                        scaleY = scaleX
                    }
                Box(badgeSourceModifier) {
                    com.xiaomanjun.sleepdownschedule.feature.course.card.CourseAdjustmentBadge(
                        sourceBadge, sourceMaterialBackdrop, config,
                        Modifier.align(Alignment.BottomEnd)
                            .courseBadgeCornerAnchor(with(density) { sourceCornerPx.toDp() })
                    )
                }
            }
        }
    }
}

private fun validSourceRect(rect: Rect?, rootSize: IntSize): Rect? {
    if (rect == null || rect.width <= 2f || rect.height <= 2f) return null
    if (rootSize.width <= 0 || rootSize.height <= 0) return null
    val root = Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    if (!rect.overlaps(root)) return null
    // Preserve the original geometry even if part of a scrolling card is outside the window.
    // Such sources use the measured content clone instead of stretching a cropped snapshot.
    return rect
}
