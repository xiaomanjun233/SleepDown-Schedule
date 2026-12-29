package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.BackoffPolicy
import androidx.work.workDataOf
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshDifference
import com.xiaomanjun.sleepdownschedule.domain.schedule.preserveTimingForAutoRefresh
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRefreshStaleException
import com.xiaomanjun.sleepdownschedule.domain.schedule.mergeReviewedRefresh
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

internal data class CampusPackReviewStageResult(
    val hasPending: Boolean,
    val message: String,
    val differences: List<RefreshDifference>,
)

internal data class AutoRefreshOutcome(
    val success: Boolean,
    val message: String,
    val profile: AutoRefreshScheduleProfile? = null,
    val retryable: Boolean = false
)

/** Only transient transport failures get bounded retries; expired login needs user action. */
internal fun autoRefreshWorkResult(outcome: AutoRefreshOutcome, attempt: Int): androidx.work.ListenableWorker.Result = when {
    outcome.success -> androidx.work.ListenableWorker.Result.success()
    outcome.retryable && attempt < 2 -> androidx.work.ListenableWorker.Result.retry()
    else -> androidx.work.ListenableWorker.Result.failure()
}

internal object AutoRefreshScheduleCoordinator {
    private val refreshMutex = Mutex()

    suspend fun selectTargetSchedule(context: Context, saved: AutoRefreshScheduleProfile, targetId: Int): String? =
        refreshMutex.withLock {
            val current = requireNotNull(AutoRefreshScheduleStore.load(context)) { context.getString(R.string.auto_refresh_connect_first) }
            require(current.bindingId == saved.bindingId &&
                current.matches(saved.schoolId, saved.adapterId, saved.scheduleId)) { context.getString(R.string.auto_refresh_binding_changed) }
            val app = context.applicationContext
            require(targetId in app.scheduleData.repository.referencedScheduleIds()) { context.getString(R.string.auto_refresh_schedule_missing) }

            val updated = checkNotNull(AutoRefreshScheduleStore.update(app) { it.withTargetSchedule(targetId) })
            AutoRefreshReviewStore.clearEdu(app, current.bindingId)
            runCatching { AutoRefreshScheduleWorker.updateSchedule(app, updated) }
                .exceptionOrNull()?.let { context.getString(R.string.auto_refresh_target_saved_no_worker) }
        }

    suspend fun logout(context: Context, expectedBinding: String?) {
        fun matches(profile: AutoRefreshScheduleProfile?) = profile != null && profile.bindingId == expectedBinding
        check(matches(AutoRefreshScheduleStore.load(context))) {
            context.getString(R.string.auto_refresh_review_binding_changed)
        }
        // Stop a scheduled lookup before waiting for its browser to close.
        AutoRefreshScheduleWorker.updateSchedule(context, null)
        refreshMutex.withLock {
            val profile = AutoRefreshScheduleStore.load(context)
            try {
                check(matches(profile)) { context.getString(R.string.auto_refresh_review_binding_changed) }
                AutoRefreshScheduleStore.clear(context)
            } catch (failure: IllegalStateException) {
                AutoRefreshScheduleWorker.updateSchedule(context, profile)
                throw failure
            }
            AutoRefreshReviewStore.clearEdu(context, profile?.bindingId)
            retireProfile(profile?.browserProfileName)
        }
    }

