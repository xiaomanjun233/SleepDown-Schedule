package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.toArgb
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportBatchBytes
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgress
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgressSession
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportTaskManager
import com.xiaomanjun.sleepdownschedule.glass.captureGlassWindowRegion
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.attachOpeningSourceSnapshotHandoff
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Centralizes all user-initiated task decisions for [AiEduImportConversationPane]:
 * submission, queued input edits/steering, recall, initial restart, supplemental attachment
 * loading, and final import confirmation handoff.
 */
@Stable
internal class AiEduImportProgressController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var conversationInput by mutableStateOf("")
    var pendingInitialRestart by mutableStateOf(false)
    var supplementalFiles by mutableStateOf<List<AiImportFile>>(emptyList())
    var attachmentReading by mutableStateOf(false)
    var attachmentError by mutableStateOf<String?>(null)
    var editingInputId by mutableStateOf<String?>(null)
    var conversationSending by mutableStateOf(false)
    var importSubmitting by mutableStateOf(false)

    private var boundTaskId: String? = null

    fun bindTask(taskId: String, finished: Boolean) {
        if (boundTaskId != taskId) {
            boundTaskId = taskId
            pendingInitialRestart = false
            editingInputId = null
            importSubmitting = false
        }
        if (finished) {
            conversationSending = false
        }
    }

    fun observeInputs(taskId: String): StateFlow<List<AgentMailbox.Input<AgentTaskInput>>> =
        AiImportTaskManager.observeInputs(taskId)

    fun canAttach(ownsLiveTask: Boolean, current: AiEduImportProgress, hasSelectedDraft: Boolean): Boolean =
        ownsLiveTask &&
            AiImportTaskManager.canSupplementFiles(current.taskId) &&
            !current.awaitingConfirmation &&
            (!current.finished || !hasSelectedDraft)

    fun canInterrupt(ownsLiveTask: Boolean, taskId: String): Boolean =
        ownsLiveTask && AiImportTaskManager.canInterrupt(taskId)

    fun canRestartInitial(current: AiEduImportProgress, historicalMode: Boolean): Boolean =
        !current.awaitingConfirmation && (
            historicalMode || AiImportTaskManager.canRestartInitial(current.taskId, current.checkpointLineageId)
            )

    fun pause(taskId: String) {
        AiImportTaskManager.pauseImport(context, taskId)
    }

    fun clearComposer() {
        conversationInput = ""
        supplementalFiles = emptyList()
        attachmentError = null
        editingInputId = null
    }

    fun clearAttachments() {
        supplementalFiles = emptyList()
        attachmentError = null
    }

    fun addAttachments(uris: List<Uri>, canAttachNow: Boolean) {
        if (uris.isEmpty() || !canAttachNow || attachmentReading) return
        attachmentReading = true
        attachmentError = null
        scope.launch {
            try {
                val selected = loadAiImportFiles(context, uris)
                val combined = (supplementalFiles + selected).distinctBy(AiImportFile::uri)
                require(
                    combined.size <= MaxAiImportFiles &&
                        combined.sumOf { it.sizeBytes.toLong() } <= MaxAiImportBatchBytes
                ) {
                    context.getString(R.string.import_progress_attachment_limit)
                }
                supplementalFiles = combined
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                attachmentError = error.message ?: context.getString(R.string.import_progress_attachment_failed)
            } finally {
                attachmentReading = false
            }
        }
    }

    fun startEditingQueuedInput(item: AgentMailbox.Input<AgentTaskInput>) {
        editingInputId = item.id
        conversationInput = item.value.text
        supplementalFiles = item.value.files
    }

    fun removeQueuedInput(taskId: String, inputId: String) {
        AiImportTaskManager.removeInput(taskId, inputId)
        if (editingInputId == inputId) editingInputId = null
    }

    fun guideQueuedInput(
        current: AiEduImportProgress,
        inputId: String,
        onRevisionStarted: (String) -> Unit,
    ) {
        if (!current.finished) {
            AiImportTaskManager.steerInput(current.taskId, inputId)
        } else {
            AiImportTaskManager.continueQueuedInput(context, current.taskId, inputId)
                ?.let(onRevisionStarted)
        }
    }

    fun submitPending(
        taskId: String,
        mode: AgentMailbox.Mode,
        prompt: String = conversationInput.trim(),
    ) {
        if (prompt.isBlank() && supplementalFiles.isEmpty()) return
        val input = AgentTaskInput(prompt, files = supplementalFiles)
        val accepted = editingInputId?.let { AiImportTaskManager.replaceInput(taskId, it, input) }
            ?: if (supplementalFiles.isEmpty()) AiImportTaskManager.submitInput(taskId, input, mode)
            else AiImportTaskManager.submitSupplementalFiles(taskId, input)
        if (accepted) {
            clearComposer()
        } else {
            val message = when {
                editingInputId != null -> context.getString(R.string.import_progress_candidate_started)
                AiImportTaskManager.observeInputs(taskId).value.size >= 16 ->
                    context.getString(R.string.import_progress_candidate_limit)
                else -> context.getString(R.string.import_progress_state_changed)
            }
            editingInputId = null
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun handleRecallTurn(
        current: AiEduImportProgress,
        targetTurnIndex: Int,
        config: ScheduleConfigEntity,
        historicalMode: Boolean,
        historicalEntryId: String?,
        onHistoricalRecalled: (AiEduImportProgress, ImportDraft?) -> Unit,
        onFocusComposer: () -> Unit,
    ) {
        val result = AiImportTaskManager.recallToTurn(
            context = context,
            current = current,
            targetTurnIndex = targetTurnIndex,
            config = config,
            historicalEntryId = historicalEntryId.takeIf { historicalMode }
        ) ?: return
        if (historicalMode) {
            onHistoricalRecalled(result.progress, result.restoredDraft)
        }
        pendingInitialRestart = targetTurnIndex == 0 && !current.awaitingConfirmation
        editingInputId = null
        conversationSending = false
        conversationInput = result.recalledPrompt
        onFocusComposer()
    }

    fun send(
        current: AiEduImportProgress,
        ownsLiveTask: Boolean,
        historicalMode: Boolean,
        latestDraft: ImportDraft?,
        previewDraft: ImportDraft?,
        historicalEntryId: String?,
        onRevisionStarted: (String?) -> Unit,
    ) {
        if (attachmentReading) return
        val prompt = conversationInput.trim().ifBlank {
            when {
                supplementalFiles.isNotEmpty() -> context.getString(R.string.import_progress_check_supplement)
                current.awaitingConfirmation -> current.userPrompt
                else -> return
            }
        }
        if (editingInputId != null) {
            submitPending(current.taskId, AgentMailbox.Mode.QUEUE, prompt)
            return
        }
        if (pendingInitialRestart) {
            val restarted = AiImportTaskManager.restartInitialImport(context, current, prompt)
            if (restarted != null) {
                onRevisionStarted(restarted)
                pendingInitialRestart = false
                clearComposer()
                return
            }
        }
        when {
            current.awaitingConfirmation -> {
                if (!historicalMode && AiEduImportProgressSession.confirmWithPrompt(current.taskId, prompt)) {
                    clearComposer()
                }
            }
            ownsLiveTask && !current.finished -> {
                submitPending(current.taskId, AgentMailbox.Mode.QUEUE, prompt)
            }
            ownsLiveTask && AiImportTaskManager.canInterrupt(current.taskId) -> {
                val continued = AiImportTaskManager.continueImport(context, current.taskId, prompt, supplementalFiles)
                onRevisionStarted(continued)
                if (continued != null) clearComposer()
                else if (supplementalFiles.isNotEmpty()) attachmentError = context.getString(R.string.import_progress_cannot_continue)
            }
            else -> {
                if (supplementalFiles.isNotEmpty()) {
                    attachmentError = context.getString(R.string.import_progress_edu_task_ended)
                    return
                }
                if (conversationSending || !current.finished) return
                val baseDraft = latestDraft ?: previewDraft ?: return
                conversationInput = ""
                conversationSending = true
                val settings = AiImportSettingsStore.loadForRuntime(context)
                    ?: AiImportSettingsStore.load(context)
                val revisionId = AiImportTaskManager.startRevision(
                    context = context,
                    baseDraft = baseDraft,
                    instruction = prompt,
                    baseProgress = if (latestDraft != null) current.copy(
                        selectedCheckpointId = current.checkpoints.lastOrNull()?.id,
                        checkpointSelectionLocked = false
                    ) else current,
                    settings = settings,
                    historicalEntryId = historicalEntryId
                )
                onRevisionStarted(revisionId)
            }
        }
    }

    fun requestImport(
        draft: ImportDraft,
        createNewSchedule: Boolean,
        current: AiEduImportProgress,
        historicalMode: Boolean,
        ownsLiveTask: Boolean,
        hasActiveSession: Boolean,
        scheduleId: Int,
        onImportRequested: ((ImportDraft, Boolean) -> Unit)?,
        onImportSubmitted: () -> Unit,
    ) {
        // Stop the same attempt before handing the immutable selection to existing confirmation.
        // A notification for an old task must never import another task's preview.
        if (!historicalMode && !hasActiveSession) return
        if (importSubmitting) return
        importSubmitting = true
        if (AiEduImportProgressSession.progress.value?.let { it.taskId == current.taskId && !it.finished } == true) {
            AiImportTaskManager.pauseImport(context, current.taskId)
        }
        onImportRequested?.invoke(draft, createNewSchedule)
            ?: AiEduImportProgressSession.requestFinalImport(
                draft, createNewSchedule, scheduleId, current.taskId.takeIf { ownsLiveTask && !historicalMode },
                sourceProgress = current
            )
        onImportSubmitted()
    }
}

internal suspend fun launchAiImportHistoryTransition(
    context: Context,
    sourceBounds: Rect,
    sourceView: View?,
    historyButtonBounds: () -> Rect,
    conversationPageColor: Color,
    historySnapshotLayer: GraphicsLayer,
    historySnapshotRequested: AtomicBoolean,
    onRequestSnapshot: () -> Unit,
    onSourceHiddenChange: (Boolean) -> Unit,
    onOpeningChange: (Boolean) -> Unit,
) {
    var releaseCover: (() -> Unit)? = null
    var sessionOwnsSource = false
    try {
        val activity = context as? ComponentActivity ?: return
        val bounds = sourceView?.liveTransitionBoundsInActivity(activity)
            ?: historyButtonBounds().takeUnless { it.isEmpty } ?: sourceBounds
        val anchor = TransitionAnchorFrame(bounds, minOf(bounds.width, bounds.height) / 2f, bitmap = null)
        fun returnAnchor(frame: TransitionAnchorFrame) = TransitionAnchorProvider {
            val currentBounds = sourceView?.liveTransitionBoundsInActivity(activity, coveredWindow = true)
                ?: historyButtonBounds()
            frame.copy(boundsInWindow = currentBounds).takeIf { it.hasBounds }
        }
        val result = ActivityTransitionCoordinator.open(
            activity,
            TransitionRouteId.AiProgressToHistory,
            AppComponentNames.intentFor(context, AppComponentNames.AiImportHistoryActivity),
            TransitionPayload(
                openingAnchor = anchor,
                returnAnchorProvider = returnAnchor(anchor),
                backgroundColor = conversationPageColor.toArgb(),
                onOpeningSourceHandoff = { releaseCover?.invoke() },
                onSourceReleased = {
                    onSourceHiddenChange(false)
                    onOpeningChange(false)
                },
                openingSourceView = sourceView
            ),
            prepareLegacy = { pending ->
                withFrameNanos { }
                val captured = anchor.copy(bitmap = captureGlassWindowRegion(activity.window, bounds))
                releaseCover = activity.attachOpeningSourceSnapshotHandoff(captured)
                val background = if (releaseCover != null) {
                    onSourceHiddenChange(true)
                    historySnapshotRequested.set(true)
                    onRequestSnapshot()
                    withFrameNanos { }
                    withFrameNanos { }
                    runCatching { historySnapshotLayer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                } else null
                pending.copy(
                    openingAnchor = captured,
                    returnAnchorProvider = returnAnchor(captured),
                    backgroundBitmap = background
                )
            }
        )
        sessionOwnsSource = result !is TransitionLaunchResult.Failed
    } finally {
        if (!sessionOwnsSource) {
            releaseCover?.invoke()
            onSourceHiddenChange(false)
            onOpeningChange(false)
        }
    }
}
