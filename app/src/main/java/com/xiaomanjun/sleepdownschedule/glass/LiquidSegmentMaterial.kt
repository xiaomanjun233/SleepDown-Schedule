package com.xiaomanjun.sleepdownschedule.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.itos.coui.shape.CouiCapsuleShape
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome

/** The shared segment rail supplies bounds and press deformation; this is drawing only. */
@Composable
internal fun liquidSegmentMaterial(backdrop: Backdrop, dark: Boolean,
    indicator: Boolean, highContrast: Boolean): Modifier {
    val shape = rememberRoundedMaterialShape(CouiCapsuleShape, 999.dp)
    val tint = remember(dark, indicator, highContrast) {
        when {
            indicator && dark -> Color.White.copy(alpha = 0x28 / 255f)
            indicator -> Color.White.copy(alpha = 0xEC / 255f)
            highContrast -> (if (dark) LiquidChrome.darkTint else Color.White).copy(alpha = 0.62f)
            dark -> LiquidChrome.fill(light = false)
            else -> Color(0x0E000000).compositeOver(LiquidChrome.fill(light = true))
        }
    }
    val material = remember(indicator, highContrast, dark, tint) {
        GlassMaterialSpec(
            role = GlassMaterialRole.Control,
            blur = if (indicator) 0.dp else if (highContrast) 7.dp else LiquidChrome.blur,
            lensHeight = if (indicator) LiquidChrome.dockIndicatorLensHeight else LiquidChrome.lensHeight,
            lensAmount = if (indicator) LiquidChrome.dockIndicatorLensAmount else LiquidChrome.lensAmount,
            surfaceAlpha = tint.alpha,
            borderAlpha = 0f,
            highlightAlpha = 0f,
            shadowAlpha = if (indicator) 0.05f else 0f,
            innerShadowAlpha = if (indicator) 0.08f else 0f,
            chromaticAberration = false,
            useVibrancy = false,
            materialTier = if (indicator) GlassMaterialTier.None else GlassMaterialTier.Control,
            tint = tint,
            rim = if (indicator) GlassRimSpec.control(dark) else GlassRimSpec.container(dark)
        )
    }
    val descriptor = rememberGlassSurfaceDescriptor(if (indicator) "SegmentIndicator" else "SegmentShell",
        GlassBackdropDomain.ChromeCombined, material.role)
    return Modifier.sleepDownGlassSurface(backdrop, descriptor, material, { shape },
        GlassEffectFrame(blur = material.blur, lensHeight = material.lensHeight, lensAmount = material.lensAmount,
            useVibrancy = false, chromaticAberration = false),
        fallbackColor = tint, darkOverride = dark)
}
