package com.xiaomanjun.sleepdownschedule.feature.backup
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository

import com.xiaomanjun.sleepdownschedule.feature.schedule.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleWorker
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.RefreshConnection

import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler

import com.xiaomanjun.sleepdownschedule.feature.agent.*

import com.xiaomanjun.sleepdownschedule.core.identity.AppIdentity

import android.content.Context
import androidx.room.withTransaction
import androidx.work.WorkManager
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import com.xiaomanjun.sleepdownschedule.feature.agent.orphanedAgentAttachmentNames
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceRepository

enum class BackupRestoreFaultPoint {
    AFTER_VALIDATED,
    AFTER_STAGED,
    BEFORE_DATABASE_COMMIT,
    AFTER_DATABASE_COMMIT,
    BEFORE_PREFERENCES_COMMIT,
    AFTER_PREFERENCES_COMMIT,
    BEFORE_CLEANUP
}

fun interface BackupRestoreFailureInjector {
    fun check(point: BackupRestoreFaultPoint)
}

object NoBackupRestoreFailureInjector : BackupRestoreFailureInjector {
    override fun check(point: BackupRestoreFaultPoint) = Unit
}

class BackupRestoreRequiresConfirmationException(message: String) : IllegalStateException(message)

class BackupRestorePendingException(
    val operationId: String,
    val isCorrupt: Boolean,
    message: String
) : IllegalStateException(message)

data class BackupRestoreResult(
    val operationId: String,
    val state: BackupRestoreState,
    val warnings: List<String> = emptyList(),
    val resumed: Boolean = false,
    val finalizationFailures: List<String> = emptyList(),
    val corruptJournalDetected: Boolean = false
) {
    val isFinalized: Boolean
        get() = state == BackupRestoreState.FINALIZED && !corruptJournalDetected
}

internal fun hasUncommittedRestoreJournal(filesDir: File): Boolean {
    val root = File(filesDir, ".sleepdown_restore")
    if (!root.isDirectory) return false
    return root.listFiles().orEmpty()
        .filter(File::isDirectory)
        .any { directory ->
            try {
                val journal = BackupRestoreJournal(filesDir, directory.name)
                val marker = journal.readMarker()
                marker != null && marker.state != BackupRestoreState.FINALIZED
            } catch (_: Exception) {
                true
            }
        }
}

/**
 * Orchestrates the frozen READ_ONLY → VALIDATED → STAGED → DB_COMMITTED → PREFS_COMMITTED →
 * FINALIZED boundary. The service intentionally has no UI dependency; Preview/confirmation calls
 * this service only after the user has explicitly accepted Replace.
 */
