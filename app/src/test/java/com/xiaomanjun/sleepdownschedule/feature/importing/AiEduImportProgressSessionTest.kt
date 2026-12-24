package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.*

import com.xiaomanjun.sleepdownschedule.feature.agent.*

import org.junit.Assert.assertEquals
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon

class AiEduImportProgressSessionTest {
    @Test
    fun importStepsUseAgentExecutionVocabulary() {
        val statuses = aiEduAgentRunStatuses(
            AiEduImportProgress(
                steps = listOf("DOM 深度抓取", "已读取 AI 配置", "本地校验通过")
            )
        )

        assertEquals(AgentRunStatusIcon.SEARCH, statuses[0].icon)
        assertEquals(AgentRunStatusIcon.SETTINGS, statuses[1].icon)
        assertEquals(AgentRunStatusIcon.SCHEDULE, statuses[2].icon)
    }

    @Test
    fun queuedContinuationCannotReopenARecalledOrReplacedTurn() {
        val session = AiEduImportProgressSession
        val completed = AiEduImportProgress(taskId = "original", finished = true, checkpointGeneration = 3L)
        try {
            session.update(completed)
            var accepted = 0
            session.withCompletedTurn(completed) { accepted++ }
            session.update(completed.copy(checkpointGeneration = 4L))
            session.withCompletedTurn(completed) { accepted++ }
            session.update(completed.copy(taskId = "next"))
            session.withCompletedTurn(completed) { accepted++ }
            assertEquals(1, accepted)
            assertEquals("next", session.progress.value?.taskId)
        } finally {
            session.update(null)
        }
    }

    @Test
    fun closedOrReplacedTasksRejectInputBeforeItReachesTheInbox() {
        val session = AiEduImportProgressSession
        var accepted = 0
        fun send() = session.acceptActiveInput("initial") { accepted++; true }
        try {
            session.beginTask(AiEduImportProgress(taskId = "initial"))
            assertEquals(true, send())
            session.updateActiveTask("initial") { it.copy(finished = true) }
            assertEquals(false, send())
            session.beginTask(AiEduImportProgress(taskId = "replacement"))
            assertEquals(false, send())
            assertEquals(1, accepted)
        } finally {
            session.update(null)
        }
    }

    @Test
    fun choosingAnActionConsumesEveryCallback() {
        var confirmCount = 0
        var cancelCount = 0
        val id = AiEduImportProgressSession.beginConfirmation(AiEduImportProgress(),
            onConfirm = { confirmCount++ },
            onCancel = { cancelCount++ }
        )

        AiEduImportProgressSession.confirmWithPrompt(id)
        AiEduImportProgressSession.confirmWithPrompt(id)
        AiEduImportProgressSession.cancel(id)

        assertEquals(1, confirmCount)
        assertEquals(0, cancelCount)
    }

    @Test
    fun terminalProgressReleasesCapturedActions() {
        var invoked = 0
        val id = AiEduImportProgressSession.beginConfirmation(AiEduImportProgress(), onConfirm = { invoked++ })

        AiEduImportProgressSession.update(
            AiEduImportProgress(
                steps = listOf("本地校验通过"),
                finished = true
            )
        )
        AiEduImportProgressSession.confirmWithPrompt(id)

        assertEquals(0, invoked)
    }
}
