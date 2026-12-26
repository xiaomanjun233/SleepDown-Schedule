package com.xiaomanjun.sleepdownschedule.feature.ai.files

import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleIcsLines
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

internal data class ExternalIcsDigest(
    val text: String,
    val summary: String,
    val hasSleepDownPeriods: Boolean,
    val eventCount: Int,
    val occurrenceCount: Int
)

private val CompactDate = DateTimeFormatter.BASIC_ISO_DATE
private val CompactDateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
private val CompactDateTimeMinutes = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")
private val DisplayTime = DateTimeFormatter.ofPattern("HH:mm")

private data class RawIcsProp(val name: String, val params: Map<String, String>, val value: String)
private data class RawIcsEvent(val props: Map<String, List<RawIcsProp>>)
private data class ExpandedOccurrence(
    val name: String,
    val location: String,
    val description: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val periodIndices: List<Int>
)

/**
 * Builds a structured, token-efficient digest of an ICS calendar for multimodal/reasoning AI.
 *
 * For external calendars without school period metadata, computes a complete time-slot & duration
 * frequency/proportion table so the model can infer the underlying class + break bell schedule
 * (`timeSlots`) instead of treating every double/triple block as one monolithic period.
 */
internal fun buildIcsAiDigest(bytes: ByteArray): ExternalIcsDigest {
    val raw = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    require(raw.contains("BEGIN:VCALENDAR", ignoreCase = true)) { "所选文件不是有效的 ICS 日历" }
    val unfolded = scheduleIcsLines(raw)
    val hasSleepDownPeriods = unfolded.any {
        it.startsWith("X-SLEEPDOWN-PERIOD:", ignoreCase = true) ||
            it.startsWith("X-SLEEPDOWN-JSON:", ignoreCase = true)
    }
    val events = parseRawEvents(unfolded)
    require(events.isNotEmpty()) { "日历中没有可读取的课程事件" }

    // A moved or cancelled instance replaces the original time within its own series.
    // Read overrides before filtering cancelled entries, regardless of file order.
    val overrides = events.mapNotNull { event ->
        val uid = event.props["UID"]?.firstOrNull()?.value?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val original = event.props["RECURRENCE-ID"]?.firstOrNull() ?: return@mapNotNull null
        uid to original
    }.groupBy({ it.first }, { it.second })

    val expanded = mutableListOf<ExpandedOccurrence>()
    val unexpandedNotes = mutableListOf<String>()
    events.forEach { event ->
        if (event.props["STATUS"]?.firstOrNull()?.value.equals("CANCELLED", true)) return@forEach
        val uid = event.props["UID"]?.firstOrNull()?.value
        val replaced = if (uid != null && "RECURRENCE-ID" !in event.props) overrides[uid].orEmpty() else emptyList()
        val result = tryExpandEvent(event, replaced)
        require(expanded.size + result.occurrences.size <= 20_000) { "日历展开后课次过多，请只导出本学期的课程" }
        expanded += result.occurrences
        result.unexpandedNote?.let { unexpandedNotes += it }
    }

    val distinctOccurrences = expanded.distinctBy {
        listOf(it.name, it.location, it.description, it.start, it.end)
    }.sortedWith(compareBy<ExpandedOccurrence> { it.start }.thenBy { it.name })

    val sleepDownPeriodLines = unfolded
        .filter { it.startsWith("X-SLEEPDOWN-PERIOD:", ignoreCase = true) }
        .map { it.substringAfter(':').trim() }
    val sleepDownTermStart = unfolded
        .firstOrNull { it.startsWith("X-SLEEPDOWN-TERM-START:", ignoreCase = true) }
        ?.substringAfter(':')?.trim()
    val sleepDownTotalWeeks = unfolded
        .firstOrNull { it.startsWith("X-SLEEPDOWN-TOTAL-WEEKS:", ignoreCase = true) }
        ?.substringAfter(':')?.trim()

    if (distinctOccurrences.isEmpty()) {
        // Do not turn a failed expansion into an upload of every calendar field and attachment.
        require(unexpandedNotes.isNotEmpty()) { "日历中没有有效课次，请检查是否已全部取消" }
        return ExternalIcsDigest(
            text = ("【ICS 日历特殊事件，需核对时间】\n" + unexpandedNotes.joinToString("\n")).take(MaxAiExtractedDocumentChars),
            summary = "ICS 日历 · ${unexpandedNotes.size} 条待核对事件",
            hasSleepDownPeriods = hasSleepDownPeriods,
            eventCount = events.size,
            occurrenceCount = 0
        )
    }

    val minDate = distinctOccurrences.minOf { it.start.toLocalDate() }
    val maxDate = distinctOccurrences.maxOf { it.start.toLocalDate() }
    val termOrigin = sleepDownTermStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: minDate
    val sundayFirst = unfolded.any { it.equals("X-SLEEPDOWN-WEEK-START:SUNDAY", ignoreCase = true) }
    val startOfWeek = if (sundayFirst) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val firstWeek = termOrigin.with(TemporalAdjusters.previousOrSame(startOfWeek))

    // 1. Time-slot & duration frequency/proportion statistics for AI bell-grid inference.
    val totalOcc = distinctOccurrences.size
    data class SlotKey(val start: LocalTime, val end: LocalTime)
    val slotCounts = distinctOccurrences
        .groupingBy { SlotKey(it.start.toLocalTime(), it.end.toLocalTime()) }
        .eachCount()
        .entries
        .sortedWith(compareBy<Map.Entry<SlotKey, Int>> { it.key.start }.thenBy { it.key.end })

    val durationCounts = distinctOccurrences
        .groupingBy { Duration.between(it.start, it.end).toMinutes().toInt() }
        .eachCount()
        .entries
        .sortedByDescending { it.value }

    // 2. Group recurring occurrences into compact course entries.
    data class CourseGroupKey(
        val name: String,
        val weekday: Int,
        val start: LocalTime,
        val end: LocalTime,
        val location: String,
        val description: String,
        val periodIndices: List<Int>
    )
    val grouped = distinctOccurrences.groupBy { occ ->
        CourseGroupKey(
            name = occ.name,
            weekday = occ.start.dayOfWeek.value,
            start = occ.start.toLocalTime(),
            end = occ.end.toLocalTime(),
            location = occ.location,
            description = occ.description,
            periodIndices = occ.periodIndices
        )
    }.entries.sortedWith(
        compareBy<Map.Entry<CourseGroupKey, List<ExpandedOccurrence>>> { it.key.weekday }
            .thenBy { it.key.start }
            .thenBy { it.key.name }
    )

    val text = buildString {
        appendLine("【ICS 日历结构化摘要】")
        appendLine("原始事件数：${events.size}；展开总课次：$totalOcc；日期范围：$minDate ~ $maxDate（按${if (sundayFirst) "周日" else "周一"}对齐首周参考起点：$firstWeek）")
        if (sleepDownTermStart != null || sleepDownTotalWeeks != null) {
            appendLine("日历元数据：开学日期=${sleepDownTermStart ?: "未提供"}，总周数=${sleepDownTotalWeeks ?: "未提供"}")
        }
        if (sleepDownPeriodLines.isNotEmpty()) {
            appendLine("日历自带节次作息：")
            sleepDownPeriodLines.forEach { appendLine("  - $it") }
        } else {
            appendLine("节次元数据：无（外部标准 ICS，仅含真实起止时间 DTSTART/DTEND）")
            appendLine("推理要求：请综合下方【时段与时长占比统计】、常规单节时长（如 40/45/50 分钟）与小/大课间规律（如 5/10/15/20 分钟）、双节/三节时长倍率及相邻时段间隔，推理出完整自洽的单节作息 timeSlots（含课间），并将常规课程准确映射到对应连续节次 startSection..endSection；仅对极少数确实无法对齐网格的特殊时段保留 isCustomTime=true。在 changeSummary 中写明推算出的单节时长、课间时长与总节数。")
        }

        appendLine()
        appendLine("【时段与时长占比统计（共 $totalOcc 次课）】")
        appendLine("按单次时长占比：")
        durationCounts.forEach { (minutes, count) ->
            val pct = (count * 1000.0 / totalOcc).roundToInt() / 10.0
            appendLine("  - ${minutes}分钟：${count}次（占 ${String.format(Locale.US, "%.1f", pct)}%）")
        }
        appendLine("按具体起止时段（含相邻间隔）：")
        slotCounts.forEachIndexed { index, (slot, count) ->
            val minutes = Duration.between(slot.start, slot.end).toMinutes()
            val pct = (count * 1000.0 / totalOcc).roundToInt() / 10.0
            val nextStart = slotCounts.getOrNull(index + 1)?.key?.start
            val gapText = nextStart?.let { next ->
                val gap = Duration.between(slot.end, next).toMinutes()
                if (gap >= 0) "，距下一时段开始 ${gap}分钟" else "，与下一时段重叠 ${-gap}分钟"
            }.orEmpty()
            appendLine(
                "  - ${slot.start.format(DisplayTime)}-${slot.end.format(DisplayTime)} " +
                    "(${minutes}分钟，${count}次，占 ${String.format(Locale.US, "%.1f", pct)}%$gapText)"
            )
        }

        appendLine()
        appendLine("【聚合课程清单（共 ${grouped.size} 条）】")
        val weekdayNames = arrayOf("", "周一", "周二", "周三", "周四", "周五", "周六", "周日")
        grouped.forEachIndexed { idx, (key, occs) ->
            val weeks = occs.map { occ ->
                val week = occ.start.toLocalDate().with(TemporalAdjusters.previousOrSame(startOfWeek))
                ChronoUnit.WEEKS.between(firstWeek, week).toInt() + 1
            }.distinct().sorted()
            val durationMin = Duration.between(key.start, key.end).toMinutes()
            val parts = buildList {
                add("${idx + 1}. ${key.name}")
                add(weekdayNames.getOrElse(key.weekday) { "周${key.weekday}" })
                add("${key.start.format(DisplayTime)}-${key.end.format(DisplayTime)}(${durationMin}分)")
                if (key.periodIndices.isNotEmpty()) add("原节次:${key.periodIndices.joinToString(",")}")
                add("周次:[${formatCompactWeeks(weeks)}]")
                if (key.location.isNotBlank()) add("地点:${key.location}")
                if (key.description.isNotBlank()) add("备注:${key.description.replace('\n', ' ').take(160)}")
            }
            appendLine(parts.joinToString(" | "))
        }

        if (unexpandedNotes.isNotEmpty()) {
            appendLine()
            appendLine("【需人工/AI 核对的特殊或例外事件（${unexpandedNotes.size} 条）】")
            unexpandedNotes.take(40).forEach { appendLine("  - $it") }
        }
    }.trim().take(MaxAiExtractedDocumentChars)

    val summary = if (hasSleepDownPeriods) {
        "SleepDown ICS 日历 · ${grouped.size} 条课程（自带节次）"
    } else {
        "外部 ICS 日历 · ${grouped.size} 条聚合课程 / ${slotCounts.size} 个时段（已生成占比统计，交 AI 推算节次与课间）"
    }
    return ExternalIcsDigest(
        text = text,
        summary = summary,
        hasSleepDownPeriods = hasSleepDownPeriods,
        eventCount = events.size,
        occurrenceCount = totalOcc
    )
}

