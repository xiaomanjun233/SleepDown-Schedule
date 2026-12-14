package com.xiaomanjun.sleepdownschedule.data.repository
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCompatiblePeriodGrid
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCustomCourseTimetables

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanRejectedException
import com.xiaomanjun.sleepdownschedule.domain.agent.prepareAgentCoursePlan
import com.xiaomanjun.sleepdownschedule.domain.agent.verifyAgentPlan
import com.xiaomanjun.sleepdownschedule.domain.course.conflictsWith
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseAlignmentImpact
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRoutines
import com.xiaomanjun.sleepdownschedule.domain.schedule.alignedRoutineTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasSamePeriodTopology
import com.xiaomanjun.sleepdownschedule.domain.schedule.mapCoursesForRoutineCopy
import com.xiaomanjun.sleepdownschedule.domain.schedule.materializeForTimeline
import com.xiaomanjun.sleepdownschedule.domain.schedule.arrangementForWrite
import com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasNetPeriodTopologyChange
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasSameContent
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.previewCourseAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.previewPeriodCourseMapping
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangements
import com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig
import com.xiaomanjun.sleepdownschedule.domain.schedule.withEffectiveCourseArrangements
import com.xiaomanjun.sleepdownschedule.domain.schedule.timingPreviewState
import com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.editTimeSlotCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeTimeSlotCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveCourseOccurrence
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeSegments
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode
import com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.model.courseNameGroupKey
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.model.withImportedCourseCardDefaults
import java.time.LocalDate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

private data class MultiScheduleSnapshot(
    val courses: List<CourseEntity>,
    val allCourses: List<CourseEntity>,
    val schedules: List<ScheduleProfileEntity>,
    val allConfigs: List<ScheduleConfigEntity>,
    val allPeriods: List<PeriodEntity>
)

data class PeriodSchemeSwitchPreview(
    val config: ScheduleConfigEntity,
    val courses: List<CourseEntity>,
    val periods: List<PeriodEntity>,
    val target: PeriodSchemeDraft,
    val mode: PeriodAlignmentMode,
    val impact: CourseAlignmentImpact
)

