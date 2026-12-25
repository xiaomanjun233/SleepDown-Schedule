package com.xiaomanjun.sleepdownschedule.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdropAdapter
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.backdrops.withTransformCompensation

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
            override fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackdrop(
                density: androidx.compose.ui.unit.Density,
                coordinates: androidx.compose.ui.layout.LayoutCoordinates?,
                layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
            ) {
                coordinates?.takeIf { it.isAttached }?.let { source.draw(this, it) }
            }
        }
    }
}
