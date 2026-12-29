package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.content.Context
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

/** A successful account save owns one refresh, even if its settings page immediately closes. */
internal object CampusDashboardRefresh {
    data class Status(
        val schoolKey: String? = null, val running: Boolean = false, val failed: Boolean = false,
        val completedAt: Long = 0L,
    )

    private val recordKeys = listOf(
        CampusCacheStore.CapabilityExams, CampusCacheStore.CapabilityGrades, CampusCacheStore.CapabilityCredits,
    )

    fun hasRecords(pack: CampusPack) = recordKeys.any { pack.recordsCapability(it) != null }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val changes = MutableStateFlow(Status())
    val status = changes.asStateFlow()
    private val mutex = Mutex()
    private var job: Job? = null

    fun request(context: Context, packId: String, afterBinding: Boolean = false) {
        val app = context.applicationContext
        val allowed = OnboardingConsentStore.currentConsent(app)
        enqueue("pack:$packId", afterBinding) { refresh(app, packId, allowed = allowed) }
    }

    fun requestSchedule(context: Context, schoolId: String) {
        val app = context.applicationContext
        enqueue("schedule:$schoolId", afterBinding = false) {
            if (AutoRefreshReviewStore.load(app) != null) return@enqueue true
            if (AutoRefreshScheduleStore.load(app)?.schoolId != schoolId) return@enqueue false
            AutoRefreshScheduleCoordinator.refreshSaved(app, manual = true).success
        }
    }

    @Synchronized
    private fun enqueue(schoolKey: String, afterBinding: Boolean, runRefresh: suspend () -> Boolean) {
        if (!afterBinding && job?.isActive == true && changes.value.schoolKey == schoolKey) return
        job?.cancel()
        changes.value = Status(schoolKey, running = true)
        job = scope.launch {
            mutex.withLock {
                val success = try {
                    runRefresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
                synchronized(this@CampusDashboardRefresh) {
                    coroutineContext.ensureActive()
                    changes.value = Status(schoolKey, failed = !success)
                }
            }
        }
    }

    // Serialize with binding and manual refreshes. Never cancel a user's foreground request.
    suspend fun refreshDaily(
        app: Context,
        allowed: () -> Boolean = OnboardingConsentStore.currentConsent(app),
    ): Boolean = mutex.withLock {
        if (!allowed()) return@withLock true
        val meta = CampusCacheStore.loadMeta(app)
        val id = meta.selectedPackId ?: return@withLock true
        if (meta.update.intervalHours <= 0) return@withLock true
        val success = refresh(app, id, dailyOnly = true, allowed = allowed)
        synchronized(this@CampusDashboardRefresh) {
            if (job?.isActive != true && allowed() && CampusPackRepository.shared.selectedPackId(app) == id) {
                changes.value = Status("pack:$id", failed = !success, completedAt = System.currentTimeMillis())
            }
        }
        success
    }

    internal suspend fun refresh(
        app: Context, packId: String, dailyOnly: Boolean = false, allowed: () -> Boolean = { true },
    ): Boolean {
        if (!allowed()) return false
        val repo = CampusPackRepository.shared
        val pack = repo.activePack(app)?.takeIf { it.id == packId } ?: return false
        val creds = CampusCredentialStore.load(app, packId)
        if (!CampusCredentialStore.isConfigured(pack, creds)) return false
        val runtime = CampusPackRuntime()
        var success = true
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        fun current() = allowed() && repo.selectedPackId(app) == packId &&
            (!dailyOnly || CampusCacheStore.loadMeta(app).update.intervalHours > 0) &&
            CampusCredentialStore.load(app, packId) == creds
        for (key in recordKeys) {
            val spec = pack.recordsCapability(key) ?: continue
            currentCoroutineContext().ensureActive()
            if (!current()) return false
            if (dailyOnly && (CampusCacheStore.loadMeta(app).capabilitySyncedAt[key] ?: 0L) >= today) continue
            try {
                val records = runtime.fetchRecords(pack, creds, spec)
                currentCoroutineContext().ensureActive()
                if (!current()) return false
                val now = System.currentTimeMillis()
                when (key) {
                    CampusCacheStore.CapabilityExams -> {
                        val entries = CampusExamParser.toEntries(packId, records)
                            .sortedWith(compareBy({ it.date }, { it.startTime }))
                        CampusCacheStore.saveExams(app, packId, entries, now)
                        syncCampusExamsToSchedule(app, packId, entries)
                    }
                    CampusCacheStore.CapabilityGrades -> CampusCacheStore.saveGrades(app, packId, records, now)
                    CampusCacheStore.CapabilityCredits -> CampusCacheStore.saveCredits(app, packId, records, now)
                }
                CampusCacheStore.updateMeta(app) { meta ->
                    if (meta.selectedPackId != packId) meta
                    else meta.copy(capabilitySyncedAt = meta.capabilitySyncedAt + (key to now))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the previous cache for this capability. Other records can still succeed.
                success = false
            }
        }
        if (!dailyOnly && pack.timetableCapability() != null && current() && AutoRefreshReviewStore.load(app) == null) {
            val update = CampusTimetableRefreshCoordinator.refreshActivePack(app, manual = false, dashboardPackId = packId)
            success = success && update.success
        }
        return success
    }
}
