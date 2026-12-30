package com.xiaomanjun.sleepdownschedule.domain.campus

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class CampusRecord(
    val title: String,
    val details: List<String> = emptyList(),
    val fields: Map<String, String> = emptyMap(),
) {
    /** Look up a semantic field key first, then fall back to label-prefixed detail lines. */
    fun value(key: String, fallbackLabels: List<String>): String {
        fields[key]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        for (detail in details) {
            val sep = detail.indexOfFirst { it == ':' || it == '：' }
            if (sep <= 0) continue
            val label = detail.substring(0, sep).trim()
            if (fallbackLabels.any { label.equals(it, ignoreCase = true) }) {
                val content = detail.substring(sep + 1).trim()
                if (content.isNotEmpty()) return content
            }
        }
        return ""
    }
}

data class CampusTimeSlot(val number: Int, val start: String, val end: String)

data class CampusTimetableCourse(
    val name: String,
    val code: String,
    val group: String,
    val teacher: String,
    val room: String,
    val weekday: Int,
    val startSection: Int,
    val endSection: Int,
    val weeks: List<Int>,
    val note: String,
    val startTime: String? = null,
    val endTime: String? = null,
)

data class CampusTimetableResult(
    val term: String,
    val totalWeeks: Int,
    val startDate: String?,
    val timeSlots: List<CampusTimeSlot>,
    val courses: List<CampusTimetableCourse>,
    val skippedCount: Int = 0,
)

data class CampusCreditSummary(
    val earned: Double,
    val total: Double,
    val passedCount: Int,
    val failedCount: Int,
    val courseCount: Int,
)

data class CampusCreditRequirementProgress(
    val title: String,
    val group: String,
    val required: Double,
    val earned: Double,
) {
    val remaining: Double get() = (required - earned).coerceAtLeast(0.0)
}

data class CampusCreditCategoryStat(
    val label: String,
    val earned: Double,
    val total: Double,
    val courseCount: Int,
)

object CampusCreditsCalculator {
    fun summarize(records: List<CampusRecord>): CampusCreditSummary {
        var earned = 0.0
        var total = 0.0
        var passed = 0
        var failed = 0
        for (record in records) {
            val credits = creditsOf(record)
            val score = scoreOf(record)
            if (credits != null) total += credits
            if (isFailed(score)) {
                failed++
            } else {
                if (score.isNotBlank()) passed++
                if (credits != null) earned += credits
            }
        }
        return CampusCreditSummary(earned, total, passed, failed, records.size)
    }

    fun requirements(
        requirementRecords: List<CampusRecord>,
        gradeRecords: List<CampusRecord>,
    ): List<CampusCreditRequirementProgress> = requirementRecords.mapNotNull { record ->
        val required = record.value("required", listOf("要求学分", "Required"))
            .replace(",", "")
            .trim()
            .toDoubleOrNull() ?: return@mapNotNull null
        val group = record.value("group", listOf("类别", "Group")).ifBlank { "毕业学分要求" }
        val explicitMatch = record.fields["match"].orEmpty().trim()
        val matchField = explicitMatch.ifEmpty { if (group.contains("公选")) "category" else "type" }
        val title = record.title.trim()
        val earnedFromGrades = gradeRecords.sumOf { grade ->
            val matched = when (matchField) {
                "title" -> grade.title.trim() == title
                else -> grade.fields[matchField]?.trim() == title
            }
            if (matched && !isFailed(scoreOf(grade))) creditsOf(grade) ?: 0.0 else 0.0
        }
        val explicitDone = record.value("done", listOf("实修学分", "已修学分", "已获学分"))
            .replace(",", "")
            .trim()
            .toDoubleOrNull()
            ?.takeIf { it >= 0.0 }
        val hasMatchedGrade = gradeRecords.any { grade ->
            when (matchField) {
                "title" -> grade.title.trim() == title
                else -> grade.fields[matchField]?.trim() == title
            }
        }
        val earned = if (explicitDone != null && (gradeRecords.isEmpty() || !hasMatchedGrade)) {
            explicitDone
        } else {
            earnedFromGrades
        }
        CampusCreditRequirementProgress(title, group, required, earned)
    }