    /** The foreground browser and this verification run share the same Chromium profile. */
    suspend fun connect(
        context: Context,
        adapter: EduAdapter,
        scheduleId: Int,
        bindingId: String,
        isolatedBrowser: Boolean,
        authenticatedUrl: String,
        desktopMode: Boolean,
        onInteraction: (AutoRefreshLoginInteraction?) -> Unit
    ): AutoRefreshOutcome = refreshMutex.withLock {
        val previous = AutoRefreshScheduleStore.load(context)
        val sameSchedule = previous?.takeIf { it.matches(adapter.school.id, adapter.adapterId, scheduleId) }
        val provisional = AutoRefreshScheduleProfile(
            schoolId = adapter.school.id,
            schoolName = adapter.school.name,
            adapterId = adapter.adapterId,
            adapterName = adapter.adapterName,
            scheduleId = scheduleId,
            bindingId = bindingId,
            isolatedBrowser = isolatedBrowser,
            adapterSource = adapter.source.name,
            authenticatedUrl = authenticatedUrl,
            desktopMode = desktopMode,
            automatic = sameSchedule?.automatic ?: false,
            frequencyMinutes = sameSchedule?.frequencyMinutes ?: AutoRefreshFrequency.DailyMinutes,
            avatarPath = sameSchedule?.avatarPath,
            lastRefreshAt = sameSchedule?.lastRefreshAt ?: 0
        )
        val app = context.applicationContext
        try {
            require(AutoRefreshLoginRoutes.isSessionPage(authenticatedUrl)) { context.getString(R.string.auto_refresh_need_logged_in_page) }
            val target = snapshot(app, scheduleId)
            val source = if (isolatedBrowser) ShiguangApiAdapterCatalog.backgroundScriptOrNull(app, adapter) else null
            val probe = source?.let { AutoRefreshShiguangRunner.fetch(app, provisional, target, it, onInteraction) }
            val verified = if (probe != null) {
                provisional.copy(connection = RefreshConnection.Ready,
                    lastRefreshAt = System.currentTimeMillis(),
                    scriptFingerprint = ShiguangApiAdapterCatalog.fingerprint(source),
                    interactionAnswers = probe.answers,
                    lastResult = context.getString(R.string.auto_refresh_verified))
            } else {
                provisional.copy(connection = RefreshConnection.BrowserOnly,
                    lastResult = if (isolatedBrowser) context.getString(R.string.auto_refresh_browser_only_msg)
                        else context.getString(R.string.auto_refresh_no_isolation_msg))
            }
            AutoRefreshScheduleStore.save(app, verified)
            // The binding probe already fetched the timetable. Reuse it for the first
            // comparison without a second login or disturbing any campus pack review.
            AutoRefreshReviewStore.clearEdu(app)
            val connected = if (probe == null) verified else {
                val result = try {
                    stageReview(app, verified, target, probe.draft, manual = false)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    context.getString(R.string.auto_refresh_check_failed)
                }
                verified.copy(lastResult = result).also { AutoRefreshScheduleStore.save(app, it) }
            }
            retireProfile(previous?.browserProfileName?.takeIf { it != connected.browserProfileName })
            val message = runCatching { AutoRefreshScheduleWorker.updateSchedule(app, connected) }
                .fold(
                    onSuccess = { connected.lastResult },
                    onFailure = { context.getString(R.string.auto_refresh_saved_no_worker) }
                )
            AutoRefreshOutcome(true, message, connected)
        } catch (timeout: TimeoutCancellationException) {
            AutoRefreshOutcome(false, context.getString(R.string.auto_refresh_verify_timeout), previous)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AutoRefreshOutcome(false, failure.message ?: context.getString(R.string.auto_refresh_verify_failed), previous)
        }
    }