private data class EventExpandResult(
    val occurrences: List<ExpandedOccurrence>,
    val unexpandedNote: String? = null
)

private fun tryExpandEvent(event: RawIcsEvent, overrides: List<RawIcsProp>): EventExpandResult {
    val name = unescapeIcsText(event.props["SUMMARY"]?.firstOrNull()?.value.orEmpty()).ifBlank { "未命名课程" }
    val location = unescapeIcsText(event.props["LOCATION"]?.firstOrNull()?.value.orEmpty())
    val description = unescapeIcsText(event.props["DESCRIPTION"]?.firstOrNull()?.value.orEmpty())
    val recurrenceId = event.props["RECURRENCE-ID"]?.firstOrNull()?.value
    val startProp = event.props["DTSTART"]?.firstOrNull()
        ?: return EventExpandResult(emptyList(), "$name：缺少 DTSTART")
    val start = parseIcsDateTime(startProp)
        ?: return EventExpandResult(emptyList(), "$name（全天或无时刻事件：${startProp.value}，地点：$location）")
    val zone = startProp.timeZone()
    val end = event.props["DTEND"]?.firstOrNull()?.let { parseIcsDateTime(it, zone) }
        ?: event.props["DURATION"]?.firstOrNull()?.value?.let { runCatching { start.plus(Duration.parse(it)) }.getOrNull() }
        ?: return EventExpandResult(emptyList(), "$name（开始 $start，缺少结束时间）")
    if (!end.isAfter(start) || end.toLocalDate() != start.toLocalDate()) {
        return EventExpandResult(emptyList(), "$name（跨日或异常时段：$start ~ $end）")
    }
    val duration = Duration.between(start, end)
    val exclusions = (event.props["EXDATE"].orEmpty() + overrides).flatMap { prop ->
        prop.value.split(',').mapNotNull { value -> parseIcsDateTime(prop.copy(value = value), zone) }
    }.toSet()
    val additions = event.props["RDATE"].orEmpty().flatMap { prop ->
        prop.value.split(',').mapNotNull { value -> parseIcsDateTime(prop.copy(value = value), zone) }
    }
    val rruleRaw = event.props["RRULE"]?.firstOrNull()?.value
    val rrule = rruleRaw?.split(';')
        ?.mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }
        ?.toMap()
    val supportedRrule = rrule == null || (
        rrule.keys.all { it in setOf("FREQ", "INTERVAL", "COUNT", "UNTIL", "BYDAY", "WKST") } &&
            rrule["FREQ"]?.uppercase() in setOf("DAILY", "WEEKLY") &&
            rrule["BYDAY"].orEmpty().none(Char::isDigit)
        )
    if (!supportedRrule) {
        return EventExpandResult(
            emptyList(),
            "$name（$start ~ ${end.toLocalTime()}，复杂重复规则 RRULE:$rruleRaw，地点：$location）"
        )
    }
    val starts = when (rrule?.get("FREQ")?.uppercase()) {
        "WEEKLY" -> expandWeeklyIcs(start, rrule, zone)
        "DAILY" -> expandDailyIcs(start, rrule, zone)
        else -> listOf(start)
    }.plus(additions).distinct().filterNot { it in exclusions }.sorted()

    val embeddedPeriods = event.props["X-SLEEPDOWN-PERIODS"]?.firstOrNull()?.value
        ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
    val occurrences = starts.take(400).map { occStart ->
        ExpandedOccurrence(name, location, description, occStart, occStart.plus(duration), embeddedPeriods)
    }
    val note = if (recurrenceId != null) {
        "调课/例外覆盖（RECURRENCE-ID=$recurrenceId）：$name 改至 ${start.toLocalDate()} ${start.toLocalTime().format(DisplayTime)}-${end.toLocalTime().format(DisplayTime)} 地点:$location"
    } else null
    return EventExpandResult(occurrences, note)
}

