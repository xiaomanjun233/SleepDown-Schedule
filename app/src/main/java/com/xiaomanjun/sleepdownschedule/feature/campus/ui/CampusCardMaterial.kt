package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.graphics.BlendMode
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.pow
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourPrograms
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.CouiEdge
import com.itos.coui.effect.CouiEdgeStyle
import com.itos.coui.effect.CouiFloatingMaterial
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiControlMaterialEffectOrNull
import com.itos.coui.effect.couiToolbarFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiToolbarStyle
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.UnevenRoundedRectangle
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface

/**
 * Light/dark-agnostic Control Center geometry & material tokens grounded in ColorOS 17 SystemUI
 * (continuous corner weight `3.0f`, `28dp` card radius, `24dp` page radius, COUI `CouiPageDefaults.shape = 24dp/3f`)
 * and rendered directly through COUI-Kit (`couiControlMaterialEffectOrNull`, `CouiEdge`, `rememberCouiSpotlight`)
 * or SleepDown's `sleepDownGlassSurface` + `GlassRimSpec` with zero custom shaders or duplicate borders.
 */
internal object CampusControlTokens {
    // Separate QS highlight tiles use getFullCornerParams(height / 2), weight 1.
    // This selects the smooth capsule distance field, not an Lp exponent.
    const val CapsuleWeight = 1f
    const val GlassSampleSaturation = 0.70f
    const val CardCornerWeight: Float = 3.0f          // Smooth continuous corner weight (COUI-Kit default)
    val CardCornerRadius: Dp = 28.dp                  // Unified 28dp smooth corner for campus Bento cards
    val GroupCornerRadius: Dp = 24.dp                 // Matches CouiPageDefaults.shape (24dp, 3f)
    const val GroupCornerWeight: Float = 3.0f
    const val CardAmbientGlowScale: Float = 0.68f     // Lightweight Bento ambient glow scale
    val BlurRadiusDp: Dp = 18.dp                      // Balanced frosted blur (keeps schedule colors legible)
    val CardShape: Shape = RoundedRectangle(CardCornerRadius, style = RoundedCornerStyle.Continuous)
    val GlowCardShape: Shape = CouiShape(CardCornerRadius, CardCornerWeight)
    val PanelHorizontalMargin: Dp = 18.dp
    val MaxContentWidth: Dp = 560.dp

    // Lighter smoked panel mix routed through COUI-Kit couiControlMaterialEffectOrNull
    // (preserves course schedule hues & lightness instead of crushing white backgrounds dark).
    const val PanelRestBrightness = 0.80f
    val PanelMixLuminosity = Color(0x6E000000)
    val PanelMixOverlay = Color(0x1C808080)

    // Tile & dialog CouiEdge tints calibrated to float crisply over the brighter panel.
    val InactiveLuminosityTint = Color(0x90383838)
    val InactiveOverlayTint = Color(0x1E8A8A8A)
    val DialogLuminosityTint = Color(0x9E2A2A2A)
    val DialogOverlayTint = Color(0x1A808080)
    val ActiveLuminosityTint = Color(0xB8E6E6E6)
    val ActiveOverlayTint = Color(0x40CCCCCC)

    // Calibrated translucent fills drawn directly over already-blurred Glow panel / progressive bars,
    // matched to CouiEdge's luminosity-lifted frosted brightness across dark/wallpaper/light scenes
    // and paired with COUI-Kit's authentic G2 CouiContour light layer (zero per-card/control FBOs).
    val TranslucentCardFill = Color(0x824B4D54)
    val TranslucentCardLightUnderlayFill = Color(0x42D8DCE2)
    val TranslucentHighlightedFill = Color(0xD2EAECEF)
    val TranslucentChromeDarkFill = Color(0x8A505259)
    val TranslucentChromeLightUnderlayFill = Color(0x4CE2E5EC)
    val TranslucentChromeLightFill = Color(0xCCF4F5F8)

    fun translucentCardFill(lightUnderlay: Boolean): Color =
        if (lightUnderlay) TranslucentCardLightUnderlayFill else TranslucentCardFill

    fun translucentChromeFill(lightUnderlay: Boolean): Color =
        if (lightUnderlay) TranslucentChromeLightUnderlayFill else TranslucentChromeDarkFill

    // CouiEdge contour & inner glow parameters (single exact G2 SDF contour).
    const val ContourInactiveAlpha = 0.48f
    const val ContourActiveAlpha = 0.52f
    const val ContourDialogAlpha = 0.34f
    const val ContourInnerGlowInactive = 0.08f
    const val ContourInnerGlowActive = 0.12f
    const val ContourInnerGlowDialog = 0.05f

    // Foreground text colors calibrated for crisp WCAG contrast over smoked glass.
    val TextPrimary = Color(0xF0FFFFFF)
    val TextSecondary = Color(0xADFFFFFF)
    val TextDisabled = Color(0x66FFFFFF)
    val HighlightTextPrimary = Color(0xE6000000)
    val HighlightTextSecondary = Color(0x99000000)
    val Divider = Color(0x2AFFFFFF)

    // Accent glyphs matching clean translucent Control Center icon contrast.
    val AccentSchool = Color(0xFF66ACFF)
    val AccentExams = Color(0xFFFFA066)
    val AccentGrades = Color(0xFF47E5A6)
    val AccentUpdate = Color(0xFFFFD458)
    val AccentCredits = Color(0xFFBEA8FF)
    val AccentAssistant = Color(0xFF7B9CFF)
    val StatusSuccess = Color(0xFF4ADE80)
    val StatusWarning = Color(0xFFFFC857)
    val StatusError = Color(0xFFFF6B6B)
}

private val MeowAmbientGlowStops = floatArrayOf(0f, 0.16f, 0.32f, 0.48f, 0.64f, 0.80f, 0.92f, 1f)

