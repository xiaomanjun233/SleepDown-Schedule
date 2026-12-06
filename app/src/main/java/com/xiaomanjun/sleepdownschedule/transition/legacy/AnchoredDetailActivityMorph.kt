package com.xiaomanjun.sleepdownschedule.transition.legacy

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.glass.DeferredGlassRoundedRectangle
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.transition.AnchoredLegacyProfileId
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal data class AnchoredMorphSnapshots(
    val background: Bitmap,
    val source: Bitmap? = null,
    val collapse: Bitmap? = null,
)

internal fun detailMorphUsesTransientClip(progress: Float, closing: Boolean): Boolean =
    closing || progress < 1f

internal fun anchoredStableContentOffsetPx(
    positionInRootPx: Float,
    shellStartPx: Float,
    rootExtentPx: Float,
    shellExtentPx: Float,
): Float = positionInRootPx - shellStartPx + (rootExtentPx - shellExtentPx) / 2f

internal enum class AnchoredDetailOpeningMode { AnimateLegacy, HoldSourceFrame, ShowDestination }

private data class LegacyReturn(
    val anchor: TransitionAnchorFrame?,
    val fromPresentedPage: Boolean,
    val floatingAddStart: HomeAnchoredMorphGeometry?,
)

@Composable
internal fun AnchoredDetailActivityMorph(
    openingAnchor: TransitionAnchorFrame?,
    resolvedReturnAnchor: () -> TransitionAnchorFrame?,
    profileId: AnchoredLegacyProfileId?,
    backgroundSnapshot: Bitmap?,
    blurredBackgroundSnapshot: Bitmap?,
    captureFloatingBackdrop: (suspend () -> SeamlessBackdropFrame?)?,
    animateWithoutAnchor: Boolean,
    destinationFirstOpening: Boolean,
    openingMode: AnchoredDetailOpeningMode,
    openingReady: Boolean,
    floatingAddSource: Boolean,
    onLegacyMotionStart: () -> Unit,
    onOpened: () -> Unit,
    onCloseRequested: () -> Boolean,
    onFinished: () -> Unit,
    handleSystemBack: Boolean,
    nativeRoundClip: Boolean,
    sourceContent: @Composable BoxScope.() -> Unit,
    content: @Composable (requestClose: () -> Unit) -> Unit,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var windowOffset by remember { mutableStateOf(Offset.Zero) }
    val showDestination = openingMode == AnchoredDetailOpeningMode.ShowDestination
    val hasOpeningMotion = openingAnchor != null || animateWithoutAnchor
    val initial = if (hasOpeningMotion) 0f else 1f
    val extent = remember { Animatable(initial) }
    val vertical = remember { Animatable(initial) }
    val backgroundScale = remember { Animatable(1f) }
    var floatingBackdrop by remember { mutableStateOf<SeamlessBackdropFrame?>(null) }
    val clearBackdrop = floatingBackdrop?.clear ?: backgroundSnapshot
    val blurredBackdrop = floatingBackdrop?.blurred ?: blurredBackgroundSnapshot
    var returnFlight by remember { mutableStateOf<LegacyReturn?>(null) }
    val closing = returnFlight != null
    var legacyReturnStarted by remember { mutableStateOf(false) }
    var openingMotionRunning by remember { mutableStateOf(false) }
    var floatingSourceTransferred by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestOpened by rememberUpdatedState(onOpened)
    val latestFinished by rememberUpdatedState(onFinished)
    val activeAnchor = if (closing) returnFlight?.anchor else openingAnchor
    val style = pageMorphStyle(profileId, activeAnchor?.boundsInWindow, activeAnchor?.cornerRadiusPx ?: 0f, floatingAddSource)
    val motion = SharedViewFallbackMotion
    val targetRadius = deviceScreenCornerRadiusPx()
    val floatingAddStart = returnFlight?.floatingAddStart
    val showPresentedPage = !legacyReturnStarted && (floatingAddStart != null ||
        (returnFlight?.fromPresentedPage ?: showDestination))
    val currentProgress = { if (showPresentedPage) 1f else extent.value }
    val currentVertical = { if (showPresentedPage) 1f else vertical.value }
    val latestProgress = rememberUpdatedState(currentProgress)
    val settled by remember(closing) {
        derivedStateOf { !openingMotionRunning && !detailMorphUsesTransientClip(latestProgress.value(), closing) }
    }

    fun close() {
        if (returnFlight != null) return
        val fromPresentedPage = showDestination
        if (onCloseRequested()) return
        val target = resolvedReturnAnchor()
        if (!hasOpeningMotion && target == null && !showDestination) {
            latestFinished()
            return
        }
        val start = if (floatingAddSource && hasOpeningMotion && viewport != IntSize.Zero) {
            val full = Rect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat())
            val source = openingAnchor?.boundsInWindow?.translate(-windowOffset) ?: unanchoredPageStart(full)
            // A return can target different bounds. Restart its interpolation at the visible frame.
            val progress = currentProgress()
            sharedViewGeometry(source, full, openingAnchor?.cornerRadiusPx ?: targetRadius, targetRadius,
                progress, seamlessPageTravel(source, full, progress))
        } else null
        returnFlight = LegacyReturn(target, fromPresentedPage, start)
        onLegacyMotionStart()
        scope.launch {
            if (fromPresentedPage || start != null) {
                extent.snapTo(1f)
                vertical.snapTo(1f)
            }
            legacyReturnStarted = true
            val spec = if (target == null) UnanchoredPageMotion else motion.close
            coroutineScope {
                if (clearBackdrop != null) launch { backgroundScale.animateTo(1f, motion.backgroundClose) }
                launch { extent.animateTo(0f, spec) }
                if (!floatingAddSource || start != null) launch {
                    vertical.animateTo(0f, spec)
                }
            }
            latestFinished()
        }
    }

    BackHandler(enabled = handleSystemBack, onBack = ::close)
    LaunchedEffect(openingMode, openingReady, viewport, closing) {
        if (closing || !openingReady || viewport == IntSize.Zero || openingMode == AnchoredDetailOpeningMode.HoldSourceFrame) {
            return@LaunchedEffect
        }
        if (showDestination || !hasOpeningMotion) {
            // A late native rejection restarts at the retained source bounds. There is no
            // progress to commit until the native backend confirms completion.
            if (!showDestination) latestOpened()
            return@LaunchedEffect
        }
        if (extent.value < 1f) {
            openingMotionRunning = true
            try {
                onLegacyMotionStart()
                floatingSourceTransferred = true
                withFrameNanos { }
                if (captureFloatingBackdrop != null && backgroundSnapshot == null) {
                    // The destination owns the original button at its anchor. The source
                    // window can now supply the actual wallpaper underneath it.
                    floatingBackdrop = captureFloatingBackdrop()
                }
                val spec = if (openingAnchor == null) UnanchoredPageMotion else motion.open
                coroutineScope {
                    if ((backgroundSnapshot != null || floatingBackdrop != null) && profileId != AnchoredLegacyProfileId.Welcome) {
                        launch { backgroundScale.animateTo(1.08f, motion.backgroundOpen) }
                    }
                    launch { extent.animateTo(1f, spec) }
                    if (!floatingAddSource) launch { vertical.animateTo(1f, spec) }
                }
            } finally {
                openingMotionRunning = false
            }
        }
        latestOpened()
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned {
        viewport = it.size
        windowOffset = it.positionInWindow()
    }) {
        if (!settled && clearBackdrop != null) {
            if (profileId == AnchoredLegacyProfileId.Welcome) {
                MorphSnapshotBackground(clearBackdrop, { backgroundScale.value }, nativeRoundClip, Modifier.fillMaxSize())
            } else {
                SeamlessPageBackdrop(
                    clearBackdrop, blurredBackdrop, { backgroundScale.value }, Modifier.fillMaxSize(),
                    sourceWindowOffset = windowOffset.takeIf { floatingBackdrop != null },
                )
            }
        }
        if (viewport != IntSize.Zero) AnchoredPageSurface(
            anchor = activeAnchor,
            viewport = viewport,
            windowOffset = windowOffset,
            targetRadius = targetRadius,
            style = style,
            progress = currentProgress,
            vertical = if (floatingAddSource && floatingAddStart == null) currentProgress else currentVertical,
            floatingAddStart = floatingAddStart,
            settled = settled,
            waitForFloatingAdd = floatingAddSource && !closing && !showDestination &&
                (!floatingSourceTransferred || openingMode == AnchoredDetailOpeningMode.HoldSourceFrame ||
                    !openingReady || !hasOpeningMotion),
            destinationFirstOpening = destinationFirstOpening && !closing,
            nativeRoundClip = nativeRoundClip,
            sourceContent = sourceContent,
            content = { content(::close) },
        )
        if (!settled) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable
private fun AnchoredPageSurface(
    anchor: TransitionAnchorFrame?,
    viewport: IntSize,
    windowOffset: Offset,
    targetRadius: Float,
    style: PageMorphStyle,
    progress: () -> Float,
    vertical: () -> Float,
    floatingAddStart: HomeAnchoredMorphGeometry?,
    settled: Boolean,
    waitForFloatingAdd: Boolean,
    destinationFirstOpening: Boolean,
    nativeRoundClip: Boolean,
    sourceContent: @Composable BoxScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val full = Rect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat())
    val source = anchor?.boundsInWindow?.translate(-windowOffset) ?: unanchoredPageStart(full)
    val sourceRadius = anchor?.cornerRadiusPx ?: targetRadius
    val currentProgress by rememberUpdatedState(progress)
    val currentVertical by rememberUpdatedState(vertical)
    val geometry by remember(source, full, sourceRadius, targetRadius, style, floatingAddStart) {
        derivedStateOf {
            val verticalProgress = when {
                style == PageMorphStyle.Welcome -> currentVertical()
                else -> seamlessPageTravel(source, floatingAddStart?.rect ?: full, currentVertical())
            }
            if (floatingAddStart != null) {
                floatingAddReturnGeometry(source, sourceRadius, floatingAddStart, currentProgress(), verticalProgress)
            } else {
                sharedViewGeometry(source, full, sourceRadius, targetRadius, currentProgress(), verticalProgress)
            }
        }
    }
    val currentRadius = rememberUpdatedState { geometry.cornerRadiusPx }
    val shape = remember(density.density, nativeRoundClip) {
        if (nativeRoundClip) object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                RoundedCornerShape(with(density) { currentRadius.value().toDp() }).createOutline(size, layoutDirection, density)
        } else DeferredGlassRoundedRectangle({ currentRadius.value() }, density.density)
    }
    val background = MaterialTheme.colorScheme.background
    val defaultAnchorColor = if (style == PageMorphStyle.FloatingAdd) MaterialTheme.colorScheme.primary else background
    val roundSource = style == PageMorphStyle.Button || style == PageMorphStyle.FloatingAdd
    val anchorColor = remember(anchor, defaultAnchorColor, roundSource, style) {
        val fallback = anchor?.surfaceColor?.takeIf { Color(it).alpha >= 0.99f } ?: defaultAnchorColor.toArgb()
        val bitmap = anchor?.bitmap
        Color(if (bitmap != null && style != PageMorphStyle.Welcome) {
            transitionBottomSurfaceColor(bitmap, fallback, roundSource)
        } else fallback)
    }
    val currentSettled = rememberUpdatedState(settled)
    val freezeCoordinates = remember { { !currentSettled.value } }
    val showSource by remember(anchor, settled, destinationFirstOpening) {
        derivedStateOf { anchor != null && !settled && !destinationFirstOpening && geometry.sourceAlpha > 0f }
    }
    val sourceBitmap = anchor?.bitmap?.takeIf { !it.isRecycled && source.width > 0f && source.height > 0f }
    val circularArtwork = remember(sourceBitmap, source, roundSource, anchorColor) {
        if (roundSource && sourceBitmap != null) RoundTransitionArtwork(sourceBitmap, anchorColor.toArgb(), source.size)
        else null
    }
    val sourcePixels = remember(sourceBitmap, source, sourceRadius, density.density, roundSource) {
        if (!roundSource && sourceBitmap != null) SeamlessSourcePixels(sourceBitmap, source, sourceRadius, density.density)
        else null
    }
    if (style == PageMorphStyle.FloatingAdd || style == PageMorphStyle.Welcome) {
        FixedLayoutPageSurface(
            sourcePixels, circularArtwork, source, full, background, anchorColor,
            style = style,
            geometry = { geometry },
            settled = settled,
            drawAddIcon = anchor != null && style == PageMorphStyle.FloatingAdd,
            waitForSource = waitForFloatingAdd && !settled,
            freezeCoordinates = freezeCoordinates,
            content = content,
        )
        return
    }
    Box(
        Modifier
            .absoluteOffset { IntOffset(geometry.rect.left.roundToInt(), geometry.rect.top.roundToInt()) }
            .graphicsLayer {
                clip = !settled
                this.shape = shape
                alpha = if (!settled && anchor == null) currentProgress() else 1f
                compositingStrategy = if (settled) CompositingStrategy.Auto else CompositingStrategy.Offscreen
            }
            .drawWithContent {
                val fill = if (settled) background else lerp(anchorColor, background, seamlessSurfaceMix(geometry.expansionProgress))
                drawRect(fill)
                if (showSource) {
                    drawIntoCanvas {
                        sourcePixels?.draw(it.nativeCanvas, Rect(Offset.Zero, size))
                        circularArtwork?.draw(it.nativeCanvas, center, 1f - geometry.contentAlpha)
                    }
                }
                drawContent()
            }
            .layout { measurable, _ ->
                val rect = geometry.rect
                val width = rect.width.roundToInt().coerceAtLeast(1)
                val height = rect.height.roundToInt().coerceAtLeast(1)
                val page = measurable.measure(Constraints.fixed(viewport.width, viewport.height))
                layout(width, height) { page.place((width - viewport.width) / 2, (height - viewport.height) / 2) }
            }
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val rect = geometry.rect
            val scale = maxOf(rect.width / full.width, rect.height / full.height).coerceAtLeast(0.001f)
            transformOrigin = TransformOrigin(0.5f, 0f)
            scaleX = scale
            scaleY = scale
            translationY = (full.height - rect.height) / 2f
            alpha = if (settled || anchor == null || destinationFirstOpening) 1f else geometry.contentAlpha
        }.then(if (settled) Modifier else Modifier.clearAndSetSemantics {})) {
            CompositionLocalProvider(LocalGlassCoordinatesFrozen provides freezeCoordinates, content = content)
        }
        if (showSource && sourceBitmap == null) {
            val sourceShape = remember(sourceRadius, density.density) {
                DeferredGlassRoundedRectangle({ sourceRadius }, density.density)
            }
            Box(
                Modifier.absoluteOffset {
                    val rect = geometry.rect
                    IntOffset(
                        anchoredStableContentOffsetPx(rect.center.x - source.width / 2f, rect.left, full.width, rect.width).roundToInt(),
                        anchoredStableContentOffsetPx(rect.center.y - source.height / 2f, rect.top, full.height, rect.height).roundToInt(),
                    )
                }
                    .requiredSize(with(density) { source.width.toDp() }, with(density) { source.height.toDp() })
                    .graphicsLayer {
                        alpha = geometry.sourceAlpha
                        scaleX = geometry.sourceScale
                        scaleY = geometry.sourceScale
                    }
                    .clip(sourceShape)
                    .clearAndSetSemantics {},
            ) { sourceContent() }
        }
    }
}

