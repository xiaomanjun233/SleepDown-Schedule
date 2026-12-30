package com.xiaomanjun.sleepdownschedule.glass.ui

import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.CouiControlMaterialShader
import com.itos.coui.effect.CouiSpotlightTouch
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.drawCouiCaustic
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.effects.colorFilter
import com.sleepdown.backdrop.effects.lens
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.RoundedRectangularShape
import com.xiaomanjun.sleepdownschedule.backdrop.LocalBackdropRecordKey
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.LiquidCourseCardBlurMax
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.SimpleCourseCardBlurMax
import com.xiaomanjun.sleepdownschedule.core.performance.LocalGlassQuality
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalCourseTextBackground
import com.xiaomanjun.sleepdownschedule.model.courseCardBlurMaximum
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizationPreview
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.core.wallpaper.homeFlatBackgroundColor
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassHighlightFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassHighlightStyle
import com.xiaomanjun.sleepdownschedule.glass.GlassInnerShadowFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.backdrop.courseTexture
import com.xiaomanjun.sleepdownschedule.backdrop.CourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.glass.decorationOnly
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.materialEffectsOnly
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface
import kotlin.math.roundToInt

internal const val FlatCourseCardMinimumAlpha = 0.35f
internal const val LiquidCourseCardSurfaceDimAlpha = 0f
// Neutral tone kept for readability helper compatibility (dim alpha is 0 in Glow-aligned glass).
internal val LiquidCourseCardSurfaceTone = Color(0xFF626A6D)
// Matches Glow's CouiCourseBlurRadiusPx so both modes blur identically before Glass adds lens refraction.
internal const val GlassCourseBlurRadiusPx = 25f
private val GlassCourseOverlayFilter = ColorFilter.tint(Color(0x3F333333), BlendMode.Overlay)
private val GlassCourseLuminosityFilter = ColorFilter.tint(Color(0x3FFFFFFF), BlendMode.Luminosity)

@androidx.annotation.RequiresApi(29)
private fun couiGlassCourseMaterial(dark: Boolean) =
    CouiTopAppBarButtonDefaults.systemMaterial(dark, capsule = false).copy(
        blurRadius = GlassCourseBlurRadiusPx,
        firstColor = Color(0x3F333333),
        firstBlendMode = android.graphics.BlendMode.OVERLAY,
        secondColor = Color(0x3FFFFFFF),
        secondBlendMode = android.graphics.BlendMode.LUMINOSITY,
    )

private data class GlassCardMaterialCorners(val radius: Float, val weight: Float)

private fun glassCardMaterialCorners(
    shape: Shape, size: Size, density: Density, direction: LayoutDirection
): GlassCardMaterialCorners? {
    if (size.minDimension <= 0f) return null
    val radius = if (shape is RoundedRectangularShape) {
        val corners = shape.corners(size, direction, density)
        if (corners.topLeft != corners.topRight || corners.topLeft != corners.bottomLeft ||
            corners.topLeft != corners.bottomRight) return null
        corners.topLeft
    } else if (shape is com.xiaomanjun.sleepdownschedule.glass.UniformMaterialCornerShape) {
        shape.uniformMaterialCornerRadiusPx(size, density) ?: return null
    } else when (val outline = shape.createOutline(size, direction, density)) {
        is Outline.Rectangle -> 0f
        is Outline.Rounded -> {
            val rect = outline.roundRect
            val corner = rect.topLeftCornerRadius
            if (corner.x != corner.y || corner != rect.topRightCornerRadius ||
                corner != rect.bottomLeftCornerRadius || corner != rect.bottomRightCornerRadius) return null
            corner.x
        }
        is Outline.Generic -> return null
    }.coerceIn(0f, size.minDimension / 2f)
    val weight = when {
        radius == size.minDimension / 2f -> if (size.width == size.height) 2f else 1f
        else -> 3f
    }
    return GlassCardMaterialCorners(radius, weight)
}

internal fun courseGlassTintAlpha(cardAlpha: Float, quality: Float, hasWallpaper: Boolean): Float {
    val maximum = if (hasWallpaper) 0.68f else 0.16f
    return (cardAlpha.coerceIn(0f, 1f) * maximum * quality)
        .coerceIn(0f, maximum)
}

internal fun courseSimpleBlurTintAlpha(cardAlpha: Float, quality: Float, hasWallpaper: Boolean): Float {
    if (hasWallpaper) {
        return (cardAlpha.coerceIn(0f, 1f) * 0.72f * quality)
            .coerceIn(0.28f, 0.78f)
    }
    return (cardAlpha.coerceIn(0f, 1f) * 0.18f * quality)
        .coerceIn(0f, 0.18f)
}

internal data class NativeCourseCardTintSpec(
    val alpha: Float,
    val topTintFloor: Float,
    val blurRadiusScale: Float,
    val translucentOverBackdrop: Boolean,
)

