package com.xiaomanjun.sleepdownschedule.data.repository
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTopologyOperation
import com.xiaomanjun.sleepdownschedule.domain.schedule.SchedulePeriodSchemesDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeOverrides
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeSpecialBreaks
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeOverrides
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeSpecialBreaks
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveSchemeTimesForSave
import com.xiaomanjun.sleepdownschedule.domain.schedule.totalPeriodCount
import com.xiaomanjun.sleepdownschedule.domain.schedule.validateResolvedPeriodTimes
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRoutines
import com.xiaomanjun.sleepdownschedule.domain.schedule.alignedRoutineTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasNetPeriodTopologyChange
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasSameContent
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasSamePeriodTopology
import com.xiaomanjun.sleepdownschedule.domain.schedule.mapCoursesForRoutineCopy
import com.xiaomanjun.sleepdownschedule.domain.schedule.materializeForTimeline
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.previewCourseAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.previewPeriodCourseMapping
import com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig
import com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode
import com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import java.time.LocalDate

/** Owns scheme bindings, copy-on-write edits, shared updates and their course remapping. */
internal class PeriodSchemeTransactions(private val database: AppDatabase, private val queries: ScheduleQueries) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()
    private val timetableDao = database.timetableDao()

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
                draft.times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, scheduleId, it.alias) },queries.readTimetableCatalog()))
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
            structureChanged -> coursesAfterSchemeEdit(target.courses, target.config, target.gridPeriods(),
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

    /** A new term owns independent copies, including the schemes referenced by date rules. */
    suspend fun copyTermRoutines(source: ScheduleRoutines, config: ScheduleConfigEntity) {
        validateRoutineBindings(source.grid, source.regular, source.rules, source.schemes)
        val copies = source.schemes.associate { it.scheme.id to insertRoutineCopy(it) }
        val grid = copies.getValue(source.gridId)
        val regularId = copies.getValue(source.regularId).scheme.id
        val rules = source.rules.map { it.copy(schemeId = copies.getValue(it.schemeId).scheme.id) }
        saveRoutineBindings(config, grid, regularId, rules, source.combo?.name)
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

    private suspend fun schemeUsages(schemeId: Long) = usageIndex(queries.readTimetableCatalog())[schemeId].orEmpty()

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
            val catalog = queries.readTimetableCatalog()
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
                val mapped = coursesAfterSchemeEdit(currentCourses, storedConfig, currentPeriods, resolved, draft.topologyOperations)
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
            usage to coursesAfterSchemeEdit(usage.courses, usage.config,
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
        oldPeriods: List<PeriodEntity>, times: List<PeriodSchemeTimeEntity>,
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

    suspend fun bindPublicScheme(scheduleId: Int, scheme: PeriodSchemeEntity,
        times: List<PeriodSchemeTimeEntity>, requestedConfig: ScheduleConfigEntity? = null) {
        require(times.isNotEmpty()) { "作息方案没有节次时间" }
        validateResolvedPeriodTimes(times)?.let { throw IllegalArgumentException(it) }
        val storedConfig = configDao.getConfig(scheduleId) ?: error("课表不存在")
        val config = requestedConfig ?: storedConfig
        val next = normalizeConfigForSchedule(schemeConfig(config, scheme), scheduleId).copy(periodAlignmentMode = PeriodAlignmentMode.INDEX)
        if (next != storedConfig) configDao.upsertConfig(next)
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
            val oldPeriods = configDao.getPeriods(scheduleId)
            require(normalizedPeriods.map { it.periodIndex } == oldPeriods.map { it.periodIndex }) {
                "节次结构修改请使用作息编辑入口"
            }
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
    suspend fun retireUnusedCombo(id: Long?) {
        if(id != null && configDao.getAllConfigs().none { it.activeTimetableComboId==id }) timetableDao.deleteCombo(id)
    }

    /**
     * Reconciles the persisted config, materialized periods and period schemes for
     * one schedule without replacing real user data with defaults. Older builds
     * could leave a non-active schedule without its config or materialized periods
     * while the scheme tables still retained the original timetable.
     */
    suspend fun ensureScheduleData(scheduleId: Int) {
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "课表已不存在，请返回当前课表后重试" }
        val config = configDao.getConfig(scheduleId)
        val scheme = config?.activePeriodSchemeId?.let { periodSchemeDao.getScheme(it) }
        if (scheme != null) {
            val times = periodSchemeDao.getTimes(scheme.id)
            require(times.isNotEmpty()) { "公共作息时间缺失，请从备份恢复" }
            val projected = normalizeConfigForSchedule(
                com.xiaomanjun.sleepdownschedule.domain.schedule.schemeConfig(requireNotNull(config), scheme), scheduleId)
            if (projected != config) configDao.upsertConfig(projected)
            return
        }
        // Only an unbound legacy/new table may seed a public record from materialized periods.
        val periods = configDao.getPeriods(scheduleId).ifEmpty { defaultPeriods(scheduleId) }
        val repaired = normalizeConfigForSchedule(configWithCountsFromPeriods(config ?: defaultConfig(scheduleId), periods), scheduleId)
        configDao.upsertConfig(repaired)
        replaceSchemesWithPeriods(scheduleId, repaired, periods, "默认作息")
    }

    suspend fun replaceSchemesWithPeriods(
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
}
