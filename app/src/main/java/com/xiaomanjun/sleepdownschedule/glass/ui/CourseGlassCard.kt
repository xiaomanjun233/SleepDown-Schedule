package com.xiaomanjun.sleepdownschedule.glass.ui

import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.LiquidCourseCardBlurMax
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.SimpleCourseCardBlurMax
import com.xiaomanjun.sleepdownschedule.core.performance.LocalGlassQuality
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalCourseTextBackground
import com.xiaomanjun.sleepdownschedule.courseCardBlurMaximum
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
import com.xiaomanjun.sleepdownschedule.backdrop.courseTexture
import com.xiaomanjun.sleepdownschedule.backdrop.CourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.glass.decorationOnly
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.materialEffectsOnly
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface

internal const val FlatCourseCardMinimumAlpha = 0.35f
internal const val LiquidCourseCardSurfaceDimAlpha = 0.16f
// Compress bright wallpaper towards neutral grey without the soot of a black scrim.
internal val LiquidCourseCardSurfaceTone = Color(0xFF626A6D)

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
    // Match Nexio's blur -> lens base; SleepDown tint, outline light and shadows follow it.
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
    val clickInteractionSource = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    val tokens = GlassTokens.courseCard(blurOverride ?: config.courseCardBlur)
    val lightGlass = glassUsesLightStyle(config)
    val liveLiquidBlur = blurOverride ?: previewState?.cardBlur ?: config.courseCardBlur
    val performanceMaterial = materialPolicy.level == com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.PERFORMANCE
    val liveRefractionStrength = previewState?.cardRefractionStrength
        ?: config.courseCardRefractionStrength
    val outlineLightEnabled = muted || (config.courseCardGlassEnabled &&
        config.courseCardOutlineLightEnabled &&
        config.hasAnyWallpaper())
    val liquidEffectFrame = courseCardGlassEffectFrame(
        tokens = tokens,
        liveBlur = liveLiquidBlur,
        quality = quality,
        hasWallpaper = hasWallpaper,
        refractionStrength = if (performanceMaterial) 0f else liveRefractionStrength
    ).let { frame ->
        if (performanceMaterial) frame.copy(highlight = null, shadowAlpha = null, innerShadow = null) else frame
    }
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
    val textSurfaceAlpha = when {
        !hasWallpaper -> courseTintAlpha(liveCardAlpha.coerceAtLeast(FlatCourseCardMinimumAlpha))
        useGlass -> courseGlassTintAlpha(if (outlineLightEnabled) 0.75f else liveCardAlpha, quality, hasWallpaper) *
            courseCardBrightnessAttenuation(config.wallpaperBrightness, outlineLightEnabled)
        simpleBlurBackdrop != null -> courseSimpleBlurTintAlpha(liveCardAlpha, quality, hasWallpaper)
        !config.courseCardGlassEnabled && !config.courseCardGaussianBlurEnabled ->
            liveCardAlpha.coerceAtLeast(if (hasWallpaper) 0.35f else 0.92f)
        else -> liveCardAlpha.coerceAtLeast(0.86f)
    }
    val textBackground = rememberCourseTextBackground(
        base = baseColor, tintAlpha = textSurfaceAlpha,
        blurred = useGlass || simpleBlurBackdrop != null,
        blurPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            (if (useGlass) liquidEffectFrame.blur ?: 0.dp else simpleBlurValue.dp).toPx()
        },
        outline = useGlass && outlineLightEnabled, expanded = expandedOutlineLight,
        flatBackground = pageBackground.takeUnless { hasWallpaper },
        ready = textCardReady, cardBounds = textCardBounds,
        surfaceDimAlpha = if (useGlass) LiquidCourseCardSurfaceDimAlpha else 0f,
        flatAccentTintAlpha = textSurfaceAlpha.takeIf { readableFlatInk }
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
    // Course highlights use a fixed cached vector instead of the Kyant directional shader.
    val cardEffects = if (useSharedWallpaper) {
        liquidEffectFrame.materialEffectsOnly().copy(blur = null, useVibrancy = false)
    } else liquidEffectFrame.materialEffectsOnly()
    // Timetable shadows use Compose's cached drawing masks. The editor/morph compatibility
    // shell retains its existing allocation and decoration geometry.
    val drawCourseShadows = morphAllocation == null && surfaceBackdrop == null
    val decoratedFrame = if (drawCourseShadows) liquidEffectFrame.copy(shadowAlpha = null, innerShadow = null) else liquidEffectFrame
    val decorationEffectFrame = decoratedFrame.decorationOnly().copy(highlight = null)
    // At rest and during ordinary card motion, one draw node owns the sampled material,
    // tint and decorations. They then use the same measured size, outline and placement.
    // Exported morph surfaces keep their own decoration geometry.
    val unifiedLiquidSurface = useGlass && renderSurface && drawMaterialNodes
    val unifiedLiquidEffectFrame = if (useSharedWallpaper) {
        decoratedFrame.copy(blur = null, useVibrancy = false, highlight = null)
    } else decoratedFrame.copy(highlight = null)
    val presetHighlight = Modifier.presetCourseCardHighlight(
        shape = shape,
        alpha = if (performanceMaterial) 0.20f else (liquidEffectFrame.highlight?.alpha ?: 0f) *
            if (outlineLightEnabled && lightGlass) 0.55f else 1f,
        enabled = { viewportMaterialVisible },
        bounds = { morphAllocation?.localBounds() },
        strokeWidth = if (performanceMaterial) 0.8.dp else 0.5.dp
    )
    val configuredAlpha = config.cardAlpha
    val configuredBrightness = config.wallpaperBrightness
    // Like Nexio's CourseCard, retain the actual surface callback, not only a wrapper.
    // Replacing a callback stored in snapshot state invalidates the sampled draw even if
    // its pixels are identical, which otherwise repeats work on unrelated recompositions.
    val liquidSurfaceDraw: DrawScope.() -> Unit = remember(previewState, configuredAlpha,
        configuredBrightness, outlineLightEnabled, quality, hasWallpaper, baseColor,
        expandedOutlineLight, lightGlass, tintHeightPx) {
        var cachedTint = Color.Unspecified
        var cachedHeight = Float.NaN
        var cachedBrush: Brush? = null
        val draw: DrawScope.() -> Unit = {
        val liveAlpha = previewState?.cardAlpha ?: configuredAlpha
        val brightnessAttenuation = courseCardBrightnessAttenuation(
            configuredBrightness,
            outlineLightEnabled
        )
        val tintStrength = if (outlineLightEnabled) 0.75f else liveAlpha
        val tintAlpha = courseGlassTintAlpha(tintStrength, quality, hasWallpaper) *
            brightnessAttenuation
        val tint = baseColor.copy(alpha = tintAlpha)
        if (outlineLightEnabled) {
            val height = tintHeightPx?.invoke()?.coerceIn(1f, size.height.coerceAtLeast(1f)) ?: size.height
            if (cachedTint != tint || cachedHeight != height) {
                cachedTint = tint
                cachedHeight = height
                cachedBrush = bottomLitGlassTintBrush(tint, height, expanded = expandedOutlineLight,
                    colorTransform = { courseGlassSurfaceColor(it, lightGlass) })
            }
            drawRect(requireNotNull(cachedBrush))
        } else {
            drawRect(courseGlassSurfaceColor(tint, lightGlass))
        }
        // Darken the sampled surface and its tint together, before foreground and rim.
        // This stays in the existing draw callback: no readback, filter or offscreen layer.
        drawRect(LiquidCourseCardSurfaceTone.copy(alpha = LiquidCourseCardSurfaceDimAlpha))
        }
        draw
    }
    val stableCardShape: () -> Shape = remember(shape) { { shape } }
    val stableMaterialEnabled: () -> Boolean = remember(drawMaterialNodes) { { drawMaterialNodes } }
    val stableMaterialBounds: () -> Rect? = remember(morphAllocation) { { morphAllocation?.localBounds() } }
    val cardModifier = statusModifier.onGloballyPositioned {
        textCardCoordinates[0] = it
        textCardReady = true
    }
        .then(
            if (onClick == null) Modifier else Modifier
                .pointerInput(onClick) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        pressed = true
                        try {
                            waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        } finally {
                            pressed = false
                        }
                    }
                }
                .clickable(
                    interactionSource = clickInteractionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
        )
    Box(modifier = cardModifier) {
        // Only sampled blur/lens is suspended. Tint and full-resolution decoration stay intact.
        val surfaceContent: @Composable BoxScope.() -> Unit = {
            if (renderSurface && useGlass && drawCourseShadows) {
                liquidEffectFrame.shadowAlpha?.let { shadowAlpha ->
                    Box(Modifier.matchParentSize().courseGlassOuterShadow(shape, shadowAlpha) { viewportMaterialVisible })
                }
            }
            val surfaceModifier = if (!renderSurface) {
                Modifier
            } else if (Build.VERSION.SDK_INT >= 33 && useGlass && preparedWallpaper?.supportsTexture == true &&
                morphAllocation == null && surfaceBackdrop == null) {
                Modifier.matchParentSize().courseTexture(
                    source = preparedWallpaper,
                    shape = stableCardShape,
                    frame = unifiedLiquidEffectFrame,
                    enabled = stableMaterialEnabled,
                    onSurface = liquidSurfaceDraw,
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
                            effectInputKey = if (unifiedLiquidSurface) unifiedLiquidEffectFrame.materialEffectsOnly() else cardEffects,
                            backdropViewport = backdropViewport.takeIf { morphAllocation == null },
                            backdropSampleScale = if (surfaceBackdrop != null && morphAllocation == null) editorSampleScale else 1f,
                            cacheDecorations = morphAllocation == null,
                            placementLayer = morphAllocation != null,
                            renderEnabled = stableMaterialEnabled,
                            renderBounds = stableMaterialBounds,
                            allocationPaddingPx = morphAllocation?.paddingPx,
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
                    .then(if (unifiedLiquidSurface) presetHighlight else Modifier)
            )
            if (useGlass && !unifiedLiquidSurface) {
                // Shared/downsampled consumers own only the expensive sampled backdrop. Keep tint,
                // highlight, outer shadow and inner shadow at full resolution and per-card geometry.
                Box(
                    Modifier
                        .matchParentSize()
                        .sleepDownGlassSurface(
                            backdrop = glassBackdrop,
                            descriptor = liquidDescriptor,
                            material = tokens,
                            shape = { shape },
                            effectFrame = decorationEffectFrame,
                            cacheDecorations = morphAllocation == null,
                            placementLayer = morphAllocation != null,
                            renderEnabled = { viewportMaterialVisible },
                            renderBounds = { morphAllocation?.localBounds() },
                            allocationPaddingPx = morphAllocation?.paddingPx,
                            sampleBackdrop = false,
                            effectsOverride = {},
                            onDrawSurface = liquidSurfaceDraw
                        )
                        .then(presetHighlight)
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
            // Full-resolution additive inner light, independent of the sampled blur/lens. The base
            // tint fades toward the top while the brighter bottom light spreads with smooth falloff.
            if (renderSurface && useGlass && drawCourseShadows) {
                liquidEffectFrame.innerShadow?.let { shadow ->
                    Box(Modifier.matchParentSize().courseGlassInnerShadow(shape, shadow.radius, shadow.alpha) { viewportMaterialVisible })
                }
            }
            if (outlineLightEnabled && !performanceMaterial) {
                VerticalGlassAccentOverlay(
                    accentColor = baseColor,
                    shape = shape,
                    lightGlass = lightGlass,
                    intensity = (previewState?.cardAlpha ?: config.cardAlpha) *
                        courseCardBrightnessAttenuation(
                            config.wallpaperBrightness,
                            outlineLightEnabled = true
                        ),
                    expanded = expandedOutlineLight,
                    surroundingEdgeGlow = true,
                    morphAllocation = morphAllocation,
                    modifier = Modifier.matchParentSize()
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
        if (pressed) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(Color.Black.copy(alpha = 0.13f))
            )
        }
    }
}