private fun formatCompactWeeks(weeks: List<Int>): String {
    if (weeks.isEmpty()) return ""
    val ranges = mutableListOf<String>()
    var rangeStart = weeks.first()
    var prev = rangeStart
    for (index in 1 until weeks.size) {
        val current = weeks[index]
        if (current == prev + 1) {
            prev = current
        } else {
            ranges += if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev"
            rangeStart = current
            prev = current
        }
    }
    ranges += if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev"
    return ranges.joinToString(",")
}

private fun parseRawEvents(lines: List<String>): List<RawIcsEvent> {
    val events = mutableListOf<RawIcsEvent>()
    var current: MutableMap<String, MutableList<RawIcsProp>>? = null
    var nestedDepth = 0
    lines.forEach { line ->
        val trimmed = line.trim().uppercase()
        when {
            trimmed == "BEGIN:VEVENT" -> {
                current = linkedMapOf()
                nestedDepth = 0
            }
            trimmed == "END:VEVENT" -> current?.let {
                events += RawIcsEvent(it.mapValues { entry -> entry.value.toList() })
                current = null
                nestedDepth = 0
            }
            // Skip nested sub-components (e.g. VALARM) so their DESCRIPTION/DURATION never pollute VEVENT.
            current != null && trimmed.startsWith("BEGIN:") -> nestedDepth++
            current != null && trimmed.startsWith("END:") -> if (nestedDepth > 0) nestedDepth--
            current != null && nestedDepth == 0 -> current?.let { map ->
                parseRawProp(line)?.let { prop ->
                    map.getOrPut(prop.name) { mutableListOf() } += prop
                }
            }
        }
    }
    return events
}

