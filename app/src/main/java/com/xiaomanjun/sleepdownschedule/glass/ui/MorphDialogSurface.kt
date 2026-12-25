package com.xiaomanjun.sleepdownschedule.glass.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.highlight.Highlight
import com.sleepdown.backdrop.highlight.drawHighlight
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface

/** Exported surface of an enclosing frosted overlay so inner controls sample their own layer. */
internal val LocalOverlaySurfaceBackdrop = compositionLocalOf<Backdrop?> { null }

/** Full-resolution tint and rim, drawn after the sampled Gaussian material. */
internal fun Modifier.morphDialogTint(
    shape: Shape,
    surfaceColor: Color,
    bottomLitTint: Boolean = false,
    drawLegacyHighlight: Boolean = true
): Modifier = clip(shape)
    .then(if (drawLegacyHighlight) Modifier.drawHighlight(shape = { shape }, highlight = { Highlight.Default.copy(alpha = 0.32f) }) else Modifier)
    .drawWithCache {
        val tintBrush = if (bottomLitTint) {
            bottomLitGlassTintBrush(surfaceColor, size.height, expanded = true)
        } else null
        onDrawWithContent {
            if (tintBrush != null) drawRect(tintBrush) else drawRect(surfaceColor)
            drawContent()
        }
    }

/** One half-resolution Gaussian pass; foreground, tint and rim retain their native resolution. */
@Composable
internal fun Modifier.morphDialogMaterial(
    backdrop: Backdrop?,
    shape: Shape,
    surfaceColor: Color,
    bottomLitTint: Boolean = false,
    blurRadius: Dp = 12.dp,
    domain: GlassBackdropDomain = GlassBackdropDomain.Content,
    renderEnabled: () -> Boolean = { true },
    lensHeight: Dp = 0.dp,
    lensAmount: Dp = 0.dp,
    darkOverride: Boolean? = null,
    containerOptics: Boolean = false
): Modifier {
    val dark = darkOverride ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val useContainerOptics = containerOptics && backdrop != null &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectivePolicy.denseMaterials
    if (useContainerOptics) {
        val descriptor = rememberGlassSurfaceDescriptor("MorphDialogContainer", domain, GlassMaterialRole.Dialog)
        val material = remember(blurRadius, lensHeight, lensAmount, surfaceColor, dark) {
            GlassMaterialSpec(
                role = GlassMaterialRole.Dialog,
                blur = blurRadius,
                lensHeight = lensHeight,
                lensAmount = lensAmount,
                surfaceAlpha = surfaceColor.alpha,
                borderAlpha = 0f,
                highlightAlpha = 0f,
                shadowAlpha = 0f,
                innerShadowAlpha = 0f,
                chromaticAberration = false,
                depthEffect = false,
                useVibrancy = false,
                materialTier = GlassMaterialTier.Control,
                tint = surfaceColor,
                rim = GlassRimSpec.control(dark).copy(topRatio = LiquidChrome.overlayRimTopRatio)
            )
        }
        val effects = remember(blurRadius, lensHeight, lensAmount) {
            GlassEffectFrame(blur = blurRadius, lensHeight = lensHeight, lensAmount = lensAmount, useVibrancy = false)
        }
        return sleepDownGlassSurface(
            backdrop = requireNotNull(backdrop),
            descriptor = descriptor,
            material = material,
            shape = { shape },
            effectFrame = effects,
            backdropSampleScale = 0.5f,
            placementLayer = false,
            renderEnabled = renderEnabled,
            fallbackColor = surfaceColor,
            darkOverride = dark,
            onDrawSurface = if (bottomLitTint) ({ drawBottomLitGlassTint(surfaceColor, expanded = true) }) else null
        )
    }
    val sampled = if (backdrop != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectivePolicy.denseMaterials) {
        val descriptor = rememberGlassSurfaceDescriptor("MorphDialogGaussian", domain, GlassMaterialRole.SimpleBlur)
        val material = remember(blurRadius) { GlassMaterialSpec.simpleBlur(blurRadius) }
        val effects = remember(blurRadius) { GlassEffectFrame(blur = blurRadius) }
        sleepDownGlassSurface(backdrop, descriptor, material, shape = { shape }, effectFrame = effects,
            backdropSampleScale = 0.5f, placementLayer = false, renderEnabled = renderEnabled, darkOverride = dark)
    } else this
    return sampled.morphDialogTint(shape, surfaceColor, bottomLitTint, drawLegacyHighlight = !containerOptics)
}

/** The shell samples only its preceding scene; the exported producer never includes form content. */
@Composable
internal fun MorphDialogSurface(
    surfaceColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    surfaceBackdrop: LayerBackdrop? = null,
    bottomLitTint: Boolean = false,
    surfaceAlpha: () -> Float = { 1f },
    backdrop: Backdrop? = null,
    blurRadius: Dp = 12.dp,
    lensHeight: Dp = 0.dp,
    lensAmount: Dp = 0.dp,
    darkOverride: Boolean? = null,
    containerOptics: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Box(modifier.clip(shape)) {
        CompositionLocalProvider(com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen provides { false }) {
            Box(Modifier.matchParentSize()
                .graphicsLayer { alpha = surfaceAlpha() }
                .then(if (surfaceBackdrop != null) Modifier.glassBackdropProducer(surfaceBackdrop) else Modifier)
                .morphDialogMaterial(
                    backdrop, shape, surfaceColor, bottomLitTint, blurRadius,
                    renderEnabled = { surfaceAlpha() > 0.001f },
                    lensHeight = lensHeight,
                    lensAmount = lensAmount,
                    darkOverride = darkOverride,
                    containerOptics = containerOptics
                ))
        }
        content()
    }
}
