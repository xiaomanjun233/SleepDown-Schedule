package com.xiaomanjun.sleepdownschedule.glow

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.drawCouiFloatingSpotlight
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CouiFloatingSpotlightDrawTest {

    @Test fun spotlightMatchesTargetCoordinatesInsideTranslatedSrcPatch() {
        // Mirrors CouiDockBar at 3x density: menu material patch starts at (-63, -11) and extends
        // past the left 27px of the plus button [732..900, 0..168].
        val patchBounds = Rect(-63f, -11f, 759f, 179f)
        val plusBounds = Rect(732f, 0f, 900f, 168f)
        val plusSurface = CouiFloatingSurface(bounds = plusBounds, scaleX = 1f, scaleY = 1f)
        val clip = Path().apply { addOval(Rect(Offset.Zero, plusBounds.size)) }

        val bitmap = Bitmap.createBitmap(
            patchBounds.width.toInt(),
            patchBounds.height.toInt(),
            Bitmap.Config.ARGB_8888,
        )
        try {
            var observedSize = Size.Zero
            CanvasDrawScope().draw(
                density = Density(3f),
                layoutDirection = LayoutDirection.Ltr,
                canvas = Canvas(AndroidCanvas(bitmap)),
                size = patchBounds.size,
            ) {
                translate(-patchBounds.left, -patchBounds.top) {
                    drawCouiFloatingSpotlight(plusSurface, clip) {
                        observedSize = size
                        drawRect(Color.White)
                    }
                }
            }
            assertEquals(plusBounds.size, observedSize)
            // Center-y of the plus circle inside the overlap strip [732..759] must be lit in the patch.
            val overlapX = (746f - patchBounds.left).toInt()
            val centerY = (84f - patchBounds.top).toInt()
            assertEquals(android.graphics.Color.WHITE, bitmap.getPixel(overlapX, centerY))
            // Far left edge of the overlap strip just inside the oval should also be lit.
            val leftEdgeInsideOvalX = (734f - patchBounds.left).toInt()
            assertEquals(android.graphics.Color.WHITE, bitmap.getPixel(leftEdgeInsideOvalX, centerY))
            // Outside the oval (near top-left corner of plus rect) must remain unlit.
            val outsideCornerX = (734f - patchBounds.left).toInt()
            val outsideCornerY = (2f - patchBounds.top).toInt()
            assertEquals(android.graphics.Color.TRANSPARENT, bitmap.getPixel(outsideCornerX, outsideCornerY))
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun scaledSpotlightInsidePositiveOffsetCausticPatchStaysAligned() {
        // Mirrors menu caustic patch when menuMotion shifts menu right/down.
        val patchBounds = Rect(24f, 12f, 760f, 195f)
        val plusBounds = Rect(680f, 0f, 848f, 168f)
        val plusSurface = CouiFloatingSurface(bounds = plusBounds, scaleX = 0.9f, scaleY = 0.9f)
        val clip = Path().apply { addOval(Rect(Offset.Zero, plusBounds.size)) }

        val bitmap = Bitmap.createBitmap(
            patchBounds.width.toInt(),
            patchBounds.height.toInt(),
            Bitmap.Config.ARGB_8888,
        )
        try {
            CanvasDrawScope().draw(
                density = Density(3f),
                layoutDirection = LayoutDirection.Ltr,
                canvas = Canvas(AndroidCanvas(bitmap)),
                size = patchBounds.size,
            ) {
                translate(-patchBounds.left, -patchBounds.top) {
                    drawCouiFloatingSpotlight(plusSurface, clip) {
                        drawRect(Color.White)
                    }
                }
            }
            // Scaled half-width = 84 * 0.9 = 75.6 -> left edge at 764 - 75.6 = 688.4.
            val centerY = (84f - patchBounds.top).toInt()
            assertEquals(
                android.graphics.Color.TRANSPARENT,
                bitmap.getPixel((686f - patchBounds.left).toInt(), centerY),
            )
            assertEquals(
                android.graphics.Color.WHITE,
                bitmap.getPixel((692f - patchBounds.left).toInt(), centerY),
            )
        } finally {
            bitmap.recycle()
        }
    }
}
