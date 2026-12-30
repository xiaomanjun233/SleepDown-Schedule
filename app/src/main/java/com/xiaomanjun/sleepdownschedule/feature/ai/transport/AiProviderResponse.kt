package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Only explicit provider channels are visible; opaque objects and arbitrary thought fields are not. */
internal fun chatProviderReasoning(message: JsonObject): String =
    listOf("reasoning_content", "reasoning").firstNotNullOfOrNull { key ->
        (message[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)
    }.orEmpty()

internal fun chatMessageActivity(message: JsonObject): AiImportActivity {
    chatProviderReasoning(message).takeIf(String::isNotBlank)?.let {
        return AiImportActivity(importActivityText(it), AiImportActivitySource.PROVIDER_SUMMARY)
    }
    latestImportProgressSummary((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        .takeIf(String::isNotBlank)?.let { return AiImportActivity(it, AiImportActivitySource.MODEL_PROGRESS) }
    return AiImportActivity("模型结果已接收，正在校验", AiImportActivitySource.STATUS)
}

internal fun parseChatCompletionTextResult(response: String, requireContent: Boolean = true): AiProviderTextResult {
    val root = Json.parseToJsonElement(response).jsonObject
    requireUsableChatCompletionStatus(root, response)
    val choice = root["choices"]?.jsonArray?.firstOrNull()
        ?.jsonObject
        ?: throw AiServiceResponseException("AI 响应里没有找到 choices[0]。", response)
    val message = choice["message"]?.jsonObject
        ?: throw AiServiceResponseException("AI 响应里没有找到 choices[0].message。", response)
    val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val reasoning = buildList {
        listOf("reasoning_content", "reasoning", "thoughts", "chain_of_thought").forEach { key ->
            message[key]?.let { addAll(collectTextLeaves(it)) }
        }
        addAll(collectInlineReasoningBlocks(content))
    }.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n\n")
        .ifBlank { importProgressSummary(content) }
    val finalContent = content.stripInlineReasoningBlocks().stripImportProgress()
    if (requireContent && finalContent.isBlank()) {
        val detail = if (finishReason == "length") {
            "思考过程耗尽了输出额度，最终正文被截断。"
        } else {
            "模型没有返回最终正文。"
        }
        throw AiServiceResponseException("AI 只返回了思考过程，$detail 当前已保留 DeepSeek thinking；请重试，或提高输出额度后再试。", response)
    }
    return AiProviderTextResult(content = finalContent, reasoning = reasoning, finishReason = finishReason)
}

internal fun requireUsableChatCompletionStatus(root: JsonObject, response: String) {
    val choice = root.optionalArray("choices").firstOrNull() as? JsonObject ?: return
    val finish = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val message = choice["message"] as? JsonObject
    val hasTools = message?.optionalArray("tool_calls")?.isNotEmpty() == true || message?.get("function_call") is JsonObject
    if ((finish.isNotBlank() && finish !in setOf("stop", "tool_calls", "function_call", "length")) ||
        (finish == "length" && hasTools)) {
        throw AiServiceResponseException("AI 回复未完整生成，未采用未完成的课程或工具数据，请重试。", response)
    }
}

internal fun parseResponsesTextResult(response: String, requireContent: Boolean = true): AiProviderTextResult {
    val root = Json.parseToJsonElement(response).jsonObject
    requireCompletedResponsesStatus(root, response)
    val rootText = root["output_text"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val contentParts = mutableListOf<String>()
    val reasoningParts = collectResponsesReasoning(root).toMutableList()
    val output = root.optionalArray("output")
    output.forEach { item ->
        val itemObject = item.jsonObject
        if (itemObject["type"]?.jsonPrimitive?.contentOrNull == "reasoning") return@forEach
        itemObject.optionalArray("content").forEach { responseContent ->
            val contentObject = responseContent.jsonObject
            contentObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(contentParts::add)
        }
    }
    val responseText = rootText.ifBlank { contentParts.joinToString("\n") }.trim()
    val finalContent = responseText.stripImportProgress()
    if (requireContent && finalContent.isBlank()) {
        throw AiServiceResponseException("AI 没有返回课程表内容。", response)
    }
    return AiProviderTextResult(
        content = finalContent,
        reasoning = reasoningParts.distinct().joinToString("\n\n")
            .ifBlank { importProgressSummary(responseText) },
        finishReason = root["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
    )
}

internal fun requireCompletedResponsesStatus(root: JsonObject, response: String) {
    val status = (root["status"] as? JsonPrimitive)?.contentOrNull
    if (!status.isNullOrBlank() && status != "completed") {
        throw AiServiceResponseException("AI 回复未完成，未采用未完成的课程或工具数据，请重试。", response)
    }
}

internal fun collectResponsesReasoning(root: JsonObject): List<String> = buildList {
    root.optionalArray("output").forEach { item ->
        val itemObject = item.jsonObject
        if (itemObject["type"]?.jsonPrimitive?.contentOrNull != "reasoning") return@forEach
        itemObject.optionalArray("summary").forEach { summary ->
            summary.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(::add)
        }
        itemObject.optionalArray("content").forEach { content ->
            content.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(::add)
        }
    }
}.map(String::trim).filter(String::isNotBlank).distinct()

internal fun collectResponsesSummaries(root: JsonObject): List<String> = root.optionalArray("output")
    .mapNotNull { it as? JsonObject }
    .filter { it["type"]?.jsonPrimitive?.contentOrNull == "reasoning" }
    .flatMap { it.optionalArray("summary") }
    .mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
    .filter(String::isNotBlank)

internal fun importClarificationQuestions(response: String): List<String> {
    val root = Json.parseToJsonElement(response).jsonObject
    val chatCalls = root.optionalArray("choices").firstOrNull()?.jsonObject
        ?.get("message")?.jsonObject?.optionalArray("tool_calls").orEmpty()
        .mapNotNull { (it as? JsonObject)?.get("function") as? JsonObject }
    val calls = chatCalls + root.optionalArray("output").mapNotNull { it as? JsonObject }
    val call = calls.firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == AskImportDetailsToolName }
        ?: return emptyList()
    val arguments = call["arguments"]?.let { if (it is JsonPrimitive) it.content else it.toString() }
        ?: throw AiServiceResponseException("模型提问缺少问题内容。", response)
    val questions = Json.parseToJsonElement(arguments).jsonObject.optionalArray("questions")
        .map { it.jsonPrimitive.content.trim().take(300) }.filter(String::isNotBlank).distinct().take(3)
    if (questions.isEmpty()) throw AiServiceResponseException("模型返回了空的问题列表。", response)
    return questions
}

internal fun redactReasoningFields(output: String): String {
    return runCatching {
        redactReasoningFields(Json.parseToJsonElement(output)).toString()
    }.getOrElse { output }
}

private fun redactReasoningFields(element: JsonElement): JsonElement {
    return when (element) {
        is JsonObject -> JsonObject(element.mapValues { (key, value) ->
            if (isReasoningKey(key)) JsonPrimitive("【思考过程已拆分到单独区域】") else redactReasoningFields(value)
        })
        is JsonArray -> JsonArray(element.map { redactReasoningFields(it) })
        else -> element
    }
}

internal fun collectReasoningText(output: String): List<String> {
    val texts = mutableListOf<String>()
    texts += collectInlineReasoningBlocks(output)
    runCatching { Json.parseToJsonElement(output) }
        .onSuccess { texts += collectReasoningFields(it) }
    return texts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

private fun collectReasoningFields(element: JsonElement): List<String> {
    return when (element) {
        is JsonObject -> element.flatMap { (key, value) ->
            if (isReasoningKey(key)) collectTextLeaves(value) else collectReasoningFields(value)
        }
        is JsonArray -> element.flatMap { collectReasoningFields(it) }
        else -> emptyList()
    }
}

private fun collectTextLeaves(element: JsonElement): List<String> {
    return when (element) {
        is JsonPrimitive -> listOfNotNull(element.contentOrNull)
        is JsonObject -> element.values.flatMap { collectTextLeaves(it) }
        is JsonArray -> element.flatMap { collectTextLeaves(it) }
    }
}

private fun isReasoningKey(key: String): Boolean {
    val normalized = key.lowercase()
    return normalized == "reasoning_content" ||
        normalized == "reasoning" ||
        normalized == "thoughts" ||
        normalized == "chain_of_thought" ||
        normalized.contains("reasoning_content")
}

private val ThinkBlockRegexes = listOf(
    Regex("<think[^>]*>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
    Regex("<thinking[^>]*>.*?</thinking>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
)

internal fun String.stripInlineReasoningBlocks(): String {
    return ThinkBlockRegexes.fold(this) { current, regex -> regex.replace(current, "") }
}

private fun collectInlineReasoningBlocks(text: String): List<String> {
    return ThinkBlockRegexes.flatMap { regex ->
        regex.findAll(text).map { match ->
            match.value
                .replace(Regex("</?thinking?[^>]*>", RegexOption.IGNORE_CASE), "")
                .trim()
        }.toList()
    }.filter { it.isNotBlank() }
}
