package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.shape.CouiShape
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessDestinationAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessPageTravel
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewGeometry
import kotlin.math.roundToInt

private val OutgoingCardFadeEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

// Use the shared opening/closing clock in both directions. The real page is laid out once
// at the viewport size. Only the short-lived source material needs changing constraints.
@Composable
internal fun CampusCardMorphContainer(
    service: CampusServiceId,
    snapshot: CampusCardSnapshot,
    sourceBounds: Rect?,
    grid: CampusGridMetrics,
    pull: CampusPullState,
    records: CampusRecordsSnapshot?,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    appState: AppState?,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)?,
    onDataChanged: () -> Unit,
    onOpenService: (CampusServiceId) -> Unit,
    onReviewStaged: () -> Unit,
    onImportDraft: ((ImportDraft) -> Unit)?,
    onBack: () -> Unit,
) {
    CampusPageMorph(
        sourceBounds = sourceBounds,
        cardSize = snapshot.size,
        progress = { pull.morphFraction },
        settled = pull.detailSettled,
        surface = { frame ->
            CampusMovingCard(
                snapshot = snapshot,
                grid = grid,
                frame = frame,
                backdrop = cardBackdrop ?: backdrop,
                preblurred = cardBackdrop != null,
            )
        },
    ) {
        CampusSecondaryShell(
            service = service,
            records = records,
            backdrop = backdrop,
            cardBackdrop = cardBackdrop,
            panelBackdrop = panelBackdrop,
            appState = appState,
            onDataChanged = onDataChanged,
            onOpenService = onOpenService,
            onReviewStaged = onReviewStaged,
            onImportDraft = onImportDraft,
            aiAssistantPage = aiAssistantPage,
            onBack = onBack,
        )
    }
}

@Composable
internal fun CampusPanelScrim(pull: CampusPullState, backdrop: Backdrop?) {
    // HomeSceneLayers already applies the panel tint on devices with the live material.
    val tinted = Build.VERSION.SDK_INT >= 31 && !AppMaterialPreferences.effectiveSuperPerformance && backdrop != null
    Box(
        Modifier.fillMaxSize()
            .then(
                if (tinted) Modifier else Modifier
                    .graphicsLayer { alpha = pull.clampedExpand }
                    .background(Color(0x6E000000))
                    .background(Color(0x14808080)),
            ),
    )
}