private fun parseRawProp(line: String): RawIcsProp? {
    val sep = line.indexOf(':')
    if (sep <= 0) return null
    val header = line.substring(0, sep).split(';')
    val name = header.first().uppercase()
    val params = header.drop(1).mapNotNull { part ->
        val eq = part.indexOf('=')
        if (eq <= 0) null else part.substring(0, eq).uppercase() to part.substring(eq + 1).trim('"')
    }.toMap()
    return RawIcsProp(name, params, line.substring(sep + 1))
}

private fun RawIcsProp.timeZone(): ZoneId =
    params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

private fun parseIcsDateTime(prop: RawIcsProp, zone: ZoneId = prop.timeZone()): LocalDateTime? {
    val value = prop.value.trim()
    if (prop.params["VALUE"].equals("DATE", ignoreCase = true) || (!value.contains('T') && value.length == 8)) return null
    val utc = value.endsWith('Z', ignoreCase = true)
    val raw = if (utc) value.dropLast(1) else value
    val local = runCatching { LocalDateTime.parse(raw, CompactDateTime) }
        .recoverCatching { LocalDateTime.parse(raw, CompactDateTimeMinutes) }
        .getOrNull() ?: return null
    val source = when {
        utc -> ZoneOffset.UTC
        "TZID" in prop.params -> prop.timeZone()
        else -> return local
    }
    return local.atZone(source).withZoneSameInstant(zone).toLocalDateTime()
}

