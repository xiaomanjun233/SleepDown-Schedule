package com.xiaomanjun.sleepdownschedule.data.repository

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.allowedTimeSlotAnchors
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.editTimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedTimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.withChangesFrom
import com.xiaomanjun.sleepdownschedule.domain.schedule.withGeneralSettingsFrom
import com.xiaomanjun.sleepdownschedule.domain.schedule.withHomeChromeBlurScale
import com.xiaomanjun.sleepdownschedule.domain.schedule.withNotificationSettingsFrom
import com.xiaomanjun.sleepdownschedule.domain.schedule.withPersonalizationFrom
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

/** Merge only the fields owned by a settings page into the latest stored configuration. */
internal class ScheduleSettingsTransactions(
    private val database: AppDatabase,
    private val queries: ScheduleQueries,
    private val schemeEdits: PeriodSchemeTransactions,
) {
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()

    suspend fun saveConfig(config: ScheduleConfigEntity, periods: List<PeriodEntity>) = database.withTransaction {
        require(queries.activeScheduleId() == config.id) { "当前课表已切换，请重新打开设置" }
        schemeEdits.saveConfigForSchedule(config.id, config, periods)
    }

    suspend fun saveScheduleAdjustments(scheduleId: Int, original: String, updated: String) = database.withTransaction {
        val current = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在，请重新打开调休安排" }
        fun canonical(value: String) = encodeScheduleAdjustments(
            decodeScheduleAdjustments(value))
        require(canonical(current.scheduleAdjustmentsJson) == canonical(original)) {
            "调休安排已有其他修改，请重新打开后编辑"
        }
        configDao.upsertConfig(current.copy(scheduleAdjustmentsJson = canonical(updated)))
    }

    suspend fun saveTimeSlotCourse(
        scheduleId: Int,
        original: TimeSlotCourse?,
        updated: TimeSlotCourse?
    ) = database.withTransaction {
        val current = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在，请重新打开" }
        val periods = configDao.getPeriods(scheduleId)
        val resolved = updated?.let {
            if (it.periodIndices.isNotEmpty() && it.customPeriodTimes.isNullOrBlank()) {
                require(periods.map { period -> period.periodIndex }.containsAll(it.periodIndices)) {
                    "所选节次已变化，请重新选择时间段"
                }
            }
            resolvedTimeSlotCourse(it, periods)
        }
        val courses = editTimeSlotCourse(
            decodeTimeSlotCourses(current.timeSlotCoursesJson),
            original, resolved
        )
        if (resolved != null) {
            require(resolved.afterPeriod in allowedTimeSlotAnchors(
                resolved.startTime, resolved.endTime, periods
            )) { "所选时间段与作息位置不匹配，请重新选择时间段" }
        }
        configDao.upsertConfig(current.copy(
            timeSlotCoursesJson = encodeTimeSlotCourses(courses)
        ))
    }

    suspend fun deleteTimeSlotCourses(scheduleId: Int, originals: List<TimeSlotCourse>) {
        if (originals.isEmpty()) return
        database.withTransaction {
            val current = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在，请重新打开" }
            val remaining = originals.fold(decodeTimeSlotCourses(current.timeSlotCoursesJson)) { courses, original ->
                editTimeSlotCourse(courses, original, updated = null)
            }
            configDao.upsertConfig(current.copy(timeSlotCoursesJson = encodeTimeSlotCourses(remaining)))
        }
    }

    suspend fun saveConfigChanges(original: ScheduleConfigEntity, updated: ScheduleConfigEntity) {
        require(original.id == updated.id) { "设置与原课表不匹配" }
        val scheduleId = updated.id
        database.withTransaction {
            val current = configDao.getConfig(scheduleId) ?: return@withTransaction
            val merged = current.withChangesFrom(original, updated)
            schemeEdits.saveConfigForSchedule(scheduleId, merged, configDao.getPeriods(scheduleId))
        }
    }

    suspend fun savePersonalizationSnapshot(updated: ScheduleConfigEntity): Boolean {
        val scheduleId = updated.id
        return database.withTransaction {
            val current = configDao.getConfig(scheduleId) ?: return@withTransaction false
            val merged = current.withPersonalizationFrom(updated)
            configDao.upsertConfig(normalizeConfigForSchedule(merged, scheduleId))
            current.wallpaperUri != merged.wallpaperUri
        }
    }

    suspend fun referencedWallpaperUris(): Set<String> = database.withTransaction {
        configDao.getAllConfigs().mapNotNullTo(linkedSetOf()) { it.wallpaperUri }
    }

    suspend fun referencedScheduleIds(): Set<Int> = database.withTransaction {
        profileDao.getProfiles().mapTo(linkedSetOf()) { it.id }
    }

    suspend fun saveGlobalSettings(config: ScheduleConfigEntity) {
        saveGlobalSettingsWith { base -> base.withGlobalSettingsFrom(config) }
    }

    suspend fun saveGlobalSettingsPatch(patch: GlobalSettingsPatch) {
        require(!patch.isEmpty) { "至少需要一个 global settings 字段变更" }
        saveGlobalSettingsWith { base -> base.applying(patch) }
    }

    suspend fun saveGlobalSettingsPatches(
        generalSettings: ScheduleConfigEntity?,
        notificationSettings: ScheduleConfigEntity?,
        homeChromeBlurScale: Float? = null
    ) {
        require(
            generalSettings != null ||
                notificationSettings != null ||
                homeChromeBlurScale != null
        ) {
            "至少需要一组 global settings patch"
        }
        saveGlobalSettingsWith { base ->
            var merged = base
            generalSettings?.let { merged = merged.withGeneralSettingsFrom(it) }
            notificationSettings?.let { merged = merged.withNotificationSettingsFrom(it) }
            homeChromeBlurScale?.let { merged = merged.withHomeChromeBlurScale(it) }
            merged
        }
    }

    private suspend fun saveGlobalSettingsWith(
        merge: (ScheduleConfigEntity) -> ScheduleConfigEntity
    ) {
        database.withTransaction {
            val existing = configDao.getAllConfigs()
            // Resolve live owners in this transaction. A pre-transaction active ID (or the
            // startup fallback 1) can already be gone after deleting/restoring a timetable.
            val targetIds = profileDao.getProfiles().map { it.id }
            targetIds.forEach { id ->
                val base = existing.firstOrNull { it.id == id } ?: defaultConfig(id)
                configDao.upsertConfig(merge(base).copy(id = id))
            }
        }
    }
}
