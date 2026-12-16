package com.xiaomanjun.sleepdownschedule.core.ai

import kotlinx.serialization.Serializable

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.agent.AgentRunStatus")
data class AgentRunStatus(
    val icon: AgentRunStatusIcon,
    val text: String,
    val detail: String? = null,
    val phase: AgentItemPhase = AgentItemPhase.LEGACY,
    val elapsedMillis: Long? = null
)

@Serializable
enum class AgentItemPhase { LEGACY, WORKING, COMMENT, RUNNING, DONE, RETRIEVED, FAILED, PREVIEW, STOPPED }

internal val AgentThinking = AgentRunStatus(AgentRunStatusIcon.THINKING, "正在思考", phase = AgentItemPhase.WORKING)
internal val AgentGenerating = AgentRunStatus(AgentRunStatusIcon.THINKING, "正在生成结果", phase = AgentItemPhase.WORKING)

/** A working phase is transient. A tool's terminal event replaces its own running row. */
internal fun List<AgentRunStatus>.withAgentStatus(next: AgentRunStatus): List<AgentRunStatus> {
    val last = lastOrNull() ?: return listOf(next)
    if (last == next && next.phase != AgentItemPhase.RUNNING) return this
    if (last.phase == AgentItemPhase.RUNNING && next.phase == AgentItemPhase.WORKING) return this
    val rows = if (last.phase == AgentItemPhase.WORKING) dropLast(1) else this
    // Tools are serial, but a nested authorization check can publish a status before the result.
    when (next.phase) {
        AgentItemPhase.DONE, AgentItemPhase.FAILED, AgentItemPhase.RETRIEVED,
        AgentItemPhase.PREVIEW, AgentItemPhase.STOPPED -> {
            val index = rows.indexOfLast { it.phase == AgentItemPhase.RUNNING && it.text == next.text }
            if (index >= 0) return rows.toMutableList().apply { this[index] = next }
        }
        else -> Unit
    }
    return rows + next
}

internal fun List<AgentRunStatus>.settledAgentTrace(stopped: Boolean = false): List<AgentRunStatus> =
    filterNot { it.phase == AgentItemPhase.WORKING }.map {
        if (it.phase != AgentItemPhase.RUNNING) it
        else it.copy(phase = if (stopped) AgentItemPhase.STOPPED else AgentItemPhase.FAILED)
    }

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.agent.AgentRunStatusIcon")
enum class AgentRunStatusIcon {
    OVERVIEW,
    SEARCH,
    SCHEDULE,
    PERIOD,
    SETTINGS,
    THINKING
}