    fun breakdownByType(records: List<CampusRecord>): List<CampusCreditCategoryStat> {
        if (records.isEmpty()) return emptyList()
        val buckets = linkedMapOf<String, Triple<Double, Double, Int>>()
        for (record in records) {
            val label = record.value("type", listOf("课程类别", "课程性质", "Type"))
                .ifBlank { record.value("category", listOf("课程归属", "类别", "Category")) }
                .trim()
            if (label.isEmpty()) continue
            val credits = creditsOf(record) ?: 0.0
            val passed = !isFailed(scoreOf(record))
            val cur = buckets[label] ?: Triple(0.0, 0.0, 0)
            buckets[label] = Triple(
                cur.first + if (passed) credits else 0.0,
                cur.second + credits,
                cur.third + 1,
            )
        }
        return buckets.entries
            .map { (label, stats) -> CampusCreditCategoryStat(label, stats.first, stats.second, stats.third) }
            .sortedByDescending { it.earned }
    }

    fun groupByTerm(records: List<CampusRecord>): List<Pair<String, List<CampusRecord>>> {
        if (records.isEmpty()) return emptyList()
        val grouped = linkedMapOf<String, MutableList<CampusRecord>>()
        for (record in records) {
            val term = record.value("term", listOf("学期", "学年学期", "Term")).trim()
            grouped.getOrPut(term) { mutableListOf() }.add(record)
        }
        return grouped.entries.map { it.key to it.value }
    }

    fun primary(progress: List<CampusCreditRequirementProgress>): List<CampusCreditRequirementProgress> {
        if (progress.isEmpty()) return emptyList()
        progress.filter { it.group == "毕业学分要求" }.takeIf { it.isNotEmpty() }?.let { return it }
        progress.filter { it.group == "公选课学分要求" }.takeIf { it.isNotEmpty() }?.let { return it }
        val firstGroup = progress.first().group
        return progress.filter { it.group == firstGroup }
    }

    fun creditsOf(record: CampusRecord): Double? =
        record.value("credits", listOf("学分", "Credits", "Credit"))
            .replace(",", "")
            .trim()
            .toDoubleOrNull()
            ?.takeIf { it >= 0.0 }

    fun scoreOf(record: CampusRecord): String =
        record.value("score", listOf("成绩", "Score", "Grade"))

    fun gpaOf(record: CampusRecord): Double? =
        record.value("gpa", listOf("绩点", "GPA", "学分绩点"))
            .replace(",", "")
            .trim()
            .toDoubleOrNull()
            ?.takeIf { it.isFinite() && it >= 0.0 && it <= 5.5 }

    /** Credit-weighted GPA across records exposing GPA; falls back to unweighted mean if credits absent. */
    fun weightedGpa(records: List<CampusRecord>): Double? {
        var weightedSum = 0.0
        var weightTotal = 0.0
        var plainSum = 0.0
        var plainCount = 0
        for (record in records) {
            val gpa = gpaOf(record) ?: continue
            plainSum += gpa
            plainCount++
            val c = creditsOf(record)?.takeIf { it > 0.0 }
            if (c != null) {
                weightedSum += gpa * c
                weightTotal += c
            }
        }
        return when {
            weightTotal > 0.0 -> weightedSum / weightTotal
            plainCount > 0 -> plainSum / plainCount
            else -> null
        }
    }

    /** Credit-weighted numeric score average across records with numeric scores (0..100). */
    fun averageScore(records: List<CampusRecord>): Double? {
        var weightedSum = 0.0
        var weightTotal = 0.0
        var plainSum = 0.0
        var plainCount = 0
        for (record in records) {
            val score = scoreOf(record).trim().toDoubleOrNull()?.takeIf { it in 0.0..150.0 } ?: continue
            plainSum += score
            plainCount++
            val c = creditsOf(record)?.takeIf { it > 0.0 }
            if (c != null) {
                weightedSum += score * c
                weightTotal += c
            }
        }
        return when {
            weightTotal > 0.0 -> weightedSum / weightTotal
            plainCount > 0 -> plainSum / plainCount
            else -> null
        }
    }

    fun isFailed(score: String): Boolean {
        val text = score.trim()
        if (text.isEmpty()) return false
        val numeric = text.toDoubleOrNull()
        if (numeric != null) return numeric < 60.0
        val upper = text.uppercase()
        return upper.contains("不及格") || upper.contains("未通过") || upper.contains("FAIL")
    }

    fun formatCredit(value: Double): String {
        val rounded = (value * 100).toLong() / 100.0
        return if (abs(rounded - rounded.toLong()) < 1e-9) rounded.toLong().toString() else rounded.toString()
    }
}

data class CampusExamEntry(
    val id: String,
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val location: String,
    val seat: String,
    val note: String,
    val term: String = "",
)

internal data class CampusDatedExam(
    val entry: CampusExamEntry,
    val date: LocalDate?,
    val daysLeft: Int?,
    val finished: Boolean,
)

