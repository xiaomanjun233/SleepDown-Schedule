package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiImportSessionMachineTest {
    private val sampleDraft = ImportDraft(
        config = defaultConfig(),
        periods = listOf(PeriodEntity(1, "08:00", "08:45")),
        courses = listOf(
            CourseEntity(
                name = "高等数学",
                teacher = "张老师",
                location = "A101",
                weekday = 1,
                periods = listOf(1),
                weeks = listOf(1, 2),
                weekParity = WeekParity.ALL,
                note = null,
            )
        )
    )

    @Test
    fun pauseTransitionCapturesLiveReasoningAndRejectsLateCallbacks() {
        val machine = AiImportSessionMachine()
        machine.beginTask(AiEduImportProgress(taskId = "t1", userPrompt = "导入课表"))
        assertEquals(AiImportPhase.RUNNING, machine.state.value.phase)

        val emitReasoning = machine.beginReasoning("t1")
        emitReasoning("正在识别周一课程")
        assertEquals("正在识别周一课程", machine.state.value.liveReasoning.text)

        var mailboxPaused = false
        val paused = machine.pauseTask("t1") { mailboxPaused = true }
        assertNotNull(paused)
        assertTrue(mailboxPaused)
        assertEquals(AiImportPhase.WAITING_FOR_INPUT, machine.state.value.phase)
        assertEquals("正在识别周一课程", paused?.reasoningOutput)

        // Late reasoning, input, and active task updates are all rejected after pause.
        emitReasoning("过期推理")
        assertEquals("正在识别周一课程", machine.liveReasoning.value.text)
        assertFalse(machine.acceptActiveInput("t1") { true })
        assertNull(machine.updateActiveTask("t1") { it.copy(liveSummary = "stale") })
        assertNull(machine.pauseTask("t1"))
    }

    @Test
    fun clarificationTransitionStoresQuestionsAndClosesActivePhase() {
        val machine = AiImportSessionMachine()
        machine.beginTask(AiEduImportProgress(taskId = "t2"))
        val emitReasoning = machine.beginReasoning("t2")
        emitReasoning("缺少开学日期")

        var pausedCount = 0
        val waiting = machine.requestClarification(
            taskId = "t2",
            questions = listOf("本学期开学日期是哪一天？"),
            summary = "需要补充信息",
            onPaused = { pausedCount++ }
        )
        assertNotNull(waiting)
        assertEquals(1, pausedCount)
        assertEquals(AiImportPhase.WAITING_FOR_INPUT, machine.state.value.phase)
        assertEquals(listOf("本学期开学日期是哪一天？"), waiting?.clarificationQuestions)
        assertEquals("缺少开学日期", waiting?.reasoningOutput)
        assertNull(waiting?.error)
    }

    @Test
    fun completeAndHistoryFailurePreservePreviewAndGateOnGeneration() {
        val machine = AiImportSessionMachine()
        machine.beginTask(AiEduImportProgress(taskId = "t3"))
        machine.publishCheckpoint("t3", sampleDraft, "识别结果").getOrThrow()
        assertEquals("高等数学", machine.state.value.previewDraft?.courses?.single()?.name)

        val completed = requireNotNull(
            machine.completeTask("t3") {
                it.copy(steps = it.steps + "完成", liveSummary = "完成")
            }
        )
        assertEquals(AiImportPhase.COMPLETED, machine.state.value.phase)
        assertEquals("高等数学", machine.state.value.previewDraft?.courses?.single()?.name)

        // A stale completed generation is rejected.
        var staleRan = false
        assertFalse(
            machine.failCompletedHistorySave(completed.copy(checkpointGeneration = completed.checkpointGeneration - 1), "stale") {
                staleRan = true
            }
        )
        assertFalse(staleRan)

        // Matching completed generation transitions to FAILED while retaining the preview.
        var paused = false
        assertTrue(
            machine.failCompletedHistorySave(completed, "历史保存失败") {
                paused = true
            }
        )
        assertTrue(paused)
        assertEquals(AiImportPhase.FAILED, machine.state.value.phase)
        assertEquals("历史保存失败", machine.state.value.progress?.error)
        assertEquals("高等数学", machine.state.value.previewDraft?.courses?.single()?.name)
    }

    @Test
    fun failTransitionRecordsErrorAndClearsConfirmationActions() {
        val machine = AiImportSessionMachine()
        var confirmed = 0
        val confirmation = machine.beginConfirmation(AiEduImportProgress(), onConfirm = { confirmed++ })
        machine.beginTask(AiEduImportProgress(taskId = "t4"))

        var paused = false
        val failed = machine.failTask(
            taskId = "t4",
            step = "请求失败",
            message = "连接超时",
            reasoningOutput = "已解析部分",
            aiOutput = "partial",
            onPaused = { paused = true }
        )
        assertNotNull(failed)
        assertTrue(paused)
        assertEquals(AiImportPhase.FAILED, machine.state.value.phase)
        assertEquals("连接超时", failed?.error)
        assertEquals("已解析部分", failed?.reasoningOutput)
        assertEquals("partial", failed?.aiOutput)
        assertFalse(machine.confirmWithPrompt(confirmation))
        assertEquals(0, confirmed)
    }

    @Test
    fun replacedConfirmationRejectsStaleActionsAndUsesConfirmedSnapshot() {
        val machine = AiImportSessionMachine()
        val a = machine.beginConfirmation(AiEduImportProgress(), onConfirm = { error("stale") })
        var sent: AiEduImportProgress? = null
        val b = machine.beginConfirmation(AiEduImportProgress(attachmentTitle = "B"), onConfirm = { sent = it })
        assertTrue(a.isNotBlank() && b.isNotBlank() && a != b)
        assertFalse(machine.cancel(a))
        assertFalse(machine.confirmWithPrompt(a, "A"))
        assertFalse(machine.confirmWithPrompt(""))
        assertTrue(machine.confirmWithPrompt(b, "B prompt"))
        assertEquals("B", sent?.attachmentTitle)
        assertEquals("B prompt", sent?.userPrompt)
        assertFalse(machine.cancel(b))
        assertFalse(machine.confirmWithPrompt(b))
    }

    @Test
    fun aggregateStateTracksFinalImportRequestsAtomically() {
        val machine = AiImportSessionMachine()
        machine.requestFinalImport(sampleDraft, createNewSchedule = true, expectedScheduleId = 1)
        val req = requireNotNull(machine.state.value.finalImportRequest)
        assertTrue(req.createNewSchedule)
        assertTrue(machine.claimFinalImportRequest(req))
        assertFalse(machine.claimFinalImportRequest(req))
        assertNull(machine.state.value.finalImportRequest)
    }
}
