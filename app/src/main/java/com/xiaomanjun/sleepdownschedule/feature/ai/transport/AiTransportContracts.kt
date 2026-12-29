package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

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

internal const val AiStreamResponseLimitChars = 2 * 1024 * 1024

/** A hard failure keeps oversized/truncated JSON from being mistaken for a usable artifact. */
internal class AiStreamResponseBudget {
    private var receivedChars = 0L
    fun record(payload: CharSequence) {
        receivedChars += payload.length
        if (receivedChars > AiStreamResponseLimitChars) throw AiServiceResponseException(
            "AI 响应超过安全大小限制，未采用未完成的数据。请缩小导入范围后重试。", "")
    }
}

internal fun isAiContextWindowError(body: String): Boolean =
    Regex(
        "context_length_exceeded|context_window_exceeded|maximum context length|context length exceeded|context window exceeded|context window is too small|input exceeds the context window",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(body)

fun Throwable.aiRawResponseBody(): String? = when (this) {
    is AiServiceResponseException -> rawBody
    else -> cause?.aiRawResponseBody()
}

/** Optional streaming arrays may be JSON null in provider deltas and usage-only chunks. */
internal fun JsonObject.optionalArray(field: String): List<JsonElement> = when (val value = get(field)) {
    null, JsonNull -> emptyList()
    is JsonArray -> value
    else -> throw AiServiceResponseException("AI 已连接，但响应字段 $field 应为数组或 null。", "")
}

enum class AiImportReportKind { EXECUTION, MODEL, USER }

internal enum class AiImportWaitPhase { LOCAL_OPERATION, SERVICE_RESPONSE, MODEL_OUTPUT }

internal enum class AiImportActivitySource { STATUS, PROVIDER_SUMMARY, MODEL_PROGRESS }

internal data class AiImportActivity(val text: String, val source: AiImportActivitySource)

internal const val AiImportActivityMaxChars = 180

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

internal fun normalizeAiImportReport(report: AiImportReport): AiImportReport = report.copy(
    text = if (report.kind != AiImportReportKind.EXECUTION) {
        report.text.replace("\r\n", "\n").replace('\r', '\n')
            .replace(Regex("[\\p{Z}\\t]+"), " ").replace(Regex("[\\p{Cc}&&[^\\n]]|\\p{Cf}"), "")
            .replace(Regex("\\n{3,}"), "\n\n").trim()
            .take(if (report.kind == AiImportReportKind.USER) 6_000 else MaxAiImportModelReportChars)
    } else {
        report.text.replace(Regex("[\\s\\p{Z}\\p{Cc}\\p{Cf}]+"), " ").trim().take(180)
    }
)

internal fun appendAiImportReport(reports: List<AiImportReport>, report: AiImportReport): List<AiImportReport> {
    val normalized = normalizeAiImportReport(report)
    if (normalized.text.isBlank() || normalized.kind != AiImportReportKind.USER && reports.lastOrNull() == normalized) {
        return reports
    }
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

/** Completed public prose only. JSON, code and opaque protocol fields are never progress reports. */
internal fun importPublicProgressText(text: CharSequence): String? {
    val prose = text.toString().trim()
    if (prose.isBlank() || prose.any { it in "{}<>" } ||
        prose.startsWith('[') && !Regex("^\\[[^]]+](?:\\(|:|\\s)").containsMatchIn(prose) ||
        prose.contains("```") ||
        Regex("(?i)encrypted_content|chain_of_thought|DSML|tool_calls|function_call").containsMatchIn(prose) ||
        Regex("[A-Za-z0-9+/_=-]{80,}").containsMatchIn(prose) ||
        Regex("(?im)^\\s*(?:fun|val|var|class|def|import|package|function|const|let)\\s+").containsMatchIn(prose)
    ) return null
    return normalizeAiImportReport(AiImportReport(prose, AiImportReportKind.MODEL)).text
}

/** Bounded, single-line live text. It is deliberately separate from the complete result buffers. */
internal fun importActivityText(text: CharSequence): String {
    val window = text.takeLast(AiImportActivityMaxChars * 4).toString()
        .replace(Regex("[\\s\\p{Z}\\p{Cc}\\p{Cf}]+"), " ").trim()
    if (window.length <= AiImportActivityMaxChars) return window
    var start = window.length - AiImportActivityMaxChars + 1
    if (window[start].isLowSurrogate()) start++
    return "…" + window.substring(start).trimStart()
}

internal const val AskImportDetailsToolName = "ASK_IMPORT_DETAILS"

internal class AiImportClarificationRequired(val questions: List<String>) :
    IllegalStateException("课表材料缺少关键信息，需要补充后继续。")
