package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
enum class AiImportReportKind { EXECUTION, MODEL, USER }

internal enum class AiImportWaitPhase { LOCAL_OPERATION, SERVICE_RESPONSE, MODEL_OUTPUT }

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

/** Completed public reports and actual operations, separate from rapidly changing reasoning. */
data class AiImportReport(
    val text: String,
    val kind: AiImportReportKind,
    val phase: AgentItemPhase? = null
) {
    // Keep the compact steps list readable by older clients and notifications.
    internal val stepLabel: String get() = when (phase) {
        AgentItemPhase.FAILED -> "$text · 未完成"
        AgentItemPhase.RETRIEVED -> "$text · 已复用"
        else -> text
    }
}

internal const val MaxAiImportReports = 128
internal const val MaxAiImportModelReportChars = 4_096

internal fun normalizeAiImportReport(report: AiImportReport): AiImportReport = report.copy(text =
    if (report.kind != AiImportReportKind.EXECUTION) report.text.replace("\r\n", "\n").replace('\r', '\n')
        .replace(Regex("[\\p{Z}\\t]+"), " ").replace(Regex("[\\p{Cc}&&[^\\n]]|\\p{Cf}"), "")
        .replace(Regex("\\n{3,}"), "\n\n").trim().take(if (report.kind == AiImportReportKind.USER) 6_000 else MaxAiImportModelReportChars)
    else report.text.replace(Regex("[\\s\\p{Z}\\p{Cc}\\p{Cf}]+"), " ").trim().take(180))

internal fun appendAiImportReport(reports: List<AiImportReport>, report: AiImportReport): List<AiImportReport> {
    val normalized = normalizeAiImportReport(report)
    if (normalized.text.isBlank() || normalized.kind != AiImportReportKind.USER && reports.lastOrNull() == normalized) return reports
    val all = reports + normalized
    var excess = (all.size - MaxAiImportReports).coerceAtLeast(0)
    return all.filter { if (excess > 0 && it.kind != AiImportReportKind.USER) { excess--; false } else true }
}

internal fun aiImportElapsedLabel(nowNanos: Long, startedAtNanos: Long, resources: Resources? = null): String {
    val seconds = (nowNanos - startedAtNanos).coerceAtLeast(0) / 1_000_000_000L
    if (resources != null) {
        return if (seconds < 60) {
            resources.getString(R.string.import_elapsed_seconds, seconds)
        } else {
            resources.getString(R.string.import_elapsed_minutes_seconds, seconds / 60, seconds % 60)
        }
    }
    val duration = if (seconds < 60) "$seconds 秒" else "${seconds / 60} 分 ${seconds % 60} 秒"
    return "正在导入中 · $duration"
}

/** A single pending fragment may follow the transcript, but committed paragraphs never repeat. */
internal fun remainingAiImportPublicText(text: String, reports: List<AiImportReport>): String {
    var remaining = importPublicProgressText(text).orEmpty()
    reports.filter { it.kind == AiImportReportKind.MODEL }.forEach { report ->
        val committed = normalizeAiImportReport(report).text
        if (committed.isNotBlank() && remaining.startsWith(committed) &&
            (remaining.length == committed.length || remaining[committed.length].isWhitespace())) {
            remaining = remaining.removePrefix(committed).trimStart()
        }
    }
    return remaining
}
