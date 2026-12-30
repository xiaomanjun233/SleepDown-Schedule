package com.xiaomanjun.sleepdownschedule.data.repository

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshTerm
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRefreshStaleException
import com.xiaomanjun.sleepdownschedule.domain.schedule.importOverwriteVersion
import com.xiaomanjun.sleepdownschedule.domain.schedule.inferPeriodCounts
import com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeImportMajorityBaseline
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangements
import com.xiaomanjun.sleepdownschedule.domain.schedule.refreshTimingKey
import com.xiaomanjun.sleepdownschedule.domain.schedule.validateRefreshedCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCompatiblePeriodGrid
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCustomCourseTimetables
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportedTimetable
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.withImportedCourseCardDefaults
import java.util.UUID

/** Explicit import can replace a schedule. Background refresh commits only reviewed differences. */
internal class ScheduleImportTransactions(
    private val database: AppDatabase,
    private val queries: ScheduleQueries,
    private val schemeEdits: PeriodSchemeTransactions,
    private val courseEdits: CourseTransactions,
) {
    private val configDao = database.configDao()
    private val courseDao = database.courseDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()
    private val timetableDao = database.timetableDao()

    suspend fun importDraft(
        draft: ImportDraft,
        createNewSchedule: Boolean,
        expectedScheduleId: Int,
        expectedTargetVersion: String? = null,
        replaceNonCourseItems: Boolean = false,
    ): Int {
        val compatible = normalizeImportMajorityBaseline(
            draft.withCompatiblePeriodGrid(),
            requireZeroBaselineFollowers = true,
        )
        return database.withTransaction {
            val oldActiveId = queries.activeScheduleId()
            require(createNewSchedule || oldActiveId == expectedScheduleId) { "当前课表已切换，请重新确认导入目标" }
            val globalConfig = configDao.getConfig(oldActiveId) ?: defaultConfig(oldActiveId)
            if (!createNewSchedule && expectedTargetVersion != null) {
                val livePeriods = configDao.getPeriods(oldActiveId)
                val liveCourses = courseDao.getCourses(oldActiveId)
                val liveCatalog = queries.readTimetableCatalog()
                val liveVersion = importOverwriteVersion(globalConfig, livePeriods, liveCourses, liveCatalog)
                require(liveVersion == expectedTargetVersion) {
                    "目标课表在打开预览后已被修改，请返回重新预览后再覆盖"
                }
            }
            val scheduleId = if (createNewSchedule) {
                profileDao.upsertProfile(ScheduleProfileEntity(name = "\u5BFC\u5165\u8BFE\u8868", isActive = false)).toInt().also {
                    profileDao.activateProfile(it)
                }
            } else {
                oldActiveId
            }
            val importedPeriods = normalizePeriodsForSchedule(compatible.periods, scheduleId)
            val baseImportedConfig = if (createNewSchedule) {
                // Start new schedules from a clean semester config so old schedule adjustments,
                // wallpapers, and timetable bindings never leak into the newly created schedule.
                defaultConfig(scheduleId).copy(
                    totalWeeks = compatible.config.totalWeeks,
                    currentWeek = compatible.config.currentWeek,
                    termStartDate = compatible.config.termStartDate,
                    autoCurrentWeek = compatible.config.autoCurrentWeek,
                    classDurationMinutes = compatible.config.classDurationMinutes,
                    breakDurationMinutes = compatible.config.breakDurationMinutes,
                    weekStartsOnSunday = compatible.config.weekStartsOnSunday,
                    morningPeriodCount = compatible.config.morningPeriodCount,
                    noonPeriodCount = compatible.config.noonPeriodCount,
                    afternoonPeriodCount = compatible.config.afternoonPeriodCount,
                    eveningPeriodCount = compatible.config.eveningPeriodCount,
                    scheduleAdjustmentsJson = compatible.config.scheduleAdjustmentsJson,
                )
            } else {
                compatible.config
            }
            val importedConfig = configWithCountsFromPeriods(
                baseImportedConfig.withImportedCourseCardDefaults().withGlobalSettingsFrom(globalConfig),
                importedPeriods,
            )
            configDao.upsertConfig(normalizeConfigForSchedule(importedConfig, scheduleId))
            schemeEdits.replaceSchemesWithPeriods(scheduleId, importedConfig, importedPeriods, "导入作息", reuseIdentical = true)
            if (createNewSchedule || replaceNonCourseItems) {
                courseDao.deleteBySchedule(scheduleId)
            } else {
                // Default overwrite replaces only regular courses and preserves exams & personal to-dos.
                courseDao.deleteRegularCoursesBySchedule(scheduleId)
            }
            val importedCourses = courseEdits.normalizeImportedCoursesForSchedule(installImportedTimetables(scheduleId, compatible), scheduleId)
            val projected = projectCourseArrangements(importedCourses, importedConfig, importedPeriods)
            require(projected.none { it.timingReviewReason == null && it.arrangementProjection?.reviewReason != null }) {
                "导入课程时间不完整，请核对节次和作息"
            }
            courseDao.insertCourses(importedCourses)
            if (!createNewSchedule) schemeEdits.retireUnusedCombo(globalConfig.activeTimetableComboId)
            scheduleId
        }
    }

    private suspend fun installImportedTimetables(scheduleId: Int, draft: ImportDraft): List<CourseEntity> {
        suspend fun save(table: ImportedTimetable): Long {
            val counts = inferPeriodCounts(table.periods)
            val id = periodSchemeDao.upsertScheme(PeriodSchemeEntity(scheduleId = 0, name = table.name,
                publicId = UUID.randomUUID().toString(), classDurationMinutes = table.classDuration,
                breakDurationMinutes = table.breakDuration, morningPeriodCount = counts.morning,
                noonPeriodCount = counts.noon, afternoonPeriodCount = counts.afternoon, eveningPeriodCount = counts.evening))
            periodSchemeDao.upsertTimes(table.periods.map { PeriodSchemeTimeEntity(id,it.periodIndex,it.startTime,it.endTime,it.alias) })
            return id
        }
        val config = requireNotNull(configDao.getConfig(scheduleId))
        val customCourses = draft.withCustomCourseTimetables(queries.readTimetableCatalog()).courses
        val dateTables = draft.timetablePlan.dateTimetables
        val comboId = if (dateTables.isEmpty()) null else {
            val id = timetableDao.putCombo(TimetableComboEntity(
                name = draft.timetablePlan.comboName ?: "导入的组合作息", baseSchemeId = requireNotNull(config.activePeriodSchemeId)))
            timetableDao.putRules(dateTables.mapIndexed { index, table ->
                TimetableDateRuleEntity(id,index,save(table),requireNotNull(table.startDate),requireNotNull(table.endDate))
            })
            id
        }
        configDao.upsertConfig(config.copy(activeTimetableComboId = comboId))
        return customCourses
    }

    /** Review is guarded in the same transaction as the write; unchanged rows keep their IDs. */
    internal suspend fun applyReviewedRefresh(
        scheduleId: Int,
        before: List<RefreshCourse>,
        timingKey: String,
        selected: List<RefreshCourse>,
        term: RefreshTerm?,
        reviewId: String,
        allowRemovals: Boolean = true,
    ): Boolean = database.withTransaction {
        val receipts = database.commitReceiptDao()
        if (receipts.lastCommit(LocalCommitReceipt.REFRESH_REVIEW) == reviewId) return@withTransaction false
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "自动刷新绑定的课表已不存在" }
        val config = requireNotNull(configDao.getConfig(scheduleId)) { "课表配置已不存在" }
        val periods = configDao.getPeriods(scheduleId)
        val current = courseDao.getCourses(scheduleId).filter { it.itemType == CourseItemType.COURSE }
        val catalog = queries.readTimetableCatalog()
        if (current.map(RefreshCourse::from).sortedBy { it.id } !=
            before.sortedBy { it.id } ||
            refreshTimingKey(config, periods, catalog) != timingKey) {
            throw ScheduleRefreshStaleException()
        }
        val previous = current.associateBy { it.id }
        val retainedIds = mutableSetOf<Long>()
        for (row in selected) {
            if (row.id == 0L) continue
            require(row.id in previous && retainedIds.add(row.id)) { "课表差异选择已失效" }
        }
        val updatedConfig = if (term == null) config else config.copy(totalWeeks = term.totalWeeks,
            currentWeek = config.currentWeek.coerceIn(1, term.totalWeeks), termStartDate = term.startDate)
        if (!allowRemovals) {
            require(retainedIds.containsAll(previous.keys)) { "课表解析不完整，已禁止据此删除课程" }
            require(updatedConfig.totalWeeks >= config.totalWeeks) { "课表解析不完整，已禁止据此缩短学期周数" }
            val selectedById = selected.filter { it.id != 0L }.associateBy { it.id }
            val newSplits = selected.filter { it.id == 0L }
            for (prev in before) {
                val kept = selectedById[prev.id] ?: continue
                val beforeWeeks = prev.effectiveWeeks().toSet()
                val coveredWeeks = buildSet {
                    addAll(kept.effectiveWeeks())
                    newSplits.filter {
                        it.name.trim() == prev.name.trim() && it.weekday == prev.weekday
                    }.forEach { addAll(it.effectiveWeeks()) }
                }
                require(coveredWeeks.containsAll(beforeWeeks)) { "课表解析不完整，已禁止据此缩短课程周次" }
            }
        }
        val changed = selected.map { it.entity(scheduleId) }.filter { it.id == 0L || it != previous[it.id] }
        if (changed.isNotEmpty()) {
            changed.forEach { validateRefreshedCourse(it, updatedConfig, periods, catalog) }
        }
        current.filterNot { it.id in retainedIds }.forEach { courseDao.deleteCourse(it.id) }
        courseDao.insertCourses(changed)
        if (updatedConfig != config) configDao.upsertConfig(updatedConfig)
        receipts.record(LocalCommitReceipt(LocalCommitReceipt.REFRESH_REVIEW, reviewId))
        true
    }
}