/**
 * Lightweight Bento bottom ambient glow:
 * low-profile bottom elliptical radiance + soft white lower-lip specular lift, with no
 * dark top wash and no extra blurred perimeter stroke or offscreen render pass.
 */
private class CampusAmbientGlowCache(
    val outlinePath: Path,
    val cx: Float,
    val cy: Float,
    val scaleY: Float,
    val ellipseBrush: Brush,
    val ellipseDrawRect: Rect,
    val lipBrush: Brush,
    val dark: Boolean,
)

private fun androidx.compose.ui.draw.CacheDrawScope.createCampusAmbientGlowCache(
    shape: Shape,
    glowColor: Color?,
    dark: Boolean,
    scale: Float,
): CampusAmbientGlowCache? {
    if (glowColor == null || glowColor == Color.Unspecified || scale <= 0.001f) return null
    if (size.width <= 1f || size.height <= 1f) return null
    val outlinePath = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@createCampusAmbientGlowCache))
    }
    val cx = size.width * 0.5f
    val cy = size.height * 1.18f
    val rx = maxOf(1f, size.width * 0.74f)
    val ry = maxOf(1f, size.height * 0.44f)
    val scaleY = ry / rx
    val peakAlpha = (if (dark) 0.22f else 0.14f) * scale
    val bloomStops = Array(MeowAmbientGlowStops.size) { index ->
        val s = MeowAmbientGlowStops[index]
        val alpha = if (s < 1f) {
            (peakAlpha * (1f - s).pow(2f) * (1f + 1.5f * s)).coerceIn(0f, 1f)
        } else 0f
        s to glowColor.copy(alpha = alpha)
    }
    val ellipseBrush = Brush.radialGradient(
        colorStops = bloomStops,
        center = Offset.Zero,
        radius = rx,
    )
    val ellipseDrawRect = Rect(
        left = -cx,
        top = -cy / scaleY,
        right = size.width - cx,
        bottom = (size.height - cy) / scaleY,
    )
    val lipBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.Transparent,
            0.88f to Color.Transparent,
            0.95f to Color.White.copy(alpha = ((if (dark) 0.025f else 0.04f) * scale).coerceIn(0f, 1f)),
            1f to Color.White.copy(alpha = ((if (dark) 0.06f else 0.10f) * scale).coerceIn(0f, 1f)),
        ),
        startY = 0f,
        endY = size.height,
    )
    return CampusAmbientGlowCache(
        outlinePath = outlinePath,
        cx = cx,
        cy = cy,
        scaleY = scaleY,
        ellipseBrush = ellipseBrush,
        ellipseDrawRect = ellipseDrawRect,
        lipBrush = lipBrush,
        dark = dark,
    )
}

