package com.xiaomanjun.sleepdownschedule.feature.schedule

import com.xiaomanjun.sleepdownschedule.model.DockAlignment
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class SettingsSaveCoordinatorsTest {

    @Test
    fun globalSettingsRetriesTransientFailureWithoutDroppingUnpersistedFields() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val attempts = AtomicInteger()
            val savedPatches = CopyOnWriteArrayList<GlobalSettingsPatch>()
            val savedCount = AtomicInteger()
            val retryDelays = CopyOnWriteArrayList<Long>()
            val finished = CompletableDeferred<Unit>()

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
                    finished.complete(Unit)
                },
                persistFullGlobal = {},
                onSaved = { savedCount.incrementAndGet() },
                retryDelaysMillis = listOf(10L, 20L),
                waitMillis = { retryDelays += it },
            )

            val initialGeneral = defaultConfig().copy(darkMode = true, dockAlignment = DockAlignment.LEFT)
            val initialNotification = defaultConfig().copy(
                notificationsEnabled = false,
                notificationMode = NotificationMode.LIVE_UPDATE,
                notificationLeadMinutes = 15,
            )
            val newerGeneral = defaultConfig().copy(darkMode = false, dockAlignment = DockAlignment.RIGHT)

            coordinator.enqueueNotification(initialNotification)
            withTimeout(5_000) { firstWriteStarted.await() }
            // While the notification write is in flight and about to fail, a newer general edit arrives.
            coordinator.enqueueGeneral(initialGeneral)
            coordinator.enqueueGeneral(newerGeneral)
            releaseFirstWrite.complete(Unit)

            withTimeout(5_000) { finished.await() }
            assertEquals(listOf(10L), retryDelays)
            assertEquals(1, savedPatches.size)
            val persisted = savedPatches.single()
            // The retried batch keeps the unpersisted notification edit AND the newest general edit.
            assertEquals(initialNotification, persisted.notificationSettings)
            assertEquals(newerGeneral, persisted.generalSettings)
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
            val recovered = CompletableDeferred<Unit>()

            val coordinator = GlobalSettingsSaveCoordinator(
                scope = scope,
                persistPatch = { patch ->
                    attempts.incrementAndGet()
                    if (shouldFail.get() == 1) {
                        throw IOException("disk full")
                    }
                    savedPatches += patch
                    recovered.complete(Unit)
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

            // 1 initial attempt + 2 retries = 3 total attempts, patch is still retained!
            assertEquals(3, attempts.get())
            assertEquals(1, reportedErrors.size)
            assertTrue(coordinator.hasPendingChanges.value)
            assertEquals("disk full", withTimeout(5_000) { firstEmittedFailure.await().message })
            failureCollector.cancel()

            // Once storage recovers, flushPending persists the retained value.
            shouldFail.set(0)
            coordinator.flushPending()
            withTimeout(5_000) { recovered.await() }

            assertEquals(1, savedPatches.size)
            assertEquals(blur, savedPatches.single().homeChromeBlurScale)
            assertFalse(coordinator.hasPendingChanges.value)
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
            // Wait briefly and release the in-flight patch write so mutex serialization is verified.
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
            val done = CompletableDeferred<Unit>()

            val coordinator = PersonalizationSaveCoordinator(
                scope = scope,
                persistSnapshot = { config ->
                    if (attempts.incrementAndGet() == 1) {
                        firstWriteStarted.complete(Unit)
                        releaseFirstWrite.await()
                        throw IOException("transient db lock")
                    }
                    persisted += config
                    if (persisted.size == 2) done.complete(Unit)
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

            withTimeout(5_000) { done.await() }
            assertEquals(setOf(s1New, s2), persisted.toSet())
            // Wallpaper cleanup ran once (for s1New, not for s2).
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
            val recovered = CompletableDeferred<Unit>()

            val coordinator = PersonalizationSaveCoordinator(
                scope = scope,
                persistSnapshot = { config ->
                    if (shouldFail.get() == 1) throw IOException("storage error")
                    persisted += config
                    recovered.complete(Unit)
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
            withTimeout(5_000) { recovered.await() }
            assertEquals(listOf(draft), persisted)
            assertFalse(coordinator.hasPendingChanges.value)
        } finally {
            scope.cancel()
        }
    }
}
