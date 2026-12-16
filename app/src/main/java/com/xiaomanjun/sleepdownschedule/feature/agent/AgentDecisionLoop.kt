package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.core.ai.AgentHarness
import com.xiaomanjun.sleepdownschedule.core.ai.AgentGenerating
import com.xiaomanjun.sleepdownschedule.core.ai.AgentThinking
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import java.util.concurrent.CancellationException

/** One policy for both transports. The adapter retains its own opaque items and wire pairing. */
internal class AgentDecisionLoop(
    private val harness: AgentHarness,
    private val session: AgentTurnToolSession,
    private val telemetry: DayAgentTurnTelemetry,
    private val importWorkspace: Boolean,
    cachedTools: Set<AgentToolName>,
    private val hasSteering: () -> Boolean,
    private val validate: (String) -> String?,
    private val onStatus: (AgentRunStatus) -> Unit,
    private val onDelta: (String) -> Unit
) {
    private val completed = cachedTools.toMutableSet()
    private val evidence = mutableSetOf<String>()
    private var outputRetry = false
    private var repairs = 0
    val excludedTools: Set<AgentToolName> get() = completed

    val instruction: String get() {
        val task = if (importWorkspace) ImportDraftTaskStage else DayAgentPrompts.TaskStage
        val stage = if (evidence.isEmpty()) task else task + "\n" + DayAgentPrompts.ToolProgress
        if (!outputRetry) return stage
        return stage + "\n\n" + if (importWorkspace) {
            "上一轮没有完整正文。继续用导入工具核对并修改草稿，或总结已校验的阶段。不要输出应用操作计划。"
        } else DayAgentPrompts.TaskOutputRetry
    }

    fun beginStep(steered: Boolean) {
        harness.ensureActive()
        if (steered) {
            session.steeringAccepted()
            evidence.clear()
            outputRetry = false
            onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING, "已收到补充要求", phase = AgentItemPhase.DONE))
        }
        onStatus(AgentThinking)
    }

    fun answer(content: String, feedback: (String) -> Unit): AgentHarness.Next<String> {
        harness.ensureActive()
        if (hasSteering()) return AgentHarness.Next.Continue
        val answer = usableAgentAnswer(visibleAgentAnswer(content))
        if (answer == null) {
            if (outputRetry) return AgentHarness.Next.Converge
            outputRetry = true
            onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING, "重新请求完整答复"))
            return AgentHarness.Next.Continue
        }
        val problem = validate(answer)
        if (problem != null) {
            onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING, "根据校验结果修正计划"))
            feedback(problem)
            return if (++repairs >= 6) AgentHarness.Next.Converge else AgentHarness.Next.Continue
        }
        return publish(answer)
    }

    fun tools(
        calls: List<AgentToolCall>,
        commentary: String,
        record: (List<AgentToolResult>) -> Unit
    ): AgentHarness.Next<String> {
        harness.ensureActive()
        require(calls.isNotEmpty() && calls.size <= 256) { "本轮工具调用数量异常" }
        importAgentProgressDetails(commentary).forEach { text ->
            onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING, "中途报告", text, AgentItemPhase.COMMENT))
        }
        var newEvidence = false
        val results = calls.map { call ->
            val fresh = evidence.add(call.cacheKey())
            if (fresh) newEvidence = true
            val result = runTool(call, calls.size)
            if (result.success && call.name.isOneShotPerTurn) completed += call.name
            result
        }
        telemetry.recordToolResults(results)
        record(results)
        if (hasSteering()) return AgentHarness.Next.Continue
        results.singleOrNull()?.proposedAnswer?.let { return publish(it) }
        return if (newEvidence || importWorkspace) AgentHarness.Next.Continue else AgentHarness.Next.Converge
    }

    private fun runTool(call: AgentToolCall, batchSize: Int): AgentToolResult {
        harness.ensureActive()
        val status = call.name.runStatus()
        val started = System.nanoTime()
        onStatus(status.copy(phase = AgentItemPhase.RUNNING))
        var phase = AgentItemPhase.FAILED
        var reused = false
        try {
            val result = if (call.name == AgentToolName.PROPOSE_ACTIONS && batchSize != 1) {
                AgentToolResult(call.id, call.name, false, "请在读完事实后单独调用 PROPOSE_ACTIONS，一次提交完整计划。")
            } else session.run(call) { reused = true }
            phase = when {
                !result.success -> AgentItemPhase.FAILED
                result.proposedAnswer != null -> AgentItemPhase.PREVIEW
                reused -> AgentItemPhase.RETRIEVED
                else -> AgentItemPhase.DONE
            }
            return result
        } catch (cancelled: CancellationException) {
            phase = AgentItemPhase.STOPPED
            throw cancelled
        } finally {
            onStatus(status.copy(phase = phase, elapsedMillis = (System.nanoTime() - started) / 1_000_000))
        }
    }

    /** Convergence removes tools. Only malformed output gets one repair, never a failed transport. */
    fun finish(
        onReset: () -> Unit,
        stream: (instruction: String, delta: (String) -> Unit) -> String,
        repair: (instruction: String, problem: AgentPlanValidationException?) -> String
    ): String {
        harness.ensureActive()
        onStatus(AgentGenerating)
        telemetry.finalAnswerStarted()
        val finalStage = if (importWorkspace) {
            "根据已通过本地校验的导入阶段总结结果；尚未保存到课表。不要输出工具协议或未执行的新计划。"
        } else DayAgentPrompts.FinalAnswerStage
        val gate = AgentFinalOutputGate(onDelta)
        try {
            harness.ensureActive()
            telemetry.requestStarted()
            val answer = visibleAgentAnswer(gate.finish(stream(finalStage, gate::accept)))
            if (usableAgentAnswer(answer) == null) throw AgentProtocolViolationException()
            harness.ensureActive()
            validate(answer)?.let { throw AgentPlanValidationException(answer, it) }
            return answer
        } catch (error: Exception) {
            if (error !is MissingAgentBodyException && error !is AgentProtocolViolationException &&
                error !is AgentPlanValidationException) throw error
            onReset()
            val problem = error as? AgentPlanValidationException
            onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING,
                if (problem != null) "根据校验结果修正计划" else "修正输出格式"))
            val correction = if (importWorkspace) {
                "只总结已校验的草稿阶段。不要输出工具协议、JSON、新计划或声称已保存。"
            } else DayAgentPrompts.FinalAnswerProtocolRetry
            harness.ensureActive()
            telemetry.requestStarted()
            val content = visibleAgentAnswer(repair("$finalStage\n\n$correction", problem))
            harness.ensureActive()
            if (content.isBlank()) throw MissingAgentBodyException()
            if (usableAgentAnswer(content) == null) throw AgentProtocolViolationException()
            val checked = if (validate(content) == null) content else AgentPlanRepairLimitMessage
            onDelta(checked)
            return checked
        }
    }

    private fun publish(answer: String): AgentHarness.Next<String> {
        harness.ensureActive()
        if (hasSteering()) return AgentHarness.Next.Continue
        onDelta(answer)
        return AgentHarness.Next.Complete(answer)
    }
}