class BackupRestoreService(
    context: Context,
    private val database: AppDatabase
) {
    private val appContext = context.applicationContext

    suspend fun readTargetSnapshot(): BackupImportTargetSnapshot {
        com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository(database)
            .migrateLegacyPeriodSchemeLibrary(appContext)
        return database.withTransaction {
            val knownPreferenceFiles = listOf(
                "app_icon_preferences", "day_agent_preferences", "ai_import_settings", "ai_import_history"
            )
            BackupImportTargetSnapshot(
                scheduleIds = database.scheduleProfileDao().getProfiles().mapTo(linkedSetOf()) { it.id },
                courseIds = database.courseDao().getAllCourses().mapTo(linkedSetOf()) { it.id },
                schemeIds = database.periodSchemeDao().getAllSchemes().mapTo(linkedSetOf()) { it.id },
                messageIds = database.agentDao().getAllMessages().mapTo(linkedSetOf()) { it.id },
                hasPreferences = knownPreferenceFiles.any {
                    appContext.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty()
                } || AiImportHistoryStore.loadForBackup(appContext).isNotEmpty(),
                hasWidgetAppearances = database.widgetAppearanceDao().getAll().isNotEmpty()
            )
        }
    }

    suspend fun restore(
        archive: DecodedBackupArchive,
        operationId: String = newBackupRestoreOperationId(),
        replaceConfirmed: Boolean,
        existingTarget: BackupImportTargetSnapshot? = null,
        failureInjector: BackupRestoreFailureInjector = NoBackupRestoreFailureInjector
    ): BackupRestoreResult = BackupRestoreCoordinator.restore {
        withContext(Dispatchers.IO) {
            requireNoOtherPendingRestore(operationId)
            restoreExclusive(archive, operationId, replaceConfirmed, existingTarget, failureInjector)
        }
    }

    private fun requireNoOtherPendingRestore(operationId: String) {
        // A failed operation can retain committed/uncertain state or files awaiting rollback.
        // Do not let a later restore reuse those files before recovery has retired that journal.
        File(appContext.filesDir, ".sleepdown_restore").listFiles().orEmpty()
            .filter { it.isDirectory && it.name != operationId }
            .forEach { directory ->
                val marker = try {
                    BackupRestoreJournal(appContext.filesDir, directory.name).readMarker()
                } catch (error: Exception) {
                    throw BackupRestorePendingException(
                        operationId = directory.name,
                        isCorrupt = true,
                        message = "检测到损坏的历史恢复日志（${directory.name}），请先在「备份与恢复」页核对提交状态并处理后再试"
                    )
                }
                if (marker != null && marker.state != BackupRestoreState.FINALIZED) {
                    throw BackupRestorePendingException(
                        operationId = directory.name,
                        isCorrupt = false,
                        message = "上次恢复尚未完成，请先在「备份与恢复」页重试收尾后再试"
                    )
                }
            }
    }

    /** Reports incomplete or corrupt journals together with Room commit receipts for safe user action. */
    suspend fun inspectPendingRestores(): List<PendingRestoreDiagnostic> = BackupRestoreCoordinator.recover {
        withContext(Dispatchers.IO) {
            val root = File(appContext.filesDir, ".sleepdown_restore")
            if (!root.isDirectory) return@withContext emptyList()
            val hasRestoreReceipt = runCatching {
                database.commitReceiptDao().lastCommit(LocalCommitReceipt.RESTORE) != null
            }.getOrDefault(false)
            root.listFiles().orEmpty()
                .filter(File::isDirectory)
                .mapNotNull { directory ->
                    val operationId = directory.name
                    val journal = runCatching { BackupRestoreJournal(appContext.filesDir, operationId) }.getOrNull()
                    if (journal == null) {
                        return@mapNotNull PendingRestoreDiagnostic(
                            operationId = operationId,
                            kind = PendingRestoreIssueKind.CORRUPT_JOURNAL,
                            state = null,
                            message = "恢复日志目录名无效：$operationId",
                            databaseHasRestoreReceipt = hasRestoreReceipt
                        )
                    }
                    try {
                        val marker = journal.readMarker()
                        when {
                            marker == null -> null
                            marker.state == BackupRestoreState.FINALIZED -> null
                            marker.state.ordinal >= BackupRestoreState.DB_COMMITTED.ordinal -> PendingRestoreDiagnostic(
                                operationId = operationId,
                                kind = PendingRestoreIssueKind.INCOMPLETE_FINALIZATION,
                                state = marker.state,
                                message = "数据已提交，但部分恢复收尾步骤尚未完成，可安全重试收尾。",
                                databaseHasRestoreReceipt = hasRestoreReceipt
                            )
                            else -> PendingRestoreDiagnostic(
                                operationId = operationId,
                                kind = PendingRestoreIssueKind.UNCERTAIN_COMMIT,
                                state = marker.state,
                                message = "上次恢复在提交阶段中断，请先核对当前数据后重试恢复。",
                                databaseHasRestoreReceipt = hasRestoreReceipt
                            )
                        }
                    } catch (error: Exception) {
                        PendingRestoreDiagnostic(
                            operationId = operationId,
                            kind = PendingRestoreIssueKind.CORRUPT_JOURNAL,
                            state = null,
                            message = error.message ?: "恢复日志损坏，无法解析上次恢复状态",
                            databaseHasRestoreReceipt = hasRestoreReceipt
                        )
                    }
                }
        }
    }

    /**
     * Preserves a corrupt journal under `.sleepdown_restore_quarantine/` after checking Room's
     * commit receipt, unblocking future restores without silently discarding evidence or replaying DB writes.
     */
    suspend fun acknowledgeAndQuarantineCorruptJournal(operationId: String): PendingRestoreDiagnostic =
        BackupRestoreCoordinator.recover {
            withContext(Dispatchers.IO) {
                val journal = BackupRestoreJournal(appContext.filesDir, operationId)
                val markerResult = runCatching { journal.readMarker() }
                check(markerResult.isFailure) { "该恢复日志未损坏，请改用重试收尾继续处理" }
                val hasRestoreReceipt = runCatching {
                    database.commitReceiptDao().lastCommit(LocalCommitReceipt.RESTORE) != null
                }.getOrDefault(false)
                val quarantined = journal.quarantineOperation()
                if (hasRestoreReceipt) {
                    runCatching {
                        ScheduleRepository(database).ensureDefaults()
                        if (appContext is ScheduleDataOwner) {
                            NotificationScheduler.refreshLatest(appContext)
                        } else {
                            NotificationScheduler.refreshToday(appContext, ScheduleRepository(database).activeSnapshot())
                        }
                    }
                    runCatching { WidgetUpdates.refreshAllAsync(appContext) }
                }
                PendingRestoreDiagnostic(
                    operationId = operationId,
                    kind = PendingRestoreIssueKind.CORRUPT_JOURNAL,
                    state = null,
                    message = if (hasRestoreReceipt) {
                        "已保留损坏日志并核对数据库恢复回执，当前课表数据可正常继续使用或重新恢复。"
                    } else {
                        "已保留损坏日志，数据库中未发现已提交的恢复回执，现有数据未被覆盖。"
                    },
                    databaseHasRestoreReceipt = hasRestoreReceipt,
                    quarantinedPath = quarantined.path
                )
            }
        }

    /** Only called while the coordinator owns both the journal and the live restore files. */
    private suspend fun restoreExclusive(
        archive: DecodedBackupArchive,
        operationId: String,
        replaceConfirmed: Boolean,
        existingTarget: BackupImportTargetSnapshot? = null,
        failureInjector: BackupRestoreFailureInjector
    ): BackupRestoreResult {
        AppIdentity.requireTrustedBackupSource(
            archive.manifest.sourcePackageName,
            appContext.packageName
        )
        com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository(database)
            .migrateLegacyPeriodSchemeLibrary(appContext)
        val journal = BackupRestoreJournal(appContext.filesDir, operationId)
        val fingerprint = archiveFingerprint(archive)
        var marker = journal.readMarker()
        if (marker == null) {
            val target = existingTarget ?: readTargetSnapshot()
            val plan = BackupImportPlanBuilder.build(archive, operationId, target)
            if (plan.requiresExplicitReplaceConfirmation && !replaceConfirmed) {
                throw BackupRestoreRequiresConfirmationException("当前应用已有数据，恢复前必须明确确认 Replace")
            }
            marker = BackupRestoreMarker(
                operationId = operationId,
                archiveFingerprint = fingerprint,
                state = BackupRestoreState.READ_ONLY,
                plan = plan
            )
            journal.writeMarker(marker)
            journal.writePreferences(archive.preferences)
            journal.writePayload(BackupRestorePayload.fromArchive(archive))
            marker = marker.copy(state = BackupRestoreState.VALIDATED)
            journal.writeMarker(marker)
        } else {
            require(marker.archiveFingerprint == fingerprint) {
                "同一 restore operationId 不能替换为另一份备份"
            }
        }

        if (marker.state == BackupRestoreState.STAGED && marker.dbCommitStarted) {
            return recoverCommit(journal, marker, failureInjector).also {
                if (it.state == BackupRestoreState.STAGED) {
                    throw BackupRestoreRequiresConfirmationException(it.warnings.single())
                }
            }
        }
        if (marker.state == BackupRestoreState.FINALIZED) {
            return BackupRestoreResult(
                operationId = operationId,
                state = BackupRestoreState.FINALIZED,
                warnings = planWarnings(marker.plan),
                resumed = true
            )
        }

        failureInjector.check(BackupRestoreFaultPoint.AFTER_VALIDATED)
        var dbMayBeCommitted = marker.state.ordinal >= BackupRestoreState.DB_COMMITTED.ordinal
        var createdPathsInMemory = emptySet<String>()
        return try {
            if (marker.state.ordinal < BackupRestoreState.DB_COMMITTED.ordinal) {
                val stage = BackupAssetStager.stage(appContext.filesDir, archive, operationId)
                val restoredAssets = BackupPrivateAssetRestorer.prepare(
                    context = appContext,
                    operationId = operationId,
                    archive = archive,
                    stage = stage
                )
                createdPathsInMemory = restoredAssets.newlyCreatedPaths
                val rows = BackupRoomRestoreMapper.map(
                    archive = archive,
                    plan = marker.plan,
                    assetUrisById = restoredAssets.urisByAssetId,
                    attachmentFileNamesByAssetId = restoredAssets.attachmentFileNamesByAssetId
                )
                marker = marker.copy(
                    state = BackupRestoreState.STAGED,
                    finalAssetPathsById = restoredAssets.pathsByAssetId,
                    newlyCreatedAssetPaths = restoredAssets.newlyCreatedPaths,
                    dbCommitStarted = false,
                    readOnlyAgentMessageIdsBySchedule = rows.readOnlyAgentMessageIdsBySchedule,
                )
                journal.writeMarker(marker)
                failureInjector.check(BackupRestoreFaultPoint.AFTER_STAGED)
                failureInjector.check(BackupRestoreFaultPoint.BEFORE_DATABASE_COMMIT)
                val commitToken = UUID.randomUUID().toString()
                marker = marker.copy(dbCommitStarted = true, commitToken = commitToken)
                journal.writeMarker(marker)
                BackupRoomReplaceTransaction(database).replace(rows, commitToken)
                dbMayBeCommitted = true
                marker = marker.copy(
                    state = BackupRestoreState.DB_COMMITTED,
                    dbCommitStarted = false,
                    sharedSchemeGraphCommitted = true
                )
                journal.writeMarker(marker)
                failureInjector.check(BackupRestoreFaultPoint.AFTER_DATABASE_COMMIT)
            }
            finishCommitted(
                journal = journal,
                marker = marker,
                failureInjector = failureInjector,
                resumed = false
            )
        } catch (error: Throwable) {
            val commitUncertain = dbMayBeCommitted || marker.dbCommitStarted ||
                marker.state.ordinal >= BackupRestoreState.DB_COMMITTED.ordinal
            if (!commitUncertain) {
                val paths = marker.newlyCreatedAssetPaths + createdPathsInMemory
                runCatching { BackupPrivateAssetRestorer.deleteNewlyCreatedFiles(paths, appContext) }
                runCatching { journal.deleteOperation() }
            }
            throw error
        }
    }

    /**
     * Called from Application startup; only journaled, already-confirmed operations are resumed.
     * Startup's unreferenced-file cleanup must share ownership so it cannot delete live staging.
     */
    suspend fun resumePending(afterRecovery: suspend () -> Unit = {}): List<BackupRestoreResult> =
        BackupRestoreCoordinator.recover {
            withContext(Dispatchers.IO) {
                val results = resumePendingExclusive()
                afterRecovery()
                results
            }
        }

    private suspend fun resumePendingExclusive(): List<BackupRestoreResult> {
        val root = File(appContext.filesDir, ".sleepdown_restore")
        if (!root.isDirectory) return emptyList()
        return root.listFiles().orEmpty()
            .filter(File::isDirectory)
            .mapNotNull { operationDirectory ->
                val operationId = operationDirectory.name
                val journal = try {
                    BackupRestoreJournal(appContext.filesDir, operationId)
                } catch (error: Exception) {
                    return@mapNotNull BackupRestoreResult(
                        operationId = operationId,
                        state = BackupRestoreState.READ_ONLY,
                        warnings = listOf("检测到损坏的恢复日志（$operationId），已保留现场待在备份与恢复页核对处理"),
                        resumed = true,
                        corruptJournalDetected = true
                    )
                }
                val marker = try {
                    journal.readMarker()
                } catch (error: Exception) {
                    val hasReceipt = runCatching {
                        database.commitReceiptDao().lastCommit(LocalCommitReceipt.RESTORE) != null
                    }.getOrDefault(false)
                    val receiptHint = if (hasReceipt) "数据库存在历史恢复回执" else "数据库未记录已提交回执"
                    return@mapNotNull BackupRestoreResult(
                        operationId = operationId,
                        state = BackupRestoreState.READ_ONLY,
                        warnings = listOf("检测到损坏的恢复日志（$operationId，$receiptHint），已保留现场待在备份与恢复页核对处理"),
                        resumed = true,
                        corruptJournalDetected = true
                    )
                } ?: return@mapNotNull null
                runCatching {
                    when {
                        marker.state == BackupRestoreState.FINALIZED -> {
                            runCatching { journal.deleteOperation() }
                            BackupRestoreResult(operationId, BackupRestoreState.FINALIZED, resumed = true)
                        }
                        marker.state.ordinal < BackupRestoreState.DB_COMMITTED.ordinal &&
                            !marker.dbCommitStarted -> {
                            BackupPrivateAssetRestorer.deleteNewlyCreatedFiles(
                                marker.newlyCreatedAssetPaths,
                                appContext
                            )
                            journal.deleteOperation()
                            BackupRestoreResult(
                                operationId,
                                marker.state,
                                warnings = listOf("未提交的 restore staging 已安全清理"),
                                resumed = true
                            )
                        }
                        marker.state.ordinal < BackupRestoreState.DB_COMMITTED.ordinal -> {
                            recoverCommit(journal, marker, NoBackupRestoreFailureInjector)
                        }
                        else -> finishCommitted(
                            journal = journal,
                            marker = marker,
                            failureInjector = NoBackupRestoreFailureInjector,
                            resumed = true
                        )
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    BackupRestoreResult(
                        operationId = operationId,
                        state = marker.state,
                        warnings = listOf("restore resume 失败：${error.message.orEmpty()}"),
                        resumed = true
                    )
                }
            }
    }

    private suspend fun finishCommitted(
        journal: BackupRestoreJournal,
        marker: BackupRestoreMarker,
        failureInjector: BackupRestoreFailureInjector,
        resumed: Boolean
    ): BackupRestoreResult {
        var current = marker
        val warnings = planWarnings(current.plan).toMutableList()
        if (!current.sharedSchemeGraphCommitted) {
            // A previous app version may have committed its schedule rows and stopped before
            // applying the preference-only library. Finish that import in Room, without replacing
            // the already committed schedules or relying on the retired preference writer.
            val payload = journal.readPayload()
            if (payload.data.sharedPeriodSchemes == null && payload.preferences.savedPeriodSchemes != null) {
                val libraryArchive = DecodedBackupArchive(payload.manifest,
                    payload.data.copy(schedules = emptyList(), widgetAppearances = emptyList()),
                    BackupPreferences(BackupFormatV1.PREFERENCES_VERSION,
                        savedPeriodSchemes = payload.preferences.savedPeriodSchemes), payload.checksums, emptyList())
                val libraryPlan = BackupImportPlanBuilder.build(libraryArchive, current.operationId,
                    BackupImportTargetSnapshot(schemeIds = database.periodSchemeDao().getAllSchemes().mapTo(linkedSetOf()) { it.id }))
                val rows = BackupRoomRestoreMapper.map(libraryArchive, libraryPlan)
                database.withTransaction {
                    val dao = database.periodSchemeDao()
                    val merge = mergeBackupSchemeRows(dao.getAllSchemes(), dao.getAllTimes(),
                        rows.periodSchemes, rows.periodSchemeTimes, current.operationId)
                    if (merge.additions.isNotEmpty()) dao.upsertSchemes(merge.additions)
                    if (merge.times.isNotEmpty()) dao.upsertTimes(merge.times)
                }
            }
            current = current.copy(sharedSchemeGraphCommitted = true)
            journal.writeMarker(current)
        }
        if (current.state.ordinal < BackupRestoreState.PREFS_COMMITTED.ordinal) {
            failureInjector.check(BackupRestoreFaultPoint.BEFORE_PREFERENCES_COMMIT)
            val preferences = journal.readPreferences()
            val files = finalFiles(current.finalAssetPathsById)
            BackupPreferencesApplier.apply(
                context = appContext,
                preferences = preferences,
                scheduleRoomIdsByStableId = current.plan.scheduleIds,
                finalAssetFilesById = files,
                messageRoomIdsByStableId = current.plan.messageIds,
                readOnlyAgentMessageIdsBySchedule = current.readOnlyAgentMessageIdsBySchedule,
            )
            current = current.copy(state = BackupRestoreState.PREFS_COMMITTED)
            journal.writeMarker(current)
            failureInjector.check(BackupRestoreFaultPoint.AFTER_PREFERENCES_COMMIT)
        }
        if (current.state == BackupRestoreState.PREFS_COMMITTED) {
            failureInjector.check(BackupRestoreFaultPoint.BEFORE_CLEANUP)
            val cleanup = cleanupCommittedState(journal, current)
            warnings += cleanup.notices
            if (cleanup.failures.isNotEmpty()) {
                warnings += cleanup.failures
                return BackupRestoreResult(
                    operationId = current.operationId,
                    state = BackupRestoreState.PREFS_COMMITTED,
                    warnings = warnings,
                    resumed = resumed,
                    finalizationFailures = cleanup.failures
                )
            }
            current = current.copy(state = BackupRestoreState.FINALIZED)
            journal.writeMarker(current)
            runCatching { journal.deleteOperation() }
                .onFailure { warnings += "restore staging 清理失败：${it.message.orEmpty()}" }
        }
        return BackupRestoreResult(
            operationId = current.operationId,
            state = current.state,
            warnings = warnings,
            resumed = resumed
        )
    }

    private data class CleanupOutcome(
        val failures: List<String>,
        val notices: List<String>
    )

    private suspend fun cleanupCommittedState(
        journal: BackupRestoreJournal,
        marker: BackupRestoreMarker
    ): CleanupOutcome = withContext(Dispatchers.IO) {
        val failures = mutableListOf<String>()
        val notices = mutableListOf<String>()
        suspend fun guarded(label: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (error: Throwable) {
                failures += "$label：${error.message.orEmpty()}"
            }
        }
        guarded("课表壁纸清理失败") {
            val referenced = database.configDao().getAllConfigs().mapNotNull { it.wallpaperUri }
            cleanupUnreferencedScheduleWallpapers(appContext, referenced)
        }
        guarded("widget 壁纸清理失败") {
            WidgetAppearanceRepository(appContext, database).run {
                ensureDefaults()
                cleanupUnreferencedFiles()
            }
        }
        guarded("Agent 附件清理失败") {
            val referenced = database.agentDao().getAllMessageContents()
                .flatMap { parseAgentMessageContent(it).attachmentFileNames }
                .toSet()
            val directory = File(appContext.filesDir, "agent_attachments")
            val existing = directory.listFiles().orEmpty().filter(File::isFile).mapTo(linkedSetOf()) { it.name }
            orphanedAgentAttachmentNames(existing, referenced).forEach { File(directory, it).delete() }
        }
        guarded("AI history context 清理失败") {
            val retained = journal.readPreferences().aiImportHistory.mapTo(linkedSetOf()) { it.id }
            AiImportHistoryStore.cleanupUnreferencedContextFiles(appContext, retained)
        }
        guarded("schedule snapshot 清理失败") {
            val ids = database.scheduleProfileDao().getProfiles().map { it.id }
            // Snapshot files are derived caches and are intentionally not part of the archive.
            ScheduleSnapshotStore.cleanupUnreferenced(appContext, ids)
        }
        guarded("自动刷新绑定协调失败") {
            val restoredIds = database.scheduleProfileDao().getProfiles().mapTo(hashSetOf()) { it.id }
            val forceReset = marker.plan.requiresExplicitReplaceConfirmation
            val eduProfile = AutoRefreshScheduleStore.load(appContext)
            if (eduProfile != null && (eduProfile.scheduleId !in restoredIds || forceReset)) {
                val updated = AutoRefreshScheduleStore.update(appContext) { current ->
                    current.copy(
                        automatic = false,
                        connection = if (current.connection == RefreshConnection.Ready) {
                            RefreshConnection.ScheduleMissing
                        } else {
                            current.connection
                        },
                        lastResult = "备份恢复后课表已替换，请重新选择自动刷新目标课表"
                    )
                }
                AutoRefreshReviewStore.clearEdu(appContext, eduProfile.bindingId)
                runCatching { AutoRefreshScheduleWorker.updateSchedule(appContext, updated) }
                notices += "教务自动刷新已暂停（登录凭据已保留），请重新选择目标课表"
            }
            val pausedCampusPack = CampusCacheStore.pauseTimetableAutoUpdateForRestore(
                context = appContext,
                restoredScheduleIds = restoredIds,
                forceReset = forceReset
            )
            if (pausedCampusPack != null) {
                AutoRefreshReviewStore.clearCampusPack(appContext, pausedCampusPack)
                runCatching {
                    WorkManager.getInstance(appContext)
                        .cancelUniqueWork(CampusCacheStore.CampusTimetableAutoRefreshWorkName)
                }
                notices += "校园课表自动更新已暂停（账号凭据已保留），请重新选择目标课表"
            }
        }
        guarded("未引用 restore 辅助资源清理失败") {
            marker.finalAssetPathsById.values
                .map(::File)
                .filter { it.parentFile?.name == "sleepdown_restore_assets" }
                .forEach { if (it.isFile) it.delete() }
        }
        guarded("课程提醒刷新失败") {
            ScheduleRepository(database).ensureDefaults()
            if (appContext is ScheduleDataOwner) {
                NotificationScheduler.refreshLatest(appContext)
            } else {
                val snapshot = ScheduleRepository(database).activeSnapshot()
                NotificationScheduler.refreshToday(appContext, snapshot)
            }
        }
        guarded("桌面小组件刷新失败") {
            val report = WidgetUpdates.refreshAll(appContext)
            if (report.hasFailures) {
                throw IllegalStateException(report.failures.joinToString("；") { it.reason })
            }
        }
        CleanupOutcome(failures = failures, notices = notices)
    }

    private fun finalFiles(paths: Map<String, String>): Map<String, File> {
        val root = appContext.filesDir.canonicalFile
        return paths.mapValues { (_, path) ->
            val file = File(path).canonicalFile
            val rootPath = root.path
            require(file.path == rootPath || file.path.startsWith(rootPath + File.separator)) {
                "restore final asset 路径越界"
            }
            file
        }
    }

    // Never replay a replace from disk. A later course edit can already have committed.
    private suspend fun recoverCommit(
        journal: BackupRestoreJournal,
        marker: BackupRestoreMarker,
        failureInjector: BackupRestoreFailureInjector
    ): BackupRestoreResult {
        if (marker.commitToken == null || marker.commitToken != database.commitReceiptDao().lastCommit(LocalCommitReceipt.RESTORE)) {
            // Older journals cannot prove whether the live assets are referenced.
            // Retire staging only in that case, leaving live files for reference-aware cleanup.
            if (marker.commitToken != null) {
                BackupPrivateAssetRestorer.deleteNewlyCreatedFiles(marker.newlyCreatedAssetPaths, appContext)
            }
            journal.deleteOperation()
            return BackupRestoreResult(marker.operationId, BackupRestoreState.STAGED,
                warnings = listOf("上次恢复中断，未再次覆盖课表，请检查当前数据后重新确认恢复"), resumed = true)
        }
        val committed = marker.copy(state = BackupRestoreState.DB_COMMITTED,
            dbCommitStarted = false, sharedSchemeGraphCommitted = true)
        journal.writeMarker(committed)
        return finishCommitted(journal, committed, failureInjector, resumed = true)
    }

    private fun planWarnings(plan: BackupImportPlan): List<String> = plan.warnings.map { it.message }

    private fun archiveFingerprint(archive: DecodedBackupArchive): String {
        val material = buildString {
            append(archive.manifest.formatVersion).append('|')
            append(archive.manifest.createdAt).append('|')
            archive.checksums.entries.toSortedMap().forEach { (name, digest) ->
                append(name).append('=').append(digest).append(';')
            }
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

}

internal fun newBackupRestoreOperationId(): String = "restore_${UUID.randomUUID()}"

/** Naming alias used by the future SAF/UI integration without duplicating restore semantics. */
typealias BackupService = BackupRestoreService
