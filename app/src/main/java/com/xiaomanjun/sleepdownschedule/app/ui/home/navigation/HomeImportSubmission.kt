package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduFinalImportRequest
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgressSession
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduScriptUploader
import com.xiaomanjun.sleepdownschedule.feature.importing.EduVerifiedScript
import com.xiaomanjun.sleepdownschedule.feature.importing.IcsScheduleCodec
import com.xiaomanjun.sleepdownschedule.feature.importing.OwnApiEduScriptSaveDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.PendingImportSetupStore
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore

/** One submission path for AI delivery, ordinary previews and retries. The home host owns motion. */
internal class HomeImportSubmission(
    private val context: Context,
    private val viewModel: ScheduleViewModel,
    private val handoff: HomeImportHandoffState,
    private val showPreview: (HomeDialog.ConfirmImport) -> Unit
) {
    var pendingSetupId by mutableStateOf(PendingImportSetupStore.consume(context))
    private var retryScript by mutableStateOf<EduVerifiedScript?>(null)
    var scriptPrompt by mutableStateOf<EduVerifiedScript?>(null)
        private set

    fun accept(request: AiEduFinalImportRequest, source: AppState, state: AppState) {
        if (!AiEduImportProgressSession.claimFinalImportRequest(request)) return
        retryScript = null
        handoff.retainSource(source, state.courses, request.draft.courses.size)
        val autoUpload = request.verifiedScript?.usedManagedFreeAi == true &&
            AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context)
        submit(
            HomeDialog.ConfirmImport(
                draft = request.draft,
                sourceProgress = request.sourceProgress,
                expectedScheduleId = request.expectedScheduleId,
                willAutoUploadScript = autoUpload,
            ),
            request.createNewSchedule,
            request.expectedScheduleId,
            request.verifiedScript,
            context.getString(R.string.home_import_save_failed_retry),
        )
    }

    fun confirm(
        dialog: HomeDialog.ConfirmImport,
        createNew: Boolean,
        source: AppState,
        state: AppState,
        expectedTargetVersion: String? = dialog.expectedTargetVersion,
        replaceNonCourseItems: Boolean = false,
    ) {
        if (!handoff.beginSubmission(source, state.courses, dialog.draft.courses.size)) return
        showPreview(dialog.copy(errorMessage = null))
        submit(
            dialog = dialog,
            createNew = createNew,
            expectedId = dialog.expectedScheduleId ?: state.config.id,
            expectedTargetVersion = expectedTargetVersion,
            replaceNonCourseItems = replaceNonCourseItems,
            verified = retryScript?.takeIf { it.matchesDraft(dialog.draft) },
            fallback = context.getString(R.string.ui_save_failed_retry),
        )
    }

    fun dismissPreview() {
        retryScript = null
        handoff.clearExpectedCourses()
    }

    private fun submit(
        dialog: HomeDialog.ConfirmImport,
        createNew: Boolean,
        expectedId: Int,
        verified: EduVerifiedScript?,
        fallback: String,
        expectedTargetVersion: String? = dialog.expectedTargetVersion,
        replaceNonCourseItems: Boolean = false,
    ) {
        viewModel.importDraft(
            draft = dialog.draft,
            createNewSchedule = createNew,
            expectedScheduleId = expectedId,
            expectedTargetVersion = expectedTargetVersion,
            replaceNonCourseItems = replaceNonCourseItems,
            onFailure = {
                handoff.submissionFailed()
                retryScript = verified
                showPreview(dialog.copy(errorMessage = it.message ?: fallback))
            },
        ) { scheduleId ->
            retryScript = null
            verified?.let(::handleVerifiedEduScriptAfterImport)
            pendingSetupId = scheduleId
        }
    }

    private fun handleVerifiedEduScriptAfterImport(script: EduVerifiedScript) {
        val currentState = script.submission.state.value
        if (currentState.saving || currentState.uploaded) return
        if (script.usedManagedFreeAi) {
            if (AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context)) {
                AiEduScriptUploader.saveAndUploadInBackground(context, script, script.schoolNameForAutomaticSave())
            }
        } else {
            scriptPrompt = script
        }
    }

    @Composable
    fun ScriptPrompt(config: ScheduleConfigEntity) {
        scriptPrompt?.let { script ->
            OwnApiEduScriptSaveDialog(
                schoolName = script.schoolNameForAutomaticSave(),
                config = config,
                onSaveLocally = {
                    scriptPrompt = null
                    AiEduScriptUploader.saveLocallyInBackground(context, script, script.schoolNameForAutomaticSave())
                },
                onSaveAndUpload = {
                    scriptPrompt = null
                    AiEduScriptUploader.saveAndUploadInBackground(context, script, script.schoolNameForAutomaticSave())
                },
                onDismiss = { scriptPrompt = null }
            )
        }
    }
}

/** Clearing the Activity intent must not cancel a suspended file read. */
@Composable
internal fun SharedCalendarEffect(
    incoming: Uri?,
    ready: Boolean,
    panes: HomePaneNavigation,
    onConsumed: (Uri) -> Unit,
    open: suspend (Uri) -> Unit
) {
    var approved by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(incoming, ready) {
        if (incoming == null || !ready) return@LaunchedEffect
        onConsumed(incoming)
        panes.requestExit {
            panes.showHome()
            approved = incoming
        }
    }
    // A newer share replaces the read. Leaving home cancels it instead of opening a late preview.
    val calendar = approved
    LaunchedEffect(calendar, panes.screen) {
        if (calendar == null) return@LaunchedEffect
        if (panes.screen is Screen.Home) open(calendar)
        approved = null
    }
}

internal suspend fun openSharedCalendar(
    context: Context, uri: Uri, config: ScheduleConfigEntity,
    showPreview: (HomeDialog.ConfirmImport) -> Unit, openAsFile: () -> Unit
) {
    loadAiImportFile(context, uri)
        .onSuccess { file ->
            if (!file.isIcs) {
                Toast.makeText(context, context.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_share_invalid_ics), Toast.LENGTH_SHORT).show()
                return@onSuccess
            }
            IcsScheduleCodec.parse(file.bytes, config)
                .onSuccess { draft ->
                    showPreview(HomeDialog.ConfirmImport(draft, expectedScheduleId = config.id))
                }
                .onFailure { error ->
                    if (IcsScheduleCodec.isSleepDown(file.bytes)) {
                        Toast.makeText(context, error.message ?: context.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_ics_parse_error), Toast.LENGTH_SHORT).show()
                    } else {
                        openAsFile()
                    }
                }
        }
        .onFailure { error ->
            Toast.makeText(context, error.message ?: context.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_ics_file_error), Toast.LENGTH_SHORT).show()
        }
}
