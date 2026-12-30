package com.xiaomanjun.sleepdownschedule.glass.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Animates the compact education import guide into its expanded instructions. */
@Stable
internal class EduImportGuideMotion {
    val drop = Animatable(0f)
    val spread = Animatable(0f)

    suspend fun animateTo(target: Float) = coroutineScope {
        launch { drop.animateTo(target, eduImportGuideBezierSpec(drop.value, target, true)) }
        launch { spread.animateTo(target, eduImportGuideBezierSpec(spread.value, target, false)) }
    }
}

private val EduImportGuideOpenEasing = CubicBezierEasing(0.18f, 0.76f, 0.20f, 1f)
private val EduImportGuideCloseEasing = CubicBezierEasing(0.34f, 0.02f, 0.30f, 1f)
private val EduImportGuideReboundEasing = CubicBezierEasing(0.22f, 0f, 0.28f, 1f)
private val EduImportGuideSettleEasing = CubicBezierEasing(0.20f, 0.72f, 0.26f, 1f)

/** Authored Bezier beats, not a platform/Compose spring simulation. */
private fun eduImportGuideBezierSpec(start: Float, target: Float, vertical: Boolean): FiniteAnimationSpec<Float> {
    val opening = target > start
    val duration = if (opening) { if (vertical) 640 else 580 } else 460
    val travel = target - start
    return keyframes {
        durationMillis = duration
        start at 0 using if (opening) EduImportGuideOpenEasing else EduImportGuideCloseEasing
        (target + travel * if (vertical) 0.025f else 0.016f) at (duration * 0.72f).roundToInt() using EduImportGuideReboundEasing
        (target - travel * 0.003f) at (duration * 0.91f).roundToInt() using EduImportGuideSettleEasing
        target at duration
    }
}

@Composable
internal fun rememberEduImportGuideMotion(): EduImportGuideMotion = remember { EduImportGuideMotion() }

/** Measure the *final* paragraph layout even when its revealing shell is only a few pixels wide. */
internal fun Modifier.fixedGuideContentSize(width: Dp, height: Dp): Modifier = layout { measurable, constraints ->
    val finalWidth = width.roundToPx().coerceAtLeast(1)
    val finalHeight = height.roundToPx().coerceAtLeast(1)
    val child = measurable.measure(Constraints.fixed(finalWidth, finalHeight))
    layout(constraints.constrainWidth(finalWidth), constraints.constrainHeight(finalHeight)) {
        child.place(0, 0)
    }
}

@Composable
internal fun EduImportGuideSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    shape: Shape,
    modifier: Modifier = Modifier,
    glow: Boolean = false,
    /** Collapsed island sits against the camera cutout: paint it flat black, never a gradient. */
    solidShade: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.then(if (glow) Modifier.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val edge = Brush.linearGradient(
                listOf(Color(0xFF81BDFF), Color(0xFFCCB2FF), Color(0xFF8FF4DC)),
                start = Offset(0f, size.height * 0.35f), end = Offset(size.width, size.height)
            )
            onDrawBehind {
                drawOutline(outline, edge, alpha = 0.06f, style = Stroke(14.dp.toPx()))
                drawOutline(outline, edge, alpha = 0.12f, style = Stroke(6.dp.toPx()))
                drawOutline(outline, edge, alpha = 0.46f, style = Stroke(1.dp.toPx()))
            }
        } else Modifier)
    ) {
        if (!solidShade) {
            GlassSurface(
                nativeMaterial = LocalNativeMaterialSurfaceRenderer.current != null,
                nativeDark = true,
                backdrop = backdrop,
                config = config,
                modifier = Modifier.matchParentSize(),
                shape = shape,
                baseSurfaceColorOverride = Color.Black,
                tokens = GlassTokens.dialog(1f).copy(
                    blur = 12.dp, surfaceAlpha = 0.12f, lensHeight = 24.dp, lensAmount = 42.dp,
                    chromaticAberration = false, highlightAlpha = 0.08f, shadowAlpha = 0f
                ),
                debugLabel = "EduImportGuideSurface"
            ) {}
        }
        Box(
            Modifier.fillMaxSize().clip(shape).drawWithCache {
                val bounds = Rect(Offset.Zero, size)
                val bottomShade = 0.04f
                fun shade(alpha: Float) = Color.Black.copy(alpha = alpha + (1f - alpha) * bottomShade)
                val shade = Brush.verticalGradient(
                    0f to shade(0.98f),
                    0.30f to shade(0.88f),
                    0.58f to shade(0.66f),
                    0.82f to shade(0.18f),
                    1f to shade(0f),
                    startY = bounds.top,
                    endY = maxOf(1f, bounds.bottom)
                )
                if (solidShade) {
                    onDrawBehind { drawRect(Color.Black, bounds.topLeft, bounds.size) }
                } else {
                    onDrawBehind { drawRect(shade, bounds.topLeft, bounds.size) }
                }
            }.then(if (glow) Modifier.drawWithCache {
                val radius = size.width * 0.70f
                val cyan = Brush.radialGradient(
                    listOf(Color(0xFF79C6FF).copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height + radius * 0.38f), radius = radius
                )
                val green = Brush.radialGradient(
                    listOf(Color(0xFFB0F4BA).copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.90f, size.height + radius * 0.50f), radius = radius
                )
                onDrawBehind { drawRect(cyan); drawRect(green) }
            } else Modifier),
            content = content
        )
    }
}
