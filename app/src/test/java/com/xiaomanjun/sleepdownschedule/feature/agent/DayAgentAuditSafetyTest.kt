package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.executeInOrder
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseEventDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupAgentActionRemapper
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupCodec
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupExportService
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRestoreService
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.model.backup.BackupDayAgentPreferences
import com.xiaomanjun.sleepdownschedule.model.backup.BackupStableId
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DayAgentAuditSafetyTest {
    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: ScheduleRepository

    @Before
    fun setUp() {
        runBlocking {
            app = RuntimeEnvironment.getApplication()
            db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            repository = ScheduleRepository(db)
            repository.ensureDefaults()
            app.getSharedPreferences("day_agent_preferences", android.content.Context.MODE_PRIVATE)
                .edit().clear().commit()
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun n12_and_n13_backupRestoreRemapsAppliedMessageIdsAndTargetScheduleIdsAndLocksLegacyHistory() = runBlocking {
        val schedule2 = repository.createSchedule("第二课表")
        val targetCourse = CourseEntity(
            name = "概率论", teacher = null, location = "A101",
            weekday = 1, periods = listOf(1), weeks = listOf(1), weekParity = WeekParity.ALL,
            note = null, scheduleId = 1,
        )
        repository.addCourse(targetCourse)
        val savedCourse = db.courseDao().getCourses(1).single()
        val msg1Id = db.agentDao().insertMessage(
            AgentMessageEntity(
                scheduleId = 1,
                sessionDate = "2026-12-21",
                role = "assistant",
                content = """好的，确认后将删除第二课表。
<agent_actions>
[{"type":"DELETE_SCHEDULE","scheduleId":$schedule2,"summary":"删除第二课表"}]
</agent_actions>""",
                createdAt = 1000L,
                status = "FINAL",
            )
        )
        val msg2Id = db.agentDao().insertMessage(
            AgentMessageEntity(
                scheduleId = 1,
                sessionDate = "2026-12-21",
                role = "assistant",
                content = """已准备好修改课程。
<agent_actions>
[{"type":"DELETE_COURSE","courseId":${savedCourse.id},"scope":"ALL_WEEKS","summary":"删除概率论"}]
</agent_actions>""",
                createdAt = 2000L,
                status = "FINAL",
            )
        )
        DayAgentPreferences.markActionApplied(app, 1, "$msg1Id:single-0")

        val archive = BackupExportService(app, db).export()
        val decoded = BackupCodec.decode(BackupCodec.encode(archive))
        // Exported applied key must use stable message ID (message_*), not local Room numeric ID.
        val exportedApplied = archive.preferences.dayAgent!!.appliedActionsBySchedule.values.flatten()
        assertEquals(1, exportedApplied.size)
        assertTrue(exportedApplied.single().startsWith("${BackupStableId.MESSAGE_PREFIX}_"))
        assertTrue(exportedApplied.single().endsWith(":single-0"))

        // Restore into a fresh database (so Room IDs may shift / be reallocated).
        val targetDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restored = BackupRestoreService(app, targetDb).restore(decoded, replaceConfirmed = true)
            assertTrue(
                "Restore must commit DB and preferences, got ${restored.state}",
                restored.state.name in setOf("FINALIZED", "PREFS_COMMITTED"),
            )
            val profiles = targetDb.scheduleProfileDao().getProfiles()
            val restoredSchedule1 = profiles.single { it.name != "第二课表" }.id
            val restoredSchedule2 = profiles.single { it.name == "第二课表" }.id
            val restoredMessages = targetDb.agentDao().getAllMessages().sortedBy { it.createdAt }
            val restoredMsg1 = restoredMessages[0]
            val restoredMsg2 = restoredMessages[1]
            val restoredCourse = targetDb.courseDao().getCourses(restoredSchedule1).single()

            // N12: applied action key remapped to new Room message ID.
            assertTrue(
                "${restoredMsg1.id}:single-0" in DayAgentPreferences.getAppliedActions(app, restoredSchedule1)
            )
            // N13: embedded scheduleId and courseId remapped to restored Room IDs, not stale numbers.
            assertTrue(restoredMsg1.content.contains("\"scheduleId\":$restoredSchedule2"))
            assertFalse(restoredMsg1.content.contains("backupScheduleStableId"))
            assertTrue(restoredMsg2.content.contains("\"courseId\":${restoredCourse.id}"))
            assertFalse(DayAgentPreferences.isMessageActionReadOnly(app, restoredSchedule1, restoredMsg2.id))
        } finally {
            targetDb.close()
        }

        val legacyScheduleStableId = BackupStableId.new(BackupStableId.SCHEDULE_PREFIX)
        val legacyMessageStableId = BackupStableId.new(BackupStableId.MESSAGE_PREFIX)
        // Legacy backup without stable target IDs must mark historical message actions read-only.
        val legacyRemapped = BackupAgentActionRemapper.restoreFromBackup(
            text = """<agent_actions>[{"type":"DELETE_SCHEDULE","scheduleId":2,"summary":"删除"}]</agent_actions>""",
            scheduleRoomIds = mapOf(legacyScheduleStableId to 9),
            courseRoomIds = emptyMap(),
        )
        assertTrue(legacyRemapped.readOnlyActions)

        // Legacy numeric applied_actions entry sets legacy read-only watermark.
        DayAgentPreferences.applyBackupPreferences(
            context = app,
            backup = BackupDayAgentPreferences(
                hasDecision = true, enabled = true, weatherEnabled = true, memoryEnabled = false,
                memory = "", memoryTurnDay = null, memoryTurnCount = 0, memoryLastAgentUpdateDay = null,
                appliedActionsBySchedule = mapOf(legacyScheduleStableId to listOf("7:single-0")),
            ),
            scheduleRoomIdsByStableId = mapOf(legacyScheduleStableId to 9),
            messageRoomIdsByStableId = mapOf(legacyMessageStableId to 15L),
        )
        assertTrue(DayAgentPreferences.isMessageActionReadOnly(app, 9, 15L))
        assertFalse(DayAgentPreferences.isMessageActionReadOnly(app, 9, 16L))
    }

    @Test
    fun n14_multiStepPartialFailureResumesOnlyUnfinishedStepsOnRetry() {
        val actions = AgentConversationActions(app, scheduleId = 1)
        val step1 = AgentValidatedAction(
            type = AgentValidatedActionType.CREATE_SCHEDULE,
            scheduleName = "新课表",
            summary = "新建课表",
        )
        val step2 = AgentValidatedAction(
            type = AgentValidatedActionType.OPEN_IMPORT,
            summary = "打开导入页",
        )
        val plan = AgentPlan(listOf(step1, step2))
        val executedSteps = mutableListOf<AgentValidatedActionType>()
        var failStep2 = true

        val handler: (AgentPlan, (AgentPlanExecutionResult) -> Unit) -> Unit = { submitted, callback ->
            submitted.executeInOrder(callback) { batch, batchCallback ->
                val type = batch.actions.single().type
                executedSteps += type
                if (type == AgentValidatedActionType.OPEN_IMPORT && failStep2) {
                    batchCallback(AgentPlanExecutionResult(false, null, false, "导入页打开失败"))
                } else {
                    batchCallback(AgentPlanExecutionResult(true, null, true, "完成 $type"))
                }
            }
        }

        // First attempt: step 1 commits, step 2 fails.
        actions.execute("10:workflow-plan", plan, emptyList(), replyId = 10L, onAction = handler)
        assertEquals(listOf(AgentValidatedActionType.CREATE_SCHEDULE, AgentValidatedActionType.OPEN_IMPORT), executedSteps)
        assertFalse("10:workflow-plan" in actions.applied)
        assertEquals(1, actions.completedSteps["10:workflow-plan"])

        // Retry: must NOT re-run CREATE_SCHEDULE; only runs OPEN_IMPORT!
        failStep2 = false
        actions.execute("10:workflow-plan", plan, emptyList(), replyId = 10L, onAction = handler)
        assertEquals(
            listOf(
                AgentValidatedActionType.CREATE_SCHEDULE,
                AgentValidatedActionType.OPEN_IMPORT,
                AgentValidatedActionType.OPEN_IMPORT,
            ),
            executedSteps,
        )
        assertTrue("10:workflow-plan" in actions.applied)
        assertEquals(null, actions.completedSteps["10:workflow-plan"])
    }

    @Test
    fun n19_reschedulingSyncedExamUpdatesExplicitDateAndRejectsUnexpressibleEdits() = runBlocking {
        val termStart = LocalDate.of(2026, 12, 21) // Monday, week 1
        val config = db.configDao().getConfig(1)!!.copy(
            termStartDate = termStart.toString(),
            totalWeeks = 16,
            autoCurrentWeek = true,
        )
        db.configDao().upsertConfig(config)
        val periods = listOf(PeriodEntity(1, "09:00", "11:00", 1))
        val exam = CourseEntity(
            name = "高等数学期末", teacher = null, location = "考场101",
            weekday = 1, periods = listOf(1), weeks = listOf(1), weekParity = WeekParity.ALL,
            note = null, itemType = CourseItemType.EXAM,
            externalKey = "campus-exam:pack1:bind1:hash@2026-12-21",
            scheduleId = 1,
        )
        repository.addCourse(exam)
        val storedExam = db.courseDao().getCourses(1).single()
        val facts = DayAgentFacts(
            date = termStart,
            now = LocalDateTime.of(2026, 12, 21, 8, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "test",
            periodDefinitions = periods,
            totalWeeks = 16,
            termStartDate = termStart.toString(),
            scheduleId = 1,
            currentWeek = 1,
            semesterCourses = listOf(storedExam),
        )

        // Move synced exam from Monday (1) to Tuesday (2) -> updates @date to 2026-12-22!
        val parsed = parseAgentActions(
            """<agent_actions>[{"type":"UPDATE_COURSE","courseId":${storedExam.id},"scope":"ALL_WEEKS","course":{"weekday":2},"summary":"改到周二"}]</agent_actions>""",
            facts,
        )
        assertTrue("Expected valid reschedule, parsed=$parsed", parsed.actions.size == 1)
        val result = repository.executeAgentPlan(AgentPlan(parsed.actions))
        assertTrue(result.message, result.success && result.verified)

        val updated = db.courseDao().getCourses(1).single()
        assertEquals(LocalDate.of(2026, 12, 22), CourseEventDate.extractDate(updated.externalKey))
        val liveState = AppState(courses = listOf(updated), config = config, periods = periods)
        assertEquals(0, coursesForDate(liveState, LocalDate.of(2026, 12, 21)).size)
        assertEquals(1, coursesForDate(liveState, LocalDate.of(2026, 12, 22)).size)

        // Multi-week edit on dated exam cannot be expressed as a single calendar date -> rejected!
        val multiWeek = parseAgentActions(
            """<agent_actions>[{"type":"UPDATE_COURSE","courseId":${updated.id},"scope":"ALL_WEEKS","course":{"weeks":[1,2]},"summary":"改多周"}]</agent_actions>""",
            facts.copy(semesterCourses = listOf(updated)),
        )
        assertTrue("Multi-week dated exam edit must be rejected", multiWeek.actions.isEmpty())
    }

    @Test
    fun n23_staleAdjustmentsPreviewCannotOverwriteConcurrentAdjustmentAddition() = runBlocking {
        val adjA = ScheduleAdjustment("2026-10-01", null, "国庆")
        val adjB = ScheduleAdjustment("2026-10-02", null, "国庆二")
        val adjC = ScheduleAdjustment("2026-10-03", null, "国庆三")
        val initialConfig = db.configDao().getConfig(1)!!.copy(
            scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(adjA))
        )
        db.configDao().upsertConfig(initialConfig)

        val baseFacts = DayAgentFacts(
            date = LocalDate.of(2026, 9, 20),
            now = LocalDateTime.of(2026, 9, 20, 9, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "adj-test",
            periodDefinitions = db.configDao().getPeriods(1),
            scheduleId = 1,
            scheduleAdjustments = listOf(adjA),
        )
        val planB = parseAgentActions(
            """<agent_actions>[{"type":"SET_ADJUSTMENTS","adjustments":[{"date":"2026-10-01","label":"国庆"},{"date":"2026-10-02","label":"国庆二"}],"summary":"加入10月2日"}]</agent_actions>""",
            baseFacts,
        ).actions
        val planC = parseAgentActions(
            """<agent_actions>[{"type":"SET_ADJUSTMENTS","adjustments":[{"date":"2026-10-01","label":"国庆"},{"date":"2026-10-03","label":"国庆三"}],"summary":"加入10月3日"}]</agent_actions>""",
            baseFacts,
        ).actions
        assertEquals(1, planB.size)
        assertEquals(1, planC.size)

        val executor = AgentSettingPlanExecutor(app, repository, this, requestRefresh = {})
        val resB = CompletableDeferred<AgentPlanExecutionResult>()
        executor.execute(planB) { resB.complete(it) }
        assertTrue(resB.await().success)

        // Confirming stale planC (previewed against [A], while DB is now [A, B]) must be rejected!
        val resC = CompletableDeferred<AgentPlanExecutionResult>()
        executor.execute(planC) { resC.complete(it) }
        val outcomeC = resC.await()
        assertFalse(outcomeC.success)
        assertTrue(outcomeC.message.contains("调休安排"))
        val saved = decodeScheduleAdjustments(db.configDao().getConfig(1)!!.scheduleAdjustmentsJson)
        assertEquals(listOf(adjA, adjB), saved)
    }

    @Test
    fun n24_settingExecutorAlwaysDeliversCallbackEvenWhenPostCommitReadbackFails() {
        runBlocking {
            var snapshotCalls = 0
            val executor = AgentSettingPlanExecutor(
                app = app,
                repository = repository,
                scope = this,
                requestRefresh = {},
                readSnapshot = {
                    snapshotCalls += 1
                    if (snapshotCalls == 1) repository.snapshot()
                    else throw IllegalStateException("simulated readback failure")
                },
            )
            val deferred = CompletableDeferred<AgentPlanExecutionResult>()
            val action = AgentValidatedAction(
                type = AgentValidatedActionType.SET_SETTING,
                settingKey = "TOTAL_WEEKS",
                settingValue = "18",
                summary = "改为18周",
            )
            executor.execute(listOf(action)) { deferred.complete(it) }
            val result = deferred.await()
            assertTrue("Committed change with failed readback must still deliver result", result.success)
            assertFalse(result.verified)
            assertTrue(result.message.contains("回读核验失败"))
            assertEquals(18, db.configDao().getConfig(1)!!.totalWeeks)
        }
    }

    @Test
    fun n24_preferenceRollsBackIndependentlyEvenWhenDbRollbackIsBlockedByConcurrentEdit() {
        runBlocking {
            DayAgentPreferences.setWeatherEnabled(app, true)
            val executor = AgentSettingPlanExecutor(
                app = app,
                repository = repository,
                scope = this,
                requestRefresh = {},
                applyAppIcon = { _, _, _ ->
                    // Simulate a concurrent DB edit right before icon failure so DB rollback refuses.
                    runBlocking {
                        val live = db.configDao().getConfig(1)!!
                        db.configDao().upsertConfig(live.copy(totalWeeks = 25))
                    }
                    false
                },
            )
            val actions = listOf(
                AgentValidatedAction(
                    type = AgentValidatedActionType.SET_SETTING,
                    settingKey = "TOTAL_WEEKS",
                    settingValue = "19",
                    summary = "改为19周",
                ),
                AgentValidatedAction(
                    type = AgentValidatedActionType.SET_SETTING,
                    settingKey = "DAY_AGENT_WEATHER",
                    settingValue = "false",
                    summary = "关闭天气上下文",
                ),
                AgentValidatedAction(
                    type = AgentValidatedActionType.SET_SETTING,
                    settingKey = "APP_ICON_STYLE",
                    settingValue = "KANBAN",
                    summary = "切换图标风格",
                ),
            )
            val deferred = CompletableDeferred<AgentPlanExecutionResult>()
            executor.execute(actions) { deferred.complete(it) }
            val result = deferred.await()
            assertFalse(result.success)
            // Preference must still roll back to true even though DB rollback was blocked by concurrent edit!
            assertTrue("Preference must compensate independently", DayAgentPreferences.isWeatherEnabled(app))
            assertEquals(25, db.configDao().getConfig(1)!!.totalWeeks)
            assertTrue("Failure message must report unrecovered DB subsystem", result.message.contains("数据库未恢复"))
        }
    }
}
