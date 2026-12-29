package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableResult
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class CampusTimetableDiffSummary(
    val added: List<CampusTimetableCourse>,
    val removed: List<CourseEntity>,
    val changed: List<CampusTimetableCourse>,
)

internal data class CampusTimetableRefreshOutcome(
    val success: Boolean,
    val hasPendingReview: Boolean,
    val message: String,
    val result: CampusTimetableResult? = null,
    val diff: CampusTimetableDiffSummary? = null,
    val retryable: Boolean = false,
)

internal object CampusTimetableFrequency {
    const val NeverHours = 0
    const val DailyHours = 24
    const val WeeklyHours = 24 * 7

    fun selectedIndex(intervalHours: Int): Int = when {
        intervalHours <= 0 -> 0
        intervalHours >= WeeklyHours -> 2
        else -> 1
    }

    fun hoursForIndex(index: Int): Int = when (index) {
        1 -> DailyHours
        2 -> WeeklyHours
        else -> NeverHours
    }
}

internal fun computeCampusTimetableDiff(
    existing: List<CourseEntity>,
    remote: List<CampusTimetableCourse>,
    allowRemovals: Boolean = true,
): CampusTimetableDiffSummary {
    data class SegmentSig(val weeks: List<Int>, val room: String, val teacher: String, val note: String)

    fun slotKeyOf(
        name: String, day: Int, start: Int, end: Int, startTime: String?, endTime: String?,
    ): String =
        "${name.trim().lowercase()}|$day|$start-$end|${startTime.orEmpty()}-${endTime.orEmpty()}"

    val existingBySlot = existing
        .filter { it.itemType == CourseItemType.COURSE }
        .groupBy {
            slotKeyOf(
                it.name, it.weekday,
                it.periods.minOrNull() ?: 0, it.periods.maxOrNull() ?: 0,
                it.customStartTime, it.customEndTime,
            )
        }
    val remoteBySlot = remote.groupBy {
        slotKeyOf(it.name, it.weekday, it.startSection, it.endSection, it.startTime, it.endTime)
    }

    val added = mutableListOf<CampusTimetableCourse>()
    val removed = mutableListOf<CourseEntity>()
    val changed = mutableListOf<CampusTimetableCourse>()

    val allSlots = LinkedHashSet<String>().apply {
        addAll(existingBySlot.keys)
        addAll(remoteBySlot.keys)
    }
    for (slotKey in allSlots) {
        val remExisting = existingBySlot[slotKey].orEmpty().map { course ->
            val effectiveWeeks = course.weeks.filter { parityMatches(course.weekParity, it) }.distinct().sorted()
            course to SegmentSig(
                weeks = effectiveWeeks,
                room = course.location.orEmpty().trim(),
                teacher = course.teacher.orEmpty().trim(),
                note = course.note.orEmpty().trim(),
            )
        }.toMutableList()
        val remRemote = remoteBySlot[slotKey].orEmpty().map { course ->
            course to SegmentSig(
                weeks = course.weeks.filter { it >= 1 }.distinct().sorted(),
                room = course.room.trim(),
                teacher = course.teacher.trim(),
                note = course.note.trim(),
            )
        }.toMutableList()

        // Cancel exact segment matches 1-to-1 so multi-segment slots never mask add/remove.
        val remoteIter = remRemote.iterator()
        while (remoteIter.hasNext()) {
            val (_, sig) = remoteIter.next()
            val matchIdx = remExisting.indexOfFirst { it.second == sig }
            if (matchIdx >= 0) {
                remExisting.removeAt(matchIdx)
                remoteIter.remove()
            }
        }

        // Pair remaining segments by highest week overlap to distinguish changed vs added/removed.
        val unmatchedRemote = remRemote.toMutableList()
        while (unmatchedRemote.isNotEmpty() && remExisting.isNotEmpty()) {
            val (course, rSig) = unmatchedRemote.removeAt(0)
            val rWeeks = rSig.weeks.toSet()
            var bestIdx = 0
            var bestOverlap = -1
            for (i in remExisting.indices) {
                val overlap = remExisting[i].second.weeks.count { it in rWeeks }
                if (overlap > bestOverlap) {
                    bestOverlap = overlap
                    bestIdx = i
                }
            }
            remExisting.removeAt(bestIdx)
            changed.add(course)
        }
        unmatchedRemote.forEach { added.add(it.first) }
        if (allowRemovals) {
            remExisting.forEach { removed.add(it.first) }
        }
    }
    return CampusTimetableDiffSummary(added, removed, changed)
}

