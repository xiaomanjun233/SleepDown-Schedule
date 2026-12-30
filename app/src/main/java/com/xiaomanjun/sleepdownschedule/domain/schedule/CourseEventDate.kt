package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import java.time.LocalDate

/**
 * Encodes and extracts optional ISO calendar date metadata (`@YYYY-MM-DD`) on `externalKey`
 * so dated events (such as synced exams) match their exact calendar date even when the term
 * start date is unset, changed, or in manual-week mode, without bumping the Room schema.
 */
object CourseEventDate {
    private val trailingDateRegex = Regex("""@(\d{4}-\d{2}-\d{2})$""")

    fun extractDate(externalKey: String?): LocalDate? {
        if (externalKey.isNullOrBlank()) return null
        val match = trailingDateRegex.find(externalKey) ?: return null
        return runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
    }

    fun stripDate(externalKey: String?): String? {
        if (externalKey.isNullOrBlank()) return externalKey
        return externalKey.replace(trailingDateRegex, "")
    }

    fun withDate(externalKey: String, date: LocalDate): String {
        val base = stripDate(externalKey).orEmpty()
        return "$base@$date"
    }
}

internal fun CourseEntity.explicitEventDateOrNull(): LocalDate? =
    CourseEventDate.extractDate(externalKey)
