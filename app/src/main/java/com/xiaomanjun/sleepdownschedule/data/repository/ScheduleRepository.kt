package com.xiaomanjun.sleepdownschedule.data.repository

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanRejectedException
import com.xiaomanjun.sleepdownschedule.domain.agent.prepareAgentCoursePlan
import com.xiaomanjun.sleepdownschedule.domain.agent.verifyAgentPlan
import com.xiaomanjun.sleepdownschedule.domain.course.conflictsWith
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseAlignmentImpact
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRoutines
import com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.editTimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.preserveTimingForAutoRefresh
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangements
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCompatiblePeriodGrid
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCustomCourseTimetables
import com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode
import com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.withImportedCourseCardDefaults
import java.time.LocalDate

data class PeriodSchemeSwitchPreview(
    val config: ScheduleConfigEntity,
    val courses: List<CourseEntity>,
    val periods: List<PeriodEntity>,
    val target: PeriodSchemeDraft,
    val mode: PeriodAlignmentMode,
    val impact: CourseAlignmentImpact
)

class ScheduleRepository(private val database: AppDatabase) {
    private val queries = ScheduleQueries(database)
    private val schemeEdits = PeriodSchemeTransactions(database, queries)
    private val courseEdits = CourseTransactions(database, queries::activeScheduleId)
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()
    private val timetableDao = database.timetableDao()

    internal val scheduleProfiles = queries.scheduleProfiles
    val allSchedulesState = queries.allSchedulesState
    val state = queries.state

    suspend fun snapshot(): AppState = queries.snapshot()
    suspend fun activeSnapshot(): AppState = queries.activeSnapshot()
    suspend fun scheduleSnapshot(scheduleId: Int): AppState = queries.scheduleSnapshot(scheduleId)

    suspend fun previewPeriodSchemeSwitch(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX): PeriodSchemeSwitchPreview =
        schemeEdits.previewPeriodSchemeSwitch(scheduleId, schemeId, mode)

    suspend fun switchPeriodScheme(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX,
        expected: PeriodSchemeSwitchPreview? = null) =
        schemeEdits.switchPeriodScheme(scheduleId, schemeId, mode, expected)

    suspend fun loadPeriodSchemes(scheduleId: Int): SchedulePeriodSchemesDraft =
        schemeEdits.loadPeriodSchemes(scheduleId)

    internal suspend fun loadScheduleRoutines(scheduleId: Int): ScheduleRoutines =
        schemeEdits.loadScheduleRoutines(scheduleId)

    internal suspend fun saveScheduleRoutine(
        original: ScheduleRoutines,
        edited: PeriodTimelineSession,
        rules: List<TimetableDateRuleEntity>,
        copyTarget: ScheduleRoutines? = null,
    ): ScheduleRoutines =
        schemeEdits.saveScheduleRoutine(original, edited, rules, copyTarget)

    internal suspend fun deleteScheduleRoutine(original: ScheduleRoutines, schemeId: Long): ScheduleRoutines =
        schemeEdits.deleteScheduleRoutine(original, schemeId)

    internal suspend fun restoreMajorityBaseline(original: ScheduleRoutines): ScheduleRoutines =
        schemeEdits.restoreMajorityBaseline(original)

    suspend fun publicPeriodSchemes(): List<com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme> =
        schemeEdits.publicPeriodSchemes()

    suspend fun migrateLegacyPeriodSchemeLibrary(context: android.content.Context) =
        schemeEdits.migrateLegacyPeriodSchemeLibrary(context)

    internal suspend fun savePublicPeriodScheme(
        original: com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme?,
        edited: com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession,
        publicId: String
    ): com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme =
        schemeEdits.savePublicPeriodScheme(original, edited, publicId)

    suspend fun duplicatePublicPeriodScheme(publicId: String): com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme =
        schemeEdits.duplicatePublicPeriodScheme(publicId)

    suspend fun deletePublicPeriodScheme(publicId: String) =
        schemeEdits.deletePublicPeriodScheme(publicId)

    suspend fun saveScheduleDetail(
        config: ScheduleConfigEntity,
        draft: SchedulePeriodSchemesDraft,
        expectedCourses: List<CourseEntity>? = null,
        expectedPeriods: List<PeriodEntity>? = null
    ) =
        schemeEdits.saveScheduleDetail(config, draft, expectedCourses, expectedPeriods)