internal class CampusExamAgenda(exams: List<CampusExamEntry>, now: LocalDateTime) {
    val upcoming: List<CampusDatedExam>
    val pastByTerm: Map<String, List<CampusDatedExam>>
    private val today = now.toLocalDate()
    private var validFrom = LocalTime.MIN
    private var nextEnd: LocalTime? = null

    // Counts, day badges and term groups only change on a finish boundary or at midnight.
    fun isCurrentAt(time: LocalDateTime): Boolean = time.toLocalDate() == today &&
        time.toLocalTime() >= validFrom && (nextEnd?.let { time.toLocalTime() < it } ?: true)

    init {
        val (pending, past) = exams.map { entry ->
            val date = runCatching { LocalDate.parse(entry.date) }.getOrNull()
            val daysLeft = date?.let { ChronoUnit.DAYS.between(today, it).toInt() }
            // Legacy entries without a usable end remain pending until the date changes.
            val end = if (daysLeft == 0) runCatching { LocalTime.parse(entry.endTime) }.getOrNull() else null
            val finished = (daysLeft != null && daysLeft < 0) || (end != null && now.toLocalTime() >= end)
            if (end != null) {
                if (finished) validFrom = maxOf(validFrom, end) else nextEnd = minOf(nextEnd ?: end, end)
            }
            CampusDatedExam(entry, date, daysLeft, finished)
        }.partition { !it.finished }
        val order = compareBy<CampusDatedExam>({ it.date ?: LocalDate.MAX }, { it.entry.startTime })
        upcoming = pending.sortedWith(order)
        pastByTerm = past.sortedWith(order.reversed()).groupBy { exam ->
            exam.entry.term.trim().ifEmpty {
                // Older caches and some adapters have only the date. January belongs
                // to the autumn term of the preceding calendar year.
                val date = requireNotNull(exam.date)
                val year = if (date.monthValue >= 9) date.year else date.year - 1
                val number = if (date.monthValue in 2..8) 2 else 1
                "$year-${year + 1}-$number"
            }
        }
    }
}

data class CampusExamTime(val date: String, val start: String, val end: String)

object CampusExamKeys {
    private const val Prefix = "campus_exam:"

    fun bindingPrefix(packId: String, bindingId: String): String {
        require(packId.isNotBlank() && ':' !in packId) { "校园包标识无效" }
        require(bindingId.isNotBlank() && ':' !in bindingId) { "账号绑定标识无效" }
        return "$Prefix$packId:$bindingId:"
    }

    fun scopedKey(packId: String, bindingId: String, examId: String, date: LocalDate? = null): String {
        require(examId.isNotBlank()) { "考试标识无效" }
        val base = "${bindingPrefix(packId, bindingId)}$examId"
        return if (date != null) "$base@$date" else base
    }

    fun identityKey(externalKey: String?): String? =
        externalKey?.substringBefore('@')?.takeIf { it.isNotBlank() }

    fun legacyKey(packId: String, examId: String): String {
        require(packId.isNotBlank() && ':' !in packId) { "校园包标识无效" }
        require(examId.isNotBlank()) { "考试标识无效" }
        return "$Prefix$packId:$examId"
    }

    fun examIdFromScopedKey(packId: String, bindingId: String, externalKey: String?): String? {
        val prefix = bindingPrefix(packId, bindingId)
        val base = identityKey(externalKey) ?: return null
        return base.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.takeIf { it.isNotBlank() }
    }
}

object CampusExamParser {
    private val dateRegex = Regex("""(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""")
    private val rangeRegex = Regex("""(\d{1,2}):(\d{2})\s*[-~—–至到]\s*(\d{1,2}):(\d{2})""")
    private val singleRegex = Regex("""(\d{1,2}):(\d{2})""")
    private val unscheduledRegex = Regex("""未安排|待定|待安排|未排考|未排|待通知|未公布|tbd|tba""", RegexOption.IGNORE_CASE)
    private val dateOnlySuffixRegex = Regex("""^\s*日?\s*$""")

    private fun normalizeTimeText(raw: String): String = raw.trim()
        .replace('：', ':')
        .replace('～', '~')
        .replace('—', '-')
        .replace('–', '-')
        .replace('\u3000', ' ')

    private fun parseIsoDate(text: String): String? {
        val dateMatch = dateRegex.find(text) ?: return null
        val iso = "${dateMatch.groupValues[1]}-${dateMatch.groupValues[2].padStart(2, '0')}-${dateMatch.groupValues[3].padStart(2, '0')}"
        return iso.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
    }

