package com.xiaomanjun.sleepdownschedule.transition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.xiaomanjun.sleepdownschedule.transition.legacy.RoundTransitionArtwork
import com.xiaomanjun.sleepdownschedule.transition.legacy.SeamlessSourcePixels
import com.xiaomanjun.sleepdownschedule.transition.legacy.composeRoundTransitionSource
import com.xiaomanjun.sleepdownschedule.transition.legacy.transitionBottomSurfaceColor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SeamlessSourcePixelsTest {
    @Test
    fun circularSourceUsesItsLowerTintAndKeepsItsGlyph() {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        Canvas(source).apply {
            drawColor(Color.RED)
            paint.color = Color.BLUE
            drawCircle(32f, 32f, 32f, paint)
            paint.color = Color.WHITE
            drawRect(25f, 27f, 39f, 38f, paint)
        }
        val tint = transitionBottomSurfaceColor(source, Color.RED, circular = true)
        val composed = composeRoundTransitionSource(source, tint)
        val shell = Bitmap.createBitmap(200, 240, Bitmap.Config.ARGB_8888)
        try {
            assertEquals(Color.BLUE, tint)
            assertEquals(Color.BLUE, composed.getPixel(0, 63))
            assertEquals(Color.WHITE, composed.getPixel(32, 32))
            shell.eraseColor(tint)
            RoundTransitionArtwork(source, tint, Size(64f, 64f)).draw(Canvas(shell), Offset(100f, 120f), 1f)
            assertEquals(Color.WHITE, shell.getPixel(100, 116))
            assertEquals(Color.BLUE, shell.getPixel(100, 108))
            assertEquals(Color.BLUE, shell.getPixel(100, 126))
            assertEquals(Color.BLUE, shell.getPixel(100, 220))
        } finally {
            source.recycle()
            composed.recycle()
            shell.recycle()
        }
    }

    @Test
    fun extendsCleanBottomPixelsAndKeepsTheCenteredFooter() {
        val source = Bitmap.createBitmap(100, 40, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(200, 140, Bitmap.Config.ARGB_8888)
        try {
            source.eraseColor(Color.BLUE)
            for (y in 26..39) for (x in 0..99) {
                source.setPixel(x, y, if (x in 14..85 && y <= 36) Color.GREEN else Color.RED)
            }
            for (y in 29..32) for (x in 45..54) source.setPixel(x, y, Color.YELLOW)

            SeamlessSourcePixels(source, Rect(0f, 0f, 100f, 40f), 12f, density = 1f)
                .draw(Canvas(output), Rect(0f, 0f, 200f, 140f))

            assertEquals(Color.BLUE, output.getPixel(100, 20))
            assertEquals(Color.YELLOW, output.getPixel(100, 62))
            assertEquals(Color.GREEN, output.getPixel(3, 120))
            assertEquals(Color.GREEN, output.getPixel(100, 120))
            assertEquals(Color.GREEN, output.getPixel(196, 120))
        } finally {
            source.recycle()
            output.recycle()
        }
    }

    @Test
    fun capsuleRadiusNeverStretchesCurvedCornerPixelsIntoBottomExtension() {
        val source = Bitmap.createBitmap(120, 48, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(240, 200, Bitmap.Config.ARGB_8888)
        try {
            // Draw a true capsule (radius = height/2 = 24px) over a bright RED exterior.
            // Any corner mismatch would leak RED into the stretched bottom-left/right bands.
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            Canvas(source).apply {
                drawColor(Color.RED)
                paint.color = Color.BLUE
                drawRoundRect(0f, 0f, 120f, 48f, 24f, 24f, paint)
            }
            SeamlessSourcePixels(source, Rect(0f, 0f, 120f, 48f), radiusPx = 24f, density = 1f)
                .draw(Canvas(output), Rect(0f, 0f, 240f, 200f))

            // Across the entire lower half (including extreme left/right wings), only interior BLUE appears.
            for (y in listOf(60, 90, 140, 190)) {
                for (x in listOf(4, 24, 120, 216, 235)) {
                    assertEquals("Pixel ($x,$y) leaked corner exterior", Color.BLUE, output.getPixel(x, y))
                }
            }
        } finally {
            source.recycle()
            output.recycle()
        }
    }

    @Test
    fun cardBottomExtensionNeverStretchesInteriorCapsuleIntoCornerWingsOrTail() {
        val source = Bitmap.createBitmap(160, 100, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(320, 300, Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            Canvas(source).apply {
                drawColor(Color.RED)
                paint.color = Color.WHITE
                drawRoundRect(0f, 0f, 160f, 100f, 20f, 20f, paint)
                // Interior pill/capsule sitting 12px above the bottom edge (inside the 20px radius band).
                paint.color = Color.MAGENTA
                drawRoundRect(12f, 66f, 148f, 88f, 11f, 11f, paint)
            }
            SeamlessSourcePixels(source, Rect(0f, 0f, 160f, 100f), radiusPx = 20f, density = 1f)
                .draw(Canvas(output), Rect(0f, 0f, 320f, 300f))

            // Capsule interior stays intact and crisp.
            assertEquals(Color.MAGENTA, output.getPixel(160, 154))
            // Left and right margins beside the capsule stay clean card WHITE (never smeared MAGENTA).
            assertEquals(Color.WHITE, output.getPixel(10, 162))
            assertEquals(Color.WHITE, output.getPixel(310, 162))
            // Bottom extension stays clean card WHITE across the full width.
            for (x in listOf(6, 40, 160, 280, 314)) {
                assertEquals("Tail pixel ($x,240) leaked capsule or corner", Color.WHITE, output.getPixel(x, 240))
            }
        } finally {
            source.recycle()
            output.recycle()
        }
    }
}
