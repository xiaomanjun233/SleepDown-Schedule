package com.xiaomanjun.sleepdownschedule.feature.home.day

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class DayAssistantPagerTest {
    @Test fun onlyTheStillMountedRequestOpensWhenTheDaySettles() = runBlocking {
        val pager = DayAssistantPager()
        var opens = 0
        val old = launch(start = CoroutineStart.UNDISPATCHED) { pager.awaitSettled(); opens++ }
        old.cancelAndJoin()
        val current = launch(start = CoroutineStart.UNDISPATCHED) { pager.awaitSettled(); opens++ }
        assertEquals(0, opens)
        Snapshot.withMutableSnapshot { pager.settled = true }
        withTimeout(2_000) { current.join() }
        assertEquals(1, opens)
    }
}
