package com.xiaomanjun.sleepdownschedule.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.backdrops.withTransformCompensation
import com.sleepdown.backdrop.drawBackdrop

/** Sample the supplied underlay in its original coordinates, including during motion. */
@Composable
internal fun filteredBackdrop(backdrop: Backdrop, shape: Shape, radius: Float, effect: RenderEffect): Modifier {
    val source = remember(backdrop) {
        if (backdrop is LayerBackdrop) backdrop.withTransformCompensation() else backdrop
    }
    return Modifier.drawBackdrop(source, shape = { shape }, effects = {
        padding = radius
        renderEffect = effect
    }, highlight = null, shadow = null)
}
