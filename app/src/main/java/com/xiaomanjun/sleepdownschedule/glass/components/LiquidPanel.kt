// Based on Kyant0/AndroidLiquidGlass catalog components, Apache-2.0.
// Modified for SleepDown-Schedule.
package com.xiaomanjun.sleepdownschedule.glass.components

import com.xiaomanjun.sleepdownschedule.glass.ui.*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface

@Composable
fun LiquidPanel(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(28.dp),
    surfaceColor: Color = Color.Unspecified,
    blurRadius: Dp = LiquidChrome.overlayBlur,
    lensHeight: Dp = LiquidChrome.overlayLensHeight,
    lensAmount: Dp = LiquidChrome.overlayLensAmount,
    darkOverride: Boolean? = null,
    rimTopRatio: Float = LiquidChrome.overlayRimTopRatio,
    shadowStyle: Shadow? = null,
    morphAllocation: com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation? = null,
    backdropSampleScale: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val darkTheme = darkOverride ?: (MaterialTheme.colorScheme.background.luminance() < .5f)
    val resolvedTint = if (surfaceColor != Color.Unspecified) surfaceColor else LiquidChrome.overlayTint(darkTheme)
    val resolvedShadow = shadowStyle ?: LiquidChrome.overlayShadow(darkTheme)
    val material = remember(blurRadius, lensHeight, lensAmount, resolvedTint, darkTheme, rimTopRatio) {
        GlassMaterialSpec(
            role = GlassMaterialRole.Dialog,
            blur = blurRadius,
            lensHeight = lensHeight,
            lensAmount = lensAmount,
            surfaceAlpha = resolvedTint.alpha,
            borderAlpha = 0f,
            highlightAlpha = 0f,
            shadowAlpha = resolvedShadow.color.alpha,
            innerShadowAlpha = 0f,
            chromaticAberration = false,
            depthEffect = false,
            useVibrancy = false,
            materialTier = GlassMaterialTier.Control,
            tint = resolvedTint,
            rim = GlassRimSpec.control(darkTheme).copy(topRatio = rimTopRatio)
        )
    }
    val descriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidPanel",
        domain = GlassBackdropDomain.DialogBridge,
        materialRole = GlassMaterialRole.Dialog,
        sceneKey = "liquid-panel"
    )
    Box(
        modifier.sleepDownGlassSurface(
            backdrop = backdrop,
            descriptor = descriptor,
            material = material,
            shape = { shape },
            renderBounds = { morphAllocation?.localBounds() },
            allocationPaddingPx = morphAllocation?.paddingPx,
            backdropSampleScale = if (morphAllocation == null) backdropSampleScale else 1f,
            cacheDecorations = morphAllocation == null,
            effectFrame = GlassEffectFrame(
                blur = blurRadius,
                lensHeight = lensHeight,
                lensAmount = lensAmount,
                useVibrancy = false,
                chromaticAberration = false,
                shadowAlpha = resolvedShadow.color.alpha
            ),
            shadowOverride = { resolvedShadow },
            fallbackColor = resolvedTint,
            darkOverride = darkTheme
        ),
        content = content
    )
}
