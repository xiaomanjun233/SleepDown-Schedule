package com.xiaomanjun.sleepdownschedule.glass.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlin.math.ceil

private val EditHandleTokens = GlassTokens.pill(intensity = 0.82f).copy(
    surfaceAlpha = 0.36f,
    shadowAlpha = 0.18f,
    innerShadowAlpha = 0.14f,
)

@Composable
internal fun CardRemoveBadge(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    modifier: Modifier,
    surfaceOverride: (@Composable (Modifier, Shape, (() -> Unit)?, @Composable () -> Unit) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val badgeContent: @Composable () -> Unit = {
        Box(
            Modifier
                .fillMaxSize()
                .clip(Capsule())
                .background(ComposeColor(0xFFFF1F2D).copy(alpha = 0.48f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(10.dp).height(2.dp).clip(Capsule()).background(ComposeColor.White))
        }
    }
    if (surfaceOverride != null) {
        surfaceOverride(modifier, Capsule(), onClick, badgeContent)
        return
    }
    GlassSurface(
        nativeMaterial = true,
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        shape = Capsule(),
        tokens = EditHandleTokens,
        selected = true,
        onClick = onClick,
        content = badgeContent,
    )
}

@Composable
internal fun CardResizeCornerHandle(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    cardSize: DpSize,
    cardCorner: Dp,
    selected: Boolean,
    modifier: Modifier = Modifier,
    cardOutline: Shape? = null,
    surfaceOverride: (@Composable (Modifier, Shape, (() -> Unit)?, @Composable () -> Unit) -> Unit)? = null,
) {
    val handleLight = glassUsesLightStyle(config)
    val handleColor = if (handleLight) {
        ComposeColor.Black.copy(alpha = if (selected) 0.74f else 0.58f)
    } else {
        ComposeColor.White.copy(alpha = if (selected) 0.88f else 0.72f)
    }
    val badgeSize = (cardCorner * 1.35f + 8.dp).coerceIn(16.dp, 34.dp)
        .coerceAtMost(minOf(cardSize.width, cardSize.height) / 2f + 4.dp)
    val handleShape = remember(cardSize, cardCorner, badgeSize, cardOutline) {
        CardResizeCornerShape(cardSize, cardCorner, badgeSize, cardOutline)
    }
    val handleContent: @Composable () -> Unit = {
        val fill = handleColor.copy(alpha = if (selected) 0.28f else 0.16f)
        Box(
            if (surfaceOverride != null) Modifier.fillMaxSize().background(fill)
            else Modifier.fillMaxSize().background(fill, handleShape)
        )
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomEnd
    ) {
        if (surfaceOverride != null) {
            surfaceOverride(Modifier.size(badgeSize), handleShape, null, handleContent)
        } else {
            GlassSurface(
                nativeMaterial = true,
                backdrop = backdrop,
                config = config,
                modifier = Modifier.size(badgeSize),
                shape = handleShape,
                tokens = EditHandleTokens,
                selected = true,
                onClick = null,
                content = handleContent,
            )
        }
    }
}

/** A short glass stroke centred on the card's actual continuous outline. */
internal class CardResizeCornerShape(
    private val cardSize: DpSize,
    private val cardCorner: Dp,
    private val badgeSize: Dp,
    private val cardOutline: Shape? = null,
    topStart: CornerSize = CornerSize(0.dp),
    topEnd: CornerSize = CornerSize(0.dp),
    bottomEnd: CornerSize = CornerSize(cardCorner),
    bottomStart: CornerSize = CornerSize(0.dp)
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    override fun createOutline(
        size: Size, topStart: Float, topEnd: Float, bottomEnd: Float, bottomStart: Float,
        layoutDirection: LayoutDirection
    ): Outline {
        val scale = size.width / badgeSize.value
        val cardPixels = Size(cardSize.width.value * scale, cardSize.height.value * scale)
        val edge = cardOutline ?: RoundedRectangle(cardCorner)
        val outline = edge.createOutline(cardPixels, layoutDirection, Density(scale))
        val cardPath = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }.asAndroidPath()
        // The 44dp input host is offset by 4dp. Cancel that offset so the material hugs the
        // source outline at every corner setting and at every step of a resize gesture.
        cardPath.offset(size.width - cardPixels.width - 4f * scale, size.height - cardPixels.height - 4f * scale)
        // Trim the centerline first, leaving room for genuine round end caps. Intersecting an
        // already filled stroke with the badge rectangle cut both outer ends flat.
        val radius = 4f * scale
        val measure = PathMeasure(cardPath, false)
        val point = FloatArray(2)
        fun inside(distance: Float): Boolean {
            measure.getPosTan(distance, point, null)
            return point[0] >= radius && point[1] >= radius
        }
        val centerline = Path()
        val steps = ceil(measure.length / scale.coerceAtLeast(0.1f)).toInt().coerceAtLeast(1)
        var previousDistance = 0f
        var previousInside = inside(0f)
        var startDistance = 0f
        for (step in 1..steps) {
            val distance = measure.length * step / steps
            val currentInside = inside(distance)
            if (currentInside != previousInside) {
                var low = previousDistance
                var high = distance
                repeat(10) {
                    val middle = (low + high) / 2f
                    if (inside(middle) == previousInside) low = middle else high = middle
                }
                val boundary = (low + high) / 2f
                if (currentInside) startDistance = boundary
                else measure.getSegment(startDistance, boundary, centerline, true)
            }
            previousDistance = distance
            previousInside = currentInside
        }
        if (previousInside) measure.getSegment(startDistance, measure.length, centerline, true)
        val rounded = Path()
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = radius * 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }.getFillPath(centerline, rounded)
        return Outline.Generic(rounded.asComposePath())
    }

    override fun copy(
        topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize
    ): CornerBasedShape = CardResizeCornerShape(cardSize, cardCorner, badgeSize, cardOutline, topStart, topEnd, bottomEnd, bottomStart)
}