    suspend fun refreshSaved(
        context: Context,
        manual: Boolean = false,
        scheduledBinding: String? = null,
        allowed: () -> Boolean = OnboardingConsentStore.currentConsent(context),
    ): AutoRefreshOutcome =
        refreshMutex.withLock {
            if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
            val profile = AutoRefreshScheduleStore.load(context)
            if (!manual && (scheduledBinding == null || profile?.bindingId != scheduledBinding ||
                    profile?.automaticRefreshEnabled != true)) return@withLock AutoRefreshOutcome(true, "")
            if (profile == null) return@withLock AutoRefreshOutcome(false, context.getString(R.string.auto_refresh_connect_first))
            if (!profile.canCheckInBackground) {
                return@withLock AutoRefreshOutcome(false, profile.connection.localizedLabel(context.resources), profile)
            }
            val app = context.applicationContext
            try {
                val target = snapshot(app, profile.scheduleId)
                if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
                try {
                    ShiguangWarehouseUpdater.refreshIfStale(context)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // An unavailable repository does not prevent a previously cached adapter from running.
                }
                if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
                val adapters = ShiguangApiAdapterCatalog.loadLoginAdapters(context)
                val adapter = ShiguangApiAdapterCatalog.find(adapters, profile.schoolId, profile.adapterId, profile.adapterSource)
                if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
                val source = adapter?.let { ShiguangApiAdapterCatalog.backgroundScriptOrNull(app, it) }
                if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
                if (source == null || ShiguangApiAdapterCatalog.fingerprint(source) != profile.scriptFingerprint) {
                    throw RefreshFailure(context.getString(R.string.auto_refresh_adapter_updated), RefreshConnection.AdapterChanged)
                }
                val fetched = AutoRefreshShiguangRunner.fetch(app, profile, target, source)
                if (!allowed()) return@withLock AutoRefreshOutcome(true, "")
                val message = stageReview(app, profile, target, fetched.draft, manual)
                val updated = AutoRefreshScheduleStore.update(app) { current ->
                    current.copy(interactionAnswers = fetched.answers, lastRefreshAt = System.currentTimeMillis(), lastResult = message)
                }
                AutoRefreshOutcome(true, message, updated)
            } catch (_: TimeoutCancellationException) {
                recordFailure(app, context.getString(R.string.auto_refresh_fetch_timeout), retryable = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: RefreshFailure) {
                recordFailure(app, failure.message.orEmpty(), failure.connection, failure.retryable)
            } catch (_: java.io.IOException) {
                recordFailure(app, context.getString(R.string.auto_refresh_network_failed), retryable = true)
            } catch (_: Exception) {
                recordFailure(app, context.getString(R.string.auto_refresh_check_failed))
            }
        }

    suspend fun confirmReview(context: Context, id: String, useIncoming: Set<Int>, useIncomingTerm: Boolean): String =
        refreshMutex.withLock {
            val pending = AutoRefreshReviewStore.loadById(context, id)
                ?: AutoRefreshReviewStore.load(context)?.takeIf { it.id == id }
                ?: throw IllegalArgumentException(context.getString(R.string.auto_refresh_review_updated))
            require(pending.id == id) { context.getString(R.string.auto_refresh_review_reselect) }
            val profile = AutoRefreshScheduleStore.load(context)
            require(pending.belongsTo(profile, context)) { context.getString(R.string.auto_refresh_review_binding_changed) }
            val app = context.applicationContext
            val changing = useIncoming.isNotEmpty() || (useIncomingTerm && pending.termChanged)
            val applied = try {
                if (changing) {
                    val allowRemovals = !pending.isPartialParse
                    app.scheduleData.repository.applyReviewedRefresh(
                        scheduleId = pending.scheduleId,
                        before = pending.before,
                        timingKey = pending.timingKey,
                        selected = mergeReviewedRefresh(pending.before, pending.differences, useIncoming, allowRemovals),
                        term = pending.effectiveAfterTerm.takeIf { useIncomingTerm && pending.termChanged },
                        reviewId = pending.id,
                        allowRemovals = allowRemovals,
                    )
                } else false
            } catch (stale: ScheduleRefreshStaleException) {
                AutoRefreshReviewStore.save(context, pending.rebase(snapshot(app, pending.scheduleId)))
                throw stale
            }
            // Leaving the screen after Room commits must not interrupt acknowledgement.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                try {
                    AutoRefreshReviewStore.acknowledge(context, pending)
                } catch (error: Exception) {
                    if (!changing) throw error
                    throw IllegalStateException(context.getString(R.string.auto_refresh_review_ack_failed), error)
                }
                val count = useIncoming.size + if (useIncomingTerm && pending.termChanged) 1 else 0
                val result = if (changing && !applied) context.getString(R.string.auto_refresh_review_already_applied)
                    else context.getString(R.string.auto_refresh_review_applied, count)
                val warnings = mutableListOf<String>()
                suspend fun finish(label: String, action: suspend () -> Unit) {
                    try { action() } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        warnings += label
                    }
                }
                finish(context.getString(R.string.auto_refresh_warn_notifications)) { NotificationScheduler.refreshLatest(app) }
                finish(context.getString(R.string.auto_refresh_warn_widgets)) {
                    val report = WidgetUpdates.refreshAll(app)
                    if (report.hasFailures) {
                        throw IllegalStateException(report.failures.joinToString("; ") { it.reason })
                    }
                }
                finish(context.getString(R.string.auto_refresh_warn_status)) {
                    val separator = context.getString(R.string.list_separator)
                    AutoRefreshScheduleStore.update(context) {
                        it.copy(
                            lastResult = if (warnings.isEmpty()) result
                            else context.getString(R.string.auto_refresh_result_with_warnings, result, warnings.joinToString(separator))
                        )
                    }
                }
                if (warnings.isNotEmpty()) {
                    val separator = context.getString(R.string.list_separator)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        android.widget.Toast.makeText(
                            app,
                            context.getString(R.string.auto_refresh_toast_warnings, warnings.joinToString(separator)),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
                result
            }
        }

