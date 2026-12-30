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

    /** Stable bucket key separating campus pack reviews from edu auto-refresh reviews by source, binding, and schedule. */
    val sourceBucketKey: String
        get() = if (isCampusPackReview) {
            "campus:$adapterId:${bindingId.orEmpty()}:$scheduleId"
        } else {
            "edu:${bindingId ?: "$schoolId:$adapterId"}:$scheduleId"
        }

    fun hasCurrentBinding(context: Context) = !isCampusPackReview ||
        bindingId == "$CampusBindingPrefix$adapterId:${CampusCredentialStore.bindingId(context, adapterId)}"

    fun isActiveCampusBinding(context: Context): Boolean = isCampusPackReview &&
        hasCurrentBinding(context) &&
        CampusCacheStore.loadMeta(context).selectedPackId == adapterId

    fun belongsTo(profile: AutoRefreshScheduleProfile?): Boolean = when {
        isCampusPackReview -> true
        else -> profile != null && bindingId == profile.bindingId && profile.matches(schoolId, adapterId, scheduleId)
    }

    fun belongsTo(profile: AutoRefreshScheduleProfile?, context: Context): Boolean = when {
        isCampusPackReview -> isActiveCampusBinding(context)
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
    private val reviews = LinkedHashMap<String, PendingScheduleRefresh>()
    private val state = MutableStateFlow<PendingScheduleRefresh?>(null)
    private val deferred = MutableStateFlow<String?>(null)
    val deferredReviewId: StateFlow<String?> = deferred
    private var initialized = false
    private fun multiFile(context: Context) = AtomicFile(File(context.noBackupFilesDir, "pending-schedule-reviews.json"))
    private fun legacyFile(context: Context) = AtomicFile(File(context.noBackupFilesDir, "pending-schedule-refresh.json"))

    private fun ensureLoaded(context: Context) {
        if (!initialized) {
            reviews.clear()
            val storeFile = multiFile(context)
            val legacy = legacyFile(context)
            val loaded: List<PendingScheduleRefresh> = when {
                storeFile.baseFile.exists() -> runCatching {
                    json.decodeFromString<List<PendingScheduleRefresh>>(storeFile.readFully().toString(Charsets.UTF_8))
                }.getOrDefault(emptyList())
                legacy.baseFile.exists() -> runCatching {
                    listOf(json.decodeFromString<PendingScheduleRefresh>(legacy.readFully().toString(Charsets.UTF_8)))
                }.getOrDefault(emptyList())
                else -> emptyList()
            }
            loaded.forEach { item -> reviews[item.sourceBucketKey] = item }
            initialized = true
            publish(context)
        }
    }

    private fun publish(context: Context) {
        val active = reviews.values.filter { it.isActive(context) }
        val activeIds = active.mapTo(hashSetOf()) { it.id }
        if (deferred.value != null && deferred.value !in activeIds) {
            deferred.value = null
        }
        // Surface the newest non-deferred active review first, or fall back to the newest active review.
        state.value = active.lastOrNull { it.id != deferred.value } ?: active.lastOrNull()
    }

    private fun persist(context: Context) {
        val target = multiFile(context)
        if (reviews.isEmpty()) {
            target.delete()
            legacyFile(context).delete()
            return
        }
        val stream = target.startWrite()
        try {
            stream.write(json.encodeToString(reviews.values.toList()).toByteArray(Charsets.UTF_8))
            target.finishWrite(stream)
            legacyFile(context).delete()
        } catch (error: Exception) {
            target.failWrite(stream)
            throw error
        }
    }

    /** Account writes run on IO. Do not leave a prior school's choices visible to existing collectors. */
    @Synchronized fun invalidateStaleBinding(context: Context) {
        ensureLoaded(context)
        val staleKeys = reviews.entries.filterNot { (_, item) -> item.isActive(context) }.map { it.key }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { reviews.remove(it) }
            persist(context)
        }
        publish(context)
    }

    private fun PendingScheduleRefresh.isActive(context: Context) = !isCampusPackReview ||
        isActiveCampusBinding(context)

    @Synchronized fun observe(context: Context): StateFlow<PendingScheduleRefresh?> {
        ensureLoaded(context)
        val staleKeys = reviews.entries.filterNot { (_, item) -> item.isActive(context) }.map { it.key }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { reviews.remove(it) }
            runCatching { persist(context) }
        }
        publish(context)
        return state
    }

    fun load(context: Context) = observe(context).value

    @Synchronized fun loadAll(context: Context): List<PendingScheduleRefresh> {
        ensureLoaded(context)
        return reviews.values.filter { it.isActive(context) }
    }

    @Synchronized fun loadById(context: Context, id: String): PendingScheduleRefresh? {
        ensureLoaded(context)
        return reviews.values.firstOrNull { it.id == id && it.isActive(context) }
    }

    @Synchronized fun loadForCampusPack(
        context: Context,
        packId: String,
        scheduleId: Int? = null,
    ): PendingScheduleRefresh? {
        ensureLoaded(context)
        return reviews.values.lastOrNull {
            it.isCampusPackReview &&
                it.adapterId == packId &&
                (scheduleId == null || it.scheduleId == scheduleId) &&
                it.isActive(context)
        }
    }

    @Synchronized fun loadForEdu(
        context: Context,
        profile: AutoRefreshScheduleProfile?,
    ): PendingScheduleRefresh? {
        ensureLoaded(context)
        if (profile == null) return null
        return reviews.values.lastOrNull { !it.isCampusPackReview && it.belongsTo(profile) }
    }

    @Synchronized fun deferReview(id: String) {
        if (reviews.values.any { it.id == id } || state.value?.id == id) {
            deferred.value = id
            val active = reviews.values.toList()
            state.value = active.lastOrNull { it.id != id } ?: active.lastOrNull()
        }
    }

    fun reopenReview() {
        deferred.value = null
    }

    @Synchronized fun save(context: Context, pending: PendingScheduleRefresh) {
        ensureLoaded(context)
        require(pending.isActive(context)) { context.getString(com.xiaomanjun.sleepdownschedule.R.string.auto_refresh_review_binding_changed) }
        // Keep order freshest-last for this source bucket, without disturbing other sources.
        reviews.remove(pending.sourceBucketKey)
        reviews[pending.sourceBucketKey] = pending
        persist(context)
        initialized = true
        publish(context)
    }

    @Synchronized fun clear(context: Context) {
        reviews.clear()
        multiFile(context).delete()
        legacyFile(context).delete()
        initialized = true
        state.value = null
        deferred.value = null
    }

    @Synchronized fun clearById(context: Context, id: String) {
        ensureLoaded(context)
        val keys = reviews.entries.filter { it.value.id == id }.map { it.key }
        if (keys.isNotEmpty()) {
            keys.forEach { reviews.remove(it) }
            persist(context)
        }
        if (deferred.value == id) deferred.value = null
        publish(context)
    }

    @Synchronized fun clearCampusPack(
        context: Context,
        packId: String? = null,
        expectedId: String? = null,
    ) {
        ensureLoaded(context)
        val keys = reviews.entries.filter { (_, item) ->
            item.isCampusPackReview &&
                (packId == null || item.adapterId == packId) &&
                (expectedId == null || item.id == expectedId)
        }.map { it.key }
        if (keys.isNotEmpty()) {
            keys.forEach { reviews.remove(it) }
            persist(context)
        }
        publish(context)
    }

    @Synchronized fun clearEdu(
        context: Context,
        bindingId: String? = null,
        expectedId: String? = null,
    ) {
        ensureLoaded(context)
        val keys = reviews.entries.filter { (_, item) ->
            !item.isCampusPackReview &&
                (bindingId == null || item.bindingId == bindingId) &&
                (expectedId == null || item.id == expectedId)
        }.map { it.key }
        if (keys.isNotEmpty()) {
            keys.forEach { reviews.remove(it) }
            persist(context)
        }
        publish(context)
    }

    fun wasReviewed(context: Context, pending: PendingScheduleRefresh): Boolean {
        val prefs = context.getSharedPreferences("schedule_refresh_review", Context.MODE_PRIVATE)
        val key = acknowledgementKey(pending)
        val scopedPref = scopedLastRemotePrefKey(pending)
        return prefs.getString(scopedPref, null) == key || prefs.getString("last_remote", null) == key
    }

    fun acknowledge(context: Context, pending: PendingScheduleRefresh) {
        val prefs = context.getSharedPreferences("schedule_refresh_review", Context.MODE_PRIVATE)
        val key = acknowledgementKey(pending)
        check(
            prefs.edit()
                .putString(scopedLastRemotePrefKey(pending), key)
                .putString("last_remote", key)
                .commit()
        ) { "保存核对结果失败，请重试" }
        clearById(context, pending.id)
    }

    private fun scopedLastRemotePrefKey(pending: PendingScheduleRefresh): String =
        "last_remote:${refreshDigest(pending.sourceBucketKey)}"

    private fun acknowledgementKey(pending: PendingScheduleRefresh): String =
        pending.bindingId?.let { "$it:${pending.remoteKey}" } ?: pending.remoteKey
}
