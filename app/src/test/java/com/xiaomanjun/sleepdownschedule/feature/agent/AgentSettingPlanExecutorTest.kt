package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupCodec
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupExportService
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupSourceMetadata
import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
import java.time.Instant
import java.time.LocalTime
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSettingPlanExecutorTest {
    private lateinit var app: Application
    private lateinit var database: AppDatabase
    private lateinit var repository: ScheduleRepository
    private var refreshes = 0

    @Before
    fun setUp() = runBlocking {
        app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("day_agent_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = ScheduleRepository(database)
        repository.ensureDefaults()
    }

    @Test
    fun globalSettingsSurviveUndoAndReplacementOfTheActiveSchedule() = runBlocking {
        val other = repository.createSchedule("B")
        val initial = repository.snapshot()
        val disable = setting("NOTIFICATIONS_ENABLED", "false")
        val result = execute(disable)
        assertTrue(result.success && result.verified)
        assertEquals(2, repository.snapshot().allConfigs.size)
        assertTrue(repository.snapshot().allConfigs.none { it.notificationsEnabled })
        assertTrue(undo(result).success)
        assertTrue(repository.snapshot().allConfigs.all { it.notificationsEnabled })

        assertTrue(execute(disable).success)
        repository.deleteSchedule(initial.config.id)
        val replacement = repository.snapshot().config
        assertEquals(other, replacement.id)
        assertFalse(replacement.notificationsEnabled)
    }

    @Test
    fun retiredSamplingSettingIsRejectedAndOldInvalidValuesDoNotBlockBackup() = runBlocking {
        val key = "HOME_CHROME_SAMPLING_SCALE"
        assertNull(AgentSettingRegistry.normalize(key, "1.5"))
        assertFalse(execute(setting(key, "1.5")).success)
        val config = repository.snapshot().config
        val metadata = BackupSourceMetadata(Instant.now().toString(), "2.0.5.2", 43, app.packageName, 51, "Android")
        for (scale in listOf(1.5f, 0.25f)) {
            database.configDao().upsertConfig(config.copy(homeChromeSamplingScale = scale))
            BackupCodec.encode(BackupExportService(app, database).export(metadata))
            assertEquals(scale, repository.snapshot().config.homeChromeSamplingScale)
        }
    }

    @Test
    fun quickEditKeepsConcurrentPeriodAndDisplayChangesWithoutCloningAScheme() = runBlocking {
        val original = repository.snapshot()
        val c = original.config
        val draft = QuickScheduleDraft(c.id, c.totalWeeks, c.currentWeek, c.autoCurrentWeek,
            c.hideEmptyWeekends, c.termStartDate.orEmpty(), c.showNonCurrentWeekCourses, c.weekStartsOnSunday)
        val periods = original.periods.mapIndexed { index, row ->
            if (index == 0) row.copy(startTime = LocalTime.parse(row.startTime).plusMinutes(2).toString()) else row
        }
        repository.saveConfigForSchedule(c.id, c.copy(showNonCurrentWeekCourses = !c.showNonCurrentWeekCourses), periods)
        val concurrent = repository.snapshot()
        val count = database.periodSchemeDao().getAllSchemes().size
        repository.saveQuickSettings(draft, draft.copy(hideEmptyWeekends = !c.hideEmptyWeekends))
        val saved = repository.snapshot()
        assertEquals(!c.hideEmptyWeekends, saved.config.hideEmptyWeekends)
        assertEquals(!c.showNonCurrentWeekCourses, saved.config.showNonCurrentWeekCourses)
        assertEquals(concurrent.periods, saved.periods)
        assertEquals(concurrent.config.activePeriodSchemeId, saved.config.activePeriodSchemeId)
        assertEquals(count, database.periodSchemeDao().getAllSchemes().size)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun confirmedSettingIsReadBackAndUndoRestoresThePreviousState() = runBlocking {
        val before = repository.snapshot()
        val result = execute(setting("TOTAL_WEEKS", "24"))

        assertTrue(result.success && result.verified)
        assertEquals(24, repository.snapshot().config.totalWeeks)
        assertEquals(1, refreshes)
        assertTrue(undo(result).success)
        assertEquals(before.config, repository.snapshot().config)
        assertEquals(before.periods, repository.snapshot().periods)
        assertEquals(2, refreshes)
    }

    @Test
    fun conflictingKeysAreRejectedBeforeAnyWriteOrRefresh() = runBlocking {
        val before = repository.snapshot()
        val result = execute(setting("NOTIFICATION_MODE", "STANDARD"), setting("REALTIME_ACTIVITY", "true"))

        assertFalse(result.success)
        assertNull(result.undo)
        assertEquals(before, repository.snapshot())
        assertEquals(0, refreshes)
    }

    @Test
    fun planFromAnotherScheduleCannotModifyTheActiveSchedule() = runBlocking {
        val before = repository.snapshot()
        val result = execute(setting("TOTAL_WEEKS", "24").copy(sourceScheduleId = before.config.id + 1))

        assertFalse(result.success)
        assertEquals(before, repository.snapshot())
        assertEquals(0, refreshes)
    }

    @Test
    fun preferenceWriteFailureRollsBackTheDatabaseAndEarlierPreferences() = runBlocking {
        DayAgentPreferences.setEnabled(app, false, markDecided = false)
        val before = repository.snapshot()
        val result = execute(setting("TOTAL_WEEKS", "24"), setting("DAY_AGENT_ENABLED", "true"),
            setting("DAY_AGENT_MEMORY_ENABLED", "invalid"))

        assertFalse(result.success)
        assertEquals(before.config, repository.snapshot().config)
        assertEquals(before.periods, repository.snapshot().periods)
        assertFalse(DayAgentPreferences.isEnabled(app))
        assertFalse(DayAgentPreferences.hasDecision(app))
    }

    @Test
    fun undoCannotOverwriteASettingChangedAfterThePlan() = runBlocking {
        val result = execute(setting("TOTAL_WEEKS", "24"))
        val after = repository.snapshot()
        repository.saveConfig(after.config.copy(totalWeeks = 30), after.periods)

        assertFalse(undo(result).success)
        assertEquals(30, repository.snapshot().config.totalWeeks)
    }

    @Test
    fun preferenceConsentAndOptionsAreRestoredOnUndo() = runBlocking {
        DayAgentPreferences.setEnabled(app, false, markDecided = false)
        val result = execute(setting("DAY_AGENT_ENABLED", "true"), setting("DAY_AGENT_WEATHER", "false"),
            setting("DAY_AGENT_MEMORY_ENABLED", "true"))

        assertTrue(result.success)
        assertTrue(DayAgentPreferences.hasDecision(app))
        assertTrue(DayAgentPreferences.isEnabled(app))
        assertFalse(DayAgentPreferences.isWeatherEnabled(app))
        assertTrue(DayAgentPreferences.isMemoryEnabled(app))
        assertTrue(undo(result).success)
        assertFalse(DayAgentPreferences.hasDecision(app))
        assertFalse(DayAgentPreferences.isEnabled(app))
        assertTrue(DayAgentPreferences.isWeatherEnabled(app))
        assertFalse(DayAgentPreferences.isMemoryEnabled(app))
    }

    @Test
    fun weekAssistantPreferenceIsRestoredOnUndo() = runBlocking {
        assertTrue(DayAgentPreferences.isWeekAssistantEnabled(app))
        val result = execute(setting("DAY_AGENT_WEEK_ENABLED", "false"))

        assertTrue(result.success)
        assertFalse(DayAgentPreferences.isWeekAssistantEnabled(app))
        assertTrue(undo(result).success)
        assertTrue(DayAgentPreferences.isWeekAssistantEnabled(app))
    }

    @Test
    fun laterPreferenceFailureRestoresTheWeekAssistantPreference() = runBlocking {
        val result = execute(setting("DAY_AGENT_WEEK_ENABLED", "false"),
            setting("DAY_AGENT_MEMORY_ENABLED", "invalid"))

        assertFalse(result.success)
        assertTrue(DayAgentPreferences.isWeekAssistantEnabled(app))
    }

    @Test
    fun newerWeekPreferenceRejectsUndoBeforeTheDatabaseCanBeRestored() = runBlocking {
        val result = execute(setting("TOTAL_WEEKS", "24"), setting("DAY_AGENT_WEEK_ENABLED", "true"))
        DayAgentPreferences.setWeekAssistantEnabled(app, false)

        val undone = undo(result)

        assertFalse(undone.success)
        assertTrue(undone.message.contains("已有后续修改"))
        assertEquals(24, repository.snapshot().config.totalWeeks)
        assertFalse(DayAgentPreferences.isWeekAssistantEnabled(app))
    }

    @Test
    fun settingsAcceptACourseWithOnlyACustomClock() = runBlocking {
        repository.addCourse(com.xiaomanjun.sleepdownschedule.model.CourseEntity(
            name = "实训", teacher = null, location = null, weekday = 1, periods = emptyList(),
            weeks = listOf(1), weekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL,
            note = null, customStartTime = "10:00", customEndTime = "11:00"))
        val result = execute(setting("TOTAL_WEEKS", "24"))
        assertTrue(result.message, result.success)
        assertEquals("10:00", database.courseDao().getCourses(1).single().customStartTime)
    }

    @Test
    fun undoLeavesUnrelatedNameAndPreferenceEditsIntact() = runBlocking {
        val result = execute(setting("TOTAL_WEEKS", "24"))
        repository.renameSchedule(1, "手动改名")
        DayAgentPreferences.setWeatherEnabled(app, false)
        assertTrue(undo(result).success)
        assertEquals("手动改名", repository.snapshot().schedules.single().name)
        assertFalse(DayAgentPreferences.isWeatherEnabled(app))
    }

    @Test
    fun undoRenameRejectsLaterRename() = runBlocking {
        val result = execute(setting("SCHEDULE_NAME", "助理改名"))
        repository.renameSchedule(1, "手动改名")
        assertFalse(undo(result).success)
        assertEquals("手动改名", repository.snapshot().schedules.single().name)
    }

    @Test
    fun backupPreservesUndecidedDefaultAndExplicitChoices() {
        listOf(null, false, true).forEach { choice ->
            if (choice != null) DayAgentPreferences.setEnabled(app, choice)
            val backup = DayAgentPreferences.backupPreferences(app, emptyMap())
            DayAgentPreferences.setEnabled(app, choice == false)
            DayAgentPreferences.applyBackupPreferences(app, backup, emptyMap())
            assertEquals(choice ?: true, DayAgentPreferences.isEnabled(app))
            assertEquals(choice != null, DayAgentPreferences.hasDecision(app))
        }
    }

    @Test
    fun newerConsentDecisionIsNotOverwrittenByUndo() = runBlocking {
        val result = execute(setting("DAY_AGENT_ENABLED", "true"))
        DayAgentPreferences.setEnabled(app, false)

        assertFalse(undo(result).success)
        assertFalse(DayAgentPreferences.isEnabled(app))
        assertTrue(DayAgentPreferences.hasDecision(app))
    }

    private suspend fun CoroutineScope.execute(vararg actions: AgentValidatedAction): AgentPlanExecutionResult {
        var result: AgentPlanExecutionResult? = null
        var callbacks = 0
        AgentSettingPlanExecutor(app, repository, this) { refreshes++ }
            .execute(actions.toList()) { callbacks++; result = it }.join()
        assertEquals(1, callbacks)
        return requireNotNull(result)
    }

    private suspend fun undo(result: AgentPlanExecutionResult): AgentPlanExecutionResult = withTimeout(5_000) {
        val undone = CompletableDeferred<AgentPlanExecutionResult>()
        requireNotNull(result.undo).invoke { undone.complete(it) }
        undone.await()
    }

    private fun setting(key: String, value: String) = AgentValidatedAction(
        type = AgentValidatedActionType.SET_SETTING, settingKey = key, settingValue = value, summary = key)
}