/** Animate the moving mask while the page keeps its final constraints. */
@Composable
private fun FixedLayoutPageSurface(
    sourcePixels: SeamlessSourcePixels?,
    circularArtwork: RoundTransitionArtwork?,
    source: Rect,
    viewport: Rect,
    background: Color,
    anchorColor: Color,
    style: PageMorphStyle,
    geometry: () -> HomeAnchoredMorphGeometry,
    settled: Boolean,
    drawAddIcon: Boolean,
    waitForSource: Boolean,
    freezeCoordinates: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val clip = remember { Path() }
    val welcome = style == PageMorphStyle.Welcome
    val floatingAdd = style == PageMorphStyle.FloatingAdd
    fun pageAlpha(frame: HomeAnchoredMorphGeometry): Float =
        if (floatingAdd) floatingAddPageAlpha(frame.expansionProgress) else frame.contentAlpha
    fun artworkAlpha(frame: HomeAnchoredMorphGeometry): Float =
        if (circularArtwork == null) 0f else floatingAddArtworkAlpha(frame.expansionProgress)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (waitForSource) return@Canvas
            val frame = geometry()
            val surfaceMix = if (floatingAdd) pageAlpha(frame) else seamlessSurfaceMix(frame.expansionProgress)
            val color = if (settled) background else lerp(anchorColor, background, surfaceMix)
            if (settled) {
                drawRect(color)
            } else {
                val radius = minOf(frame.cornerRadiusPx, frame.rect.width / 2f, frame.rect.height / 2f)
                drawRoundRect(color, frame.rect.topLeft, frame.rect.size, CornerRadius(radius))
            }
            if (!settled && frame.sourceAlpha > 0f) {
                drawIntoCanvas {
                    if (sourcePixels != null) {
                        val radius = minOf(frame.cornerRadiusPx, frame.rect.width / 2f, frame.rect.height / 2f)
                        clip.rewind()
                        clip.addRoundRect(RoundRect(frame.rect, CornerRadius(radius)))
                        clipPath(clip) { sourcePixels.draw(it.nativeCanvas, frame.rect) }
                    }
                    circularArtwork?.draw(it.nativeCanvas, frame.rect.center, artworkAlpha(frame))
                }
            }
        }
        Box(Modifier.fillMaxSize().then(if (settled) Modifier else Modifier.drawWithContent {
            val frame = geometry()
            if (waitForSource || pageAlpha(frame) <= 0f) return@drawWithContent
            val radius = minOf(frame.cornerRadiusPx, frame.rect.width / 2f, frame.rect.height / 2f)
            clip.rewind()
            clip.addRoundRect(RoundRect(frame.rect, CornerRadius(radius)))
            clipPath(clip) { this@drawWithContent.drawContent() }
        }).graphicsLayer {
            if (settled) {
                alpha = 1f
                scaleX = 1f
                scaleY = 1f
                translationX = 0f
                translationY = 0f
            } else {
                val frame = geometry()
                val rect = frame.rect
                val scale = maxOf(rect.width / viewport.width, rect.height / viewport.height)
                transformOrigin = if (welcome) TransformOrigin(0.5f, 0f) else TransformOrigin.Center
                alpha = pageAlpha(frame)
                scaleX = scale
                scaleY = scale
                translationX = rect.center.x - viewport.center.x
                translationY = if (welcome) rect.top else rect.center.y - viewport.center.y
            }
        }.then(if (settled) Modifier else Modifier.clearAndSetSemantics {})) {
            CompositionLocalProvider(LocalGlassCoordinatesFrozen provides freezeCoordinates, content = content)
        }
        if (!settled && !waitForSource && drawAddIcon) {
            val density = LocalDensity.current
            Box(
                Modifier.align(AbsoluteAlignment.TopLeft)
                    .requiredSize(with(density) { source.width.toDp() }, with(density) { source.height.toDp() })
                    .graphicsLayer {
                        val frame = geometry()
                        translationX = frame.rect.center.x - source.width / 2f
                        translationY = frame.rect.center.y - source.height / 2f
                        alpha = (1f - pageAlpha(frame)) * (1f - artworkAlpha(frame))
                    }.clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_add_course), null, Modifier.requiredSize(24.dp), tint = Color.White)
            }
        }
    }
}