    /** Visible and scheduled imports both stage a review for the binding's target schedule. */
    suspend fun reviewBrowserRefresh(context: Context, saved: AutoRefreshScheduleProfile,
        draft: com.xiaomanjun.sleepdownschedule.model.ImportDraft) = refreshMutex.withLock {
        val current = requireNotNull(AutoRefreshScheduleStore.load(context)) { context.getString(R.string.auto_refresh_logged_out) }
        require(current.bindingId != null && current.bindingId == saved.bindingId) { context.getString(R.string.auto_refresh_binding_changed_reopen) }
        require(current.scheduleId == saved.scheduleId) { context.getString(R.string.auto_refresh_target_switched) }
        val app = context.applicationContext
        val message = stageReview(app, current, snapshot(app, current.scheduleId), draft, manual = true)
        AutoRefreshScheduleStore.update(app) { it.copy(lastRefreshAt = System.currentTimeMillis(), lastResult = message) }
        message
    }

    /** Campus Life adapted pack timetable refresh stages into the exact same review flow. */
    suspend fun stageCampusPackReview(
        context: Context,
        packId: String,
        bindingId: String,
        schoolName: String,
        scheduleId: Int,
        draft: com.xiaomanjun.sleepdownschedule.model.ImportDraft,
        manuallyOpened: Boolean = true,
        skippedCourseCount: Int = 0,
    ): CampusPackReviewStageResult = refreshMutex.withLock {
        require(draft.courses.isNotEmpty()) { context.getString(R.string.auto_refresh_no_valid_courses) }
        val app = context.applicationContext
        val target = snapshot(app, scheduleId)
        val prepared = preserveTimingForAutoRefresh(target.config, target.periods, draft)
        val pending = PendingScheduleRefresh.createForCampusPack(
            packId = packId,
            bindingId = bindingId,
            schoolName = schoolName,
            state = target,
            courses = prepared.courses,
            config = prepared.config,
            manuallyOpened = manuallyOpened,
            skippedCourseCount = skippedCourseCount,
        )
        require(pending.isActiveCampusBinding(app)) { app.getString(R.string.auto_refresh_review_binding_changed) }
        val differences = pending.differences
        val old = AutoRefreshReviewStore.loadForCampusPack(app, packId, scheduleId)
        when (decideRefreshReview(old, pending, manuallyOpened, AutoRefreshReviewStore.wasReviewed(app, pending))) {
            RefreshReviewDecision.Keep -> {
                val retained = checkNotNull(old)
                if (manuallyOpened && !retained.manuallyOpened) {
                    AutoRefreshReviewStore.save(app, retained.copy(manuallyOpened = true))
                }
                if (manuallyOpened) AutoRefreshReviewStore.reopenReview()
                CampusPackReviewStageResult(
                    hasPending = true,
                    message = context.getString(R.string.auto_refresh_pending_changes, retained.count),
                    differences = retained.differences,
                )
            }
            RefreshReviewDecision.Replace -> {
                AutoRefreshReviewStore.save(app, pending)
                if (manuallyOpened) AutoRefreshReviewStore.reopenReview()
                CampusPackReviewStageResult(
                    hasPending = true,
                    message = context.getString(R.string.auto_refresh_pending_changes, pending.count),
                    differences = differences,
                )
            }
            RefreshReviewDecision.Clear -> {
                if (old != null) {
                    AutoRefreshReviewStore.clearCampusPack(app, packId, expectedId = old.id)
                }
                CampusPackReviewStageResult(
                    hasPending = false,
                    message = context.getString(R.string.auto_refresh_no_changes),
                    differences = differences,
                )
            }
        }
    }

    private fun stageReview(
        context: Context, profile: AutoRefreshScheduleProfile, target: com.xiaomanjun.sleepdownschedule.model.AppState,
        draft: com.xiaomanjun.sleepdownschedule.model.ImportDraft, manual: Boolean
    ): String {
        require(draft.courses.isNotEmpty()) { context.getString(R.string.auto_refresh_no_valid_courses) }
        val prepared = preserveTimingForAutoRefresh(target.config, target.periods, draft)
        val pending = PendingScheduleRefresh.create(profile, target, prepared.courses, prepared.config, manuallyOpened = manual)
        val old = AutoRefreshReviewStore.loadForEdu(context, profile)
        return when (decideRefreshReview(old, pending, manual, AutoRefreshReviewStore.wasReviewed(context, pending))) {
            RefreshReviewDecision.Keep -> {
                val retained = checkNotNull(old)
                if (manual && !retained.manuallyOpened) {
                    AutoRefreshReviewStore.save(context, retained.copy(manuallyOpened = true))
                }
                context.getString(R.string.auto_refresh_pending_changes, retained.count)
            }
            RefreshReviewDecision.Replace -> {
                AutoRefreshReviewStore.save(context, pending)
                context.getString(R.string.auto_refresh_pending_changes, pending.count)
            }
            RefreshReviewDecision.Clear -> {
                if (old != null) AutoRefreshReviewStore.clearEdu(context, profile.bindingId, expectedId = old.id)
                context.getString(R.string.auto_refresh_no_changes)
            }
        }
    }

