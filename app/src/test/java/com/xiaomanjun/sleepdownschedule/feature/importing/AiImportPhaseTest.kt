package com.xiaomanjun.sleepdownschedule.feature.importing

import org.junit.Assert.*
import org.junit.Test

class AiImportPhaseTest {
    @Test fun pausedAndFailedTurnsRejectLateUpdatesButConfirmationKeepsItsCallbackWindow() {
        val running = AiEduImportProgress(taskId = "test")
        val confirming = running.copy(awaitingConfirmation = true)
        val completed = running.copy(finished = true)
        val paused = completed.copy(awaitingUserInput = true)
        val failed = completed.copy(error = "failed")
        assertEquals(AiImportPhase.entries, listOf(running, confirming, paused, completed, failed).map { it.phase })
        val session = AiEduImportProgressSession
        try {
            session.beginTask(confirming)
            assertTrue(session.acceptActiveInput("test") { true })
            val update = session.beginReasoning("test")
            for (inactive in listOf(paused, failed, completed, paused.copy(finished = false))) {
                session.update(inactive)
                update("late")
                assertEquals("", session.liveReasoning.value.text)
                assertFalse(session.acceptActiveInput("test") { true })
                assertNull(session.updateActiveTask("test") { running })
            }
        } finally {
            session.update(null)
        }
    }
}
