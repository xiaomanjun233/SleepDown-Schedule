package com.xiaomanjun.sleepdownschedule.ui.controls

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.glass.components.liquidButtonVisualTransform
import com.xiaomanjun.sleepdownschedule.glass.components.InteractiveHighlight
import com.sleepdown.backdrop.isRuntimeShaderSupported
import com.sleepdown.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

// Inputs compress gently on press. The glass and editable siblings must use the same transform.
private val InputPress = (-1.5).dp

@Composable
internal fun BoxScope.LiquidInputSurface(
    backdrop: Backdrop,
    highlight: InteractiveHighlight,
    dark: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = Capsule(),
    focused: Boolean = false,
    shadow: Shadow? = null,
) {
    // A fallback fill on a live surface would hide the sampled colours and disable the control blend.
    val fill = when {
        isRuntimeShaderSupported() -> Color.Unspecified
        dark -> Color(0xB3262626)
        else -> Color(0xB3F5F5F5)
    }
    LiquidButton(
        onClick = {}, clickTargetEnabled = false,
        backdrop = backdrop, shape = shape, modifier = Modifier.matchParentSize().then(modifier),
        height = Dp.Unspecified, contentPadding = PaddingValues(0.dp),
        surfaceColor = fill, shadowEnabled = shadow != null, shadowStyle = shadow,
        darkOverride = dark,
        highlightEnabled = !focused, sharedInteractiveHighlight = highlight, pressExpansion = InputPress,
        spotlightEnabled = false,
    ) {}
}

@Composable
internal fun Modifier.liquidInputForeground(
    highlight: InteractiveHighlight,
    dark: Boolean = false,
    shape: Shape = Capsule(),
    spotlightEnabled: Boolean = true,
): Modifier {
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = spotlightEnabled && !superPerformance,
        preset = SpotlightPreset.OpaqueMedium2,
        dark = dark,
        acceptsGesture = { size, offset ->
            highlight.acceptsGesture(
                androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()),
                offset
            )
        },
    )
    return liquidButtonVisualTransform(highlight, InputPress)
        .then(if (drawLight != null) Modifier.drawWithCache {
            val lightClip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            onDrawWithContent {
                drawContent()
                clipPath(lightClip) { drawLight.invoke(this) }
            }
        } else Modifier)
        .then(lightInput)
        .then(highlight.gestureModifier)
}
