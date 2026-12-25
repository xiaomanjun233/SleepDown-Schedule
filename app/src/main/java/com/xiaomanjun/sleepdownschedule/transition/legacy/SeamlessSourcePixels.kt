package com.xiaomanjun.sleepdownschedule.transition.legacy

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect as BitmapRect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt

/** Extends the source with interior texels, while its body follows the width of the moving shell. */
internal class SeamlessSourcePixels(
    private val bitmap: Bitmap,
    source: Rect,
    radiusPx: Float,
    density: Float,
) {
    private val sourceWidth = source.width.coerceAtLeast(1f)
    private val sourceHeight = source.height.coerceAtLeast(1f)
    private val cornerRadiusPx = radiusPx.coerceAtLeast(0f)
    private val cornerSafetyInsetPx = 2f * density
    private val bitmapWidth = bitmap.width
    private val bitmapHeight = bitmap.height
    private val xResolution = bitmapWidth / sourceWidth
    private val yResolution = bitmapHeight / sourceHeight
    private val bodyPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val rowPaint = Paint().apply { isFilterBitmap = false }
    private val texels = BitmapRect()
    private val area = RectF()
    private val lowerBodyClip = Path()
    private val lowerBodyRect = RectF()
    private val lowerBodyRadii = FloatArray(8)

    // Sample above the border and clear of the rounded corner curves. Large-radius capsules
    // can have radius == 0.5 * height, so allow cut up to half the height and side up to 0.45 * width
    // so curved/transparent corner pixels are never stretched into the extension.
    private val row = (bitmapHeight - 1 -
        minOf((3f * density * yResolution).roundToInt(), (bitmapHeight * 0.15f).toInt()))
        .coerceAtLeast(0)
    private val side = if (radiusPx > 0f) {
        (minOf(radiusPx + 2f * density, sourceWidth * 0.45f) * xResolution).roundToInt()
    } else {
        (minOf(28f * density, sourceWidth * 0.20f) * xResolution).roundToInt()
    }
    private val cut = if (radiusPx > 0f) {
        ((sourceHeight - minOf(radiusPx + 2f * density, sourceHeight * 0.50f)) * yResolution)
            .roundToInt().coerceIn(0, row)
    } else row
    private val sampleLeft = side.coerceIn(0, (bitmapWidth - 1) / 2)
    private val sampleRight = (bitmapWidth - sampleLeft).coerceAtLeast(sampleLeft + 1)
    private val interiorRow = if (bitmapWidth >= 3 && bitmapHeight >= 3 && bitmap.config != Bitmap.Config.HARDWARE) {
        Bitmap.createBitmap(bitmap, sampleLeft, row, sampleRight - sampleLeft, 1)
    } else null

    fun draw(canvas: Canvas, bounds: Rect) {
        if (bitmap.isRecycled || bounds.isEmpty) return
        val scale = bounds.width / sourceWidth
        val bodyHeight = sourceHeight * scale
        if (bounds.height <= bodyHeight + 0.5f || bitmapWidth < 3 || bitmapHeight < 3) {
            patch(canvas, 0, 0, bitmapWidth, bitmapHeight,
                bounds.left, bounds.top, bounds.right, minOf(bounds.bottom, bounds.top + bodyHeight))
            return
        }

        val cutY = bounds.top + cut * scale / yResolution
        val rowY = bounds.top + row * scale / yResolution
        val skinLeft = bounds.left + sampleLeft * scale / xResolution
        val skinRight = bounds.right - (bitmapWidth - sampleRight) * scale / xResolution
        val fillTop = if (cut == 0) bounds.top else cutY - 0.5f
        val sampleSpan = minOf(2, sampleRight - sampleLeft)
        if (cut > 0) patch(canvas, 0, 0, bitmapWidth, cut, bounds.left, bounds.top, bounds.right, cutY)
        if (cut < row) {
            // Paint the clean bottom interior row across the lower region first so the curved
            // corner cutouts and downward extension always show pure card surface, never
            // horizontally smearing interior pills/capsules that sit inside [cut..row].
            if (skinLeft > bounds.left) {
                patch(canvas, sampleLeft, row, sampleLeft + sampleSpan, row + 1,
                    bounds.left, fillTop, skinLeft + 0.5f, bounds.bottom)
            }
            if (skinRight < bounds.right) {
                patch(canvas, sampleRight - sampleSpan, row, sampleRight, row + 1,
                    skinRight - 0.5f, fillTop, bounds.right, bounds.bottom)
            }
            patch(canvas, sampleLeft, row, sampleRight, row + 1,
                skinLeft - 0.5f, fillTop, skinRight + 0.5f, bounds.bottom)

            // Draw the real lower body [cut..row] clipped strictly inside the source's bottom
            // rounded corners so anti-aliased exterior corner pixels are excluded while interior
            // capsules and footers stay completely crisp and unstretched.
            val inset = minOf(cornerSafetyInsetPx * scale, bounds.width * 0.25f, bodyHeight * 0.25f)
            val clipRadius = (cornerRadiusPx * scale - inset).coerceAtLeast(0f)
            lowerBodyRect.set(
                bounds.left + inset,
                bounds.top,
                bounds.right - inset,
                bounds.top + bodyHeight - inset
            )
            lowerBodyRadii[4] = clipRadius
            lowerBodyRadii[5] = clipRadius
            lowerBodyRadii[6] = clipRadius
            lowerBodyRadii[7] = clipRadius
            lowerBodyClip.rewind()
            lowerBodyClip.addRoundRect(lowerBodyRect, lowerBodyRadii, Path.Direction.CW)
            val saved = canvas.save()
            canvas.clipPath(lowerBodyClip)
            patch(canvas, 0, cut, bitmapWidth, row,
                bounds.left, fillTop, bounds.right, rowY + 0.5f)
            canvas.restoreToCount(saved)
        } else {
            patch(canvas, sampleLeft, row, sampleRight, row + 1,
                bounds.left, fillTop, bounds.right, bounds.bottom)
        }
    }

    private fun patch(
        canvas: Canvas,
        left: Int, top: Int, right: Int, bottom: Int,
        startX: Float, startY: Float, endX: Float, endY: Float,
    ) {
        area.set(startX, startY, endX, endY)
        val stretchingRow = top == row && bottom == row + 1
        // Isolate the sample so the filter cannot read beyond the strip into the original border.
        if (stretchingRow && interiorRow != null) {
            texels.set(left - sampleLeft, 0, right - sampleLeft, 1)
            canvas.drawBitmap(interiorRow, texels, area, rowPaint)
        } else {
            texels.set(left, top, right, bottom)
            canvas.drawBitmap(bitmap, texels, area, if (stretchingRow) rowPaint else bodyPaint)
        }
    }
}

