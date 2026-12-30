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
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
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
    val hasTermStart = config.autoCurrentWeek && parseScheduleDate(config.termStartDate) != null
    val week1Start = scheduleWeekStartDate(config, 1)

    return entries.mapNotNull { entry ->
        require(entry.title.isNotBlank() && entry.id.isNotBlank()) { "考试记录不完整" }
        // Unscheduled / TBA exams stay visible in the exams cache without writing guessed slots into Room.
        if (entry.date.isBlank() || entry.startTime.isBlank() || entry.endTime.isBlank()) return@mapNotNull null
        val date = LocalDate.parse(entry.date)
        val start = LocalTime.parse(entry.startTime)
        val end = LocalTime.parse(entry.endTime)
        require(start < end) { "考试时间无效" }
        val daysSinceStart = ChronoUnit.DAYS.between(week1Start, date)
        val maxWeek = maxOf(config.totalWeeks, 40)
        val week = if (hasTermStart) {
            if (daysSinceStart < 0L) return@mapNotNull null
            ((daysSinceStart / 7L).toInt() + 1).takeIf { it in 1..maxWeek } ?: return@mapNotNull null
        } else {
            (Math.floorDiv(daysSinceStart, 7L).toInt() + 1).coerceIn(1, maxWeek)
        }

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
            externalKey = CampusExamKeys.scopedKey(packId, bindingId, entry.id, date),
        )
    }
}

private val examSyncMutex = Mutex()
private val examFetchSequence = AtomicLong(0L)
private val latestExamSyncTokenByScope = ConcurrentHashMap<String, Long>()
private data class SyncedExams(
    val scheduleId: Int, val bindingId: String, val packId: String,
    val firstWeek: LocalDate, val totalWeeks: Int, val updatedAt: Long, val periods: List<PeriodEntity>,
)
private var lastSync: SyncedExams? = null

private fun examSyncScopeKey(packId: String, bindingId: String, scheduleId: Int): String =
    "$packId|$bindingId|$scheduleId"

/**
 * Reserve a strictly monotonic request token before fetching exams over the network so an older
 * concurrent response that arrives late can never overwrite a newer manual or background refresh.
 */
internal fun beginCampusExamFetch(): Long = examFetchSequence.incrementAndGet()

internal fun resetCampusExamSyncStateForTest() {
    latestExamSyncTokenByScope.clear()
    lastSync = null
}

/** Only a complete, freshly fetched response can confirm an empty timetable. */
internal suspend fun saveFetchedCampusExams(
    context: Context,
    packId: String,
    bindingId: String,
    records: List<CampusRecord>,
    now: Long,
    expectedScheduleId: Int? = null,
    requestToken: Long = beginCampusExamFetch(),
): Pair<Int, Int> = examSyncMutex.withLock {
    val entries = CampusExamParser.toEntries(packId, records).sortedWith(compareBy({ it.date }, { it.startTime }))
    val app = context.applicationContext
    val repository = app.scheduleDataOrNull?.repository
    val targetScheduleId = expectedScheduleId ?: repository?.activeScheduleId()
    val scopeKey = targetScheduleId?.let { examSyncScopeKey(packId, bindingId, it) }
    val latestToken = scopeKey?.let(latestExamSyncTokenByScope::get)
    if (latestToken != null && requestToken < latestToken) {
        return@withLock entries.size to 0
    }
    val effectiveVersion = maxOf(now.coerceAtLeast(1L), requestToken)
    val count = syncCampusExamsToSchedule(
        context = context,
        packId = packId,
        bindingId = bindingId,
        entries = entries,
        expectedScheduleId = expectedScheduleId,
        updatedAt = now,
        syncVersion = effectiveVersion,
        fresh = true,
    )
    if (scopeKey != null) {
        latestExamSyncTokenByScope.compute(scopeKey) { _, previous ->
            if (previous == null || requestToken > previous) requestToken else previous
        }
    }
    CampusCacheStore.commitRecords(context, packId, bindingId, CampusCacheStore.CapabilityExams, now) {
        CampusCacheStore.saveExams(context, packId, entries, now)
    }
    entries.size to count
}

/**
 * Legacy helper retained for compatibility; cached exams are display-only once Room has a
 * committed sync receipt for this `(packId, bindingId, scheduleId)` so stale caches never reinsert
 * cancelled exams after a crash between Room commit and cache file write.
 */
internal suspend fun autoSyncCampusExamsToSchedule(
    context: Context, packId: String, entries: List<CampusExamEntry>, appState: AppState? = null,
): Int = examSyncMutex.withLock {
    if (entries.isEmpty()) return@withLock 0
    val bindingId = CampusCredentialStore.bindingId(context, packId)
    val cache = CampusCacheStore.loadExams(context)
    if (cache.packId != packId || cache.exams != entries) return@withLock 0
    syncCampusExamsToSchedule(
        context = context,
        packId = packId,
        bindingId = bindingId,
        entries = entries,
        expectedScheduleId = appState?.config?.id,
        updatedAt = cache.updatedAt,
        syncVersion = 0L,
        fresh = false,
    )
}

private suspend fun syncCampusExamsToSchedule(
    context: Context,
    packId: String,
    bindingId: String,
    entries: List<CampusExamEntry>,
    expectedScheduleId: Int?,
    updatedAt: Long,
    syncVersion: Long,
    fresh: Boolean,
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
    val count = repository.syncCampusExams(
        config = config,
        packId = packId,
        bindingId = bindingId,
        exams = mapped,
        replaceMissing = fresh,
        syncVersion = syncVersion,
    ) {
        CampusCredentialStore.bindingId(app, packId) == bindingId &&
            CampusCacheStore.loadMeta(app).selectedPackId == packId
    }
    if (fresh || count > 0) {
        lastSync = signature
        (app as? ScheduleRefreshOwner)?.scheduleRefresh?.request()
    }
    return count
}
