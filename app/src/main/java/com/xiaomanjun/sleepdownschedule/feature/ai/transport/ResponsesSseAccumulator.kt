package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptUsageStatus
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.chatGptInferenceError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class ResponsesSseAccumulator(private val requireCompleted: Boolean = false) {
    private val responseBudget = AiStreamResponseBudget()
    val courseOutput: String get() = functionCalls.values.firstNotNullOfOrNull { it.importArguments() } ?: outputText.toString()
    private var completedResponse: JsonObject? = null
    private val outputItems = linkedMapOf<String, JsonObject>()
    private val finishedOutputKeys = mutableSetOf<String>()
    private val functionCalls = linkedMapOf<String, ResponsesFunctionCallAccumulator>()
    private val itemKeysByIndex = mutableMapOf<Int, String>()
    private val outputText = StringBuilder()
    private val progressTextByItem = mutableMapOf<String, StringBuilder>()
    private val summaryTextByPart = mutableMapOf<String, StringBuilder>()
    private val summaryTracker = AiImportProgressTracker()
    val reasoning = StringBuilder()
    private val reasoningText = StringBuilder()
    val displayReasoning: CharSequence get() = reasoning.takeIf { it.isNotEmpty() }
        ?: completedResponse?.let { collectResponsesReasoning(it).joinToString("\n\n") }
            ?.takeIf(String::isNotBlank)
        ?: importProgressSummary(completedResponse?.let(::responsesOutputText) ?: outputText)
    var activity: AiImportActivity? = null
        private set
    val activities: List<AiImportActivity> get() = orderedImportActivities(progressReports, activity)
    private var progressReports = emptyList<String>()
    private var sawEvent = false
    private var completed = false
    private val progressTracker = AiImportProgressTracker()

    private fun itemKey(event: JsonObject, item: JsonObject? = null): String {
        val index = event["output_index"]?.jsonPrimitive?.intOrNull
        val id = item?.get("id")?.jsonPrimitive?.contentOrNull
            ?: event["item_id"]?.jsonPrimitive?.contentOrNull
        if (id != null && index != null) {
            val old = itemKeysByIndex.put(index, id) ?: index.toString()
            if (old != id) functionCalls.remove(old)?.let { functionCalls[id] = it }
        }
        return id ?: index?.let { itemKeysByIndex[it] ?: it.toString() } ?: "0"
    }
    private var sawCompleted = false

    fun consume(payload: String) {
        activity = null
        progressReports = emptyList()
        responseBudget.record(payload)
        val event = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
        sawEvent = true
        when (event["type"]?.jsonPrimitive?.contentOrNull.orEmpty()) {
            "response.created", "response.in_progress", "response.queued" -> {
                activity = AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
            }
            "response.incomplete" -> {
                if (requireCompleted) {
                    ChatGptUsageStatus.failed()
                    throw AiServiceResponseException("ChatGPT 回复未完成，请重试。", "")
                }
                throw AiServiceResponseException("AI 回复未完成，未采用未完成的课程或工具数据，请重试。", payload)
            }
            "response.completed" -> {
                completed = true
                completedResponse = event["response"]?.jsonObject
                sawCompleted = completedResponse?.get("status")?.jsonPrimitive?.contentOrNull == "completed"
                completedResponse?.let { requireCompletedResponsesStatus(it, if (requireCompleted) "" else payload) }
                val summary = completedResponse?.let { collectResponsesSummaries(it).lastOrNull() }.orEmpty()
                progressReports = completedResponse?.let { response ->
                    collectResponsesSummaries(response).flatMap { summaryTracker.newlyCompleted(it, completed = true) } +
                        responsesAssistantTexts(response).flatMap { progressTracker.newlyCompleted(it, completed = true) }
                }.orEmpty()
                val progress = progressReports.lastOrNull().orEmpty()
                activity = when {
                    summary.isNotBlank() -> AiImportActivity(importActivityText(summary), AiImportActivitySource.PROVIDER_SUMMARY)
                    progress.isNotBlank() -> AiImportActivity(progress, AiImportActivitySource.MODEL_PROGRESS)
                    else -> AiImportActivity("模型结果已接收，正在校验", AiImportActivitySource.STATUS)
                }
            }
            "response.output_item.added", "response.output_item.done" -> {
                val item = event["item"]?.jsonObject ?: return
                val key = itemKey(event, item)
                outputItems[key] = item
                if (event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done") {
                    finishedOutputKeys += key
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "function_call") {
                    functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator).seed(item)
                    activity = AiImportActivity("正在接收工具调用", AiImportActivitySource.STATUS)
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "reasoning") {
                    val summaries = collectResponsesSummaries(buildJsonObject { put("output", JsonArray(listOf(item))) })
                    if (event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done") {
                        progressReports = summaries.flatMap { summaryTracker.newlyCompleted(it, completed = true) }
                    }
                    val summary = summaries.lastOrNull()
                    activity = summary?.let { AiImportActivity(importActivityText(it), AiImportActivitySource.PROVIDER_SUMMARY) }
                        ?: AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "message") {
                    progressReports = progressTracker.newlyCompleted(responsesOutputText(buildJsonObject {
                        put("output", JsonArray(listOf(item)))
                    }), completed = event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done")
                    progressReports.lastOrNull()?.let { report ->
                        activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                    }
                }
            }
            "response.function_call_arguments.delta" -> {
                val key = itemKey(event)
                functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator)
                    .append(event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty())
                activity = AiImportActivity("正在接收工具调用（${functionCalls.values.sumOf { it.argumentLength }} 字符）", AiImportActivitySource.STATUS)
            }
            "response.function_call_arguments.done" -> {
                val key = itemKey(event)
                functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator)
                    .finish(event["arguments"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
            "response.output_text.delta" -> {
                val delta = event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                outputText.append(delta)
                val progressText = progressTextByItem.getOrPut(itemKey(event)) { StringBuilder() }.append(delta)
                activity = AiImportActivity("正在接收模型输出（${outputText.length} 字符）", AiImportActivitySource.STATUS)
                progressReports = progressTracker.newlyCompleted(progressText)
                progressReports.lastOrNull()?.let { report ->
                    activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                }
            }
            "response.output_text.done" -> {
                progressReports = progressTracker.newlyCompleted(event["text"]?.jsonPrimitive?.contentOrNull
                    ?: progressTextByItem[itemKey(event)]?.toString().orEmpty(), completed = true)
                progressReports.lastOrNull()?.let { activity = AiImportActivity(it, AiImportActivitySource.MODEL_PROGRESS) }
            }
            "response.reasoning_summary_part.added" ->
                if (reasoning.isNotEmpty()) reasoning.append("\n\n")
            "response.reasoning_summary_text.delta" -> {
                val delta = event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                reasoning.append(delta)
                val partKey = itemKey(event) + ":" + (event["summary_index"]?.jsonPrimitive?.contentOrNull ?: "0")
                val part = summaryTextByPart.getOrPut(partKey) { StringBuilder() }.append(delta)
                progressReports = summaryTracker.newlyCompleted(part)
                activity = AiImportActivity(importActivityText(reasoning), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            "response.reasoning_summary_text.done" -> {
                val summary = event["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                progressReports = summaryTracker.newlyCompleted(summary, completed = true)
                if (summary.isNotBlank()) activity = AiImportActivity(importActivityText(summary), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            "response.reasoning_text.delta" -> {
                // Preserve provider output for protocol continuity, without treating raw reasoning as a public summary.
                event["delta"]?.jsonPrimitive?.contentOrNull?.let(reasoningText::append)
                activity = AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
            }
            "response.failed", "error" -> {
                if (requireCompleted) throw AiServiceResponseException(chatGptInferenceError(0, payload), "",
                    contextWindowExceeded = isAiContextWindowError(payload))
                val detail = (event["error"] as? JsonObject
                    ?: (event["response"] as? JsonObject)?.get("error") as? JsonObject)?.get("message")
                    ?.jsonPrimitive?.contentOrNull.orEmpty()
                throw AiServiceResponseException(detail.ifBlank { "AI Responses 流式请求失败。" }, payload)
            }
        }
    }

    fun toResponseJson(): String {
        if (requireCompleted && !sawCompleted) {
            ChatGptUsageStatus.failed()
            throw AiServiceResponseException("ChatGPT 连接已中断，未收到完成事件；本次结果不会执行或保存。", "")
        }
        if (requireCompleted) ChatGptUsageStatus.completed()
        if (!completed) throw AiServiceResponseException("AI Responses 流式响应未收到完成事件，未采用未完成的课程或工具数据，请重试。", "")
        completedResponse?.let { response ->
            // Some streaming endpoints omit finished items from the final envelope. Only a
            // completed response AND output_item.done may restore such an item; an added item
            // or argument delta alone must never become an executable call.
            val items = response.optionalArray("output").mapNotNull { it as? JsonObject }.toMutableList()
            outputItems.entries.filter { it.key in finishedOutputKeys }
                .sortedBy { entry -> itemKeysByIndex.entries.firstOrNull { it.value == entry.key }?.key ?: Int.MAX_VALUE }
                .forEach { (key, item) ->
                    val finished = functionCalls[key]?.let { JsonObject(item + it.toJson()) } ?: item
                    val id = finished["id"]?.jsonPrimitive?.contentOrNull
                    val callId = finished["call_id"]?.jsonPrimitive?.contentOrNull
                    val existing = items.indexOfFirst { candidate ->
                        candidate["type"] == finished["type"] &&
                            (id != null && candidate["id"]?.jsonPrimitive?.contentOrNull == id ||
                                callId != null && candidate["call_id"]?.jsonPrimitive?.contentOrNull == callId)
                    }
                    if (existing >= 0) {
                        // The final nonempty values remain authoritative. Retain a namespace or
                        // completed arguments if the terminal envelope omitted those fields.
                        val finalFields = items[existing].filter { (field, value) ->
                            value != JsonNull && !(field == "arguments" && (value as? JsonPrimitive)?.contentOrNull == "")
                        }
                        items[existing] = JsonObject(finished + finalFields)
                    } else {
                        val index = itemKeysByIndex.entries.firstOrNull { it.value == key }?.key ?: items.size
                        items.add(index.coerceIn(0, items.size), finished)
                    }
                }
            return JsonObject(response + ("output" to JsonArray(items))).toString()
        }
        if (!sawEvent) throw AiServiceResponseException("AI Responses 流式响应里没有收到任何事件。", "")
        val functionKeys = functionCalls.keys
        val items = outputItems.filterKeys { it !in functionKeys }.values.toMutableList()
        items += functionCalls.values.map(ResponsesFunctionCallAccumulator::toJson)
        if ((reasoning.isNotEmpty() || reasoningText.isNotEmpty()) && items.none { it["type"]?.jsonPrimitive?.contentOrNull == "reasoning" }) {
            items += buildJsonObject {
                put("type", JsonPrimitive("reasoning"))
                put("summary", buildJsonArray {
                    if (reasoning.isNotEmpty()) add(buildJsonObject {
                        put("type", JsonPrimitive("summary_text"))
                        put("text", JsonPrimitive(reasoning.toString()))
                    })
                })
                if (reasoningText.isNotEmpty()) put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("reasoning_text"))
                        put("text", JsonPrimitive(reasoningText.toString()))
                    })
                })
            }
        }
        if (outputText.isNotEmpty() && items.none { it["type"]?.jsonPrimitive?.contentOrNull == "message" }) {
            items += buildJsonObject {
                put("type", JsonPrimitive("message"))
                put("role", JsonPrimitive("assistant"))
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("output_text"))
                        put("text", JsonPrimitive(outputText.toString()))
                    })
                })
            }
        }
        return buildJsonObject {
            put("status", JsonPrimitive("completed"))
            put("output", JsonArray(items))
            if (outputText.isNotEmpty()) put("output_text", JsonPrimitive(outputText.toString()))
        }.toString()
    }
}

