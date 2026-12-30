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
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshDifference
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.domain.schedule.refreshDifferences
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusPackMeta
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableResult
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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

private fun campusCourseToRefreshCourse(course: CampusTimetableCourse): RefreshCourse {
    val hasClock = !course.startTime.isNullOrBlank() && !course.endTime.isNullOrBlank()
    return RefreshCourse(
        id = 0L,
        name = course.name,
        teacher = course.teacher.ifBlank { null },
        location = course.room.ifBlank { null },
        weekday = course.weekday.coerceIn(1, 7),
        periods = (course.startSection..course.endSection).toList(),
        weeks = course.weeks.filter { it >= 1 }.distinct().sorted(),
        parity = WeekParity.ALL.name,
        note = course.note.ifBlank { null },
        start = if (hasClock) course.startTime else null,
        end = if (hasClock) course.endTime else null,
        periodTimes = null,
        originalTimes = null,
        color = null,
    )
}

private fun refreshCourseToCampusCourse(course: RefreshCourse): CampusTimetableCourse = CampusTimetableCourse(
    name = course.name,
    code = "",
    group = "",
    teacher = course.teacher.orEmpty(),
    room = course.location.orEmpty(),
    weekday = course.weekday,
    startSection = course.periods.minOrNull() ?: 1,
    endSection = course.periods.maxOrNull() ?: 1,
    weeks = course.effectiveWeeks(),
    note = course.note.orEmpty(),
    startTime = course.start,
    endTime = course.end,
)

/** Derive the summary directly from the review diff list so summary counts and review cards always match. */
internal fun campusDiffSummaryFromDifferences(
    existing: List<CourseEntity>,
    differences: List<RefreshDifference>,
): CampusTimetableDiffSummary {
    val existingById = existing.associateBy { it.id }
    val added = mutableListOf<CampusTimetableCourse>()
    val removed = mutableListOf<CourseEntity>()
    val changed = mutableListOf<CampusTimetableCourse>()
    for (diff in differences) {
        val before = diff.before
        val after = diff.after
        when {
            before == null && after != null -> added += refreshCourseToCampusCourse(after)
            before != null && after == null -> {
                removed += existingById[before.id] ?: before.entity(scheduleId = 0)
            }
            before != null && after != null -> changed += refreshCourseToCampusCourse(after)
        }
    }
    return CampusTimetableDiffSummary(added, removed, changed)
}

