package com.xiaomanjun.sleepdownschedule

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.transition.legacy.SharedViewFallbackMotion
import com.xiaomanjun.sleepdownschedule.transition.legacy.floatingAddReturnGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.floatingAddArtworkAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.floatingAddPageAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessPageTravel
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionFallbackMotionTest {
    @Test
    fun floatingAddKeepsItsColorAndIconWhileTheShellIsAlreadyLargerThanTheButton() {
        val source = Rect(300f, 710f, 356f, 766f)
        val page = Rect(0f, 0f, 384f, 800f)
        val expandedButton = sharedViewRect(source, page, .16f, .16f)
        assertTrue(expandedButton.width > source.width && expandedButton.height > expandedButton.width)
        assertEquals(0f, floatingAddPageAlpha(.16f), 0f)
        assertEquals(0f, floatingAddArtworkAlpha(.16f), 0f)
        assertTrue(floatingAddPageAlpha(.29f) in 0.4f..0.6f)
        assertEquals(1f, floatingAddPageAlpha(.42f), .0001f)
        assertEquals(1f, floatingAddArtworkAlpha(0f), 0f)
    }

    @Test
    fun openAndCloseApproachTheirEndpointsWithoutOvershooting() {
        val source = Rect(300f, 710f, 356f, 766f)
        val page = Rect(0f, 0f, 384f, 800f)
        val open = TargetBasedAnimation(SharedViewFallbackMotion.open, Float.VectorConverter, 0f, 1f)
        val close = TargetBasedAnimation(SharedViewFallbackMotion.close, Float.VectorConverter, 1f, 0f)
        for (step in 0..100) {
            assertTrue(open.getValueFromNanos(open.durationNanos * step / 100) in 0f..1f)
            assertTrue(close.getValueFromNanos(close.durationNanos * step / 100) in 0f..1f)
        }
        val openEnd = open.getValueFromNanos(open.durationNanos)
        val closeEnd = close.getValueFromNanos(close.durationNanos)
        assertEquals(page, sharedViewRect(source, page, openEnd, openEnd))
        assertEquals(source, sharedViewRect(source, page, closeEnd, closeEnd))
    }

    @Test
    fun edgeSourcesMoveTowardTheCenterWhileTheShellExpands() {
        val page = Rect(0f, 0f, 384f, 800f)
        val top = Rect(300f, 10f, 356f, 66f)
        val bottom = Rect(300f, 734f, 356f, 790f)
        val middle = Rect(300f, 372f, 356f, 428f)
        for (source in listOf(top, bottom, middle)) {
            fun at(progress: Float) = sharedViewRect(source, page, progress, seamlessPageTravel(source, page, progress))

            assertEquals(source, at(0f))
            assertEquals(page, at(1f))
            val simultaneous = sharedViewRect(source, page, .2f, .2f)
            assertEquals(simultaneous.height, at(.2f).height, 0.0001f)
            if (source == top) assertTrue(at(.2f).center.y > simultaneous.center.y)
            if (source == bottom) assertTrue(at(.2f).center.y < simultaneous.center.y)
            if (source == middle) assertEquals(simultaneous, at(.2f))
        }
    }

    @Test
    fun openingUsesTheSeamlessContainerCurveForPositionAndSize() {
        val source = Rect(300f, 710f, 356f, 766f)
        val page = Rect(0f, 0f, 384f, 800f)
        val motion = SharedViewFallbackMotion
        val open = TargetBasedAnimation(motion.open, Float.VectorConverter, 0f, 1f)
        val reference = CubicBezierEasing(0.30f, 0f, 0.10f, 1f)
        fun at(progress: Float) = sharedViewGeometry(source, page, 28f, 32f, progress, progress)

        assertEquals(400_000_000L, open.durationNanos)
        assertEquals(source, at(open.getValueFromNanos(0)).rect)
        for (time in listOf(18L, 54L, 150L, 280L, 380L)) {
            val progress = reference.transform(time / 400f)
            assertEquals(progress, open.getValueFromNanos(time * 1_000_000L), .0001f)
            assertEquals(sharedViewRect(source, page, progress, progress), at(progress).rect)
        }
        assertEquals(page, at(open.getValueFromNanos(open.durationNanos)).rect)
    }

    @Test
    fun floatingAddReturnsFromTheVisibleFrameAfterAnInterruption() {
        val anchor = Rect(300f, 710f, 356f, 766f)
        val page = Rect(0f, 0f, 384f, 800f)
        val motion = SharedViewFallbackMotion
        val close = TargetBasedAnimation(motion.close, Float.VectorConverter, 1f, 0f)

        for (openingProgress in listOf(.30f, 1f)) {
            val start = sharedViewGeometry(anchor, page, 28f, 32f, openingProgress, openingProgress)
            fun at(time: Long) = close.getValueFromNanos(time).let { progress ->
                floatingAddReturnGeometry(anchor, 28f, start, progress, progress)
            }
            assertEquals(start, at(0L))
            val moving = at(100_000_000L)
            assertEquals(sharedViewRect(anchor, start.rect, close.getValueFromNanos(100_000_000L),
                close.getValueFromNanos(100_000_000L)), moving.rect)
            assertTrue(moving.rect.width > anchor.width)
            assertTrue(moving.rect.center.y < anchor.center.y)
            assertEquals(anchor, at(close.durationNanos).rect)
            assertEquals(1f, at(close.durationNanos).sourceAlpha, 0f)
        }
    }

    @Test
    fun closeUsesTheSeamlessReturnCurveAndLandsOnTheExactAnchor() {
        val motion = SharedViewFallbackMotion
        val close = TargetBasedAnimation(motion.close, Float.VectorConverter, 1f, 0f)
        val reference = CubicBezierEasing(0.28f, 0.08f, 0.20f, 1f)
        val source = Rect(300f, 710f, 356f, 766f)
        val page = Rect(0f, 0f, 384f, 800f)
        fun boundsAt(time: Long) = close.getValueFromNanos(time).let { sharedViewRect(source, page, it, it) }
        assertEquals(333_000_000L, close.durationNanos)
        assertEquals(page, boundsAt(0))
        assertEquals(1f - reference.transform(100f / 333f), close.getValueFromNanos(100_000_000L), .0001f)
        assertEquals(source, boundsAt(close.durationNanos))
    }

    @Test
    fun openingKeepsAnOpaqueSurfaceWhileSourceAndPageContentCrossOver() {
        val source = Rect(100f, 712f, 284f, 768f)
        val page = Rect(0f, 0f, 384f, 800f)
        fun at(fraction: Float) = sharedViewGeometry(source, page, 28f, 32f, fraction, fraction)
        assertEquals(source, at(0f).rect)
        assertEquals(0f, at(0f).contentAlpha)
        assertTrue(at(0.20f).sourceAlpha > 0f && at(0.20f).contentAlpha > 0f)
        assertEquals(1f, at(0.20f).surfaceAlpha)
        assertEquals(1f, at(0.24f).contentAlpha, .0001f)
        assertEquals(0f, at(0.25f).sourceAlpha, .0001f)
        assertEquals(page, at(1f).rect)
        assertEquals(1f, at(1f).contentAlpha)
    }
}
