package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.roundToIntSize
import kotlinx.coroutines.CancellationException
import com.xiaomanjun.sleepdownschedule.feature.home.HomeFrozenBlurSampleScale
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.campusBlurSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.BackdropDemand
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeOverlayDepth
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneRecorder
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlMotion
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusPullState
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.buildCampusPanelBlurEffect
import com.xiaomanjun.sleepdownschedule.feature.home.HomeBackgroundBlurLayer
import com.xiaomanjun.sleepdownschedule.feature.home.HomeBackgroundZoomLayer
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer

/** The schedule manager sits inside zoom but outside recording and blur. */
@Composable
internal fun HomeSceneLayers(
    depth: HomeOverlayDepth,
    courseShortcuts: CourseShortcutController,
    courseOverlapPreview: ScheduleOverlapController,
    pickerState: SchedulePickerState,
    recorder: HomeSceneRecorder,
    motion: HomePageMotion,
    frozen: Boolean,
    key: String,
    scheduleId: Int,
    prompts: HomeLaunchPrompts,
    campusPull: CampusPullState? = null,
    campusPanelBackdrop: LayerBackdrop? = null,
    hasLiveChrome: Boolean = false,
    campusSceneKey: String = key,
    sidebar: @Composable BoxScope.() -> Unit = {},
    manager: @Composable BoxScope.() -> Unit,
    page: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (campusPanelBackdrop != null) {
                    Modifier.glassBackdropProducer(
                        backdrop = campusPanelBackdrop,
                        // The scrolling board's header and the gallery also sample the
                        // filtered home. Without this parent the gaps stay transparent.
                        enabled = campusPull?.selectedService != null || BackdropDemand.required(campusPanelBackdrop),
                    )
                } else Modifier
            )
    ) {
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val campusPanelMaterial = Build.VERSION.SDK_INT >= 31 && !AppMaterialPreferences.effectiveSuperPerformance &&
        (!usesGlow || LocalCouiMaterialEnabled.current)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(
                if (campusPull?.visible == true && campusPanelMaterial) campusPanelFilter(
                    pull = campusPull,
                    retainedScene = recorder.layer,
                    retainedSceneReady = { pickerState.phase is CustomizeUiState.Home && recorder.matches(key) },
                    includeLiveChrome = hasLiveChrome,
                    liveChromeSceneReady = { pickerState.phase is CustomizeUiState.Home },
                    sceneKey = campusSceneKey,
                ) else Modifier
            )
    ) {
        val usingFastCampusPanel = campusPull?.visible == true &&
            pickerState.phase is CustomizeUiState.Home && campusPanelMaterial
        // Reflect the edges around the same fixed centre as the scaled home and its card samples.
        // Skipped when campusPanelFilter owns the pre-recorded mirrored downsampled surface.
        if (!usingFastCampusPanel) Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val campusProgress = campusPull?.clampedExpand ?: 0f
                    if (campusProgress <= 0.001f) return@drawBehind
                    if (pickerState.phase !is CustomizeUiState.Home) return@drawBehind
                    val layer = recorder.layer
                    if (layer.size.width <= 0 || layer.size.height <= 0) return@drawBehind
                    val w = size.width
                    val h = size.height
                    val s = lerp(1f, CampusControlMotion.BackgroundRestScale, campusProgress)
                    withTransform({
                        translate(w * 0.5f, h * 0.5f)
                        scale(s, s, Offset.Zero)
                        translate(-w * 0.5f, -h * 0.5f)
                    }) {
                        for (iy in -1..1) {
                            for (ix in -1..1) {
                                if (ix == 0 && iy == 0) continue
                                withTransform({
                                    translate(ix * w, iy * h)
                                    if (ix != 0 || iy != 0) {
                                        scale(
                                            scaleX = if (ix != 0) -1f else 1f,
                                            scaleY = if (iy != 0) -1f else 1f,
                                            pivot = Offset(w * 0.5f, h * 0.5f),
                                        )
                                    }
                                }) {
                                    drawLayer(layer)
                                }
                            }
                        }
                    }
                }
        )
        // The live home surface owns shared depth for source-anchored overlays. Consumers render
        // outside this layer and compensate through rememberScreenScaledBackdrop, keeping the
        // liquid sampling coordinates aligned without blurring the foreground panel itself.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (usingFastCampusPanel) {
                        scaleX = 1f
                        scaleY = 1f
                    } else {
                        val campusProgress = campusPull?.clampedExpand ?: 0f
                        val campusScale = lerp(1f, CampusControlMotion.BackgroundRestScale, campusProgress)
                        scaleX = campusScale
                        scaleY = campusScale
                    }
                }
        ) {
            HomeBackgroundZoomLayer(
                zoom = depth.zoom,
                dimProgress = { maxOf(depth.blur(), courseShortcuts.dimProgress, courseOverlapPreview.backgroundBlurProgress) },
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                HomeBackgroundBlurLayer(
                    blurProgress = { maxOf(depth.blur(), courseShortcuts.backgroundProgress, courseOverlapPreview.backgroundBlurProgress) },
                    useFrozenHomeScene = { frozen && !motion.sidebar.moving },
                    retainedScene = recorder.layer,
                    replayUnblurredScene = campusPull?.visible == true,
                    // The settled manager covers the entire page. The recorder can still prepare
                    // a different schedule for a preview, without drawing Home behind the manager.
                    sceneVisible = { pickerState.phase !is CustomizeUiState.Picker },
                    prepareScene = { freeze ->
                        recorder.prepare(this, freeze, prompts.ready, motion, scheduleId, key)
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(Modifier.fillMaxSize(), content = page)
                }
                manager()
            }
            sidebar()
        }
    }
    }
}

