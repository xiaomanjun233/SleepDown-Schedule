package com.xiaomanjun.sleepdownschedule.feature.ai.transport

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