internal fun campusTimetableToImportDraft(appState: AppState, result: CampusTimetableResult): ImportDraft {
    val scheduleId = appState.config.id
    val periods = if (result.timeSlots.isNotEmpty()) {
        result.timeSlots.sortedBy { it.number }.map {
            PeriodEntity(it.number, it.start, it.end, scheduleId)
        }
    } else {
        appState.periods
    }
    val courses = result.courses.map { c ->
        val hasClock = !c.startTime.isNullOrBlank() && !c.endTime.isNullOrBlank()
        CourseEntity(
            id = 0L,
            name = c.name,
            teacher = c.teacher.ifBlank { null },
            location = c.room.ifBlank { null },
            weekday = c.weekday.coerceIn(1, 7),
            periods = (c.startSection..c.endSection).toList(),
            weeks = c.weeks.sorted(),
            weekParity = WeekParity.ALL,
            note = c.note.ifBlank { null },
            customStartTime = if (hasClock) c.startTime else null,
            customEndTime = if (hasClock) c.endTime else null,
            scheduleId = scheduleId,
        )
    }
    val nextConfig = appState.config.copy(
        totalWeeks = result.totalWeeks.coerceIn(1, 60),
        termStartDate = result.startDate?.takeIf { it.isNotBlank() } ?: appState.config.termStartDate,
    )
    return ImportDraft(config = nextConfig, periods = periods, courses = courses)
}

internal object CampusTimetableRefreshCoordinator {
    private val mutex = Mutex()

    suspend fun refreshActivePack(
        context: Context,
        manual: Boolean,
        targetScheduleIdOverride: Int? = null,
        dashboardPackId: String? = null,
    ): CampusTimetableRefreshOutcome = mutex.withLock {
        val app = context.applicationContext
        val pack = CampusPackRepository.shared.activePack(app)
            ?: return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_need_config))
        val spec = pack.timetableCapability()
            ?: return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_cap_unsupported))
        val bindingId = CampusCredentialStore.bindingId(app, pack.id)
        val creds = CampusCredentialStore.load(app, pack.id)
        if (!CampusCredentialStore.isConfigured(pack, creds)) {
            return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_need_config))
        }
        val meta = CampusCacheStore.loadMeta(app)
        if (dashboardPackId != null && (pack.id != dashboardPackId || AutoRefreshReviewStore.load(app) != null)) {
            return@withLock CampusTimetableRefreshOutcome(false, false, "")
        }
        if (!manual && dashboardPackId == null && meta.update.intervalHours <= 0) {
            return@withLock CampusTimetableRefreshOutcome(true, false, "")
        }
        try {
            val repository = app.scheduleData.repository
            val targetId = targetScheduleIdOverride ?: meta.update.targetScheduleId
            val targetState = if (targetId != null) {
                try {
                    repository.scheduleSnapshot(targetId)
                } catch (_: IllegalArgumentException) {
                    return@withLock CampusTimetableRefreshOutcome(
                        false,
                        false,
                        app.getString(R.string.auto_refresh_original_schedule_missing),
                    )
                }
            } else {
                repository.activeSnapshot()
            }
            val result = CampusPackRuntime().fetchTimetable(pack, creds, spec)
            if (CampusPackRepository.shared.selectedPackId(app) != pack.id ||
                CampusCredentialStore.bindingId(app, pack.id) != bindingId ||
                (dashboardPackId != null && AutoRefreshReviewStore.load(app) != null)
            ) return@withLock CampusTimetableRefreshOutcome(false, false, "")
            val summary = computeCampusTimetableDiff(
                targetState.courses,
                result.courses,
                allowRemovals = result.skippedCount == 0,
            )
            val now = System.currentTimeMillis()
            CampusCacheStore.updateMeta(app) { current ->
                check(current.selectedPackId == pack.id && CampusCredentialStore.bindingId(app, pack.id) == bindingId) {
                    app.getString(R.string.auto_refresh_review_binding_changed)
                }
                current.copy(
                    update = current.update.copy(
                        targetScheduleId = targetState.config.id,
                        lastUpdatedAt = now,
                        lastAdded = summary.added.size,
                        lastRemoved = summary.removed.size,
                        lastChanged = summary.changed.size,
                        lastTotal = result.courses.size,
                    )
                )
            }
            val baseMessage = if (result.courses.isNotEmpty()) {
                AutoRefreshScheduleCoordinator.stageCampusPackReview(
                    context = app,
                    packId = pack.id,
                    bindingId = bindingId,
                    schoolName = pack.name.resolve(),
                    scheduleId = targetState.config.id,
                    draft = campusTimetableToImportDraft(targetState, result),
                    manuallyOpened = manual,
                    skippedCourseCount = result.skippedCount,
                )
            } else {
                false to app.getString(R.string.campus_update_term, result.term, result.totalWeeks)
            }
            val (hasPending, rawMessage) = baseMessage
            val message = if (result.skippedCount > 0) {
                listOf(rawMessage, app.getString(R.string.campus_update_skipped_notice, result.skippedCount))
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            } else rawMessage
            CampusTimetableRefreshOutcome(
                success = true,
                hasPendingReview = hasPending,
                message = message,
                result = result,
                diff = summary,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (io: IOException) {
            CampusTimetableRefreshOutcome(
                success = false,
                hasPendingReview = false,
                message = app.getString(R.string.campus_error_prefix, io.message ?: app.getString(R.string.auto_refresh_network_failed)),
                retryable = true,
            )
        } catch (err: Exception) {
            CampusTimetableRefreshOutcome(
                success = false,
                hasPendingReview = false,
                message = app.getString(R.string.campus_error_prefix, err.message ?: err.javaClass.simpleName),
            )
        }
    }
}

class CampusRecordsRefreshWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if (CampusDashboardRefresh.refreshDaily(applicationContext)) Result.success() else Result.failure()
}

class CampusTimetableRefreshWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // Privacy consent is required before any automatic timetable refresh may run.
        if (!OnboardingConsentStore.hasPrivacyConsent(applicationContext)) return Result.success()
        val outcome = CampusTimetableRefreshCoordinator.refreshActivePack(applicationContext, manual = false)
        return when {
            outcome.success -> Result.success()
            outcome.retryable && runAttemptCount < 2 -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val WorkName = "campus_pack_timetable_auto_refresh"
        private const val RecordsWorkName = "campus_pack_records_daily_refresh"

        internal fun updateSchedule(context: Context) {
            enqueue(context, ExistingPeriodicWorkPolicy.UPDATE)
        }

        internal fun ensureSchedule(context: Context) {
            enqueue(context, ExistingPeriodicWorkPolicy.KEEP)
        }

        private fun enqueue(context: Context, policy: ExistingPeriodicWorkPolicy) {
            val app = context.applicationContext
            val manager = WorkManager.getInstance(app)
            val pack = CampusPackRepository.shared.activePack(app)
            val meta = CampusCacheStore.loadMeta(app)
            val configured = pack != null && CampusCredentialStore.isConfigured(app, pack)
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val hours = meta.update.intervalHours
            val normalizedHours = if (hours >= CampusTimetableFrequency.WeeklyHours) {
                CampusTimetableFrequency.WeeklyHours.toLong()
            } else {
                CampusTimetableFrequency.DailyHours.toLong()
            }
            // Records and timetable share one auto-refresh schedule (default daily).
            if (pack != null && configured && hours > 0 && CampusDashboardRefresh.hasRecords(pack)) {
                val request = PeriodicWorkRequestBuilder<CampusRecordsRefreshWorker>(normalizedHours, TimeUnit.HOURS)
                    .setConstraints(network)
                    .setInitialDelay(if (policy == ExistingPeriodicWorkPolicy.UPDATE) normalizedHours else 0L, TimeUnit.HOURS)
                    .build()
                manager.enqueueUniquePeriodicWork(RecordsWorkName, policy, request)
            } else {
                manager.cancelUniqueWork(RecordsWorkName)
            }
            val enabled = pack != null &&
                pack.timetableCapability() != null &&
                configured &&
                hours > 0
            if (!enabled) {
                manager.cancelUniqueWork(WorkName)
                return
            }
            val request = PeriodicWorkRequestBuilder<CampusTimetableRefreshWorker>(normalizedHours, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .setConstraints(network)
                .setInitialDelay(normalizedHours, TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork(WorkName, policy, request)
        }
    }
}
