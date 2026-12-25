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
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.CourseItemType
import com.xiaomanjun.sleepdownschedule.ImportDraft
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableResult
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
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
): CampusTimetableDiffSummary {
    fun sigOf(name: String, day: Int, start: Int, end: Int, weeks: List<Int>, room: String, teacher: String): String =
        listOf(name.trim().lowercase(), day, start, end, weeks.sorted().joinToString(","), room.trim(), teacher.trim())
            .joinToString("|")

    fun slotKeyOf(name: String, day: Int, start: Int, end: Int): String =
        "${name.trim().lowercase()}|$day|$start-$end"

    val existingClasses = existing.filter { it.itemType == CourseItemType.COURSE }
    val existingBySig = existingClasses.associateBy {
        sigOf(
            it.name, it.weekday,
            it.periods.minOrNull() ?: 0, it.periods.maxOrNull() ?: 0,
            it.weeks, it.location.orEmpty(), it.teacher.orEmpty(),
        )
    }
    val remoteBySig = remote.associateBy {
        sigOf(it.name, it.weekday, it.startSection, it.endSection, it.weeks, it.room, it.teacher)
    }
    val existingSlotKeys = existingClasses.map {
        slotKeyOf(it.name, it.weekday, it.periods.minOrNull() ?: 0, it.periods.maxOrNull() ?: 0)
    }.toSet()
    val remoteSlotKeys = remote.map {
        slotKeyOf(it.name, it.weekday, it.startSection, it.endSection)
    }.toSet()

    val added = mutableListOf<CampusTimetableCourse>()
    val changed = mutableListOf<CampusTimetableCourse>()
    for (course in remote) {
        val sig = sigOf(course.name, course.weekday, course.startSection, course.endSection, course.weeks, course.room, course.teacher)
        if (sig in existingBySig) continue
        val slotKey = slotKeyOf(course.name, course.weekday, course.startSection, course.endSection)
        if (slotKey in existingSlotKeys) changed.add(course) else added.add(course)
    }
    val removed = existingClasses.filter { course ->
        val sig = sigOf(
            course.name, course.weekday,
            course.periods.minOrNull() ?: 0, course.periods.maxOrNull() ?: 0,
            course.weeks, course.location.orEmpty(), course.teacher.orEmpty(),
        )
        val slotKey = slotKeyOf(course.name, course.weekday, course.periods.minOrNull() ?: 0, course.periods.maxOrNull() ?: 0)
        sig !in remoteBySig && slotKey !in remoteSlotKeys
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
    ): CampusTimetableRefreshOutcome = mutex.withLock {
        val app = context.applicationContext
        val pack = CampusPackRepository.shared.activePack(app)
            ?: return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_need_config))
        val spec = pack.timetableCapability()
            ?: return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_cap_unsupported))
        val creds = CampusCredentialStore.load(app, pack.id)
        if (!CampusCredentialStore.isConfigured(pack, creds)) {
            return@withLock CampusTimetableRefreshOutcome(false, false, app.getString(R.string.campus_need_config))
        }
        val meta = CampusCacheStore.loadMeta(app)
        if (!manual && meta.update.intervalHours <= 0) {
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
            val summary = computeCampusTimetableDiff(targetState.courses, result.courses)
            val now = System.currentTimeMillis()
            CampusCacheStore.updateMeta(app) { current ->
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
            val (hasPending, message) = if (result.courses.isNotEmpty()) {
                AutoRefreshScheduleCoordinator.stageCampusPackReview(
                    context = app,
                    packId = pack.id,
                    schoolName = pack.name.resolve(),
                    scheduleId = targetState.config.id,
                    draft = campusTimetableToImportDraft(targetState, result),
                    manuallyOpened = manual,
                )
            } else {
                false to app.getString(R.string.campus_update_term, result.term, result.totalWeeks)
            }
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
            val hours = meta.update.intervalHours
            val enabled = pack != null &&
                pack.timetableCapability() != null &&
                CampusCredentialStore.isConfigured(app, pack) &&
                hours > 0
            if (!enabled) {
                manager.cancelUniqueWork(WorkName)
                return
            }
            val normalizedHours = if (hours >= CampusTimetableFrequency.WeeklyHours) {
                CampusTimetableFrequency.WeeklyHours.toLong()
            } else {
                CampusTimetableFrequency.DailyHours.toLong()
            }
            val request = PeriodicWorkRequestBuilder<CampusTimetableRefreshWorker>(normalizedHours, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInitialDelay(normalizedHours, TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork(WorkName, policy, request)
        }
    }
}
