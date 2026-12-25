package com.sleepdown.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.internal.InverseLayerScope

private val DefaultOnDraw: ContentDrawScope.() -> Unit = { drawContent() }

@Composable
fun rememberLayerBackdrop(
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
    onDraw: ContentDrawScope.() -> Unit = DefaultOnDraw
): LayerBackdrop {
    return remember(graphicsLayer, onDraw) {
        LayerBackdrop(graphicsLayer, onDraw)
    }
}

@Stable
class LayerBackdrop internal constructor(
    val graphicsLayer: GraphicsLayer,
    internal val onDraw: ContentDrawScope.() -> Unit
) : Backdrop {

    // A plain content recording is also the visible frame. A custom recording may add
    // sampling-only pixels and must keep its separate visible draw.
    internal val recordsVisibleContent: Boolean = onDraw === DefaultOnDraw

    override val isCoordinatesDependent: Boolean = true

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)

    internal var contentVersion: Int by mutableIntStateOf(0)

    /** The coordinates of the recorded pixels, before the consumer's local transform. */
    val sourceCoordinates: LayoutCoordinates? get() = layerCoordinates?.takeIf { it.isAttached }

    private var inverseLayerScope: InverseLayerScope? = null
    private val crossWindowMapping = BackdropCoordinateMapping()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) = drawLayerAtSource(graphicsLayer, density, coordinates, layerBlock)

    internal fun DrawScope.drawLayerAtSource(
        layer: GraphicsLayer,
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val coordinates = coordinates ?: return
        val layerCoordinates = layerCoordinates ?: return
        val offset = try {
            layerCoordinates.localPositionOf(coordinates)
        } catch (_: Exception) {
            // Separate popup/dialog windows have different origins; map through screen coordinates
            // instead of subtracting positionInWindow() across unrelated roots.
            if (layerBlock != null) {
                withTransform({
                    with(obtainInverseLayerScope()) { inverseTransform(density, layerBlock) }
                }) {
                    crossWindowMapping.draw(this, layer, layerCoordinates, coordinates)
                }
            } else {
                crossWindowMapping.draw(this, layer, layerCoordinates, coordinates)
            }
            return
        }
        withTransform({
            if (layerBlock != null) {
                with(obtainInverseLayerScope()) { inverseTransform(density, layerBlock) }
            }
            translate(-offset.x, -offset.y)
        }) {
            drawLayer(layer)
        }
    }

    private fun obtainInverseLayerScope(): InverseLayerScope {
        return inverseLayerScope?.apply { reset() }
            ?: InverseLayerScope().also { inverseLayerScope = it }
    }
}

