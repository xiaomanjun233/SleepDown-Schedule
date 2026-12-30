package com.xiaomanjun.sleepdownschedule.domain.campus

import java.util.Locale

data class CampusLocalizedText(val values: Map<String, String>) {
    fun resolve(tag: String = Locale.getDefault().toLanguageTag()): String {
        values[tag]?.takeIf { it.isNotBlank() }?.let { return it }
        val lang = tag.substringBefore('-').lowercase(Locale.ROOT)
        values.entries.firstOrNull {
            it.key.substringBefore('-').lowercase(Locale.ROOT) == lang && it.value.isNotBlank()
        }?.let { return it.value }
        values["zh-CN"]?.takeIf { it.isNotBlank() }?.let { return it }
        values["en"]?.takeIf { it.isNotBlank() }?.let { return it }
        return values.values.firstOrNull { it.isNotBlank() }.orEmpty()
    }

    companion object {
        fun single(text: String): CampusLocalizedText = CampusLocalizedText(mapOf("zh-CN" to text))
        val Empty: CampusLocalizedText = CampusLocalizedText(emptyMap())
    }
}

object CampusCapabilityKind {
    const val TIMETABLE = "timetable"
    const val RECORDS = "records"
}

object CampusPackCategory {
    const val SCHOOL = "school"
    const val TOOL = "tool"

    fun isValid(value: String): Boolean = value == SCHOOL || value == TOOL
}

enum class CampusFieldKind { TEXT, SECRET, URL }

data class CampusPackField(
    val key: String,
    val label: CampusLocalizedText,
    val kind: CampusFieldKind = CampusFieldKind.TEXT,
    val required: Boolean = true,
    val defaultValue: String = "",
    val group: CampusLocalizedText? = null,
) {
    val looksLikeCookie: Boolean
        get() = key.contains("cookie", ignoreCase = true) ||
            label.values.values.any { it.contains("cookie", ignoreCase = true) }
}

data class CampusRequestSpec(
    val method: String,
    val url: CampusExpr,
    val contentType: String,
    val vars: List<Pair<String, CampusExpr>>,
    val body: List<Pair<String, CampusExpr>>,
    val bodyJson: CampusExpr? = null,
    val headers: List<Pair<String, CampusExpr>>,
    val raw: Boolean = false,
    val charset: String = "",
    val binary: Boolean = false,
    val manualRedirect: Boolean = false,
    val acceptHttpError: Boolean = false,
)

data class CampusPrepareStep(
    val request: CampusRequestSpec,
    val outputs: List<Pair<String, CampusExpr>>,
    val check: CampusExpr? = null,
    val message: CampusExpr? = null,
    val errorText: CampusLocalizedText? = null,
)

data class CampusLoginSpec(
    val attempts: Int,
    val steps: List<CampusPrepareStep>,
    val success: CampusExpr,
    val message: CampusExpr? = null,
    val stop: CampusExpr? = null,
    val errorText: CampusLocalizedText? = null,
    val sessionTtlMinutes: Int = 15,
    val sessionExpired: CampusExpr? = null,
)

data class CampusTimetableRowSpec(
    val name: CampusExpr,
    val code: CampusExpr,
    val group: CampusExpr,
    val teacher: CampusExpr,
    val room: CampusExpr,
    val sections: CampusExpr,
    val note: CampusExpr,
    val day: CampusExpr? = null,
    val weeks: CampusExpr? = null,
    val startTime: CampusExpr? = null,
    val endTime: CampusExpr? = null,
)

data class CampusTimetableFallback(
    val candidates: CampusExpr,
    val maxTries: Int = 4,
)

sealed interface CampusCapabilitySpec {
    val id: String
    val title: CampusLocalizedText
    val action: CampusLocalizedText
    val kind: String
}

data class CampusTimetableSpec(
    override val id: String,
    override val title: CampusLocalizedText,
    override val action: CampusLocalizedText,
    val request: CampusRequestSpec,
    val once: Boolean,
    val mergeAdjacent: Boolean = false,
    val probe: Boolean,
    val totalWeeks: CampusExpr? = null,
    val weekNumber: CampusExpr? = null,
    val term: CampusExpr,
    val maxSections: CampusExpr,
    val startDate: CampusExpr? = null,
    val timeSlots: CampusExpr? = null,
    val days: List<String>,
    val rows: CampusExpr? = null,
    val row: CampusTimetableRowSpec,
    val fallback: CampusTimetableFallback? = null,
    val check: CampusExpr? = null,
    val message: CampusExpr? = null,
    val errorText: CampusLocalizedText? = null,
) : CampusCapabilitySpec {
    override val kind: String get() = CampusCapabilityKind.TIMETABLE
}