private fun DrawScope.drawCampusAmbientGlow(cache: CampusAmbientGlowCache?) {
    if (cache == null) return
    val blendMode = if (cache.dark) {
        androidx.compose.ui.graphics.BlendMode.Plus
    } else {
        androidx.compose.ui.graphics.BlendMode.SrcOver
    }
    clipPath(cache.outlinePath) {
        withTransform({
            translate(left = cache.cx, top = cache.cy)
            scale(scaleX = 1f, scaleY = cache.scaleY, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = cache.ellipseBrush,
                topLeft = cache.ellipseDrawRect.topLeft,
                size = cache.ellipseDrawRect.size,
                blendMode = blendMode,
            )
        }
        drawRect(brush = cache.lipBrush)
    }
}

/**
 * Light/dark-invariant neutral frosted glass materials for controls inside the pull-down
 * Campus Life secondary pages (explicitly `themeTint = Color.Transparent`, never following
 * system dark/light black-or-white slabs or dynamic accent hues).
 */
internal object CampusNeutralControlMaterial {
    private val neutralMix = Color(0x883A3A3C)
    private val neutralBlend = Color(0x22909094)
    val sheet = com.itos.coui.dialog.CouiDialogMaterial(
        mix = neutralMix, blend = neutralBlend, blurRadius = 200,
    )

    @RequiresApi(29)
    fun controlMaterial(
        capsule: Boolean = true,
        blurredUnderlay: Boolean = true,
    ): CouiFloatingMaterial = CouiFloatingMaterial(
        firstColor = neutralMix,
        firstBlendMode = BlendMode.LUMINOSITY,
        secondColor = neutralBlend,
        secondBlendMode = BlendMode.OVERLAY,
        blurRadius = if (blurredUnderlay) 0f else 26f,
        strokeType = if (capsule) 1 else 2,
        edgeAlpha = 0.44f,
        edgeWidthDp = if (capsule) 2.0f else 1.85f,
        innerGlowAlpha = 0.08f,
        themeTint = Color.Transparent,
    )

    @RequiresApi(29)
    fun highlightedMaterial(): CouiFloatingMaterial = CouiFloatingMaterial(
        firstColor = CampusControlTokens.ActiveLuminosityTint,
        firstBlendMode = BlendMode.LUMINOSITY,
        secondColor = CampusControlTokens.ActiveOverlayTint,
        secondBlendMode = BlendMode.OVERLAY,
        blurRadius = 24f,
        strokeType = 1,
        edgeAlpha = 0.48f,
        edgeWidthDp = 2.0f,
        innerGlowAlpha = 0.12f,
        themeTint = Color.Transparent,
    )

    @RequiresApi(29)
    @Composable
    fun toolbarStyle(): CouiToolbarStyle {
        val base = CouiTopAppBarButtonDefaults.style(dark = true, themeTint = Color.Transparent)
        return base.copy(material = { capsule -> controlMaterial(capsule) })
    }
}

/**
 * Reuses COUI-Kit's [couiControlMaterialEffectOrNull] for the live Home panel blur + smoked mix.
 */
@RequiresApi(31)
internal fun buildCampusPanelBlurEffect(blurPx: Float, mixProgress: Float): AndroidRenderEffect? {
    if (blurPx <= 0.001f && mixProgress <= 0.001f) return null
    val p = mixProgress.coerceIn(0f, 1f)
    val material = CouiFloatingMaterial(
        firstColor = CampusControlTokens.PanelMixLuminosity.copy(alpha = CampusControlTokens.PanelMixLuminosity.alpha * p),
        firstBlendMode = BlendMode.LUMINOSITY,
        secondColor = CampusControlTokens.PanelMixOverlay.copy(alpha = CampusControlTokens.PanelMixOverlay.alpha * p),
        secondBlendMode = BlendMode.OVERLAY,
        edgeAlpha = 0f,
        innerGlowAlpha = 0f,
        blurRadius = blurPx.coerceAtLeast(0f),
        sampleBrightness = lerp(1f, CampusControlTokens.PanelRestBrightness, p),
    )
    return couiControlMaterialEffectOrNull(material)
}

/**
 * Pre-bakes the exact COUI-Kit blur + [BlendMode.LUMINOSITY] + [BlendMode.OVERLAY] card material
 * once into the shared 1/3-res campus card texture so Glow cards preserve 100% wallpaper chroma
 * and brightness fidelity with zero per-card RenderEffect or Offscreen FBO overhead.
 */
@RequiresApi(31)
internal fun buildCampusCardBlurAndMaterialEffect(blurPx: Float): AndroidRenderEffect? {
    val material = CouiFloatingMaterial(
        firstColor = CampusControlTokens.InactiveLuminosityTint,
        firstBlendMode = BlendMode.LUMINOSITY,
        secondColor = CampusControlTokens.InactiveOverlayTint,
        secondBlendMode = BlendMode.OVERLAY,
        edgeAlpha = 0f,
        innerGlowAlpha = 0f,
        blurRadius = blurPx.coerceAtLeast(0f),
        sampleBrightness = 1f,
    )
    return couiControlMaterialEffectOrNull(material)
}

/**
 * Position of an independently recycled LazyColumn row inside a grouped Campus frosted card.
 * Slicing the outer G2 outline lets large lists recycle one row at a time while preserving the
 * exact appearance of one continuous card with an unbroken specular rim.
 */
internal enum class CampusRowGroupPosition { Whole, First, Middle, Last }

private fun Shape.forCampusRowPosition(position: CampusRowGroupPosition): Shape = when (position) {
    CampusRowGroupPosition.Whole -> this
    CampusRowGroupPosition.Middle -> RectangleShape
    CampusRowGroupPosition.First, CampusRowGroupPosition.Last ->
        CampusGroupEdgeShape(this, position == CampusRowGroupPosition.First)
}

private data class CampusGroupEdgeShape(val fullShape: Shape, val first: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val outline = fullShape.createOutline(Size(size.width, size.height * 2f), layoutDirection, density)
        val card = Path().apply {
            addOutline(outline)
            if (!first) translate(Offset(0f, -size.height))
        }
        val row = Path().apply { addRect(Rect(Offset.Zero, size)) }
        return Outline.Generic(Path.combine(PathOperation.Intersect, card, row))
    }
}

/**
 * Scene-owned shared [CouiContourPrograms] cache for Glow cards sitting over an already-blurred
 * background panel. Equal-sized cards reuse the exact same AGSL `RuntimeShader` program with
 * zero per-card `GraphicsLayer.record()`, zero `RenderEffect` FBOs, and zero coordinate tracking.
 */
internal class CampusContourCache {
    val inactiveContours by lazy {
        if (Build.VERSION.SDK_INT >= 33) CouiContourPrograms(CouiContourStyle.Panel) else null
    }
    val highlightedContours by lazy {
        if (Build.VERSION.SDK_INT >= 33) CouiContourPrograms(CouiContourStyle.Panel) else null
    }
}

internal val LocalCampusContourCache = staticCompositionLocalOf<CampusContourCache?> { null }

@Composable
internal fun rememberCampusContourCache(): CampusContourCache? {
    val supportsContours = LocalVisualEffects.current.couiKitAvailable
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    return if (Build.VERSION.SDK_INT >= 34 && supportsContours && couiMaterialEnabled && !superPerformance) {
        remember { CampusContourCache() }
    } else null
}

/**
 * Draws a translucent mix fill + COUI-Kit's authentic floating contour light layer
 * (`MaterialCircle` / `MaterialCapsule`) in one clipped hardware pass over an already-blurred
 * TopAppBar or bottom progressive blur bar (zero `CouiFloatingRenderer` / Offscreen FBO).
 */
