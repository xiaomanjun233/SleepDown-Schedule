package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.runtime.key
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCategory
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.campusSchoolKey
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import java.util.Locale

internal data class OtherSchoolEntry(
    val adapter: EduAdapter,
    val displayName: String,
    val initial: String,
    val pinyinFull: String,
    val pinyinInitials: String,
)

internal data class OtherSchoolSection(
    val letter: String,
    val entries: List<OtherSchoolEntry>,
)

internal data class SchoolSearchResults(
    val schoolSections: List<CampusLetterSection> = emptyList(),
    val tools: List<CampusIndexedPack> = emptyList(),
    val otherSections: List<OtherSchoolSection> = emptyList(),
)

/** Built on demand. The installed catalogue can render before the adapter warehouse finishes. */
internal class CampusSchoolIndex private constructor(
    private val schools: List<CampusIndexedPack>,
    private val tools: List<CampusIndexedPack>,
    private val others: List<OtherSchoolEntry>?,
) {
    val adaptersLoaded get() = others != null

    companion object {
        fun build(packs: List<CampusPackSummary>): CampusSchoolIndex {
            val (tools, schools) = packs.partition { it.category == CampusPackCategory.TOOL }
            return CampusSchoolIndex(CampusPackIndex.index(schools), CampusPackIndex.index(tools), null)
        }
    }

    fun withAdapters(adapters: List<EduAdapter>): CampusSchoolIndex {
        val adapted = schools.flatMap { it.summary.name.values.values.map(::campusSchoolKey) }
            .filter { it.length >= 2 }.toSet()
        val seen = mutableSetOf<String>()
        val entries = adapters.mapNotNull { adapter ->
            val name = adapter.school.name
            if (!seen.add(adapter.school.id) || campusSchoolKey(name) in adapted) return@mapNotNull null
            val (initial, full, initials) = CampusPackIndex.indexKey(name)
            OtherSchoolEntry(adapter, name, initial, full, initials)
        }
        return CampusSchoolIndex(schools, tools, entries)
    }

    fun search(query: String): SchoolSearchResults {
        val q = query.trim().lowercase(Locale.ROOT)
        val otherEntries = others.orEmpty().filter {
            q.isEmpty() || it.displayName.contains(q, ignoreCase = true) ||
                it.pinyinFull.contains(q) || it.pinyinInitials.contains(q) ||
                it.adapter.adapterName.contains(q, ignoreCase = true)
        }
        val sections = otherEntries.groupBy { it.initial }.entries
            .sortedWith(compareBy({ it.key == "#" }, { it.key }))
            .map { (letter, list) ->
                OtherSchoolSection(letter, list.sortedWith(compareBy({ it.pinyinFull }, { it.displayName })))
            }
        return SchoolSearchResults(
            CampusPackIndex.groupByLetter(CampusPackIndex.filter(schools, q)),
            CampusPackIndex.filter(tools, q), sections,
        )
    }
}
