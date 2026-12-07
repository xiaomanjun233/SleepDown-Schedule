package com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer

import com.xiaomanjun.sleepdownschedule.domain.schedule.validateResolvedPeriodTimes
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal suspend fun fetchXiqueerTimetable(
    session: XiqueerSession,
    term: XiqueerTerm,
    target: AppState,
    onWeek: (Int, Int) -> Unit = { _, _ -> }
): ImportDraft {
    val overview = XiqueerClient.timetable(session, term.code, "")
    val totalWeeks = overview.text("maxzc").toIntOrNull()?.takeIf { it in 1..60 }
        ?: error("喜鹊儿没有返回有效的学期周数")
    val termSchedule = XiqueerTimetable(overview, totalWeeks, target.config.id)
    for (week in 1..totalWeeks) {
        onWeek(week, totalWeeks)
        termSchedule.addWeek(week, XiqueerClient.timetable(session, term.code, week.toString()))
    }
    val schoolTimes = loadBellTimes(session, personal = false, target.config.id)
    val personalTimes = loadBellTimes(session, personal = true, target.config.id)
    val bells = (personalTimes.associateBy(PeriodEntity::periodIndex) +
        schoolTimes.associateBy(PeriodEntity::periodIndex)).values.sortedBy(PeriodEntity::periodIndex)
    val validBells = listOf(bells, schoolTimes, personalTimes).firstOrNull { periods ->
        periods.isNotEmpty() && validateResolvedPeriodTimes(periods.map {
            PeriodSchemeTimeEntity(0, it.periodIndex, it.startTime, it.endTime)
        }) == null
    }.orEmpty()
    return termSchedule.draft(target, validBells)
}

private suspend fun loadBellTimes(session: XiqueerSession, personal: Boolean, scheduleId: Int): List<PeriodEntity> =
    try {
        val response = XiqueerClient.bellTimes(session, personal)
        if (response.text("flag") == "1") parseXiqueerBellTimes(response.opt("sksj"), scheduleId)
        else emptyList()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        emptyList()
    } catch (_: JSONException) {
        emptyList()
    } catch (_: IllegalStateException) {
        // Both bell profiles are optional; the course response already verified the session.
        emptyList()
    }

internal class XiqueerTimetable(overview: JSONObject, private val totalWeeks: Int, private val scheduleId: Int) {
    private val seenWeeks = mutableSetOf<Int>()
    private val arrangements = linkedMapOf<CourseEntity, MutableSet<Int>>()
    private val currentWeek = overview.text("zc").toIntOrNull()?.takeIf { it > 0 }
    private val termStart = xiqueerTermStart(overview.text("qssj"), currentWeek)

    fun addWeek(week: Int, payload: JSONObject) {
        require(week in 1..totalWeeks && week !in seenWeeks)
        check(payload.text("zc").toIntOrNull() == week) { "喜鹊儿返回的第 ${week} 周课表不完整" }
        val courses = (1..7).flatMap { weekday ->
            val rows = payload.optJSONArray("week$weekday")
                ?: error("喜鹊儿返回的第 ${week} 周课表不完整")
            (0 until rows.length()).map { index ->
                val row = rows.optJSONObject(index) ?: error("喜鹊儿返回了无效的课程记录")
                row.toCourse(weekday, scheduleId)
            }
        }
        // Week-specific responses include make-up classes and cancellations that differ from skzs/dsz.
        courses.forEach { arrangements.getOrPut(it) { linkedSetOf() }.add(week) }
        seenWeeks.add(week)
    }

    fun draft(target: AppState, bells: List<PeriodEntity>): ImportDraft {
        check(seenWeeks.size == totalWeeks) { "喜鹊儿课表周次未获取完整" }
        check(arrangements.isNotEmpty()) { "所选学期没有可导入的课程" }
        val periods = bells.ifEmpty { target.periods }
        val knownSections = periods.mapTo(hashSetOf(), PeriodEntity::periodIndex)
        val courses = arrangements.map { (course, weeks) ->
            val missingBell = course.customStartTime == null && course.periods.any { it !in knownSections }
            course.copy(weeks = weeks.sorted(), timingReviewReason = course.timingReviewReason
                ?: if (missingBell) "喜鹊儿没有返回对应节次的时间，请核对" else null)
        }
        return ImportDraft(
            config = target.config.copy(
                totalWeeks = totalWeeks,
                currentWeek = currentWeek?.coerceIn(1, totalWeeks) ?: 1,
                termStartDate = termStart?.toString(),
                autoCurrentWeek = termStart != null,
                termState = ScheduleTermState.MANUAL
            ),
            periods = periods,
            courses = courses,
            notices = if (bells.isEmpty()) listOf("喜鹊儿未提供上课时间，预览使用当前课表的作息，请核对后保存。")
                else emptyList()
        )
    }
}

