package com.xiaomanjun.sleepdownschedule.feature.importing

import android.app.Application
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportClarificationRequired
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Exercise the real checkpoint and history path without a provider, socket or application database. */
private val renameDraft = AiDraftReviser { _, draft, instruction, _, _, _, _, _, _ ->
    val renamed = draft.copy(courses = listOf(draft.courses.single().copy(name = instruction)))
    AiScheduleImportResult(draftToPayload(renamed).toString(), "已更新课程")
}

internal class ImportWorkflowTestApp : Application(), AiDraftReviser by renameDraft

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, application = ImportWorkflowTestApp::class, sdk = [35])
class AiImportWorkflowTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val session = AiEduImportProgressSession
    private val interaction = AiImportInteraction("识别")
    private var released = 0
    private val workflow by lazy {
        AiImportWorkflow(context, "live", interaction, AiImportSettings(AiProviderPresets.deepSeek, "test")) {
            released++
        }
    }

    @Before fun start() {
        AiImportHistoryStore.clear(context)
        session.beginTask(AiEduImportProgress(taskId = "live", userPrompt = "识别"))
    }

    @After fun cleanup() {
        interaction.markCancelled()
        session.update(null)
        AiImportHistoryStore.clear(context)
    }

    @Test fun queuedEditsAreAppliedInOrderToOneHistoryAndReleaseOnce() = runBlocking {
        val draft = ImportDraft(
            defaultConfig(), listOf(PeriodEntity(1, "08:00", "08:45")),
            listOf(CourseEntity(name = "初稿", teacher = null, location = null, weekday = 1,
                periods = listOf(1), weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = null))
        )
        val changes = listOf("修改甲", "修改乙", "修改丙")
        changes.forEach { interaction.mailbox.submit(AgentTaskInput(it), AgentMailbox.Mode.QUEUE) }
        workflow.runTask(draft.config, "initial", { true }) { _, _ ->
            Result.success(AiScheduleImportResult("", "已验证", verifiedEduDraft = draft))
        }
        val done = requireNotNull(session.progress.value)
        assertNull(done.error)
        assertTrue(done.finished)
        assertEquals(listOf("识别", "修改甲", "修改乙"), done.conversationTurns.map { it.userPrompt })
        assertEquals(changes.last(), done.userPrompt)
        assertEquals(changes.last(), done.selectedImportDraft()?.courses?.single()?.name)
        val saved = AiImportHistoryStore.load(context).single()
        assertEquals(changes.last(), saved.prompt)
        assertEquals(changes.last(), saved.context?.userPrompt)
        assertEquals(done.selectedCheckpointId, saved.context?.selectedCheckpointId)
        assertEquals(changes.last(), AiImportHistoryStore.restore(saved, defaultConfig()).getOrThrow().courses.single().name)
        assertTrue(interaction.mailbox.inputs.value.isEmpty())
        assertEquals(1, released)
    }

    @Test fun clarificationPausesPendingInputAndKeepsItAvailableToResume() = runBlocking {
        interaction.mailbox.submit(AgentTaskInput("稍后继续"), AgentMailbox.Mode.QUEUE)
        workflow.runTask(defaultConfig(), "initial", { true }) { _, _ ->
            Result.failure(AiImportClarificationRequired(listOf("学期从哪天开始？")))
        }
        val paused = requireNotNull(session.progress.value)
        assertTrue(paused.awaitingUserInput)
        assertTrue(paused.finished)
        assertNull(paused.error)
        assertTrue(interaction.mailbox.paused)
        assertNull(interaction.mailbox.nextQueued())
        interaction.mailbox.resume()
        assertEquals("稍后继续", interaction.mailbox.nextQueued()?.text)
        assertEquals(0, released)
    }

    @Test fun lateFailureCannotPauseACompletedOrReassignedMailbox() {
        val finished = requireNotNull(session.progress.value).copy(finished = true)
        session.update(finished)
        workflow.finishFailure(IllegalStateException("late"), "失败")
        assertFalse(interaction.mailbox.paused)
        session.beginTask(AiEduImportProgress(taskId = "next"))
        workflow.finishFailure(IllegalStateException("stale"), "失败")
        assertFalse(interaction.mailbox.paused)
        assertEquals("next", session.progress.value?.taskId)
        assertNull(session.progress.value?.error)
    }
}