class ScheduleRepository(private val database: AppDatabase) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()
    private val timetableDao = database.timetableDao()
    private val timetableCatalog = combine(timetableDao.observeSchemes(), timetableDao.observeTimes(),
        timetableDao.observeCombos(), timetableDao.observeRules()) { schemes, times, combos, rules ->
        com.xiaomanjun.sleepdownschedule.model.TimetableCatalog(schemes, times, combos, rules)
    }
    private suspend fun readTimetableCatalog() = com.xiaomanjun.sleepdownschedule.model.TimetableCatalog(
        periodSchemeDao.getAllSchemes(), periodSchemeDao.getAllTimes(), timetableDao.getCombos(), timetableDao.getRules())

    suspend fun previewPeriodSchemeSwitch(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX): PeriodSchemeSwitchPreview = database.withTransaction {
        val config = configDao.getConfig(scheduleId) ?: error("课表不存在")
        val target = periodSchemeDao.getScheme(schemeId) ?: error("作息方案不存在")
        val draft = readSchemeDraft(target)
        require(draft.times.isNotEmpty()) { "作息方案没有节次时间" }
        validateResolvedPeriodTimes(draft.times)?.let { throw IllegalArgumentException(it) }
        val courses = courseDao.getCourses(scheduleId)
        val periods = configDao.getPeriods(scheduleId)
        val nextConfig = schemeConfig(config, target).copy(periodAlignmentMode = PeriodAlignmentMode.INDEX,activeTimetableComboId=null)
        PeriodSchemeSwitchPreview(config, courses, periods, draft, mode,
            previewCourseAlignment(courses, config, periods, nextConfig,
                draft.times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, scheduleId, it.alias) },readTimetableCatalog()))
    }

    suspend fun switchPeriodScheme(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX,
        expected: PeriodSchemeSwitchPreview? = null) = database.withTransaction {
        val preview = previewPeriodSchemeSwitch(scheduleId, schemeId, mode)
        require(expected == null || (preview.config == expected.config && preview.courses == expected.courses &&
            preview.periods == expected.periods && preview.target == expected.target && mode == expected.mode)) {
            "课程或作息已有变化，请重新确认切换"
        }
        if (preview.config.activePeriodSchemeId == schemeId && preview.config.periodAlignmentMode == PeriodAlignmentMode.INDEX && preview.config.activeTimetableComboId==null) return@withTransaction
        bindPublicScheme(scheduleId, preview.target.scheme, preview.target.times,
            preview.config.copy(periodAlignmentMode = PeriodAlignmentMode.INDEX,activeTimetableComboId=null))
        retireUnusedCombo(preview.config.activeTimetableComboId)
    }

    private suspend fun duplicatePublicSchemeRecord(schemeId: Long, name: String? = null): Long =
        database.withTransaction {
            val source = periodSchemeDao.getScheme(schemeId) ?: error("作息方案不存在")
            val newId = periodSchemeDao.upsertScheme(source.copy(id = 0, scheduleId = 0, isActive = false,
                publicId = java.util.UUID.randomUUID().toString(),
                name = name?.trim().orEmpty().ifBlank { "${source.name.take(57)} 副本" }))
            periodSchemeDao.upsertTimes(periodSchemeDao.getTimes(source.id).map { it.copy(schemeId = newId) })
            newId
        }

    suspend fun loadPeriodSchemes(scheduleId: Int): SchedulePeriodSchemesDraft = database.withTransaction {
        ensureScheduleData(scheduleId)
        val scheme = periodSchemeDao.getActiveScheme(scheduleId) ?: error("课表未选择作息")
        val draft = readSchemeDraft(scheme)
        SchedulePeriodSchemesDraft(listOf(draft), scheme.id, originalSchemes = listOf(draft),
            expectedUsages = schemeUsages(scheme.id), originalActiveSchemeId = scheme.id)
    }

    private suspend fun readSchemeDraft(scheme: PeriodSchemeEntity) = PeriodSchemeDraft(
        scheme, periodSchemeDao.getTimes(scheme.id), decodeSpecialBreaks(scheme.specialBreaksJson),
        decodeOverrides(scheme.overridesJson))

    internal suspend fun loadScheduleRoutines(scheduleId: Int): ScheduleRoutines = database.withTransaction {
        ensureScheduleData(scheduleId)
        readScheduleRoutines(scheduleId)
    }

    private suspend fun readScheduleRoutines(scheduleId: Int): ScheduleRoutines {
        val config = configDao.getConfig(scheduleId) ?: error("课表已不存在")
        val gridId = requireNotNull(config.activePeriodSchemeId) { "课表缺少基准作息" }
        val combo = config.activeTimetableComboId?.let { id ->
            timetableDao.getCombos().firstOrNull { it.id == id } ?: error("课表的日期作息已不存在")
        }
        val rules = if (combo == null) emptyList() else timetableDao.getRules().filter { it.comboId == combo.id }
        val ids = (listOfNotNull(gridId, combo?.baseSchemeId) + rules.map { it.schemeId }).distinct()
        val schemes = ids.map { id ->
            readSchemeDraft(periodSchemeDao.getScheme(id) ?: error("课表引用的作息已不存在"))
        }
        return ScheduleRoutines(config, combo, rules, schemes, courseDao.getCourses(scheduleId).sortedBy { it.id })
    }

    internal suspend fun saveScheduleRoutine(
        original: ScheduleRoutines,
        edited: PeriodTimelineSession,
        rules: List<TimetableDateRuleEntity>,
        copyTarget: ScheduleRoutines? = null,
    ): ScheduleRoutines = database.withTransaction {
        val source = checkScheduleRoutines(original)
        val target = copyTarget?.let { checkScheduleRoutines(it) } ?: source
        val copying = source.config.id != target.config.id
        val editedById = edited.draft.schemes.associateBy { it.scheme.id }
        val originalIds = source.schemes.map { it.scheme.id }.toSet()
        require(editedById.keys.containsAll(originalIds)) { "作息列表已有变化，请重新打开" }
        val addedIds = editedById.keys - originalIds
        val addedId = addedIds.singleOrNull()
        require(addedIds.isEmpty() || !copying && addedId != null && addedId < 0 &&
            addedId == edited.draft.activeSchemeId) { "新作息无效，请重新添加" }
        val ruleLinks = source.rules.map { it.position to it.schemeId } +
            listOfNotNull(addedId?.let { source.rules.size to it })
        require(rules.map { it.position to it.schemeId } == ruleLinks) { "日期安排已变化，请重新打开作息" }
        if (addedId != null) require(rules.size <= 24) { "最多支持 24 条日期安排" }
        rules.forEachIndexed { index, rule ->
            require(rule == source.rules.getOrNull(index) || rules.none {
                it.position != rule.position && it.startDate == rule.startDate && it.endDate == rule.endDate
            }) { "该日期范围已有作息，请调整生效日期" }
        }

        val structureChanged = !source.config.hasSamePeriodTopology(edited.config) ||
            hasNetPeriodTopologyChange(source.grid.times.size, edited.draft.topologyOperations)
        require(!structureChanged || source.canChangeStructure) {
            "此课表含不连续的原始节次，只能调整已存在节次的时间"
        }
        val openingId = edited.draft.activeSchemeId.takeUnless { it == addedId } ?: source.regularId
        val opening = source.timeline(openingId)
        val originalById = opening.draft.schemes.associateBy { it.scheme.id }
        val updatedDrafts = source.schemes.map { raw ->
            val id = raw.scheme.id
            val before = originalById.getValue(id).materializeForTimeline(opening.config)
            val editedDraft = editedById.getValue(id).materializeForTimeline(edited.config)
            val after = if (editedDraft.scheme.name == before.scheme.name) editedDraft
                else editedDraft.withValidatedName()
            when {
                !structureChanged && before == after -> raw
                !structureChanged && before.copy(scheme = before.scheme.copy(name = after.scheme.name)) == after ->
                    raw.copy(scheme = raw.scheme.copy(name = after.scheme.name))
                else -> {
                    // Retain unedited sparse overrides and their original fallback behavior.
                    val times = if (structureChanged || id == source.gridId || id == source.regularId) after.times
                    else {
                        val old = before.times.associateBy { it.periodIndex }
                        val changed = after.times.filter { it != old[it.periodIndex] }
                        (raw.times.associateBy { it.periodIndex } + changed.associateBy { it.periodIndex })
                            .values.sortedBy { it.periodIndex }
                    }
                    after.withRoutineCounts(edited.config).copy(times = times)
                }
            }
        } + listOfNotNull(addedId?.let {
            editedById.getValue(it).materializeForTimeline(edited.config).withValidatedName().withRoutineCounts(edited.config)
        })
        val proposed = source.copy(config = edited.config, rules = rules, schemes = updatedDrafts)
        validateRoutineBindings(proposed.grid, proposed.regular, rules, updatedDrafts)
        val mapped = when {
            copying -> mapCoursesForRoutineCopy(target, proposed)
            structureChanged -> coursesAfterSchemeEdit(target.courses, target.config, edited.config, target.gridPeriods(),
                proposed.grid.times, edited.draft.topologyOperations)
            else -> target.courses
        }

        val storedById = source.schemes.associateBy { it.scheme.id }
        val replacements = updatedDrafts.associate { draft ->
            val id = draft.scheme.id
            id to if (!copying && draft == storedById[id]) draft else insertRoutineCopy(draft)
        }
        val grid = replacements.getValue(source.gridId)
        val regular = replacements.getValue(source.regularId)
        val updatedRules = rules.map { rule -> rule.copy(schemeId = replacements.getValue(rule.schemeId).scheme.id) }
        if (mapped != target.courses) courseDao.insertCourses(mapped)
        saveRoutineBindings(target.config, grid, regular.scheme.id, updatedRules, source.combo?.name)
    }

    private fun PeriodSchemeDraft.withValidatedName(): PeriodSchemeDraft {
        val name = scheme.name.trim()
        require(name.isNotEmpty() && name.length <= 60) { "作息名称须为 1 至 60 个字符" }
        return copy(scheme = scheme.copy(name = name))
    }

    private fun PeriodSchemeDraft.withRoutineCounts(config: ScheduleConfigEntity): PeriodSchemeDraft =
        copy(scheme = scheme.copy(
            morningPeriodCount = config.morningPeriodCount,
            noonPeriodCount = config.noonPeriodCount,
            afternoonPeriodCount = config.afternoonPeriodCount,
            eveningPeriodCount = config.eveningPeriodCount,
        ))

    internal suspend fun deleteScheduleRoutine(original: ScheduleRoutines, schemeId: Long): ScheduleRoutines =
        database.withTransaction {
            val current = checkScheduleRoutines(original)
            require(schemeId != current.regularId && schemeId != current.gridId) { "请保留课表的常规作息" }
            require(current.rules.any { it.schemeId == schemeId }) { "这套作息已从课表移除" }
            saveRoutineBindings(current.config, current.grid, current.regularId,
                current.rules.filterNot { it.schemeId == schemeId }, current.combo?.name)
        }

    internal suspend fun restoreMajorityBaseline(original: ScheduleRoutines): ScheduleRoutines =
        database.withTransaction {
            val current = checkScheduleRoutines(original)
            val baseline = current.regular.times.map {
                PeriodEntity(it.periodIndex, it.startTime, it.endTime, current.config.id, it.alias)
            }
            val proposal = requireNotNull(
                com.xiaomanjun.sleepdownschedule.domain.schedule.proposeMajorityPeriodBaseline(
                    courses = current.courses,
                    baselinePeriods = baseline,
                    scheduleId = current.config.id,
                )
            ) { "当前课表无需整理基准作息" }
            val updatedConfig = configWithCountsFromPeriods(current.config, proposal.periods)
            val newTimes = proposal.periods.map {
                PeriodSchemeTimeEntity(current.regularId, it.periodIndex, it.startTime, it.endTime, it.alias)
            }
            val updatedRegularDraft = current.regular
                .copy(times = newTimes)
                .withRoutineCounts(updatedConfig)
            val updatedRegular = insertRoutineCopy(updatedRegularDraft)
            val updatedGrid = if (current.gridId == current.regularId) updatedRegular else current.grid
            val updatedSchemes = current.schemes.map { draft ->
                when (draft.scheme.id) {
                    current.regularId -> updatedRegular
                    current.gridId -> updatedGrid
                    else -> draft
                }
            }
            validateRoutineBindings(updatedGrid, updatedRegular, current.rules, updatedSchemes)
            if (proposal.courses != current.courses) courseDao.insertCourses(proposal.courses)
            saveRoutineBindings(updatedConfig, updatedGrid, updatedRegular.scheme.id, current.rules, current.combo?.name)
        }

    private suspend fun checkScheduleRoutines(expected: ScheduleRoutines): ScheduleRoutines {
        val current = readScheduleRoutines(expected.config.id)
        require(current == expected) { "课表或作息已有变化，请重新打开后确认" }
        return current
    }

    private suspend fun insertRoutineCopy(draft: PeriodSchemeDraft): PeriodSchemeDraft {
        val scheme = draft.scheme.copy(id = 0, scheduleId = 0, isActive = false,
            publicId = java.util.UUID.randomUUID().toString(),
            specialBreaksJson = encodeSpecialBreaks(draft.specialBreaks),
            overridesJson = encodeOverrides(draft.overriddenPeriods))
        val id = periodSchemeDao.upsertScheme(scheme)
        val times = draft.times.map { it.copy(schemeId = id) }
        periodSchemeDao.upsertTimes(times)
        return draft.copy(scheme = scheme.copy(id = id), times = times)
    }

    private fun validateRoutineBindings(
        grid: PeriodSchemeDraft,
        regular: PeriodSchemeDraft,
        rules: List<TimetableDateRuleEntity>,
        schemes: Collection<PeriodSchemeDraft>,
    ) {
        require(grid.times.isNotEmpty() && regular.times.isNotEmpty()) { "常规作息缺少节次时间" }
        validateResolvedPeriodTimes(grid.times)?.let { error(it) }
        validateResolvedPeriodTimes(regular.times)?.let { error(it) }
        val byId = schemes.associateBy { it.scheme.id }
        for (rule in rules) {
            require(LocalDate.parse(rule.startDate) <= LocalDate.parse(rule.endDate)) { "结束日期不能早于开始日期" }
            val alternate = byId.getValue(rule.schemeId)
            require(alternate.times.isNotEmpty()) { "“${alternate.scheme.name}”缺少节次时间" }
            validateResolvedPeriodTimes(alignedRoutineTimes(regular.times, alternate.times))?.let {
                error("“${alternate.scheme.name}”的日期作息有冲突，$it")
            }
        }
    }

    private suspend fun saveRoutineBindings(
        config: ScheduleConfigEntity,
        grid: PeriodSchemeDraft,
        regularId: Long,
        rules: List<TimetableDateRuleEntity>,
        comboName: String?,
    ): ScheduleRoutines {
        val comboId = if (rules.isEmpty() && regularId == grid.scheme.id) null else {
            val id = timetableDao.putCombo(TimetableComboEntity(name = comboName ?: "日期作息", baseSchemeId = regularId))
            timetableDao.putRules(rules.mapIndexed { index, rule -> rule.copy(comboId = id, position = index) })
            id
        }
        bindPublicScheme(config.id, grid.scheme, grid.times, config.copy(activeTimetableComboId = comboId))
        retireUnusedCombo(config.activeTimetableComboId)
        return readScheduleRoutines(config.id)
    }

    private suspend fun schemeUsages(schemeId: Long) = usageIndex(readTimetableCatalog())[schemeId].orEmpty()

    private suspend fun usageIndex(catalog: com.xiaomanjun.sleepdownschedule.model.TimetableCatalog):
        Map<Long, List<com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeUsageSnapshot>> {
        val courses = courseDao.getAllCourses().groupBy { it.scheduleId }
        val periods = configDao.getAllPeriods().groupBy { it.scheduleId }
        val combos = catalog.combos.associateBy { it.id }
        val rules = catalog.rules.groupBy { it.comboId }
        val usages = mutableMapOf<Long, MutableList<com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeUsageSnapshot>>()
        for (config in configDao.getAllConfigs().sortedBy { it.id }) {
            val rows = courses[config.id].orEmpty().sortedBy { it.id }
            val schemeIds = rows.mapNotNullTo(mutableSetOf()) { it.independentPeriodSchemeId }
            config.activePeriodSchemeId?.let(schemeIds::add)
            config.activeTimetableComboId?.let { comboId ->
                combos[comboId]?.let { schemeIds.add(it.baseSchemeId) }
                rules[comboId].orEmpty().forEach { schemeIds.add(it.schemeId) }
            }
            val usage = com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeUsageSnapshot(
                config, rows, periods[config.id].orEmpty())
            schemeIds.forEach { usages.getOrPut(it) { mutableListOf() }.add(usage) }
        }
        return usages
    }

    private suspend fun publicSnapshot(scheme: PeriodSchemeEntity) =
        publicSnapshot(readSchemeDraft(scheme), schemeUsages(scheme.id))

    private fun publicSnapshot(draft: PeriodSchemeDraft,
        usages: List<com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeUsageSnapshot>
    ): com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme {
        val scheme = draft.scheme
        val config = com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(defaultConfig(), scheme)
        return com.xiaomanjun.sleepdownschedule.domain.schedule.savePeriodSchemeSnapshot(
            scheme.publicId, scheme.name, config, draft).copy(
            sources = scheme.sourceScheduleName.takeIf { it.isNotBlank() }?.let {
                listOf(com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeSource(it, scheme.name))
            }.orEmpty(), createdInLibrary = scheme.sourceScheduleName.isBlank(),
            usages = usages, storedDraft = draft)
    }

    suspend fun publicPeriodSchemes(): List<com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme> =
        database.withTransaction {
            val catalog = readTimetableCatalog()
            val usages = usageIndex(catalog)
            val times = catalog.times.groupBy { it.schemeId }
            catalog.schemes.map { scheme ->
                val draft = PeriodSchemeDraft(scheme, times[scheme.id].orEmpty(),
                    decodeSpecialBreaks(scheme.specialBreaksJson), decodeOverrides(scheme.overridesJson))
                publicSnapshot(draft, usages[scheme.id].orEmpty())
            }
        }

    suspend fun migrateLegacyPeriodSchemeLibrary(context: android.content.Context) = database.withTransaction {
        val source = "legacy-preferences-v1"
        if (periodSchemeDao.hasMigration(source)) return@withTransaction
        val legacy = PeriodSchemeLibraryStore.load(context)
        for (snapshot in legacy) {
            val existing = publicPeriodSchemes()
            if (existing.any { it.hasSameContent(snapshot) }) continue
            val publicId = snapshot.id.takeIf { id -> existing.none { it.id == id } }
                ?: java.util.UUID.randomUUID().toString()
            val session = com.xiaomanjun.sleepdownschedule.domain.schedule.savedPeriodSchemeSession(snapshot, defaultConfig())
            savePublicScheme(session.config, session.active.copy(scheme = session.active.scheme.copy(
                id = 0, publicId = publicId,
                sourceScheduleName = snapshot.sources.joinToString("；") { "${it.scheduleName}（${it.schemeName}）" })),
                null, emptyList(), null)
        }
        // Same commit as imported records: a later deletion can never rediscover stale preferences.
        periodSchemeDao.insertMigration(com.xiaomanjun.sleepdownschedule.model.PeriodSchemeLibraryMigrationEntity(source))
    }

    internal suspend fun savePublicPeriodScheme(
        original: com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme?,
        edited: com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession,
        publicId: String
    ): com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme = database.withTransaction {
        val existing = original?.let { periodSchemeDao.getSchemeByPublicId(it.id) ?: error("作息已被删除，请重新打开") }
        if (existing != null) {
            val expected = requireNotNull(original)
            val current = publicSnapshot(existing)
            require(current.name == expected.name && current.hasSameContent(expected)) { "作息已有其他修改，请重新打开" }
            require(expected.usages == current.usages) { "引用此作息的课表或课程已有变化，请重新打开后确认" }
        }
        val item = edited.active.copy(scheme = edited.active.scheme.copy(
            id = existing?.id ?: 0, publicId = existing?.publicId ?: publicId,
            sourceScheduleName = existing?.sourceScheduleName.orEmpty()))
        val saved = savePublicScheme(edited.config, item, existing?.let { readSchemeDraft(it) },
            edited.draft.topologyOperations, original?.usages)
        publicSnapshot(saved)
    }

    suspend fun duplicatePublicPeriodScheme(publicId: String): com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme =
        database.withTransaction {
            val source = periodSchemeDao.getSchemeByPublicId(publicId) ?: error("作息方案不存在")
            val id = duplicatePublicSchemeRecord(source.id)
            publicSnapshot(requireNotNull(periodSchemeDao.getScheme(id)))
        }

    suspend fun deletePublicPeriodScheme(publicId: String) = database.withTransaction {
        val target = periodSchemeDao.getSchemeByPublicId(publicId) ?: error("作息方案不存在")
        val references = configDao.getAllConfigs().filter { it.activePeriodSchemeId == target.id }
        require(references.isEmpty()) { "仍有 ${references.size} 张课表使用此作息，请先为这些课表选择其他作息" }
        require(courseDao.getAllCourses().none { it.independentPeriodSchemeId == target.id } &&
            timetableDao.getRules().none { it.schemeId == target.id } && timetableDao.getCombos().none { it.baseSchemeId == target.id }) {
            "仍有课程或组合作息引用此作息，请先调整引用"
        }
        periodSchemeDao.deleteTimes(target.id)
        periodSchemeDao.deleteScheme(target.id)
    }

    /** One transaction owns the public record, every referring table and its compatibility projection. */
    suspend fun saveScheduleDetail(
        config: ScheduleConfigEntity,
        draft: SchedulePeriodSchemesDraft,
        expectedCourses: List<CourseEntity>? = null,
        expectedPeriods: List<PeriodEntity>? = null
    ) = database.withTransaction {
        ensureScheduleData(config.id)
        val storedConfig = configDao.getConfig(config.id) ?: error("课表不存在")
        require(draft.originalActiveSchemeId == null || storedConfig.activePeriodSchemeId == draft.originalActiveSchemeId) {
            "课表已切换到其他作息，请重新打开设置"
        }
        val currentCourses = courseDao.getCourses(config.id)
        val currentPeriods = configDao.getPeriods(config.id)
        require((expectedCourses == null || currentCourses.sortedBy { it.id } == expectedCourses.map { it.originalArrangement() }.sortedBy { it.id }) &&
            (expectedPeriods == null || currentPeriods == expectedPeriods.sortedBy { it.periodIndex })) {
            "课程或作息在确认期间发生变化，请重新打开设置并确认后再保存"
        }
        val active = draft.schemes.firstOrNull { it.scheme.id == draft.activeSchemeId } ?: error("请选择作息")
        val existing = active.scheme.id.takeIf { it > 0 }?.let { periodSchemeDao.getScheme(it) ?: error("作息已删除") }
        val before = existing?.let { readSchemeDraft(it) }
        val expected = draft.originalSchemes.firstOrNull { it.scheme.id == active.scheme.id }
        require(expected == null || before == expected) { "公共作息已有其他修改，请重新打开" }
        val switching = existing != null && storedConfig.activePeriodSchemeId != existing.id
        val saved = if (switching) {
            require(draft.topologyOperations.isEmpty()) { "切换作息不能同时修改节次，请先保存或放弃节次编辑" }
            // Selecting an existing record cannot overwrite another table's public scheme.
            require(expected != null && active == expected) { "请先切换并保存，再编辑所选公共作息" }
            requireNotNull(existing)
        } else {
            val resolved = resolveSchemeTimesForSave(config, active,
                before?.let { com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(config, it.scheme) }, before)
            val unchanged = before != null && active.scheme.name == before.scheme.name &&
                com.xiaomanjun.sleepdownschedule.domain.schedule.savePeriodSchemeSnapshot("compare", active.scheme.name,
                    config, active.copy(times = resolved)).hasSameContent(
                    com.xiaomanjun.sleepdownschedule.domain.schedule.savePeriodSchemeSnapshot("compare", before.scheme.name,
                        com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(config, before.scheme), before)) &&
                !com.xiaomanjun.sleepdownschedule.domain.schedule.hasNetPeriodTopologyChange(currentPeriods.size, draft.topologyOperations)
            if (unchanged) requireNotNull(existing) else {
                if (before != null && before.times.size != resolved.size) require(draft.topologyOperations.isNotEmpty()) {
                    "缺少节次编辑记录，请重新打开作息编辑"
                }
                val mapped = coursesAfterSchemeEdit(currentCourses, storedConfig, config, currentPeriods, resolved, draft.topologyOperations)
                // Detail settings always edit this table only. The copy is itself a public scheme.
                val copy = active.copy(scheme = active.scheme.copy(id = 0, publicId = java.util.UUID.randomUUID().toString(),
                    name = if (before != null && active.scheme.name == before.scheme.name) "${active.scheme.name.take(57)} 副本" else active.scheme.name),
                    times = resolved)
                val created = savePublicScheme(config, copy, null, emptyList(), null)
                if (mapped != currentCourses) courseDao.insertCourses(mapped)
                created
            }
        }
        val comboConfig = if (!switching && storedConfig.activeTimetableComboId != null && storedConfig.activePeriodSchemeId != saved.id) {
            val originalCombo = timetableDao.getCombos().first { it.id == storedConfig.activeTimetableComboId }
            val comboId = timetableDao.putCombo(originalCombo.copy(id=0,baseSchemeId=saved.id))
            timetableDao.putRules(timetableDao.getRules().filter { it.comboId == originalCombo.id }.map { it.copy(comboId=comboId) })
            config.copy(activeTimetableComboId=comboId)
        } else config.copy(activeTimetableComboId = if (switching) null else storedConfig.activeTimetableComboId)
        bindPublicScheme(config.id, saved, periodSchemeDao.getTimes(saved.id), comboConfig)
        if(storedConfig.activeTimetableComboId != comboConfig.activeTimetableComboId) retireUnusedCombo(storedConfig.activeTimetableComboId)
    }

    private suspend fun savePublicScheme(
        config: ScheduleConfigEntity, item: PeriodSchemeDraft, before: PeriodSchemeDraft?,
        operations: List<com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTopologyOperation>,
        expectedUsages: List<com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeUsageSnapshot>?
    ): PeriodSchemeEntity {
        val name = item.scheme.name.trim()
        require(name.isNotBlank() && name.length <= 60) { "作息名称须为 1 至 60 个字符" }
        val count = config.totalPeriodCount()
        require(count in 1..48 && listOf(config.morningPeriodCount, config.noonPeriodCount,
            config.afternoonPeriodCount, config.eveningPeriodCount).all { it >= 0 }) { "节次数无效" }
        val entity = item.scheme.copy(id = before?.scheme?.id ?: 0, scheduleId = 0, isActive = false,
            publicId = before?.scheme?.publicId ?: item.scheme.publicId.ifBlank { java.util.UUID.randomUUID().toString() },
            name = name, morningPeriodCount = config.morningPeriodCount, noonPeriodCount = config.noonPeriodCount,
            afternoonPeriodCount = config.afternoonPeriodCount, eveningPeriodCount = config.eveningPeriodCount,
            specialBreaksJson = encodeSpecialBreaks(item.specialBreaks), overridesJson = encodeOverrides(item.overriddenPeriods))
        val times = if (before == null && item.times.isNotEmpty()) item.times.sortedBy { it.periodIndex }
            else resolveSchemeTimesForSave(config, item,
                before?.let { com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(config, it.scheme) }, before)
        require(times.size == count) { "节次数与时间线不一致" }
        validateResolvedPeriodTimes(times)?.let { throw IllegalArgumentException(it) }
        val usages = before?.let { schemeUsages(it.scheme.id) }.orEmpty()
        require(expectedUsages == null || expectedUsages == usages) { "引用此作息的课表或课程已有变化，请重新打开后确认" }
        if (before != null && before.times.size != times.size) {
            require(operations.isNotEmpty()) { "缺少节次编辑记录，请重新打开作息编辑" }
        }
        val remapped = usages.map { usage ->
            val oldPeriods = before!!.times.map { PeriodEntity(it.periodIndex,it.startTime,it.endTime,usage.config.id,it.alias) }
            if (hasNetPeriodTopologyChange(oldPeriods.size,operations)) require(timetableDao.getRules().none { it.schemeId == before.scheme.id }) {
                "此作息用于日期规则；请复制后调整节次，再更新日期规则"
            }
            usage to coursesAfterSchemeEdit(usage.courses, usage.config, usage.config,
                oldPeriods, times, operations, editedSchemeId = before.scheme.id)
        }
        val id = periodSchemeDao.upsertScheme(entity).let { if (entity.id > 0) entity.id else it }
        val saved = entity.copy(id = id)
        periodSchemeDao.deleteTimes(id)
        periodSchemeDao.upsertTimes(times.map { it.copy(schemeId = id) })
        remapped.forEach { (usage, courses) ->
            if (usage.config.activePeriodSchemeId == id)
                configDao.upsertConfig(com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(usage.config, saved))
            if (courses != usage.courses) courseDao.insertCourses(courses)
        }
        return saved
    }

    /** Only courses following the edited template participate in structural lesson edits. */
    private fun coursesAfterSchemeEdit(courses: List<CourseEntity>, beforeConfig: ScheduleConfigEntity,
        afterConfig: ScheduleConfigEntity, oldPeriods: List<PeriodEntity>, times: List<PeriodSchemeTimeEntity>,
        operations: List<PeriodTopologyOperation>, editedSchemeId: Long? = null): List<CourseEntity> {
        if (!hasNetPeriodTopologyChange(oldPeriods.size,operations)) return courses
        val affected = courses.filter { course ->
            val clocks = parseCoursePeriodTimes(course.customPeriodTimes)
            val custom = (clocks.isEmpty() && course.customStartTime != null) ||
                (clocks.isNotEmpty() && clocks.map { it.index } == course.periods.distinct().sorted())
            !custom && if (editedSchemeId != null) {
                course.independentPeriodSchemeId == editedSchemeId ||
                    (course.independentPeriodSchemeId == null && beforeConfig.activePeriodSchemeId == editedSchemeId)
            } else course.independentPeriodSchemeId == null
        }
        require(affected.all { course -> course.periods.all { index -> oldPeriods.any { it.periodIndex == index } } }) {
            "课程还包含此作息缺失的原始节次，请先确认课程时间"
        }
        val mapped = previewPeriodCourseMapping(affected,oldPeriods,times,operations).courses
        val replacements = affected.zip(mapped).associate { (old,course) ->
            val renumber = old.periods.distinct().sorted().zip(course.periods.distinct().sorted()).toMap()
            old.id to course.copy(originalPeriodTimes = encodeCoursePeriodTimes(parseCoursePeriodTimes(old.originalPeriodTimes)
                .mapNotNull { clock -> renumber[clock.index]?.let { clock.copy(index=it) } }) ?: old.originalPeriodTimes)
        }
        return courses.map { replacements[it.id] ?: it }
    }

    private suspend fun bindPublicScheme(scheduleId: Int, scheme: PeriodSchemeEntity,
        times: List<PeriodSchemeTimeEntity>, requestedConfig: ScheduleConfigEntity? = null) {
        require(times.isNotEmpty()) { "作息方案没有节次时间" }
        validateResolvedPeriodTimes(times)?.let { throw IllegalArgumentException(it) }
        val courses = courseDao.getCourses(scheduleId)
        val storedConfig = configDao.getConfig(scheduleId) ?: error("课表不存在")
        val config = requestedConfig ?: storedConfig
        val next = normalizeConfigForSchedule(schemeConfig(config, scheme), scheduleId).copy(periodAlignmentMode = PeriodAlignmentMode.INDEX)
        val oldPeriods = configDao.getPeriods(scheduleId)
        val nextPeriods = times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, scheduleId) }
        if (next != storedConfig) configDao.upsertConfig(next)
    }

    internal val scheduleProfiles = profileDao.observeProfiles().distinctUntilChanged()

    private val multiScheduleState = combine(
        courseDao.observeAllCourses(),
        scheduleProfiles,
        configDao.observeAllConfigs(),
        configDao.observeAllPeriods()
    ) { allCourses, schedules, allConfigs, allPeriods ->
        val profiles = schedules
        val activeId = profiles.firstOrNull { it.isActive }?.id ?: profiles.firstOrNull()?.id
        MultiScheduleSnapshot(
            courses = if (activeId == null) emptyList() else allCourses.filter { it.scheduleId == activeId },
            allCourses = allCourses,
            schedules = profiles,
            allConfigs = allConfigs,
            allPeriods = allPeriods
        )
    }

    val allSchedulesState = multiScheduleState.combine(timetableCatalog) { snapshot, catalog ->
        val activeId = snapshot.schedules.firstOrNull { it.isActive }?.id
            ?: snapshot.schedules.firstOrNull()?.id
        val storedConfig = activeId?.let { id -> snapshot.allConfigs.firstOrNull { it.id == id } }
        val config = storedConfig ?: defaultConfig(activeId ?: 1)
        val storedPeriods = activeId?.let { id -> snapshot.allPeriods.filter { it.scheduleId == id } }.orEmpty()
        val periods = storedPeriods.ifEmpty { defaultPeriods(activeId ?: 1) }
        AppState(
            courses = snapshot.courses,
            allCourses = snapshot.allCourses,
            schedules = snapshot.schedules,
            allConfigs = snapshot.allConfigs,
            allPeriods = snapshot.allPeriods,
            config = config,
            periods = periods,
            loaded = activeId != null && storedConfig != null && storedPeriods.isNotEmpty(),
            timetableCatalog = catalog
        ).withEffectiveCourseArrangements()
    }.distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val state = profileDao.observeActiveProfileId()
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { activeId ->
            combine(
                courseDao.observeCourses(activeId).distinctUntilChanged(),
                configDao.observeConfig(activeId).distinctUntilChanged(),
                configDao.observePeriods(activeId).distinctUntilChanged(), timetableCatalog
            ) { courses, config, periods, catalog ->
                val storedConfig = config?.copy(id = activeId)
                AppState(
                    courses = courses,
                    schedules = emptyList(),
                    config = storedConfig ?: defaultConfig(activeId),
                    periods = periods.ifEmpty { defaultPeriods(activeId) },
                    loaded = storedConfig != null && periods.isNotEmpty(),
                    timetableCatalog = catalog
                ).withEffectiveCourseArrangements()
            }
        }
        .distinctUntilChanged()

    suspend fun ensureDefaults() {
        database.withTransaction {
            if (profileDao.getProfiles().isEmpty()) {
                profileDao.upsertProfile(ScheduleProfileEntity(id = 1, name = "\u9ED8\u8BA4\u8BFE\u8868", isActive = true))
            }
            if (profileDao.getActiveProfile() == null) {
                profileDao.getProfiles().firstOrNull()?.let { profileDao.activateProfile(it.id) }
            }
            profileDao.getProfiles().forEach { profile ->
                ensureScheduleData(profile.id)
            }
        }
    }

    suspend fun addCourse(course: CourseEntity) {
        val scheduleId = activeScheduleId()
        courseDao.insertCourse(normalizeCoursesForSchedule(listOf(course.copy(id = 0)), scheduleId).single())
    }

    suspend fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int? = null) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            require(expectedScheduleId == null || expectedScheduleId == scheduleId) { "课表已切换，请重新选择添加位置" }
            courseDao.insertCourses(
                normalizeCoursesForSchedule(courses.map { it.copy(id = 0) }, scheduleId)
            )
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    /** Validate the chosen empty slot again inside the same transaction that creates the copy. */
    suspend fun copyCourses(courses: List<CourseEntity>) {
        require(courses.isNotEmpty()) { "没有可复制的课程" }
        val expectedScheduleId = courses.map { it.scheduleId }.distinct().single()
        database.withTransaction {
            require(activeScheduleId() == expectedScheduleId) { "课表已切换，请重新选择复制位置" }
            val normalized = normalizeCoursesForSchedule(courses.map { it.copy(id = 0) }, expectedScheduleId)
            val config = configDao.getConfig(expectedScheduleId) ?: error("课表不存在")
            val periods = configDao.getPeriods(expectedScheduleId)
            val conflicts = com.xiaomanjun.sleepdownschedule.domain.course.conflictWeeksForAddedCourses(
                projectCourseArrangements(normalized, config, periods),
                projectCourseArrangements(courseDao.getCourses(expectedScheduleId), config, periods), periods
            )
            require(conflicts.isEmpty()) { "目标位置已有课程，请重新选择复制位置" }
            courseDao.insertCourses(normalized)
            mergeCompatibleCourseFragments(expectedScheduleId)
        }
    }

    suspend fun updateCourse(original: CourseEntity, course: CourseEntity) {
        require(original.id == course.id) { "课程记录已变化，请重新打开" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            requireCurrentCourse(scheduleId, original)
            courseDao.updateCourse(normalizeCoursesForSchedule(listOf(course), scheduleId).single())
        }
    }

    suspend fun replaceCourseGroup(originals: List<CourseEntity>, replacements: List<CourseEntity>) {
        require(originals.isNotEmpty()) { "没有可更新的课程" }
        require(replacements.isNotEmpty()) { "请至少选择一个上课星期和周次" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val originalIds = requireCurrentCourses(scheduleId, originals).mapTo(hashSetOf(), CourseEntity::id)
            val normalized = normalizeCoursesForSchedule(
                replacements.map { replacement ->
                    replacement.copy(
                        id = replacement.id.takeIf(originalIds::contains) ?: 0,
                        scheduleId = scheduleId
                    )
                },
                scheduleId
            )
            originalIds.forEach { courseDao.deleteCourse(it) }
            courseDao.insertCourses(normalized)
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    suspend fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourse(scheduleId, original)
            require(targetWeek in current.weeks && parityMatches(current.weekParity, targetWeek)) {
                "所选周次没有这条课程，请重新打开"
            }
            val destinationWeek = edited.weeks.distinct().singleOrNull() ?: targetWeek
            val config = configDao.getConfig(scheduleId) ?: error("课表已不存在")
            require(destinationWeek in 1..config.totalWeeks) { "目标周次超出学期范围" }
            removeCourseOccurrence(current, targetWeek)
            val singleWeekCourse = normalizeCoursesForSchedule(
                listOf(edited.copy(id = 0, weeks = listOf(destinationWeek), weekParity = WeekParity.ALL)), scheduleId
            ).single()
            courseDao.getCourses(scheduleId)
                .filter { destinationWeek == targetWeek && it.id != current.id && it.weeks.distinct() == listOf(targetWeek) && it.hasSameOccurrenceSlot(singleWeekCourse) }
                .forEach { courseDao.deleteCourse(it.id) }
            courseDao.insertCourse(singleWeekCourse)
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    suspend fun updateCourseGroupSingleWeek(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int,
        destinationWeek: Int
    ) {
        require(originals.isNotEmpty() && edited.isNotEmpty()) { "没有可更新的课程" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val currentById = courseDao.getCourses(scheduleId).associateBy(CourseEntity::id)
            val occurrences = originals.distinctBy(CourseEntity::id).map { original ->
                val current = requireNotNull(currentById[original.id]) { "课程记录已变化，请重新打开" }
                require(current == original.originalArrangement() &&
                    sourceWeek in current.weeks && parityMatches(current.weekParity, sourceWeek)) {
                    "课程安排已变化，请重新打开"
                }
                current
            }
            val config = configDao.getConfig(scheduleId) ?: error("课表已不存在")
            require(destinationWeek in 1..config.totalWeeks) { "目标周次超出学期范围" }
            val replacements = normalizeCoursesForSchedule(edited.map {
                it.copy(id = 0, weeks = listOf(destinationWeek), weekParity = WeekParity.ALL)
            }, scheduleId)
            occurrences.forEach { removeCourseOccurrence(it, sourceWeek) }
            courseDao.insertCourses(replacements)
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    private suspend fun removeCourseOccurrence(course: CourseEntity, week: Int) {
        val remaining = course.weeks.filterNot { it == week }
        if (remaining.isEmpty()) courseDao.deleteCourse(course.id)
        else courseDao.updateCourse(course.copy(weeks = remaining))
    }

    suspend fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourse(scheduleId, course)
            require(targetWeek in current.weeks && parityMatches(current.weekParity, targetWeek)) {
                "所选周次没有这条课程，请重新打开"
            }
            val remainingWeeks = current.weeks.filter { it != targetWeek }
            if (remainingWeeks.isEmpty()) {
                courseDao.deleteCourse(current.id)
            } else {
                courseDao.updateCourse(current.copy(weeks = remainingWeeks))
            }
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    suspend fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourse(scheduleId, original)
            val originalName = current.name.trim()
            val related = courseDao.getCourses(scheduleId).filter {
                it.id == current.id || it.name.trim() == originalName
            }.map {
                it.copy(
                    name = edited.name,
                    teacher = edited.teacher,
                    location = edited.location,
                    note = edited.note
                )
            }
            if (related.isNotEmpty()) {
                courseDao.insertCourses(normalizeCoursesForSchedule(related, scheduleId))
            }
        }
    }

    suspend fun deleteCourse(course: CourseEntity) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            requireCurrentCourse(scheduleId, course)
            courseDao.deleteCourse(course.id)
        }
    }

    suspend fun deleteCourses(courses: List<CourseEntity>) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            requireCurrentCourses(scheduleId, courses).forEach { courseDao.deleteCourse(it.id) }
        }
    }

    suspend fun deleteManagedCourses(
        scheduleId: Int,
        courses: List<CourseEntity>,
        retainedIds: Set<Long> = emptySet(),
    ) {
        if (courses.isEmpty()) return
        database.withTransaction {
            require(activeScheduleId() == scheduleId) { "当前课表已变化，请重新选择课程" }
            val expected = courses.map { it.originalArrangement() }.toSet()
            val keys = expected.map(::courseNameGroupKey).toSet()
            val current = courseDao.getCourses(scheduleId).filter { courseNameGroupKey(it) in keys }
            require(current.toSet() == expected) { "所选课程的安排已变化，请重新确认" }
            current.filterNot { it.id in retainedIds }.forEach { courseDao.deleteCourse(it.id) }
        }
    }

    suspend fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourses(scheduleId, courses)
            require(current.all { targetWeek in it.weeks && parityMatches(it.weekParity, targetWeek) }) {
                "所选周次没有这条课程，请重新打开"
            }
            current.forEach { course ->
                val remainingWeeks = course.weeks.filterNot { it == targetWeek }
                if (remainingWeeks.isEmpty()) courseDao.deleteCourse(course.id)
                else courseDao.updateCourse(course.copy(weeks = remainingWeeks))
            }
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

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
                val scheduleId = activeScheduleId()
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
                        val normalized = normalizeCoursesForSchedule(fragments.map { it.copy(id = 0) },
                            scheduleId, periodDefinitions)
                        courseDao.updateCourse(normalized.first().copy(id = id))
                        normalized.drop(1).forEach { fragment ->
                            courseDao.insertCourse(fragment)
                        }
                    }
                }
                prepared.additions.forEach { course ->
                    courseDao.insertCourse(normalizeCoursesForSchedule(listOf(course.copy(id = 0)), scheduleId, periodDefinitions).single())
                }
                mergeCompatibleCourseFragments(scheduleId)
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
            val oldActiveId = activeScheduleId()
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
            replaceSchemesWithPeriods(scheduleId, importedConfig, importedPeriods, "导入作息", reuseIdentical = true)
            courseDao.deleteBySchedule(scheduleId)
            val importedCourses = normalizeImportedCoursesForSchedule(installImportedTimetables(scheduleId, compatible), scheduleId)
            val projected = projectCourseArrangements(importedCourses, importedConfig, importedPeriods)
            require(projected.none { it.timingReviewReason == null && it.arrangementProjection?.reviewReason != null }) {
                "导入课程时间不完整，请核对节次和作息"
            }
            courseDao.insertCourses(importedCourses)
            if (!createNewSchedule) retireUnusedCombo(globalConfig.activeTimetableComboId)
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
        val customCourses = draft.withCustomCourseTimetables(readTimetableCatalog()).courses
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
            val activeId = activeScheduleId()
            val globalConfig = configDao.getConfig(activeId)
                ?: currentConfig
            configDao.upsertConfig(normalizeConfigForSchedule(
                refreshed.config.withGlobalSettingsFrom(globalConfig), scheduleId
            ))
            courseDao.deleteBySchedule(scheduleId)
            val importedCourses = normalizeImportedCoursesForSchedule(installImportedTimetables(scheduleId, refreshed), scheduleId)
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
        val scheduleId = activeScheduleId()
        saveConfigForSchedule(scheduleId, config, periods)
    }

    suspend fun saveConfigForSchedule(scheduleId: Int, config: ScheduleConfigEntity, periods: List<PeriodEntity>) {
        database.withTransaction {
            ensureScheduleData(scheduleId)
            val current = configDao.getConfig(scheduleId) ?: error("课表不存在")
            val normalizedPeriods = normalizePeriodsForSchedule(periods, scheduleId)
            val normalizedConfig = configWithCountsFromPeriods(config, normalizedPeriods)
                .copy(id = scheduleId, activePeriodSchemeId = current.activePeriodSchemeId)
            val times = normalizedPeriods.map { PeriodSchemeTimeEntity(0, it.periodIndex, it.startTime, it.endTime, it.alias) }
            validateResolvedPeriodTimes(times)?.let { throw IllegalArgumentException(it) }
            val courses = courseDao.getCourses(scheduleId)
            val oldPeriods = configDao.getPeriods(scheduleId)
            require(normalizedPeriods.map { it.periodIndex } == oldPeriods.map { it.periodIndex }) {
                "节次结构修改请使用作息编辑入口"
            }
            coursesAfterSchemeEdit(courses, current, normalizedConfig, oldPeriods, times, emptyList())
            configDao.upsertConfig(normalizeConfigForSchedule(normalizedConfig, scheduleId))
            syncActiveSchemeTimes(scheduleId, normalizedConfig, normalizedPeriods)
            val savedConfig=requireNotNull(configDao.getConfig(scheduleId))
            if(current.activeTimetableComboId != null && savedConfig.activePeriodSchemeId != current.activePeriodSchemeId) {
                val combo=timetableDao.getCombos().first { it.id==current.activeTimetableComboId }
                val id=timetableDao.putCombo(combo.copy(id=0,baseSchemeId=requireNotNull(savedConfig.activePeriodSchemeId)))
                timetableDao.putRules(timetableDao.getRules().filter { it.comboId==combo.id }.map { it.copy(comboId=id) })
                configDao.upsertConfig(savedConfig.copy(activeTimetableComboId=id))
                retireUnusedCombo(combo.id)
            }
        }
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

    suspend fun saveDateTimetableRules(scheduleId: Int, expectedComboId: Long?,
        expectedRules: List<com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity>,
        rules: List<com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity>) = database.withTransaction {
        val config = requireNotNull(configDao.getConfig(scheduleId)) { "课表已不存在" }
        require(config.activeTimetableComboId == expectedComboId &&
            timetableDao.getRules().filter { it.comboId == expectedComboId } == expectedRules) { "日期作息已有变化，请重新打开后编辑" }
        require(rules.size <= 24) { "最多支持 24 条日期作息规则" }
        val base = configDao.getPeriods(scheduleId)
        for (rule in rules) {
            require(java.time.LocalDate.parse(rule.startDate) <= java.time.LocalDate.parse(rule.endDate)) { "规则结束日期须晚于或等于开始日期" }
            val target = periodSchemeDao.getTimes(rule.schemeId).associateBy { it.periodIndex }
            require(target.isNotEmpty()) { "请选择有节次时间的作息" }
            val aligned = base.map { target[it.periodIndex] ?: PeriodSchemeTimeEntity(0,it.periodIndex,it.startTime,it.endTime,it.alias) }
            validateResolvedPeriodTimes(aligned)?.let { error(it) }
        }
        val current = timetableDao.getCombos().firstOrNull { it.id == expectedComboId }
        val shared = expectedComboId != null && configDao.getAllConfigs().any { it.id != scheduleId && it.activeTimetableComboId == expectedComboId }
        val comboId = if (rules.isEmpty()) null else {
            val id = timetableDao.putCombo(com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity(
                id=current?.id?.takeUnless { shared } ?: 0,name=current?.name ?: "日期作息",baseSchemeId=requireNotNull(config.activePeriodSchemeId)))
            timetableDao.deleteRules(id)
            timetableDao.putRules(rules.mapIndexed { index,rule -> rule.copy(comboId=id,position=index) })
            id
        }
        configDao.upsertConfig(config.copy(activeTimetableComboId=comboId))
        if(comboId != expectedComboId) retireUnusedCombo(expectedComboId)
    }

    /** Retire only a binding explicitly replaced by this operation, after checking all owners. */
    private suspend fun retireUnusedCombo(id: Long?) {
        if(id != null && configDao.getAllConfigs().none { it.activeTimetableComboId==id }) timetableDao.deleteCombo(id)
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
            val globalConfig = configDao.getConfig() ?: defaultConfig(activeScheduleId())
            val id = profileDao.upsertProfile(ScheduleProfileEntity(name = name, isActive = false)).toInt()
            val config = normalizeConfigForSchedule(defaultConfig(id).withGlobalSettingsFrom(globalConfig), id)
            configDao.upsertConfig(config)
            if (publicSchemeId != null) {
                val selected = periodSchemeDao.getScheme(publicSchemeId) ?: error("作息方案不存在")
                bindPublicScheme(id, selected, periodSchemeDao.getTimes(selected.id))
            } else {
                val periods = defaultPeriods(id)
                replaceSchemesWithPeriods(id, config, periods, "默认作息")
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
        ensureScheduleData(origin.id)
        val source = readScheduleRoutines(origin.id)
        validateRoutineBindings(source.grid, source.regular, source.rules, source.schemes)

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
        val copies = source.schemes.associate { it.scheme.id to insertRoutineCopy(it) }
        val grid = copies.getValue(source.gridId)
        val regularId = copies.getValue(source.regularId).scheme.id
        val rules = source.rules.map { it.copy(schemeId = copies.getValue(it.schemeId).scheme.id) }
        saveRoutineBindings(config, grid, regularId, rules, source.combo?.name)
        activateSchedule(id)
        id
    }

    suspend fun activateSchedule(scheduleId: Int) {
        database.withTransaction {
            require(profileDao.getProfiles().any { it.id == scheduleId }) { "目标课表已不存在" }
            val oldActiveId = activeScheduleId()
            val globalConfig = configDao.getConfig(oldActiveId) ?: defaultConfig(oldActiveId)
            ensureScheduleData(scheduleId)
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
            retireUnusedCombo(oldComboId)
            val remaining = profiles.filterNot { it.id == scheduleId }
            if (profiles.any { it.id == scheduleId && it.isActive }) {
                remaining.firstOrNull()?.let { profileDao.activateProfile(it.id) }
            }
        }
    }

    suspend fun snapshot(): AppState = database.withTransaction {
        val activeId = activeScheduleId()
        AppState(
            courses = courseDao.getCourses(activeId),
            allCourses = courseDao.getAllCourses(),
            schedules = profileDao.getProfiles().ifEmpty {
                listOf(
                    ScheduleProfileEntity(
                        id = activeId,
                        name = "\u9ED8\u8BA4\u8BFE\u8868",
                        isActive = true
                    )
                )
            },
            allConfigs = configDao.getAllConfigs(),
            allPeriods = configDao.getAllPeriods(),
            config = configDao.getConfig(activeId) ?: defaultConfig(activeId),
            periods = configDao.getPeriods(activeId).ifEmpty { defaultPeriods(activeId) },
            loaded = true, timetableCatalog = readTimetableCatalog()
        ).withEffectiveCourseArrangements()
    }

    /**
     * Coherent current-schedule snapshot for notifications, widgets and previews.
     * These callers never need every schedule's courses, so avoid a full-table read
     * while keeping all related rows pinned to one active schedule transaction.
     */
    suspend fun activeSnapshot(): AppState = database.withTransaction {
        val activeId = activeScheduleId()
        AppState(
            courses = courseDao.getCourses(activeId),
            config = configDao.getConfig(activeId) ?: defaultConfig(activeId),
            periods = configDao.getPeriods(activeId).ifEmpty { defaultPeriods(activeId) },
            loaded = true, timetableCatalog = readTimetableCatalog()
        ).withEffectiveCourseArrangements()
    }

    suspend fun scheduleSnapshot(scheduleId: Int): AppState = database.withTransaction {
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "自动刷新绑定的课表已不存在" }
        AppState(
            courses = courseDao.getCourses(scheduleId),
            config = configDao.getConfig(scheduleId) ?: defaultConfig(scheduleId),
            periods = configDao.getPeriods(scheduleId).ifEmpty { defaultPeriods(scheduleId) },
            loaded = true, timetableCatalog = readTimetableCatalog()
        ).withEffectiveCourseArrangements()
    }

    private suspend fun activeScheduleId(): Int {
        return profileDao.getActiveProfile()?.id ?: 1
    }

    private suspend fun requireCurrentCourse(scheduleId: Int, original: CourseEntity): CourseEntity =
        requireCurrentCourses(scheduleId, listOf(original)).single()

    private suspend fun requireCurrentCourses(scheduleId: Int, originals: List<CourseEntity>): List<CourseEntity> {
        val current = courseDao.getCourses(scheduleId).associateBy(CourseEntity::id)
        return originals.map { original ->
            val row = current[original.id] ?: error("课表已切换或课程已被删除，请重新打开")
            require(row == original.originalArrangement()) { "课程已在其他操作中变更，请重新打开" }
            row
        }.distinctBy(CourseEntity::id)
    }

    /**
     * Reconciles the persisted config, materialized periods and period schemes for
     * one schedule without replacing real user data with defaults. Older builds
     * could leave a non-active schedule without its config or materialized periods
     * while the scheme tables still retained the original timetable.
     */
    private suspend fun ensureScheduleData(scheduleId: Int) {
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "课表已不存在，请返回当前课表后重试" }
        val config = configDao.getConfig(scheduleId)
        val scheme = config?.activePeriodSchemeId?.let { periodSchemeDao.getScheme(it) }
        if (scheme != null) {
            val times = periodSchemeDao.getTimes(scheme.id)
            require(times.isNotEmpty()) { "公共作息时间缺失，请从备份恢复" }
            val projected = normalizeConfigForSchedule(
                com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(requireNotNull(config), scheme), scheduleId)
            if (projected != config) configDao.upsertConfig(projected)
            val periods = times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, scheduleId, it.alias) }
            return
        }
        // Only an unbound legacy/new table may seed a public record from materialized periods.
        val periods = configDao.getPeriods(scheduleId).ifEmpty { defaultPeriods(scheduleId) }
        val repaired = normalizeConfigForSchedule(configWithCountsFromPeriods(config ?: defaultConfig(scheduleId), periods), scheduleId)
        configDao.upsertConfig(repaired)
        replaceSchemesWithPeriods(scheduleId, repaired, periods, "默认作息")
    }

    private fun samePeriodTimeline(left: List<PeriodEntity>, right: List<PeriodEntity>): Boolean {
        if (left.size != right.size) return false
        return left.sortedBy { it.periodIndex }.zip(right.sortedBy { it.periodIndex }).all { (a, b) ->
            a.periodIndex == b.periodIndex && a.startTime == b.startTime && a.endTime == b.endTime
        }
    }

    private fun normalizeConfigForSchedule(config: ScheduleConfigEntity, scheduleId: Int): ScheduleConfigEntity {
        return config.copy(
            id = scheduleId,
            // Keep the legacy field readable in Room/backups, but all live schedules use dates.
            // Missing opening dates retain their stored week until the user supplies the date.
            autoCurrentWeek = true,
            scheduleAdjustmentsJson = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments(
                com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(config.scheduleAdjustmentsJson)
            ),
            weekCardHeightDp = config.weekCardHeightDp?.coerceIn(28f, 120f),
            weekCardHeightScale = config.weekCardHeightScale
                .takeIf(Float::isFinite)
                ?.coerceIn(0.72f, 1.45f)
                ?: 1f,
            weekCardCornerProgress = config.weekCardCornerProgress
                .takeIf(Float::isFinite)
                ?.coerceIn(0f, 1f)
                ?: 0.5f
        ).withDerivedScheduleTermState()
    }

    private fun configWithCountsFromPeriods(config: ScheduleConfigEntity, periods: List<PeriodEntity>): ScheduleConfigEntity {
        if (config.totalPeriodCount() == periods.size && periods.isNotEmpty()) return config
        val inferred = inferPeriodCounts(periods)
        return config.copy(
            morningPeriodCount = inferred.morning,
            noonPeriodCount = inferred.noon,
            afternoonPeriodCount = inferred.afternoon,
            eveningPeriodCount = inferred.evening
        )
    }

    private suspend fun replaceSchemesWithPeriods(
        scheduleId: Int,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        name: String,
        reuseIdentical: Boolean = false
    ) {
        val entity = PeriodSchemeEntity(
                scheduleId = 0,
                publicId = java.util.UUID.randomUUID().toString(),
                sourceScheduleName = profileDao.getProfiles().firstOrNull { it.id == scheduleId }?.name.orEmpty(),
                name = name,
                isActive = false,
                morningPeriodCount = config.morningPeriodCount,
                noonPeriodCount = config.noonPeriodCount,
                afternoonPeriodCount = config.afternoonPeriodCount,
                eveningPeriodCount = config.eveningPeriodCount,
                classDurationMinutes = config.classDurationMinutes,
                breakDurationMinutes = config.breakDurationMinutes,
                morningStartTime = periods.firstOrNull()?.startTime ?: "08:00",
                noonStartTime = periods.firstOrNull { runCatching { java.time.LocalTime.parse(it.startTime).hour }.getOrDefault(0) in 12..13 }?.startTime ?: "12:00",
                afternoonStartTime = periods.firstOrNull { runCatching { java.time.LocalTime.parse(it.startTime).hour }.getOrDefault(0) in 14..17 }?.startTime ?: "14:00",
                eveningStartTime = periods.firstOrNull { runCatching { java.time.LocalTime.parse(it.startTime).hour }.getOrDefault(0) >= 18 }?.startTime ?: "19:00"
            )
        val candidateTimes = periods.map { PeriodSchemeTimeEntity(0, it.periodIndex, it.startTime, it.endTime, it.alias) }
        validateResolvedPeriodTimes(candidateTimes)?.let { throw IllegalArgumentException(it) }
        val matching = if (reuseIdentical) {
            val snapshot = com.xiaomanjun.sleepdownschedule.domain.schedule.savePeriodSchemeSnapshot(
                entity.publicId, entity.name, config, PeriodSchemeDraft(entity, candidateTimes))
            publicPeriodSchemes().firstOrNull { it.hasSameContent(snapshot) }
        } else null
        val schemeId = matching?.roomId ?: periodSchemeDao.upsertScheme(entity)
        if (matching == null) periodSchemeDao.upsertTimes(periods.map { PeriodSchemeTimeEntity(schemeId, it.periodIndex, it.startTime, it.endTime, it.alias) })
        configDao.upsertConfig(normalizeConfigForSchedule(config.copy(activePeriodSchemeId = schemeId), scheduleId))
    }

    private suspend fun syncActiveSchemeTimes(scheduleId: Int, config: ScheduleConfigEntity, periods: List<PeriodEntity>) {
        val active = periodSchemeDao.getActiveScheme(scheduleId)
        if (active == null) {
            replaceSchemesWithPeriods(scheduleId, config, periods, "默认作息")
            return
        }
        val currentTimes = periodSchemeDao.getTimes(active.id)
        val candidate = periods.map { PeriodSchemeTimeEntity(active.id, it.periodIndex, it.startTime, it.endTime, it.alias) }
        val projected = com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(config, active)
        if (currentTimes == candidate && config.morningPeriodCount == projected.morningPeriodCount &&
            config.noonPeriodCount == projected.noonPeriodCount && config.afternoonPeriodCount == projected.afternoonPeriodCount &&
            config.eveningPeriodCount == projected.eveningPeriodCount && config.classDurationMinutes == projected.classDurationMinutes &&
            config.breakDurationMinutes == projected.breakDurationMinutes) {
            configDao.upsertConfig(config.copy(activePeriodSchemeId = active.id))
            return
        }
        replaceSchemesWithPeriods(scheduleId, config, periods, "${active.name.take(57)} 副本")
    }

    private fun normalizePeriodsForSchedule(periods: List<PeriodEntity>, scheduleId: Int): List<PeriodEntity> {
        return periods
            .filter { it.periodIndex > 0 }
            .distinctBy { it.periodIndex }
            .sortedBy { it.periodIndex }
            .map { it.copy(scheduleId = scheduleId) }
    }

    private suspend fun normalizeCoursesForSchedule(courses: List<CourseEntity>, scheduleId: Int,
        sourcePeriods: List<PeriodEntity>? = null, existing: List<CourseEntity>? = null): List<CourseEntity> {
        val previous = if (courses.any { it.id > 0 }) {
            (existing ?: courseDao.getCourses(scheduleId)).associateBy(CourseEntity::id)
        } else emptyMap()
        val definitions = sourcePeriods ?: configDao.getPeriods(scheduleId)
        return courses.map { incoming ->
            val it = incoming.arrangementForWrite()
            if (it.timingReviewReason != null) return@map it.copy(scheduleId = scheduleId)
            val clock = com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock(
                it.customStartTime, it.customEndTime, it.customPeriodTimes, it.periods
            )
            require(it.weekday in 1..7 && it.weeks.isNotEmpty() && it.weeks.all { week -> week > 0 }) { "课程星期或周次无效" }
            require(it.periods.isNotEmpty() || clock.start != null) { "请选择节次或自定义时间" }
            captureOriginalPeriodTimes(it.copy(
                weekday = it.weekday,
                periods = it.periods.filter { period -> period > 0 }.distinct().sorted(),
                weeks = it.weeks.distinct().sorted(),
                customStartTime = clock.start,
                customEndTime = clock.end,
                customPeriodTimes = clock.periodTimes,
                scheduleId = scheduleId
            ), definitions, previous[it.id])
        }
    }

    private suspend fun normalizeImportedCoursesForSchedule(courses: List<CourseEntity>, scheduleId: Int): List<CourseEntity> {
        return normalizeCoursesForSchedule(courses.map { it.copy(id = 0, arrangementProjection = null) }, scheduleId)
    }

    private suspend fun mergeCompatibleCourseFragments(scheduleId: Int) {
        val stored = courseDao.getCourses(scheduleId)
        val courses = normalizeCoursesForSchedule(stored, scheduleId, existing = stored)
        courses
            .groupBy { it.mergeKey() }
            .values
            .filter { it.size > 1 }
            .forEach { fragments ->
                val ordered = fragments.sortedBy { it.id }
                val keep = ordered.first()
                val mergedWeeks = ordered
                    .flatMap { it.weeks }
                    .filter { it > 0 }
                    .distinct()
                    .sorted()
                if (mergedWeeks.isNotEmpty() && keep.weeks != mergedWeeks) {
                    courseDao.updateCourse(keep.copy(weeks = mergedWeeks, scheduleId = scheduleId))
                }
                ordered.drop(1).forEach { courseDao.deleteCourse(it.id) }
            }
    }
}

