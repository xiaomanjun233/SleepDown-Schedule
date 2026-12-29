package com.xiaomanjun.sleepdownschedule.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.shadow.InnerShadow as BackdropInnerShadow
import com.sleepdown.backdrop.shadow.Shadow as BackdropShadow

/** Wallpaper controls share Compose's masks for the default glass shadow recipes. */
internal fun Modifier.wallpaperGlassShadows(
    shape: () -> Shape,
    outerAlpha: () -> Float,
    innerRadius: () -> Dp?,
    innerAlpha: () -> Float,
    enabled: () -> Boolean,
): Modifier = drawWithCache {
    val controlShape = shape()
    val outline = Path().apply {
        addOutline(controlShape.createOutline(size, layoutDirection, this@drawWithCache))
    }
    val shadowContext = obtainShadowContext()
    val outer = BackdropShadow.Default
    val outerPainter = shadowContext.createDropShadowPainter(
        controlShape,
        Shadow(radius = outer.radius, offset = outer.offset, color = outer.color)
    )
    val innerPainter = innerRadius()?.takeIf { it > 0.dp }?.let { radius ->
        val inner = BackdropInnerShadow(radius = radius)
        shadowContext.createInnerShadowPainter(
            controlShape,
            Shadow(radius = inner.radius, offset = inner.offset, color = inner.color)
        )
    }
    onDrawWithContent {
        val drawShadows = enabled()
        if (drawShadows) {
            val alpha = outerAlpha().coerceIn(0f, 1f)
            if (alpha > 0f) clipPath(outline, ClipOp.Difference) {
                with(outerPainter) { draw(size, alpha = alpha) }
            }
        }
        drawContent()
        if (drawShadows && innerPainter != null) {
            val alpha = innerAlpha().coerceIn(0f, 1f)
            if (alpha > 0f) with(innerPainter) { draw(size, alpha = alpha) }
        }
    }
}
