package com.xiaomanjun.sleepdownschedule.feature.importing

import android.app.Application
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportClarificationRequired
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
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

internal class ImportWorkflowTestApp : Application(), AiDraftReviser by renameDraft, ApplicationScopeOwner {
    override val applicationScope = MainScope()
}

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
        AiImportForegroundBridge.resetDefaultForTest()
        (context as ImportWorkflowTestApp).applicationScope.cancel()
        interaction.markCancelled()
        session.update(null)
        AiImportHistoryStore.clear(context)
    }

    @Test fun guidingPausedTextConsumesOnlyThatCandidateBeforeTransferringTheInbox() {
        val manager = AiImportTaskManager
        val settings = AiImportSettings(AiProviderPresets.deepSeek, "test")
        val id = manager.startTextImport(context, "材料", "课表", settings, defaultConfig(), session.progress.value!!)
        assertTrue(manager.submitInput(id, AgentTaskInput("稍后"), AgentMailbox.Mode.QUEUE))
        assertTrue(manager.submitInput(id, AgentTaskInput("先处理"), AgentMailbox.Mode.QUEUE))
        val candidate = manager.observeInputs(id).value.last()
        assertTrue(manager.pauseImport(context, id))
        assertNull(manager.continueQueuedInput(context, id, "missing"))
        val resumed = requireNotNull(manager.continueQueuedInput(context, id, candidate.id))
        try {
            assertEquals("先处理", session.progress.value?.userPrompt)
            assertEquals(listOf("稍后"), manager.observeInputs(resumed).value.map { it.value.text })
            assertNull(manager.continueQueuedInput(context, id, candidate.id))
        } finally {
            manager.pauseImport(context, resumed)
        }
    }

    @Test fun attachingFilesToAQueuedEditUsesTheMaterialReaderBeforeTheCandidateCloses() {
        val pending = AgentTaskInput("待修改")
        val id = interaction.mailbox.submit(pending, AgentMailbox.Mode.QUEUE)
        val withFile = AgentTaskInput("核对", files = listOf(AiImportFile(Uri.EMPTY, "课表.txt", "text/plain", byteArrayOf(1))))
        assertTrue(interaction.submitFiles(withFile, replaceId = id))
        assertFalse(interaction.acceptCandidate())
        assertEquals(listOf(withFile), interaction.acceptSteering())
        assertTrue(interaction.acceptCandidate())
        val lateId = interaction.mailbox.submit(pending, AgentMailbox.Mode.QUEUE)
        assertFalse(interaction.submitFiles(withFile, replaceId = lateId))
        assertEquals(pending, interaction.mailbox.nextQueued())
    }

    private val draft = ImportDraft(
        defaultConfig(), listOf(PeriodEntity(1, "08:00", "08:45")),
        listOf(CourseEntity(name = "初稿", teacher = null, location = null, weekday = 1,
            periods = listOf(1), weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = null))
    )

    @Test fun failedHistoryWriteLeavesThePreviewAndUnprocessedInputIntact() = runBlocking {
        val directory = context.filesDir.resolve("ai_import_history")
        check(directory.delete() && directory.createNewFile())
        try {
            interaction.mailbox.submit(AgentTaskInput("保留"), AgentMailbox.Mode.QUEUE)
            workflow.runTask(draft.config, "initial", { true }) { _, _ ->
                Result.success(AiScheduleImportResult("", "已验证", verifiedEduDraft = draft))
            }
            val progress = requireNotNull(session.progress.value)
            assertTrue(progress.error.orEmpty().contains("历史保存失败"))
            assertEquals("初稿", progress.selectedImportDraft()?.courses?.single()?.name)
            assertTrue(interaction.mailbox.paused)
            assertEquals("保留", interaction.mailbox.inputs.value.single().value.text)
            assertEquals(0, released)
        } finally {
            directory.delete()
        }
    }

    @Test fun interruptedImportKeepsItsFailureAndPreviewWhenHistoryCannotBeWritten() {
        session.publishCheckpoint("live", draft).getOrThrow()
        val directory = context.filesDir.resolve("ai_import_history")
        check(directory.delete() && directory.createNewFile())
        try {
            workflow.finishFailure(IllegalStateException("网络已断开"), "请求失败")
            val paused = requireNotNull(session.progress.value)
            assertTrue(paused.finished && interaction.mailbox.paused)
            assertEquals("网络已断开", paused.error)
            assertTrue(paused.checkpointNotice.orEmpty().contains("历史保存失败"))
            assertEquals("初稿", session.previewDraft.value?.courses?.single()?.name)
        } finally {
            directory.delete()
        }
    }

    @Test fun queuedEditsAreAppliedInOrderToOneHistoryAndReleaseOnce() = runBlocking {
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

    @Test fun foregroundServiceStartFailureRetractsPendingTaskAndLeavesSessionRetryable() {
        var shouldFailStart = true
        AiImportForegroundBridge.controller = object : AiImportForegroundController {
            override fun start(context: android.content.Context, taskId: String, status: String) {
                if (shouldFailStart) throw IllegalStateException("Foreground service start blocked")
            }
            override fun update(context: android.content.Context, taskId: String, status: String) = Unit
            override fun complete(context: android.content.Context, taskId: String, courseCount: Int) = Unit
            override fun fail(context: android.content.Context, taskId: String, message: String) = Unit
            override fun finishRouting(context: android.content.Context, taskId: String) = Unit
            override fun clearCompletion(context: android.content.Context, taskId: String?) = Unit
        }
        val settings = AiImportSettings(AiProviderPresets.deepSeek, "test")

        // First import start fails synchronously: must not throw, must retract pending run, must mark session failed.
        val initialId = AiImportTaskManager.startTextImport(
            context, "材料", "课表", settings, defaultConfig(),
            AiEduImportProgress(taskId = "seed", userPrompt = "识别")
        )
        val failedInitial = requireNotNull(session.progress.value)
        assertEquals(initialId, failedInitial.taskId)
        assertTrue(failedInitial.finished)
        assertEquals("Foreground service start blocked", failedInitial.error)
        assertFalse(AiImportTaskManager.canInterrupt(initialId))
        assertNull(AiImportTaskManager.launchPending(context, initialId))

        // Revision start also fails cleanly and can be retried once service recovers.
        val revId = AiImportTaskManager.startRevision(
            context, draft, "改名", failedInitial, settings, historicalEntryId = null
        )
        val failedRev = requireNotNull(session.progress.value)
        assertEquals(revId, failedRev.taskId)
        assertTrue(failedRev.finished)
        assertEquals("Foreground service start blocked", failedRev.error)
        assertNull(AiImportTaskManager.launchPending(context, revId))

        // Recovery succeeds on retry.
        shouldFailStart = false
        val retryId = AiImportTaskManager.startRevision(
            context, draft, "改名", failedRev, settings, historicalEntryId = null
        )
        val liveRev = requireNotNull(session.progress.value)
        assertEquals(retryId, liveRev.taskId)
        assertFalse(liveRev.finished)
        assertNull(liveRev.error)
        assertTrue(AiImportTaskManager.canInterrupt(retryId))
        AiImportTaskManager.pauseImport(context, retryId)
    }
}
