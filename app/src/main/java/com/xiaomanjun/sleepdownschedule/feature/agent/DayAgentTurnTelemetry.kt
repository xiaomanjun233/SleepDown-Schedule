package com.xiaomanjun.sleepdownschedule.feature.agent

import android.os.SystemClock
import android.util.Log
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val DayAgentMetricsTag = "DayAgentMetrics"

internal data class AgentTokenUsage(
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val cachedInputTokens: Long = 0,
    val reasoningTokens: Long = 0
) {
    val isEmpty: Boolean
        get() = inputTokens == 0L && outputTokens == 0L &&
            cachedInputTokens == 0L && reasoningTokens == 0L
}

internal class DayAgentTurnTelemetry(
    private val providerId: String,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime
) {
    private var totalRequests = 0
    private var decisionRounds = 0
    private val callsPerRound = mutableListOf<Int>()
    private var toolResultCharacters = 0
    private var inputTokens = 0L
    private var outputTokens = 0L
    private var cachedInputTokens = 0L
    private var reasoningTokens = 0L
    private var finalStartedAt = 0L

    fun requestStarted() {
        totalRequests += 1
    }

    fun recordDecisionRound(toolCalls: Int) {
        decisionRounds += 1
        callsPerRound += toolCalls
    }

    fun recordToolResults(results: List<AgentToolResult>) {
        toolResultCharacters += results.sumOf { it.content.length }
    }

    fun recordUsage(usage: AgentTokenUsage) {
        inputTokens += usage.inputTokens
        outputTokens += usage.outputTokens
        cachedInputTokens += usage.cachedInputTokens
        reasoningTokens += usage.reasoningTokens
    }

    fun finalAnswerStarted() {
        if (finalStartedAt == 0L) finalStartedAt = elapsedRealtime()
    }

    fun logSummary() {
        val finalLatency = finalStartedAt.takeIf { it > 0L }
            ?.let { elapsedRealtime() - it }
            ?: 0L
        Log.i(
            DayAgentMetricsTag,
            "provider=$providerId decisionRounds=$decisionRounds callsPerRound=${callsPerRound.joinToString(",")} " +
                "requests=$totalRequests toolResultChars=$toolResultCharacters inputTokens=$inputTokens " +
                "outputTokens=$outputTokens cachedInputTokens=$cachedInputTokens " +
                "reasoningTokens=$reasoningTokens finalLatencyMs=$finalLatency"
        )
    }
}

internal fun parseAgentTokenUsage(response: String): AgentTokenUsage = runCatching {
    agentTokenUsage(DayAgentJson.parseToJsonElement(response).jsonObject)
}.getOrDefault(AgentTokenUsage())

internal fun agentTokenUsage(root: JsonObject): AgentTokenUsage {
    val responseRoot = (root["response"] as? JsonObject) ?: root
    val usage = responseRoot["usage"] as? JsonObject ?: return AgentTokenUsage()
    fun token(vararg keys: String): Long = keys.asSequence()
        .mapNotNull { usage[it]?.jsonPrimitive?.contentOrNull?.toLongOrNull() }
        .firstOrNull() ?: 0L
    fun detailToken(detailsKeys: List<String>, tokenKey: String): Long = detailsKeys.asSequence()
        .mapNotNull { usage[it] as? JsonObject }
        .mapNotNull { it[tokenKey]?.jsonPrimitive?.contentOrNull?.toLongOrNull() }
        .firstOrNull() ?: 0L
    return AgentTokenUsage(
        inputTokens = token("input_tokens", "prompt_tokens"),
        outputTokens = token("output_tokens", "completion_tokens"),
        cachedInputTokens = detailToken(
            listOf("input_tokens_details", "prompt_tokens_details"),
            "cached_tokens"
        ),
        reasoningTokens = detailToken(
            listOf("output_tokens_details", "completion_tokens_details"),
            "reasoning_tokens"
        )
    )
}