private fun JSONObject.toCourse(weekday: Int, scheduleId: Int): CourseEntity {
    val name = text("kcmc")
    check(name.isNotBlank()) { "喜鹊儿返回了缺少课程名称的记录" }
    val periods = parseXiqueerSections(text("jcxx")).ifEmpty { parseXiqueerSections(text("jcdm")) }
    val start = xiqueerTime(text("beginTime"))
    val end = xiqueerTime(text("endTime"))
    val exactRange = start != null && end != null && start < end
    return CourseEntity(
        name = name,
        teacher = text("rkjs").ifBlank { null },
        location = text("skdd").ifBlank { null },
        weekday = weekday,
        periods = periods,
        weeks = emptyList(),
        weekParity = WeekParity.ALL,
        note = text("bz").ifBlank { null },
        customStartTime = start?.format(BellTimeFormat).takeIf { exactRange },
        customEndTime = end?.format(BellTimeFormat).takeIf { exactRange },
        scheduleId = scheduleId,
        credit = text("xf").toFloatOrNull()?.takeIf { it.isFinite() && it >= 0 },
        timingReviewReason = if (periods.isEmpty() && !exactRange) "喜鹊儿未提供节次或上课时间，请补充" else null
    )
}

internal fun parseXiqueerSections(value: String): List<Int> = value
    .split(',', '，', ';', '；', '、')
    .flatMap { part ->
        val numbers = SectionNumber.findAll(part).mapNotNull { it.value.toIntOrNull() }.toList()
        if (numbers.size == 2 && SectionRange.containsMatchIn(part)) {
            (minOf(numbers[0], numbers[1]).coerceAtLeast(1)..maxOf(numbers[0], numbers[1]).coerceAtMost(99)).toList()
        } else numbers.filter { it in 1..99 }
    }.distinct().sorted()

internal fun xiqueerTermStart(date: String, week: Int?): LocalDate? {
    if (week == null || week <= 0) return null
    return try {
        LocalDate.parse(date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .minusWeeks(week.toLong() - 1)
    } catch (_: DateTimeParseException) {
        null
    }
}

internal fun parseXiqueerBellTimes(value: Any?, scheduleId: Int): List<PeriodEntity> {
    val rows = when (value) {
        is JSONArray -> value
        is String -> if (value.isBlank()) return emptyList() else JSONArray(value)
        else -> return emptyList()
    }
    return rows.objects().mapNotNull { row ->
        val section = SectionNumber.find(row.text("jieci"))?.value?.toIntOrNull()?.takeIf { it in 1..99 }
            ?: return@mapNotNull null
        val start = xiqueerTime(row.text("time")) ?: return@mapNotNull null
        val duration = row.text("shichang").toIntOrNull()?.takeIf { it in 1..1439 } ?: return@mapNotNull null
        val end = start.plusMinutes(duration.toLong())
        if (end <= start) return@mapNotNull null
        PeriodEntity(section, start.format(BellTimeFormat), end.format(BellTimeFormat), scheduleId)
    }.distinctBy(PeriodEntity::periodIndex).sortedBy(PeriodEntity::periodIndex)
}

private fun xiqueerTime(value: String): LocalTime? {
    val parts = BellTime.matchEntire(value)?.groupValues ?: return null
    val hour = parts[1].toInt()
    val minute = parts[2].toInt()
    return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
}

private val SectionNumber = Regex("[0-9]+")
private val SectionRange = Regex("[-~～—–－至]")
private val BellTime = Regex("(\\d{1,2})\\s*:\\s*(\\d{1,2})")
private val BellTimeFormat = DateTimeFormatter.ofPattern("HH:mm")