private fun CourseEntity.hasSameOccurrenceSlot(other: CourseEntity): Boolean {
    return weekday == other.weekday &&
        periods.distinct().sorted() == other.periods.distinct().sorted() &&
        name.trim() == other.name.trim() &&
        teacher.orEmpty().trim() == other.teacher.orEmpty().trim() &&
        location.orEmpty().trim() == other.location.orEmpty().trim() &&
        note.orEmpty().trim() == other.note.orEmpty().trim() &&
        customStartTime == other.customStartTime &&
        customEndTime == other.customEndTime &&
        customPeriodTimes == other.customPeriodTimes &&
        originalPeriodTimes == other.originalPeriodTimes &&
        independentPeriodSchemeId == other.independentPeriodSchemeId && credit == other.credit &&
        customColorArgb == other.customColorArgb &&
        weekParity == other.weekParity &&
        scheduleId == other.scheduleId
}

private data class CourseMergeKey(
    val scheduleId: Int,
    val name: String,
    val teacher: String,
    val location: String,
    val note: String,
    val weekday: Int,
    val periods: List<Int>,
    val customStartTime: String?,
    val customEndTime: String?,
    val customPeriodTimes: String?,
    val originalPeriodTimes: String?,
    val customColorArgb: Long?,
    val weekParity: WeekParity,
    val independentPeriodSchemeId: Long?,
    val credit: Float?,
    val reviewReason: String?,
    val legacySource: String?,
    val sourcePaletteIndex: Int?
)

