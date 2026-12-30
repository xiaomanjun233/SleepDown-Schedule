package com.xiaomanjun.sleepdownschedule.glass.ui

import android.os.Build
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.BackdropEffectScope
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.effects.effect
import com.sleepdown.backdrop.effects.runtimeShaderEffect
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.progressiveBlurShaderSource
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownPlainGlassSurface
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.itos.coui.effect.CouiGradientDirection
import com.itos.coui.effect.drawCouiGradientBackdrop

// On devices without the native operator, Chromium retains blur + alpha-mask composition.
internal val LocalLegacyProgressiveBlur = staticCompositionLocalOf { false }

typealias ProgressiveBlurDirection = com.xiaomanjun.sleepdownschedule.glass.ProgressiveBlurDirection

@Composable
fun ProgressiveBackdropBlur(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    tintColor: Color,
    height: Dp,
    blurRadius: Dp = 12.dp,
    tintIntensity: Float = 0.18f,
    domain: GlassBackdropDomain = GlassBackdropDomain.Content,
    direction: ProgressiveBlurDirection = ProgressiveBlurDirection.TopToBottom,
    topMaskFadeStart: Float = 0.45f,
    topMaskFadeEnd: Float = 1f,
    topTintFadeStart: Float = 0.35f,
    topTintFadeEnd: Float = 1f,
    radiusFadeStart: Float = 0f,
    fallbackTintStops: List<Pair<Float, Color>>
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .progressiveBackdropBlur(
                backdrop = backdrop,
                tintColor = tintColor,
                blurRadius = blurRadius,
                tintIntensity = tintIntensity,
                domain = domain,
                direction = direction,
                topMaskFadeStart = topMaskFadeStart,
                topMaskFadeEnd = topMaskFadeEnd,
                topTintFadeStart = topTintFadeStart,
                topTintFadeEnd = topTintFadeEnd,
                radiusFadeStart = radiusFadeStart,
                fallbackTintStops = fallbackTintStops
            )
    )
}