/** Dashboard, building picker and Day view share the same source-to-viewport handoff. */
@Composable
internal fun CampusPageMorph(
    sourceBounds: Rect?,
    cardSize: CampusCardSize,
    sourceCornerRadius: Dp? = null,
    progress: () -> Float,
    settled: Boolean,
    surface: @Composable (() -> HomeAnchoredMorphGeometry) -> Unit,
    content: @Composable () -> Unit,
) {
    val targetRadius = deviceScreenCornerRadiusPx()
    val currentProgress by rememberUpdatedState(progress)
    val frozen = remember(settled) { { !settled } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val start = sourceBounds?.takeUnless { it.isEmpty } ?: Rect(
            full.width * 0.1f, full.height * 0.25f, full.width * 0.9f, full.height * 0.45f,
        )
        val sourceRadius = sourceCornerRadius?.let { with(LocalDensity.current) { it.toPx() } }
            ?: start.height * if (cardSize.tall) CampusGridMetrics.TileCornerRatio else CampusGridMetrics.RowCornerRatio
        val geometry = remember(start, full, sourceRadius, targetRadius) {
            derivedStateOf {
                val t = currentProgress()
                sharedViewGeometry(start, full, sourceRadius, targetRadius, t, seamlessPageTravel(start, full, t))
            }
        }
        val pageAlpha = remember { derivedStateOf { campusPageAlpha(currentProgress()) } }
        val showSurface by remember(sourceCornerRadius) {
            derivedStateOf {
                (sourceCornerRadius != null || currentProgress() > 0.001f) && campusSurfaceAlpha(currentProgress()) > 0.001f
            }
        }
        if (showSurface) surface { geometry.value }

        val clip = remember { Path() }
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (settled) {
                        drawContent()
                        return@drawWithContent
                    }
                    if (pageAlpha.value <= 0f) return@drawWithContent
                    val frame = geometry.value
                    val rect = frame.rect
                    val shape = CouiShape(frame.cornerRadiusPx.toDp(), cardSize.pageCornerWeight(frame.expansionProgress))
                    clip.rewind()
                    clip.addOutline(shape.createOutline(rect.size, layoutDirection, this))
                    // Keep the title at the top of the expanding card. Drawing the transform outside
                    // the page layer leaves its scrolling content and backdrop in window coordinates.
                    val factor = maxOf(rect.width / full.width, rect.height / full.height)
                    withTransform({ translate(rect.left, rect.top) }) {
                        clipPath(clip) {
                            withTransform({
                                translate((rect.width - full.width * factor) / 2f, 0f)
                                scale(factor, factor, Offset.Zero)
                            }) { this@drawWithContent.drawContent() }
                        }
                    }
                }
                .then(if (settled) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            // Keep the settled-size secondary page in one temporary Offscreen texture while the
            // morph container transforms/clips it so live TopAppBar/bottom gradient blurs and card
            // shaders are not re-rasterized every frame. Auto releases the buffer on settle.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (settled) 1f else pageAlpha.value
                        compositingStrategy = if (settled) CompositingStrategy.Auto else CompositingStrategy.Offscreen
                    },
            ) {
                CompositionLocalProvider(
                    LocalGlassCoordinatesFrozen provides frozen,
                    LocalCampusMorphing provides !settled,
                    LocalCampusBakedBackdrop provides null,
                ) {
                    content()
                }
            }
        }
        if (!settled) {
            // While the draw transform differs from layout coordinates, block taps through the mask.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

// Extend the shared handoff over the first half of the flight so a tile's title clears
// before the toolbar takes over. The last frame has no residual card tint to pop away.
internal fun campusPageAlpha(progress: Float): Float = seamlessDestinationAlpha(progress * 0.5f)

// Keep the expanding frosted card surface slightly behind the incoming page fade so the
// shared container never dips in translucency midway through the handoff.
internal fun campusSurfaceAlpha(progress: Float): Float =
    1f - OutgoingCardFadeEasing.transform(((progress - 0.12f) / 0.42f).coerceIn(0f, 1f))

@Composable
private fun CampusMovingCard(
    snapshot: CampusCardSnapshot,
    grid: CampusGridMetrics,
    frame: () -> HomeAnchoredMorphGeometry,
    backdrop: Backdrop?,
    preblurred: Boolean,
) {
    val effects = LocalVisualEffects.current
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val contour = LocalCouiContourGlowEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val height = if (snapshot.size.tall) grid.tileSide else grid.rowHeight
    val width = if (snapshot.size.wide) grid.width else grid.tileSide
    // A moving glass card otherwise resizes its sampler and remeasures its content on every
    // frame. Both modes can update a draw-only contour over the already blurred panel.
    val useContourLayer = effects.couiKitAvailable && couiMaterialEnabled && !superPerformance &&
        preblurred && Build.VERSION.SDK_INT >= 34
    val useFastDrawPath = useContourLayer || superPerformance || backdrop == null ||
        (effects.usesGlowMaterials && !couiMaterialEnabled)
    if (useFastDrawPath) {
        val lightUnderlay = LocalCampusLightUnderlay.current
        val fill = when {
            useContourLayer && snapshot.highlighted -> CampusControlTokens.TranslucentHighlightedFill
            useContourLayer -> CampusControlTokens.translucentCardFill(lightUnderlay)
            snapshot.highlighted -> Color(0xDCE6E8EC)
            else -> Color(0xD4494C54)
        }
        val morphPath = remember { Path() }
        val morphContour = remember(useContourLayer) {
            if (useContourLayer && Build.VERSION.SDK_INT >= 33) CouiContour(style = CouiContourStyle.Panel) else null
        }
        val morphContourPaint = remember(morphContour) {
            morphContour?.let { Paint(Paint.ANTI_ALIAS_FLAG) }
        }
        val bakedBackdrop = if (useContourLayer && !snapshot.highlighted) LocalCampusBakedBackdrop.current else null
        val hostCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
        Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (bakedBackdrop != null) {
                            Modifier.onGloballyPositioned { hostCoordsRef[0] = it }
                        } else Modifier,
                    )
                    .graphicsLayer { alpha = campusSurfaceAlpha(frame().expansionProgress) }
                    .drawBehind {
                        val current = frame()
                        val rect = current.rect
                        if (rect.width <= 1f || rect.height <= 1f) return@drawBehind
                        val shape = CouiShape(current.cornerRadiusPx.toDp(), snapshot.size.pageCornerWeight(current.expansionProgress))
                        morphPath.rewind()
                        morphPath.addOutline(shape.createOutline(rect.size, layoutDirection, this))
                        withTransform({ translate(rect.left, rect.top) }) {
                            clipPath(morphPath) {
                                val hostCoords = hostCoordsRef[0]?.takeIf { it.isAttached }
                                if (bakedBackdrop != null && hostCoords != null) {
                                    withTransform({ translate(-rect.left, -rect.top) }) {
                                        bakedBackdrop.draw(this@drawBehind, hostCoords)
                                    }
                                } else {
                                    drawRect(fill, size = rect.size)
                                }
                                if (useContourLayer && contour && morphContour != null &&
                                    morphContourPaint != null && Build.VERSION.SDK_INT >= 33
                                ) {
                                    drawCampusAuthenticContour(
                                        contour = morphContour,
                                        paint = morphContourPaint,
                                        virtualSize = rect.size,
                                        cornerRadiusPx = current.cornerRadiusPx,
                                        cornerWeight = shape.cornerWeight,
                                        highlighted = snapshot.highlighted,
                                        dark = true,
                                    )
                                }
                            }
                        }
                    },
            )
            Box(
                Modifier
                    .requiredSize(width, height)
                    .graphicsLayer {
                        val current = frame()
                        val rect = current.rect
                        val t = current.expansionProgress
                        val sourceAlpha = 1f - OutgoingCardFadeEasing.transform((t / 0.28f).coerceIn(0f, 1f))
                        alpha = sourceAlpha * campusSurfaceAlpha(t)
                        translationX = rect.left + (rect.width - size.width) * 0.5f
                        translationY = rect.top
                    },
            ) {
                CampusCardContent(snapshot, grid)
            }
        }
        return
    }

    val density = LocalDensity.current
    val current = frame()
    val rect = current.rect
    val t = current.expansionProgress
    val sourceAlpha = 1f - OutgoingCardFadeEasing.transform((t / 0.28f).coerceIn(0f, 1f))
    CampusControlCardSurface(
        cornerWeight = snapshot.size.pageCornerWeight(t),
        backdrop = backdrop,
        preblurred = preblurred,
        highlighted = snapshot.highlighted,
        cornerRadius = with(density) { current.cornerRadiusPx.toDp() },
        controlOutline = true,
        ambientGlowColor = snapshot.ambientGlowColor,
        interactiveSpotlight = false,
        modifier = Modifier
            .absoluteOffset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .graphicsLayer { alpha = campusSurfaceAlpha(t) }
            .clearAndSetSemantics {},
    ) {
        if (sourceAlpha > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .requiredSize(width, height)
                    .graphicsLayer { alpha = sourceAlpha },
            ) {
                CampusCardContent(snapshot, grid)
            }
        }
    }
}
