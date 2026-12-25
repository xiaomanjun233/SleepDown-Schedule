package com.xiaomanjun.sleepdownschedule.feature.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.xiaomanjun.sleepdownschedule.core.ai.agentTextFromJson

internal val DayAgentJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal data class AgentToolDecision(
    val assistantMessage: JsonObject,
    val calls: List<AgentToolCall>,
    val reasoning: String,
    val content: String,
    val finishReason: String,
    val unparsedToolCallCount: Int,
    val webSearchUsed: Boolean,
    val providerWebSearchRequested: Boolean,
    val usage: AgentTokenUsage
)

internal fun parseAgentToolDecision(
    response: String,
    allowProviderWebSearchCall: Boolean = false
): AgentToolDecision {
    val root = DayAgentJson.parseToJsonElement(response).jsonObject
    val choice = (root["choices"] as? JsonArray)
        ?.firstOrNull()
        ?.let { it as? JsonObject }
        ?: throw IllegalStateException("AI 没有返回有效选项")
    val message = choice["message"] as? JsonObject
        ?: throw IllegalStateException("AI 没有返回有效消息")
    val finishReason = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    require(finishReason in setOf("", "stop", "tool_calls", "function_call")) {
        "AI 输出没有完整结束（$finishReason），本轮工具调用未执行；请重试。"
    }
    val annotations = message["annotations"] as? JsonArray
    val webSearchUsage = (root["usage"] as? JsonObject)
        ?.get("web_search_usage") as? JsonObject
    val webSearchUsed =
        annotations?.isNotEmpty() == true ||
            webSearchUsage?.get("tool_usage")?.jsonPrimitive?.intOrNull?.let { it > 0 } == true
    val content = agentTextFromJson(message["content"])
    val reasoning = agentTextFromJson(
        message["reasoning_content"] ?: message["reasoning"]
    )
    val nativeToolCalls = (message["tool_calls"] as? JsonArray).orEmpty()
    val legacyFunctionCall = (message["function_call"] as? JsonObject)?.let { function ->
        buildJsonObject {
            put(
                "id",
                "legacy-${function["name"]?.let(::agentTextFromJson).orEmpty().hashCode().toUInt()}"
            )
            put("type", "function")
            put("function", function)
        }
    }
    val toolCalls = buildList {
        addAll(nativeToolCalls)
        legacyFunctionCall?.let(::add)
    }
    val localToolCalls = toolCalls.filterNot { allowProviderWebSearchCall && isProviderWebSearchToolCall(it) }
    val calls = localToolCalls.mapIndexed { index, element ->
        val call = element as? JsonObject
        val function = call?.get("function") as? JsonObject
        decodeAgentToolCall(
            call?.get("id")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "local-${response.hashCode().toUInt()}-$index",
            function?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(), function?.get("arguments")
        )
    }
    val providerWebSearchRequested = allowProviderWebSearchCall &&
        toolCalls.any(::isProviderWebSearchToolCall)
    val assistantMessage = buildJsonObject {
        put("role", "assistant")
        put("content", content)
        if (reasoning.isNotBlank()) put("reasoning_content", reasoning)
        if (calls.isNotEmpty()) put("tool_calls", buildJsonArray {
            calls.forEach { call -> add(buildJsonObject {
                put("id", call.id)
                put("type", "function")
                put("function", buildJsonObject {
                    put("name", call.requestedName)
                    put("arguments", buildJsonObject { call.arguments.forEach { (key, value) -> put(key, value) } }.toString())
                })
            }) }
        })
    }
    return AgentToolDecision(
        assistantMessage = assistantMessage,
        calls = calls,
        reasoning = reasoning,
        content = content,
        finishReason = finishReason,
        unparsedToolCallCount = calls.count { it.name == AgentToolName.UNKNOWN },
        webSearchUsed = webSearchUsed,
        providerWebSearchRequested = providerWebSearchRequested,
        usage = agentTokenUsage(root)
    )
}

/**
 * MiMo normally executes its server-side search before returning and reports it through
 * annotations/usage with `tool_calls = null`. Some turns nevertheless expose the search intent as
 * a function-shaped call. It is provider work, never a SleepDown function, and is accepted only
 * when the caller has already verified the official MiMo endpoint/model capability.
 */
private fun isProviderWebSearchToolCall(element: JsonElement): Boolean {
    val call = element as? JsonObject ?: return false
    val directType = call["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
    if (directType.equals("web_search", ignoreCase = true)) return true
    val functionName = (call["function"] as? JsonObject)
        ?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
    return functionName.trim().replace('-', '_').equals("web_search", ignoreCase = true)
}