@Composable
internal fun rememberCampusGlowLightSurfaceModifier(
    shape: Shape,
    surfaceColor: Color,
    contourStyle: CouiContourStyle,
    contourEnabled: Boolean = LocalCouiContourGlowEnabled.current,
    lineAlpha: Float = 0.44f,
    innerGlowAlpha: Float = 0.08f,
    edgeWidthDp: Float = if (contourStyle == CouiContourStyle.MaterialCircle) 1.85f else 2.0f,
    cornerWeight: Float = if (contourStyle == CouiContourStyle.MaterialCircle) 2f else 1f,
    overlayColor: Color = Color.Transparent,
    underlay: Modifier = Modifier,
    circleReferencePx: Float? = null,
    drawLight: (DrawScope.() -> Unit)? = null,
): Modifier {
    val contour = remember(contourStyle, contourEnabled) {
        if (contourEnabled && Build.VERSION.SDK_INT >= 33) CouiContour(style = contourStyle) else null
    }
    val paint = remember(contour) { contour?.let { Paint(Paint.ANTI_ALIAS_FLAG) } }
    return Modifier
        .drawWithCache {
            val clipOutline = Path().apply {
                addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
            }
            onDrawWithContent {
                clipPath(clipOutline) { this@onDrawWithContent.drawContent() }
            }
        }
        .then(underlay)
        .drawWithCache {
            val activePaint = if (contour != null && paint != null && size.width > 1f && size.height > 1f &&
                Build.VERSION.SDK_INT >= 33
            ) {
                val scale = circleReferencePx?.div(size.minDimension) ?: 1f
                val shader = contour.shader(
                    size = size * scale,
                    density = density * scale,
                    radiusPx = size.minDimension * scale * 0.5f,
                    cornerWeight = cornerWeight,
                    surfaceColor = Color.Transparent,
                    innerGlowAlpha = innerGlowAlpha,
                    lineAlpha = lineAlpha,
                    effectAlpha = 1f,
                    lineWidthPx = edgeWidthDp * density * scale,
                )
                shader.setLocalMatrix(if (scale == 1f) null else Matrix().apply { setScale(1f / scale, 1f / scale) })
                paint.shader = shader
                paint
            } else null
            onDrawWithContent {
                drawRect(surfaceColor)
                if (overlayColor.alpha > 0.001f) {
                    drawRect(overlayColor)
                }
                if (activePaint != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, activePaint)
                }
                drawLight?.invoke(this)
                drawContent()
            }
        }
}

/**
 * Circular TopAppBar button over an already-blurred progressive bar using translucent mix +
 * COUI-Kit `MaterialCircle` contour light layer + touch/press springs + spotlight (zero FBOs).
 */