    private fun parseUnscheduledDate(timeText: String, noteText: String): String? {
        val normTime = normalizeTimeText(timeText)
        if (normTime.isNotEmpty()) {
            // Reject strings with clock tokens (e.g. "2026-03-12 25:30-26:00") so bad times still abort the batch.
            if (':' in normTime) return null
            val match = dateRegex.find(normTime)
            if (match != null) {
                val iso = parseIsoDate(normTime) ?: return null
                val remainder = normTime.removeRange(match.range)
                return if (unscheduledRegex.containsMatchIn(remainder) || dateOnlySuffixRegex.matches(remainder)) {
                    iso
                } else {
                    null
                }
            }
            return "".takeIf { unscheduledRegex.containsMatchIn(normTime) }
        }
        if (noteText.isBlank() || !unscheduledRegex.containsMatchIn(noteText)) return null
        if (noteText.contains("地点") && !noteText.contains("时间")) return null
        return parseIsoDate(normalizeTimeText(noteText)).orEmpty()
    }

    fun parseExamTime(raw: String): CampusExamTime? {
        val text = normalizeTimeText(raw)
        val iso = parseIsoDate(text) ?: return null
        fun minutes(hour: String, minute: String): Int? {
            val h = hour.toInt().takeIf { it in 0..23 } ?: return null
            val m = minute.toInt().takeIf { it in 0..59 } ?: return null
            return h * 60 + m
        }
        val range = rangeRegex.find(text)
        val clock = range ?: singleRegex.find(text) ?: return null
        val start = minutes(clock.groupValues[1], clock.groupValues[2]) ?: return null
        // Some schools supply only a starting time. Retain their existing two-hour convention.
        val end = if (range == null) {
            if (singleRegex.findAll(text).count() != 1) return null
            start + 120
        } else minutes(range.groupValues[3], range.groupValues[4]) ?: return null
        if (end <= start || end >= 24 * 60) return null
        return CampusExamTime(iso, formatHm(start), formatHm(end))
    }

    fun toEntries(packId: String, records: List<CampusRecord>): List<CampusExamEntry> {
        val prefix = "cp_exam_${packId}_"
        val seenSeeds = HashMap<String, Int>()
        // A missing row is indistinguishable from a deletion once a snapshot reaches Room.
        return records.map { record ->
            require(record.title.isNotBlank()) { "考试名称缺失，已保留原有安排" }
            val timeText = record.value("time", listOf("时间", "考试时间", "Time"))
            val rawNote = record.value("note", listOf("备注", "Note"))
            val parsed = parseExamTime(timeText)
            val unscheduledDate = if (parsed == null) parseUnscheduledDate(timeText, rawNote) else null
            require(parsed != null || unscheduledDate != null) { "考试时间不完整，已保留原有安排" }
            val date = parsed?.date ?: unscheduledDate.orEmpty()
            val start = parsed?.start.orEmpty()
            val end = parsed?.end.orEmpty()
            val location = record.value("location", listOf("地点", "考试地点", "Location"))
            val seat = record.value("seat", listOf("座位号", "座位", "Seat"))
            val examName = record.value("examName", listOf("考试", "考试类型", "考试科目", "Exam"))
            val term = record.value("term", listOf("学期", "学年学期", "Term", "Semester"))
            val note = listOfNotNull(
                examName.takeIf { it.isNotBlank() && !record.title.contains(it) },
                rawNote.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            // Prefer an explicit school-supplied stable exam/course ID when available.
            // Otherwise derive a stable identity from title, term, and exam slot without volatile room/seat.
            val stableRemoteId = record.value(
                "examId",
                listOf("id", "examId", "kcid", "courseId", "kch", "课程编号", "考试编号"),
            ).trim()
            val baseSeed = if (stableRemoteId.isNotEmpty()) {
                listOf(packId, "id", term.trim(), stableRemoteId).joinToString("|")
            } else {
                listOf(packId, term.trim(), record.title.trim(), date, start, end)
                    .joinToString("|")
            }
            val occurrence = seenSeeds.merge(baseSeed, 1, Int::plus) ?: 1
            val seed = if (occurrence == 1) baseSeed else "$baseSeed#$occurrence"
            CampusExamEntry(
                id = prefix + CampusCrypto.md5Hex(seed.toByteArray(Charsets.UTF_8)).take(16),
                title = record.title,
                date = date,
                startTime = start,
                endTime = end,
                location = location,
                seat = seat,
                note = note,
                term = term,
            )
        }.distinctBy { it.id }
    }

    private fun formatHm(minutes: Int): String =
        "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"
}
