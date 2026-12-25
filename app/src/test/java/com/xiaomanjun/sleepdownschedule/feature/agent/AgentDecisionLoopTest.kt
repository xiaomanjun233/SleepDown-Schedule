package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.core.ai.AgentHarness
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class AgentDecisionLoopTest {
    private val statuses = mutableListOf<AgentRunStatus>()
    private val output = mutableListOf<String>()
    private val harness = AgentHarness(6)
    private var steering = false
    private var executions = 0
    private val session = AgentTurnToolSession(harness = harness) { call ->
        executions++
        AgentToolResult(call.id, call.name, true, "private result",
            if (call.name == AgentToolName.PROPOSE_ACTIONS) "preview $executions" else null)
    }
    private val loop = AgentDecisionLoop(harness, session, DayAgentTurnTelemetry("test") { 1L },
        false, emptySet(), { steering }, { if (it == "invalid") "please repair" else null },
        statuses::add, output::add)

    @Test fun realToolRoundsExposePublicReportsAndResumeThinkingBeforeGenerating() {
        loop.beginStep(false)
        loop.tools(listOf(AgentToolCall("settings", AgentToolName.GET_SETTINGS)), "") {}
        loop.beginStep(false)
        loop.tools(listOf(AgentToolCall("overview", AgentToolName.GET_CURRENT_OVERVIEW)), "已核对设置，接下来查看当天的课程。") {}
        loop.finish({}, { _, emit -> emit("核对完成"); "核对完成" }) { _, _ -> error("unexpected repair") }
        assertEquals(listOf("正在思考", "正在思考", "正在生成结果"),
            statuses.filter { it.phase == AgentItemPhase.WORKING }.map { it.text })
        assertEquals(listOf(AgentItemPhase.WORKING, AgentItemPhase.RUNNING, AgentItemPhase.DONE,
            AgentItemPhase.WORKING, AgentItemPhase.COMMENT, AgentItemPhase.RUNNING, AgentItemPhase.DONE,
            AgentItemPhase.WORKING), statuses.map { it.phase })
        assertEquals("已核对设置，接下来查看当天的课程。", statuses.single { it.phase == AgentItemPhase.COMMENT }.detail)
        assertFalse(statuses.toString().contains("private result"))
    }

    @Test fun newInstructionsInvalidateEvenIdenticalProposals() {
        val proposal = AgentToolCall("a", AgentToolName.PROPOSE_ACTIONS)
        steering = true
        assertEquals(AgentHarness.Next.Continue, loop.tools(listOf(proposal), "") {})
        assertTrue(output.isEmpty())
        steering = false
        loop.beginStep(steered = true)
        assertFalse(session.run(proposal).success)
        loop.tools(listOf(proposal.copy(id = "b")), "") {}
        assertEquals(listOf("preview 2"), output)
        assertEquals(AgentItemPhase.PREVIEW, statuses.last().phase)
    }

    @Test fun repeatedFactsConvergeWithoutLeakingToolResultsOrPrivateReasoning() {
        val read = AgentToolCall("a", AgentToolName.GET_SETTINGS)
        assertEquals(AgentHarness.Next.Continue, loop.tools(listOf(read), "<analysis>private</analysis>") {})
        assertEquals(AgentHarness.Next.Converge, loop.tools(listOf(read.copy(id = "b")), "") {})
        assertEquals(1, executions)
        assertEquals(AgentItemPhase.RETRIEVED, statuses.last().phase)
        assertFalse(statuses.toString().contains("private"))
        assertTrue(loop.excludedTools.contains(read.name))
    }

    @Test fun malformedFinalIsRepairedOnceAndTransportFailureIsNeverRetried() {
        var resets = 0
        var repairs = 0
        val answer = loop.finish({ resets++; output.clear() }, { _, emit -> emit("invalid"); "invalid" }) { _, issue ->
            assertNotNull(issue)
            repairs++
            "<thinking>private</thinking>ok"
        }
        assertEquals("ok", answer)
        assertEquals(listOf(answer), output)
        val failure = runCatching {
            loop.finish({ resets++ }, { _, _ -> throw IOException() }) { _, _ -> repairs++; "unexpected" }
        }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(1, resets)
        assertEquals(1, repairs)
    }

    @Test fun planFeedbackAndEmptyRepliesHaveSeparateLimits() {
        assertEquals(AgentHarness.Next.Continue, loop.answer("") { fail() })
        var feedback = 0
        repeat(5) { assertEquals(AgentHarness.Next.Continue, loop.answer("invalid") { feedback++ }) }
        assertEquals(AgentHarness.Next.Converge, loop.answer("invalid") { feedback++ })
        assertEquals(6, feedback)
        assertTrue(output.isEmpty())
    }
}
