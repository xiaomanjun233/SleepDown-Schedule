package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import kotlin.math.roundToInt

internal class DayAgentCardSource(
    val bounds: Rect,
    val cornerRadius: Dp,
    val visual: DayAgentCardVisual,
    val activityAccent: Color,
    val glassTokens: GlassTokens,
    val foreground: CardForeground,
    val onReady: () -> Unit,
    val onReturning: () -> Unit,
    val onClosed: () -> Unit,
)

/** Keep the card's recorded type at its original size while the material expands to the page. */
@Composable
internal fun DayAgentMovingCard(
    source: DayAgentCardSource,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    frame: () -> HomeAnchoredMorphGeometry,
    opacity: () -> Float,
) {
    val density = LocalDensity.current
    val shape = { RoundedRectangle(with(density) { frame().cornerRadiusPx.toDp() }) }
    GlassSurface(
        backdrop = backdrop,
        config = config,
        modifier = Modifier
            .offset {
                val rect = frame().rect
                IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
            }
            .layout { measurable, _ ->
                val bounds = frame().rect
                val width = bounds.width.roundToInt().coerceAtLeast(1)
                val height = bounds.height.roundToInt().coerceAtLeast(1)
                val child = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { child.place(0, 0) }
            }
            .graphicsLayer { alpha = opacity() },
        shape = RoundedRectangle(source.cornerRadius),
        shapeProvider = shape,
        tokens = source.glassTokens,
        nativeMaterial = true,
        nativeDockMaterial = true,
        nativeBlurRadius = DayAgentCardNativeBlurRadius,
    ) {
        // Match TodayAgentCard's layer order: surface and border stay under the recorded foreground.
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.matchParentSize().dayAgentCardSurface(
                    source.visual, source.activityAccent, shape(), LocalNativeMaterialSurfaceActive.current
                )
            )
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val fade = 1f - frame().contentAlpha
                        alpha = fade
                        val blur = 5.dp.toPx() * (1f - fade)
                        renderEffect = if (blur > 0.01f) BlurEffect(blur, blur, TileMode.Clamp) else null
                    }
                    .drawBehind { source.foreground.layer?.let { drawLayer(it) } }
            )
        }
    }
}