    suspend fun saveConfigForSchedule(scheduleId: Int, config: ScheduleConfigEntity, periods: List<PeriodEntity>) =
        schemeEdits.saveConfigForSchedule(scheduleId, config, periods)

    suspend fun saveDateTimetableRules(scheduleId: Int, expectedComboId: Long?,
        expectedRules: List<com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity>,
        rules: List<com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity>) =
        schemeEdits.saveDateTimetableRules(scheduleId, expectedComboId, expectedRules, rules)

    suspend fun ensureDefaults() {
        database.withTransaction {
            if (profileDao.getProfiles().isEmpty()) {
                profileDao.upsertProfile(ScheduleProfileEntity(id = 1, name = "\u9ED8\u8BA4\u8BFE\u8868", isActive = true))
            }
            if (profileDao.getActiveProfile() == null) {
                profileDao.getProfiles().firstOrNull()?.let { profileDao.activateProfile(it.id) }
            }
            profileDao.getProfiles().forEach { profile ->
                schemeEdits.ensureScheduleData(profile.id)
            }
        }
    }

    suspend fun addCourse(course: CourseEntity) =
        courseEdits.addCourse(course)

    suspend fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int? = null) =
        courseEdits.addCourses(courses, expectedScheduleId)

    suspend fun copyCourses(courses: List<CourseEntity>) =
        courseEdits.copyCourses(courses)

    suspend fun updateCourse(original: CourseEntity, course: CourseEntity) =
        courseEdits.updateCourse(original, course)

    suspend fun replaceCourseGroup(originals: List<CourseEntity>, replacements: List<CourseEntity>) =
        courseEdits.replaceCourseGroup(originals, replacements)

    suspend fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        courseEdits.updateCourseSingleWeek(original, edited, targetWeek)

    suspend fun updateCourseGroupSingleWeek(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int,
        destinationWeek: Int
    ) =
        courseEdits.updateCourseGroupSingleWeek(originals, edited, sourceWeek, destinationWeek)

    suspend fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        courseEdits.deleteCourseSingleWeek(course, targetWeek)

    suspend fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) =
        courseEdits.updateRelatedCourses(original, edited)

    suspend fun deleteCourse(course: CourseEntity) =
        courseEdits.deleteCourse(course)

    suspend fun deleteCourses(courses: List<CourseEntity>) =
        courseEdits.deleteCourses(courses)

    suspend fun deleteManagedCourses(
        scheduleId: Int,
        courses: List<CourseEntity>,
        retainedIds: Set<Long> = emptySet(),
    ) =
        courseEdits.deleteManagedCourses(scheduleId, courses, retainedIds)

    suspend fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int) =
        courseEdits.deleteCoursesSingleWeek(courses, targetWeek)

    suspend fun commitAgentSettingPlan(
        before: AppState,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        schemes: SchedulePeriodSchemesDraft?,
        name: String?,
        courseActions: List<AgentValidatedAction>
    ): Pair<AgentPlanExecutionResult, AppState> = database.withTransaction {
        val current = snapshot()
        require(current.config == before.config && current.periods == before.periods && current.courses == before.courses &&
            (name == null || current.schedules.single { it.id == current.config.id }.name ==
                before.schedules.single { it.id == before.config.id }.name)) {
            "课表在确认期间发生变化，请重新生成计划"
        }
        // The explicit plan owns course migrations. Temporarily detach its rows inside this same
        // transaction so detail COW cannot remap them a second time or reject a planned deletion.
        // Any later plan failure rolls the complete transaction back, including the public copy.
        if (courseActions.isNotEmpty()) courseDao.deleteBySchedule(config.id)
        schemes?.let { saveScheduleDetail(config, it) }
            ?: saveConfigForSchedule(config.id, config, periods)
        if (courseActions.isNotEmpty()) courseDao.insertCourses(current.courses.map { it.originalArrangement() })
        name?.let { renameSchedule(config.id, it) }
        val result = if (courseActions.isEmpty()) AgentPlanExecutionResult(true, null, true, "设置已保存")
            else executeAgentPlan(AgentPlan(courseActions)).also { check(it.success && it.verified) { it.message } }
        val stored = snapshot()
        val oldById = before.courses.associateBy { it.id }
        val indexes = stored.periods.map { it.periodIndex }.toSet()
        val previousIndexes = before.periods.map { it.periodIndex }.toSet()
        require(stored.courses.all { course ->
            val source = course.originalArrangement()
            val previous = oldById[course.id]?.originalArrangement()
            // A previously hidden lesson may remain hidden. Never introduce a new missing bell.
            (source.periods.isNotEmpty() || source.customTimeRangeOrNull() != null) &&
                source.periods.all { index ->
                    index in indexes || (index !in previousIndexes && previous?.periods?.contains(index) == true)
                } && course.weeks.all { it in 1..stored.config.totalWeeks }
        }) { "新设置会使课程周次或节次越界，请在同一计划中调整受影响课程" }
        val retained = stored.courses.filter { it.id in oldById }
        require(retained.indices.none { i -> (i+1 until retained.size).any { j ->
            retained[i].weeks.any { week -> retained[i].conflictsWith(retained[j],week,stored.periods) &&
                !oldById.getValue(retained[i].id).conflictsWith(oldById.getValue(retained[j].id),week,before.periods) }
        } }) { "新设置产生时间冲突，请在同一计划中调整课程" }
        result to stored
    }

    suspend fun restoreAgentSettingPlan(
        expected: AppState, before: AppState, schemes: SchedulePeriodSchemesDraft, name: String?
    ) = database.withTransaction {
        val current = snapshot()
        require(current.config == expected.config && current.periods == expected.periods && current.courses == expected.courses &&
            (name == null || current.schedules.single { it.id == current.config.id }.name ==
                expected.schedules.single { it.id == expected.config.id }.name)) {
            "课表已有后续修改，无法覆盖撤销"
        }
        // Undo re-selects the previous public identity; it never rewrites that shared record.
        courseDao.deleteBySchedule(before.config.id)
        saveScheduleDetail(before.config, schemes.copy(topologyOperations = emptyList(),
            originalActiveSchemeId = current.config.activePeriodSchemeId))
        courseDao.insertCourses(before.courses.map { it.originalArrangement() })
        name?.let { renameSchedule(before.config.id, it) }
    }

    suspend fun executeAgentPlan(plan: AgentPlan): AgentPlanExecutionResult {
        return runCatching {
            database.withTransaction {
                val scheduleId = queries.activeScheduleId()
                val before = courseDao.getCourses(scheduleId)
                val config = configDao.getConfig(scheduleId) ?: error("课表配置不存在")
                val periodDefinitions = configDao.getPeriods(scheduleId)
                val prepared = prepareAgentCoursePlan(plan, scheduleId, before, config, periodDefinitions)
                prepared.replacements.forEach { (id, fragments) ->
                    if (fragments.isEmpty()) courseDao.deleteCourse(id)
                    else {
                        // Fragment clocks were prepared against their logical source selection.
                        // Reuse the physical ID only after normalization, so retained lessons are
                        // not mistaken for an explicit edit of the old whole-course arrangement.
                        val normalized = courseEdits.normalizeCoursesForSchedule(fragments.map { it.copy(id = 0) },
                            scheduleId, periodDefinitions)
                        courseDao.updateCourse(normalized.first().copy(id = id))
                        normalized.drop(1).forEach { fragment ->
                            courseDao.insertCourse(fragment)
                        }
                    }
                }
                prepared.additions.forEach { course ->
                    courseDao.insertCourse(courseEdits.normalizeCoursesForSchedule(listOf(course.copy(id = 0)), scheduleId, periodDefinitions).single())
                }
                courseEdits.mergeCompatibleCourseFragments(scheduleId)
                val after = courseDao.getCourses(scheduleId)
                if (!verifyAgentPlan(after, plan, before, periodDefinitions)) {
                    throw AgentPlanRejectedException("数据库写入后的真实状态与操作计划不一致")
                }
                AgentPlanExecutionResult(
                    success = true,
                    preview = prepared.preview,
                    verified = true,
                    message = "操作已完成并验证"
                )
            }
        }.getOrElse { error ->
            AgentPlanExecutionResult(
                success = false,
                preview = null,
                verified = false,
                message = error.message ?: "操作失败，所有修改已回滚"
            )
        }
    }

    suspend fun importDraft(draft: ImportDraft, createNewSchedule: Boolean = false, expectedScheduleId: Int): Int {
        val compatible = com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeImportMajorityBaseline(
            draft.withCompatiblePeriodGrid(),
            requireZeroBaselineFollowers = true,
        )
        return database.withTransaction {
            val oldActiveId = queries.activeScheduleId()
            require(createNewSchedule || oldActiveId == expectedScheduleId) { "当前课表已切换，请重新确认导入目标" }
            val globalConfig = configDao.getConfig(oldActiveId) ?: defaultConfig(oldActiveId)
            val scheduleId = if (createNewSchedule) {
                profileDao.upsertProfile(ScheduleProfileEntity(name = "\u5BFC\u5165\u8BFE\u8868", isActive = false)).toInt().also {
                    profileDao.activateProfile(it)
                }
            } else {
                oldActiveId
            }
            val importedPeriods = normalizePeriodsForSchedule(compatible.periods, scheduleId)
            val importedConfig = configWithCountsFromPeriods(
                compatible.config.withImportedCourseCardDefaults().withGlobalSettingsFrom(globalConfig), importedPeriods)
            configDao.upsertConfig(normalizeConfigForSchedule(importedConfig, scheduleId))
            schemeEdits.replaceSchemesWithPeriods(scheduleId, importedConfig, importedPeriods, "导入作息", reuseIdentical = true)
            courseDao.deleteBySchedule(scheduleId)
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
        suspend fun save(table: com.xiaomanjun.sleepdownschedule.model.ImportedTimetable): Long {
            val counts = com.xiaomanjun.sleepdownschedule.domain.schedule.inferPeriodCounts(table.periods)
            val id = periodSchemeDao.upsertScheme(PeriodSchemeEntity(scheduleId = 0, name = table.name,
                publicId = java.util.UUID.randomUUID().toString(), classDurationMinutes = table.classDuration,
                breakDurationMinutes = table.breakDuration, morningPeriodCount = counts.morning,
                noonPeriodCount = counts.noon, afternoonPeriodCount = counts.afternoon, eveningPeriodCount = counts.evening))
            periodSchemeDao.upsertTimes(table.periods.map { PeriodSchemeTimeEntity(id,it.periodIndex,it.startTime,it.endTime,it.alias) })
            return id
        }
        val config = requireNotNull(configDao.getConfig(scheduleId))
        val customCourses = draft.withCustomCourseTimetables(queries.readTimetableCatalog()).courses
        val dateTables = draft.timetablePlan.dateTimetables
        val comboId = if (dateTables.isEmpty()) null else {
            val id = timetableDao.putCombo(com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity(
                name = draft.timetablePlan.comboName ?: "导入的组合作息", baseSchemeId = requireNotNull(config.activePeriodSchemeId)))
            timetableDao.putRules(dateTables.mapIndexed { index, table ->
                com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity(id,index,save(table),requireNotNull(table.startDate),requireNotNull(table.endDate))
            })
            id
        }
        configDao.upsertConfig(config.copy(activeTimetableComboId = comboId))
        return customCourses
    }

    /** Replaces one explicitly bound schedule without changing which schedule is active. */
    suspend fun importDraftForSchedule(scheduleId: Int, draft: ImportDraft) {
        database.withTransaction {
            require(profileDao.getProfiles().any { it.id == scheduleId }) { "自动刷新绑定的课表已不存在" }
            val currentConfig = configDao.getConfig(scheduleId) ?: error("自动刷新绑定的课表配置已不存在")
            val currentPeriods = configDao.getPeriods(scheduleId)
            val refreshed = preserveTimingForAutoRefresh(currentConfig, currentPeriods, draft)
            val activeId = queries.activeScheduleId()
            val globalConfig = configDao.getConfig(activeId)
                ?: currentConfig
            configDao.upsertConfig(normalizeConfigForSchedule(
                refreshed.config.withGlobalSettingsFrom(globalConfig), scheduleId
            ))
            courseDao.deleteBySchedule(scheduleId)
            val importedCourses = courseEdits.normalizeImportedCoursesForSchedule(installImportedTimetables(scheduleId, refreshed), scheduleId)
            projectCourseArrangements(importedCourses, refreshed.config, currentPeriods)
            courseDao.insertCourses(importedCourses)
        }
    }

    /** Review is guarded in the same transaction as the write; unchanged rows keep their IDs. */
    internal suspend fun applyReviewedRefresh(
        scheduleId: Int,
        before: List<com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse>,
        timingKey: String,
        selected: List<com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse>,
        term: com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshTerm?,
        reviewId: String
    ): Boolean = database.withTransaction {
        val receipts = database.commitReceiptDao()
        if (receipts.lastCommit(LocalCommitReceipt.REFRESH_REVIEW) == reviewId) return@withTransaction false
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "自动刷新绑定的课表已不存在" }
        val config = requireNotNull(configDao.getConfig(scheduleId)) { "课表配置已不存在" }
        val periods = configDao.getPeriods(scheduleId)
        val current = courseDao.getCourses(scheduleId)
        if (current.map(com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse::from).sortedBy { it.id } !=
            before.sortedBy { it.id } ||
            com.xiaomanjun.sleepdownschedule.domain.schedule.refreshTimingKey(config, periods) != timingKey) {
            throw com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRefreshStaleException()
        }
        val knownIds = current.map { it.id }.toSet()
        require(selected.all { it.id == 0L || it.id in knownIds }) { "课表差异选择已失效" }
        val updatedConfig = if (term == null) config else config.copy(totalWeeks = term.totalWeeks,
            currentWeek = config.currentWeek.coerceIn(1, term.totalWeeks), termStartDate = term.startDate)
        val rows = selected.map { it.entity(scheduleId) }
        projectCourseArrangements(rows, updatedConfig, periods)
        val retainedIds = rows.map { it.id }.toSet()
        current.filterNot { it.id in retainedIds }.forEach { courseDao.deleteCourse(it.id) }
        val previous = current.associateBy { it.id }
        courseDao.insertCourses(rows.filter { it.id == 0L || it != previous[it.id] })
        if (updatedConfig != config) configDao.upsertConfig(updatedConfig)
        receipts.record(LocalCommitReceipt(LocalCommitReceipt.REFRESH_REVIEW, reviewId))
        true
    }

    suspend fun saveConfig(config: ScheduleConfigEntity, periods: List<PeriodEntity>) {
        val scheduleId = queries.activeScheduleId()
        saveConfigForSchedule(scheduleId, config, periods)
    }

    suspend fun saveScheduleAdjustments(scheduleId: Int, original: String, updated: String) = database.withTransaction {
        val current = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在，请重新打开调休安排" }
        fun canonical(value: String) = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments(
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(value))
        require(canonical(current.scheduleAdjustmentsJson) == canonical(original)) {
            "调休安排已有其他修改，请重新打开后编辑"
        }
        configDao.upsertConfig(current.copy(scheduleAdjustmentsJson = canonical(updated)))
    }

    suspend fun saveTimeSlotCourse(
        scheduleId: Int,
        original: com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse?,
        updated: com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse?
    ) = database.withTransaction {
        val current = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在，请重新打开" }
        val periods = configDao.getPeriods(scheduleId)
        val resolved = updated?.let {
            if (it.periodIndices.isNotEmpty() && it.customPeriodTimes.isNullOrBlank()) {
                require(periods.map { period -> period.periodIndex }.containsAll(it.periodIndices)) {
                    "所选节次已变化，请重新选择时间段"
                }
            }
            com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedTimeSlotCourse(it, periods)
        }
        val courses = com.xiaomanjun.sleepdownschedule.domain.schedule.editTimeSlotCourse(
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeTimeSlotCourses(current.timeSlotCoursesJson),
            original, resolved
        )
        if (resolved != null) {
            require(resolved.afterPeriod in com.xiaomanjun.sleepdownschedule.domain.schedule.allowedTimeSlotAnchors(
                resolved.startTime, resolved.endTime, periods
            )) { "所选时间段与作息位置不匹配，请重新选择时间段" }
        }
        configDao.upsertConfig(current.copy(
            timeSlotCoursesJson = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeTimeSlotCourses(courses)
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
        val scheduleId = updated.id
        database.withTransaction {
            val current = configDao.getConfig(scheduleId) ?: return@withTransaction
            val merged = current.withChangesFrom(original, updated)
            saveConfigForSchedule(scheduleId, merged, configDao.getPeriods(scheduleId))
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

    suspend fun createSchedule(name: String, publicSchemeId: Long? = null): Int {
        return database.withTransaction {
            val globalConfig = configDao.getConfig() ?: defaultConfig(queries.activeScheduleId())
            val id = profileDao.upsertProfile(ScheduleProfileEntity(name = name, isActive = false)).toInt()
            val config = normalizeConfigForSchedule(defaultConfig(id).withGlobalSettingsFrom(globalConfig), id)
            configDao.upsertConfig(config)
            if (publicSchemeId != null) {
                val selected = periodSchemeDao.getScheme(publicSchemeId) ?: error("作息方案不存在")
                schemeEdits.bindPublicScheme(id, selected, periodSchemeDao.getTimes(selected.id))
            } else {
                val periods = defaultPeriods(id)
                schemeEdits.replaceSchemesWithPeriods(id, config, periods, "默认作息")
            }
            id
        }
    }

    internal suspend fun createNewTerm(
        original: ScheduleConfigEntity,
        draft: ScheduleConfigEntity,
        startDate: LocalDate,
    ): Int = database.withTransaction {
        require(original.id == draft.id) { "课表设置已变化，请重新打开" }
        require(draft.totalWeeks in 1..60) { "总周数必须在 1 到 60 之间" }
        val profiles = profileDao.getProfiles()
        val origin = profiles.firstOrNull { it.id == original.id } ?: error("来源课表已不存在")
        val source = schemeEdits.loadScheduleRoutines(origin.id)

        val usedNames = profiles.mapTo(hashSetOf()) { it.name }
        val stem = "${origin.name} · 新学期"
        val name = (1..(usedNames.size + 1)).asSequence()
            .map { number -> if (number == 1) stem else "$stem $number" }
            .first { it !in usedNames }
        val id = profileDao.upsertProfile(ScheduleProfileEntity(name = name)).toInt()
        val copiedConfig = source.config.withChangesFrom(original, draft).copy(
            id = id,
            currentWeek = 1,
            autoCurrentWeek = true,
            termStartDate = startDate.toString(),
            timeSlotCoursesJson = "",
            activePeriodSchemeId = null,
            activeTimetableComboId = null,
        )
        val config = normalizeConfigForSchedule(copiedConfig, id)
        configDao.upsertConfig(config)
        schemeEdits.copyTermRoutines(source, config)
        activateSchedule(id)
        id
    }

    suspend fun activateSchedule(scheduleId: Int) {
        database.withTransaction {
            require(profileDao.getProfiles().any { it.id == scheduleId }) { "目标课表已不存在" }
            val oldActiveId = queries.activeScheduleId()
            val globalConfig = configDao.getConfig(oldActiveId) ?: defaultConfig(oldActiveId)
            schemeEdits.ensureScheduleData(scheduleId)
            val targetConfig = configDao.getConfig(scheduleId)
                ?: error("课表配置恢复失败：$scheduleId")
            profileDao.activateProfile(scheduleId)
            configDao.upsertConfig(targetConfig.withGlobalSettingsFrom(globalConfig).copy(id = scheduleId))
        }
    }

    suspend fun renameSchedule(scheduleId: Int, name: String) {
        profileDao.renameProfile(scheduleId, name.ifBlank { "\u672A\u547D\u540D\u8BFE\u8868" })
    }

    suspend fun deleteSchedule(scheduleId: Int) {
        database.withTransaction {
            val profiles = profileDao.getProfiles()
            require(profiles.size > 1) { "至少需要保留一个课表" }
            require(profiles.any { it.id == scheduleId }) { "目标课表已不存在" }
            val oldComboId = configDao.getConfig(scheduleId)?.activeTimetableComboId
            profileDao.deleteProfile(scheduleId)
            courseDao.deleteBySchedule(scheduleId)
            configDao.deleteConfig(scheduleId)
            schemeEdits.retireUnusedCombo(oldComboId)
            val remaining = profiles.filterNot { it.id == scheduleId }
            if (profiles.any { it.id == scheduleId && it.isActive }) {
                remaining.firstOrNull()?.let { profileDao.activateProfile(it.id) }
            }
        }
    }
}
