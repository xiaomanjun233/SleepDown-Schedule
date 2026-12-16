package com.xiaomanjun.sleepdownschedule.feature.ai.transport

data class AiProviderTextResult(
    val content: String,
    val reasoning: String = "",
    val finishReason: String = "",
    val verifiedEduDraft: com.xiaomanjun.sleepdownschedule.model.ImportDraft? = null
)

class AiServiceResponseException(
    message: String,
    val rawBody: String,
    cause: Throwable? = null,
    val httpStatus: Int? = null,
    internal val contextWindowExceeded: Boolean = isAiContextWindowError(rawBody)
) : IllegalStateException(message, cause)

internal fun isAiContextWindowError(body: String): Boolean =
    Regex("context_length_exceeded|context_window_exceeded|maximum context length|context length exceeded|context window exceeded|context window is too small|input exceeds the context window",
        RegexOption.IGNORE_CASE).containsMatchIn(body)

fun Throwable.aiRawResponseBody(): String? {
    return when (this) {
        is AiServiceResponseException -> rawBody
        else -> cause?.aiRawResponseBody()
    }
}

fun sanitizeAiOutputForDisplay(output: String): String {
    return redactReasoningFields(output)
        .stripInlineReasoningBlocks()
        .trim()
}

fun extractAiReasoningForDisplay(output: String): String {
    return collectReasoningText(output)
        .joinToString("\n\n")
        .trim()
}
