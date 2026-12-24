package com.xiaomanjun.sleepdownschedule

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentSettingRegistry
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgress
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportPhase
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportSessionMachine
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveCoordinator
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Permanent regression tests covering the four concurrency & state-machine repros from
 * architecture review (field-level settings retry vs Agent commits, full-save vs concurrent
 * patch replay, stale confirmation replay against an active task, and side-effect exception
 * isolation during history-save failure).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArchitectureReviewRegressionTest {

    @Test
    fun retryMustPreserveNewerAgentChangeInSameSection() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val repo = ScheduleRepository(db)
            repo.ensureDefaults()
            val start = repo.snapshot().config.copy(notificationsEnabled = true, notificationLeadMinutes = 10)
            repo.saveGlobalSettingsPatch(GlobalSettingsPatch.fromNotification(start))
            val failing = AtomicBoolean(true)
            val retriesDone = CompletableDeferred<Unit>()
            val saver = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    if (failing.get()) throw IOException("模拟存储暂时不可用")
                    repo.saveGlobalSettingsPatch(patch)
                },
                persistFullGlobal = repo::saveGlobalSettings,
                onFailure = { retriesDone.complete(Unit) },
                waitMillis = {}
            )
            saver.enqueueNotification(start.copy(notificationLeadMinutes = 15), baseline = start)
            withTimeout(5_000) { retriesDone.await() }
            assertTrue(saver.hasPendingChanges.value)

            // Storage recovers; before foreground/background flush, user disables notifications via Agent.
            failing.set(false)
            val before = repo.snapshot()
            val agentChange = requireNotNull(AgentSettingRegistry.apply(before.config, "NOTIFICATIONS_ENABLED", "false"))
            val result = repo.commitAgentSettingPlan(before, agentChange, before.periods, null, null, emptyList())
            assertTrue(result.first.verified)
            saver.clearOverriddenFields(GlobalSettingsPatch.diffGlobal(before.config, result.second.config))
            assertFalse(repo.snapshot().config.notificationsEnabled)

            saver.flushPending()
            withTimeout(5_000) { saver.hasPendingChanges.first { !it } }
            val actual = repo.snapshot().config
            assertEquals(15, actual.notificationLeadMinutes)
            assertFalse("重试提前时间时重新打开了提醒", actual.notificationsEnabled)
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun concurrentNotificationMustNotReviveGeneralPatchSupersededByFullSave() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            withTimeout(5_000) {
                val retryStarted = CompletableDeferred<Unit>()
                val resumeRetry = CompletableDeferred<Unit>()
                val fullStarted = CompletableDeferred<Unit>()
                val allowFullSave = CompletableDeferred<Unit>()
                var first = true
                var snapshot = defaultConfig().copy(followSystemDarkMode = false, darkMode = false)
                val saver = GlobalSettingsSaveCoordinator(
                    scope = scope,
                    persistPatch = { patch ->
                        if (first) {
                            first = false
                            throw IOException("模拟首次保存失败")
                        }
                        snapshot = snapshot.applying(patch)
                    },
                    persistFullGlobal = {
                        fullStarted.complete(Unit)
                        allowFullSave.await()
                        snapshot = it
                    },
                    dispatcher = Dispatchers.Unconfined,
                    waitMillis = { retryStarted.complete(Unit); resumeRetry.await() }
                )
                saver.enqueueGeneral(snapshot)
                retryStarted.await()
                val exit = launch(start = CoroutineStart.UNDISPATCHED) {
                    saver.saveGlobalSettingsAndFlush(snapshot.copy(darkMode = true))
                }
                fullStarted.await()
                saver.enqueueNotification(snapshot.copy(notificationLeadMinutes = 20), baseline = snapshot)
                allowFullSave.complete(Unit)
                exit.join()
                assertTrue(snapshot.darkMode)
                resumeRetry.complete(Unit)
                saver.hasPendingChanges.first { !it }
                assertEquals(20, snapshot.notificationLeadMinutes)
                assertTrue("已被全量保存取代的外观补丁被重放", snapshot.darkMode)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun replayingOldConfirmationMustKeepTheStartedImport() {
        val machine = AiImportSessionMachine()
        val old = AiEduImportProgress(awaitingConfirmation = true, attachmentTitle = "A")
        var launches = 0
        val id = machine.beginConfirmation(old, onConfirm = {
            launches++
            machine.beginTask(AiEduImportProgress(taskId = "active"))
        })
        fun send() {
            machine.update(old.copy(userPrompt = "导入"))
            machine.confirmWithPrompt(id, "导入")
        }
        send()
        assertEquals("active", machine.state.value.taskId)
        send()
        assertEquals(1, launches)
        assertEquals("active", machine.state.value.taskId)
        assertNotNull(machine.completeTask("active") { it })
    }

    @Test
    fun atomicConfirmWithPromptIgnoresDuplicateConfirmations() {
        val machine = AiImportSessionMachine()
        var launches = 0
        val id = machine.beginConfirmation(
            progress = AiEduImportProgress(taskId = "confirm-1", attachmentTitle = "B"),
            onConfirm = {
                launches++
                machine.beginTask(AiEduImportProgress(taskId = "active-1"))
            }
        )
        assertTrue(machine.confirmWithPrompt(id, "导入课表"))
        assertFalse(machine.confirmWithPrompt(id, "重复发送"))
        assertEquals(1, launches)
        assertEquals("active-1", machine.state.value.taskId)
        assertEquals(AiImportPhase.RUNNING, machine.state.value.phase)
    }

    @Test
    fun notificationFailureMustNotHideHistoryWriteFailure() {
        val machine = AiImportSessionMachine()
        machine.beginTask(AiEduImportProgress(taskId = "history"))
        val done = requireNotNull(machine.completeTask("history") { it })
        try {
            machine.failCompletedHistorySave(done, "历史保存失败") {
                throw SecurityException("模拟通知服务异常")
            }
        } catch (_: SecurityException) {
            // Even if notification delivery throws, the session must already be FAILED.
        }
        assertEquals(AiImportPhase.FAILED, machine.state.value.phase)
        assertEquals("历史保存失败", machine.state.value.progress?.error)
    }
}
