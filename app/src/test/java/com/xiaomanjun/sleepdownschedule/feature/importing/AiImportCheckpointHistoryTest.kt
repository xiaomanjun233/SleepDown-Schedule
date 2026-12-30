package com.xiaomanjun.sleepdownschedule.feature.importing
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import android.app.Application
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, application = Application::class, sdk = [28])
class AiImportCheckpointHistoryTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val session = AiEduImportProgressSession

    private fun draft(name: String) = ImportDraft(defaultConfig(), listOf(PeriodEntity(1, "08:00", "08:45")),
        listOf(CourseEntity(name = name, teacher = null, location = null, weekday = 1, periods = listOf(1),
            weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = null)), ImportDraftSource.AI_EDU)

    @Before fun prepare() {
        AiImportHistoryStore.clear(context)
        session.beginTask(AiEduImportProgress(taskId = "persisted-task"))
    }

    @Test fun identicalDraftsFromSeparateTasksKeepIndependentHistoryAndRevisions() {
        val original = draft("同一门课")
        val first = AiEduImportProgress(taskId = "first", finished = true)
        val second = AiEduImportProgress(taskId = "second", finished = true)
        AiImportHistoryStore.record(context, original, first)
        AiImportHistoryStore.record(context, original, second)
        assertEquals(setOf("first", "second"), AiImportHistoryStore.load(context).map { it.context?.taskId }.toSet())
        AiImportHistoryStore.updateMatching(context, original, draft("修改后"), second.copy(taskId = "third"))
        val entries = AiImportHistoryStore.load(context)
        assertEquals(3, entries.size)
        for (entry in entries.filter { it.context?.taskId != "third" }) {
            assertEquals("同一门课", AiImportHistoryStore.restore(entry, defaultConfig()).getOrThrow().courses.single().name)
        }
    }

    @After fun cleanup() {
        session.update(null)
        AiImportHistoryStore.clear(context)
    }

    @Test fun toolPhasesSurviveHistoryWithoutInterpretingTheNewLabel() {
        val reports = listOf(
            AiImportReport("自定义 · 未完成", AiImportReportKind.EXECUTION, AgentItemPhase.DONE),
            AiImportReport("读取材料", AiImportReportKind.EXECUTION, AgentItemPhase.FAILED),
            AiImportReport("查找 · 已复用", AiImportReportKind.EXECUTION)
        )
        AiImportHistoryStore.record(context, draft("测试"), session.progress.value!!.copy(activityReports = reports))
        val restored = AiImportHistoryStore.load(context).single().context!!.activityReports
        assertEquals(reports, restored)
        val rows = restored.map { aiImportStepStatus(it.text, it.phase) }
        assertEquals("自定义 · 未完成", rows.first().text)
        assertEquals(listOf(AgentItemPhase.DONE, AgentItemPhase.FAILED, AgentItemPhase.RETRIEVED), rows.map { it.phase })
    }

    @Config(sdk = [28, 35])
    @Test fun successiveMilestonesUpdateOneHistoryRowAndReopenAllValidatedVersions() {
        val firstDraft = draft("第一阶段")
        val first = session.publishCheckpoint("persisted-task", firstDraft).getOrThrow()
        AiImportHistoryStore.record(context, firstDraft, session.progress.value)
        val id = AiImportHistoryStore.load(context).single().id
        val secondDraft = draft("第二阶段")
        session.publishCheckpoint("persisted-task", secondDraft).getOrThrow()
        AiImportHistoryStore.updateMatching(context, firstDraft, secondDraft, session.progress.value!!)
        val revised = AiImportHistoryStore.load(context).single()
        assertEquals("第二阶段", AiImportHistoryStore.restore(revised, defaultConfig()).getOrThrow().courses.single().name)
        session.selectCheckpoint("persisted-task", first.id).getOrThrow()
        AiImportHistoryStore.updateMatching(context, secondDraft, firstDraft, session.progress.value!!)
        val restored = AiImportHistoryStore.load(context).single()
        assertEquals(id, restored.id)
        assertEquals(2, restored.context!!.checkpoints.size)
        assertEquals(first.id, restored.context!!.selectedCheckpointId)
        assertEquals("第一阶段", AiImportHistoryStore.restore(restored, defaultConfig()).getOrThrow().courses.single().name)
        assertFalse(restored.context!!.finished)
    }

    @Test fun confirmedRegularImportsShareHistoryAndCanSeedTheSameRevisionWorkspace() {
        val aiDraft = draft("AI 导入课程")
        session.publishCheckpoint("persisted-task", aiDraft).getOrThrow()
        AiImportHistoryStore.record(context, aiDraft, session.progress.value)
        val regular = draft("普通口令课程").copy(source = ImportDraftSource.STANDARD)
        AiImportHistoryStore.record(context, regular, progress = null, sourceSummary = "常规导入")
        AiImportHistoryStore.record(context, regular, progress = null, sourceSummary = "常规导入")

        val history = AiImportHistoryStore.load(context)
        assertEquals(3, history.size)
        assertNotEquals(history[0].id, history[1].id)
        assertEquals("常规导入", history.first().sourceSummary)
        val restored = AiImportHistoryStore.restore(history.first(), defaultConfig()).getOrThrow()
        assertEquals(ImportDraftSource.STANDARD, restored.source)
        val progress = historyConversationProgress(history.first(), restored)
        assertTrue(progress.userPrompt.isBlank())
        assertTrue(progress.attachmentTitle.isBlank())
        val workspace = ensureImportCheckpoint(progress, restored)
        assertEquals("普通口令课程", workspace.checkpoints.single().restore().getOrThrow().courses.single().name)
        assertEquals(ImportDraftSource.AI_EDU,
            AiImportHistoryStore.restore(history.last(), defaultConfig()).getOrThrow().source)
    }

    @Test fun staleBackgroundWriteCannotUndoPersistedManualEditOrCreateAnotherRow() {
        val original = draft("原始")
        val first = session.publishCheckpoint("persisted-task", original).getOrThrow()
        val stale = session.progress.value!!
        AiImportHistoryStore.record(context, original, stale)
        val edited = session.editCheckpointJson("persisted-task", first.id,
            draftToPayload(draft("用户修订")).toString()).getOrThrow()
        AiImportHistoryStore.updateMatching(context, original, session.previewDraft.value!!, session.progress.value!!)
        AiImportHistoryStore.updateMatching(context, original, original, stale)
        val entry = AiImportHistoryStore.load(context).single()
        assertEquals(edited.id, entry.context!!.selectedCheckpointId)
        assertTrue(entry.context!!.checkpointSelectionLocked)
        assertEquals("用户修订", AiImportHistoryStore.restore(entry, defaultConfig()).getOrThrow().courses.single().name)
        assertEquals(edited.payload, entry.payload)
    }

    @Test fun persistedInterruptedMilestoneRemainsRecoverableWithoutTheLiveSession() {
        val original = draft("停止前已完成的课表")
        val first = session.publishCheckpoint("persisted-task", original).getOrThrow()
        session.updateActiveTask("persisted-task") { it.copy(finished = true, awaitingUserInput = true) }
        AiImportHistoryStore.record(context, original, session.progress.value)
        session.update(null)
        val entry = AiImportHistoryStore.load(context).single()
        val restored = AiImportHistoryStore.restore(entry, defaultConfig()).getOrThrow()
        assertEquals(original.courses, restored.courses)
        assertEquals(first.id, entry.context!!.checkpoints.single().id)
        assertTrue(entry.context!!.awaitingUserInput)
        session.beginTask(entry.context!!.copy(taskId = "continued", finished = false, awaitingUserInput = false),
            restored, preserveCheckpointsFromTaskId = entry.context!!.taskId)
        assertEquals(first.id, session.progress.value!!.selectedCheckpointId)
        assertEquals(original.courses, session.previewDraft.value!!.courses)
    }

    @Test fun delayedPredecessorSaveCannotOverwriteSuccessorOrCreateADuplicate() {
        val original = draft("旧任务")
        session.publishCheckpoint("persisted-task", original).getOrThrow()
        val predecessor = session.progress.value!!
        AiImportHistoryStore.record(context, original, predecessor)
        val id = AiImportHistoryStore.load(context).single().id
        session.beginTask(predecessor.copy(taskId = "revision-task"), original, "persisted-task")
        val revised = draft("新任务")
        session.publishCheckpoint("revision-task", revised).getOrThrow()
        val successor = session.progress.value!!
        AiImportHistoryStore.update(context, id, revised, successor)
        AiImportHistoryStore.update(context, id, original, predecessor)
        AiImportHistoryStore.updateMatching(context, original, original, predecessor)
        AiImportHistoryStore.record(context, original, predecessor)
        val entry = AiImportHistoryStore.load(context).single()
        assertEquals(id, entry.id)
        assertEquals("revision-task", entry.context!!.taskId)
        assertEquals("新任务", AiImportHistoryStore.restore(entry, defaultConfig()).getOrThrow().courses.single().name)
    }
}
