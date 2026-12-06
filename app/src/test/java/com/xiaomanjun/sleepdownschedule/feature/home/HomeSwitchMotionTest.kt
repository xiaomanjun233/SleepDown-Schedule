package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class HomeSwitchMotionTest {
    private class Frames {
        val clock = BroadcastFrameClock()
        private var time = 0L
        suspend fun next() {
            clock.sendFrame(time)
            time += 16_666_667L
            repeat(3) { yield() }
        }
    }

    @Test fun oneClockDrivesFollowersAndReleasesTheOutgoingPage() = runBlocking {
        val frames = Frames()
        val target = mutableStateOf(true)
        val motion = HomeSwitchMotion(false, target)
        val job = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(true) }
        var sawStagger = false
        var sawTailAfterPage = false
        var sawRebound = false
        repeat(120) {
            frames.next()
            sawTailAfterPage = sawTailAfterPage ||
                (motion.progress.value == 1f && motion.moving && motion.retains(false) &&
                    (0 until 6).any { motion.groupProgress(it) != 1f })
            sawRebound = sawRebound || (0 until 6).any { motion.groupProgress(it) > 1.005f }
            sawStagger = sawStagger || (1 until 6).any { motion.groupProgress(it) != motion.progress.value }
        }
        assertTrue(sawStagger)
        assertTrue("Followers retain the outgoing pane after page arrival", sawTailAfterPage)
        assertTrue("The original spring rebound must remain visible", sawRebound)
        assertTrue(job.isCompleted)
        assertFalse(motion.moving)
        assertFalse(motion.retains(false))
        for (group in 0 until 6) assertEquals(1f, motion.groupProgress(group), 0f)
    }

    @Test fun reversingInEitherOrientationKeepsPositionAndBothPagesUntilSettled() = runBlocking {
        for (landscape in listOf(false, true)) {
            val frames = Frames()
            val target = mutableStateOf(true)
            val motion = HomeSwitchMotion(false, target, landscape)
            val outgoing = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(true) }
            repeat(7) { frames.next() }
            val interrupted = motion.progress.value
            val followers = (0 until 6).map(motion::groupProgress)
            assertTrue(interrupted in 0.01f..0.99f)
            outgoing.cancelAndJoin()
            target.value = false
            val returning = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(false) }
            assertEquals(interrupted, motion.progress.value, 0f)
            assertEquals(followers, (0 until 6).map(motion::groupProgress))
            assertTrue(motion.retains(false) && motion.retains(true))
            repeat(120) { frames.next() }
            assertTrue(returning.isCompleted)
            assertFalse(motion.moving)
            assertFalse(motion.retains(true))
            for (group in 0 until 6) assertEquals(0f, motion.groupProgress(group), 0f)
        }
    }

    @Test fun disablingAnimationSettlesAnInterruptedTransition() = runBlocking {
        val frames = Frames()
        val target = mutableStateOf(true)
        val motion = HomeSwitchMotion(false, target)
        val job = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(true) }
        repeat(7) { frames.next() }
        job.cancelAndJoin()
        target.value = false
        motion.settleAt(false)
        assertFalse(motion.moving)
        assertFalse(motion.retains(true))
        assertEquals(0f, motion.progress.value, 0f)
        assertEquals(0f, motion.cornerFraction, 0f)
    }

    @Test fun unclippedSwitchesKeepExactOriginalSpringCurveAndReboundWithoutChoppingOutgoing() = runBlocking {
        for (forward in listOf(true, false)) {
            val frames = Frames()
            val target = mutableStateOf(forward)
            val motion = HomeSwitchMotion(!forward, target)
            val job = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(forward) }
            var sawIncomingRebound = false
            var sawOutgoingStagger = false
            repeat(120) {
                frames.next()
                if (motion.moving) {
                    val outgoingSecondary = !forward
                    val incomingSecondary = forward
                    for (group in 0 until 6) {
                        val outPane = motion.paneProgress(outgoingSecondary, HomeSwitchClip.None)
                        val outLocal = motion.groupOffsetFraction(outgoingSecondary, HomeSwitchClip.None, group)
                        val outScreen = (if (outgoingSecondary) 1f else 0f) - outPane + outLocal
                        val expectedOutScreen = (if (outgoingSecondary) 1f else 0f) - motion.groupProgress(group)
                        assertEquals("Outgoing card $group must keep exact original curve", expectedOutScreen, outScreen, 1e-5f)
                        if (forward) {
                            assertTrue("Outgoing left card $group must not cross right pager clip", outLocal <= 1e-5f)
                        } else {
                            assertTrue("Outgoing right card $group must not cross left pager clip", outLocal >= -1e-5f)
                        }
                        if (kotlin.math.abs(outLocal) > 0.05f) sawOutgoingStagger = true

                        val inPane = motion.paneProgress(incomingSecondary, HomeSwitchClip.None)
                        val inLocal = motion.groupOffsetFraction(incomingSecondary, HomeSwitchClip.None, group)
                        val inScreen = (if (incomingSecondary) 1f else 0f) - inPane + inLocal
                        val expectedInScreen = (if (incomingSecondary) 1f else 0f) - motion.groupProgress(group)
                        assertEquals("Incoming card $group must keep exact original curve", expectedInScreen, inScreen, 1e-5f)
                        if (forward && inLocal < -0.005f) sawIncomingRebound = true
                        if (!forward && inLocal > 0.005f) sawIncomingRebound = true
                    }
                }
            }
            assertTrue("Unclipped outgoing pane must keep staggered whip-tail (forward=$forward)", sawOutgoingStagger)
            assertTrue("Unclipped incoming pane must keep original elastic rebound (forward=$forward)", sawIncomingRebound)
            assertTrue(job.isCompleted)
        }
    }

    @Test fun clippedSwitchesKeepIncomingWhipTailAndReboundWhileOutgoingGlidesIntact() = runBlocking {
        for (forward in listOf(true, false)) {
            val frames = Frames()
            val target = mutableStateOf(forward)
            val motion = HomeSwitchMotion(!forward, target)
            val job = launch(frames.clock, start = CoroutineStart.UNDISPATCHED) { motion.animateTo(forward) }
            var sawIncomingStagger = false
            var sawIncomingRebound = false
            repeat(120) {
                frames.next()
                if (motion.moving) {
                    val outgoingSecondary = !forward
                    val incomingSecondary = forward
                    for (group in 0 until 6) {
                        assertEquals(
                            "Clipped outgoing group $group must stay locked to its page frame",
                            0f,
                            motion.groupOffsetFraction(outgoingSecondary, HomeSwitchClip.Page, group),
                            0f
                        )
                        val inLocal = motion.groupOffsetFraction(incomingSecondary, HomeSwitchClip.Page, group)
                        val expectedIn = motion.progress.value - motion.groupProgress(group)
                        assertEquals("Clipped incoming group $group must keep exact original curve", expectedIn, inLocal, 1e-5f)
                        if (forward && inLocal > 0.05f) sawIncomingStagger = true
                        if (!forward && inLocal < -0.05f) sawIncomingStagger = true
                        if (forward && inLocal < -0.005f) sawIncomingRebound = true
                        if (!forward && inLocal > 0.005f) sawIncomingRebound = true
                    }
                }
            }
            assertTrue("Clipped incoming pane must keep staggered whip-tail (forward=$forward)", sawIncomingStagger)
            assertTrue("Clipped incoming pane must keep original elastic rebound (forward=$forward)", sawIncomingRebound)
            assertTrue(job.isCompleted)
        }
    }
}