private class ResponsesFunctionCallAccumulator {
    val argumentLength: Int get() = arguments.length
    fun importArguments(): String? = arguments.toString().takeIf { name == ScheduleImportToolName }
    private var id = ""
    private var callId = ""
    private var name = ""
    private var namespace: String? = null
    private val arguments = StringBuilder()

    fun seed(item: JsonObject) {
        item["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { id = it }
        item["call_id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { callId = it }
        item["name"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { name = it }
        item["namespace"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { namespace = it }
        item["arguments"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotEmpty)?.let {
            arguments.clear()
            arguments.append(it)
        }
    }

    fun append(delta: String) {
        arguments.append(delta)
    }

    fun finish(value: String) {
        if (value.isNotEmpty()) {
            arguments.clear()
            arguments.append(value)
        }
    }

    fun toJson(): JsonObject = buildJsonObject {
        put("type", JsonPrimitive("function_call"))
        if (id.isNotBlank()) put("id", JsonPrimitive(id))
        put("call_id", JsonPrimitive(callId.ifBlank { id.ifBlank { "call_sleepdown" } }))
        put("name", JsonPrimitive(name))
        namespace?.let { put("namespace", JsonPrimitive(it)) }
        put("arguments", JsonPrimitive(arguments.toString()))
    }
}