@Composable
internal fun CampusGlowCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dark: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val contour = LocalCouiContourGlowEnabled.current
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = enabled,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
    )
    val lightUnderlay = LocalCampusLightUnderlay.current
    val surfaceColor = if (dark) CampusControlTokens.translucentChromeFill(lightUnderlay)
    else CampusControlTokens.TranslucentChromeLightFill
    val lightModifier = rememberCampusGlowLightSurfaceModifier(
        shape = CircleShape,
        surfaceColor = surfaceColor,
        contourStyle = CouiContourStyle.MaterialCircle,
        contourEnabled = contour,
        lineAlpha = if (dark) 0.44f else 0.56f,
        innerGlowAlpha = if (dark) 0.08f else 0.06f,
        edgeWidthDp = 1.85f,
        cornerWeight = 2f,
        drawLight = drawLight,
    )
    Box(
        modifier = modifier
            .size(40.dp)
            .graphicsLayer {
                translationX = motion.translationX.value
                translationY = motion.translationY.value
                scaleX = motion.scaleX.value + press.scale.value - 1f
                scaleY = motion.scaleY.value + press.scale.value - 1f
            }
            .couiTouchMotion(motion, enabled)
            .couiPressMotion(press, enabled)
            .then(lightInput)
            .then(lightModifier)
            .couiToolbarFeedback(dark, interactionSource, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Shared pre-baked Glow card [CouiBackdrop] provided only on Campus Home (and its expand/collapse
 * Morph shell). Secondary scrolling pages override this to `null` so `LazyColumn` cards never pay
 * per-card backdrop sampling or scroll invalidation overhead.
 */
internal val LocalCampusBakedBackdrop = staticCompositionLocalOf<CouiBackdrop?> { null }
internal val LocalCampusSampleMotion = staticCompositionLocalOf<(DrawScope.() -> Unit)?> { null }

/**
 * True when the Home scene underneath the smoked Campus Control Center panel is light (light theme
 * or bright wallpaper), so inner-page translucent cards match the pre-baked Home card brightness
 * without paying per-card backdrop sampling cost.
 */
internal val LocalCampusLightUnderlay = staticCompositionLocalOf { false }

/**
 * Glow edit-mode handle surface reusing the already-blurred [LocalCampusBakedBackdrop] texture
 * instead of allocating 13 live `RenderEffect` blur FBOs for remove badges and resize arcs.
 */
@Composable
internal fun CampusGlowEditHandleSurface(
    baked: CouiBackdrop,
    modifier: Modifier,
    shape: Shape,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val surfaceModifier = rememberCampusGlowLightSurfaceModifier(
        shape = shape,
        surfaceColor = Color.Transparent,
        overlayColor = Color(0x2EFFFFFF),
        contourStyle = CouiContourStyle.MaterialCircle,
        lineAlpha = 0.25f,
        innerGlowAlpha = 0.30f,
        edgeWidthDp = 2.5f,
        underlay = Modifier.campusBakedBackdrop(
            backdrop = baked,
            fallbackFill = CampusControlTokens.TranslucentCardFill,
            observeSampleMotion = LocalCampusSampleMotion.current,
        ),
    )
    Box(
        modifier = modifier
            .then(surfaceModifier)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** The board buttons sample the tiles' underlay, but have the same optics as round toolbar controls. */
@Composable
internal fun Modifier.campusToolbarButtonSurface(
    backdrop: Backdrop?,
    diameter: Dp,
    enabled: Boolean,
): Modifier {
    val glow = LocalVisualEffects.current.usesGlowMaterials
    if (backdrop == null || AppMaterialPreferences.effectiveSuperPerformance ||
        (glow && !LocalCouiMaterialEnabled.current)
    ) return clip(CircleShape).background(Color(0xD4494C54))

    val observeSampleMotion = LocalCampusSampleMotion.current
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = enabled, preset = SpotlightPreset.OpaqueSmall2, dark = true,
    )
    if (glow) {
        val baked = LocalCampusBakedBackdrop.current
        val fill = CampusControlTokens.translucentCardFill(LocalCampusLightUnderlay.current)
        return then(lightInput).then(
            rememberCampusGlowLightSurfaceModifier(
                shape = CircleShape,
                surfaceColor = if (baked == null) fill else Color.Transparent,
                contourStyle = CouiContourStyle.MaterialCircle,
                // COUI floatingEdge uses a 160 px circle. Scale its coordinates, never the
                // backdrop or icon, so the fixed-length light arcs stay apart at low densities.
                circleReferencePx = 160f,
                underlay = if (baked == null) Modifier else
                    Modifier.campusBakedBackdrop(baked, fill, observeSampleMotion),
                drawLight = drawLight,
            ),
        )
    }

    // A capsule's softened junction would flip its normal at the centre of a square.
    return then(lightInput)
        .campusGlassSurface(
            backdrop = backdrop,
            shape = CircleShape,
            preblurred = LocalCampusCardPreblurred.current,
            observeSampleMotion = observeSampleMotion,
            buttonRadius = diameter / 2,
            enabled = enabled,
        )
        .drawWithContent {
            drawLight?.invoke(this)
            drawContent()
        }
}

private fun Modifier.campusBakedBackdrop(
    backdrop: CouiBackdrop,
    fallbackFill: Color,
    observeSampleMotion: (DrawScope.() -> Unit)?,
): Modifier = then(if (observeSampleMotion == null) Modifier else Modifier.drawWithContent {
    observeSampleMotion()
    drawContent()
}).then(CampusBakedBackdropElement(backdrop, fallbackFill))

private data class CampusBakedBackdropElement(
    val backdrop: CouiBackdrop,
    val fallbackFill: Color,
) : ModifierNodeElement<CampusBakedBackdropNode>() {
    override fun create(): CampusBakedBackdropNode = CampusBakedBackdropNode(backdrop, fallbackFill)

    override fun update(node: CampusBakedBackdropNode) {
        if (node.backdrop !== backdrop || node.fallbackFill != fallbackFill) {
            node.backdrop = backdrop
            node.fallbackFill = fallbackFill
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "campusBakedBackdrop"
    }
}

private class CampusBakedBackdropNode(
    var backdrop: CouiBackdrop,
    var fallbackFill: Color,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var coordinates: LayoutCoordinates? = null
    private var lastX = Float.NaN
    private var lastY = Float.NaN

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        val pos = coordinates.positionInRoot()
        val dx = kotlin.math.abs(pos.x - lastX)
        val dy = kotlin.math.abs(pos.y - lastY)
        if (lastX.isNaN() || dx > 0.5f || dy > 0.5f) {
            lastX = pos.x
            lastY = pos.y
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val coords = coordinates?.takeIf { it.isAttached }
        if (coords != null) {
            backdrop.draw(this, coords)
        } else {
            drawRect(fallbackFill)
        }
        drawContent()
    }
}

/**
 * Draws COUI-Kit's authentic [CouiContour] `RuntimeShader` (`CouiContourStyle.Panel`) directly
 * onto the clipped canvas via `nativeCanvas.drawRect` — identical to Home course cards'
 * `CouiMaterialSurface` fast path and mathematically matching `CouiEdge(whiteContour = true)`:
 * exact top-right / bottom-left diagonal `shadowEdgeArray` + exact `SHADOW_STYLE_2` inner glow,
 * with zero per-card `RenderEffect` or Offscreen FBO.
 */
@RequiresApi(33)
internal fun DrawScope.drawCampusAuthenticContour(
    contour: CouiContour,
    paint: Paint,
    virtualSize: Size,
    cornerRadiusPx: Float,
    cornerWeight: Float,
    highlighted: Boolean,
    dark: Boolean,
    lineAlpha: Float = if (highlighted) CampusControlTokens.ContourActiveAlpha else CampusControlTokens.ContourInactiveAlpha,
    innerGlowAlpha: Float = if (highlighted) CampusControlTokens.ContourInnerGlowActive else CampusControlTokens.ContourInnerGlowInactive,
    drawTop: Float = 0f,
    drawBottom: Float = virtualSize.height,
) {
    if (virtualSize.width <= 1f || virtualSize.height <= 1f || drawBottom <= drawTop) return
    if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return
    val light = highlighted || !dark
    paint.shader = contour.shader(
        size = virtualSize,
        density = density,
        radiusPx = cornerRadiusPx,
        cornerWeight = cornerWeight,
        surfaceColor = Color.Transparent,
        // Panel inner glow scales input alpha by 0.6f; dividing by 0.6f matches CouiEdge's exact SHADOW_STYLE_2 alpha.
        innerGlowAlpha = (innerGlowAlpha / 0.6f).coerceIn(0f, 1f),
        lineAlpha = lineAlpha,
        effectAlpha = 1f,
        lineWidthPx = (if (light) 4f else 2f) * density,
    )
    if (drawTop > 0f) {
        withTransform({ translate(top = -drawTop) }) {
            drawContext.canvas.nativeCanvas.drawRect(0f, drawTop, virtualSize.width, drawBottom, paint)
        }
    } else {
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, virtualSize.width, drawBottom, paint)
    }
}

internal fun campusControlShape(radius: Dp, weight: Float): Shape =
    if (weight == CampusControlTokens.CapsuleWeight) CouiCapsuleShape else CouiShape(radius, weight)

/** Keep the clip, shadow, edit handles and light contour on the same card outline. */
@Composable
internal fun CampusControlCardSurface(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    preblurred: Boolean = false,
    controlOutline: Boolean = false,
    highlighted: Boolean = false,
    dialogCard: Boolean = false,
    dark: Boolean = true,
    cornerRadius: Dp = CampusControlTokens.CardCornerRadius,
    cornerWeight: Float = if (dialogCard) CampusControlTokens.GroupCornerWeight else CampusControlTokens.CardCornerWeight,
    ambientGlowColor: Color? = null,
    ambientGlowScale: Float = CampusControlTokens.CardAmbientGlowScale,
    interactiveSpotlight: Boolean = true,
    observeSampleMotion: (DrawScope.() -> Unit)? = LocalCampusSampleMotion.current,
    groupPosition: CampusRowGroupPosition = CampusRowGroupPosition.Whole,
    groupIndex: Int = 0,
    groupCount: Int = 1,
    content: @Composable BoxScope.() -> Unit,
) {
    val effects = LocalVisualEffects.current
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val contour = LocalCouiContourGlowEnabled.current
    val contourCache = LocalCampusContourCache.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    // Secondary rows sit over one already blurred panel. Use Glow's translucent
    // contour pass there, with no scrolling glass consumer per row.
    val sharedPanel = preblurred && !controlOutline && !dialogCard &&
        effects.couiKitAvailable && couiMaterialEnabled && Build.VERSION.SDK_INT >= 34
    val usePanelMaterial = effects.usesGlowMaterials || sharedPanel
    val safeCornerWeight = when {
        controlOutline && cornerWeight == CampusControlTokens.CapsuleWeight -> cornerWeight
        cornerWeight.isFinite() -> cornerWeight.coerceAtLeast(2f)
        else -> 2f
    }
    val baseShape = remember(usePanelMaterial, controlOutline, cornerRadius, safeCornerWeight) {
        if (usePanelMaterial || controlOutline) campusControlShape(cornerRadius, safeCornerWeight)
        else if (safeCornerWeight == 2f) Capsule()
        else RoundedRectangle(cornerRadius, style = RoundedCornerStyle.Continuous)
    }
    val shape = remember(baseShape, usePanelMaterial, cornerRadius, groupPosition) {
        if (usePanelMaterial) {
            baseShape.forCampusRowPosition(groupPosition)
        } else {
            when (groupPosition) {
                CampusRowGroupPosition.Whole -> baseShape
                CampusRowGroupPosition.Middle -> RectangleShape
                CampusRowGroupPosition.First -> UnevenRoundedRectangle(
                    topStart = cornerRadius,
                    topEnd = cornerRadius,
                    bottomEnd = 0.dp,
                    bottomStart = 0.dp,
                    style = RoundedCornerStyle.Continuous,
                )
                CampusRowGroupPosition.Last -> UnevenRoundedRectangle(
                    topStart = 0.dp,
                    topEnd = 0.dp,
                    bottomEnd = cornerRadius,
                    bottomStart = cornerRadius,
                    style = RoundedCornerStyle.Continuous,
                )
            }
        }
    }
    val glowDark = dark && !highlighted
    val effectiveGlowColor = if (superPerformance) null else ambientGlowColor
    val (observeLight, drawLight) = rememberCouiSpotlight(
        interactive = interactiveSpotlight && !superPerformance && !dialogCard,
        preset = SpotlightPreset.TranslucentLarge1,
        dark = glowDark,
        intensity = 0.28f,
        diffuse = 0.4f,
        blendMode = if (highlighted || !dark) androidx.compose.ui.graphics.BlendMode.Overlay
        else androidx.compose.ui.graphics.BlendMode.Plus,
    )

    if (superPerformance || backdrop == null || (usePanelMaterial && !couiMaterialEnabled)) {
        val fill = when {
            highlighted -> Color(0xDCE6E8EC)
            dialogCard && !dark -> Color(0xE6FFFFFF)
            dialogCard -> Color(0xD81C1C1E)
            else -> Color(0xD4494C54)
        }
        Box(
            modifier = modifier
                .clip(shape)
                .background(fill)
                .drawWithCache {
                    val ambient = createCampusAmbientGlowCache(shape, effectiveGlowColor, glowDark, ambientGlowScale)
                    onDrawBehind { drawCampusAmbientGlow(ambient) }
                }
                .then(observeLight),
            content = content,
        )
        return
    }

    if (usePanelMaterial && Build.VERSION.SDK_INT >= 34) {
        val lineAlpha = when {
            highlighted -> CampusControlTokens.ContourActiveAlpha
            dialogCard && !dark -> 0.55f
            dialogCard -> CampusControlTokens.ContourDialogAlpha
            else -> CampusControlTokens.ContourInactiveAlpha
        }
        val innerGlowAlpha = when {
            highlighted -> CampusControlTokens.ContourInnerGlowActive
            dialogCard && !dark -> 0.08f
            dialogCard -> CampusControlTokens.ContourInnerGlowDialog
            else -> CampusControlTokens.ContourInnerGlowInactive
        }
        val density = LocalDensity.current
        val cornerPx = with(density) { cornerRadius.toPx() }
        val useTranslucentContour = preblurred && !dialogCard
        if (useTranslucentContour) {
            val lightUnderlay = LocalCampusLightUnderlay.current
            val surfaceFill = if (highlighted) CampusControlTokens.TranslucentHighlightedFill
            else CampusControlTokens.translucentCardFill(lightUnderlay)
            val bakedBackdrop = if (!highlighted) LocalCampusBakedBackdrop.current else null
            val fallbackContour = remember(contourCache, contour) {
                if (contour && contourCache == null) CouiContour(style = CouiContourStyle.Panel) else null
            }
            val contourPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
            if (bakedBackdrop != null) {
                // Keep one clipPath owner with no nested RenderNode under an Outline.Generic clip;
                // CampusBakedBackdropNode still invalidates only its own draw pass during motion.
                Box(
                    modifier = modifier
                        .then(observeLight)
                        .drawWithCache {
                            val clipOutline = Path().apply {
                                addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
                            }
                            onDrawWithContent {
                                clipPath(clipOutline) { this@onDrawWithContent.drawContent() }
                            }
                        },
                ) {
                    Spacer(
                        Modifier
                            .matchParentSize()
                            .campusBakedBackdrop(bakedBackdrop, surfaceFill, observeSampleMotion),
                    )
                    Spacer(
                        Modifier
                            .matchParentSize()
                            .drawWithCache {
                                val ambient = createCampusAmbientGlowCache(
                                    shape, effectiveGlowColor, glowDark, ambientGlowScale,
                                )
                                val safeCount = groupCount.coerceAtLeast(1)
                                val virtualHeight = if (groupPosition == CampusRowGroupPosition.Whole || safeCount <= 1) {
                                    size.height
                                } else {
                                    size.height * safeCount
                                }
                                val drawTop = when {
                                    groupPosition == CampusRowGroupPosition.Whole || safeCount <= 1 -> 0f
                                    groupPosition == CampusRowGroupPosition.First -> 0f
                                    groupPosition == CampusRowGroupPosition.Last -> (virtualHeight - size.height).coerceAtLeast(0f)
                                    else -> (size.height * groupIndex.coerceIn(0, safeCount - 1))
                                        .coerceIn(0f, (virtualHeight - size.height).coerceAtLeast(0f))
                                }
                                val virtualSize = Size(size.width, virtualHeight)
                                val activeContour = if (contour && size.width > 1f && size.height > 1f) {
                                    contourCache?.inactiveContours?.forGeometry(
                                        virtualSize, density.density, cornerPx, safeCornerWeight,
                                    ) ?: fallbackContour
                                } else null
                                onDrawBehind {
                                    if (activeContour != null) {
                                        drawCampusAuthenticContour(
                                            contour = activeContour,
                                            paint = contourPaint,
                                            virtualSize = virtualSize,
                                            cornerRadiusPx = cornerPx,
                                            cornerWeight = safeCornerWeight,
                                            highlighted = false,
                                            dark = dark,
                                            lineAlpha = lineAlpha,
                                            innerGlowAlpha = innerGlowAlpha,
                                            drawTop = drawTop,
                                            drawBottom = drawTop + size.height,
                                        )
                                    }
                                    drawCampusAmbientGlow(ambient)
                                    drawLight?.invoke(this)
                                }
                            },
                    )
                    content()
                }
                return
            }
            Box(
                modifier = modifier
                    .then(observeLight)
                    .clip(shape)
                    .drawWithCache {
                        val ambient = createCampusAmbientGlowCache(shape, effectiveGlowColor, glowDark, ambientGlowScale)
                        val safeCount = groupCount.coerceAtLeast(1)
                        val virtualHeight = if (groupPosition == CampusRowGroupPosition.Whole || safeCount <= 1) {
                            size.height
                        } else {
                            size.height * safeCount
                        }
                        val drawTop = when {
                            groupPosition == CampusRowGroupPosition.Whole || safeCount <= 1 -> 0f
                            groupPosition == CampusRowGroupPosition.First -> 0f
                            groupPosition == CampusRowGroupPosition.Last -> (virtualHeight - size.height).coerceAtLeast(0f)
                            else -> (size.height * groupIndex.coerceIn(0, safeCount - 1))
                                .coerceIn(0f, (virtualHeight - size.height).coerceAtLeast(0f))
                        }
                        val virtualSize = Size(size.width, virtualHeight)
                        val activeContour = if (contour && size.width > 1f && size.height > 1f) {
                            val programs = if (highlighted) contourCache?.highlightedContours
                            else contourCache?.inactiveContours
                            programs?.forGeometry(virtualSize, density.density, cornerPx, safeCornerWeight)
                                ?: fallbackContour
                        } else null
                        onDrawWithContent {
                            drawRect(surfaceFill)
                            if (activeContour != null) {
                                drawCampusAuthenticContour(
                                    contour = activeContour,
                                    paint = contourPaint,
                                    virtualSize = virtualSize,
                                    cornerRadiusPx = cornerPx,
                                    cornerWeight = safeCornerWeight,
                                    highlighted = highlighted,
                                    dark = dark,
                                    lineAlpha = lineAlpha,
                                    innerGlowAlpha = innerGlowAlpha,
                                    drawTop = drawTop,
                                    drawBottom = drawTop + size.height,
                                )
                            }
                            drawCampusAmbientGlow(ambient)
                            drawLight?.invoke(this)
                            drawContent()
                        }
                    },
                content = content,
            )
            return
        }
        val scrollingGroup = preblurred && !interactiveSpotlight && !controlOutline && effectiveGlowColor == null && !dialogCard
        val couiBackdrop = rememberCouiGlassBackdrop(backdrop)
        val blurPx = with(density) { CampusControlTokens.BlurRadiusDp.toPx() }
        val mix = when {
            highlighted -> CampusControlTokens.ActiveLuminosityTint
            dialogCard && !dark -> Color(0xD9FFFFFF)
            dialogCard -> CampusControlTokens.DialogLuminosityTint
            else -> CampusControlTokens.InactiveLuminosityTint
        }
        val blend = when {
            highlighted -> CampusControlTokens.ActiveOverlayTint
            dialogCard && !dark -> Color(0x28F2F2F7)
            dialogCard -> CampusControlTokens.DialogOverlayTint
            else -> CampusControlTokens.InactiveOverlayTint
        }
        val blurEffect = remember(blurPx, preblurred) {
            if (preblurred) null else AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
        }
        val couiEdge = remember(highlighted, dialogCard, dark, safeCornerWeight, mix, blend, innerGlowAlpha, lineAlpha, contour) {
            CouiEdge(
                style = if (highlighted || !dark) CouiEdgeStyle.Light else CouiEdgeStyle.Dark,
                radiusPx = cornerPx,
                cornerWeight = safeCornerWeight,
                mix = mix,
                blend = blend,
                innerGlowAlpha = innerGlowAlpha,
                contourGlowEnabled = contour,
                lineAlpha = lineAlpha,
                whiteContour = true,
            )
        }
        // Preblurred cards already sample an opaque 1/3-res frosted layer and draw a full-alpha
        // edge shader, so hardware clip(shape) avoids a second full-card Offscreen FBO per card.
        // Scrolling groups also limit recording to the visible viewport strip.
        Box(
            modifier = modifier
                .then(observeLight)
                .then(if (preblurred) Modifier.clip(shape) else Modifier)
                .drawCouiBackdrop(
                    backdrop = couiBackdrop,
                    shape = if (preblurred) null else { { shape } },
                    effects = {
                        val top = if (scrollingGroup) limitToVisibleHeight() else 0
                        val edge = couiEdge.renderEffect(size, density.density, cornerPx, top)
                        renderEffect = (if (blurEffect == null) edge else
                            AndroidRenderEffect.createChainEffect(edge, blurEffect)).asComposeRenderEffect()
                    },
                )
                .drawWithCache {
                    val ambient = createCampusAmbientGlowCache(shape, effectiveGlowColor, glowDark, ambientGlowScale)
                    onDrawWithContent {
                        drawCampusAmbientGlow(ambient)
                        drawLight?.invoke(this)
                        drawContent()
                    }
                },
            content = content,
        )
        return
    }

    Box(
        modifier = modifier
            .then(observeLight)
            .campusGlassSurface(
                backdrop = backdrop,
                shape = shape,
                preblurred = preblurred,
                observeSampleMotion = observeSampleMotion,
                controlOutline = controlOutline,
                dialogCard = dialogCard,
                darkStyle = glowDark,
                highlighted = highlighted,
                groupPosition = groupPosition,
            )
            .drawWithCache {
                val ambient = createCampusAmbientGlowCache(shape, effectiveGlowColor, glowDark, ambientGlowScale)
                onDrawWithContent {
                    drawCampusAmbientGlow(ambient)
                    drawLight?.invoke(this)
                    drawContent()
                }
            },
        content = content,
    )
}

@Composable
private fun Modifier.campusGlassSurface(
    backdrop: Backdrop,
    shape: Shape,
    preblurred: Boolean,
    observeSampleMotion: (DrawScope.() -> Unit)?,
    controlOutline: Boolean = false,
    dialogCard: Boolean = false,
    darkStyle: Boolean = true,
    highlighted: Boolean = false,
    groupPosition: CampusRowGroupPosition = CampusRowGroupPosition.Whole,
    buttonRadius: Dp? = null,
    enabled: Boolean = true,
): Modifier {
    val glassBlur = if (dialogCard) LiquidChrome.overlayBlur else LiquidChrome.frostedBlur
    val glassLensHeight = when {
        buttonRadius != null -> minOf(LiquidChrome.lensHeight, buttonRadius)
        dialogCard -> LiquidChrome.overlayLensHeight
        controlOutline -> LiquidChrome.lensHeight
        else -> LiquidChrome.frostedLensHeight
    }
    val glassLensAmount = when {
        // Keep refraction on the same side of the centre, including at the outermost pixel.
        buttonRadius != null -> minOf(LiquidChrome.lensAmount, buttonRadius)
        dialogCard -> LiquidChrome.overlayLensAmount
        controlOutline -> LiquidChrome.lensAmount
        else -> LiquidChrome.frostedLensAmount
    }
    val glassMaterial = remember(highlighted, dialogCard, darkStyle, groupPosition, controlOutline, buttonRadius, enabled) {
        val tint = when {
            highlighted -> LiquidChrome.overlayTint(dark = false)
            dialogCard -> LiquidChrome.overlayTint(dark = darkStyle)
            else -> LiquidChrome.popupTint(dark = darkStyle)
        }
        val groupEdge = when (groupPosition) {
            CampusRowGroupPosition.Whole -> 0
            CampusRowGroupPosition.First -> 1
            CampusRowGroupPosition.Middle -> 2
            CampusRowGroupPosition.Last -> 3
        }
        GlassMaterialSpec(
            role = if (dialogCard) GlassMaterialRole.Dialog else GlassMaterialRole.Popup,
            blur = glassBlur,
            lensHeight = glassLensHeight,
            lensAmount = glassLensAmount,
            surfaceAlpha = tint.alpha,
            borderAlpha = 0f,
            highlightAlpha = 0f,
            shadowAlpha = 0f,
            innerShadowAlpha = 0f,
            chromaticAberration = false,
            depthEffect = false,
            useVibrancy = true,
            materialTier = GlassMaterialTier.Container,
            tint = tint,
            rim = if (buttonRadius != null) {
                GlassRimSpec.control(dark = darkStyle, circle = true)
                    .resolve(samplesBackdrop = true, dark = darkStyle, enabled = enabled)
            } else {
                GlassRimSpec.container(dark = darkStyle).copy(topRatio = LiquidChrome.overlayRimTopRatio)
            },
            groupEdge = groupEdge,
        )
    }
    val descriptor = rememberGlassSurfaceDescriptor(
        debugLabel = when {
            buttonRadius != null -> "CampusToolbarButton"
            dialogCard -> "CampusDetailCard"
            else -> "CampusControlCard"
        },
        domain = GlassBackdropDomain.DialogBridge,
        materialRole = glassMaterial.role,
    )
    return sleepDownGlassSurface(
        backdrop = backdrop,
        descriptor = descriptor,
        material = glassMaterial,
        shape = { shape },
        fallbackColor = if (highlighted) Color(0xDCE6E8EC) else Color(0xCC3B3E45),
        darkOverride = darkStyle,
        effectFrame = GlassEffectFrame(
            blur = if (preblurred) null else glassBlur,
            lensHeight = glassLensHeight,
            lensAmount = glassLensAmount,
            useVibrancy = true,
        ),
        effectInputKey = Triple(glassMaterial, preblurred, shape),
        onDrawBehind = observeSampleMotion,
    )
}