private fun parseRuleUntil(value: String, ref: LocalDateTime, zone: ZoneId): LocalDateTime? {
    if (!value.contains('T') && value.length == 8) {
        return runCatching { LocalDate.parse(value, CompactDate).atTime(LocalTime.MAX) }.getOrNull()
    }
    return parseIcsDateTime(RawIcsProp("UNTIL", emptyMap(), value), zone) ?: ref
}

private fun parseIcsWeekday(value: String): DayOfWeek? = when (value.trim().takeLast(2).uppercase()) {
    "MO" -> DayOfWeek.MONDAY
    "TU" -> DayOfWeek.TUESDAY
    "WE" -> DayOfWeek.WEDNESDAY
    "TH" -> DayOfWeek.THURSDAY
    "FR" -> DayOfWeek.FRIDAY
    "SA" -> DayOfWeek.SATURDAY
    "SU" -> DayOfWeek.SUNDAY
    else -> null
}

private fun expandWeeklyIcs(start: LocalDateTime, rule: Map<String, String>, zone: ZoneId): List<LocalDateTime> {
    val interval = rule["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val count = rule["COUNT"]?.toIntOrNull()?.coerceIn(1, 400)
    val until = rule["UNTIL"]?.let { parseRuleUntil(it, start, zone) }
    val weekStart = rule["WKST"]?.let(::parseIcsWeekday) ?: DayOfWeek.MONDAY
    val weekdays = rule["BYDAY"]?.split(',')?.mapNotNull(::parseIcsWeekday)?.distinct()
        .orEmpty().ifEmpty { listOf(start.dayOfWeek) }
        .map { (it.value - weekStart.value + 7) % 7 }.sorted()
    val firstWeek = start.toLocalDate().with(TemporalAdjusters.previousOrSame(weekStart))
    val out = mutableListOf<LocalDateTime>()
    var weekOffset = 0L
    while (out.size < (count ?: 400) && weekOffset < 60L * interval) {
        val week = firstWeek.plusWeeks(weekOffset)
        weekdays.forEach { day ->
            val candidate = week.plusDays(day.toLong()).atTime(start.toLocalTime())
            if (!candidate.isBefore(start) && (until == null || !candidate.isAfter(until)) && out.size < (count ?: 400)) {
                out += candidate
            }
        }
        if (until != null && week.atStartOfDay().isAfter(until)) break
        weekOffset += interval
    }
    return out
}

private fun expandDailyIcs(start: LocalDateTime, rule: Map<String, String>, zone: ZoneId): List<LocalDateTime> {
    val interval = rule["INTERVAL"]?.toLongOrNull()?.coerceAtLeast(1) ?: 1L
    val count = rule["COUNT"]?.toIntOrNull()?.coerceIn(1, 400)
    val until = rule["UNTIL"]?.let { parseRuleUntil(it, start, zone) }
    val weekdays = rule["BYDAY"]?.split(',')?.mapNotNull(::parseIcsWeekday)?.toSet().orEmpty()
    val out = mutableListOf<LocalDateTime>()
    var candidate = start
    var checked = 0
    while (out.size < (count ?: 400) && checked < 420) {
        if ((weekdays.isEmpty() || candidate.dayOfWeek in weekdays) && (until == null || !candidate.isAfter(until))) {
            out += candidate
        }
        if (until != null && candidate.isAfter(until)) break
        candidate = candidate.plusDays(interval)
        checked++
    }
    return out
}

private fun unescapeIcsText(value: String): String = value
    .replace("\\n", "\n", ignoreCase = true)
    .replace("\\,", ",")
    .replace("\\;", ";")
    .replace("\\\\", "\\")
    .trim()