private fun CourseEntity.mergeKey(): CourseMergeKey {
    return CourseMergeKey(
        scheduleId = scheduleId,
        name = name.trim(),
        teacher = teacher.orEmpty().trim(),
        location = location.orEmpty().trim(),
        note = note.orEmpty().trim(),
        weekday = weekday,
        periods = periods.distinct().sorted(),
        customStartTime = customStartTime,
        customEndTime = customEndTime,
        customPeriodTimes = customPeriodTimes,
        originalPeriodTimes = originalPeriodTimes,
        customColorArgb = customColorArgb,
        weekParity = weekParity,
        independentPeriodSchemeId = independentPeriodSchemeId, credit = credit,
        reviewReason = timingReviewReason, legacySource = legacyTimingSourceJson, sourcePaletteIndex = sourcePaletteIndex
    )
}

internal fun preserveTimingForAutoRefresh(
    currentConfig: ScheduleConfigEntity,
    currentPeriods: List<PeriodEntity>,
    fetched: ImportDraft
): ImportDraft {
    require(currentPeriods.isNotEmpty()) { "当前课表没有作息节次，请手动导入并核对作息" }
    val preview = fetched.timingPreviewState()
    val courses = fetched.courses.flatMap { value ->
        val source = captureOriginalPeriodTimes(value, fetched.periods)
        val byClock = source.weeks.filter { parityMatches(source.weekParity,it) }.groupBy { week ->
            val date = scheduleWeekStartDate(fetched.config,week).plusDays(scheduleWeekdayOffset(fetched.config,source.weekday))
            val actual = resolveCourseOccurrence(source,preview.config,preview.periods,preview.timetableCatalog,date)
            require(actual.reviewReason == null) { actual.reviewReason.orEmpty() }
            actual.segments
        }
        byClock.map { (times,weeks) ->
            val old = courseTimeSegments(source.copy(independentPeriodSchemeId=null),currentPeriods)
            if (source.independentPeriodSchemeId == null && times == old && fetched.timetablePlan.dateTimetables.isEmpty())
                source.copy(weeks=weeks,weekParity=WeekParity.ALL)
            else source.copy(weeks=weeks,weekParity=WeekParity.ALL,independentPeriodSchemeId=null,
                customStartTime=times.minOf { it.start }.toString(),customEndTime=times.maxOf { it.end }.toString(),
                customPeriodTimes=encodeCoursePeriodTimes(times).takeIf { source.periods.isNotEmpty() &&
                    !(source.customPeriodTimes.isNullOrBlank() && source.customStartTime != null) })
        }
    }
    return fetched.copy(courses=courses,
        config=currentConfig.copy(totalWeeks=fetched.config.totalWeeks,
            currentWeek=currentConfig.currentWeek.coerceIn(1,fetched.config.totalWeeks),
            termStartDate=fetched.config.termStartDate ?: currentConfig.termStartDate),
        periods=currentPeriods,timetablePlan=com.xiaomanjun.sleepdownschedule.model.ImportedTimetablePlan())
}

private fun ScheduleConfigEntity.withGlobalSettingsFrom(global: ScheduleConfigEntity): ScheduleConfigEntity {
    return copy(
        followSystemDarkMode = global.followSystemDarkMode,
        darkMode = global.darkMode,
        dockAlignment = global.dockAlignment,
        defaultWallpaperStyle = global.defaultWallpaperStyle,
        defaultHomeMode = global.defaultHomeMode,
        liveUpdateActionsEnabled = global.liveUpdateActionsEnabled,
        homeChromeBlurScale = global.homeChromeBlurScale,
        homeChromeSamplingScale = global.homeChromeSamplingScale,
        hideFromRecents = global.hideFromRecents,
        autoCheckUpdates = global.autoCheckUpdates,
        notificationLeadMinutes = global.notificationLeadMinutes,
        notificationsEnabled = global.notificationsEnabled,
        notificationMode = global.notificationMode,
        liveUpdateChipTextMode = global.liveUpdateChipTextMode
    )
}
