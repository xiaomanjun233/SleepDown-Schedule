package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamKeys
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseAnchorPeriodsForTimeRange
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleRefreshOwner
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pure mapper converting Campus Life exams into Home schedule [CourseEntity] items with
 * [CourseItemType.EXAM] and account-scoped `campus_exam:<packId>:<bindingId>:<examId>` keys for idempotent sync.
 */
internal fun mapCampusExamsToCourses(
    packId: String,
    bindingId: String,
    entries: List<CampusExamEntry>,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
): List<CourseEntity> {
    if (entries.isEmpty()) return emptyList()
    val week1Start = scheduleWeekStartDate(config, 1)

    return entries.mapNotNull { entry ->
        require(entry.title.isNotBlank() && entry.id.isNotBlank()) { "考试记录不完整" }
        val date = LocalDate.parse(entry.date)
        val start = LocalTime.parse(entry.startTime)
        val end = LocalTime.parse(entry.endTime)
        require(start < end) { "考试时间无效" }
        val daysSinceStart = ChronoUnit.DAYS.between(week1Start, date)
        if (daysSinceStart < 0L) return@mapNotNull null
        val week = (daysSinceStart / 7L).toInt() + 1
        if (week !in 1..maxOf(config.totalWeeks, 40)) return@mapNotNull null

        val location = listOfNotNull(
            entry.location.trim().takeIf { it.isNotEmpty() },
            entry.seat.trim().takeIf { it.isNotEmpty() }?.let { if (it.contains("座")) it else "${it}座" },
        ).joinToString(" · ").ifBlank { null }

        CourseEntity(
            id = 0L,
            name = entry.title.trim(),
            teacher = null,
            location = location,
            weekday = date.dayOfWeek.value,
            // Anchors locate the card on the grid. They must never change the actual exam time.
            periods = courseAnchorPeriodsForTimeRange(start, end, periods),
            weeks = listOf(week),
            weekParity = WeekParity.ALL,
            note = entry.note.trim().ifBlank { null },
            customStartTime = start.toString(),
            customEndTime = end.toString(),
            scheduleId = config.id,
            itemType = CourseItemType.EXAM,
            externalKey = CampusExamKeys.scopedKey(packId, bindingId, entry.id),
        )
    }
}

private val examSyncMutex = Mutex()
private data class SyncedExams(
    val scheduleId: Int, val bindingId: String, val packId: String,
    val firstWeek: LocalDate, val totalWeeks: Int, val updatedAt: Long, val periods: List<PeriodEntity>,
)
private var lastSync: SyncedExams? = null

/** Only a complete, freshly fetched response can confirm an empty timetable. */
internal suspend fun saveFetchedCampusExams(
    context: Context, packId: String, bindingId: String, records: List<CampusRecord>, now: Long,
    expectedScheduleId: Int? = null,
): Pair<Int, Int> = examSyncMutex.withLock {
    val entries = CampusExamParser.toEntries(packId, records).sortedWith(compareBy({ it.date }, { it.startTime }))
    val count = syncCampusExamsToSchedule(context, packId, bindingId, entries, expectedScheduleId, now, fresh = true)
    CampusCacheStore.commitRecords(context, packId, bindingId, CampusCacheStore.CapabilityExams, now) {
        CampusCacheStore.saveExams(context, packId, entries, now)
    }
    entries.size to count
}

internal suspend fun autoSyncCampusExamsToSchedule(
    context: Context, packId: String, entries: List<CampusExamEntry>, appState: AppState? = null,
): Int = examSyncMutex.withLock {
    if (entries.isEmpty()) return@withLock 0
    val bindingId = CampusCredentialStore.bindingId(context, packId)
    val cache = CampusCacheStore.loadExams(context)
    if (cache.packId != packId || cache.exams != entries) return@withLock 0
    syncCampusExamsToSchedule(context, packId, bindingId, entries, appState?.config?.id, cache.updatedAt, fresh = false)
}

private suspend fun syncCampusExamsToSchedule(
    context: Context, packId: String, bindingId: String, entries: List<CampusExamEntry>,
    expectedScheduleId: Int?, updatedAt: Long, fresh: Boolean,
): Int {
    val app = context.applicationContext
    val repository = app.scheduleDataOrNull?.repository ?: return 0
    val snapshot = repository.activeSnapshot()
    val config = snapshot.config
    require(expectedScheduleId == null || expectedScheduleId == config.id) { "课表已切换，请重新刷新" }
    val mapped = mapCampusExamsToCourses(packId, bindingId, entries, config, snapshot.periods)
    // A history-only response has no authority to clear the selected semester.
    if (entries.isNotEmpty() && mapped.isEmpty()) return 0
    val signature = SyncedExams(config.id, bindingId, packId, scheduleWeekStartDate(config, 1),
        config.totalWeeks, updatedAt, snapshot.periods)
    if (!fresh && lastSync == signature) return 0
    val count = repository.syncCampusExams(config, packId, bindingId, mapped, replaceMissing = fresh) {
        CampusCredentialStore.bindingId(app, packId) == bindingId &&
            CampusCacheStore.loadMeta(app).selectedPackId == packId
    }
    lastSync = signature
    (app as? ScheduleRefreshOwner)?.scheduleRefresh?.request()
    return count
}
