package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

import android.content.Context
import android.util.AtomicFile
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
internal data class PendingScheduleRefresh(
    val id: String = UUID.randomUUID().toString(),
    val scheduleId: Int,
    val schoolId: String,
    val adapterId: String,
    val bindingId: String? = null,
    val schoolName: String,
    val before: List<RefreshCourse>,
    val beforeOriginalTimes: Map<Long, String?>,
    val after: List<RefreshCourse>,
    val beforeTerm: RefreshTerm,
    val afterTerm: RefreshTerm,
    val timingKey: String,
    val manuallyOpened: Boolean = false,
    val skippedCourseCount: Int = 0,
) {
    val isPartialParse get() = skippedCourseCount > 0
    val effectiveAfterTerm: RefreshTerm
        get() = if (isPartialParse && afterTerm.totalWeeks < beforeTerm.totalWeeks) {
            afterTerm.copy(totalWeeks = beforeTerm.totalWeeks)
        } else {
            afterTerm
        }

    val differences get(): List<RefreshDifference> {
        // Legacy rows may not yet carry a clock snapshot. Compare their actual current clock,
        // while retaining the untouched stored row for both the guard and "keep original".
        val raw = before.associateBy { it.id }
        return refreshDifferences(
            before = before.map { it.copy(originalTimes = beforeOriginalTimes[it.id] ?: it.originalTimes) },
            after = after,
            allowRemovals = !isPartialParse,
        ).map { it.copy(before = it.before?.let { row -> raw.getValue(row.id) }) }
    }
    val termChanged get() = beforeTerm != effectiveAfterTerm
    val count get() = differences.size + if (termChanged) 1 else 0
    val remoteKey get(): String {
        val parts = mutableListOf<Any>(
            scheduleId, schoolId, adapterId,
            after.map { it.contentKey().toString() }.sorted(), afterTerm,
        )
        if (skippedCourseCount > 0) parts += skippedCourseCount
        return refreshDigest(parts.toString())
    }

    val isCampusPackReview get() = bindingId?.startsWith(CampusBindingPrefix) == true

    fun hasCurrentBinding(context: Context) = !isCampusPackReview ||
        bindingId == "$CampusBindingPrefix$adapterId:${CampusCredentialStore.bindingId(context, adapterId)}"

    fun belongsTo(profile: AutoRefreshScheduleProfile?): Boolean = when {
        isCampusPackReview -> true
        else -> profile != null && bindingId == profile.bindingId && profile.matches(schoolId, adapterId, scheduleId)
    }

    fun rebase(state: AppState): PendingScheduleRefresh {
        val classCourses = state.courses.filter { it.itemType == CourseItemType.COURSE }
        return copy(id = UUID.randomUUID().toString(),
            before = classCourses.map(RefreshCourse::from), beforeTerm = RefreshTerm.from(state.config),
            beforeOriginalTimes = comparisonClocks(classCourses, state),
            timingKey = refreshTimingKey(state.config, state.periods, state.timetableCatalog))
    }

    companion object {
        const val CampusBindingPrefix = "campus:"

        fun create(profile: AutoRefreshScheduleProfile, state: AppState,
            courses: List<CourseEntity>, config: ScheduleConfigEntity,
            manuallyOpened: Boolean = false): PendingScheduleRefresh {
            val classCourses = state.courses.filter { it.itemType == CourseItemType.COURSE }
            return PendingScheduleRefresh(
                scheduleId = profile.scheduleId, schoolId = profile.schoolId, adapterId = profile.adapterId,
                bindingId = profile.bindingId,
                schoolName = profile.schoolName, before = classCourses.map(RefreshCourse::from),
                beforeOriginalTimes = comparisonClocks(classCourses, state),
                after = courses.filter { it.itemType == CourseItemType.COURSE }.map(RefreshCourse::from),
                beforeTerm = RefreshTerm.from(state.config),
                afterTerm = RefreshTerm.from(config),
                timingKey = refreshTimingKey(state.config, state.periods, state.timetableCatalog),
                manuallyOpened = manuallyOpened)
        }

        fun createForCampusPack(
            packId: String,
            bindingId: String,
            schoolName: String,
            state: AppState,
            courses: List<CourseEntity>,
            config: ScheduleConfigEntity,
            manuallyOpened: Boolean = true,
            skippedCourseCount: Int = 0,
        ): PendingScheduleRefresh {
            val classCourses = state.courses.filter { it.itemType == CourseItemType.COURSE }
            return PendingScheduleRefresh(
                scheduleId = state.config.id,
                schoolId = "$CampusBindingPrefix$packId",
                adapterId = packId,
                bindingId = "$CampusBindingPrefix$packId:$bindingId",
                schoolName = schoolName,
                before = classCourses.map(RefreshCourse::from),
                beforeOriginalTimes = comparisonClocks(classCourses, state),
                after = courses.filter { it.itemType == CourseItemType.COURSE }.map(RefreshCourse::from),
                beforeTerm = RefreshTerm.from(state.config),
                afterTerm = RefreshTerm.from(config),
                timingKey = refreshTimingKey(state.config, state.periods, state.timetableCatalog),
                manuallyOpened = manuallyOpened,
                skippedCourseCount = skippedCourseCount.coerceAtLeast(0),
            )
        }

        private fun comparisonClocks(courses: List<CourseEntity>, state: AppState) = courses.associate { course ->
            course.id to captureOriginalPeriodTimes(course, state.periods).originalPeriodTimes
        }
    }
}

