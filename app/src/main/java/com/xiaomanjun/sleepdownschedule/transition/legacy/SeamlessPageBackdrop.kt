package com.xiaomanjun.sleepdownschedule.transition.legacy

import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import com.xiaomanjun.sleepdownschedule.core.wallpaper.blurWallpaperBitmapInPlace
import kotlin.math.roundToInt

internal const val SeamlessBackdropMaxSide = 360

internal data class SeamlessBackdropFrame(val clear: Bitmap, val blurred: Bitmap)

/** One small prefiltered texture for the whole flight. */
internal fun blurSeamlessBackdrop(source: Bitmap): Bitmap {
    val factor = (SeamlessBackdropMaxSide.toFloat() / maxOf(source.width, source.height)).coerceAtMost(1f)
    val width = (source.width * factor).roundToInt().coerceAtLeast(1)
    val height = (source.height * factor).roundToInt().coerceAtLeast(1)
    val blurred = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val readable = if (source.config == Bitmap.Config.HARDWARE) {
        checkNotNull(source.copy(Bitmap.Config.ARGB_8888, false))
    } else source
    BitmapCanvas(blurred).drawBitmap(readable, null, RectF(0f, 0f, width.toFloat(), height.toFloat()),
        Paint(Paint.FILTER_BITMAP_FLAG))
    if (readable !== source) readable.recycle()
    return blurWallpaperBitmapInPlace(blurred, 6)
}

@Composable
internal fun SeamlessPageBackdrop(
    snapshot: Bitmap,
    blurredSnapshot: Bitmap?,
    scaleProvider: () -> Float,
    modifier: Modifier = Modifier,
    sourceWindowOffset: Offset? = null,
) {
    val clear = remember(snapshot) { snapshot.asImageBitmap() }
    val blurred = remember(blurredSnapshot) { blurredSnapshot?.asImageBitmap() }
    Canvas(modifier) {
        val zoom = scaleProvider().coerceIn(1f, 1.08f)
        val depth = morphSnapshotDepthProgress(zoom)
        val blend = if (blurred == null) 0f else depth * (2f - depth)
        val bounds = if (sourceWindowOffset != null) IntSize(snapshot.width, snapshot.height)
            else IntSize(size.width.roundToInt(), size.height.roundToInt())
        val origin = sourceWindowOffset?.let { IntOffset(-it.x.roundToInt(), -it.y.roundToInt()) } ?: IntOffset.Zero
        scale(zoom, zoom) {
            // The live source window still underlays a floating button. At rest it supplies
            // its own pixels; switching to a screenshot at depth zero can flash a capture edge.
            val clearAlpha = if (sourceWindowOffset == null) 1f else depth
            if (blend < 1f && clearAlpha > 0f) drawImage(clear, dstOffset = origin, dstSize = bounds, alpha = clearAlpha)
            if (blurred != null && blend > 0f) drawImage(blurred, dstOffset = origin, dstSize = bounds, alpha = blend)
        }
    }
}
