package com.xiaomanjun.sleepdownschedule

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangImportSession
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.CanonicalScheduleJson
import com.xiaomanjun.sleepdownschedule.feature.importing.buildCanonicalScheduleJson
import com.xiaomanjun.sleepdownschedule.feature.importing.IcsScheduleCodec
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorDraft
import com.xiaomanjun.sleepdownschedule.feature.course.editor.toCourses
import com.xiaomanjun.sleepdownschedule.feature.home.weekDayTimeline
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Real Room transactions and SQLite, without requiring a connected Android device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SharedPeriodSchemeRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: ScheduleRepository
    private lateinit var context: Context

    @Before
    fun setUp() = runBlocking {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("period_scheme_library", Context.MODE_PRIVATE).edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = ScheduleRepository(database)
        val scheme = PeriodSchemeEntity(id = 11, scheduleId = 0, name = "共享作息", publicId = "shared",
            morningPeriodCount = 2, afternoonPeriodCount = 1)
        database.periodSchemeDao().upsertScheme(scheme)
        database.periodSchemeDao().upsertTimes(standardTimes(11))
        for (id in 1..2) {
            database.scheduleProfileDao().upsertProfile(ScheduleProfileEntity(id, "课表$id", id == 1))
            database.configDao().upsertConfig(defaultConfig(id).copy(activePeriodSchemeId = 11,
                totalWeeks = if (id == 1) 16 else 20, morningPeriodCount = 2,
                noonPeriodCount = 0, afternoonPeriodCount = 1, eveningPeriodCount = 0).withDerivedScheduleTermState())
            database.configDao().upsertPeriods(standardTimes(11).map {
                PeriodEntity(it.periodIndex, it.startTime, it.endTime, id)
            })
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun delayedSettingsCannotWriteToAnotherScheduleAfterSwitch() = runBlocking {
        val first = repository.activeSnapshot()
        repository.activateSchedule(2)
        val second = repository.activeSnapshot()

        rejected { repository.saveConfig(first.config.copy(totalWeeks = 24), first.periods) }
        assertEquals(first.config, repository.scheduleSnapshot(1).config)
        assertEquals(second.config, repository.activeSnapshot().config)
        assertEquals(second.periods, repository.activeSnapshot().periods)
    }

    @Test
    fun changeSetMustTargetItsSourceSchedule() = runBlocking {
        val first = repository.scheduleSnapshot(1)
        val second = repository.scheduleSnapshot(2)
        val initial = state()

        rejected { repository.saveConfigChanges(first.config, second.config.copy(totalWeeks = 24)) }
        assertEquals(initial, state())
    }

    @Test
    fun assistantPlanCannotWriteToAnUnrelatedSchedule() = runBlocking {
        val first = repository.snapshot()
        val second = repository.scheduleSnapshot(2)
        val initial = state()

        rejected {
            repository.commitAgentSettingPlan(first, second.config.copy(totalWeeks = 24),
                second.periods, null, "不应改名", emptyList())
        }
        assertEquals(initial, state())
    }

    @Test
    fun assistantUndoMustMatchTheScheduleBeingReverted() = runBlocking {
        val first = repository.snapshot()
        val second = repository.scheduleSnapshot(2)
        val initial = state()

        rejected { repository.restoreAgentSettingPlan(first, second, repository.loadPeriodSchemes(2), "不应改名") }
        assertEquals(initial, state())
    }

    @Test
    fun flowAndSnapshotReadTheSameActiveScheduleWithoutMixingNamedQueries() = runBlocking {
        repository.addCourse(course(1, listOf(1)))
        repository.activateSchedule(2)
        repository.addCourse(course(2, listOf(2)))
        val active = repository.activeSnapshot()
        val selected = repository.scheduleSnapshot(1)
        val live = repository.state.first { it.loaded }
        val all = repository.allSchedulesState.first { it.loaded }
        assertEquals(2, active.config.id)
        assertEquals(1, selected.config.id)
        assertEquals("课程1", selected.courses.single().name)
        assertEquals("课程2", active.courses.single().name)
        assertEquals(active.courses, live.courses)
        assertEquals(active.courses, all.courses)
        assertEquals(active.periods, live.periods)
        assertEquals(active.timetableCatalog, all.timetableCatalog)
        assertEquals(setOf(1, 2), all.allCourses.map { it.scheduleId }.toSet())
        assertEquals(repository.snapshot().allCourses.toSet(), all.allCourses.toSet())
        repository.deleteSchedule(1)
        rejected { repository.scheduleSnapshot(1) }
        assertEquals(active.courses, repository.activeSnapshot().courses)
    }

    @Test
    fun legacyManualWeekIsNormalizedOnceWithoutChangingTheStoredWeekOrSharedScheme() = runBlocking {
        val legacy = requireNotNull(database.configDao().getConfig(1)).copy(
            autoCurrentWeek = false, currentWeek = 7, termState = ScheduleTermState.MANUAL)
        database.configDao().upsertConfig(legacy)
        val shared = database.periodSchemeDao().getScheme(11)
        val times = database.periodSchemeDao().getTimes(11)

        repository.loadPeriodSchemes(1)

        assertEquals(legacy.copy(autoCurrentWeek = true).withDerivedScheduleTermState(),
            database.configDao().getConfig(1))
        assertEquals(shared, database.periodSchemeDao().getScheme(11))
        assertEquals(times, database.periodSchemeDao().getTimes(11))
        val normalized = state()
        repository.loadPeriodSchemes(1)
        assertEquals(normalized, state())
    }

    @Test
    fun bothTablesReadTheSameGlobalRecordAndOpeningDoesNotWrite() = runBlocking {
        val before = state()
        assertEquals(11L, repository.loadPeriodSchemes(1).activeSchemeId)
        assertEquals(11L, repository.loadPeriodSchemes(2).activeSchemeId)
        assertEquals(listOf(1, 2), repository.publicPeriodSchemes().single().usages.orEmpty().map { it.config.id })
        assertEquals(database.periodSchemeDao().getSchemes(1), database.periodSchemeDao().getSchemes(999))
        assertEquals(before, state())
    }

    @Test
    fun detailChangeCreatesPublicCopyAndRebindsOnlyEditedTable() = runBlocking {
        val original = repository.loadPeriodSchemes(1)
        val edited = original.copy(schemes = listOf(changeFirstBell(original.schemes.single())))
        repository.saveScheduleDetail(requireNotNull(database.configDao().getConfig(1)), edited)

        val newId = requireNotNull(database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertNotEquals(11L, newId)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals("08:05", database.configDao().getPeriods(1).first().startTime)
        assertEquals("08:00", database.configDao().getPeriods(2).first().startTime)
        assertEquals("08:00", database.periodSchemeDao().getTimes(11).first().startTime)
        assertEquals(2, repository.publicPeriodSchemes().size)
        assertEquals(16, database.configDao().getConfig(1)?.totalWeeks)
        assertEquals(20, database.configDao().getConfig(2)?.totalWeeks)
    }

    @Test
    fun compatibilityConfigSaveAlsoCopiesOnWriteAndKeepsOtherTable() = runBlocking {
        val config = requireNotNull(database.configDao().getConfig(1))
        val periods = database.configDao().getPeriods(1).map {
            if (it.periodIndex == 1) it.copy(startTime = "08:05", endTime = "08:50") else it
        }
        repository.saveConfigForSchedule(1, config.copy(currentWeek = 2), periods)
        assertNotEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals("08:05", database.configDao().getPeriods(1).first().startTime)
        assertEquals("08:00", database.configDao().getPeriods(2).first().startTime)
        assertEquals("08:00", database.periodSchemeDao().getTimes(11).first().startTime)
        assertEquals(2, database.configDao().getConfig(1)?.currentWeek)
    }

    @Test
    fun detailNoOpAndNonTimetableSaveDoNotCreateCopies() = runBlocking {
        val draft = repository.loadPeriodSchemes(1)
        val config = requireNotNull(database.configDao().getConfig(1))
        repository.saveScheduleDetail(config, draft)
        repository.saveScheduleDetail(config.copy(totalWeeks = 18), draft)

        assertEquals(1, database.periodSchemeDao().getAllSchemes().size)
        assertEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(18, database.configDao().getConfig(1)?.totalWeeks)
        assertEquals("08:00", database.configDao().getPeriods(2).first().startTime)
    }

    @Test
    fun restoredDeletionIsANetNoOpAndDoesNotCreateACopy() = runBlocking {
        val initial = PeriodTimelineSession(requireNotNull(database.configDao().getConfig(1)), repository.loadPeriodSchemes(1))
        val deleted = requireNotNull(deleteTimelinePeriod(initial, 2))
        val restored = requireNotNull(insertTimelinePeriod(deleted, deleted.vacancies.single().id))
        assertEquals(initial.active.times, restored.active.times)
        repository.saveScheduleDetail(restored.config, restored.draft)
        assertEquals(1, database.periodSchemeDao().getAllSchemes().size)
        assertEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
    }

    @Test
    fun publicManagerEditUpdatesEveryReferenceInPlace() = runBlocking {
        val explicitClock = course(1, listOf(1)).copy(customStartTime = "10:10", customEndTime = "10:40",
            customPeriodTimes = "1,10:10-10:40")
        val explicitId = database.courseDao().insertCourse(explicitClock)
        val saved = repository.publicPeriodSchemes().single()
        val session = savedPeriodSchemeSession(saved, defaultConfig())
        val result = repository.savePublicPeriodScheme(saved,
            session.updateActive(changeFirstBell(session.active)), saved.id)

        assertEquals("shared", result.id)
        assertEquals(11L, result.roomId)
        assertEquals(1, database.periodSchemeDao().getAllSchemes().size)
        for (id in 1..2) {
            assertEquals(11L, database.configDao().getConfig(id)?.activePeriodSchemeId)
            assertEquals("08:05", database.configDao().getPeriods(id).first().startTime)
        }
        assertEquals(explicitClock.copy(id = explicitId), database.courseDao().getCourses(1).single())
    }

    @Test
    fun selectorBindsMigratedProvenanceRecordWithoutCopyingOrChangingIt() = runBlocking {
        val legacy = requireNotNull(database.periodSchemeDao().getScheme(11)).copy(id = 22, publicId = "legacy-22",
            scheduleId = 7, isActive = true, name = "冬季", sourceScheduleName = "旧课表（冬季）")
        database.periodSchemeDao().upsertScheme(legacy)
        database.periodSchemeDao().upsertTimes(standardTimes(22))
        val config = requireNotNull(database.configDao().getConfig(1))
        val selected = repository.publicPeriodSchemes().single { it.roomId == 22L }
        val applied = applySavedPeriodScheme(selected, config, repository.loadPeriodSchemes(1))
        repository.saveScheduleDetail(applied.config, applied.draft)
        assertEquals(22L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals(legacy, database.periodSchemeDao().getScheme(22))
        assertEquals(2, database.periodSchemeDao().getAllSchemes().size)
    }

    @Test
    fun changedCurrentBindingRejectsAStaleDetailEvenWhenTimelinesAreIdentical() = runBlocking {
        val initial = repository.loadPeriodSchemes(1)
        val config = requireNotNull(database.configDao().getConfig(1))
        val equivalent = repository.duplicatePublicPeriodScheme("shared")
        repository.switchPeriodScheme(1, equivalent.roomId)
        val before = state()
        rejected { repository.saveScheduleDetail(config, initial) }
        assertEquals(before, state())
    }

    @Test
    fun creatingTableCanBindAnExistingPublicSchemeWithoutCopying() = runBlocking {
        val id = repository.createSchedule("新学期", publicSchemeId = 11)
        assertEquals(11L, database.configDao().getConfig(id)?.activePeriodSchemeId)
        assertEquals(listOf("08:00", "09:00", "14:00"), database.configDao().getPeriods(id).map { it.startTime })
        assertEquals(1, database.periodSchemeDao().getAllSchemes().size)
        assertEquals(1, database.scheduleProfileDao().getActiveProfile()?.id)
    }

    @Test
    fun crossCountSwitchRetainsOutOfRangeCoursesAndRebindsWithoutCopies() = runBlocking {
        val target = PeriodSchemeEntity(id = 22, scheduleId = 0, name = "两节作息", publicId = "short",
            morningPeriodCount = 1, noonPeriodCount = 1)
        database.periodSchemeDao().upsertScheme(target)
        database.periodSchemeDao().upsertTimes(listOf(PeriodSchemeTimeEntity(22, 1, "10:00", "10:45"),
            PeriodSchemeTimeEntity(22, 2, "12:00", "12:45")))
        val courseId = database.courseDao().insertCourse(course(1, listOf(3)))
        repository.switchPeriodScheme(1, 22)
        assertEquals(courseId, database.courseDao().getCourses(1).single().id)
        assertEquals(listOf(3), database.courseDao().getCourses(1).single().periods)
        assertTrue(repository.activeSnapshot().courses.single().isHiddenByPeriodAlignment())
        val switched = requireNotNull(database.configDao().getConfig(1))
        assertEquals(22L, switched.activePeriodSchemeId)
        assertEquals(listOf(1, 1, 0, 0), listOf(switched.morningPeriodCount, switched.noonPeriodCount,
            switched.afternoonPeriodCount, switched.eveningPeriodCount))
        assertEquals(2, database.configDao().getPeriods(1).size)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals(2, database.periodSchemeDao().getAllSchemes().size)
    }

    @Test
    fun importReplacesOnlyDestinationBindingAndKeepsSharedOriginal() = runBlocking {
        val destination = defaultConfig(1).copy(morningPeriodCount = 1, noonPeriodCount = 0,
            afternoonPeriodCount = 0, eveningPeriodCount = 0)
        repository.importDraft(ImportDraft(destination, listOf(PeriodEntity(1, "10:00", "10:45")),
            listOf(course(1, listOf(1)).copy(name = "导入课程"))), expectedScheduleId = 1)

        assertNotEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals("08:00", database.periodSchemeDao().getTimes(11).first().startTime)
        assertEquals("08:00", database.configDao().getPeriods(2).first().startTime)
        assertEquals("10:00", database.configDao().getPeriods(1).first().startTime)
        assertEquals("导入课程", database.courseDao().getCourses(1).single().name)
        assertEquals(2, database.periodSchemeDao().getAllSchemes().size)
    }

    @Test
    fun identicalImportReusesGlobalRecordAndPreservesExplicitCourseClocks() = runBlocking {
        val config = requireNotNull(database.configDao().getConfig(1))
        val incoming = course(1, listOf(1, 2)).copy(customStartTime = "08:12", customEndTime = "09:26",
            customPeriodTimes = "1,08:12-08:38;2,08:50-09:26")
        repository.importDraft(ImportDraft(config, database.configDao().getPeriods(1), listOf(incoming)), expectedScheduleId = 1)
        assertEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals(1, database.periodSchemeDao().getAllSchemes().size)
        val stored = database.courseDao().getCourses(1).single()
        assertEquals(incoming.customStartTime, stored.customStartTime)
        assertEquals(incoming.customEndTime, stored.customEndTime)
        assertEquals(incoming.customPeriodTimes, stored.customPeriodTimes)
    }

    @Test
    fun deletingTableKeepsPublicSchemeAndInUseSchemeCannotBeDeleted() = runBlocking {
        repository.deleteSchedule(1)
        assertNotNull(database.periodSchemeDao().getScheme(11))
        assertEquals(3, database.periodSchemeDao().getTimes(11).size)
        assertEquals(listOf(2), repository.publicPeriodSchemes().single().usages.orEmpty().map { it.config.id })
        val before = state()
        rejected { repository.deletePublicPeriodScheme("shared") }
        assertEquals(before, state())
    }

    @Test
    fun globalSettingsBeforeProfilesLoadDoesNotCreateFallbackConfig() = runBlocking {
        database.configDao().deleteAllConfigs()
        database.scheduleProfileDao().deleteAllProfiles()

        repository.saveGlobalSettings(defaultConfig().copy(darkMode = true))

        assertTrue(database.configDao().getAllConfigs().isEmpty())
        assertTrue(database.scheduleProfileDao().getProfiles().isEmpty())
    }

    @Test
    fun globalSettingsOnlyUpdatesLiveProfilesAndDoesNotTouchLeftoverConfig() = runBlocking {
        repository.deleteSchedule(1)
        val leftover = defaultConfig(1).copy(totalWeeks = 12, darkMode = false)
        database.configDao().upsertConfig(leftover)

        repository.saveGlobalSettings(leftover.copy(darkMode = true))

        assertEquals(leftover, database.configDao().getConfig(1))
        assertTrue(requireNotNull(database.configDao().getConfig(2)).darkMode)
        assertEquals(listOf(2), database.scheduleProfileDao().getProfiles().map { it.id })
    }

    @Test
    fun staleScheduleEditorCannotRecreateDeletedConfigurationOrPeriods() = runBlocking {
        val deletedConfig = requireNotNull(database.configDao().getConfig(1))
        val deletedPeriods = database.configDao().getPeriods(1)
        repository.deleteSchedule(1)
        val before = state()

        rejected { repository.saveConfigForSchedule(1, deletedConfig, deletedPeriods) }
        rejected { repository.loadPeriodSchemes(1) }

        assertEquals(before, state())
        assertNull(database.configDao().getConfig(1))
        assertTrue(database.configDao().getPeriods(1).isEmpty())
    }

    @Test
    fun occupiedDeleteInAnotherReferencingTableRejectsWholeSharedEdit() = runBlocking {
        database.courseDao().insertCourse(course(2, listOf(2)))
        val saved = repository.publicPeriodSchemes().single()
        val session = savedPeriodSchemeSession(saved, defaultConfig())
        val deleted = requireNotNull(deleteTimelinePeriod(session, 2))
        val before = state()
        rejected { repository.savePublicPeriodScheme(saved, deleted, saved.id) }
        assertEquals(before, state())
    }

    @Test
    fun deleteThenAddSameCountCannotHideAnOccupiedDeletion() = runBlocking {
        database.courseDao().insertCourse(course(2, listOf(2)))
        val saved = repository.publicPeriodSchemes().single()
        val session = savedPeriodSchemeSession(saved, defaultConfig())
        val deleted = requireNotNull(deleteTimelinePeriod(session, 2, keepVacancy = false))
        val sameCount = requireNotNull(appendTimelinePeriod(deleted, PeriodDayPart.MORNING))
        assertEquals(session.config.totalPeriodCount(), sameCount.config.totalPeriodCount())
        val before = state()
        rejected { repository.savePublicPeriodScheme(saved, sameCount, saved.id) }
        assertEquals(before, state())
    }

    @Test
    fun harmlessInsertRemapsCoursesInEveryReferencingTable() = runBlocking {
        database.courseDao().insertCourse(course(1, listOf(3)))
        database.courseDao().insertCourse(course(2, listOf(3)))
        val saved = repository.publicPeriodSchemes().single()
        val session = savedPeriodSchemeSession(saved, defaultConfig())
        val inserted = requireNotNull(appendTimelinePeriod(session, PeriodDayPart.MORNING))
        repository.savePublicPeriodScheme(saved, inserted, saved.id)
        for (id in 1..2) {
            assertEquals(listOf(4), database.courseDao().getCourses(id).single().periods)
            assertEquals(4, database.configDao().getPeriods(id).size)
            assertEquals(3, database.configDao().getConfig(id)?.morningPeriodCount)
        }
    }

    @Test
    fun changedUsageSincePreviewRejectsStalePublicSaveWithoutPartialWrites() = runBlocking {
        val saved = repository.publicPeriodSchemes().single()
        val session = savedPeriodSchemeSession(saved, defaultConfig())
        database.courseDao().insertCourse(course(2, listOf(1)))
        val before = state()
        rejected { repository.savePublicPeriodScheme(saved,
            session.updateActive(changeFirstBell(session.active)), saved.id) }
        assertEquals(before, state())
    }

    @Test
    fun staleDetailConfirmationCannotOverwriteNewerCourses() = runBlocking {
        val draft = repository.loadPeriodSchemes(1)
        val config = requireNotNull(database.configDao().getConfig(1))
        val expectedCourses = database.courseDao().getCourses(1)
        val expectedPeriods = database.configDao().getPeriods(1)
        database.courseDao().insertCourse(course(1, listOf(1)))
        val before = state()
        rejected { repository.saveScheduleDetail(config,
            draft.copy(schemes = listOf(changeFirstBell(draft.schemes.single()))), expectedCourses, expectedPeriods) }
        assertEquals(before, state())
    }

    @Test
    fun combinedAgentSettingsAndCoursePlanApplyTheExplicitRemapExactlyOnce() = runBlocking {
        database.courseDao().insertCourse(course(1, listOf(3)))
        database.courseDao().insertCourse(course(2, listOf(3)))
        val before = repository.snapshot()
        val original = before.courses.single()
        val session = PeriodTimelineSession(before.config, repository.loadPeriodSchemes(1))
        val inserted = requireNotNull(appendTimelinePeriod(session, PeriodDayPart.MORNING))
        val (result, after) = repository.commitAgentSettingPlan(before, inserted.config,
            inserted.active.times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, 1) },
            inserted.draft, null, listOf(updateAllWeeks(original, original.copy(periods = listOf(4)))))

        assertTrue(result.success && result.verified)
        assertEquals(listOf(4), after.courses.single().periods)
        assertEquals(original.id, after.courses.single().id)
        assertNotEquals(11L, after.config.activePeriodSchemeId)
        assertEquals(listOf(3), database.courseDao().getCourses(2).single().periods)
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
        assertEquals(3, database.periodSchemeDao().getTimes(11).size)
        assertEquals(2, database.periodSchemeDao().getAllSchemes().size)
    }

    @Test
    fun impossibleCombinedAgentPlanRollsBackCopyConfigCoursesAndName() = runBlocking {
        database.courseDao().insertCourse(course(1, listOf(3)))
        val before = repository.snapshot()
        val original = before.courses.single()
        val session = PeriodTimelineSession(before.config, repository.loadPeriodSchemes(1))
        val inserted = requireNotNull(appendTimelinePeriod(session, PeriodDayPart.MORNING))
        val initial = state()
        rejected { repository.commitAgentSettingPlan(before, inserted.config,
            inserted.active.times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, 1) },
            inserted.draft, "不应保存的名称",
            listOf(updateAllWeeks(original, original.copy(periods = listOf(99))))) }
        assertEquals(initial, state())
    }

    @Test
    fun undoAgentSettingsRebindsOriginalSharedIdentityWithoutMutatingIt() = runBlocking {
        database.courseDao().insertCourse(course(1, listOf(3)))
        val before = repository.snapshot()
        val original = before.courses.single()
        val oldSchemes = repository.loadPeriodSchemes(1)
        val oldPublic = requireNotNull(database.periodSchemeDao().getScheme(11))
        val oldTimes = database.periodSchemeDao().getTimes(11)
        val session = PeriodTimelineSession(before.config, oldSchemes)
        val inserted = requireNotNull(appendTimelinePeriod(session, PeriodDayPart.MORNING))
        val (_, after) = repository.commitAgentSettingPlan(before, inserted.config,
            inserted.active.times.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, 1) },
            inserted.draft, "更新后的课表",
            listOf(updateAllWeeks(original, original.copy(periods = listOf(4)))))
        val copiedId = requireNotNull(after.config.activePeriodSchemeId)

        repository.restoreAgentSettingPlan(after, before, oldSchemes, "课表1")
        assertEquals(11L, database.configDao().getConfig(1)?.activePeriodSchemeId)
        assertEquals(before.config, database.configDao().getConfig(1))
        assertEquals(before.periods, database.configDao().getPeriods(1))
        assertEquals(before.courses.map { it.originalArrangement() }, database.courseDao().getCourses(1))
        assertEquals(oldPublic, database.periodSchemeDao().getScheme(11))
        assertEquals(oldTimes, database.periodSchemeDao().getTimes(11))
        assertNotNull(database.periodSchemeDao().getScheme(copiedId))
        assertEquals(11L, database.configDao().getConfig(2)?.activePeriodSchemeId)
    }

    @Test
    fun deliberateDuplicateIsNotContinuouslyDeduplicated() = runBlocking {
        val duplicate = repository.duplicatePublicPeriodScheme("shared")
        assertNotEquals("shared", duplicate.id)
        repository.ensureDefaults()
        assertEquals(2, repository.publicPeriodSchemes().size)
        repository.deletePublicPeriodScheme(duplicate.id)
        assertEquals(listOf("shared"), repository.publicPeriodSchemes().map { it.id })
    }

    @Test
    fun committedLegacyPreferenceImportNeverResurrectsDeletedScheme() = runBlocking {
        val old = repository.publicPeriodSchemes().single().copy(id = "old-pref", roomId = 0,
            name = "旧偏好作息", times = listOf(SavedPeriodTime(1, "07:00", "07:45"),
                SavedPeriodTime(2, "09:00", "09:45"), SavedPeriodTime(3, "14:00", "14:45")))
        context.getSharedPreferences("period_scheme_library", Context.MODE_PRIVATE).edit()
            .putString("schemes", Json.encodeToString(listOf(old))).commit()
        repository.migrateLegacyPeriodSchemeLibrary(context)
        assertNotNull(database.periodSchemeDao().getSchemeByPublicId("old-pref"))
        assertTrue(database.periodSchemeDao().hasMigration("legacy-preferences-v1"))
        repository.deletePublicPeriodScheme("old-pref")

        ScheduleRepository(database).migrateLegacyPeriodSchemeLibrary(context)
        assertNull(database.periodSchemeDao().getSchemeByPublicId("old-pref"))
        assertEquals(1, repository.publicPeriodSchemes().size)
    }

    @Test fun publicEditUpdatesIndependentReferencesWithoutRebindingTheirOwnerTable() = runBlocking {
        val other=database.periodSchemeDao().getScheme(11)!!.copy(id=22,publicId="other",name="A楼")
        database.periodSchemeDao().upsertScheme(other)
        database.periodSchemeDao().upsertTimes(standardTimes(22))
        database.configDao().upsertConfig(database.configDao().getConfig(2)!!.copy(activePeriodSchemeId=22))
        database.courseDao().insertCourse(course(2,listOf(1)).copy(independentPeriodSchemeId=11))
        val saved=repository.publicPeriodSchemes().single { it.roomId==11L }
        val session=savedPeriodSchemeSession(saved,defaultConfig())
        repository.savePublicPeriodScheme(saved,session.updateActive(changeFirstBell(session.active)),saved.id)
        assertEquals(22L,database.configDao().getConfig(2)!!.activePeriodSchemeId)
        val state=repository.scheduleSnapshot(2)
        assertEquals("08:05 - 08:50",courseTimeLabel(state.courses.single(),state.periods))
        assertEquals(11L,state.courses.single().independentPeriodSchemeId)
    }

    @Test fun deletingLastOwnerRetiresComboButKeepsPublicSchemes() = runBlocking {
        val combo = database.timetableDao().putCombo(TimetableComboEntity(name = "共享组合", baseSchemeId = 11))
        for (id in listOf(1, 2)) {
            val config = requireNotNull(database.configDao().getConfig(id))
            database.configDao().upsertConfig(config.copy(activeTimetableComboId = combo))
        }
        repository.deleteSchedule(2)
        assertEquals(combo, database.timetableDao().getCombos().single().id)
        val config = requireNotNull(database.configDao().getConfig(1))
        repository.importDraft(ImportDraft(config, database.configDao().getPeriods(1), emptyList()), false, 1)
        assertTrue(database.timetableDao().getCombos().isEmpty())
        assertNotNull(database.periodSchemeDao().getScheme(11))
    }

    @Test fun orderedDateRulesPersistAndOrdinaryAndCustomCoursesResolveDifferently() = runBlocking {
        val other=database.periodSchemeDao().getScheme(11)!!.copy(id=22,publicId="summer",name="夏季")
        database.periodSchemeDao().upsertScheme(other)
        database.periodSchemeDao().upsertTimes(standardTimes(22).map { if(it.periodIndex==1) it.copy(startTime="08:20",endTime="09:05") else it.copy(startTime=if(it.periodIndex==2) "09:15" else it.startTime) })
        database.configDao().upsertConfig(database.configDao().getConfig(1)!!.copy(termStartDate="2026-08-31"))
        database.courseDao().insertCourses(listOf(course(1,listOf(1)),course(1,listOf(1)).copy(name="固定实验",customStartTime="08:10",customEndTime="09:00")))
        repository.saveDateTimetableRules(1,null,emptyList(),listOf(TimetableDateRuleEntity(0,0,22,"2026-09-01","2026-09-30")))
        val state=repository.scheduleSnapshot(1)
        val day=coursesForDate(state,java.time.LocalDate.parse("2026-09-07")).associateBy { it.name }
        assertEquals("08:20 - 09:05",courseTimeLabel(day.getValue("课程1"),state.periods))
        assertEquals("08:10 - 09:00",courseTimeLabel(day.getValue("固定实验"),state.periods))
        assertEquals("08:00",state.periods.first().startTime)
        rejected { repository.saveDateTimetableRules(1,null,emptyList(),emptyList()) }
    }

    @Test fun importingAlternateTimetableFreezesCourseTimesWithoutCreatingCourseBindings() = runBlocking {
        val config = requireNotNull(database.configDao().getConfig(1))
        val base = database.configDao().getPeriods(1)
        val alternate = base.map { if (it.periodIndex == 1) it.copy(startTime = "08:20", endTime = "09:05") else it }
        val source = course(1, listOf(1)).copy(independentPeriodSchemeId = -1)
        repository.importDraft(ImportDraft(config, base, listOf(source), timetablePlan = ImportedTimetablePlan(
            independentTimetables = listOf(ImportedTimetable("B楼例外", alternate)))), expectedScheduleId = 1)
        val saved = database.courseDao().getCourses(1).single()
        assertNull(saved.independentPeriodSchemeId)
        assertEquals("08:20", saved.customStartTime)
        assertEquals("09:05", saved.customEndTime)
        assertEquals(source.periods, saved.periods)
        assertEquals(courseTimeSegments(source, alternate), courseTimeSegments(saved, base))
        assertTrue(database.periodSchemeDao().getAllSchemes().none { it.name == "B楼例外" })
    }

    @Test fun academicBridgeClocksStayConsistentThroughRoomEditingAndExports() = runBlocking {
        val draft = academicDraft("""[
          {"name":"跨楼实训","teacher":"教师","position":"B201","day":4,"weeks":[1],"startSection":1,"endSection":2,"customPeriodTimes":"1,08:20-09:05;2,09:15-10:00"},
          {"name":"跨楼实训","teacher":"教师","position":"B201","day":4,"weeks":[2],"startSection":1,"endSection":2},
          {"name":"普通课程","teacher":"教师","position":"A101","day":4,"weeks":[1,2],"startSection":3,"endSection":3}
        ]""")
        val date = LocalDate.of(2026, 10, 29)
        val preview = draft.timingPreviewState()
        val expected = courseTimeSegments(preview.courses.first { it.customPeriodTimes != null }, preview.periods)
        assertEquals(listOf(1, 2), expected.map { it.index })
        assertEquals(listOf("08:20", "09:15"), expected.map { it.start.toString() })
        repository.importDraft(draft, expectedScheduleId = 1)
        val saved = repository.activeSnapshot()
        val stored = saved.courses.first { it.customPeriodTimes != null }.arrangementForWrite()
        assertEquals(3, saved.periods.size)
        assertEquals("09:00", saved.periods.first().startTime)
        assertNull(stored.independentPeriodSchemeId)
        assertEquals(expected, courseTimeSegments(stored, saved.periods))
        assertEquals(expected, coursesForDate(saved, date).first { it.name == stored.name }.let { courseTimeSegments(it, saved.periods) })
        assertEquals(expected.first().start, courseStartTime(stored, saved.periods))
        assertEquals(expected.last().end, courseEndTime(stored, saved.periods))
        assertTrue(weekDayTimeline(saved, date, LocalTime.of(8, 30)).exceptionalActivePeriod)
        assertNull(weekDayTimeline(saved, date, LocalTime.of(9, 10)).activePeriodIndex)
        assertEquals(2, weekDayTimeline(saved, date, LocalTime.of(9, 30)).activePeriodIndex)
        assertFalse(weekDayTimeline(saved, date, LocalTime.of(11, 0)).exceptionalActivePeriod)
        assertEquals("09:00", weekDayTimeline(saved, date.plusWeeks(1), LocalTime.of(9, 10)).periods.first().startTime)

        val roundTrip = CanonicalScheduleJson.decode(buildCanonicalScheduleJson(saved.config, saved.periods, saved.courses,
            saved.timetableCatalog), saved.config).timingPreviewState()
        assertEquals(expected, courseTimeSegments(roundTrip.courses.first { it.customPeriodTimes != null }, roundTrip.periods))
        val ics = IcsScheduleCodec.export("教务验收", saved.config, saved.periods, saved.courses, date, saved.timetableCatalog)
        assertTrue(Regex("DTSTART(?:;[^:]*)?:20261029T082000").containsMatchIn(ics))
        val restored = IcsScheduleCodec.parse(ics.toByteArray(), saved.config).getOrThrow().timingPreviewState()
        assertEquals(expected, courseTimeSegments(restored.courses.first { it.customPeriodTimes != null }, restored.periods))

        val edited = courseEditorDraft(listOf(stored), saved.periods.map { it.periodIndex }, saved.config.totalWeeks)
            .copy(name = "跨楼实训·已编辑").toCourses(listOf(stored), saved.periods.map { it.periodIndex }, true).single()
        repository.updateCourse(stored, edited)
        val reopened = repository.activeSnapshot().courses.single { it.id == stored.id }.arrangementForWrite()
        assertEquals(expected, courseTimeSegments(reopened, saved.periods))
        assertEquals(stored.weeks, reopened.weeks)
    }

    @Test fun academicDateRuleChangesOnlyItsDateAndSurvivesBothExports() = runBlocking {
        val draft = academicDraft("""[{"name":"日期课程","teacher":"教师","position":"A101","day":4,"weeks":[1,2],"startSection":1,"endSection":2}]""", dateRule = true)
        repository.importDraft(draft, expectedScheduleId = 1)
        val saved = repository.activeSnapshot()
        val date = LocalDate.of(2026, 10, 29)
        val clocks = coursesForDate(saved, date).single().let { courseTimeSegments(it, saved.periods) }
        assertEquals("08:20", clocks.first().start.toString())
        assertEquals("09:55", clocks.last().start.toString())
        assertEquals("09:00", saved.periods.first().startTime)
        assertTrue(weekDayTimeline(saved, date, LocalTime.of(8, 30)).exceptionalActivePeriod)
        assertEquals("09:00", weekDayTimeline(saved, date.plusDays(1), LocalTime.of(9, 10)).periods.first().startTime)
        val json = CanonicalScheduleJson.decode(buildCanonicalScheduleJson(saved.config, saved.periods, saved.courses,
            saved.timetableCatalog), saved.config).timingPreviewState()
        assertEquals(clocks, courseTimeSegments(coursesForDate(json, date).single(), json.periods))
        val ics = IcsScheduleCodec.export("日期教务验收", saved.config, saved.periods, saved.courses, date, saved.timetableCatalog)
        val restored = IcsScheduleCodec.parse(ics.toByteArray(), saved.config).getOrThrow().timingPreviewState()
        assertEquals(clocks, courseTimeSegments(coursesForDate(restored, date).single(), restored.periods))
    }

    @Test
    fun scheduleRoutineCopyClonesAllDateRulesAndRemapsTargetCoursesByDayPart() = runBlocking {
        val scheme = requireNotNull(database.periodSchemeDao().getScheme(11))
        database.periodSchemeDao().upsertScheme(scheme.copy(id = 21, publicId = "source", name = "来源常规",
            morningPeriodCount = 3))
        database.periodSchemeDao().upsertTimes(standardTimes(21).take(2) + listOf(
            PeriodSchemeTimeEntity(21, 3, "10:00", "10:45"),
            PeriodSchemeTimeEntity(21, 4, "14:00", "14:45", alias = "下午第一节"),
        ))
        database.periodSchemeDao().upsertScheme(scheme.copy(id = 22, publicId = "sparse", name = "临时调整"))
        database.periodSchemeDao().upsertTimes(listOf(PeriodSchemeTimeEntity(22, 1, "08:10", "08:55")))
        val combo = database.timetableDao().putCombo(TimetableComboEntity(name = "来源组合", baseSchemeId = 21))
        database.timetableDao().putRules(listOf(
            TimetableDateRuleEntity(combo, 0, 22, "2026-09-01", "2026-09-02"),
            TimetableDateRuleEntity(combo, 1, 22, "2026-10-01", "2026-10-01"),
        ))
        val config = requireNotNull(database.configDao().getConfig(1))
        database.configDao().upsertConfig(config.copy(activePeriodSchemeId = 21, activeTimetableComboId = combo))
        val second = LocalDate.of(2026, 11, 1)
        val source = saveTestDateRoutine(repository.loadScheduleRoutines(1), "另一个日期作息", second)

        database.courseDao().insertCourses(listOf(
            course(2, listOf(3)).copy(name = "下午课程", originalPeriodTimes = "3,14:00-14:45"),
            course(2, listOf(3)).copy(name = "固定时间", customStartTime = "15:00", customEndTime = "15:45"),
        ))
        val target = repository.loadScheduleRoutines(2)
        val copied = repository.saveScheduleRoutine(source, source.timeline(source.regularId), source.rules, copyTarget = target)
        assertEquals(20, copied.config.totalWeeks)
        assertEquals(3, copied.config.morningPeriodCount)
        assertEquals("下午第一节", copied.grid.times.last().alias)
        assertEquals(source.rules.map { it.startDate to it.endDate }, copied.rules.map { it.startDate to it.endDate })
        assertEquals(source.schemes.map { it.scheme.name }, copied.schemes.map { it.scheme.name })
        assertTrue(copied.schemes.none { copy -> source.schemes.any { it.scheme.id == copy.scheme.id } })
        assertEquals(2, copied.rules.map { it.schemeId }.distinct().size)
        assertEquals(listOf(4), copied.courses.first { it.name == "下午课程" }.periods)
        assertEquals("4,14:00-14:45", copied.courses.first { it.name == "下午课程" }.originalPeriodTimes)
        assertEquals(target.courses.first { it.name == "固定时间" }, copied.courses.first { it.name == "固定时间" })

        val dateId = copied.rules.first().schemeId
        val session = copied.timeline(dateId)
        assertEquals(listOf(1, 2, 3, 4), session.active.times.map { it.periodIndex })
        val edited = session.updateActive(changeFirstBell(session.active))
        val saved = repository.saveScheduleRoutine(copied, edited, copied.rules)
        val changed = saved.schemes.first { it.scheme.id == saved.rules.first().schemeId }
        assertEquals(listOf(1), changed.times.map { it.periodIndex })
        assertEquals("08:05", changed.times.single().startTime)
        assertEquals("08:00", saved.regular.times.first().startTime)
        val deleted = repository.deleteScheduleRoutine(saved, changed.scheme.id)
        assertEquals(listOf(second.toString()), deleted.rules.map { it.startDate })
        assertEquals(source, repository.loadScheduleRoutines(1))
    }

    @Test
    fun scheduleRoutineCopyRejectsUnmappedCoursesAndStaleDraftsWithoutWritingTarget() = runBlocking {
        database.courseDao().insertCourses(listOf(course(2, listOf(4))))
        val source = repository.loadScheduleRoutines(1)
        val session = source.timeline(source.regularId)
        val unmappedTarget = repository.loadScheduleRoutines(2)
        val before = state()
        rejected { repository.saveScheduleRoutine(source, session, source.rules, copyTarget = unmappedTarget) }
        assertEquals(before, state())

        val existing = database.courseDao().getCourses(2).single()
        database.courseDao().insertCourses(listOf(existing.copy(periods = listOf(3))))
        val target = repository.loadScheduleRoutines(2)
        saveTestDateRoutine(source, "后加作息", LocalDate.now())
        rejected { repository.saveScheduleRoutine(source, session, source.rules, copyTarget = target) }
        assertEquals(target, repository.loadScheduleRoutines(2))
    }

    @Test
    fun newTermCopiesScheduleSettingsAndRoutinesThenActivatesAnEmptyCourseList() = runBlocking {
        val sourceConfig = requireNotNull(database.configDao().getConfig(1))
        val specials = encodeTimeSlotCourses(listOf(TimeSlotCourse("early", "早读", "07:15", "07:40")))
        val adjustments = encodeScheduleAdjustments(listOf(ScheduleAdjustment("2026-09-18", label = "停课")))
        database.configDao().upsertConfig(sourceConfig.copy(
            termStartDate = "2026-09-07", currentWeek = 8, weekStartsOnSunday = true,
            wallpaperUri = "file:///test-wallpaper.jpg", showNonCurrentWeekCourses = true,
            timeSlotCoursesJson = specials, scheduleAdjustmentsJson = adjustments,
        ))
        database.courseDao().insertCourses(listOf(course(1, listOf(2)).copy(name = "原学期课程")))
        val source = saveTestDateRoutine(repository.loadScheduleRoutines(1), "日期作息", LocalDate.of(2026, 9, 22))
        val startDate = LocalDate.of(2036, 3, 2)
        val before = state()
        rejected { repository.createNewTerm(source.config, source.config.copy(totalWeeks = 0), startDate) }
        assertEquals(before, state())

        val id = repository.createNewTerm(source.config, source.config.copy(totalWeeks = 17), startDate)
        val active = repository.activeSnapshot()
        val created = repository.loadScheduleRoutines(id)
        assertEquals(id, active.config.id)
        assertEquals("课表1 · 新学期", database.scheduleProfileDao().getProfiles().single { it.isActive }.name)
        assertEquals(startDate.toString(), created.config.termStartDate)
        assertEquals(1, created.config.currentWeek)
        assertEquals(17, created.config.totalWeeks)
        assertTrue(created.config.weekStartsOnSunday)
        assertTrue(created.config.showNonCurrentWeekCourses)
        assertTrue(created.config.timeSlotCoursesJson.isEmpty())
        assertEquals(adjustments, created.config.scheduleAdjustmentsJson)
        assertEquals(source.config.wallpaperUri, created.config.wallpaperUri)
        assertEquals(source.rules.map { it.startDate to it.endDate }, created.rules.map { it.startDate to it.endDate })
        assertEquals(source.schemes.map { it.scheme.name }, created.schemes.map { it.scheme.name })
        assertTrue(created.schemes.none { copy -> source.schemes.any { it.scheme.id == copy.scheme.id } })
        assertTrue(created.courses.isEmpty())
        assertEquals(source, repository.loadScheduleRoutines(1))
    }

    private suspend fun saveTestDateRoutine(source: ScheduleRoutines, name: String, date: LocalDate): ScheduleRoutines {
        val session = source.timeline(source.regularId)
        val id = -1L
        val newRoutine = session.active.copy(
            scheme = session.active.scheme.copy(id = id, name = name),
            times = session.active.times.map { it.copy(schemeId = id) },
        )
        val edited = session.copy(draft = session.draft.copy(
            schemes = session.draft.schemes + newRoutine, activeSchemeId = id,
        ))
        val rules = source.rules + TimetableDateRuleEntity(0, source.rules.size, id, date.toString(), date.toString())
        return repository.saveScheduleRoutine(source, edited, rules)
    }

    private fun academicDraft(courses: String, dateRule: Boolean = false): ImportDraft {
        val session = ShiguangImportSession()
        session.begin(defaultConfig(), defaultPeriods(), allowImportedBellTimes = true)
        session.stageTimeSlots("""[{"number":1,"startTime":"09:00","endTime":"09:45"},{"number":2,"startTime":"09:55","endTime":"10:40"},{"number":3,"startTime":"10:50","endTime":"11:35"}]""")
        session.stageCourseConfig("""{"semesterStartDate":"2026-10-26","semesterTotalWeeks":2,"firstDayOfWeek":1}""")
        if (dateRule) session.stageComboSchedule("""{"name":"日期安排","publicSchedules":[{"name":"仅今天","startDate":"2026-10-29","endDate":"2026-10-29","timeSlots":[{"number":1,"startTime":"08:20","endTime":"09:05"}]}]}""")
        session.stageCourses(courses)
        return session.complete()
    }

    private fun standardTimes(id: Long) = listOf(PeriodSchemeTimeEntity(id, 1, "08:00", "08:45"),
        PeriodSchemeTimeEntity(id, 2, "09:00", "09:45"), PeriodSchemeTimeEntity(id, 3, "14:00", "14:45"))

    private fun changeFirstBell(draft: PeriodSchemeDraft) = draft.copy(times = draft.times.map {
        if (it.periodIndex == 1) it.copy(startTime = "08:05", endTime = "08:50") else it
    })

    private fun course(scheduleId: Int, periods: List<Int>) = CourseEntity(name = "课程$scheduleId",
        teacher = null, location = null, weekday = 1, periods = periods, weeks = listOf(1, 2),
        weekParity = WeekParity.ALL, note = null, scheduleId = scheduleId)

    private fun updateAllWeeks(original: CourseEntity, edited: CourseEntity) = AgentValidatedAction(
        type = AgentValidatedActionType.UPDATE, original = original, edited = edited,
        scope = AgentActionScope.ALL_WEEKS, sourceScheduleId = original.scheduleId, summary = "调整课程节次")

    private suspend fun state(): List<Any> = listOf(database.scheduleProfileDao().getProfiles(),
        database.configDao().getAllConfigs(), database.configDao().getAllPeriods(),
        database.courseDao().getAllCourses(), database.periodSchemeDao().getAllSchemes(),
        database.periodSchemeDao().getAllTimes())

    private suspend fun rejected(action: suspend () -> Unit) {
        val failure = runCatching { action() }.exceptionOrNull()
        assertTrue("Expected validation failure, got $failure",
            failure is IllegalArgumentException || failure is IllegalStateException)
    }
}
