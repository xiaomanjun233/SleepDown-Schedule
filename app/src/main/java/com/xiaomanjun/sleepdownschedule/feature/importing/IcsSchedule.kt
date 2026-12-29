package com.xiaomanjun.sleepdownschedule.feature.importing
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodPartCounts
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseAnchorPeriodsForTimeRange
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.inferPeriodCounts
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import com.xiaomanjun.sleepdownschedule.domain.schedule.courseReminderSessions
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleIcsLines

import com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock

import android.content.Context
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.CanonicalScheduleJson
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object IcsScheduleCodec {
    fun isSleepDown(bytes: ByteArray): Boolean = bytes.toString(Charsets.UTF_8).lineSequence().any {
        it.startsWith("X-SLEEPDOWN-", ignoreCase = true) ||
            (it.startsWith("PRODID:", ignoreCase = true) && it.contains("SleepDown", ignoreCase = true))
    }
    private val compactDate = DateTimeFormatter.BASIC_ISO_DATE
    private val compactDateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val compactDateTimeMinutes = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")
    private val displayTime = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(bytes: ByteArray, baseConfig: ScheduleConfigEntity): Result<ImportDraft> = runCatching {
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        require(text.contains("BEGIN:VCALENDAR", ignoreCase = true)) { "所选文件不是有效的 ICS 日历" }
        val lines = scheduleIcsLines(text)
        lines.firstOrNull { it.startsWith("X-SLEEPDOWN-JSON:") }?.let { line ->
            val document=java.util.Base64.getDecoder().decode(line.substringAfter(':')).toString(Charsets.UTF_8)
            return@runCatching CanonicalScheduleJson.decode(document,baseConfig)
        }
        val metadata = parseSleepDownMetadata(lines)
        val calendarConfig = baseConfig.copy(weekStartsOnSunday = metadata.weekStartsOnSunday
            ?: if (isSleepDown(bytes)) false else baseConfig.weekStartsOnSunday)
        val events = parseEvents(lines)
        require(events.isNotEmpty()) { "ICS 中没有找到日历事件" }
        require(events.none { "RECURRENCE-ID" in it.properties }) { "日历包含单次例外安排，请通过 AI 文件导入核对" }

        val occurrences = events.flatMap(::expandEvent).distinctBy {
            listOf(it.name, it.location, it.description, it.start, it.end, it.customPeriodTimes)
        }
        require(occurrences.isNotEmpty()) { "ICS 中没有可导入的定时课程事件" }

        val firstMonday = com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(
            calendarConfig, metadata.termStartDate ?: occurrences.minOf { it.start.toLocalDate() })
        val rawLastWeek = occurrences.maxOf { occurrence ->
            ChronoUnit.WEEKS.between(firstMonday, com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(calendarConfig, occurrence.start.toLocalDate())).toInt() + 1
        }
        val totalWeeks = (metadata.totalWeeks ?: rawLastWeek).coerceIn(1, 60)
        require(rawLastWeek <= totalWeeks) { "日历日期超出课表周数范围，请通过 AI 文件导入确认学期范围" }
        val usable = occurrences.filter { occurrence ->
            val week = ChronoUnit.WEEKS.between(
                firstMonday,
                com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(calendarConfig, occurrence.start.toLocalDate())
            ).toInt() + 1
            week in 1..totalWeeks
        }

        val timeRanges = usable
            .map { it.start.toLocalTime() to it.end.toLocalTime() }
            .distinct()
            .sortedWith(compareBy<Pair<LocalTime, LocalTime>> { it.first }.thenBy { it.second })
        require(timeRanges.isNotEmpty()) { "ICS 中没有可识别的课程时间" }
        // Events on different weekdays may overlap in clock time. Split at event boundaries
        // instead of making each event a global period, which creates an invalid bell scheme.
        val boundaries = timeRanges.flatMap { listOf(it.first, it.second) }.distinct().sorted()
        val inferredRanges = boundaries.zipWithNext().filter { (start, end) ->
            timeRanges.any { it.first <= start && it.second >= end }
        }
        val inferredPeriods = inferredRanges.mapIndexed { index, range ->
            PeriodEntity(
                periodIndex = index + 1,
                startTime = range.first.format(displayTime),
                endTime = range.second.format(displayTime),
                scheduleId = baseConfig.id
            )
        }
        val periods = metadata.periods.ifEmpty { inferredPeriods }
            .distinctBy { it.periodIndex }
            .sortedBy { it.periodIndex }
            .map { it.copy(scheduleId = baseConfig.id) }
        val periodsByIndex = periods.associateBy { it.periodIndex }

        data class CourseKey(
            val name: String,
            val teacher: String?,
            val location: String?,
            val weekday: Int,
            val sourceIdentity: String,
            val note: String?,
            val periods: List<Int>,
            val start: LocalTime,
            val end: LocalTime,
            val customPeriodTimes: String?
        )

        val grouped = usable.groupBy { occurrence ->
            val teacher = extractTeacher(occurrence.description)
            val embeddedPeriods = occurrence.periodIndices
                .filter { it in periodsByIndex }
                .distinct()
                .sorted()
            val anchors = embeddedPeriods.ifEmpty {
                courseAnchorPeriodsForTimeRange(occurrence.start.toLocalTime(), occurrence.end.toLocalTime(), periods)
            }
            CourseKey(
                name = occurrence.name.ifBlank { "未命名课程" },
                teacher = teacher,
                location = occurrence.location.takeIf { it.isNotBlank() },
                weekday = occurrence.start.dayOfWeek.value,
                sourceIdentity = occurrence.sourceCourseId ?: "generic-${anchors.joinToString(",")}",
                note = occurrence.description
                    .takeIf { it.isNotBlank() }
                    ?.takeUnless { description -> teacher != null && description.trim() == "教师：$teacher" },
                periods = anchors,
                start = occurrence.start.toLocalTime(),
                end = occurrence.end.toLocalTime(),
                customPeriodTimes = occurrence.customPeriodTimes
            )
        }
        val courses = grouped.map { (key, values) ->
            val weeks = values.map { occurrence ->
                ChronoUnit.WEEKS.between(
                    firstMonday,
                    com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(calendarConfig, occurrence.start.toLocalDate())
                ).toInt() + 1
            }.filter { it in 1..totalWeeks }.distinct().sorted()
            val standardStart = key.periods.firstOrNull()?.let(periodsByIndex::get)?.startTime
            val standardEnd = key.periods.lastOrNull()?.let(periodsByIndex::get)?.endTime
            val hasDistinctTime = key.start.format(displayTime) != standardStart ||
                key.end.format(displayTime) != standardEnd
            val clock = normalizeCourseClock(
                key.start.format(displayTime).takeIf { hasDistinctTime || key.customPeriodTimes != null },
                key.end.format(displayTime).takeIf { hasDistinctTime || key.customPeriodTimes != null },
                key.customPeriodTimes,
                key.periods
            )
            CourseEntity(
                name = key.name,
                teacher = key.teacher,
                location = key.location,
                weekday = key.weekday,
                periods = key.periods,
                weeks = weeks,
                weekParity = WeekParity.ALL,
                note = key.note,
                customStartTime = clock.start,
                customEndTime = clock.end,
                customPeriodTimes = clock.periodTimes,
                scheduleId = baseConfig.id
            )
        }.filter { it.weeks.isNotEmpty() }
            .sortedWith(compareBy<CourseEntity> { it.weekday }.thenBy { it.periods.firstOrNull() ?: 0 }.thenBy { it.name })
        require(courses.isNotEmpty()) { "ICS 中没有可导入的课程" }

        val termStart = metadata.termStartDate ?: firstMonday
        val today = LocalDate.now()
        val detectedWeek = effectiveCurrentWeek(calendarConfig.copy(termStartDate = termStart.toString(),
            totalWeeks = totalWeeks, autoCurrentWeek = true), today)
        val inferredCounts = inferPeriodCounts(periods)
        val counts = metadata.partCounts?.takeIf {
            it.morning + it.noon + it.afternoon + it.evening == periods.size
        } ?: inferredCounts
        ImportDraft(
            config = calendarConfig.copy(
                totalWeeks = totalWeeks,
                currentWeek = detectedWeek,
                termStartDate = termStart.toString(),
                autoCurrentWeek = true,
                morningPeriodCount = counts.morning,
                noonPeriodCount = counts.noon,
                afternoonPeriodCount = counts.afternoon,
                eveningPeriodCount = counts.evening
            ),
            periods = periods,
            courses = courses,
            notices = if (metadata.periods.isEmpty()) listOf(
                "此日历没有学校节次，已按事件起止时间生成 ${periods.size} 个显示节次，保留各课程的实际时间。请核对开学日期与作息。"
            ) else emptyList()
        )
    }

    fun export(
        calendarName: String,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        courses: List<CourseEntity>,
        today: LocalDate = LocalDate.now(),
        catalog: com.xiaomanjun.sleepdownschedule.model.TimetableCatalog = com.xiaomanjun.sleepdownschedule.model.TimetableCatalog()
    ): String {
        val timeZoneId = ZoneId.systemDefault().id
        val periodsByIndex = periods.associateBy { it.periodIndex }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC)
            .format(Instant.now())
        return buildString {
            appendLine("BEGIN:VCALENDAR")
            appendLine("VERSION:2.0")
            appendLine("PRODID:-//SleepDown Schedule//Course Schedule//CN")
            appendLine("CALSCALE:GREGORIAN")
            appendLine("METHOD:PUBLISH")
            appendLine("X-WR-CALNAME:${escapeText(calendarName)}")
            appendLine("X-SLEEPDOWN-SCHEMA:2")
            val native = "X-SLEEPDOWN-JSON:" + java.util.Base64.getEncoder().encodeToString(
                buildCanonicalScheduleJson(config,periods,courses,catalog).toByteArray(Charsets.UTF_8))
            native.chunked(74).forEachIndexed { index,line -> appendLine(if(index==0) line else " $line") }
            appendLine("X-SLEEPDOWN-TOTAL-WEEKS:${config.totalWeeks}")
            appendLine("X-SLEEPDOWN-WEEK-START:${if (config.weekStartsOnSunday) "SUNDAY" else "MONDAY"}")
            config.termStartDate?.let { appendLine("X-SLEEPDOWN-TERM-START:$it") }
            appendLine("X-SLEEPDOWN-PART-COUNTS:${config.morningPeriodCount},${config.noonPeriodCount},${config.afternoonPeriodCount},${config.eveningPeriodCount}")
            periods.sortedBy { it.periodIndex }.forEach { period ->
                appendLine("X-SLEEPDOWN-PERIOD:${period.periodIndex},${period.startTime},${period.endTime}")
            }
            courses.sortedWith(compareBy<CourseEntity> { it.weekday }.thenBy { it.name }).forEach { course ->
                course.weeks.distinct().sorted()
                    .filter { it in 1..config.totalWeeks && parityMatches(course.weekParity, it) }
                    .forEach { week ->
                        val date = scheduleWeekStartDate(config, week, today).plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(config, course.weekday))
                        val occurrence = com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement(course,config,periods,catalog,date)
                        val ranges = courseReminderSessions(occurrence,periods).mapNotNull { session ->
                            val start = courseStartTime(session,periods) ?: return@mapNotNull null
                            val end = courseEndTime(session,periods) ?: return@mapNotNull null
                            IcsPeriodRange(com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeSegments(session,periods)
                                .map { it.index }.filter { it > 0 },start,end)
                        }
                        ranges.forEachIndexed { rangeIndex, range ->
                            val start = date.atTime(range.start)
                            val end = date.atTime(range.end)
                            appendLine("BEGIN:VEVENT")
                            appendLine("UID:sleepdown-${config.id}-${course.id}-$week-$rangeIndex@sleepdown.local")
                            appendLine("DTSTAMP:$stamp")
                            appendLine("DTSTART;TZID=$timeZoneId:${start.format(compactDateTime)}")
                            appendLine("DTEND;TZID=$timeZoneId:${end.format(compactDateTime)}")
                            appendLine("SUMMARY:${escapeText(course.name)}")
                            appendLine("X-SLEEPDOWN-COURSE-ID:${course.id}")
                            course.location?.takeIf { it.isNotBlank() }?.let { appendLine("LOCATION:${escapeText(it)}") }
                            val description = listOfNotNull(
                                course.teacher?.takeIf { it.isNotBlank() }?.let { "教师：$it" },
                                course.note?.takeIf { it.isNotBlank() }
                            ).joinToString("\\n")
                            if (description.isNotBlank()) appendLine("DESCRIPTION:${escapeText(description)}")
                            appendLine("X-SLEEPDOWN-WEEK:$week")
                            appendLine("X-SLEEPDOWN-PERIODS:${range.indices.joinToString(",")}")
                            com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes(
                                com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes(course.customPeriodTimes)
                                    .filter { it.index in range.indices })?.let { appendLine("X-SLEEPDOWN-PERIOD-TIMES:$it") }
                            appendLine("END:VEVENT")
                        }
                    }
            }
            appendLine("END:VCALENDAR")
        }.replace("\r\n", "\n").replace("\n", "\r\n")
    }

    fun writeShareFile(
        context: Context,
        calendarName: String,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        courses: List<CourseEntity>,
        catalog: com.xiaomanjun.sleepdownschedule.model.TimetableCatalog = com.xiaomanjun.sleepdownschedule.model.TimetableCatalog()
    ): File {
        val directory = File(context.cacheDir, "shared_schedules").apply { mkdirs() }
        val safeName = calendarName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "SleepDown课表" }
        return File(directory, "$safeName.ics").apply {
            writeText(export(calendarName, config, periods, courses, catalog = catalog), Charsets.UTF_8)
        }
    }

    private data class IcsProperty(val name: String, val parameters: Map<String, String>, val value: String)
    private data class IcsEvent(val properties: Map<String, List<IcsProperty>>)
    private data class Occurrence(
        val name: String,
        val location: String,
        val description: String,
        val start: LocalDateTime,
        val end: LocalDateTime,
        val periodIndices: List<Int> = emptyList(),
        val sourceCourseId: String? = null,
        val customPeriodTimes: String? = null
    )

    private data class SleepDownMetadata(
        val totalWeeks: Int? = null,
        val termStartDate: LocalDate? = null,
        val partCounts: PeriodPartCounts? = null,
        val periods: List<PeriodEntity> = emptyList(),
        val weekStartsOnSunday: Boolean? = null
    )

    private data class IcsPeriodRange(val indices: List<Int>, val start: LocalTime, val end: LocalTime)

    private fun parseSleepDownMetadata(lines: List<String>): SleepDownMetadata {
        val properties = lines.filter { it.startsWith("X-SLEEPDOWN-", true) }.mapNotNull(::parseProperty)
        val totalWeeks = properties.firstOrNull { it.name == "X-SLEEPDOWN-TOTAL-WEEKS" }?.value?.toIntOrNull()
        val termStart = properties.firstOrNull { it.name == "X-SLEEPDOWN-TERM-START" }?.value
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val counts = properties.firstOrNull { it.name == "X-SLEEPDOWN-PART-COUNTS" }?.value
            ?.split(',')?.mapNotNull(String::toIntOrNull)
            ?.takeIf { it.size == 4 }
            ?.let { PeriodPartCounts(it[0], it[1], it[2], it[3]) }
        val periods = properties.filter { it.name == "X-SLEEPDOWN-PERIOD" }.mapNotNull { property ->
            val values = property.value.split(',')
            val index = values.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val start = values.getOrNull(1)?.takeIf { runCatching { LocalTime.parse(it) }.isSuccess } ?: return@mapNotNull null
            val end = values.getOrNull(2)?.takeIf { runCatching { LocalTime.parse(it) }.isSuccess } ?: return@mapNotNull null
            PeriodEntity(index, start, end)
        }
        val sundayFirst = properties.firstOrNull { it.name == "X-SLEEPDOWN-WEEK-START" }?.value?.let {
            when (it.uppercase()) { "SUNDAY" -> true; "MONDAY" -> false; else -> null }
        }
        return SleepDownMetadata(totalWeeks, termStart, counts, periods, sundayFirst)
    }

    private fun parseEvents(unfolded: List<String>): List<IcsEvent> {
        val events = mutableListOf<IcsEvent>()
        var current: MutableMap<String, MutableList<IcsProperty>>? = null
        unfolded.forEach { line ->
            when (line.trim().uppercase()) {
                "BEGIN:VEVENT" -> current = linkedMapOf()
                "END:VEVENT" -> current?.let { values ->
                    events += IcsEvent(values.mapValues { it.value.toList() })
                    current = null
                }
                else -> current?.let { values ->
                    parseProperty(line)?.let { property ->
                        values.getOrPut(property.name) { mutableListOf() } += property
                    }
                }
            }
        }
        return events
    }

    private fun parseProperty(line: String): IcsProperty? {
        val separator = line.indexOf(':')
        if (separator <= 0) return null
        val header = line.substring(0, separator).split(';')
        val name = header.first().uppercase()
        val parameters = header.drop(1).mapNotNull { part ->
            val equals = part.indexOf('=')
            if (equals <= 0) null else part.substring(0, equals).uppercase() to part.substring(equals + 1).trim('"')
        }.toMap()
        return IcsProperty(name, parameters, line.substring(separator + 1))
    }

    private fun expandEvent(event: IcsEvent): List<Occurrence> {
        if (event.properties["STATUS"]?.firstOrNull()?.value.equals("CANCELLED", true)) return emptyList()
        val startProperty = event.properties["DTSTART"]?.firstOrNull() ?: error("日历事件缺少开始时间")
        val start = parseDateTime(startProperty) ?: error("日历包含全天事件或无法确定的上课时间，请通过 AI 文件导入核对")
        val end = event.properties["DTEND"]?.firstOrNull()?.let(::parseDateTime)
            ?: event.properties["DURATION"]?.firstOrNull()?.value?.let { value ->
                runCatching { start.plus(Duration.parse(value)) }.getOrNull()
            }
            ?: error("日历没有提供结束时间，请通过 AI 文件导入核对")
        require(end.isAfter(start) && end.toLocalDate() == start.toLocalDate()) {
            "日历包含跨日或不完整的课程时间，请通过 AI 文件导入核对"
        }
        val duration = Duration.between(start, end)
        val exclusions = event.properties["EXDATE"].orEmpty().flatMap { property ->
            property.value.split(',').mapNotNull { value -> parseDateTime(property.copy(value = value)) }
        }.toSet()
        val additions = event.properties["RDATE"].orEmpty().flatMap { property ->
            property.value.split(',').mapNotNull { value -> parseDateTime(property.copy(value = value)) }
        }
        val recurrence = event.properties["RRULE"]?.firstOrNull()?.value?.split(';')
            ?.mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }
            ?.toMap()
        require(recurrence == null || (recurrence.keys.all {
            it in setOf("FREQ", "INTERVAL", "COUNT", "UNTIL", "BYDAY", "WKST")
        } && recurrence["FREQ"]?.uppercase() in setOf("DAILY", "WEEKLY") &&
            (recurrence["WKST"] == null || recurrence["WKST"] == "MO") &&
            recurrence["BYDAY"].orEmpty().none(Char::isDigit))) {
            "日历包含复杂重复规则，请通过 AI 文件导入核对"
        }
        val starts = when (recurrence?.get("FREQ")?.uppercase()) {
            "WEEKLY" -> expandWeekly(start, recurrence)
            "DAILY" -> expandDaily(start, recurrence)
            else -> listOf(start)
        }.plus(additions).distinct().filterNot { it in exclusions }.sorted()
        val name = unescapeText(event.properties["SUMMARY"]?.firstOrNull()?.value.orEmpty()).ifBlank { "未命名课程" }
        val location = unescapeText(event.properties["LOCATION"]?.firstOrNull()?.value.orEmpty())
        val description = unescapeText(event.properties["DESCRIPTION"]?.firstOrNull()?.value.orEmpty())
        val embeddedPeriods = event.properties["X-SLEEPDOWN-PERIODS"]?.firstOrNull()?.value
            ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
        val sourceCourseId = event.properties["X-SLEEPDOWN-COURSE-ID"]?.firstOrNull()?.value?.trim()?.takeIf { it.isNotBlank() }
        val customPeriodTimes = event.properties["X-SLEEPDOWN-PERIOD-TIMES"]?.firstOrNull()?.value
        return starts.take(1000).map { occurrenceStart ->
            Occurrence(name, location, description, occurrenceStart, occurrenceStart.plus(duration), embeddedPeriods, sourceCourseId, customPeriodTimes)
        }
    }

    private fun expandWeekly(start: LocalDateTime, rule: Map<String, String>): List<LocalDateTime> {
        val interval = rule["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = rule["COUNT"]?.toIntOrNull()?.coerceIn(1, 1000)
        val until = rule["UNTIL"]?.let { parseRuleUntil(it, start) }
        val weekdays = rule["BYDAY"]?.split(',')?.mapNotNull(::parseWeekday)?.distinct()?.sortedBy { it.value }
            .orEmpty().ifEmpty { listOf(start.dayOfWeek) }
        val firstWeek = start.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val output = mutableListOf<LocalDateTime>()
        var weekOffset = 0L
        while (output.size < (count ?: 1000) && weekOffset < 60L * interval) {
            val week = firstWeek.plusWeeks(weekOffset)
            weekdays.forEach { weekday ->
                val candidate = week.plusDays((weekday.value - 1).toLong()).atTime(start.toLocalTime())
                if (!candidate.isBefore(start) && (until == null || !candidate.isAfter(until)) && output.size < (count ?: 1000)) {
                    output += candidate
                }
            }
            if (until != null && week.atStartOfDay().isAfter(until)) break
            weekOffset += interval
        }
        return output
    }

    private fun expandDaily(start: LocalDateTime, rule: Map<String, String>): List<LocalDateTime> {
        val interval = rule["INTERVAL"]?.toLongOrNull()?.coerceAtLeast(1) ?: 1L
        val count = rule["COUNT"]?.toIntOrNull()?.coerceIn(1, 1000)
        val until = rule["UNTIL"]?.let { parseRuleUntil(it, start) }
        val weekdays = rule["BYDAY"]?.split(',')?.mapNotNull(::parseWeekday)?.toSet().orEmpty()
        val output = mutableListOf<LocalDateTime>()
        var candidate = start
        var checked = 0
        while (output.size < (count ?: 1000) && checked < 420) {
            if ((weekdays.isEmpty() || candidate.dayOfWeek in weekdays) && (until == null || !candidate.isAfter(until))) output += candidate
            if (until != null && candidate.isAfter(until)) break
            candidate = candidate.plusDays(interval)
            checked++
        }
        return output
    }

    private fun parseDateTime(property: IcsProperty): LocalDateTime? {
        val value = property.value.trim()
        if (property.parameters["VALUE"].equals("DATE", ignoreCase = true) || (!value.contains('T') && value.length == 8)) return null
        val zone = property.parameters["TZID"]
            ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: ZoneId.systemDefault()
        val utc = value.endsWith('Z', ignoreCase = true)
        val raw = if (utc) value.dropLast(1) else value
        val local = runCatching { LocalDateTime.parse(raw, compactDateTime) }
            .recoverCatching { LocalDateTime.parse(raw, compactDateTimeMinutes) }
            .getOrNull() ?: return null
        return if (utc) local.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDateTime() else local
    }

    private fun parseRuleUntil(value: String, reference: LocalDateTime): LocalDateTime? {
        if (!value.contains('T') && value.length == 8) {
            return runCatching { LocalDate.parse(value, compactDate).atTime(LocalTime.MAX) }.getOrNull()
        }
        return parseDateTime(IcsProperty("UNTIL", emptyMap(), value)) ?: reference
    }

    private fun parseWeekday(value: String): DayOfWeek? = when (value.trim().takeLast(2).uppercase()) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun contiguousPeriodRanges(
        indexes: List<Int>,
        periodsByIndex: Map<Int, PeriodEntity>
    ): List<IcsPeriodRange> {
        val sorted = indexes.distinct().sorted().mapNotNull { index -> periodsByIndex[index]?.let { index to it } }
        if (sorted.isEmpty()) return emptyList()
        val groups = mutableListOf<MutableList<Pair<Int, PeriodEntity>>>()
        sorted.forEach { value ->
            val current = groups.lastOrNull()
            if (current == null || value.first != current.last().first + 1) groups += mutableListOf(value) else current += value
        }
        return groups.mapNotNull { group ->
            val start = runCatching { LocalTime.parse(group.first().second.startTime) }.getOrNull()
            val end = runCatching { LocalTime.parse(group.last().second.endTime) }.getOrNull()
            if (start != null && end != null && end.isAfter(start)) IcsPeriodRange(group.map { it.first }, start, end) else null
        }
    }

    private fun extractTeacher(description: String): String? {
        return Regex("(?:教师|老师|授课教师)\\s*[:：]\\s*([^\\n;,，；]+)")
            .find(description)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun unescapeText(value: String): String = value
        .replace("\\n", "\n", ignoreCase = true)
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
        .trim()

    private fun escapeText(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace(",", "\\,")
        .replace(";", "\\;")
}