data class CampusRecordColumn(
    val label: CampusLocalizedText?,
    val expr: CampusExpr,
    val key: String = "",
)

data class CampusRecordsPagination(
    val size: Int = 100,
    val total: CampusExpr? = null,
    val maxPages: Int = 20,
)

data class CampusRecordsSpec(
    override val id: String,
    override val title: CampusLocalizedText,
    override val action: CampusLocalizedText,
    val request: CampusRequestSpec,
    val rows: CampusExpr,
    val rowTitle: CampusExpr,
    val columns: List<CampusRecordColumn>,
    val prepare: List<CampusPrepareStep> = emptyList(),
    val check: CampusExpr? = null,
    val message: CampusExpr? = null,
    val errorText: CampusLocalizedText? = null,
    val pagination: CampusRecordsPagination? = null,
) : CampusCapabilitySpec {
    override val kind: String get() = CampusCapabilityKind.RECORDS
}

data class CampusCaptchaPreprocess(
    val invert: Boolean = false,
    val autoContrast: Boolean = false,
    val threshold: Int? = null,
    val otsu: Boolean = false,
)

data class CampusCnnLayerSpec(
    val op: String,
    val outChannels: Int = 0,
    val kernel: Int = 0,
    val stride: Int = 0,
    val padding: Int = 0,
    val size: Int = 0,
    val mode: String = "",
    val outSize: Int = 0,
    val activation: String = "linear",
)

sealed interface CampusCaptchaModelSpec {
    val name: String
    val alphabet: String
    val charCount: Int
    val weightsDtype: String
    val weightsByteSize: Int
    val preprocess: CampusCaptchaPreprocess
}

data class CampusLinearCaptchaModelSpec(
    override val name: String,
    override val alphabet: String,
    override val charCount: Int,
    override val weightsDtype: String,
    override val weightsByteSize: Int,
    override val preprocess: CampusCaptchaPreprocess,
    val marginX: Int,
    val pad: Int,
    val top: Int,
    val bottom: Int,
    val weightsBase64: String,
) : CampusCaptchaModelSpec

data class CampusCnnCaptchaModelSpec(
    override val name: String,
    override val alphabet: String,
    override val charCount: Int,
    override val weightsDtype: String,
    override val weightsByteSize: Int,
    override val preprocess: CampusCaptchaPreprocess,
    val inputWidth: Int,
    val inputHeight: Int,
    val splitSlots: Boolean,
    val layers: List<CampusCnnLayerSpec>,
    val weightsBase64: String,
) : CampusCaptchaModelSpec

data class CampusCapabilitySummary(val id: String, val title: CampusLocalizedText)

data class CampusPackSummary(
    val id: String,
    val name: CampusLocalizedText,
    val description: CampusLocalizedText,
    val version: String,
    val maintainer: String,
    val capabilities: List<CampusCapabilitySummary>,
    val path: String,
    val category: String = CampusPackCategory.SCHOOL,
    val extension: CampusExtensionSummary? = null,
)

data class CampusExtensionSummary(val version: String, val path: String, val capabilities: List<String>)

data class CampusPackCatalogue(val protocolVersion: Int, val packs: List<CampusPackSummary>)

data class CampusPack(
    val id: String,
    val name: CampusLocalizedText,
    val description: CampusLocalizedText,
    val version: String,
    val maintainer: String,
    val fields: List<CampusPackField>,
    val login: CampusLoginSpec? = null,
    val prepare: List<CampusPrepareStep> = emptyList(),
    val defs: Map<String, CampusExpr>,
    val capabilities: List<CampusCapabilitySpec>,
    val captchaModels: Map<String, CampusCaptchaModelSpec> = emptyMap(),
    val category: String = CampusPackCategory.SCHOOL,
    val webLogin: CampusWebLogin? = null,
) {
    val requiresCaptcha: Boolean get() = captchaModels.isNotEmpty()
    val usesCookieField: Boolean get() = fields.any { it.looksLikeCookie }

    fun capability(id: String): CampusCapabilitySpec? = capabilities.firstOrNull { it.id == id }
    fun timetableCapability(): CampusTimetableSpec? = capabilities.filterIsInstance<CampusTimetableSpec>().firstOrNull()
    fun recordsCapability(id: String): CampusRecordsSpec? =
        capabilities.filterIsInstance<CampusRecordsSpec>().firstOrNull { it.id == id }
    fun recordsCapabilities(): List<CampusRecordsSpec> = capabilities.filterIsInstance<CampusRecordsSpec>()
}