/** Sample the lower interior, away from the outline and button glyph. */
internal fun transitionBottomSurfaceColor(bitmap: Bitmap, fallback: Int, circular: Boolean = false): Int {
    if (bitmap.isRecycled || bitmap.config == Bitmap.Config.HARDWARE) return fallback
    val pixels = buildList {
        val rows = if (circular) listOf(0.74f, 0.81f, 0.87f) else listOf(0.89f, 0.93f, 0.96f)
        val columns = if (circular) listOf(0.42f, 0.50f, 0.58f) else listOf(0.30f, 0.50f, 0.70f)
        for (y in rows) for (x in columns) {
            val pixel = bitmap.getPixel((x * (bitmap.width - 1)).roundToInt(), (y * (bitmap.height - 1)).roundToInt())
            if (android.graphics.Color.alpha(pixel) >= 192) add(pixel)
        }
    }
    if (pixels.isEmpty()) return fallback
    fun median(component: (Int) -> Int) = pixels.map(component).sorted()[pixels.size / 2]
    return android.graphics.Color.rgb(median(android.graphics.Color::red), median(android.graphics.Color::green),
        median(android.graphics.Color::blue))
}

internal fun composeRoundTransitionSource(bitmap: Bitmap, surfaceColor: Int): Bitmap {
    if (bitmap.config == Bitmap.Config.HARDWARE || kotlin.math.abs(bitmap.width - bitmap.height) > 2) return bitmap
    val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    Canvas(result).apply {
        drawColor(surfaceColor)
        drawCircle(width / 2f, height / 2f, minOf(width, height) / 2f, paint)
    }
    return result
}

/** The circle's artwork follows the shell center at the original size. */
internal class RoundTransitionArtwork(bitmap: Bitmap, surfaceColor: Int, private val sourceSize: Size) {
    private val artwork = composeRoundTransitionSource(bitmap, surfaceColor)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(artwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    fun draw(canvas: Canvas, center: Offset, opacity: Float) {
        if (opacity <= 0f || artwork.isRecycled) return
        paint.alpha = (opacity.coerceAtMost(1f) * 255f).roundToInt()
        val saved = canvas.save()
        canvas.translate(center.x - sourceSize.width / 2f, center.y - sourceSize.height / 2f)
        canvas.scale(sourceSize.width / artwork.width, sourceSize.height / artwork.height)
        canvas.drawCircle(artwork.width / 2f, artwork.height / 2f, minOf(artwork.width, artwork.height) / 2f, paint)
        canvas.restoreToCount(saved)
    }
}