/** Light wallpaper-free Glow cards keep COUI backdrop blur and a bottom-lit gradient over it. */
internal fun nativeCourseCardTintSpec(
    tintStrength: Float,
    hasWallpaper: Boolean,
    lightCardBacking: Boolean,
    hasCourse: Boolean,
    nativeEdgeEffects: Boolean,
    hasBackdrop: Boolean,
): NativeCourseCardTintSpec {
    val strength = tintStrength.coerceIn(0f, 1f)
    val wallpaperCardGradient = hasWallpaper && hasCourse && nativeEdgeEffects
    val lightNativeGradient = !hasWallpaper && lightCardBacking
    val alpha = when {
        wallpaperCardGradient -> strength
        lightNativeGradient -> 0.20f + 0.30f * strength
        else -> strength * (0x66 / 255f)
    }
    val topTintFloor = when {
        wallpaperCardGradient || lightNativeGradient -> 0.20f
        else -> 0.55f
    }
    return NativeCourseCardTintSpec(
        alpha = alpha,
        topTintFloor = topTintFloor,
        blurRadiusScale = 1f,
        translucentOverBackdrop = !lightNativeGradient || hasBackdrop,
    )
}

/**
 * 壁纸降亮度时课程卡片的跟随衰减系数。卡片也随壁纸变暗一点，但幅度小于壁纸；
 * 开启质感轮廓光时降得比关闭时更多（轮廓光更依赖亮度氛围）。
 */
internal fun courseCardBrightnessAttenuation(brightness: Float, outlineLightEnabled: Boolean): Float {
    val dim = (1f - brightness.coerceIn(0.35f, 1f)).coerceIn(0f, 0.65f)
    val strength = if (outlineLightEnabled) 0.55f else 0.18f
    return (1f - dim * strength).coerceIn(0.2f, 1f)
}

internal fun courseCardGlassEffectFrame(
    tokens: GlassMaterialSpec,
    liveBlur: Float,
    quality: Float,
    hasWallpaper: Boolean,
    refractionStrength: Float = 0.5f
): GlassEffectFrame {
    val refraction = refractionStrength.coerceIn(0f, 1f)
    // 以滑块三个点 0 / 默认 0.5 / 1 重新映射：乘子在 0.5~1.5 间线性变化，
    // 中点 f(0.5)=1.0 与原基准值一致，两端调节范围明显放大。
    val lensShapeFactor = 0.5f + refraction
    return GlassEffectFrame(
    blur = liveBlur.coerceIn(0f, LiquidCourseCardBlurMax).dp * quality,
    lensHeight = if (refraction <= 0f) {
        0.dp
    } else {
        tokens.lensHeight * quality * (if (hasWallpaper) 1f else 0.78f) * lensShapeFactor
    },
    lensAmount = if (refraction <= 0f) {
        0.dp
    } else {
        tokens.lensAmount * quality * (if (hasWallpaper) 1f else 1.35f) *
            lensShapeFactor
    },
    // Standard blur -> lens base; SleepDown tint, outline light and shadows follow it.
    useVibrancy = false,
    depthEffect = false,
    chromaticAberration = tokens.chromaticAberration,
    highlight = GlassHighlightFrame(
        style = GlassHighlightStyle.Default,
        alpha = if (hasWallpaper) {
            tokens.highlightAlpha
        } else {
            maxOf(tokens.highlightAlpha, 0.10f)
        }
    ),
    shadowAlpha = tokens.shadowAlpha,
    innerShadow = GlassInnerShadowFrame(
        radius = 5.dp,
        alpha = tokens.innerShadowAlpha
    )
    )
}

internal val MutedCourseLightColor = Color(0xFF989EA8)

