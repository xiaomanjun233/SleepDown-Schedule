package com.xiaomanjun.sleepdownschedule.feature.schedule

import com.xiaomanjun.sleepdownschedule.model.DockAlignment
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class SettingsSaveCoordinatorsTest {

    @Test
    fun siblingCommitCannotSignalIdleWhileNotificationWriteIsInFlight() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val attempts = AtomicInteger()
            var storedMinutes = 10
            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    if (attempts.incrementAndGet() == 1) {
                        started.complete(Unit)
                        release.await()
                        throw IOException("transient")
                    }
                    storedMinutes = requireNotNull(patch.notificationLeadMinutes)
                },
                persistFullGlobal = {},
                waitMillis = {},
            )

            coordinator.enqueuePatch(GlobalSettingsPatch(notificationLeadMinutes = 22))
            withTimeout(5_000) { started.await() }
            coordinator.clearOverriddenFields(GlobalSettingsPatch(notificationsEnabled = false))
            coordinator.flushPending()
            assertTrue(coordinator.hasPendingChanges.value)

            release.complete(Unit)
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(22, storedMinutes)
            assertEquals(2, attempts.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun failedWriteDoesNotRestoreAnExternallyOverriddenField() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val writes = CopyOnWriteArrayList<GlobalSettingsPatch>()
            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    writes += patch
                    if (writes.size == 1) {
                        started.complete(Unit)
                        release.await()
                        throw IOException("transient")
                    }
                },
                persistFullGlobal = {},
                waitMillis = {},
            )

            coordinator.enqueuePatch(GlobalSettingsPatch(notificationsEnabled = true, notificationLeadMinutes = 22))
            withTimeout(5_000) { started.await() }
            coordinator.clearOverriddenFields(GlobalSettingsPatch(notificationsEnabled = false))
            coordinator.enqueuePatch(GlobalSettingsPatch(notificationLeadMinutes = 25))
            release.complete(Unit)
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(GlobalSettingsPatch(notificationLeadMinutes = 25), writes.drop(1).single())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun overridingTheOnlyInFlightFieldWaitsForCompletionWithoutReportingAStaleFailure() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val release = CompletableDeferred<Unit>()
            val failures = mutableListOf<Throwable>()
            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                dispatcher = Dispatchers.Unconfined,
                persistPatch = {
                    release.await()
                    throw IOException("superseded write")
                },
                persistFullGlobal = {},
                retryDelaysMillis = emptyList(),
                onFailure = { failures += it },
            )

            coordinator.enqueuePatch(GlobalSettingsPatch(notificationsEnabled = true))
            coordinator.clearOverriddenFields(GlobalSettingsPatch(notificationsEnabled = false))
            assertTrue(coordinator.hasPendingChanges.value)

            release.complete(Unit)
            assertFalse(coordinator.hasPendingChanges.value)
            assertTrue(failures.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun returningToBaselineDuringAWritePersistsTheNewerEdit() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val writes = CopyOnWriteArrayList<Int>()
            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    writes += requireNotNull(patch.notificationLeadMinutes)
                    started.complete(Unit)
                    release.await()
                },
                persistFullGlobal = {},
            )

            val baseline = defaultConfig().copy(notificationLeadMinutes = 10)
            coordinator.enqueueNotification(baseline.copy(notificationLeadMinutes = 22), baseline)
            withTimeout(5_000) { started.await() }
            coordinator.enqueueNotification(baseline, baseline)
            release.complete(Unit)
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(listOf(22, 10), writes)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun globalSettingsRetriesTransientFailureWithoutDroppingUnpersistedFields() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val attempts = AtomicInteger()
            val savedPatches = CopyOnWriteArrayList<GlobalSettingsPatch>()
            val savedCount = AtomicInteger()
            val retryDelays = CopyOnWriteArrayList<Long>()

            val firstWriteStarted = CompletableDeferred<Unit>()
            val releaseFirstWrite = CompletableDeferred<Unit>()

            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    val attempt = attempts.incrementAndGet()
                    if (attempt == 1) {
                        firstWriteStarted.complete(Unit)
                        releaseFirstWrite.await()
                        throw IOException("SQLite busy")
                    }
                    savedPatches += patch
                },
                persistFullGlobal = {},
                onSaved = { savedCount.incrementAndGet() },
                retryDelaysMillis = listOf(10L, 20L),
                waitMillis = { retryDelays += it },
            )

            val baseline = defaultConfig()
            val initialNotification = baseline.copy(
                notificationsEnabled = false,
                notificationMode = NotificationMode.LIVE_UPDATE,
                notificationLeadMinutes = 15,
            )
            val initialGeneral = baseline.copy(darkMode = true, dockAlignment = DockAlignment.LEFT)
            val newerGeneral = baseline.copy(darkMode = false, dockAlignment = DockAlignment.RIGHT)

            coordinator.enqueueNotification(initialNotification, baseline = baseline)
            withTimeout(5_000) { firstWriteStarted.await() }
            // While the notification write is in flight and about to fail, newer general edits arrive.
            coordinator.enqueueGeneral(initialGeneral, baseline = baseline)
            coordinator.enqueueGeneral(newerGeneral, baseline = baseline)
            releaseFirstWrite.complete(Unit)

            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(listOf(10L), retryDelays)
            assertEquals(1, savedPatches.size)
            val persisted = savedPatches.single()
            // The retried batch keeps the unpersisted notification edits AND the newest general edits.
            assertEquals(false, persisted.notificationsEnabled)
            assertEquals(NotificationMode.LIVE_UPDATE, persisted.notificationMode)
            assertEquals(15, persisted.notificationLeadMinutes)
            assertEquals(false, persisted.darkMode)
            assertEquals(DockAlignment.RIGHT, persisted.dockAlignment)
            assertNull(persisted.hideFromRecents)
            assertEquals(1, savedCount.get())
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun globalSettingsRetainsPatchAfterRetryExhaustionAndFlushesWhenRecovered() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val attempts = AtomicInteger()
            val shouldFail = AtomicInteger(1)
            val savedPatches = CopyOnWriteArrayList<GlobalSettingsPatch>()
            val reportedErrors = CopyOnWriteArrayList<Throwable>()
            val exhausted = CompletableDeferred<Unit>()

            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    attempts.incrementAndGet()
                    if (shouldFail.get() == 1) {
                        throw IOException("disk full")
                    }
                    savedPatches += patch
                },
                persistFullGlobal = {},
                onFailure = { error ->
                    reportedErrors += error
                    exhausted.complete(Unit)
                },
                retryDelaysMillis = listOf(1L, 2L),
                waitMillis = {},
            )

            val blur = 3.5f
            val firstEmittedFailure = CompletableDeferred<Throwable>()
            val failureCollector = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                firstEmittedFailure.complete(coordinator.failures.first())
            }
            coordinator.enqueueHomeChromeBlurScale(blur)
            withTimeout(5_000) { exhausted.await() }

            assertEquals(3, attempts.get())
            assertEquals(1, reportedErrors.size)
            assertTrue(coordinator.hasPendingChanges.value)
            assertEquals("disk full", withTimeout(5_000) { firstEmittedFailure.await().message })
            failureCollector.cancel()

            shouldFail.set(0)
            coordinator.flushPending()
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }

            assertEquals(1, savedPatches.size)
            assertEquals(blur, savedPatches.single().homeChromeBlurScale)
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun clearOverriddenFieldsDropsStalePendingFieldsCommittedExternally() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val shouldFail = AtomicInteger(1)
            val savedPatches = CopyOnWriteArrayList<GlobalSettingsPatch>()
            val exhausted = CompletableDeferred<Unit>()

            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    if (shouldFail.get() == 1) throw IOException("temporary error")
                    savedPatches += patch
                },
                persistFullGlobal = {},
                onFailure = { exhausted.complete(Unit) },
                retryDelaysMillis = emptyList(),
                waitMillis = {},
            )

            val baseline = defaultConfig().copy(notificationsEnabled = true, notificationLeadMinutes = 10)
            coordinator.enqueueNotification(
                baseline.copy(notificationsEnabled = false, notificationLeadMinutes = 20),
                baseline = baseline,
            )
            withTimeout(5_000) { exhausted.await() }
            assertTrue(coordinator.hasPendingChanges.value)

            // Agent later commits notificationsEnabled = true directly; stale notificationsEnabled is cleared,
            // while untouched notificationLeadMinutes = 20 remains queued for flush.
            coordinator.clearOverriddenFields(GlobalSettingsPatch(notificationsEnabled = true))
            shouldFail.set(0)
            coordinator.flushPending()
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }

            assertEquals(1, savedPatches.size)
            assertNull(savedPatches.single().notificationsEnabled)
            assertEquals(20, savedPatches.single().notificationLeadMinutes)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveGlobalSettingsAndFlushSerializesAndSubsumesEarlierPendingPatch() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val events = CopyOnWriteArrayList<String>()
            val patchStarted = CompletableDeferred<Unit>()
            val releasePatch = CompletableDeferred<Unit>()

            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = {
                    events += "patch-start"
                    patchStarted.complete(Unit)
                    releasePatch.await()
                    events += "patch-end"
                },
                persistFullGlobal = {
                    events += "full:${it.darkMode}"
                },
                retryDelaysMillis = emptyList(),
                waitMillis = {},
            )

            coordinator.enqueueGeneral(defaultConfig().copy(darkMode = false))
            withTimeout(5_000) { patchStarted.await() }

            val exitDone = CompletableDeferred<Unit>()
            val exitConfig = defaultConfig().copy(darkMode = true)
            val exitJob = kotlin.concurrent.thread {
                runBlocking {
                    coordinator.saveGlobalSettingsAndFlush(exitConfig)
                    exitDone.complete(Unit)
                }
            }
            Thread.sleep(30)
            releasePatch.complete(Unit)
            withTimeout(5_000) { exitDone.await() }
            exitJob.join()

            assertEquals(listOf("patch-start", "patch-end", "full:true"), events)
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun personalizationRetriesFailureAndPreservesNewestSnapshotPerSchedule() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val attempts = AtomicInteger()
            val persisted = CopyOnWriteArrayList<ScheduleConfigEntity>()
            val wallpaperCleanups = AtomicInteger()
            val firstWriteStarted = CompletableDeferred<Unit>()
            val releaseFirstWrite = CompletableDeferred<Unit>()

            val coordinator = PersonalizationSaveCoordinator(
                scope = scope,
                persistSnapshot = { config ->
                    if (attempts.incrementAndGet() == 1) {
                        firstWriteStarted.complete(Unit)
                        releaseFirstWrite.await()
                        throw IOException("transient db lock")
                    }
                    persisted += config
                    config.wallpaperUri != null
                },
                onWallpaperChanged = { wallpaperCleanups.incrementAndGet() },
                retryDelaysMillis = listOf(1L),
                waitMillis = {},
            )

            val s1Old = defaultConfig(1).copy(cardAlpha = 0.4f)
            val s1New = defaultConfig(1).copy(cardAlpha = 0.9f, wallpaperUri = "content://wall/1")
            val s2 = defaultConfig(2).copy(cardAlpha = 0.6f)

            coordinator.enqueue(s1Old)
            withTimeout(5_000) { firstWriteStarted.await() }
            coordinator.enqueue(s1New)
            coordinator.enqueue(s2)
            releaseFirstWrite.complete(Unit)

            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(setOf(s1New, s2), persisted.toSet())
            assertEquals(1, wallpaperCleanups.get())
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun personalizationSaveAndFlushRetainsSnapshotIfExitWriteFails() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val shouldFail = AtomicInteger(1)
            val persisted = CopyOnWriteArrayList<ScheduleConfigEntity>()

            val coordinator = PersonalizationSaveCoordinator(
                scope = scope,
                persistSnapshot = { config ->
                    if (shouldFail.get() == 1) throw IOException("storage error")
                    persisted += config
                    false
                },
                retryDelaysMillis = emptyList(),
                waitMillis = {},
            )

            val draft = defaultConfig(3).copy(courseCardBlur = 12f)
            val failed = runCatching { coordinator.saveAndFlush(draft) }.isFailure
            assertTrue(failed)
            assertTrue(coordinator.hasPendingChanges.value)

            shouldFail.set(0)
            coordinator.flushPending()
            withTimeout(5_000) { coordinator.hasPendingChanges.first { !it } }
            assertEquals(listOf(draft), persisted)
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }
}
