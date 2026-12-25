package com.xiaomanjun.sleepdownschedule.ui.festive

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveVectorGraphic
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveVectorLayer
import kotlin.math.cos
import kotlin.math.sin

private data class CompiledVectorLayer(
    val spec: FestiveVectorLayer,
    val path: Path,
)

/**
 * Renders a validated [FestiveVectorGraphic] with pre-compiled Compose [Path] instances.
 * Zero path parsing occurs on draw frames; malformed paths are skipped gracefully.
 */
@Composable
internal fun FestiveVectorCanvas(
    graphic: FestiveVectorGraphic,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val compiled = remember(graphic) {
        graphic.layers.mapNotNull { layer ->
            runCatching {
                val path = PathParser().parsePathString(layer.pathData).toPath()
                CompiledVectorLayer(layer, path)
            }.getOrNull()
        }
    }
    if (compiled.isEmpty()) return

    Canvas(modifier = modifier) {
        val vw = graphic.viewBoxWidth.coerceAtLeast(1f)
        val vh = graphic.viewBoxHeight.coerceAtLeast(1f)
        val sx = size.width / vw
        val sy = size.height / vh
        withTransform({
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
        }) {
            for (item in compiled) {
                val layer = item.spec
                val fillStart = if (dark) (layer.fillDarkArgb ?: layer.fillLightArgb) else layer.fillLightArgb
                val fillEnd = if (dark) (layer.fillEndDarkArgb ?: layer.fillEndLightArgb) else layer.fillEndLightArgb
                val strokeColor = if (dark) (layer.strokeDarkArgb ?: layer.strokeLightArgb) else layer.strokeLightArgb
                val alpha = layer.alpha.coerceIn(0f, 1f)
                if (alpha <= 0.001f) continue

                if (fillStart != null && fillEnd != null) {
                    val rad = Math.toRadians(layer.gradientAngleDeg.toDouble())
                    val dx = cos(rad).toFloat() * vw * 0.5f
                    val dy = sin(rad).toFloat() * vh * 0.5f
                    val cx = vw * 0.5f
                    val cy = vh * 0.5f
                    val brush = Brush.linearGradient(
                        colors = listOf(Color(fillStart), Color(fillEnd)),
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy),
                    )
                    drawPath(path = item.path, brush = brush, alpha = alpha)
                } else if (fillStart != null) {
                    drawPath(path = item.path, color = Color(fillStart), alpha = alpha)
                }

                if (strokeColor != null && layer.strokeWidth > 0f) {
                    drawPath(
                        path = item.path,
                        color = Color(strokeColor),
                        alpha = alpha,
                        style = Stroke(
                            width = layer.strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