// Pre-bake a 2-level 1/3-res mirrored blur pyramid (30% and full strength) ONCE per size/source.
// Every drag/spring frame performs only smooth continuous GPU alpha + scale updates with zero
// per-frame RenderEffect rebuilds, zero discrete blur stepping, and 100% opaque flat FBO output
// so nested secondary-page gradient blurs never clip or darken screen edges.
@androidx.annotation.RequiresApi(31)
@Composable
private fun campusPanelFilter(
    pull: CampusPullState,
    retainedScene: GraphicsLayer,
    retainedSceneReady: () -> Boolean,
    includeLiveChrome: Boolean,
    liveChromeSceneReady: () -> Boolean,
    sceneKey: String,
): Modifier {
    // Keep the card texture independent of the wallpaper blur.
    val glow = LocalVisualEffects.current.usesGlowMaterials
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val radius = with(density) { CampusControlMotion.backgroundBlur(glow).toPx() }
    val sourceSnapshot = rememberGraphicsLayer()
    val clear = rememberGraphicsLayer()
    val rawPadded = rememberGraphicsLayer()
    val midStage = rememberGraphicsLayer()
    val fullStage = rememberGraphicsLayer()
    val midBaked = rememberGraphicsLayer()
    val fullBaked = rememberGraphicsLayer()
    val recordedSize = remember { AtomicReference(IntSize.Zero) }
    val recordedSource = remember { AtomicReference<GraphicsLayer?>(null) }
    val recordedKey = remember { AtomicReference<String?>(null) }
    val recordedMirrored = remember(radius) { AtomicBoolean(false) }
    val recordedPaddedSize = remember { AtomicReference(IntSize.Zero) }
    val flattenGeneration = remember { AtomicInteger(0) }
    var pendingFlatten by remember { mutableStateOf<Pair<Int, IntSize>?>(null) }
    var recordTrigger by remember { mutableIntStateOf(0) }
    val restingBlurred by remember(pull) { derivedStateOf { pull.blurFraction >= 0.999f } }
    val midEffect = remember(radius) {
        buildCampusPanelBlurEffect(radius * 0.30f * HomeFrozenBlurSampleScale, 0.35f)?.asComposeRenderEffect()
    }
    val fullEffect = remember(radius) {
        buildCampusPanelBlurEffect(radius * HomeFrozenBlurSampleScale, 1f)?.asComposeRenderEffect()
    }
    val blurPad = remember(radius) {
        ceil(radius * HomeFrozenBlurSampleScale * 1.5f).toInt().coerceAtLeast(12)
    }
    DisposableEffect(midStage, fullStage, rawPadded, midBaked, fullBaked) {
        onDispose {
            midStage.renderEffect = null
            fullStage.renderEffect = null
            midStage.compositingStrategy = CompositingStrategy.Auto
            fullStage.compositingStrategy = CompositingStrategy.Auto
            midBaked.renderEffect = null
            fullBaked.renderEffect = null
            midBaked.compositingStrategy = CompositingStrategy.Auto
            fullBaked.compositingStrategy = CompositingStrategy.Auto
        }
    }
    LaunchedEffect(pendingFlatten) {
        val (generation, paddedSize) = pendingFlatten ?: return@LaunchedEffect
        // Wait one frame so midStage/fullStage are rasterized, then flatten both into leaf
        // ImageBitmaps so HWUI prepareTree stops traversing 9x sourceLayer on every frame.
        withFrameNanos { }
        if (flattenGeneration.get() != generation) return@LaunchedEffect
        val midSnapshot = try {
            midStage.toImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        val fullSnapshot = try {
            fullStage.toImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (flattenGeneration.get() != generation) return@LaunchedEffect
        if (midSnapshot == null || fullSnapshot == null ||
            midSnapshot.width <= 0 || midSnapshot.height <= 0 ||
            fullSnapshot.width <= 0 || fullSnapshot.height <= 0 ||
            midBaked.isReleased || fullBaked.isReleased
        ) return@LaunchedEffect
        midBaked.renderEffect = null
        midBaked.compositingStrategy = CompositingStrategy.Auto
        midBaked.record(density, layoutDirection, paddedSize) { drawImage(midSnapshot) }
        fullBaked.renderEffect = null
        fullBaked.compositingStrategy = CompositingStrategy.Auto
        fullBaked.record(density, layoutDirection, paddedSize) { drawImage(fullSnapshot) }
        midStage.renderEffect = null
        fullStage.renderEffect = null
        midStage.compositingStrategy = CompositingStrategy.Auto
        fullStage.compositingStrategy = CompositingStrategy.Auto
        midStage.record(density, layoutDirection, IntSize(1, 1)) {}
        fullStage.record(density, layoutDirection, IntSize(1, 1)) {}
        rawPadded.record(density, layoutDirection, IntSize(1, 1)) {}
    }

    return Modifier.graphicsLayer {
        val full = size.roundToIntSize()
        if (full.width <= 0 || full.height <= 0) return@graphicsLayer
        val p = pull.blurFraction.coerceIn(0f, 1f)
        val expand = pull.clampedExpand.coerceIn(0f, 1f)
        val t1Raw = (p / 0.35f).coerceIn(0f, 1f)
        val t1 = t1Raw * t1Raw * (3f - 2f * t1Raw)
        val t2Raw = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val t2 = t2Raw * t2Raw * (3f - 2f * t2Raw)
        val reduced = full.campusBlurSize()
        val sx = reduced.width.toFloat() / full.width
        val sy = reduced.height.toFloat() / full.height
        val needsBake = if (includeLiveChrome) {
            liveChromeSceneReady() &&
                (!recordedMirrored.get() || recordedSize.get() != full || recordedKey.get() != sceneKey)
        } else {
            val wantRetained = retainedSceneReady() &&
                retainedScene.size.width > 0 && retainedScene.size.height > 0
            wantRetained && (!recordedMirrored.get() || recordedSize.get() != full || recordedSource.get() !== retainedScene)
        }
        if (needsBake) {
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { recordTrigger++ }
        }
        // Always derive transforms from the ACTUAL geometry currently baked inside midBaked/fullBaked
        // so graphicsLayer and drawWithContent can never desync across frame boundaries.
        val hasMirrored = recordedMirrored.get() && recordedPaddedSize.get().let { it.width > 0 && it.height > 0 }
        fullBaked.alpha = if (t2 > 0f) 1f else 0f
        midBaked.alpha = if (t1 > 0f || expand > 0f) 1f - t2 else 0f
        clear.alpha = 1f - t1
        if (hasMirrored) {
            val padded = recordedPaddedSize.get()
            val totalScale = lerp(1f, CampusControlMotion.BackgroundRestScale, expand)
            clear.pivotOffset = Offset(full.width * 0.5f, full.height * 0.5f)
            clear.scaleX = totalScale
            clear.scaleY = totalScale
            clear.translationX = 0f
            clear.translationY = 0f
            val pivot = Offset(padded.width * 0.5f, padded.height * 0.5f)
            val tx = (full.width - padded.width) * 0.5f
            val ty = (full.height - padded.height) * 0.5f
            val scaleX = totalScale / sx
            val scaleY = totalScale / sy
            midBaked.pivotOffset = pivot
            midBaked.scaleX = scaleX
            midBaked.scaleY = scaleY
            midBaked.translationX = tx
            midBaked.translationY = ty
            fullBaked.pivotOffset = pivot
            fullBaked.scaleX = scaleX
            fullBaked.scaleY = scaleY
            fullBaked.translationX = tx
            fullBaked.translationY = ty
        } else {
            clear.pivotOffset = Offset.Zero
            clear.scaleX = 1f
            clear.scaleY = 1f
            clear.translationX = 0f
            clear.translationY = 0f
            midBaked.pivotOffset = Offset.Zero
            midBaked.scaleX = 1f / sx
            midBaked.scaleY = 1f / sy
            midBaked.translationX = 0f
            midBaked.translationY = 0f
            fullBaked.pivotOffset = Offset.Zero
            fullBaked.scaleX = 1f / sx
            fullBaked.scaleY = 1f / sy
            fullBaked.translationX = 0f
            fullBaked.translationY = 0f
        }
    }.drawWithContent {
        // Subscribe to one-shot upgrade trigger when retainedScene or live chrome needs baking.
        @Suppress("UNUSED_VARIABLE")
        val trigger = recordTrigger
        val full = size.roundToIntSize()
        if (full.width <= 0 || full.height <= 0) return@drawWithContent
        val canMirror = if (includeLiveChrome) {
            liveChromeSceneReady()
        } else {
            var useRetained = retainedSceneReady() &&
                retainedScene.size.width > 0 && retainedScene.size.height > 0
            if (!useRetained) {
                // Drawing live content once also lets HomeBackgroundBlurLayer populate retainedScene.
                clear.record(size = full) { this@drawWithContent.drawContent() }
                useRetained = retainedSceneReady() &&
                    retainedScene.size.width > 0 && retainedScene.size.height > 0
            }
            useRetained
        }
        if (!canMirror) {
            flattenGeneration.incrementAndGet()
            if (pendingFlatten != null) {
                androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { pendingFlatten = null }
            }
            if (includeLiveChrome) {
                clear.record(size = full) { this@drawWithContent.drawContent() }
            }
            recordedSize.set(IntSize.Zero)
            recordedKey.set(null)
            recordedMirrored.set(false)
            recordedPaddedSize.set(IntSize.Zero)
            val target = full.campusBlurSize()
            val sx = target.width.toFloat() / full.width
            val sy = target.height.toFloat() / full.height
            rawPadded.record(size = target) {
                withTransform({ scale(sx, sy, Offset.Zero) }) { drawLayer(clear) }
            }
            midStage.renderEffect = midEffect
            midStage.compositingStrategy = CompositingStrategy.Offscreen
            midStage.record(size = target) { drawLayer(rawPadded) }
            fullStage.renderEffect = fullEffect
            fullStage.compositingStrategy = CompositingStrategy.Offscreen
            fullStage.record(size = target) { drawLayer(rawPadded) }
            midBaked.renderEffect = null
            midBaked.compositingStrategy = CompositingStrategy.Offscreen
            midBaked.record(size = target) { drawLayer(midStage) }
            fullBaked.renderEffect = null
            fullBaked.compositingStrategy = CompositingStrategy.Offscreen
            fullBaked.record(size = target) { drawLayer(fullStage) }
            drawLayer(fullBaked)
            drawLayer(midBaked)
            drawLayer(clear)
            return@drawWithContent
        }
        val needsRebuild = if (includeLiveChrome) {
            !recordedMirrored.get() || recordedSize.get() != full || recordedKey.get() != sceneKey
        } else {
            !recordedMirrored.get() || recordedSize.get() != full || recordedSource.get() !== retainedScene
        }
        if (needsRebuild) {
            // On large screens, capture the live Home + Sidebar/TopTabBar composite once at 1.0x
            // into a dedicated unmutated GraphicsLayer so Campus Life blurs and covers all chrome.
            val sourceLayer = if (includeLiveChrome) {
                sourceSnapshot.record(size = full) { this@drawWithContent.drawContent() }
                sourceSnapshot
            } else {
                retainedScene
            }
            val reduced = full.campusBlurSize()
            val sx = reduced.width.toFloat() / full.width
            val sy = reduced.height.toFloat() / full.height
            // Generous mirrored padding covers both the 3% border exposed at 0.94x zoom and the
            // full 1/3-res blur kernel radius so zero transparent edge pixels ever enter the filter.
            val padX = ceil(reduced.width * 0.04f).toInt().coerceAtLeast(2) + blurPad
            val padY = ceil(reduced.height * 0.04f).toInt().coerceAtLeast(2) + blurPad
            val paddedSize = IntSize(reduced.width + padX * 2, reduced.height + padY * 2)
            val w = full.width.toFloat()
            val h = full.height.toFloat()
            clear.record(size = full) { drawLayer(sourceLayer) }
            rawPadded.record(size = paddedSize) {
                withTransform({
                    translate(padX.toFloat(), padY.toFloat())
                    scale(sx, sy, Offset.Zero)
                }) {
                    drawLayer(sourceLayer)
                    for (iy in -1..1) {
                        for (ix in -1..1) {
                            if (ix == 0 && iy == 0) continue
                            withTransform({
                                translate(ix * w, iy * h)
                                scale(
                                    scaleX = if (ix != 0) -1f else 1f,
                                    scaleY = if (iy != 0) -1f else 1f,
                                    pivot = Offset(w * 0.5f, h * 0.5f),
                                )
                            }) {
                                drawLayer(sourceLayer)
                            }
                        }
                    }
                }
            }
            midStage.renderEffect = midEffect
            midStage.compositingStrategy = CompositingStrategy.Offscreen
            midStage.record(size = paddedSize) { drawLayer(rawPadded) }
            fullStage.renderEffect = fullEffect
            fullStage.compositingStrategy = CompositingStrategy.Offscreen
            fullStage.record(size = paddedSize) { drawLayer(rawPadded) }
            // Flatten each blurred stage once into an effect-free Offscreen texture so nested
            // secondary-page gradient blurs sample an opaque bitmap instead of re-clipping a RenderEffect.
            midBaked.renderEffect = null
            midBaked.compositingStrategy = CompositingStrategy.Offscreen
            midBaked.record(size = paddedSize) { drawLayer(midStage) }
            fullBaked.renderEffect = null
            fullBaked.compositingStrategy = CompositingStrategy.Offscreen
            fullBaked.record(size = paddedSize) { drawLayer(fullStage) }
            recordedPaddedSize.set(paddedSize)
            recordedMirrored.set(true)
            recordedSize.set(full)
            recordedSource.set(sourceLayer)
            recordedKey.set(sceneKey)
            val nextGen = flattenGeneration.incrementAndGet()
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                pendingFlatten = nextGen to paddedSize
            }
            // Apply initial mirrored transform immediately in case graphicsLayer ran before baking.
            val totalScale = lerp(1f, CampusControlMotion.BackgroundRestScale, pull.clampedExpand.coerceIn(0f, 1f))
            val pivot = Offset(paddedSize.width * 0.5f, paddedSize.height * 0.5f)
            val tx = (full.width - paddedSize.width) * 0.5f
            val ty = (full.height - paddedSize.height) * 0.5f
            val scaleX = totalScale / sx
            val scaleY = totalScale / sy
            clear.pivotOffset = Offset(full.width * 0.5f, full.height * 0.5f)
            clear.scaleX = totalScale
            clear.scaleY = totalScale
            clear.translationX = 0f
            clear.translationY = 0f
            midBaked.pivotOffset = pivot
            midBaked.scaleX = scaleX
            midBaked.scaleY = scaleY
            midBaked.translationX = tx
            midBaked.translationY = ty
            fullBaked.pivotOffset = pivot
            fullBaked.scaleX = scaleX
            fullBaked.scaleY = scaleY
            fullBaked.translationX = tx
            fullBaked.translationY = ty
        }
        // At rest (blurFraction >= 1), midBaked and clear have alpha 0; skipping them prevents
        // HWUI from traversing clear -> sourceLayer on steady-state frames (e.g. AI chat cursor blink).
        drawLayer(fullBaked)
        if (!restingBlurred) {
            drawLayer(midBaked)
            drawLayer(clear)
        }
    }
}