    private suspend fun snapshot(app: Context, scheduleId: Int) =
        try {
            app.scheduleData.repository.scheduleSnapshot(scheduleId)
        } catch (_: IllegalArgumentException) {
            throw RefreshFailure(app.getString(R.string.auto_refresh_original_schedule_missing), RefreshConnection.ScheduleMissing)
        }

    private fun recordFailure(context: Context, message: String,
        connection: RefreshConnection? = null, retryable: Boolean = false): AutoRefreshOutcome {
        val updated = AutoRefreshScheduleStore.update(context) { current ->
            current.copy(connection = connection ?: current.connection, lastResult = message)
        }
        return AutoRefreshOutcome(false, message, updated, retryable)
    }

    private suspend fun retireProfile(name: String?) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        runCatching { AutoRefreshWebSession.retire(name) }
    }
}

internal fun describeScheduleRefresh(before: List<CourseEntity>, after: List<CourseEntity>): String {
    fun key(course: CourseEntity): String = listOf(
        course.name.trim(), course.weekday.toString(), course.periods.sorted().joinToString(","),
        course.teacher.orEmpty().trim(), course.location.orEmpty().trim()
    ).joinToString("|")
    fun value(course: CourseEntity): String = listOf(
        course.weeks.sorted().joinToString(","), course.weekParity.name,
        course.customStartTime.orEmpty(), course.customEndTime.orEmpty(), course.customPeriodTimes.orEmpty(),
        course.note.orEmpty()
    ).joinToString("|")
    val old = before.groupBy(::key)
    val fresh = after.groupBy(::key)
    val added = fresh.filterKeys { it !in old }.values.flatten()
    val changed = fresh.filter { (courseKey, courses) ->
        old[courseKey]?.map(::value)?.sorted() != null &&
            old[courseKey]?.map(::value)?.sorted() != courses.map(::value).sorted()
    }.values.flatten()
    val removed = old.filterKeys { it !in fresh }.values.flatten()
    fun names(courses: List<CourseEntity>): String = courses.map(CourseEntity::name).distinct()
        .take(4).joinToString("、") + if (courses.map(CourseEntity::name).distinct().size > 4) "等" else ""
    return buildString {
        append("刷新成功，共 ${after.size} 门课程；")
        append(if (added.isEmpty()) "无新增课程" else "新增 ${added.size} 门：${names(added)}")
        if (changed.isNotEmpty()) append("；更新 ${changed.size} 门：${names(changed)}")
        if (removed.isNotEmpty()) append("；移除 ${removed.size} 门：${names(removed)}")
    }
}

class AutoRefreshScheduleWorker(
    context: Context,
    parameters: WorkerParameters
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // Privacy consent is required before any automatic network refresh may run.
        val allowed = OnboardingConsentStore.currentConsent(applicationContext)
        if (!allowed()) return Result.success()
        return autoRefreshWorkResult(AutoRefreshScheduleCoordinator.refreshSaved(applicationContext,
            scheduledBinding = inputData.getString(BindingKey), allowed = allowed), runAttemptCount)
    }

    companion object {
        private const val WorkName = "schedule_api_auto_refresh"
        private const val BindingKey = "binding"

        internal fun updateSchedule(context: Context, profile: AutoRefreshScheduleProfile?) {
            enqueue(context, profile, ExistingPeriodicWorkPolicy.UPDATE)
        }

        internal fun ensureSchedule(context: Context, profile: AutoRefreshScheduleProfile?) {
            enqueue(context, profile, ExistingPeriodicWorkPolicy.KEEP)
        }

        private fun enqueue(
            context: Context,
            profile: AutoRefreshScheduleProfile?,
            policy: ExistingPeriodicWorkPolicy
        ) {
            val manager = WorkManager.getInstance(context.applicationContext)
            if (profile?.automaticRefreshEnabled != true) {
                manager.cancelUniqueWork(WorkName)
                return
            }
            val minutes = AutoRefreshFrequency.normalize(profile.frequencyMinutes)
            val request = PeriodicWorkRequestBuilder<AutoRefreshScheduleWorker>(minutes, TimeUnit.MINUTES)
                .setInputData(workDataOf(BindingKey to profile.bindingId))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInitialDelay(minutes, TimeUnit.MINUTES)
                .build()
            manager.enqueueUniquePeriodicWork(
                WorkName,
                policy,
                request
            )
        }
    }
}
