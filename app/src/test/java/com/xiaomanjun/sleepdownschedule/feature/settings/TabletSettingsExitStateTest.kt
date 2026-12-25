package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletSettingsExitStateTest {
    private var page = SettingsPage.Schedule
    private var dirty = true
    private val exit = TabletSettingsExitState({ page }, { dirty }, { page = SettingsPage.Schedule })
    private val visited = mutableListOf<String>()
    private fun request(destination: String) = exit.request { visited += destination }

    @Test fun repeatedBackCannotReplaceTheFirstDestinationAndCompletionIsConsumedOnce() {
        request("week")
        val first = requireNotNull(exit.requestFor(page))
        request("finish")
        assertSame(first, exit.requestFor(page))
        dirty = false
        assertTrue(exit.interceptsBack)
        first.finish(true)
        first.finish(true)
        assertEquals(listOf("week"), visited)
        assertFalse(exit.interceptsBack)
    }

    @Test fun continueEditingOrFailedSaveLeavesDraftAndLateReplyCannotApproveRetry() {
        request("day")
        val rejected = requireNotNull(exit.requestFor(page))
        rejected.finish(false)
        assertFalse(exit.awaitingDecision)
        assertTrue(exit.interceptsBack)
        request("week")
        val retry = requireNotNull(exit.requestFor(page))
        assertTrue(retry.id > rejected.id)
        rejected.finish(true)
        assertTrue(visited.isEmpty())
        assertSame(retry, exit.requestFor(page))
        retry.finish(true)
        assertEquals(listOf("week"), visited)
    }

    @Test fun leavingADetailKeepsTheDraftButLeavingSettingsFirstReturnsToItsEditor() {
        page = SettingsPage.ScheduleAdjustments
        exit.request(checkScheduleDraft = false) { visited += "pop" }
        request("day")
        assertEquals(SettingsPage.Schedule, page)
        assertNull(exit.requestFor(SettingsPage.ScheduleAdjustments))
        assertEquals(listOf("pop"), visited)
        requireNotNull(exit.requestFor(page)).finish(true)
        assertEquals(listOf("pop", "day"), visited)
    }

    @Test fun adjustmentSaveAndRoutineEditorBlockNavigationWithoutQueuingIt() {
        dirty = false
        page = SettingsPage.ScheduleAdjustments
        exit.adjustmentsSaving = true
        assertTrue(exit.interceptsBack)
        request("settings")
        exit.adjustmentsSaving = false
        page = SettingsPage.PeriodSchemes
        exit.setInterception(page, true)
        request("import")
        assertFalse(exit.awaitingDecision)
        exit.setInterception(page, false)
        assertFalse(exit.interceptsBack)
        request("week")
        assertEquals(listOf("week"), visited)
    }

    @Test fun currentDetailGetsTheFirstChanceToCancelAndOutgoingFlagsAreIgnored() {
        page = SettingsPage.SpecialCourses
        exit.setInterception(page, true)
        request("day")
        assertNull(exit.requestFor(SettingsPage.Schedule))
        requireNotNull(exit.requestFor(page)).finish(false)
        page = SettingsPage.Schedule
        dirty = false
        request("week")
        assertEquals(listOf("week"), visited)
    }

    @Test fun disposalOrPageReplacementInvalidatesDelayedCallbacks() {
        request("day")
        val disposed = requireNotNull(exit.requestFor(page))
        exit.cancel()
        request("week")
        disposed.finish(true)
        val outgoing = requireNotNull(exit.requestFor(page))
        page = SettingsPage.General
        outgoing.finish(true)
        assertTrue(visited.isEmpty())
        assertFalse(exit.awaitingDecision)
    }
}
