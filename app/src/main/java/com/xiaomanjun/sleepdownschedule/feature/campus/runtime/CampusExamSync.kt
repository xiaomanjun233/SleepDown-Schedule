package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.content.Context
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.CourseItemType
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.TodayCoursesWidgetProvider
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.scheduleWeekStartDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure mapper converting Campus Life exams into Home schedule [CourseEntity] items with
 * [CourseItemType.EXAM] and stable `campus_exam:<packId>:<examId>` keys for idempotent sync.
 */
internal fun mapCampusExamsToCourses(
    packId: String,
    entries: List<CampusExamEntry>,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
): List<CourseEntity> {
    if (entries.isEmpty()) return emptyList()
    val week1Start = scheduleWeekStartDate(config, 1)
    val sortedPeriods = periods.sortedBy { it.periodIndex }
    val parsedPeriods = sortedPeriods.mapNotNull { period ->
        val start = runCatching { LocalTime.parse(period.startTime) }.getOrNull() ?: return@mapNotNull null
        val end = runCatching { LocalTime.parse(period.endTime) }.getOrNull() ?: return@mapNotNull null
        Triple(period.periodIndex, start, end)
    }
    val earliestBell = parsedPeriods.minByOrNull { it.second }?.second

    return entries.mapNotNull { entry ->
        val date = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
        val daysSinceStart = ChronoUnit.DAYS.between(week1Start, date)
        if (daysSinceStart < 0L) return@mapNotNull null
        val week = (daysSinceStart / 7L).toInt() + 1
        if (week !in 1..maxOf(config.totalWeeks.coerceAtLeast(1), 40)) return@mapNotNull null

        val rawStart = runCatching { LocalTime.parse(entry.startTime) }.getOrNull()
        val rawEnd = runCatching { LocalTime.parse(entry.endTime) }.getOrNull()
        val validClock = rawStart != null && rawEnd != null && rawEnd.isAfter(rawStart)
        val clampedStart = if (validClock && earliestBell != null && rawStart!!.isBefore(earliestBell)) earliestBell else rawStart
        val useCustomClock = validClock && clampedStart != null && rawEnd!!.isAfter(clampedStart)

        val matchedPeriods = if (validClock && parsedPeriods.isNotEmpty()) {
            val overlapping = parsedPeriods.filter { (_, pStart, pEnd) ->
                pStart.isBefore(rawEnd) && pEnd.isAfter(rawStart)
            }.map { it.first }
            overlapping.ifEmpty {
                val startMin = rawStart!!.hour * 60 + rawStart.minute
                val nearest = parsedPeriods.minByOrNull { (_, pStart, _) ->
                    kotlin.math.abs((pStart.hour * 60 + pStart.minute) - startMin)
                }?.first
                listOfNotNull(nearest)
            }
        } else {
            listOf(sortedPeriods.firstOrNull()?.periodIndex ?: 1)
        }.ifEmpty { listOf(1) }

        val location = listOfNotNull(
            entry.location.trim().takeIf { it.isNotEmpty() },
            entry.seat.trim().takeIf { it.isNotEmpty() }?.let { if (it.contains("座")) it else "${it}座" },
        ).joinToString(" · ").ifBlank { null }

        CourseEntity(
            id = 0L,
            name = entry.title.trim().ifBlank { return@mapNotNull null },
            teacher = null,
            location = location,
            weekday = date.dayOfWeek.value,
            periods = matchedPeriods,
            weeks = listOf(week),
            weekParity = WeekParity.ALL,
            note = entry.note.trim().ifBlank { null },
            customStartTime = if (useCustomClock) clampedStart.toString().take(5) else null,
            customEndTime = if (useCustomClock) rawEnd.toString().take(5) else null,
            scheduleId = config.id,
            itemType = CourseItemType.EXAM,
            externalKey = "campus_exam:$packId:${entry.id}",
        )
    }
}

private val lastAutoSyncedExamSignature = AtomicReference<String?>(null)

private fun examSyncSignature(scheduleId: Int, packId: String, entries: List<CampusExamEntry>): String =
    "$scheduleId|$packId|${entries.size}|${entries.hashCode()}"

/**
 * Syncs cached/fetched Campus Life exams into the active schedule so they appear directly on the
 * Home week & day schedules with custom exam icons.
 */
internal suspend fun syncCampusExamsToSchedule(
    context: Context,
    packId: String,
    entries: List<CampusExamEntry>,
    appState: AppState? = null,
): Int {
    val app = context.applicationContext
    val repository = app.scheduleDataOrNull?.repository ?: return 0
    val snapshot = appState ?: repository.activeSnapshot()
    val mapped = mapCampusExamsToCourses(packId, entries, snapshot.config, snapshot.periods)
    val count = repository.syncCampusExams(snapshot.config.id, mapped)
    lastAutoSyncedExamSignature.set(examSyncSignature(snapshot.config.id, packId, entries))
    runCatching { NotificationScheduler.refreshToday(app, repository.activeSnapshot()) }
    runCatching { TodayCoursesWidgetProvider.refreshAll(app) }
    return count
}

/**
 * Idempotently auto-syncs Campus Life exams into the active schedule whenever exams or the active
 * schedule change, without requiring any manual button press.
 */
internal suspend fun autoSyncCampusExamsToSchedule(
    context: Context,
    packId: String,
    entries: List<CampusExamEntry>,
    appState: AppState? = null,
): Int {
    if (entries.isEmpty()) return 0
    val app = context.applicationContext
    val repository = app.scheduleDataOrNull?.repository ?: return 0
    val snapshot = appState ?: repository.activeSnapshot()
    val signature = examSyncSignature(snapshot.config.id, packId, entries)
    if (lastAutoSyncedExamSignature.get() == signature) return 0
    return syncCampusExamsToSchedule(context, packId, entries, snapshot)
}
