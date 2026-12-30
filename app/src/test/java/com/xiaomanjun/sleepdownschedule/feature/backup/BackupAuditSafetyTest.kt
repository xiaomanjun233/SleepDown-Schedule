package com.xiaomanjun.sleepdownschedule.feature.backup

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.APP_DATABASE_VERSION
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusUpdateMeta
import com.xiaomanjun.sleepdownschedule.data.local.createAppDatabase
import com.xiaomanjun.sleepdownschedule.data.repository.normalizeConfigForSchedule
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshTerm
import com.xiaomanjun.sleepdownschedule.domain.schedule.computeEffectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.PendingScheduleRefresh
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Targeted regression tests for backup/restore audit issues D01, D02, D13, D14, D15, and L05. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackupAuditSafetyTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var filesRoot: File
    private val databaseName = "backup-audit-${UUID.randomUUID()}.db"
    private val savedEncryptor = CampusCredentialStore.encryptor
    private val savedDecryptor = CampusCredentialStore.decryptor

    @Before
    fun setUp() {
        CampusCredentialStore.encryptor = { it }
        CampusCredentialStore.decryptor = { it }
        filesRoot = Files.createTempDirectory("sleepdown-backup-audit").toFile()
        context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = filesRoot
            override fun getDatabasePath(name: String): File = File(filesRoot, name)
            override fun deleteDatabase(name: String): Boolean =
                android.database.sqlite.SQLiteDatabase.deleteDatabase(getDatabasePath(name))
        }
        database = createAppDatabase(context, databaseName)
        AutoRefreshReviewStore.clear(context)
    }

    @After
    fun tearDown() {
        AutoRefreshReviewStore.clear(context)
        CampusCredentialStore.encryptor = savedEncryptor
        CampusCredentialStore.decryptor = savedDecryptor
        database.close()
        context.deleteDatabase(databaseName)
        filesRoot.deleteRecursively()
    }

    @Test
    fun d13_rejectsOutOfRangeWeeksInValidationAndGuardsDateCalculation() {
        val base = buildRawArchive(totalWeeks = 20, currentWeek = 1)
        val invalidArchives = listOf(
            buildRawArchive(totalWeeks = 0, currentWeek = 0),
            buildRawArchive(totalWeeks = 61, currentWeek = 1),
            buildRawArchive(totalWeeks = 18, currentWeek = 0),
            buildRawArchive(totalWeeks = 18, currentWeek = 19),
        )
        invalidArchives.forEach { invalid ->
            val failure = runCatching { BackupCodec.encode(invalid) }.exceptionOrNull()
            assertTrue("Expected BackupCodecException for ${invalid.data.schedules.single().config.totalWeeks}/${invalid.data.schedules.single().config.currentWeek}",
                failure is BackupCodecException)
        }
        // Valid archive encodes cleanly.
        val bytes = BackupCodec.encode(base)
        assertEquals(1, BackupCodec.decode(bytes).data.schedules.size)

        // Calendar calculation and repository normalization never throw even on legacy totalWeeks = 0.
        assertEquals(
            1,
            computeEffectiveCurrentWeek(
                autoCurrentWeek = false,
                termStartDate = null,
                currentWeek = 0,
                totalWeeks = 0,
                weekStartsOnSunday = false,
                today = LocalDate.of(2026, 9, 1)
            )
        )
        val normalized = normalizeConfigForSchedule(defaultConfig(1).copy(totalWeeks = 0, currentWeek = 0), 1)
        assertEquals(1, normalized.totalWeeks)
        assertEquals(1, normalized.currentWeek)
    }

    @Test
    fun d02_fullRestorePausesStaleCampusRefreshBindingWhilePreservingCredentials(): Unit = runBlocking {
        // Seed existing schedule ID 1 so restore remaps imported schedule to ID 2.
        database.scheduleProfileDao().upsertProfile(ScheduleProfileEntity(1, "Old schedule", true))
        database.configDao().upsertConfig(defaultConfig(1))
        database.configDao().upsertPeriods(listOf(PeriodEntity(1, "08:00", "08:45", 1)))

        CampusCredentialStore.save(context, "swu", mapOf("studentId" to "20260001"))
        CampusCacheStore.updateMeta(context) { it.copy(selectedPackId = "swu") }
        CampusCacheStore.updateMeta(context) {
            it.copy(
                update = CampusUpdateMeta(
                    intervalHours = 24,
                    targetScheduleId = 1,
                    targetRevision = 3L
                )
            )
        }
        AutoRefreshReviewStore.save(
            context,
            PendingScheduleRefresh(
                id = "campus-stale-review",
                scheduleId = 1,
                schoolId = "swu",
                adapterId = "swu",
                bindingId = "campus_pack:swu:${CampusCredentialStore.bindingId(context, "swu")}",
                schoolName = "SWU",
                before = emptyList(),
                beforeOriginalTimes = emptyMap(),
                after = emptyList(),
                beforeTerm = RefreshTerm(totalWeeks = 20, startDate = null),
                afterTerm = RefreshTerm(totalWeeks = 20, startDate = null),
                timingKey = "timing"
            )
        )

        val archive = BackupCodec.decode(BackupCodec.encode(buildRawArchive()))
        val result = BackupRestoreService(context, database).restore(
            archive = archive,
            operationId = "d02-reconcile",
            replaceConfirmed = true
        )

        val restoredSchedules = database.scheduleProfileDao().getProfiles()
        assertEquals(listOf(2), restoredSchedules.map { it.id })
        val meta = CampusCacheStore.loadMeta(context)
        assertNull("Stale target schedule ID must be cleared", meta.update.targetScheduleId)
        assertEquals("Background campus auto-update must be paused", 0, meta.update.intervalHours)
        assertEquals("targetRevision must advance", 4L, meta.update.targetRevision)
        assertNull("Stale campus pending review must be cleared", AutoRefreshReviewStore.loadForCampusPack(context, "swu"))
        assertEquals("20260001", CampusCredentialStore.load(context, "swu")["studentId"])
        assertTrue(result.warnings.any { it.contains("校园课表自动更新已暂停") })
        Unit
    }

    @Test
    fun d01_exportSerializesWithActiveRestoreAndRejectsIncompleteRestoreJournal(): Unit = runBlocking(Dispatchers.IO) {
        val archive = BackupCodec.decode(BackupCodec.encode(buildRawArchive()))
        val reachedAfterDb = CountDownLatch(1)
        val allowContinue = CountDownLatch(1)
        val stopBeforePrefs = IllegalStateException("Crash between Room and preferences commit")

        val restoreJob = async {
            runCatching {
                BackupRestoreService(context, database).restore(
                    archive = archive,
                    operationId = "d01-interleave",
                    replaceConfirmed = true,
                    failureInjector = BackupRestoreFailureInjector { point ->
                        if (point == BackupRestoreFaultPoint.AFTER_DATABASE_COMMIT) {
                            reachedAfterDb.countDown()
                            check(allowContinue.await(10, TimeUnit.SECONDS))
                            throw stopBeforePrefs
                        }
                    }
                )
            }
        }
        try {
            assertTrue(reachedAfterDb.await(10, TimeUnit.SECONDS))
            val exportJob = async(start = CoroutineStart.UNDISPATCHED) {
                runCatching { BackupExportService(context, database).export() }
            }
            assertFalse("Export must wait while restore holds coordinator mutex", exportJob.isCompleted)
            allowContinue.countDown()
            assertEquals(stopBeforePrefs.message, withTimeout(10_000L) { restoreJob.await() }.exceptionOrNull()?.message)
            val exportError = withTimeout(10_000L) { exportJob.await() }.exceptionOrNull()
            assertTrue(
                "Export after incomplete DB_COMMITTED restore must be blocked, got: $exportError",
                exportError is BackupExportBlockedByRestoreException
            )
        } finally {
            allowContinue.countDown()
            withTimeout(10_000L) { restoreJob.join() }
        }
        Unit
    }

    @Test
    fun d14_and_d15_corruptJournalIsDiagnosedQuarantinedAndFinalizationFailuresReported(): Unit = runBlocking {
        // Seed a corrupt restore marker under .sleepdown_restore/
        val corruptDir = File(filesRoot, ".sleepdown_restore/corrupt-op-1").apply { mkdirs() }
        File(corruptDir, "marker.json").writeText("{corrupt json")

        val service = BackupRestoreService(context, database)
        val resumed = service.resumePending()
        assertEquals(1, resumed.size)
        assertTrue(resumed.single().corruptJournalDetected)
        assertFalse(resumed.single().isFinalized)

        val diagnostics = service.inspectPendingRestores()
        assertEquals(1, diagnostics.size)
        assertEquals(PendingRestoreIssueKind.CORRUPT_JOURNAL, diagnostics.single().kind)
        assertFalse(diagnostics.single().databaseHasRestoreReceipt)

        val archive = BackupCodec.decode(BackupCodec.encode(buildRawArchive()))
        val blockedError = runCatching {
            service.restore(archive, "after-corrupt", replaceConfirmed = true)
        }.exceptionOrNull()
        assertTrue(blockedError is BackupRestorePendingException && blockedError.isCorrupt)

        val resolved = service.acknowledgeAndQuarantineCorruptJournal("corrupt-op-1")
        assertNotNull(resolved.quarantinedPath)
        assertTrue("Corrupt marker must be preserved in quarantine", File(resolved.quarantinedPath!!, "marker.json").isFile)
        assertFalse("Corrupt directory must leave active restore dir", corruptDir.exists())
        assertTrue(service.inspectPendingRestores().isEmpty())

        // Now a normal restore is unblocked; in Robolectric test Application, widget refresh fails
        // and D15 surfaces PREFS_COMMITTED + explicit finalizationFailures list.
        val result = service.restore(archive, "after-quarantine", replaceConfirmed = true)
        assertEquals(BackupRestoreState.PREFS_COMMITTED, result.state)
        assertFalse(result.isFinalized)
        assertTrue("Expected explicit finalization failure items: $result", result.finalizationFailures.isNotEmpty())
        Unit
    }

    @Test
    fun l05_streamingVerifyAndDiskStagedRestoreAvoidInMemoryAssetBytes(): Unit = runBlocking {
        val raw = buildRawArchive()
        val zipBytes = BackupCodec.encode(raw)

        // Streaming verify succeeds without decoding assets into heap.
        val verifiedManifest = BackupCodec.verify(ByteArrayInputStream(zipBytes))
        assertEquals(1, verifiedManifest.assetCount)

        // Corrupted archive fails streaming verify.
        val corrupted = zipBytes.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 0xFF).toByte() }
        assertTrue(runCatching { BackupCodec.verify(ByteArrayInputStream(corrupted)) }.isFailure)

        // Disk-staged decode holds stagedFile references and null bytes.
        val stagingDir = File(filesRoot, "preview_staging/test_stage")
        val stagedArchive = BackupCodec.decodeToStaging(ByteArrayInputStream(zipBytes), stagingDir)
        try {
            val asset = stagedArchive.assets.single()
            assertNull("Disk-staged archive must not retain asset ByteArray in RAM", asset.bytes)
            assertNotNull("Disk-staged archive must reference stagedFile", asset.stagedFile)
            assertTrue(asset.stagedFile!!.isFile)
            assertTrue(asset.isPresent)

            val result = BackupRestoreService(context, database).restore(
                archive = stagedArchive,
                operationId = "l05-staged-restore",
                replaceConfirmed = true
            )
            assertTrue(result.state >= BackupRestoreState.PREFS_COMMITTED)
            val restoredUri = database.configDao().getAllConfigs().single().wallpaperUri
            assertNotNull(restoredUri)
            val restoredFile = File(requireNotNull(Uri.parse(restoredUri).path))
            assertTrue(restoredFile.isFile)
            assertArrayEquals(WALLPAPER_BYTES, restoredFile.readBytes())
        } finally {
            stagedArchive.releaseStaging()
        }
        assertFalse("Preview staging directory must be removed after release", stagingDir.exists())
        Unit
    }

    private fun buildRawArchive(totalWeeks: Int = 20, currentWeek: Int = 1): BackupArchive =
        BackupExportMapper.toArchive(
            metadata = BackupSourceMetadata(
                createdAt = "2026-10-10T00:00:00Z",
                sourceAppVersionName = "test",
                sourceVersionCode = 1,
                sourcePackageName = context.packageName,
                sourceDatabaseVersion = APP_DATABASE_VERSION,
                devicePlatform = "Android"
            ),
            snapshot = BackupRoomSnapshot(
                schedules = listOf(ScheduleProfileEntity(7, "Restored schedule", true)),
                configs = listOf(
                    defaultConfig(7).copy(
                        totalWeeks = totalWeeks,
                        currentWeek = currentWeek,
                        wallpaperUri = "content://test/wallpaper",
                        notificationsEnabled = false
                    )
                ),
                periods = listOf(PeriodEntity(1, "08:00", "08:45", 7))
            ),
            preferences = BackupPreferences(BackupFormatV1.PREFERENCES_VERSION),
            assetInputs = listOf(
                BackupExportAssetInput(
                    sourceKey = "schedule-wallpaper:7:content://test/wallpaper",
                    bytes = WALLPAPER_BYTES,
                    mediaType = "image/png"
                )
            )
        )

    private companion object {
        val WALLPAPER_BYTES = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 1, 2, 3, 4, 5, 6)
    }
}
