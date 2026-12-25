package com.xiaomanjun.sleepdownschedule.feature.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualShareCodeTest {
    @Test fun ambiguousBareCodeUsesStarLinkOnlyOnExplicitSubmission() {
        val input = "  AbcDe123  "
        assertFalse(isLabelledShareCode(input))
        assertEquals(ManualShiguangToolRequest("StarLink", "星链", input), manualShareCodeRequest(input))
        assertEquals("WakeUp", manualShareCodeRequest("share_code_1")?.adapterId)
        assertNull(manualShareCodeRequest("abc"))
    }

    @Test fun labelledCodesKeepTheEntireAdapterInput() {
        val wakeUp = "WakeUp 分享口令为「example_123」"
        val starLink = "星链 ABC-123"
        assertTrue(isLabelledShareCode(wakeUp))
        assertTrue(isLabelledShareCode(starLink))
        assertEquals(ManualShiguangToolRequest("WakeUp", "WakeUp", wakeUp), manualShareCodeRequest(wakeUp))
        assertEquals(ManualShiguangToolRequest("StarLink", "星链", starLink), manualShareCodeRequest(starLink))
    }
}
