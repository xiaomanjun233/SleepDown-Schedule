package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class ChatCompletionSseAccumulator {
    private val responseBudget = AiStreamResponseBudget()
    val courseOutput: String get() = toolCalls.values.firstNotNullOfOrNull { it.importArguments() } ?: content.toString()
    val content = StringBuilder()
    val reasoning = StringBuilder()
    val displayReasoning: CharSequence get() = reasoning.takeIf { it.isNotEmpty() }
        ?: fullMessage?.let(::chatProviderReasoning)?.takeIf(String::isNotBlank)
        ?: importProgressSummary(fullMessage?.get("content")?.jsonPrimitive?.contentOrNull ?: content)
    var activity: AiImportActivity? = null
        private set
    val activities: List<AiImportActivity> get() = orderedImportActivities(progressReports, activity)
    private var progressReports = emptyList<String>()
    var finishReason = ""
    var sawChunk = false
    private var fullMessage: JsonObject? = null
    private val toolCalls = linkedMapOf<Int, ChatToolCallAccumulator>()
    private var usage: JsonElement? = null
    private val progressTracker = AiImportProgressTracker()
    private val summaryTracker = AiImportProgressTracker()

    fun consume(payload: String) { consumeEvent(payload) }

    fun consumeEvent(payload: String): JsonObject {
        activity = null
        progressReports = emptyList()
        responseBudget.record(payload)
        val chunk = try {
            Json.parseToJsonElement(payload).jsonObject
        } catch (error: IllegalArgumentException) {
            throw AiServiceResponseException("AI 已连接，但流式响应不是有效的 JSON 对象。", "", error)
        }
        if (chunk["error"] != null && chunk["error"] != JsonNull) {
            throw AiServiceResponseException("AI 服务在流式响应中返回错误。", payload)
        }
        chunk["usage"]?.takeUnless { it == JsonNull }?.let { usage = it }
        val choice = chunk.optionalArray("choices").firstOrNull()?.jsonObject ?: return chunk
        sawChunk = true
        val delta = choice["delta"].takeUnless { it == JsonNull }?.jsonObject
        if (delta != null) {
            runCatching { com.xiaomanjun.sleepdownschedule.core.ai.agentTextFromJson(delta["content"]) }
                .getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    content.append(it)
                    activity = importTextActivity(content)
                    progressReports = progressTracker.newlyCompleted(content)
                    progressReports.lastOrNull()?.let { report ->
                        activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                    }
                }
            chatProviderReasoning(delta).takeIf(String::isNotEmpty)?.let {
                reasoning.append(it)
                progressReports = progressReports + summaryTracker.newlyCompleted(reasoning)
                activity = AiImportActivity(importActivityText(reasoning), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            delta.optionalArray("tool_calls").forEachIndexed { fallbackIndex, rawCall ->
                val call = rawCall.jsonObject
                val index = call["index"]?.jsonPrimitive?.intOrNull ?: fallbackIndex
                val tool = toolCalls.getOrPut(index, ::ChatToolCallAccumulator)
                tool.consume(call)
                activity = importToolActivity(tool.isSchedule)
            }
            delta["function_call"].takeUnless { it == JsonNull }?.jsonObject?.let { function ->
                val tool = toolCalls.getOrPut(0, ::ChatToolCallAccumulator)
                tool.consumeFunction(function)
                activity = importToolActivity(tool.isSchedule)
            }
        } else {
            choice["message"].takeUnless { it == JsonNull }?.jsonObject?.let {
                fullMessage = it
                progressReports = summaryTracker.newlyCompleted(chatProviderReasoning(it), completed = true) +
                    progressTracker.newlyCompleted((it["content"] as? JsonPrimitive)?.contentOrNull.orEmpty(), completed = true)
                activity = chatMessageActivity(it)
            }
        }
        choice["finish_reason"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
            finishReason = it
            val completed = it in setOf("stop", "tool_calls", "function_call")
            progressReports = progressReports + summaryTracker.newlyCompleted(reasoning, completed) + progressTracker.newlyCompleted(content, completed)
        }
        return chunk
    }

    fun toCompletionJson(): String {
        if (!sawChunk) throw AiServiceResponseException("AI 流式响应里没有收到任何内容。", "")
        if (finishReason !in setOf("stop", "tool_calls", "function_call", "length")) {
            throw AiServiceResponseException("AI 流式响应未正常结束，未采用未完成的课程或工具数据，请重试。", "")
        }
        if (finishReason == "length" && (toolCalls.isNotEmpty() || fullMessage?.optionalArray("tool_calls")?.isNotEmpty() == true)) {
            throw AiServiceResponseException("AI 工具调用被截断，未采用未完成的课程或工具数据，请重试。", "")
        }
        return buildJsonObject {
        usage?.let { put("usage", it) }
        put("choices", buildJsonArray {
            add(buildJsonObject {
                put("message", fullMessage ?: buildJsonObject {
                    put("role", JsonPrimitive("assistant"))
                    put("content", JsonPrimitive(content.toString()))
                    if (reasoning.isNotEmpty()) {
                        put("reasoning_content", JsonPrimitive(reasoning.toString()))
                    }
                    if (toolCalls.isNotEmpty()) {
                        put("tool_calls", buildJsonArray {
                            toolCalls.toSortedMap().values.forEach { add(it.toJson()) }
                        })
                    }
                })
                put("finish_reason", JsonPrimitive(finishReason))
            })
        })
        }.toString()
    }
}

private class ChatToolCallAccumulator {
    val isSchedule: Boolean get() = name.contentEquals(ScheduleImportToolName)
    fun importArguments(): String? = if (isSchedule) arguments.toString() else null
    private var id = ""
    private var type = "function"
    private val name = StringBuilder()
    private val arguments = StringBuilder()

    fun consume(call: JsonObject) {
        call["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { id = it }
        call["type"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { type = it }
        call["function"]?.jsonObject?.let(::consumeFunction)
    }

    fun consumeFunction(function: JsonObject) {
        function["name"]?.jsonPrimitive?.contentOrNull?.let { fragment ->
            // Compatible APIs may repeat the complete name, while OpenAI sends name fragments.
            when {
                fragment == name.toString() -> Unit
                name.isNotEmpty() && fragment.startsWith(name.toString()) -> {
                    name.clear()
                    name.append(fragment)
                }
                else -> name.append(fragment)
            }
        }
        function["arguments"]?.jsonPrimitive?.contentOrNull?.let(arguments::append)
    }

    fun toJson(): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(id.ifBlank { "call_sleepdown" }))
        put("type", JsonPrimitive(type))
        put("function", buildJsonObject {
            put("name", JsonPrimitive(name.toString()))
            put("arguments", JsonPrimitive(arguments.toString()))
        })
    }
}