@Composable
fun CourseGlassCard(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    course: CourseEntity? = null,
    shape: Shape = RoundedRectangle(12.dp),
    blurOverride: Float? = null,
    nativeBlurRadius: androidx.compose.ui.unit.Dp? = null,
    renderSurface: Boolean = true,
    viewportMaterialVisible: Boolean = true,
    // Compatibility for the course editor's shell; timetable cards always sample at 1x.
    editorSampleScale: Float = 1f,
    expandedOutlineLight: Boolean = false,
    followTouch: Boolean = true,
    externalTouch: (() -> com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeSurfaceTouch)? = null,
    // Expanded forms can keep course material without the card's rim/caustic projection.
    nativeEdgeEffects: Boolean = true,
    nativeCaustic: Boolean = nativeEdgeEffects,
    followLightRadius: androidx.compose.ui.unit.Dp? = null,
    muted: Boolean = false,
    flatOpacityOverride: Float? = null,
    tintHeightPx: (() -> Float)? = null,
    morphAllocation: com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation? = null,
    surfaceBackdrop: LayerBackdrop? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val wallpaper = backdrop as? CourseMaterialSampling
    // A custom morph filter reads the raw source; ordinary surfaces receive the prepared
    // handle explicitly from their scene, including floating/animated copies.
    val localBackdrop = wallpaper?.filtered?.source ?: backdrop
    val dark = appUsesDarkTheme(config)
    val hasWallpaper = config.hasAnyWallpaper()
    val preparedWallpaper = wallpaper?.takeIf {
        hasWallpaper && blurOverride == null && nativeBlurRadius == null &&
            (it.textureReady || it.filtered.filter != null)
    }
    val pageBackground = homeFlatBackgroundColor(dark)
    val lightCardBacking = pageBackground.takeIf {
        !dark && !hasWallpaper && course != null && nativeEdgeEffects && !muted && flatOpacityOverride == null
    }
    val courseColor = if (muted) MutedCourseLightColor else courseCardBaseColor(config, course)
    val baseColor = if (lightCardBacking != null) remember(courseColor) {
        // Keep the fill bright and chromatic. The text uses its own contrast calculation.
        lightCourseCardTint(courseColor)
    } else courseColor
    fun courseTintAlpha(strength: Float): Float =
        if (lightCardBacking != null) 0.27f + 0.11f * strength else strength
    fun tintOnBacking(tint: Color): Color =
        if (lightCardBacking != null) tint.compositeOver(lightCardBacking) else tint

    val showLightCardOutline = lightCardBacking != null && renderSurface
    val statusModifier = modifier.then(if (muted || showLightCardOutline) Modifier.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val rim = if (showLightCardOutline) Path().apply { addOutline(outline) } else null
        val rimColor = baseColor.copy(alpha = 0.10f)
        val rimStroke = Stroke(0.6.dp.toPx() * 2f)
        onDrawWithContent {
            drawContent()
            // The inner half of the stroke traces the same curve as the rendered card.
            if (rim != null) clipPath(rim) { drawPath(rim, rimColor, style = rimStroke) }
            // Dim the whole card so the material highlights and text recede together.
            if (muted) drawOutline(outline, Color.Black.copy(alpha = 0.26f))
        }
    } else Modifier)
    val materialPolicy = com.xiaomanjun.sleepdownschedule.core.performance.effectiveAppMaterialPolicy()
    val readableFlatInk = lightCardBacking != null && config.courseCardColoredTextEnabled
    if (!materialPolicy.denseMaterials) {
        val preview = LocalPersonalizationPreview.current
        val strength = flatOpacityOverride?.coerceIn(0f, 1f) ?: materialPolicy.opacity(blurOverride ?: preview?.cardBlur ?: config.courseCardBlur,
            com.xiaomanjun.sleepdownschedule.model.courseCardBlurMaximum(config.courseCardGlassEnabled))
        val opacity = courseTintAlpha(strength)
        val background = rememberCourseTextBackground(baseColor, opacity, false, 0f, false, false,
            flatBackground = pageBackground, ready = true, cardBounds = { null },
            flatAccentTintAlpha = opacity.takeIf { readableFlatInk })
        val fill = if (renderSurface) Modifier.background(tintOnBacking(baseColor.copy(alpha = opacity))) else Modifier
        Box(statusModifier.clip(shape).then(fill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
            CompositionLocalProvider(LocalCourseTextBackground provides background) { content() }
        }
        return
    }
    val drawMaterialNodes = viewportMaterialVisible
    val previewState = LocalPersonalizationPreview.current
    val nativeMode = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardMode.current
    if (nativeMode?.enabled == true) {
        val glowOpaque = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesGlowMaterials &&
            !com.itos.coui.theme.LocalCouiMaterialEnabled.current
        val homeDark = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle.current?.dark
        val effectiveOpaqueDark = if (hasWallpaper && homeDark != null) homeDark else dark
        val opaqueBacking = if (glowOpaque) {
            lightCardBacking ?: if (course != null) {
                Color(if (effectiveOpaqueDark) 0xFF1F1F21 else 0xFFFFFFFF)
            } else {
                Color(if (dark) 0xFF262628 else 0xFFF5F5F7)
            }
        } else null
        val opaqueTintAlpha = when {
            course == null -> 0.22f
            lightCardBacking != null -> courseTintAlpha(nativeMode.tintStrength)
            muted -> 0.55f
            effectiveOpaqueDark -> 0.68f
            else -> 0.84f
        }
        val wallpaperCardGradient = !glowOpaque && hasWallpaper && course != null && nativeEdgeEffects
        val tintSpec = nativeCourseCardTintSpec(
            tintStrength = nativeMode.tintStrength,
            hasWallpaper = hasWallpaper,
            lightCardBacking = lightCardBacking != null,
            hasCourse = course != null,
            nativeEdgeEffects = nativeEdgeEffects,
            hasBackdrop = localBackdrop != null,
        )
        val alpha = if (glowOpaque) opaqueTintAlpha else tintSpec.alpha
        val topTintFloor = if (glowOpaque) 1f else tintSpec.topTintFloor
        val tintDraw: DrawScope.() -> Unit = remember(
            glowOpaque,
            baseColor,
            alpha,
            topTintFloor,
            expandedOutlineLight,
            tintSpec.translucentOverBackdrop,
            lightCardBacking,
            tintHeightPx,
        ) {
            if (glowOpaque) {
                val fill = baseColor.copy(alpha = alpha)
                val draw: DrawScope.() -> Unit = { drawRect(fill) }
                draw
            } else {
                fun tintBrush(height: Float) = bottomLitGlassTintBrush(
                    baseColor.copy(alpha = alpha),
                    height,
                    topTintFloor = topTintFloor,
                    expanded = expandedOutlineLight,
                    colorTransform = if (tintSpec.translucentOverBackdrop) { it -> it } else ::tintOnBacking,
                )
                var height = Float.POSITIVE_INFINITY
                var brush = tintBrush(height)
                val draw: DrawScope.() -> Unit = {
                    val nextHeight = tintHeightPx?.invoke()?.coerceIn(1f, size.height.coerceAtLeast(1f))
                        ?: Float.POSITIVE_INFINITY
                    if (height != nextHeight) {
                        height = nextHeight
                        brush = tintBrush(height)
                    }
                    drawRect(brush)
                }
                draw
            }
        }
        val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val cardBounds = remember { {
            coordinates[0]?.takeIf { it.isAttached }?.let { position ->
                val origin = position.localToWindow(Offset.Zero)
                Rect(origin.x, origin.y, origin.x + position.size.width, origin.y + position.size.height)
            }
        } }
        val background = rememberCourseTextBackground(
            baseColor,
            if (glowOpaque) opaqueTintAlpha else if (wallpaperCardGradient) alpha else alpha * topTintFloor,
            blurred = if (glowOpaque) false else lightCardBacking == null || tintSpec.translucentOverBackdrop,
            blurPx = if (glowOpaque) 0f else nativeMode.blurRadiusPx,
            outline = if (glowOpaque) false else wallpaperCardGradient,
            expanded = expandedOutlineLight,
            flatBackground = opaqueBacking ?: pageBackground.takeUnless { hasWallpaper },
            ready = true,
            cardBounds = cardBounds,
            flatAccentTintAlpha = if (glowOpaque) {
                opaqueTintAlpha.takeIf { !effectiveOpaqueDark && config.courseCardColoredTextEnabled }
            } else {
                alpha.takeIf { readableFlatInk }
            },
        )
        val preparedBackdrop = preparedWallpaper
        val renderer = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardRenderer.current
        if (renderer?.invoke(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCourseCardRequest(
                statusModifier.onGloballyPositioned { coordinates[0] = it }, shape,
                if (glowOpaque) effectiveOpaqueDark else dark,
                renderSurface, drawMaterialNodes, onClick, tintDraw,
                followTouch = followTouch,
                externalTouch = externalTouch,
                edgeEffects = nativeEdgeEffects,
                blurRadiusScale = tintSpec.blurRadiusScale,
                followLightRadius = followLightRadius,
                backdrop = if (!hasWallpaper && wallpaper != null) wallpaper else localBackdrop,
                blurRadius = nativeBlurRadius,
                backdropSampleScale = editorSampleScale, causticTint = courseColor.takeIf { nativeCaustic },
                preparedBackdrop = preparedBackdrop,
                flatBackdropColor = opaqueBacking ?: pageBackground.takeUnless { hasWallpaper }
            )) {
                CompositionLocalProvider(LocalCourseTextBackground provides background) { content() }
            } == true) return
    }
    // A native edition must not silently render the liquid recipe when a vendor surface
    // is unavailable. Keep the course tint and interaction in the existing flat material.
    if (com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardRenderer.current != null) {
        val opacity = courseTintAlpha(nativeMode?.tintStrength ?: 0.5f)
        val background = rememberCourseTextBackground(baseColor, opacity, false, 0f, false, false,
            flatBackground = pageBackground, ready = true, cardBounds = { null },
            flatAccentTintAlpha = opacity.takeIf { readableFlatInk })
        val fill = if (renderSurface) Modifier.background(tintOnBacking(baseColor.copy(alpha = opacity))) else Modifier
        Box(statusModifier.clip(shape).then(fill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
            CompositionLocalProvider(LocalCourseTextBackground provides background) { content() }
        }
        return
    }
    val glassBackdrop = if (
        config.courseCardGlassEnabled &&
        hasWallpaper &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) localBackdrop else null
    val simpleBlurBackdrop = if (
        !config.courseCardGlassEnabled &&
        config.courseCardGaussianBlurEnabled &&
        hasWallpaper &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) localBackdrop else null
    val useGlass = glassBackdrop != null
    val quality = LocalGlassQuality.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val contourGlowEnabled = LocalCouiContourGlowEnabled.current
    val liveLiquidBlur = blurOverride ?: previewState?.cardBlur ?: config.courseCardBlur
    val glassCourseBlurPx = if (blurOverride != null) {
        with(density) { blurOverride.coerceIn(0f, LiquidCourseCardBlurMax).dp.toPx() * quality }
    } else {
        GlassCourseBlurRadiusPx *
            (liveLiquidBlur.coerceIn(0f, LiquidCourseCardBlurMax) / LiquidCourseCardBlurMax) * quality
    }
    val glassCourseBlurDp = with(density) { glassCourseBlurPx.toDp() }
    val tokens = GlassTokens.courseCard(liveLiquidBlur).copy(
        materialTier = GlassMaterialTier.None,
        rim = null,
        tint = Color.Transparent,
        highlightAlpha = 0f,
        shadowAlpha = 0f,
        innerShadowAlpha = 0f
    )
    val performanceMaterial = materialPolicy.level == com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.PERFORMANCE
    val liveRefractionStrength = previewState?.cardRefractionStrength
        ?: config.courseCardRefractionStrength
    val outlineLightEnabled = muted || (config.courseCardGlassEnabled &&
        config.courseCardOutlineLightEnabled &&
        hasWallpaper)
    val liquidEffectFrame = courseCardGlassEffectFrame(
        tokens = tokens,
        liveBlur = liveLiquidBlur,
        quality = quality,
        hasWallpaper = hasWallpaper,
        refractionStrength = if (performanceMaterial) 0f else liveRefractionStrength
    ).copy(
        blur = glassCourseBlurDp,
        useVibrancy = false,
        highlight = null,
        shadowAlpha = null,
        innerShadow = null
    )
    val liquidDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "CourseGlassCard",
        domain = GlassBackdropDomain.Content,
        materialRole = GlassMaterialRole.CourseCard,
        sceneKey = "course-card"
    )
    val simpleBlurValue = (blurOverride ?: previewState?.cardBlur ?: config.courseCardBlur)
        .coerceIn(0f, SimpleCourseCardBlurMax) * quality
    val textCardCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var textCardReady by remember { mutableStateOf(false) }
    val textCardBounds = remember {
        {
            textCardCoordinates[0]?.takeIf { it.isAttached }?.let { position ->
                val origin = position.localToWindow(Offset.Zero)
                // Keep the full card height when its top is scrolled outside the viewport.
                Rect(origin.x, origin.y, origin.x + position.size.width, origin.y + position.size.height)
            }
        }
    }
    val liveCardAlpha = (previewState?.cardAlpha ?: config.cardAlpha).coerceIn(0f, 1f)
    // Default config.cardAlpha is 1f while Glow's default tintStrength is 0.5f; scale so defaults match identically.
    val glassTintStrength = (liveCardAlpha * 0.5f).coerceIn(0f, 1f)
    val glassTintSpec = nativeCourseCardTintSpec(
        tintStrength = glassTintStrength,
        hasWallpaper = hasWallpaper,
        lightCardBacking = lightCardBacking != null,
        hasCourse = course != null,
        nativeEdgeEffects = nativeEdgeEffects && outlineLightEnabled,
        hasBackdrop = localBackdrop != null,
    )
    val glassWallpaperCardGradient = hasWallpaper && course != null && nativeEdgeEffects && outlineLightEnabled
    val textSurfaceAlpha = when {
        !hasWallpaper -> if (course != null && nativeEdgeEffects) glassTintSpec.alpha
            else courseTintAlpha(liveCardAlpha.coerceAtLeast(FlatCourseCardMinimumAlpha))
        useGlass -> if (glassWallpaperCardGradient) glassTintSpec.alpha else glassTintSpec.alpha * glassTintSpec.topTintFloor
        simpleBlurBackdrop != null -> courseSimpleBlurTintAlpha(liveCardAlpha, quality, hasWallpaper)
        !config.courseCardGlassEnabled && !config.courseCardGaussianBlurEnabled ->
            liveCardAlpha.coerceAtLeast(if (hasWallpaper) 0.35f else 0.92f)
        else -> liveCardAlpha.coerceAtLeast(0.86f)
    }
    val textBackground = rememberCourseTextBackground(
        base = baseColor, tintAlpha = textSurfaceAlpha,
        blurred = useGlass || simpleBlurBackdrop != null,
        blurPx = if (useGlass) glassCourseBlurPx else with(density) { simpleBlurValue.dp.toPx() },
        outline = useGlass && glassWallpaperCardGradient, expanded = expandedOutlineLight,
        flatBackground = pageBackground.takeUnless { hasWallpaper },
        ready = textCardReady, cardBounds = textCardBounds,
        surfaceDimAlpha = 0f,
        flatAccentTintAlpha = (if (useGlass) glassTintSpec.alpha else textSurfaceAlpha).takeIf { readableFlatInk }
    )
    val simpleMaterial = GlassMaterialSpec.simpleBlur(simpleBlurValue.dp)
    val simpleDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "CourseSimpleBlurCard",
        domain = GlassBackdropDomain.Content,
        materialRole = GlassMaterialRole.SimpleBlur,
        sceneKey = "course-card-simple-blur"
    )
    val backdropViewport = com.xiaomanjun.sleepdownschedule.backdrop.LocalCourseBackdropViewport.current
    // Ordinary cards consume the scene's prepared prefix from their first frame. Only an
    // explicit editor/overlay source owns local filtering; readiness never selects a backend.
    val sharedWallpaper = preparedWallpaper?.filtered
    val useSharedWallpaper = sharedWallpaper != null
    val sampledSource = sharedWallpaper ?: glassBackdrop
    val cardEffects = if (useSharedWallpaper) {
        liquidEffectFrame.materialEffectsOnly().copy(blur = null, useVibrancy = false)
    } else liquidEffectFrame.materialEffectsOnly()
    // Wallpaper-free liquid cards follow Glow's flat COUI course material: the same shaded
    // page backing, bottom-lit course tint and contour instead of an opaque flat fill.
    val noWallpaperCourseSurface = !hasWallpaper && course != null && renderSurface
    // Keep one surface owner; contour glow and caustic follow Glow's exact recipe so only lens refraction differs.
    val drawCourseContour = ((useGlass && outlineLightEnabled) ||
        (noWallpaperCourseSurface && nativeEdgeEffects)) && renderSurface && drawMaterialNodes &&
        nativeEdgeEffects && contourGlowEnabled && !performanceMaterial && Build.VERSION.SDK_INT >= 33
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val drawCourseCaustic = useGlass && renderSurface && drawMaterialNodes && nativeCaustic &&
        !superPerformance && !performanceMaterial && outlineLightEnabled && Build.VERSION.SDK_INT >= 34 &&
        localBackdrop != null
    val useLegacyHighlight = useGlass && nativeEdgeEffects && outlineLightEnabled &&
        (Build.VERSION.SDK_INT < 33 || performanceMaterial)
    val unifiedLiquidSurface = useGlass && renderSurface && drawMaterialNodes
    val unifiedLiquidEffectFrame = if (useSharedWallpaper) {
        liquidEffectFrame.copy(blur = null, useVibrancy = false, highlight = null)
    } else liquidEffectFrame.copy(highlight = null)
    val presetHighlight = if (useLegacyHighlight) Modifier.presetCourseCardHighlight(
        shape = shape,
        alpha = if (performanceMaterial) 0.20f else 0.045f,
        enabled = { viewportMaterialVisible },
        bounds = { morphAllocation?.localBounds() },
        strokeWidth = if (performanceMaterial) 0.8.dp else 0.5.dp
    ) else Modifier
    val glassCourseMaterial = remember(dark, glassCourseBlurPx) {
        if (Build.VERSION.SDK_INT >= 29) couiGlassCourseMaterial(dark).copy(blurRadius = glassCourseBlurPx) else null
    }
    val glassCourseShaderTransform = remember(glassCourseMaterial) {
        if (Build.VERSION.SDK_INT >= 29 && glassCourseMaterial != null) CouiControlMaterialShader(glassCourseMaterial) else null
    }
    val noWallpaperBackingPaint = remember(noWallpaperCourseSurface, pageBackground, glassCourseShaderTransform) {
        if (noWallpaperCourseSurface && Build.VERSION.SDK_INT >= 29 && glassCourseShaderTransform != null) {
            val argb = pageBackground.toArgb()
            val constant = android.graphics.LinearGradient(0f, 0f, 1f, 0f, argb, argb,
                android.graphics.Shader.TileMode.CLAMP)
            Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = glassCourseShaderTransform(constant) }
        } else null
    }
    val glassFallbackEffects: com.sleepdown.backdrop.BackdropEffectScope.() -> Unit = remember(
        useSharedWallpaper, glassCourseBlurPx, unifiedLiquidEffectFrame, cardEffects, unifiedLiquidSurface
    ) {
        {
            val activeFrame = if (unifiedLiquidSurface) unifiedLiquidEffectFrame else cardEffects
            if (!useSharedWallpaper && glassCourseBlurPx > 0f) blur(glassCourseBlurPx)
            val lensHeightPx = activeFrame.lensHeight?.toPx() ?: 0f
            val lensAmountPx = activeFrame.lensAmount?.toPx() ?: 0f
            if (lensHeightPx > 0f && lensAmountPx > 0f) {
                lens(lensHeightPx, lensAmountPx, depthEffect = activeFrame.depthEffect,
                    chromaticAberration = activeFrame.chromaticAberration)
            }
            colorFilter(GlassCourseOverlayFilter)
            colorFilter(GlassCourseLuminosityFilter)
        }
    }
    val sharedContourSource = preparedWallpaper ?: wallpaper
    val sharedContour = drawCourseContour && sharedContourSource != null
    val fallbackContour = if (drawCourseContour && !sharedContour && Build.VERSION.SDK_INT >= 33) {
        remember { CouiContour(style = CouiContourStyle.LauncherFolder) }
    } else null
    val contourPaint = if (drawCourseContour) remember { Paint(Paint.ANTI_ALIAS_FLAG) } else null
    val contourModifier = if (drawCourseContour && contourPaint != null && Build.VERSION.SDK_INT >= 33) {
        Modifier.drawWithCache {
            val corners = glassCardMaterialCorners(shape, size, this, layoutDirection)
            val painter = if (sharedContour && corners != null) {
                sharedContourSource?.contourPrograms?.forGeometry(size, this.density, corners.radius, corners.weight)
            } else fallbackContour
            if (corners != null && painter != null) {
                contourPaint.shader = painter.shader(
                    size, this.density, corners.radius, corners.weight,
                    Color.Transparent, 0.1f, 0.35f, 1f, lineWidthPx = 2.5f * this.density
                )
            }
            onDrawWithContent {
                drawContent()
                if (corners != null && painter != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, contourPaint)
                }
            }
        }
    } else Modifier
    val samplingKey = LocalBackdropRecordKey.current
    val causticNeedsLiveBackdrop = drawCourseCaustic && preparedWallpaper?.hasStaticBitmap != true
    val causticCouiBackdrop = if (causticNeedsLiveBackdrop && localBackdrop != null) {
        rememberCouiGlassBackdrop(localBackdrop)
    } else null
    val causticModifier = if (drawCourseCaustic && Build.VERSION.SDK_INT >= 34) {
        val projection = remember(courseColor, density.density) {
            val fabShadow = CouiFabDefaults.shadow(courseColor, density.density, contourGlowEnabled = true)
            val side = with(density) { 2.dp.toPx() }
            val bottom = with(density) { 7.5.dp.toPx() }
            fabShadow.copy(layout = Rect(-side, fabShadow.layout.top, side, bottom))
        }
        val cornerRadius: (Size) -> Float? = { size ->
            glassCardMaterialCorners(shape, size, density, layoutDirection)?.radius
        }
        val causticPrograms = preparedWallpaper?.takeIf { it.hasStaticBitmap }?.causticPrograms
        if (preparedWallpaper?.hasStaticBitmap == true && causticPrograms != null) {
            Modifier.drawCouiCaustic(
                sample = { coordinates, padding ->
                    preparedWallpaper.textureRenderer?.shader(
                        preparedWallpaper, coordinates, 0f, Offset(-padding, -padding)
                    )
                },
                redraw = samplingKey,
                cornerRadius = cornerRadius,
                shadow = projection,
                programs = causticPrograms
            )
        } else if (causticCouiBackdrop != null) {
            Modifier.drawCouiCaustic(
                backdrop = causticCouiBackdrop,
                cornerRadius = cornerRadius,
                shadow = projection,
                sampleScale = if (preparedWallpaper != null) 0.5f else 1f
            )
        } else Modifier
    } else Modifier
    // Retain the actual surface callback so unrelated recompositions do not invalidate sampled draws.
    val liquidSurfaceDraw: DrawScope.() -> Unit = remember(
        baseColor,
        glassTintSpec.alpha,
        glassTintSpec.topTintFloor,
        glassTintSpec.translucentOverBackdrop,
        expandedOutlineLight,
        lightCardBacking,
        tintHeightPx
    ) {
        fun tintBrush(height: Float) = bottomLitGlassTintBrush(
            baseColor.copy(alpha = glassTintSpec.alpha),
            height,
            topTintFloor = glassTintSpec.topTintFloor,
            expanded = expandedOutlineLight,
            colorTransform = if (glassTintSpec.translucentOverBackdrop) { it -> it } else ::tintOnBacking,
        )
        var cachedHeight = Float.POSITIVE_INFINITY
        var cachedBrush = tintBrush(cachedHeight)
        val draw: DrawScope.() -> Unit = {
            val rawHeight = tintHeightPx?.invoke()?.coerceIn(1f, size.height.coerceAtLeast(1f))
                ?: Float.POSITIVE_INFINITY
            val height = if (rawHeight.isFinite()) rawHeight.roundToInt().toFloat().coerceAtLeast(1f) else rawHeight
            if (cachedHeight != height) {
                cachedHeight = height
                cachedBrush = tintBrush(height)
            }
            drawRect(cachedBrush)
        }
        draw
    }
    val stableCardShape: () -> Shape = remember(shape) { { shape } }
    val stableMaterialEnabled: () -> Boolean = remember(drawMaterialNodes) { { drawMaterialNodes } }
    val stableMaterialBounds: () -> Rect? = remember(morphAllocation) { { morphAllocation?.localBounds() } }
    val cardSpotlightRadiusPx = followLightRadius?.let { with(density) { it.toPx() } }
    val (cardSpotlightInput, drawCardSpotlight) = rememberCouiSpotlight(
        interactive = renderSurface && followTouch && nativeEdgeEffects && !superPerformance,
        preset = SpotlightPreset.OpaqueMedium2,
        dark = dark,
        intensity = if (dark) 0.15f else 1f,
        color = null,
        startRadius = cardSpotlightRadiusPx?.times(0.2f),
        endRadius = cardSpotlightRadiusPx,
        scaleRadiusToBounds = cardSpotlightRadiusPx == null,
        externalTouch = externalTouch?.let { provider ->
            {
                val touch = provider()
                CouiSpotlightTouch(touch.position, touch.pressed)
            }
        },
        cancelOnConsumedMove = true,
    )
    val cardModifier = statusModifier.onGloballyPositioned {
        textCardCoordinates[0] = it
        textCardReady = true
    }
        .then(if (drawCardSpotlight != null) Modifier.drawWithCache {
            val lightClip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            onDrawWithContent {
                drawContent()
                clipPath(lightClip) { drawCardSpotlight.invoke(this) }
            }
        } else Modifier)
        .then(cardSpotlightInput)
        .then(
            if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
        )
    Box(modifier = cardModifier) {
        // Only sampled blur/lens is suspended. Tint and full-resolution decoration stay intact.
        val surfaceContent: @Composable BoxScope.() -> Unit = {
            if (causticModifier != Modifier) {
                Box(Modifier.matchParentSize().then(causticModifier))
            }
            val surfaceModifier = if (!renderSurface) {
                Modifier
            } else if (Build.VERSION.SDK_INT >= 33 && useGlass && preparedWallpaper?.supportsTexture == true &&
                morphAllocation == null && surfaceBackdrop == null) {
                Modifier.matchParentSize().courseTexture(
                    source = preparedWallpaper,
                    shape = stableCardShape,
                    frame = unifiedLiquidEffectFrame,
                    shaderTransform = glassCourseShaderTransform,
                    enabled = stableMaterialEnabled,
                    onSurface = liquidSurfaceDraw,
                    radiusPx = glassCourseBlurPx,
                    brightness = 1f,
                )
            } else if (useGlass) {
                Modifier
                    .matchParentSize()
                    .sleepDownGlassSurface(
                        backdrop = requireNotNull(sampledSource),
                        descriptor = liquidDescriptor,
                        material = tokens,
                        shape = stableCardShape,
                        effectFrame = if (unifiedLiquidSurface) unifiedLiquidEffectFrame else cardEffects,
                        effectInputKey = (if (unifiedLiquidSurface) unifiedLiquidEffectFrame.materialEffectsOnly() else cardEffects) to glassCourseBlurPx,
                        effectsOverride = glassFallbackEffects,
                        backdropViewport = backdropViewport.takeIf { morphAllocation == null },
                        backdropSampleScale = if (morphAllocation == null) editorSampleScale else 1f,
                        cacheDecorations = morphAllocation == null,
                        placementLayer = morphAllocation != null,
                        renderEnabled = stableMaterialEnabled,
                        renderBounds = stableMaterialBounds,
                        allocationPaddingPx = morphAllocation?.paddingPx,
                        darkOverride = dark,
                        onDrawSurface = if (unifiedLiquidSurface) liquidSurfaceDraw else null
                    )
            } else if (Build.VERSION.SDK_INT >= 33 && simpleBlurBackdrop != null && preparedWallpaper?.supportsTexture == true &&
                morphAllocation == null && surfaceBackdrop == null) {
                Modifier.matchParentSize().courseTexture(
                    source = preparedWallpaper, shape = stableCardShape, enabled = stableMaterialEnabled,
                )
            } else if (simpleBlurBackdrop != null) {
                // Non-liquid mode still samples the content behind the course card, but
                // deliberately omits lens/refraction/vibrancy.  This is a cheap Gaussian
                // material rather than falling all the way back to an opaque rectangle.
                Modifier
                    .matchParentSize()
                    .sleepDownGlassSurface(
                        backdrop = sharedWallpaper ?: simpleBlurBackdrop,
                        descriptor = simpleDescriptor,
                        material = simpleMaterial,
                        renderEnabled = stableMaterialEnabled,
                        placementLayer = false,
                        shape = stableCardShape,
                        effectFrame = GlassEffectFrame(blur = if (useSharedWallpaper) null else simpleBlurValue.dp)
                    )
            } else if (noWallpaperCourseSurface) {
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .drawBehind {
                        val backing = noWallpaperBackingPaint
                        if (backing != null) {
                            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, backing)
                        } else {
                            drawRect(pageBackground)
                        }
                        liquidSurfaceDraw()
                    }
            } else {
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .drawBehind {
                        val liveAlpha = previewState?.cardAlpha ?: config.cardAlpha
                        val alpha = liveAlpha.coerceIn(0f, 1f)
                        val tintAlpha = when {
                            !hasWallpaper -> courseTintAlpha(alpha.coerceAtLeast(FlatCourseCardMinimumAlpha))
                            !config.courseCardGlassEnabled && !config.courseCardGaussianBlurEnabled -> alpha.coerceAtLeast(0.35f)
                            else -> alpha.coerceAtLeast(0.86f)
                        }
                        drawRect(tintOnBacking(baseColor.copy(alpha = tintAlpha)))
                    }
            }
            Box(
                surfaceModifier
                    .then(if ((unifiedLiquidSurface || noWallpaperCourseSurface) && drawCourseContour) contourModifier else Modifier)
                    .then(if (unifiedLiquidSurface && useLegacyHighlight) presetHighlight else Modifier)
            )
            if (useGlass && !unifiedLiquidSurface) {
                Box(
                    Modifier
                        .matchParentSize()
                        .sleepDownGlassSurface(
                            backdrop = glassBackdrop,
                            descriptor = liquidDescriptor,
                            material = tokens,
                            shape = { shape },
                            effectFrame = GlassEffectFrame(blur = null),
                            cacheDecorations = morphAllocation == null,
                            placementLayer = morphAllocation != null,
                            renderEnabled = { viewportMaterialVisible },
                            renderBounds = { morphAllocation?.localBounds() },
                            allocationPaddingPx = morphAllocation?.paddingPx,
                            sampleBackdrop = false,
                            effectsOverride = {},
                            onDrawSurface = liquidSurfaceDraw
                        )
                        .then(if (drawCourseContour) contourModifier else Modifier)
                        .then(if (useLegacyHighlight) presetHighlight else Modifier)
                )
            } else if (simpleBlurBackdrop != null) {
                Box(
                    Modifier.matchParentSize().sleepDownGlassSurface(
                        backdrop = simpleBlurBackdrop,
                        descriptor = simpleDescriptor,
                        material = simpleMaterial,
                        shape = { shape },
                        effectFrame = GlassEffectFrame(
                            blur = null,
                            highlight = GlassHighlightFrame(style = GlassHighlightStyle.Default, alpha = 0.10f),
                            shadowAlpha = 0.12f,
                            innerShadow = GlassInnerShadowFrame(radius = 3.dp, alpha = 0.08f)
                        ),
                        sampleBackdrop = false,
                        cacheDecorations = true,
                        placementLayer = false,
                        renderEnabled = { viewportMaterialVisible },
                        onDrawSurface = {
                            drawRect(baseColor.copy(alpha = courseSimpleBlurTintAlpha(
                                previewState?.cardAlpha ?: config.cardAlpha, quality, hasWallpaper
                            )))
                        }
                    )
                )
            }
        }
        if (surfaceBackdrop != null) {
            // Record the shell alone; the editor body and header are later siblings.
            Box(Modifier.matchParentSize().glassBackdropProducer(surfaceBackdrop), content = surfaceContent)
        } else {
            surfaceContent()
        }
        CompositionLocalProvider(LocalCourseTextBackground provides textBackground) { content() }
    }
}
