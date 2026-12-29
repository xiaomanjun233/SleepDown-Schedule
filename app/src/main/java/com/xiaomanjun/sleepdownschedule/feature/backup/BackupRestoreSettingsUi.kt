package com.xiaomanjun.sleepdownschedule.feature.backup
import com.xiaomanjun.sleepdownschedule.domain.schedule.periodCount
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.glow.homeActionIconPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppIdentity
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

private data class BackupRestorePreviewState(
    val archive: DecodedBackupArchive,
    val operationId: String,
    val report: BackupPreviewReport
)

private data class BackupGuidePage(
    val iconRes: Int,
    val title: String,
    val message: String,
    val tint: Color? = null,
)

/** Settings-facing SAF bridge. Selecting and previewing a backup never mutates app data. */
@Composable
fun BackupRestoreSettingsScreen(
    state: AppState,
    backdrop: Backdrop?,
    onOpenPreview: (Uri) -> Unit = {},
    onOpenWebDav: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val topPadding = detailContentTopPadding()
    val documentExport = remember(app) { BackupDocumentExport(File(app.cacheDir, "backup_exports")) }
    var preparedBackupName by rememberSaveable { mutableStateOf<String?>(null) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var pendingRestores by remember { mutableStateOf<List<PendingRestoreDiagnostic>>(emptyList()) }

    suspend fun refreshPendingRestores() {
        pendingRestores = runCatching {
            BackupRestoreService(app, app.scheduleData.database).inspectPendingRestores()
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) {
        refreshPendingRestores()
    }

    fun showFailure(title: String, guidance: String, error: Throwable) {
        Log.e("SleepDownBackup", title, error)
        statusIsError = true
        val detail = error.message?.take(240)?.takeIf { it.isNotBlank() }
        statusMessage = "$title${detail?.let { "：$it" }.orEmpty()}。$guidance"
    }

    val exportLauncher = rememberLauncherForActivityResult(
        // A generic octet-stream makes some OEM document providers force a `.bin` suffix even
        // when the suggested display name ends in `.sleepdown`.
        contract = ActivityResultContracts.CreateDocument(BackupDocumentMimeType)
    ) { destination ->
        val prepared = preparedBackupName
        preparedBackupName = null
        scope.launch {
            if (destination == null) {
                prepared?.let { withContext(Dispatchers.IO) { documentExport.discard(it) } }
                busyLabel = null
                return@launch
            }
            busyLabel = app.getString(R.string.backup_saving)
            statusMessage = null
            statusIsError = false
            var saved = false
            try {
                val bytes = withContext(Dispatchers.IO) {
                    checkNotNull(prepared) { app.getString(R.string.backup_prepare_invalid) }
                    Log.i("SleepDownBackup", "Local export saving; provider=${destination.authority}")
                    documentExport.save(
                        prepared,
                        openDestination = { app.contentResolver.openOutputStream(destination, "wt") },
                        readDestination = { app.contentResolver.openInputStream(destination) }
                    )
                }
                saved = true
                Log.i("SleepDownBackup", "Local export verified; bytes=$bytes")
                statusMessage = app.getString(R.string.backup_saved, Formatter.formatFileSize(app, bytes))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showFailure(
                    title = app.getString(R.string.backup_save_failed),
                    guidance = app.getString(R.string.backup_save_guidance),
                    error = error
                )
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    // This URI is the new document just returned by CreateDocument, never an imported backup.
                    if (!saved) runCatching { DocumentsContract.deleteDocument(app.contentResolver, destination) }
                    prepared?.let { documentExport.discard(it) }
                }
                busyLabel = null
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { source ->
        source?.let(onOpenPreview)
    }

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        item(key = "backup-scope") {
            BackupGuideCarousel(
                sectionTitle = context.getString(R.string.backup_section_content),
                pages = listOf(
                    BackupGuidePage(
                        R.drawable.ic_material_event,
                        context.getString(R.string.backup_all_schedules),
                        context.getString(R.string.backup_all_schedules_summary),
                        tint = Color(0xFF4B8DFF),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_settings_backup_restore,
                        context.getString(R.string.backup_personalization),
                        context.getString(R.string.backup_personalization_summary),
                        tint = Color(0xFF8C78E8),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_photo_library,
                        context.getString(R.string.backup_images_history),
                        context.getString(R.string.backup_images_history_summary),
                        tint = Color(0xFF39A89A),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_verified_user,
                        context.getString(R.string.backup_sensitive_local),
                        context.getString(R.string.backup_sensitive_local_summary),
                        tint = Color(0xFFE09B3F),
                    )
                ),
                backdrop = backdrop,
                config = state.config
            )
        }
        item(key = "backup-actions") {
            GlassPreferenceSection(context.getString(R.string.backup_local_section)) {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsActionRow(
                        title = context.getString(R.string.backup_export),
                        subtitle = context.getString(R.string.backup_export_summary),
                        buttonText = context.getString(R.string.backup_save),
                        iconRes = R.drawable.ic_share_schedule,
                        backdrop = backdrop,
                        onClick = {
                            if (busyLabel == null && preparedBackupName == null) {
                                busyLabel = app.getString(R.string.backup_preparing)
                                statusMessage = null
                                statusIsError = false
                                scope.launch {
                                    var prepared: String? = null
                                    var pickerOpened = false
                                    try {
                                        withContext(Dispatchers.IO) {
                                            val archive = BackupExportService(app, app.scheduleData.database).export()
                                            prepared = documentExport.prepare(archive)
                                        }
                                        Log.i("SleepDownBackup", "Local export prepared and validated")
                                        preparedBackupName = prepared
                                        exportLauncher.launch(defaultBackupFileName())
                                        pickerOpened = true
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        showFailure(app.getString(R.string.backup_generate_failed), app.getString(R.string.backup_generate_guidance), error)
                                    } finally {
                                        if (!pickerOpened) {
                                            preparedBackupName = null
                                            withContext(NonCancellable + Dispatchers.IO) {
                                                prepared?.let { documentExport.discard(it) }
                                            }
                                        }
                                        busyLabel = null
                                    }
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = context.getString(R.string.backup_restore),
                        subtitle = context.getString(R.string.backup_restore_summary),
                        buttonText = context.getString(R.string.backup_choose),
                        iconRes = R.drawable.ic_download,
                        backdrop = backdrop,
                        onClick = {
                            if (busyLabel == null) importLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
        item(key = "webdav") {
            GlassPreferenceSection(context.getString(R.string.backup_webdav_section)) {
                SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                    SettingsNavigationRow(context.getString(R.string.backup_webdav_row_title), context.getString(R.string.backup_webdav_row_summary), onClick = onOpenWebDav)
                }
            }
        }
        if (pendingRestores.isNotEmpty()) {
            item(key = "backup-pending-restores") {
                BackupPendingRestoresSection(
                    diagnostics = pendingRestores,
                    canAct = busyLabel == null,
                    backdrop = backdrop,
                    config = state.config,
                    onRetryCleanup = {
                        if (busyLabel != null) return@BackupPendingRestoresSection
                        busyLabel = app.getString(R.string.backup_restore_retrying_cleanup)
                        statusMessage = null
                        statusIsError = false
                        scope.launch {
                            try {
                                val results = BackupRestoreService(app, app.scheduleData.database).resumePending()
                                refreshPendingRestores()
                                val remainingFailures = results.flatMap { it.finalizationFailures }
                                if (remainingFailures.isEmpty() && results.none { it.corruptJournalDetected }) {
                                    statusIsError = false
                                    statusMessage = app.getString(R.string.backup_restore_cleanup_done)
                                } else {
                                    statusIsError = true
                                    statusMessage = buildString {
                                        append(app.getString(R.string.backup_restore_pending_cleanup_summary))
                                        remainingFailures.forEach { append("\n• ").append(it) }
                                    }
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Throwable) {
                                showFailure(
                                    title = app.getString(R.string.backup_restore_failed),
                                    guidance = app.getString(R.string.backup_restore_guidance),
                                    error = error
                                )
                            } finally {
                                busyLabel = null
                            }
                        }
                    },
                    onQuarantineCorrupt = { operationId ->
                        if (busyLabel != null) return@BackupPendingRestoresSection
                        busyLabel = app.getString(R.string.backup_corrupt_journal_quarantining)
                        statusMessage = null
                        statusIsError = false
                        scope.launch {
                            try {
                                val resolved = BackupRestoreService(app, app.scheduleData.database)
                                    .acknowledgeAndQuarantineCorruptJournal(operationId)
                                refreshPendingRestores()
                                statusIsError = false
                                statusMessage = resolved.message
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Throwable) {
                                showFailure(
                                    title = app.getString(R.string.backup_restore_failed),
                                    guidance = app.getString(R.string.backup_restore_guidance),
                                    error = error
                                )
                            } finally {
                                busyLabel = null
                            }
                        }
                    }
                )
            }
        }
        if (busyLabel != null || statusMessage != null) {
            item(key = "backup-status") {
                BackupTaskStatusSection(
                    busyLabel = busyLabel,
                    statusMessage = statusMessage,
                    statusIsError = statusIsError,
                    backdrop = backdrop,
                    config = state.config
                )
            }
        }
    }
}

@Composable
fun BackupRestorePreviewScreen(
    state: AppState,
    backdrop: Backdrop?,
    source: Uri
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val topPadding = detailContentTopPadding()
    var busyLabel by remember(source) { mutableStateOf<String?>(null) }
    var statusTitleOverride by remember(source) { mutableStateOf<String?>(null) }
    var statusMessage by remember(source) { mutableStateOf<String?>(null) }
    var statusIsError by remember(source) { mutableStateOf(false) }
    var canRetryFinalization by remember(source) { mutableStateOf(false) }
    var preview by remember(source) { mutableStateOf<BackupRestorePreviewState?>(null) }
    var restoringPreview by remember(source) { mutableStateOf(false) }
    var showReplaceConfirmation by remember(source) { mutableStateOf(false) }

    fun showFailure(title: String, guidance: String, error: Throwable) {
        Log.e("SleepDownBackup", title, error)
        statusTitleOverride = null
        canRetryFinalization = false
        statusIsError = true
        val detail = error.message?.take(240)?.takeIf { it.isNotBlank() }
        statusMessage = "$title${detail?.let { "：$it" }.orEmpty()}。$guidance"
    }

    DisposableEffect(source) {
        onDispose {
            if (!restoringPreview) {
                preview?.archive?.releaseStaging()
            }
        }
    }

    LaunchedEffect(source) {
        preview?.archive?.releaseStaging()
        preview = null
        showReplaceConfirmation = false
        busyLabel = context.getString(R.string.backup_checking)
        statusTitleOverride = null
        statusMessage = null
        statusIsError = false
        canRetryFinalization = false
        val operationId = newBackupRestoreOperationId()
        val stagingRoot = File(app.cacheDir, "backup_preview")
        val stagingDir = File(stagingRoot, operationId)
        runCatching {
            withContext(Dispatchers.IO) {
                cleanupStalePreviewStaging(stagingRoot)
                val input = context.contentResolver.openInputStream(source)
                    ?: error(context.getString(R.string.backup_open_failed))
                val archive = input.use { BackupCodec.decodeToStaging(it, stagingDir) }
                try {
                    AppIdentity.requireTrustedBackupSource(
                        archive.manifest.sourcePackageName,
                        app.packageName
                    )
                    val restoreService = BackupRestoreService(app, app.scheduleData.database)
                    val existing = restoreService.readTargetSnapshot()
                    val plan = BackupImportPlanBuilder.build(archive, operationId, existing)
                    BackupRestorePreviewState(
                        archive = archive,
                        operationId = operationId,
                        report = BackupPreviewReportBuilder.build(archive, plan)
                    )
                } catch (error: Throwable) {
                    archive.releaseStaging()
                    throw error
                }
            }
        }.onSuccess { nextPreview ->
            preview = nextPreview
        }.onFailure { error ->
            if (error is CancellationException) {
                runCatching { stagingDir.deleteRecursively() }
                throw error
            }
            showFailure(
                title = context.getString(R.string.backup_read_failed),
                guidance = context.getString(R.string.backup_read_guidance),
                error = error
            )
        }
        busyLabel = null
    }

    fun applyRestoreOutcome(result: BackupRestoreResult) {
        if (result.state == BackupRestoreState.FINALIZED) {
            statusTitleOverride = null
            statusIsError = false
            canRetryFinalization = false
            val warningSuffix = if (result.warnings.isEmpty()) {
                ""
            } else {
                context.getString(R.string.backup_warning_suffix, result.warnings.size)
            }
            statusMessage = buildString {
                append(context.getString(R.string.backup_restore_complete, warningSuffix))
                result.warnings.forEach { append("\n• ").append(it) }
            }
        } else {
            val failures = result.finalizationFailures.ifEmpty { result.warnings }
            statusTitleOverride = context.getString(R.string.backup_restore_pending_cleanup_title)
            statusIsError = true
            canRetryFinalization = true
            statusMessage = buildString {
                append(context.getString(R.string.backup_restore_pending_cleanup_summary))
                failures.forEach { append("\n• ").append(it) }
            }
        }
    }

    fun retryFinalization() {
        if (busyLabel != null) return
        busyLabel = context.getString(R.string.backup_restore_retrying_cleanup)
        scope.launch {
            try {
                val results = BackupRestoreService(app, app.scheduleData.database).resumePending()
                val remaining = results.firstOrNull { it.state != BackupRestoreState.FINALIZED }
                if (remaining != null) {
                    applyRestoreOutcome(remaining)
                } else {
                    statusTitleOverride = null
                    statusIsError = false
                    canRetryFinalization = false
                    statusMessage = context.getString(R.string.backup_restore_cleanup_done)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                showFailure(
                    title = context.getString(R.string.backup_restore_failed),
                    guidance = context.getString(R.string.backup_restore_guidance),
                    error = error
                )
            } finally {
                busyLabel = null
            }
        }
    }

    fun restorePreview(previewState: BackupRestorePreviewState) {
        // Claim the submission before launch/recomposition, including callbacks retained by the
        // closing confirmation dialog. A delayed callback must not reuse an already handled preview.
        if (busyLabel != null || preview !== previewState) return
        busyLabel = context.getString(R.string.backup_restoring)
        restoringPreview = true
        showReplaceConfirmation = false
        scope.launch {
            statusTitleOverride = null
            statusMessage = null
            statusIsError = false
            canRetryFinalization = false
            try {
                // Read the latest target again immediately before Replace, because data may have
                // changed after this preview was created.
                val result = BackupRestoreService(app, app.scheduleData.database).restore(
                    archive = previewState.archive,
                    operationId = previewState.operationId,
                    replaceConfirmed = true
                )
                preview = null
                applyRestoreOutcome(result)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                showFailure(
                    title = context.getString(R.string.backup_restore_failed),
                    guidance = context.getString(R.string.backup_restore_guidance),
                    error = error
                )
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    if (preview !== previewState) previewState.archive.releaseStaging()
                }
                restoringPreview = false
                busyLabel = null
            }
        }
    }

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        if (busyLabel != null || statusMessage != null) {
            item(key = "backup-preview-status") {
                BackupTaskStatusSection(
                    busyLabel = busyLabel,
                    statusTitleOverride = statusTitleOverride,
                    statusMessage = statusMessage,
                    statusIsError = statusIsError,
                    retryActionLabel = if (canRetryFinalization && busyLabel == null) {
                        context.getString(R.string.backup_restore_retry_cleanup)
                    } else null,
                    onRetryAction = if (canRetryFinalization) ::retryFinalization else null,
                    backdrop = backdrop,
                    config = state.config
                )
            }
        }
        preview?.let { previewState ->
            item(key = "backup-preview-content") {
                BackupPreviewContent(
                    preview = previewState,
                    backdrop = backdrop,
                    config = state.config,
                    canRestore = busyLabel == null,
                    onConfirm = {
                        if (busyLabel == null && preview === previewState) showReplaceConfirmation = true
                    }
                )
            }
        }
    }

    val previewState = preview
    if (showReplaceConfirmation && previewState != null && busyLabel == null) {
        val report = previewState.report
        val replacementMessage = if (report.requiresExplicitReplaceConfirmation) {
            context.getString(R.string.backup_replace_message)
        } else {
            context.getString(R.string.backup_restore_message)
        }
        LiquidAlertDialog(
            title = if (report.requiresExplicitReplaceConfirmation) {
                context.getString(R.string.backup_replace_title)
            } else {
                context.getString(R.string.backup_restore_title)
            },
            message = replacementMessage,
            actions = listOf(
                LiquidAlertAction(context.getString(R.string.backup_return_check), LiquidAlertActionStyle.Cancel) {
                    showReplaceConfirmation = false
                },
                LiquidAlertAction(
                    if (report.requiresExplicitReplaceConfirmation) context.getString(R.string.backup_replace_restore) else context.getString(R.string.backup_confirm_restore),
                    if (report.requiresExplicitReplaceConfirmation) LiquidAlertActionStyle.Destructive
                    else LiquidAlertActionStyle.Primary
                ) {
                    showReplaceConfirmation = false
                    restorePreview(previewState)
                }
            ),
            config = state.config,
            onDismissRequest = { showReplaceConfirmation = false }
        )
    }
}

@Composable
private fun BackupPendingRestoresSection(
    diagnostics: List<PendingRestoreDiagnostic>,
    canAct: Boolean,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onRetryCleanup: () -> Unit,
    onQuarantineCorrupt: (String) -> Unit,
) {
    val context = LocalContext.current
    GlassPreferenceSection(context.getString(R.string.backup_pending_section)) {
        SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
            diagnostics.forEachIndexed { index, diagnostic ->
                if (index > 0) SettingsDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isCorrupt = diagnostic.kind == PendingRestoreIssueKind.CORRUPT_JOURNAL
                    Text(
                        text = if (isCorrupt) {
                            context.getString(R.string.backup_corrupt_journal_title)
                        } else {
                            context.getString(R.string.backup_restore_pending_cleanup_title)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = if (isCorrupt) {
                            if (diagnostic.databaseHasRestoreReceipt) {
                                context.getString(R.string.backup_corrupt_journal_receipt_present)
                            } else {
                                context.getString(R.string.backup_corrupt_journal_receipt_absent)
                            }
                        } else {
                            diagnostic.message
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canAct) {
                        SettingsActionButton(
                            label = if (isCorrupt) {
                                context.getString(R.string.backup_corrupt_journal_quarantine)
                            } else {
                                context.getString(R.string.backup_restore_retry_cleanup)
                            },
                            backdrop = backdrop,
                            onClick = {
                                if (isCorrupt) onQuarantineCorrupt(diagnostic.operationId) else onRetryCleanup()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            destructive = isCorrupt
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupTaskStatusSection(
    busyLabel: String?,
    statusMessage: String?,
    statusIsError: Boolean,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    statusTitleOverride: String? = null,
    retryActionLabel: String? = null,
    onRetryAction: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    GlassPreferenceSection(context.getString(R.string.backup_progress_section)) {
        SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
            busyLabel?.let { label ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                }
            }
            statusMessage?.let { message ->
                if (busyLabel != null) SettingsDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = statusTitleOverride ?: if (statusIsError) {
                            context.getString(R.string.backup_status_attention)
                        } else {
                            context.getString(R.string.backup_status_done)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (retryActionLabel != null && onRetryAction != null) {
                        SettingsActionButton(
                            label = retryActionLabel,
                            backdrop = backdrop,
                            onClick = onRetryAction,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private fun cleanupStalePreviewStaging(root: File, maxAgeMillis: Long = 24L * 60L * 60L * 1000L) {
    if (!root.isDirectory) return
    val cutoff = System.currentTimeMillis() - maxAgeMillis
    root.listFiles().orEmpty()
        .filter { it.isDirectory && it.lastModified() < cutoff }
        .forEach { runCatching { it.deleteRecursively() } }
}

@Composable
private fun BackupPreviewContent(
    preview: BackupRestorePreviewState,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    canRestore: Boolean,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val report = preview.report
    val visibleWarnings = report.warnings
        .filterNot { it.code == BackupImportWarningCode.MISSING_ASSET }
        .distinctBy { it.code }
    val nonMigratableItems = report.nonMigratableItems
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .filterNot { item ->
            item.contains("小组件") && visibleWarnings.any {
                it.code == BackupImportWarningCode.WIDGET_INSTANCE_REQUIRES_REBUILD
            }
        }
    val hasAttentionItems = report.missingAssetCount > 0 ||
        visibleWarnings.isNotEmpty() || nonMigratableItems.isNotEmpty()
    val contentPages = listOf(
        BackupGuidePage(
            R.drawable.ic_material_restore,
            context.getString(R.string.backup_source),
            context.getString(R.string.backup_source_summary, report.sourceAppVersionName, formatBackupCreatedAt(report.createdAt)),
            tint = Color(0xFF4F8EE8)
        ),
        BackupGuidePage(
            R.drawable.ic_material_event,
            context.getString(R.string.backup_schedule_routines),
            context.getString(R.string.backup_schedule_routines_summary, report.scheduleCount, report.courseCount, report.periodSchemeCount, report.periodCount),
            tint = Color(0xFF45A36B)
        ),
        BackupGuidePage(
            R.drawable.ic_material_settings_backup_restore,
            context.getString(R.string.backup_assistant_widgets),
            context.getString(R.string.backup_assistant_widgets_summary, report.agentSessionCount, report.agentMessageCount, report.widgetAppearanceCount),
            tint = Color(0xFF8A72D6)
        ),
        BackupGuidePage(
            R.drawable.ic_material_photo_library,
            context.getString(R.string.backup_wallpapers),
            if (report.missingAssetCount == 0) {
                context.getString(R.string.backup_assets_available, report.presentAssetCount)
            } else {
                context.getString(R.string.backup_assets_partial, report.presentAssetCount, report.missingAssetCount)
            },
            tint = Color(0xFFE28A45)
        )
    )
    val checkPages = buildList {
        add(
            BackupGuidePage(
                R.drawable.ic_material_verified_user,
                if (!hasAttentionItems) context.getString(R.string.backup_check_ok_title) else context.getString(R.string.backup_check_attention_title),
                if (!hasAttentionItems) {
                    context.getString(R.string.backup_check_ok_summary)
                } else {
                    context.getString(R.string.backup_check_attention_summary)
                },
                tint = Color(0xFF43A36F),
            )
        )
        if (report.missingAssets.isNotEmpty()) {
            add(
                BackupGuidePage(
                    R.drawable.ic_material_photo_library,
                    context.getString(R.string.backup_missing_assets_title),
                    report.missingAssets
                        .map { backupAssetPurposeLabel(context, it.purpose) }
                        .distinct()
                        .joinToString(context.getString(R.string.list_separator), postfix = context.getString(R.string.backup_missing_assets_postfix)),
                    tint = Color(0xFFE26D5A)
                )
            )
        }
        visibleWarnings.forEach { warning ->
            add(
                BackupGuidePage(
                    R.drawable.ic_material_settings_backup_restore,
                    context.getString(R.string.backup_restore_hint_title),
                    userFacingBackupWarning(context, warning),
                    tint = Color(0xFFD99A36),
                )
            )
        }
        nonMigratableItems.forEachIndexed { index, item ->
            add(
                BackupGuidePage(
                    R.drawable.ic_material_verified_user,
                    context.getString(R.string.backup_reconfigure_title),
                    item,
                    tint = if (index % 2 == 0) Color(0xFF5A86D6) else Color(0xFF7B72D2),
                )
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BackupGuideCarousel(context.getString(R.string.backup_content_section), contentPages, backdrop, config)
        BackupGuideCarousel(context.getString(R.string.backup_check_section), checkPages, backdrop, config)
        GlassPreferenceSection(context.getString(R.string.backup_prepare_section)) {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    context.getString(R.string.backup_prepare_title),
                    if (report.requiresExplicitReplaceConfirmation) {
                        context.getString(R.string.backup_prepare_replace_summary)
                    } else {
                        context.getString(R.string.backup_prepare_restore_summary)
                    }
                )
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (canRestore) {
                        SettingsActionButton(
                            label = context.getString(R.string.backup_continue_restore),
                            backdrop = backdrop,
                            onClick = onConfirm,
                            modifier = Modifier.fillMaxWidth(),
                            destructive = true
                        )
                    } else {
                        Text(context.getString(R.string.backup_restoring_wait), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupGuideCarousel(
    sectionTitle: String,
    pages: List<BackupGuidePage>,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })
    GlassPreferenceSection(sectionTitle) {
        SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(272.dp)
                ) { pageIndex ->
                    val page = pages[pageIndex]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = homeActionIconPainter(page.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = page.tint ?: MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = page.title,
                            modifier = Modifier.padding(top = 15.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = page.message,
                            modifier = Modifier.padding(top = 7.dp),
                            style = if (page.message.length > 56) {
                                MaterialTheme.typography.bodySmall
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                SleepDownPagerIndicator(
                    pagerState = pagerState,
                    pageCount = pages.size,
                    modifier = Modifier.padding(bottom = 12.dp),
                    backdrop = backdrop,
                )
            }
        }
    }
}

private fun formatBackupCreatedAt(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(value))
}.getOrDefault(value)

private fun defaultBackupFileName(): String =
    "SleepDown-Backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.sleepdown"

private fun backupAssetPurposeLabel(context: android.content.Context, purpose: String): String = when (purpose) {
    BackupAssetPurpose.SCHEDULE_WALLPAPER -> context.getString(R.string.backup_asset_schedule_wallpaper)
    BackupAssetPurpose.WIDGET_WALLPAPER -> context.getString(R.string.backup_asset_widget_wallpaper)
    BackupAssetPurpose.AGENT_ATTACHMENT -> context.getString(R.string.backup_asset_agent_attachment)
    BackupAssetPurpose.AI_IMPORT_HISTORY_CONTEXT -> context.getString(R.string.backup_asset_import_context)
    BackupAssetPurpose.AI_IMPORT_SCREENSHOT -> context.getString(R.string.backup_asset_import_screenshot)
    else -> context.getString(R.string.backup_asset_other)
}

private fun userFacingBackupWarning(context: android.content.Context, warning: BackupImportWarning): String = when (warning.code) {
    BackupImportWarningCode.MISSING_ASSET -> context.getString(R.string.backup_warning_missing_asset)
    BackupImportWarningCode.WIDGET_INSTANCE_REQUIRES_REBUILD -> context.getString(R.string.backup_warning_widget_rebuild)
    BackupImportWarningCode.NO_ACTIVE_SCHEDULE_SELECTED -> context.getString(R.string.backup_warning_no_active)
}

private const val BackupDocumentMimeType = "application/vnd.sleepdown"
