package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import kotlinx.serialization.json.*

internal val AiImportProgressPrompt = """
导入期间请持续提供简短中文进度摘要：识别版面、提取课程、核对周次和节次时各汇报一次；长材料每处理一页或约五门课程再补充一句，不要等最终结果完成后才集中汇报。
摘要只说明已经确认的结果、当前阶段和待核对项，不展开内部推理，不编造已完成的工作或百分比。
若接口不能输出独立的推理摘要流，请在普通文本中逐条输出 <import_progress>一句阶段摘要</import_progress>，每条单独一行；随后必须在同一轮调用 IMPORT_SCHEDULE 提交完整课表。摘要不得写入工具参数、课程备注或最终 JSON。
""".trimIndent()

private val ImportProgressBlock = Regex(
    "(?m)^[ \\t]*<import_progress>(.*?)</import_progress>[ \\t]*",
    RegexOption.DOT_MATCHES_ALL
)
private val ImportPrivateBlockTag = Regex(
    "</?(?:think(?:ing)?|analysis|reasoning)(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE
)

/** Only explicitly marked public summaries are displayed; course JSON is never a progress feed. */
internal fun importProgressSummary(text: CharSequence): String =
    completedImportProgressSummaries(text).joinToString("\n\n")

/** Every complete public report is retained; a network chunk can contain several reports. */
internal fun completedImportProgressSummaries(text: CharSequence): List<String> = buildList {
    val privateTags = ImportPrivateBlockTag.findAll(text).iterator()
    var nextTag = if (privateTags.hasNext()) privateTags.next() else null
    var privateDepth = 0
    ImportProgressBlock.findAll(text).forEach { match ->
        // Walk the enclosing tags once rather than copying/scanning every preceding prefix.
        while (nextTag != null && nextTag.range.first < match.range.first) {
            privateDepth = if (nextTag.value.startsWith("</")) (privateDepth - 1).coerceAtLeast(0) else privateDepth + 1
            nextTag = if (privateTags.hasNext()) privateTags.next() else null
        }
        if (privateDepth == 0) importPublicProgressText(match.groupValues[1])?.let(::add)
    }
}

/** The ticker shows one completed public update, never a growing transcript or partial tag. */
internal fun latestImportProgressSummary(text: CharSequence): String =
    completedImportProgressSummaries(text).lastOrNull().orEmpty()

/** Full/completed provider events replay earlier text; emit only newly completed occurrences. */
internal class AiImportProgressTracker {
    private val emittedOccurrences = mutableMapOf<String, Int>()

    fun newlyCompleted(text: CharSequence, completed: Boolean = false): List<String> {
        val occurrences = mutableMapOf<String, Int>()
        return completedImportAssistantReports(text, completed).filter { report ->
            val occurrence = (occurrences[report] ?: 0) + 1
            occurrences[report] = occurrence
            val emitted = emittedOccurrences[report] ?: 0
            if (occurrence > emitted) {
                emittedOccurrences[report] = occurrence
                true
            } else false
        }
    }
}

/** Ordinary assistant commentary is also public; partial paragraphs and private/protocol text are not. */
internal fun completedImportAssistantReports(text: CharSequence, completed: Boolean = true): List<String> {
    val raw = text.toString().replace("\r\n", "\n")
    if (raw.contains("<import_progress")) return completedImportProgressSummaries(raw)
    if (raw.contains(Regex("(?i)</?(?:think(?:ing)?|analysis|reasoning)|<agent_actions|encrypted_content|chain_of_thought|DSML|tool_calls|function_call"))) return emptyList()
    val paragraphs = raw.split(Regex("\\n[ \\t]*\\n"))
    return (if (completed) paragraphs else paragraphs.dropLast(1)).mapNotNull(::importPublicProgressText)
}

/** Semantic reports are lossless. Only the separate ticker is coalesced by the interaction. */
internal fun orderedImportActivities(reports: List<String>, current: AiImportActivity?): List<AiImportActivity> = buildList {
    reports.forEach { add(AiImportActivity(it, AiImportActivitySource.MODEL_PROGRESS)) }
    if (current != null && current.source != AiImportActivitySource.MODEL_PROGRESS &&
        (reports.isEmpty() || current.source == AiImportActivitySource.PROVIDER_SUMMARY)) add(current)
}

internal fun String.stripImportProgress(): String = ImportProgressBlock.replace(this, "").trim()

internal fun responsesOutputText(root: JsonObject): String =
    root["output_text"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        ?: root.optionalArray("output").mapNotNull { it as? JsonObject }
            .filter { it["type"]?.jsonPrimitive?.contentOrNull == "message" }
            .flatMap { it.optionalArray("content") }
            .mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("\n")

internal fun responsesAssistantTexts(root: JsonObject): List<String> {
    val messages = root.optionalArray("output").mapNotNull { it as? JsonObject }
        .filter { it["type"]?.jsonPrimitive?.contentOrNull == "message" }
        .map { message -> message.optionalArray("content").mapNotNull {
            (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
        }.joinToString("") }
    return messages.ifEmpty { listOfNotNull(root["output_text"]?.jsonPrimitive?.contentOrNull) }
}

/** Exhausting the continuation budget is a failure even when the partial JSON happens to close. */
internal fun continueTruncatedImportText(
    first: AiProviderTextResult,
    continueRequest: (String) -> AiProviderTextResult
): AiProviderTextResult {
    var result = first
    val budget = AiStreamResponseBudget().apply {
        record(first.content)
        record(first.reasoning)
    }
    repeat(2) { attempt ->
        if (result.finishReason != "length") return result
        val next = continueRequest(result.content)
        budget.record(next.content)
        budget.record(next.reasoning)
        result = AiProviderTextResult(
            content = result.content + next.content,
            reasoning = listOf(result.reasoning, next.reasoning.takeIf(String::isNotBlank)
                ?.let { "续写 ${attempt + 1}：\n$it" }.orEmpty()).filter(String::isNotBlank).joinToString("\n\n"),
            finishReason = next.finishReason
        )
        if (result.finishReason != "length" && result.finishReason != "stop") {
            throw AiServiceResponseException("AI 续写未正常完成，未采用未完成的课程数据，请重试。", "")
        }
    }
    if (result.finishReason == "length") {
        throw AiServiceResponseException("AI 续写仍被截断，未采用未完成的课程数据。请缩小导入范围后重试。", "")
    }
    return result
}

internal fun extractPlainTextEduQuestions(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isBlank() || trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.contains("```json")) {
        return emptyList()
    }
    val looksLikeQuestion = trimmed.contains('？') || trimmed.contains('?') ||
        listOf("请提供", "请先", "请登录", "请进入", "请打开", "请补充", "请告知", "需要您", "麻烦提供").any(trimmed::contains)
    if (!looksLikeQuestion) return emptyList()
    return listOf(trimmed.take(300))
}
