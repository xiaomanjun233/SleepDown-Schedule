package com.xiaomanjun.sleepdownschedule.feature.home.week

import org.junit.Assert.*
import org.junit.Test

class WeekEditHandoffTest {
    @Test fun transfersOnceForEveryOrderingAndForRollbackToAnExistingCard() {
        for (order in listOf("slm", "sml", "lsm", "lms", "msl", "mls")) {
            val target = WeekEditHandoff("same", 1, alreadySaved = false)
            val signals = mapOf('s' to target::saved, 'l' to target::landed, 'm' to { target.markMeasured() })
            order.forEachIndexed { index, signal ->
                repeat(2) { signals.getValue(signal)() }
                assertEquals(index == 2, target.claim())
                assertFalse(target.claim())
            }
        }
        val original = WeekEditHandoff("same", 1, alreadySaved = true)
        original.markMeasured()
        assertFalse(original.claim())
        original.landed()
        assertTrue(original.claim())
    }
}