@Composable
fun Modifier.progressiveBackdropBlur(
    backdrop: Backdrop?,
    tintColor: Color,
    blurRadius: Dp = 12.dp,
    tintIntensity: Float = 0.18f,
    domain: GlassBackdropDomain = GlassBackdropDomain.Content,
    direction: ProgressiveBlurDirection = ProgressiveBlurDirection.TopToBottom,
    topMaskFadeStart: Float = 0.45f,
    topMaskFadeEnd: Float = 1f,
    topTintFadeStart: Float = 0.35f,
    topTintFadeEnd: Float = 1f,
    radiusFadeStart: Float = 0f,
    fallbackTintStops: List<Pair<Float, Color>>
): Modifier {
    // Performance tiers use a single Gaussian blur plus a gradient mask instead of
    // two-pass variable-radius progressive blur. Keep the same tint/fade inputs.
    val materialPolicy = com.xiaomanjun.sleepdownschedule.core.performance.effectiveAppMaterialPolicy()
    val useLegacyBlur = LocalLegacyProgressiveBlur.current || materialPolicy.simplifiedProgressiveBlur
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop != null && !materialPolicy.solidSurfacesOnly && !useLegacyBlur) {
        return couiProgressiveBackdropBlur(
            backdrop = backdrop,
            tintColor = tintColor,
            blurRadius = blurRadius,
            tintIntensity = tintIntensity,
            direction = direction,
            topMaskFadeStart = topMaskFadeStart,
            topMaskFadeEnd = topMaskFadeEnd,
            topTintFadeStart = topTintFadeStart,
            topTintFadeEnd = topTintFadeEnd,
            radiusFadeStart = radiusFadeStart,
        )
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop != null && !materialPolicy.solidSurfacesOnly) {
        val material = remember(blurRadius, tintIntensity) {
            // Pure progressive blur: strip the default highlight/shadow/inner-shadow decorations
            // so the gradient never adds a whitish/bright layer over the sampled content.
            GlassMaterialSpec.simpleBlur(blurRadius).copy(
                surfaceAlpha = tintIntensity.coerceIn(0f, 1f),
                borderAlpha = 0f,
                highlightAlpha = 0f,
                shadowAlpha = 0f,
                innerShadowAlpha = 0f
            )
        }
        val descriptor = rememberGlassSurfaceDescriptor(
            debugLabel = "ProgressiveBackdropBlur",
            domain = domain,
            materialRole = GlassMaterialRole.SimpleBlur,
            sceneKey = "progressive-backdrop-blur"
        )
        val blurShapeBlock: () -> Shape = remember { { RectangleShape } }
        val blurEffects: BackdropEffectScope.() -> Unit = remember(
            blurRadius, direction, tintColor, tintIntensity,
            topMaskFadeStart, topMaskFadeEnd, topTintFadeStart, topTintFadeEnd
        ) {
            {
                blur(blurRadius.toPx())
                runtimeShaderEffect(
                    "ProgressiveBackdropBlur_${direction.name}",
                    progressiveBlurShaderSource(direction),
                    "content"
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("contentOrigin", padding, padding)
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintIntensity", tintIntensity.coerceIn(0f, 1f))
                    setFloatUniform("maskFadeStart", topMaskFadeStart.coerceIn(0f, 1f))
                    setFloatUniform("maskFadeEnd", topMaskFadeEnd.coerceAtLeast(topMaskFadeStart + 0.01f))
                    setFloatUniform("tintFadeStart", topTintFadeStart.coerceIn(0f, 1f))
                    setFloatUniform("tintFadeEnd", topTintFadeEnd.coerceAtLeast(topTintFadeStart + 0.01f))
                }
            }
        }
        sleepDownPlainGlassSurface(
            usage = com.xiaomanjun.sleepdownschedule.core.performance.MaterialUsage.SCENE_BLUR,
            backdrop = backdrop,
            descriptor = descriptor,
            material = material,
            shape = blurShapeBlock,
            effects = blurEffects
        )
    } else {
        if (direction == ProgressiveBlurDirection.RailThreeWay) {
            return drawWithCache {
                val radius = maxOf(size.width, size.height * 0.58f)
                val brush = Brush.radialGradient(
                    *fallbackTintStops.toTypedArray(),
                    center = Offset(size.width, size.height / 2f),
                    radius = radius
                )
                onDrawBehind { drawRect(brush) }
            }
        }
        val brush = when (direction) {
            ProgressiveBlurDirection.TopToBottom -> Brush.verticalGradient(*fallbackTintStops.toTypedArray())
            ProgressiveBlurDirection.BottomToTop -> Brush.verticalGradient(
                *fallbackTintStops.map { (stop, color) -> 1f - stop to color }.reversed().toTypedArray()
            )
            ProgressiveBlurDirection.LeftToRight -> Brush.horizontalGradient(*fallbackTintStops.toTypedArray())
            ProgressiveBlurDirection.RightToLeft -> Brush.horizontalGradient(
                *fallbackTintStops.map { (stop, color) -> 1f - stop to color }.reversed().toTypedArray()
            )
            ProgressiveBlurDirection.RailThreeWay -> error("Handled above")
        }
        background(brush)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.couiProgressiveBackdropBlur(
    backdrop: Backdrop,
    tintColor: Color,
    blurRadius: Dp,
    tintIntensity: Float,
    direction: ProgressiveBlurDirection,
    topMaskFadeStart: Float,
    topMaskFadeEnd: Float,
    topTintFadeStart: Float,
    topTintFadeEnd: Float,
    radiusFadeStart: Float,
): Modifier {
    val source = rememberCouiGlassBackdrop(backdrop)
    val radiusPx = with(LocalDensity.current) { blurRadius.toPx() }
    val axis = when (direction) {
        ProgressiveBlurDirection.TopToBottom -> CouiGradientDirection.TopToBottom
        ProgressiveBlurDirection.BottomToTop -> CouiGradientDirection.BottomToTop
        ProgressiveBlurDirection.LeftToRight, ProgressiveBlurDirection.RailThreeWay -> CouiGradientDirection.RightToLeft
        ProgressiveBlurDirection.RightToLeft -> CouiGradientDirection.LeftToRight
    }
    val mask = remember(direction, tintColor, tintIntensity, topMaskFadeStart, topMaskFadeEnd,
        topTintFadeStart, topTintFadeEnd) {
        RuntimeShader(progressiveBlurShaderSource(direction)).apply {
            setColorUniform("tint", tintColor.toArgb())
            setFloatUniform("tintIntensity", tintIntensity.coerceIn(0f, 1f))
            if (direction != ProgressiveBlurDirection.BottomToTop) {
                setFloatUniform("maskFadeStart", topMaskFadeStart.coerceIn(0f, 1f))
                setFloatUniform("maskFadeEnd", topMaskFadeEnd.coerceAtLeast(topMaskFadeStart + .01f))
                setFloatUniform("tintFadeStart", topTintFadeStart.coerceIn(0f, 1f))
                setFloatUniform("tintFadeEnd", topTintFadeEnd.coerceAtLeast(topTintFadeStart + .01f))
            }
        }
    }
    val effects: com.itos.coui.backdrop.CouiBackdropEffectScope.() -> Unit = remember(mask) {
        var previousSize = Size.Unspecified
        var previousPadding = Float.NaN
        var effect: androidx.compose.ui.graphics.RenderEffect? = null
        val applyMask: com.itos.coui.backdrop.CouiBackdropEffectScope.() -> Unit = {
            if (size != previousSize || padding != previousPadding) {
                previousSize = size
                previousPadding = padding
                mask.setFloatUniform("size", size.width, size.height)
                mask.setFloatUniform("contentOrigin", padding, padding)
                effect = RenderEffect.createRuntimeShaderEffect(mask, "content").asComposeRenderEffect()
            }
            renderEffect = effect
        }
        applyMask
    }
    // AppBarBlurHelper and the Kit toolbar use the stock speed of 3. Keep the host mask
    // and its explicit full-blur region below the weekday header.
    return drawCouiGradientBackdrop(source, fadeHeightPx = 0f, referenceBlurRadiusPx = radiusPx,
        gradientSpeed = 3f, direction = axis, fullBlurFraction = radiusFadeStart, effects = effects)
}
