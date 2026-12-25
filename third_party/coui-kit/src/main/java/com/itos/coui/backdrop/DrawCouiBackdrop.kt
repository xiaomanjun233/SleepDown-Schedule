package com.itos.coui.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor

/** 配置当前背景的离屏效果, size 不包含 padding, 单位为设备像素。 */
class CouiBackdropEffectScope internal constructor(internal val recordingDensity: Density) : Density by recordingDensity {
    var size: Size = Size.Zero
        internal set
    var padding: Float = 0f
    var renderEffect: RenderEffect? = null
    /** Resolution of the sampled texture; effect radii use the same texture's pixels. */
    var sampleScale: Float = 1f
    internal var target: LayoutCoordinates? = null
    internal var sampleTop = 0
    internal var sampleHeight = 0

    /**
     * For pointwise effects on an already filtered source. Keep the shape's full [size] and
     * return the Y origin to the shader. Align to strips to reuse the layer between scroll steps.
     */
    fun limitToVisibleHeight(): Int {
        val node = target ?: return 0
        val viewport = node.localBoundingBoxOf(node.findRootCoordinates(), clipBounds = false)
        if (!viewport.top.isFinite() || !viewport.bottom.isFinite()) return 0
        val strip = 128
        val top = (floor(viewport.top / strip).toInt() * strip).coerceIn(0, sampleHeight)
        val bottom = (ceil(viewport.bottom / strip).toInt() * strip).coerceIn(top, sampleHeight)
        sampleTop = top
        sampleHeight = bottom - top
        return top
    }

    fun blur(radius: Float, edgeTreatment: TileMode = TileMode.Clamp) {
        if (radius <= 0f) return
        padding = maxOf(padding, ceil(radius))
        renderEffect = BlurEffect(renderEffect, radius, radius, edgeTreatment)
    }
}

/** 仅采样层应用效果；shape 裁剪采样、surface 与子内容。内部图层和坐标逐节点持有。 */
@Composable
fun Modifier.drawCouiBackdrop(
    backdrop: CouiBackdrop,
    shape: (() -> Shape)?,
    effects: CouiBackdropEffectScope.() -> Unit,
    onDrawSurface: DrawScope.() -> Unit = {},
    onDrawBackdrop: (DrawScope.(DrawScope.() -> Unit) -> Unit)? = null,
): Modifier {
    backdrop.RetainWhileComposed()
    val clipping = if (shape == null) Modifier else Modifier.graphicsLayer {
        this.shape = shape()
        clip = true
        compositingStrategy = CompositingStrategy.Offscreen
    }
    return then(clipping).then(DrawBackdropElement(backdrop, effects, onDrawSurface, onDrawBackdrop))
}

private data class DrawBackdropElement(
    val backdrop: CouiBackdrop,
    val effects: CouiBackdropEffectScope.() -> Unit,
    val surface: DrawScope.() -> Unit,
    val drawBackdrop: (DrawScope.(DrawScope.() -> Unit) -> Unit)?,
) : ModifierNodeElement<DrawCouiBackdropNode>() {
    override fun create() = DrawCouiBackdropNode(backdrop, effects, surface, drawBackdrop)
    override fun update(node: DrawCouiBackdropNode) {
        node.backdrop = backdrop
        node.effects = effects
        node.surface = surface
        node.drawBackdrop = drawBackdrop
    }
    override fun InspectorInfo.inspectableProperties() { name = "drawCouiBackdrop" }
}

/** 均匀与渐进背景共用采样、录制和内容层序；各节点独立拥有可变资源。 */
internal open class DrawCouiBackdropNode(
    var backdrop: CouiBackdrop,
    var effects: CouiBackdropEffectScope.() -> Unit = {},
    var surface: DrawScope.() -> Unit = {},
    var drawBackdrop: (DrawScope.(DrawScope.() -> Unit) -> Unit)? = null,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null
    private var coordinates: LayoutCoordinates? = null
    private var effectScope: CouiBackdropEffectScope? = null

    override fun onAttach() { layer = requireGraphicsContext().createGraphicsLayer() }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        coordinates = null
        effectScope = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        invalidateDraw()
    }

    protected open fun configureEffects(scope: CouiBackdropEffectScope) { scope.effects() }

    protected open fun drawSource(scope: DrawScope, source: DrawScope.() -> Unit) {
        val custom = drawBackdrop
        if (custom != null) custom(scope, source) else source(scope)
    }

    override fun ContentDrawScope.draw() {
        val target = coordinates
        if (target != null && target.isAttached && size.width > 0f && size.height > 0f) {
            val scope = effectScope?.takeIf { it.density == density && it.fontScale == fontScale }
                ?: CouiBackdropEffectScope(Density(density, fontScale)).also { effectScope = it }
            scope.size = size
            scope.padding = 0f
            scope.renderEffect = null
            scope.sampleScale = 1f
            scope.target = target
            scope.sampleTop = 0
            scope.sampleHeight = ceil(size.height).toInt()
            configureEffects(scope)
            scope.target = null
            val top = scope.sampleTop
            if (scope.sampleHeight == 0) {
                surface(this)
                drawContent()
                return
            }
            val padding = ceil(scope.padding).toInt()
            val scale = scope.sampleScale.coerceIn(0.125f, 1f)
            val targetLayer = checkNotNull(layer)
            targetLayer.renderEffect = scope.renderEffect
            targetLayer.topLeft = if (scale == 1f) IntOffset(-padding, top - padding) else IntOffset.Zero
            targetLayer.record(scope.recordingDensity, layoutDirection,
                IntSize(ceil(size.width * scale).toInt() + 2 * padding,
                    ceil(scope.sampleHeight * scale).toInt() + 2 * padding)) {
                translate(padding.toFloat(), padding.toFloat()) {
                    scale(scale, scale, pivot = Offset.Zero) {
                        if (top == 0) drawSource(this) { backdrop.draw(this, target) }
                        else translate(0f, -top.toFloat()) { drawSource(this) { backdrop.draw(this, target) } }
                    }
                }
            }
            if (scale == 1f) drawLayer(targetLayer)
            else scale(1f / scale, 1f / scale, pivot = Offset.Zero) {
                translate(-padding.toFloat(), top * scale - padding) { drawLayer(targetLayer) }
            }
        }
        surface(this)
        drawContent()
    }
}
