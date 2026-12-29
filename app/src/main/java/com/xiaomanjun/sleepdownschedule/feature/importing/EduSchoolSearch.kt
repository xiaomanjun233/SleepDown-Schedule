package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool

internal data class EduSchoolAdapterGroup(
    val school: EduSchool,
    val adapters: List<EduAdapter>
)

internal data class EduSchoolSection(
    val key: String,
    val title: String,
    val schools: List<EduSchoolAdapterGroup>,
    val letter: String? = null,
    val local: Boolean = false
)

/** One warehouse snapshot serves every keystroke. Selection still uses the full adapter list. */
internal class EduSchoolSearch(adapters: List<EduAdapter>) {
    private val sorted = adapters.sortedWith(
        compareBy<EduAdapter> { it.school.initial.ifBlank { "#" } }
            .thenBy { it.school.name }
            .thenBy { it.source.ordinal }
            .thenBy { it.adapterName }
    )

    fun matches(query: String): List<EduAdapter> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return sorted
        return sorted.filter {
            it.displayName.contains(keyword, ignoreCase = true) ||
                it.school.id.contains(keyword, ignoreCase = true) ||
                it.adapterId.contains(keyword, ignoreCase = true) ||
                it.school.name.contains(keyword, ignoreCase = true) ||
                it.adapterName.contains(keyword, ignoreCase = true) ||
                it.description.contains(keyword, ignoreCase = true) ||
                it.maintainer.contains(keyword, ignoreCase = true)
        }
    }
}

internal fun eduSchoolSections(adapters: List<EduAdapter>): List<EduSchoolSection> {
    val ai = mutableListOf<EduSchoolAdapterGroup>()
    val tools = mutableListOf<EduSchoolAdapterGroup>()
    val local = mutableListOf<EduSchoolAdapterGroup>()
    val indexed = sortedMapOf<String, MutableList<EduSchoolAdapterGroup>>()
    adapters.groupBy { it.school.id }.values.forEach { entries ->
        val school = entries.first().school
        val group = EduSchoolAdapterGroup(school, entries.sortedBy(EduAdapter::adapterName))
        val isAi = entries.any(EduAdapter::isAiEduImportTool)
        val isTool = !isAi && entries.any(EduAdapter::isGeneralEduTool)
        val isLocal = entries.any(EduAdapter::isSelfUseAdapter)
        if (isAi) ai += group
        if (isTool) tools += group
        if (isLocal) local += group
        if (!isAi && !isTool && !isLocal) {
            val letter = school.initial.ifBlank { "#" }.uppercase()
            indexed.getOrPut(letter) { mutableListOf() } += group
        }
    }
    return buildList {
        if (ai.isNotEmpty()) add(EduSchoolSection("ai-edu", "AI教务导入", ai))
        if (tools.isNotEmpty()) add(EduSchoolSection("general-edu", "导入工具", tools.sortedBy { it.school.id }))
        if (local.isNotEmpty()) add(EduSchoolSection("local-edu", "我的适配 · 本地", local, local = true))
        indexed.forEach { (letter, schools) -> add(EduSchoolSection(letter, letter, schools, letter)) }
    }
}
