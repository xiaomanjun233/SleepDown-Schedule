package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.core.ai.settledAgentTrace
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val AgentRunTraceJson = Json { ignoreUnknownKeys = true }
private val AgentRunTraceMarker = Regex(
    "<agent_run_trace>([\\s\\S]*?)</agent_run_trace>",
    RegexOption.IGNORE_CASE
)

internal data class AgentStoredMessage(
    val content: String,
    val statuses: List<AgentRunStatus>
)

/**
 * Execution summaries are persisted with the visible answer so a completed turn remains
 * inspectable after the in-memory runner is released. They are application metadata, not model
 * reasoning, and are removed again before conversation history is sent to a provider.
 */
internal fun agentMessageWithRunTrace(
    content: String,
    statuses: List<AgentRunStatus>
): String {
    val usefulStatuses = statuses.settledAgentTrace()
    if (usefulStatuses.isEmpty()) return content
    return "<agent_run_trace>${AgentRunTraceJson.encodeToString(usefulStatuses)}</agent_run_trace>\n$content"
}

/** Only persisted messages may supply trace entries. Discard any metadata authored by a model. */
internal fun visibleAgentAnswer(raw: String): String =
    sanitizeAgentToolOutput(raw.replace(AgentRunTraceMarker, ""))

internal fun parseAgentStoredMessage(content: String): AgentStoredMessage {
    val marker = AgentRunTraceMarker.find(content)
    val statuses = marker?.groupValues?.getOrNull(1)?.let { json ->
        runCatching { AgentRunTraceJson.decodeFromString<List<AgentRunStatus>>(json) }
            .getOrDefault(emptyList())
    }.orEmpty()
    return AgentStoredMessage(
        content = content.replace(AgentRunTraceMarker, "").trimStart(),
        statuses = statuses
    )
}
