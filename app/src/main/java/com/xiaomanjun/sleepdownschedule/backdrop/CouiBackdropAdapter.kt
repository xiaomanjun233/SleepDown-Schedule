package com.xiaomanjun.sleepdownschedule.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdropAdapter
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.backdrops.withTransformCompensation
import kotlin.math.abs

/** 重用已经排除消费者的源；不改用所属页面的完整窗口祖先。 */
@Composable
internal fun rememberCouiGlassBackdrop(backdrop: Backdrop): CouiBackdrop {
    val sources = remember(backdrop) { BackdropDemand.sources(backdrop) }
    val layer = backdrop as? LayerBackdrop
    val drawable = remember(backdrop) { layer?.withTransformCompensation() ?: backdrop }
    return rememberCouiBackdropAdapter(backdrop,
        retain = { BackdropDemand.acquire(sources) },
        release = { BackdropDemand.release(sources) },
        sceneCoordinates = layer?.let { source ->
            { source.sourceCoordinates?.takeIf { source.graphicsLayer.size == it.size } }
        },
        draw = { scope, target -> with(drawable) { scope.drawBackdrop(scope, target) } })
}

/** A shared window can feed either material without creating another source or snapshot. */
@Composable
internal fun rememberGlassWindowBackdrop(source: CouiBackdrop): Backdrop {
    source.RetainWhileComposed()
    return remember(source) {
        object : Backdrop {
            override val isCoordinatesDependent = true
            override fun DrawScope.drawBackdrop(
                density: androidx.compose.ui.unit.Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
            ) {
                coordinates?.takeIf { it.isAttached }?.let { source.draw(this, it) }
            }
        }
    }
}

/**
 * Draws an already-blurred [CouiBackdrop] directly into the current node's canvas without
 * allocating a per-card RenderEffect or Offscreen FBO, invalidating draw only when the node moves.
 */
internal fun Modifier.bakedCouiBackdrop(
    backdrop: CouiBackdrop,
    fallbackFill: Color,
    observeSampleMotion: (DrawScope.() -> Unit)? = null,
): Modifier = then(
    if (observeSampleMotion == null) Modifier else Modifier.drawWithContent {
        observeSampleMotion()
        drawContent()
    },
).then(BakedCouiBackdropElement(backdrop, fallbackFill))

private data class BakedCouiBackdropElement(
    val backdrop: CouiBackdrop,
    val fallbackFill: Color,
) : ModifierNodeElement<BakedCouiBackdropNode>() {
    override fun create(): BakedCouiBackdropNode = BakedCouiBackdropNode(backdrop, fallbackFill)

    override fun update(node: BakedCouiBackdropNode) {
        if (node.backdrop !== backdrop || node.fallbackFill != fallbackFill) {
            node.backdrop = backdrop
            node.fallbackFill = fallbackFill
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "bakedCouiBackdrop"
    }
}

private class BakedCouiBackdropNode(
    var backdrop: CouiBackdrop,
    var fallbackFill: Color,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var coordinates: LayoutCoordinates? = null
    private var lastX = Float.NaN
    private var lastY = Float.NaN

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        val pos = coordinates.positionInRoot()
        val dx = abs(pos.x - lastX)
        val dy = abs(pos.y - lastY)
        if (lastX.isNaN() || dx > 0.5f || dy > 0.5f) {
            lastX = pos.x
            lastY = pos.y
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val coords = coordinates?.takeIf { it.isAttached }
        if (coords != null) {
            backdrop.draw(this, coords)
        } else {
            drawRect(fallbackFill)
        }
        drawContent()
    }
}
