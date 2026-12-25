package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.icu.text.Transliterator
import android.os.Build
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal data class CampusIndexedPack(
    val summary: CampusPackSummary,
    val displayName: String,
    val initial: String,
    val pinyinFull: String,
    val pinyinInitials: String,
)

internal data class CampusLetterSection(
    val letter: String,
    val packs: List<CampusIndexedPack>,
)

/**
 * Self-contained Han-to-Latin index & search cache for `feature.campus` (no cross-feature imports).
 * UI fast-scrolling reuses the shared `core.ui.controls.AlphabetFastScroller`.
 */
internal object CampusPackIndex {
    private val cache = ConcurrentHashMap<String, Triple<String, String, String>>()
    private val transliterator: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { Transliterator.getInstance("Han-Latin; Latin-ASCII") }.getOrNull()
        } else null
    }

    fun indexKey(name: String): Triple<String, String, String> =
        cache.getOrPut("raw\u0000$name") { computeKeys(name) }

    fun index(packs: List<CampusPackSummary>): List<CampusIndexedPack> {
        return packs.map { pack ->
            val name = pack.name.resolve().ifBlank { pack.id }
            val key = "${pack.id}\u0000$name"
            val (initial, full, initials) = cache.getOrPut(key) {
                computeKeys(name)
            }
            CampusIndexedPack(
                summary = pack,
                displayName = name,
                initial = initial,
                pinyinFull = full,
                pinyinInitials = initials,
            )
        }
    }

    fun filter(items: List<CampusIndexedPack>, rawQuery: String): List<CampusIndexedPack> {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return items
        return items.filter { item ->
            val pack = item.summary
            item.displayName.contains(q, ignoreCase = true) ||
                item.pinyinFull.contains(q) ||
                item.pinyinInitials.contains(q) ||
                pack.id.contains(q, ignoreCase = true) ||
                pack.maintainer.contains(q, ignoreCase = true) ||
                pack.description.resolve().contains(q, ignoreCase = true)
        }
    }

    fun groupByLetter(items: List<CampusIndexedPack>): List<CampusLetterSection> {
        val grouped = sortedMapOf<String, MutableList<CampusIndexedPack>>(
            Comparator { a, b ->
                when {
                    a == b -> 0
                    a == "#" -> 1
                    b == "#" -> -1
                    else -> a.compareTo(b)
                }
            }
        )
        for (item in items) {
            grouped.getOrPut(item.initial) { mutableListOf() }.add(item)
        }
        return grouped.entries.map { (letter, list) ->
            CampusLetterSection(
                letter = letter,
                packs = list.sortedWith(compareBy({ it.pinyinFull }, { it.displayName })),
            )
        }
    }

    private fun computeKeys(name: String): Triple<String, String, String> {
        val rawLatin = if (Build.VERSION.SDK_INT >= 29) {
            runCatching { transliterator?.transliterate(name) }.getOrNull().orEmpty()
        } else name
        val source = rawLatin.ifBlank { name }.lowercase(Locale.ROOT)
        val fullBuilder = StringBuilder(source.length)
        val initialBuilder = StringBuilder()
        var wordStart = true
        for (ch in source) {
            if (ch in 'a'..'z' || ch in '0'..'9') {
                fullBuilder.append(ch)
                if (wordStart && ch in 'a'..'z') {
                    initialBuilder.append(ch)
                }
                wordStart = false
            } else {
                wordStart = true
            }
        }
        val firstLetter = fullBuilder.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }
        val initial = firstLetter?.toString() ?: "#"
        return Triple(initial, fullBuilder.toString(), initialBuilder.toString())
    }
}
