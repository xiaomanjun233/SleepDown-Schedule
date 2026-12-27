package com.xiaomanjun.sleepdownschedule.domain.campus

import java.time.LocalDate

/** Only foreground actions. Never mix these with standard records or automatic refresh. */
data class CampusExtension(val version: String, val services: List<CampusExtensionService>) {
    val classrooms = services.firstOrNull { it.id == "classrooms" }
    val utilities = services.filter { it.id in setOf("water", "electricity", "utilities") }
    fun query(id: String) = services.single { it.id == id } as CampusServiceQuery
}

sealed interface CampusExtensionService {
    val id: String
    val title: CampusLocalizedText
}

data class CampusServiceLink(
    override val id: String,
    override val title: CampusLocalizedText,
    val url: String?,
    val packageName: String? = null,
    val appName: CampusLocalizedText? = null,
    val guide: CampusLocalizedText? = null,
    val webTitle: CampusLocalizedText? = null,
) : CampusExtensionService

/** Independent profiles have their own definitions, login, fields and session namespace. */
data class CampusServiceAuth(
    val name: String,
    val label: CampusLocalizedText?,
    val fields: List<CampusPackField>,
    val independent: CampusPack?,
)

data class CampusServiceQuery(
    val packId: String,
    val version: String,
    val records: CampusRecordsSpec,
    val parameters: List<CampusQueryParameter>,
    val auth: CampusServiceAuth,
) : CampusExtensionService {
    override val id get() = records.id
    override val title get() = records.title

    fun defaults(date: LocalDate): Map<String, String> = parameters.associate {
        it.key to if (it.widget == CampusQueryWidget.DATE && it.defaultValue.isEmpty()) date.toString() else it.defaultValue
    }

    /** Clear all dependent selections, even when a pack lists a dependent before its source. */
    fun edit(previous: Map<String, String>, key: String, value: String): Map<String, String> {
        if (previous[key] == value) return previous
        val next = previous.toMutableMap()
        next[key] = value
        val changed = mutableSetOf(key)
        while (true) {
            val field = parameters.firstOrNull { it.key !in changed && it.dependencies.any(changed::contains) } ?: break
            next[field.key] = field.defaultValue
            changed += field.key
        }
        return next
    }

    fun query(values: Map<String, String>): Map<String, String> = parameters.associate { field ->
        val value = values[field.key].orEmpty().trim()
        require(!field.required || value.isNotEmpty())
        if (value.isNotEmpty()) when (field.widget) {
            CampusQueryWidget.DATE -> LocalDate.parse(value)
            CampusQueryWidget.CHOICE -> require(field.source != null || field.available(values).any { it.value == value })
            CampusQueryWidget.RANGE, CampusQueryWidget.TIME -> field.parseRange(value)
            CampusQueryWidget.TEXT -> Unit
        }
        field.key to value
    }
}

enum class CampusQueryWidget { TEXT, DATE, CHOICE, TIME, RANGE }

data class CampusQueryOption(
    val value: String,
    val label: String,
    val conditions: Map<String, String> = emptyMap(),
)

data class CampusOptionSource(
    val request: CampusRequestSpec,
    val dependsOn: List<String>,
    val check: CampusExpr?,
    val rows: CampusExpr,
    val value: CampusExpr,
    val label: CampusExpr,
)

data class CampusQueryParameter(
    val key: String,
    val label: CampusLocalizedText,
    val widget: CampusQueryWidget,
    val required: Boolean,
    val defaultValue: String,
    val options: List<CampusQueryOption>,
    val source: CampusOptionSource?,
    val bounds: IntRange = IntRange.EMPTY,
) {
    val dependencies = (source?.dependsOn.orEmpty() + options.flatMap { it.conditions.keys }).toSet()

    fun available(values: Map<String, String>) =
        options.filter { option -> option.conditions.all { (key, expected) -> values[key].orEmpty() == expected } }

    fun parseRange(value: String): IntRange {
        val match = requireNotNull(rangePattern.matchEntire(value))
        val start = match.groupValues[1].toInt()
        val end = match.groupValues[2].toInt()
        require(start in bounds && end in bounds && start <= end)
        return start..end
    }

    private companion object {
        val rangePattern = Regex("""(-?[0-9]+)-(-?[0-9]+)""")
    }
}
