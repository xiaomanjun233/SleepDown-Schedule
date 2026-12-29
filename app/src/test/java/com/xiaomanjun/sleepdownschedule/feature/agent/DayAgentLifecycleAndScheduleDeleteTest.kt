package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentForegroundServiceHost
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleActions
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetRenderSize
import com.xiaomanjun.sleepdownschedule.feature.widget.canonicalWidgetPreviewSize
import com.xiaomanjun.sleepdownschedule.model.AgentDailySessionEntity
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** Regression tests for L07, L08, D03, and A04/L09 widget spec decoupling. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DayAgentLifecycleAndScheduleDeleteTest {
    private lateinit var filesRoot: File
    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        DayAgentRunCoordinator.resetForTest()
        filesRoot = Files.createTempDirectory("sleepdown-dayagent-audit").toFile()
        context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = filesRoot
        }
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        DayAgentRunCoordinator.resetForTest()
        database.close()
        filesRoot.deleteRecursively()
    }

    @Test
    fun l07_backgroundingWhileObserverIsRetainedDoesNotEvictOrReplaceStateFlow() {
        val date = LocalDate.of(2026, 9, 14)
        val release = DayAgentRunCoordinator.retainObserver(scheduleId = 1, date = date)
        val flowBeforeStop = DayAgentRunCoordinator.observe(1, date)
        val inputsBeforeStop = DayAgentRunCoordinator.observeInputs(1, date)

        DayAgentRunCoordinator.setConversationVisible(1, date, true)
        // Simulate Activity ON_STOP while composable stays mounted in backstack.
        DayAgentRunCoordinator.setConversationVisible(1, date, false)

        assertSame(
            "StateFlow must survive ON_STOP while observer is still retained",
            flowBeforeStop,
            DayAgentRunCoordinator.observe(1, date)
        )
        assertSame(
            "Queued-inputs flow must survive ON_STOP while observer is still retained",
            inputsBeforeStop,
            DayAgentRunCoordinator.observeInputs(1, date)
        )

        // Once composable actually disposes, idle entry is evicted cleanly.
        release()
        assertNotSame(
            "Idle entry should be reclaimed after last observer releases",
            flowBeforeStop,
            DayAgentRunCoordinator.observe(1, date)
        )
    }

    @Test
    fun l08_completingOneSessionDoesNotStopForegroundServiceWhileAnotherSessionIsActive() {
        val service = Robolectric.buildService(DayAgentForegroundServiceHost::class.java)
            .create()
            .get()
        val shadow = Shadows.shadowOf(service)
        val actionStart = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_START"
        val actionComplete = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_COMPLETE"

        service.onStartCommand(
            Intent(actionStart).putExtra(DayAgentForegroundServiceHost.EXTRA_RUN_TOKEN, "1:2026-09-14:1"),
            0,
            1
        )
        service.onStartCommand(
            Intent(actionStart).putExtra(DayAgentForegroundServiceHost.EXTRA_RUN_TOKEN, "2:2026-09-15:1"),
            0,
            2
        )
        assertFalse(shadow.isStoppedBySelf)

        // First session completes while second session is still running.
        service.onStartCommand(
            Intent(actionComplete)
                .putExtra(DayAgentForegroundServiceHost.EXTRA_RUN_TOKEN, "1:2026-09-14:1")
                .putExtra("alert_user", true),
            0,
            3
        )
        assertFalse(
            "Service must remain running while second session token is still active",
            shadow.isStoppedBySelf
        )

        // Second session completes -> now the service stops itself.
        service.onStartCommand(
            Intent(actionComplete)
                .putExtra(DayAgentForegroundServiceHost.EXTRA_RUN_TOKEN, "2:2026-09-15:1")
                .putExtra("alert_user", false),
            0,
            4
        )
        assertTrue(
            "Service must stop once the last active session finishes",
            shadow.isStoppedBySelf
        )
    }

    @Test
    fun d03_deletingScheduleRemovesItsAgentSessionsMessagesAndOrphanedAttachments(): Unit = runBlocking {
        database.scheduleProfileDao().upsertProfiles(
            listOf(
                ScheduleProfileEntity(1, "Keep", isActive = true),
                ScheduleProfileEntity(2, "DeleteMe", isActive = false),
            )
        )
        database.configDao().upsertConfigs(listOf(defaultConfig(1), defaultConfig(2)))
        database.configDao().upsertPeriods(
            listOf(
                PeriodEntity(1, "08:00", "08:45", 1),
                PeriodEntity(1, "08:00", "08:45", 2),
            )
        )
        val keepFile = "${UUID.randomUUID()}.jpg"
        val deleteFile = "${UUID.randomUUID()}.png"
        val attachmentsDir = File(filesRoot, "agent_attachments").apply { mkdirs() }
        File(attachmentsDir, keepFile).writeBytes(byteArrayOf(1, 2, 3))
        File(attachmentsDir, deleteFile).writeBytes(byteArrayOf(4, 5, 6))

        database.agentDao().upsertDailySessions(
            listOf(
                AgentDailySessionEntity(1, "2026-09-14", "{}", "p", "m", 1L, 1L, "READY", null),
                AgentDailySessionEntity(2, "2026-09-14", "{}", "p", "m", 1L, 1L, "READY", null),
            )
        )
        database.agentDao().insertMessage(
            AgentMessageEntity(
                scheduleId = 1,
                sessionDate = "2026-09-14",
                role = "user",
                content = agentMessageContent("keep me", keepFile),
                createdAt = 1L,
                status = "READY"
            )
        )
        database.agentDao().insertMessage(
            AgentMessageEntity(
                scheduleId = 2,
                sessionDate = "2026-09-14",
                role = "user",
                content = agentMessageContent("delete me", deleteFile),
                createdAt = 1L,
                status = "READY"
            )
        )

        val repository = ScheduleRepository(database)
        val actions = ScheduleActions(
            context = context,
            repository = repository,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            requestRefresh = {}
        )
        actions.deleteScheduleProfile(2)

        assertTrue(database.agentDao().getDailySessions(2).isEmpty())
        assertTrue(database.agentDao().getMessages(2).isEmpty())
        assertEquals(1, database.agentDao().getDailySessions(1).size)
        assertEquals(1, database.agentDao().getMessages(1).size)
        assertFalse("Deleted schedule's attachment must be cleaned up", File(attachmentsDir, deleteFile).exists())
        assertTrue("Kept schedule's attachment must remain intact", File(attachmentsDir, keepFile).isFile)
        Unit
    }

    @Test
    fun a04_canonicalWidgetPreviewSizesMatchExpectedLayouts() {
        assertEquals(WidgetRenderSize(168, 168), canonicalWidgetPreviewSize(WidgetAppearanceVariant.COURSES_SQUARE))
        assertEquals(WidgetRenderSize(336, 252), canonicalWidgetPreviewSize(WidgetAppearanceVariant.WEEK_SCHEDULE))
        assertEquals(WidgetRenderSize(336, 168), canonicalWidgetPreviewSize(WidgetAppearanceVariant.COURSES_LARGE))
    }
}
