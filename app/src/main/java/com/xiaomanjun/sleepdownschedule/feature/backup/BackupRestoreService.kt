package com.xiaomanjun.sleepdownschedule.feature.backup
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository

import com.xiaomanjun.sleepdownschedule.feature.schedule.*

import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler

import com.xiaomanjun.sleepdownschedule.feature.agent.*

import com.xiaomanjun.sleepdownschedule.core.identity.AppIdentity

import android.content.Context
import androidx.room.withTransaction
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

data class BackupRestoreResult(
    val operationId: String,
    val state: BackupRestoreState,
    val warnings: List<String> = emptyList(),
    val resumed: Boolean = false
)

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
                val marker = BackupRestoreJournal(appContext.filesDir, directory.name).readMarker()
                check(marker == null || marker.state == BackupRestoreState.FINALIZED) {
                    "上次恢复尚未完成，请重新打开 SleepDown 完成恢复后再试"
                }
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
                    dbCommitStarted = false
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
                val journal = runCatching { BackupRestoreJournal(appContext.filesDir, operationId) }
                    .getOrNull() ?: return@mapNotNull null
                val marker = runCatching { journal.readMarker() }.getOrNull() ?: return@mapNotNull null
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
                finalAssetFilesById = files
            )
            current = current.copy(state = BackupRestoreState.PREFS_COMMITTED)
            journal.writeMarker(current)
            failureInjector.check(BackupRestoreFaultPoint.AFTER_PREFERENCES_COMMIT)
        }
        if (current.state == BackupRestoreState.PREFS_COMMITTED) {
            failureInjector.check(BackupRestoreFaultPoint.BEFORE_CLEANUP)
            val cleanupWarnings = cleanupCommittedState(journal, current)
            if (cleanupWarnings.isNotEmpty()) {
                warnings += cleanupWarnings
                return BackupRestoreResult(
                    operationId = current.operationId,
                    state = BackupRestoreState.PREFS_COMMITTED,
                    warnings = warnings,
                    resumed = resumed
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

    private suspend fun cleanupCommittedState(
        journal: BackupRestoreJournal,
        marker: BackupRestoreMarker
    ): List<String> = withContext(Dispatchers.IO) {
        val warnings = mutableListOf<String>()
        suspend fun guarded(label: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (error: Throwable) {
                warnings += "$label：${error.message.orEmpty()}"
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
        guarded("未引用 restore 辅助资源清理失败") {
            marker.finalAssetPathsById.values
                .map(::File)
                .filter { it.parentFile?.name == "sleepdown_restore_assets" }
                .forEach { if (it.isFile) it.delete() }
        }
        guarded("课程提醒刷新失败") {
            ScheduleRepository(database).ensureDefaults()
            val snapshot = ScheduleRepository(database).activeSnapshot()
            NotificationScheduler.refreshToday(appContext, snapshot)
        }
        guarded("桌面小组件刷新失败") {
            WidgetUpdates.refreshAllAsync(appContext)
        }
        warnings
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
