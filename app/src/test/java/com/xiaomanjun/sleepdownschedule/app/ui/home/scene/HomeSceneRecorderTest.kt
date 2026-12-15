package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSceneRecorderTest {
    @Test
    fun movingOrUnlaidOutPagesCannotReplaceTheLastGoodFrame() {
        for (freeze in listOf(false, true)) {
            assertEquals(HomeSceneAction.Live, homeSceneAction(freeze, false, true, true) { true })
            assertEquals(HomeSceneAction.Live, homeSceneAction(freeze, false, false, true) { false })
            assertEquals(HomeSceneAction.Live, homeSceneAction(freeze, false, true, false) { false })
        }
    }

    @Test
    fun firstStableFrameCanStartFrozenReplayOnTheSameDraw() {
        assertEquals(HomeSceneAction.Freeze, homeSceneAction(true, false, true, true) { false })
        assertEquals(HomeSceneAction.Record, homeSceneAction(false, false, true, true) { false })
    }

    @Test
    fun matchingFrameIsNeverRecordedAgainAndOnlyFrozenConsumersReplayIt() {
        assertEquals(HomeSceneAction.Replay, homeSceneAction(true, true, true, false) { error("unneeded") })
        assertEquals(HomeSceneAction.Live, homeSceneAction(false, true, true, true) { error("unneeded") })
    }
}
