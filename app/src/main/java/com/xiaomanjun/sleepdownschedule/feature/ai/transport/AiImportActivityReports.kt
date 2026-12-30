package com.xiaomanjun.sleepdownschedule.feature.ai.transport

/** A public progress tag or private block can arrive split over many deltas. */
internal fun importTextActivity(text: CharSequence): AiImportActivity {
    val first = text.firstOrNull { !it.isWhitespace() }
    val label = if (first == null || first == '<') "正在思考" else "正在生成结果"
    return AiImportActivity(label, AiImportActivitySource.STATUS)
}

internal fun importToolActivity(isSchedule: Boolean) = AiImportActivity(
    if (isSchedule) "正在生成结果" else "正在准备工具调用",
    AiImportActivitySource.STATUS
)

/** A single pending fragment may follow the transcript, but committed paragraphs never repeat. */
internal fun remainingAiImportPublicText(text: String, reports: List<AiImportReport>): String {
    var remaining = importPublicProgressText(text).orEmpty()
    reports.filter { it.kind == AiImportReportKind.MODEL }.forEach { report ->
        val committed = normalizeAiImportReport(report).text
        if (committed.isNotBlank() && remaining.startsWith(committed) &&
            (remaining.length == committed.length || remaining[committed.length].isWhitespace())
        ) {
            remaining = remaining.removePrefix(committed).trimStart()
        }
    }
    return remaining
}
