package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlTokens
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.buildCampusCardBlurAndMaterialEffect
import com.xiaomanjun.sleepdownschedule.feature.home.HomeFrozenBlurSampleScale
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlMotion
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusPullState
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorMotion
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSession
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberScreenScaledBackdrop
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp

internal class HomeOverlayBackdrops(
    val editor: Backdrop?,
    val editorSource: Backdrop?,
    val overlap: Backdrop,
    val overlapCard: Backdrop,
    val anchored: Backdrop?,
    val dialog: Backdrop,
    val dayAgent: Backdrop?,
    val campus: Backdrop? = null,
    val campusCards: Backdrop? = null
)

@Composable
internal fun rememberHomeOverlayBackdrops(
    scene: HomeSceneSources,
    homeWindow: HomeWindowGeometry,
    courseEditorSessions: List<CourseEditorSession>,
    courseOverlapPreview: ScheduleOverlapController,
    homeAnchoredMorphState: HomeAnchoredMorphState,
    previewProgress: State<Float>,
    campusPull: CampusPullState? = null
): HomeOverlayBackdrops {
    // The scaled backdrops retain their draw callbacks. Read motion and coordinates on draw.
    val personalizationPreviewProgress by previewProgress
    // Sample the window-origin recorded home scene so the morph shell and the wallpaper
    // behind it stay aligned (see homeAnchoredOverlayBackdrop).
    val courseEditorBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { courseEditorSessions.filter { it.visible }.maxOfOrNull { it.motion.backgroundZoom.value } ?: 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    val courseEditorSourceBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.courseWallpaper,
        scale = { courseEditorSessions.filter { it.visible }.maxOfOrNull { it.motion.backgroundZoom.value } ?: 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    val courseOverlapBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { 1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) * courseOverlapPreview.backgroundZoomProgress },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.centeredDialog
    val courseOverlapCardBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.courseWallpaper,
        scale = { 1f + (CourseEditorMotion.BackgroundZoomOpenScale - 1f) * courseOverlapPreview.backgroundZoomProgress },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.background
    // The week grid is recorded into scene.layer at the window origin (the whole
    // readable root including the top bar). Sampling that same recorded scene keeps the
    // source-anchored overlays aligned in both day and week modes; the live scene.chrome
    // producers live below the top bar, so drawing them at the root origin shifts the
    // sampled wallpaper upward by the top-bar height.
    val homeAnchoredOverlayBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = {
            val zoom = homeAnchoredMorphState.backgroundZoom.value
            1f + (zoom - 1f) * (1f - personalizationPreviewProgress)
        },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    // Android Dialog content owns a separate Compose root/window. Wrap each recorded layer in
    // screen coordinates before combining them, otherwise LayerBackdrop mixes the dialog and
    // activity window origins and samples with a decor/status-bar offset on ColorOS.
    val homeDialogBackdrop = rememberScreenScaledBackdrop(
        backdrop = scene.cachedWeek,
        scale = { 1f },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    ) ?: scene.cachedWeek
    val dayAgentBackdrop = rememberScreenScaledBackdrop(
        // TodayAgentHost is inside scene.layer: sampling that layer here would
        // make its RenderNode graph recursive. The wallpaper producer excludes the agent.
        backdrop = scene.background,
        scale = { lerp(1f, CampusControlMotion.BackgroundRestScale, campusPull?.clampedExpand ?: 0f) },
        rootPositionOnScreen = { homeWindow.onScreen },
        rootSize = { homeWindow.size }
    )
    val campusBackdrop = campusPull?.let { pull ->
        rememberScreenScaledBackdrop(
            backdrop = scene.cachedWeek,
            scale = { lerp(1f, CampusControlMotion.BackgroundRestScale, pull.clampedExpand) },
            rootPositionOnScreen = { homeWindow.onScreen },
            rootSize = { homeWindow.size },
            compensateConsumerTransform = true,
        )
    }
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val campusCards = if (campusPull?.visible == true && campusPull.assistantOrigin == null && Build.VERSION.SDK_INT >= 31 &&
        (!usesGlow || couiMaterialEnabled) &&
        !AppMaterialPreferences.effectiveSuperPerformance && homeWindow.size.width > 0 && homeWindow.size.height > 0
    ) rememberCampusCards(scene, homeWindow, campusPull, bakeGlowMaterial = usesGlow) else null
    return remember(
        courseEditorBackdrop, courseEditorSourceBackdrop, courseOverlapBackdrop, courseOverlapCardBackdrop,
        homeAnchoredOverlayBackdrop, homeDialogBackdrop, dayAgentBackdrop, campusBackdrop, campusCards
    ) {
        HomeOverlayBackdrops(
            courseEditorBackdrop, courseEditorSourceBackdrop, courseOverlapBackdrop, courseOverlapCardBackdrop,
            homeAnchoredOverlayBackdrop, homeDialogBackdrop, dayAgentBackdrop, campusBackdrop, campusCards
        )
    }
}

// Pre-bake a mirrored 1/3-res blurred texture ONCE into an effect-free Offscreen layer so both
// home tiles and secondary-page cards remain 100% opaque across the entire viewport (including
// under top/bottom gradient blurs at 0.94x). In Glow mode, chain the exact COUI Luminosity+Overlay
// material once during bake so every card blits full-saturation colors with zero per-card FBOs.
@Composable
private fun rememberCampusCards(
    scene: HomeSceneSources,
    window: HomeWindowGeometry,
    pull: CampusPullState,
    bakeGlowMaterial: Boolean,
): Backdrop? {
    val source = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "home-campus-cards",
        sceneState = scene.state,
    )
    val rawStage = rememberGraphicsLayer()
    val blurStage = rememberGraphicsLayer()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val size = window.size
    DisposableEffect(source, scene.layer, size, density, direction, bakeGlowMaterial) {
        val layer = source.graphicsLayer
        val reduced = size.campusBlurSize()
        val sx = reduced.width.toFloat() / size.width
        val sy = reduced.height.toFloat() / size.height
        val radius = with(density) { CampusControlTokens.BlurRadiusDp.toPx() } / CampusControlMotion.BackgroundRestScale
        val blurPad = ceil(radius * maxOf(sx, sy) * 1.5f).toInt().coerceAtLeast(12)
        val padX = ceil(reduced.width * 0.04f).toInt().coerceAtLeast(2) + blurPad
        val padY = ceil(reduced.height * 0.04f).toInt().coerceAtLeast(2) + blurPad
        val paddedSize = IntSize(reduced.width + padX * 2, reduced.height + padY * 2)
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        rawStage.record(density, direction, paddedSize) {
            withTransform({
                translate(padX.toFloat(), padY.toFloat())
                scale(sx, sy, Offset.Zero)
            }) {
                drawLayer(scene.layer)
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
                            drawLayer(scene.layer)
                        }
                    }
                }
            }
        }
        blurStage.renderEffect = if (bakeGlowMaterial && Build.VERSION.SDK_INT >= 31) {
            buildCampusCardBlurAndMaterialEffect(radius * sx)?.asComposeRenderEffect()
                ?: BlurEffect(radius * sx, radius * sy, TileMode.Mirror)
        } else {
            BlurEffect(radius * sx, radius * sy, TileMode.Mirror)
        }
        // Grade only the shared card sample during its existing bake. Keep the panel,
        // foreground, and the separate Glow luminosity/overlay mix untouched.
        blurStage.colorFilter = if (bakeGlowMaterial) null else ColorFilter.colorMatrix(
            ColorMatrix().apply { setToSaturation(CampusControlTokens.GlassSampleSaturation) },
        )
        blurStage.compositingStrategy = CompositingStrategy.Offscreen
        blurStage.record(density, direction, paddedSize) { drawLayer(rawStage) }
        // Flatten into an effect-free Offscreen texture so consumers blit directly with 100% alpha.
        layer.renderEffect = null
        layer.compositingStrategy = CompositingStrategy.Offscreen
        layer.record(density, direction, paddedSize) { drawLayer(blurStage) }
        layer.pivotOffset = Offset(paddedSize.width * 0.5f, paddedSize.height * 0.5f)
        layer.scaleX = 1f / sx
        layer.scaleY = 1f / sy
        layer.translationX = (size.width - paddedSize.width) * 0.5f
        layer.translationY = (size.height - paddedSize.height) * 0.5f
        onDispose {
            blurStage.renderEffect = null
            blurStage.colorFilter = null
            blurStage.compositingStrategy = CompositingStrategy.Auto
            layer.renderEffect = null
            layer.compositingStrategy = CompositingStrategy.Auto
            layer.translationX = 0f
            layer.translationY = 0f
            layer.scaleX = 1f
            layer.scaleY = 1f
        }
    }
    LaunchedEffect(source, scene.layer, size, density, direction, bakeGlowMaterial) {
        // Flatten the baked layer once into a leaf ImageBitmap so every card/handle consumer
        // blits a single texture instead of making prepareTree traverse blurStage -> rawStage -> 9x scene.layer.
        withFrameNanos { }
        val layer = source.graphicsLayer
        val reduced = size.campusBlurSize()
        val sx = reduced.width.toFloat() / size.width
        val sy = reduced.height.toFloat() / size.height
        val radius = with(density) { CampusControlTokens.BlurRadiusDp.toPx() } / CampusControlMotion.BackgroundRestScale
        val blurPad = ceil(radius * maxOf(sx, sy) * 1.5f).toInt().coerceAtLeast(12)
        val padX = ceil(reduced.width * 0.04f).toInt().coerceAtLeast(2) + blurPad
        val padY = ceil(reduced.height * 0.04f).toInt().coerceAtLeast(2) + blurPad
        val paddedSize = IntSize(reduced.width + padX * 2, reduced.height + padY * 2)
        val snapshot = try {
            blurStage.toImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        } ?: return@LaunchedEffect
        if (snapshot.width <= 0 || snapshot.height <= 0 || layer.isReleased) return@LaunchedEffect
        layer.renderEffect = null
        layer.compositingStrategy = CompositingStrategy.Auto
        layer.record(density, direction, paddedSize) {
            drawImage(snapshot)
        }
        blurStage.renderEffect = null
        blurStage.colorFilter = null
        blurStage.compositingStrategy = CompositingStrategy.Auto
        blurStage.record(density, direction, IntSize(1, 1)) {}
        rawStage.record(density, direction, IntSize(1, 1)) {}
    }
    return rememberScreenScaledBackdrop(
        backdrop = source,
        scale = { lerp(1f, CampusControlMotion.BackgroundRestScale, pull.clampedExpand) },
        rootPositionOnScreen = { window.onScreen },
        rootSize = { window.size },
        compensateConsumerTransform = true,
    )
}

internal fun IntSize.campusBlurSize() = IntSize(
    (width * HomeFrozenBlurSampleScale).roundToInt().coerceAtLeast(1),
    (height * HomeFrozenBlurSampleScale).roundToInt().coerceAtLeast(1),
)