internal enum class RefreshReviewDecision { Keep, Replace, Clear }

internal fun decideRefreshReview(
    previous: PendingScheduleRefresh?, incoming: PendingScheduleRefresh, manual: Boolean, reviewed: Boolean
): RefreshReviewDecision = when {
    incoming.count == 0 -> RefreshReviewDecision.Clear
    !manual && reviewed && previous?.manuallyOpened == true && previous.remoteKey == incoming.remoteKey ->
        RefreshReviewDecision.Keep
    !manual && reviewed -> RefreshReviewDecision.Clear
    previous?.remoteKey == incoming.remoteKey && previous.before == incoming.before &&
        previous.beforeTerm == incoming.beforeTerm && previous.timingKey == incoming.timingKey -> RefreshReviewDecision.Keep
    else -> RefreshReviewDecision.Replace
}

/** App-private, excluded from backup; pending choices survive process death without changing Room. */
internal object AutoRefreshReviewStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val state = MutableStateFlow<PendingScheduleRefresh?>(null)
    private val deferred = MutableStateFlow<String?>(null)
    val deferredReviewId: StateFlow<String?> = deferred
    private var initialized = false
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "pending-schedule-refresh.json"))

    private fun ensureLoaded(context: Context) {
        if (!initialized) {
            val saved = file(context)
            // A malformed pending file must never trigger a database replacement.
            state.value = if (saved.baseFile.exists()) runCatching {
                json.decodeFromString<PendingScheduleRefresh>(saved.readFully().toString(Charsets.UTF_8))
            }.getOrNull() else null
            initialized = true
        }
    }

    /** Account writes run on IO. Do not leave a prior school's choices visible to existing collectors. */
    @Synchronized fun invalidateStaleBinding(context: Context) {
        ensureLoaded(context)
        val pending = state.value ?: return
        if (!pending.isActive(context)) clear(context)
    }

    private fun PendingScheduleRefresh.isActive(context: Context) = !isCampusPackReview ||
        (hasCurrentBinding(context) && CampusCacheStore.loadMeta(context).selectedPackId == adapterId)

    @Synchronized fun observe(context: Context): StateFlow<PendingScheduleRefresh?> {
        ensureLoaded(context)
        if (state.value?.hasCurrentBinding(context) == false) {
            state.value = null
            deferred.value = null
        }
        return state
    }
    fun load(context: Context) = observe(context).value

    fun deferReview(id: String) {
        if (state.value?.id == id) deferred.value = id
    }

    fun reopenReview() {
        deferred.value = null
    }

    @Synchronized fun save(context: Context, pending: PendingScheduleRefresh) {
        require(pending.isActive(context)) { context.getString(com.xiaomanjun.sleepdownschedule.R.string.auto_refresh_review_binding_changed) }
        val target = file(context)
        val stream = target.startWrite()
        try {
            stream.write(json.encodeToString(pending).toByteArray(Charsets.UTF_8))
            target.finishWrite(stream)
        } catch (error: Exception) { target.failWrite(stream); throw error }
        initialized = true
        state.value = pending
    }

    @Synchronized fun clear(context: Context) {
        file(context).delete()
        initialized = true
        state.value = null
        deferred.value = null
    }

    fun wasReviewed(context: Context, pending: PendingScheduleRefresh): Boolean =
        context.getSharedPreferences("schedule_refresh_review", Context.MODE_PRIVATE)
            .getString("last_remote", null) == acknowledgementKey(pending)

    fun acknowledge(context: Context, pending: PendingScheduleRefresh) {
        check(context.getSharedPreferences("schedule_refresh_review", Context.MODE_PRIVATE).edit()
            .putString("last_remote", acknowledgementKey(pending)).commit()) { "保存核对结果失败，请重试" }
        clear(context)
    }

    private fun acknowledgementKey(pending: PendingScheduleRefresh): String =
        pending.bindingId?.let { "$it:${pending.remoteKey}" } ?: pending.remoteKey
}