internal fun computeCampusTimetableDiff(
    existing: List<CourseEntity>,
    remote: List<CampusTimetableCourse>,
    allowRemovals: Boolean = true,
): CampusTimetableDiffSummary {
    val classCourses = existing.filter { it.itemType == CourseItemType.COURSE }
    val before = classCourses.map(RefreshCourse::from)
    val after = remote.map(::campusCourseToRefreshCourse)
    val differences = refreshDifferences(before, after, allowRemovals = allowRemovals)
    return campusDiffSummaryFromDifferences(classCourses, differences)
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

    /** Select target schedule off the main thread, bumping targetRevision so stale fetches cannot overwrite it. */
    suspend fun selectTargetSchedule(
        context: Context,
        packId: String,
        expectedBindingId: String,
        targetScheduleId: Int,
    ): CampusPackMeta = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val updated = CampusCacheStore.updateMeta(app) { current ->
            check(current.selectedPackId == packId && CampusCredentialStore.bindingId(app, packId) == expectedBindingId) {
                app.getString(R.string.auto_refresh_review_binding_changed)
            }
            current.copy(
                update = current.update.copy(
                    targetScheduleId = targetScheduleId,
                    targetRevision = current.update.targetRevision + 1L,
                )
            )
        }
        val existingPending = AutoRefreshReviewStore.loadForCampusPack(app, packId)
        if (existingPending != null && existingPending.scheduleId != targetScheduleId) {
            AutoRefreshReviewStore.clearCampusPack(app, packId, expectedId = existingPending.id)
        }
        runCatching { CampusTimetableRefreshWorker.updateSchedule(app) }
        updated
    }

    suspend fun refreshActivePack(
        context: Context,
        manual: Boolean,
        targetScheduleIdOverride: Int? = null,
        dashboardPackId: String? = null,
        allowed: () -> Boolean = { true },
    ): CampusTimetableRefreshOutcome = mutex.withLock {
        val app = context.applicationContext
        if (!manual && !allowed()) {
            return@withLock CampusTimetableRefreshOutcome(true, false, "")
        }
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
        val capturedTargetRevision = meta.update.targetRevision
        if (dashboardPackId != null && (pack.id != dashboardPackId || AutoRefreshReviewStore.loadForCampusPack(app, pack.id) != null)) {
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
            if (!manual && !allowed()) {
                return@withLock CampusTimetableRefreshOutcome(true, false, "")
            }
            val result = CampusPackRuntime(storage = app).fetchTimetable(pack, creds, spec)
            if (!manual && !allowed()) {
                return@withLock CampusTimetableRefreshOutcome(true, false, "")
            }
            val latestMeta = CampusCacheStore.loadMeta(app)
            val targetSwitched = latestMeta.update.targetRevision != capturedTargetRevision ||
                (latestMeta.update.targetScheduleId != null && latestMeta.update.targetScheduleId != targetState.config.id)
            if (CampusPackRepository.shared.selectedPackId(app) != pack.id ||
                CampusCredentialStore.bindingId(app, pack.id) != bindingId ||
                targetSwitched ||
                (dashboardPackId != null && AutoRefreshReviewStore.loadForCampusPack(app, pack.id) != null)
            ) return@withLock CampusTimetableRefreshOutcome(false, false, "")

            // Stage or compute unified differences BEFORE updating lastUpdatedAt so failures never advance success time.
            val (hasPending, rawMessage, summary) = if (result.courses.isNotEmpty()) {
                val staged = AutoRefreshScheduleCoordinator.stageCampusPackReview(
                    context = app,
                    packId = pack.id,
                    bindingId = bindingId,
                    schoolName = pack.name.resolve(),
                    scheduleId = targetState.config.id,
                    draft = campusTimetableToImportDraft(targetState, result),
                    manuallyOpened = manual,
                    skippedCourseCount = result.skippedCount,
                )
                Triple(
                    staged.hasPending,
                    staged.message,
                    campusDiffSummaryFromDifferences(targetState.courses, staged.differences),
                )
            } else {
                Triple(
                    false,
                    app.getString(R.string.campus_update_term, result.term, result.totalWeeks),
                    CampusTimetableDiffSummary(emptyList(), emptyList(), emptyList()),
                )
            }

            if (!manual && !allowed()) {
                return@withLock CampusTimetableRefreshOutcome(true, false, "")
            }
            val now = System.currentTimeMillis()
            CampusCacheStore.updateMeta(app) { current ->
                check(
                    current.selectedPackId == pack.id &&
                        CampusCredentialStore.bindingId(app, pack.id) == bindingId &&
                        current.update.targetRevision == capturedTargetRevision &&
                        (current.update.targetScheduleId == null || current.update.targetScheduleId == targetState.config.id)
                ) {
                    app.getString(R.string.auto_refresh_review_binding_changed)
                }
                current.copy(
                    update = current.update.copy(
                        targetScheduleId = current.update.targetScheduleId ?: targetState.config.id,
                        lastUpdatedAt = now,
                        lastAdded = summary.added.size,
                        lastRemoved = summary.removed.size,
                        lastChanged = summary.changed.size,
                        lastTotal = result.courses.size,
                    )
                )
            }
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
                retryable = io !is CampusSessionExpiredException,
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
    override suspend fun doWork(): Result {
        val allowed = OnboardingConsentStore.currentConsent(applicationContext)
        if (!allowed()) return Result.success()
        return if (CampusDashboardRefresh.refreshDaily(applicationContext, allowed = allowed)) {
            Result.success()
        } else Result.failure()
    }
}

class CampusTimetableRefreshWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // Capture consent session before waiting on the coordinator mutex so withdrawal mid-queue aborts networking.
        val allowed = OnboardingConsentStore.currentConsent(applicationContext)
        if (!allowed()) return Result.success()
        val outcome = CampusTimetableRefreshCoordinator.refreshActivePack(
            context = applicationContext,
            manual = false,
            allowed = allowed,
        )
        return when {
            outcome.success -> Result.success()
            outcome.retryable && runAttemptCount < 2 -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val WorkName = CampusCacheStore.CampusTimetableAutoRefreshWorkName
        private const val RecordsWorkName = "campus_pack_records_daily_refresh"

        internal fun cancelAll(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.cancelUniqueWork(WorkName)
            manager.cancelUniqueWork(RecordsWorkName)
        }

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
