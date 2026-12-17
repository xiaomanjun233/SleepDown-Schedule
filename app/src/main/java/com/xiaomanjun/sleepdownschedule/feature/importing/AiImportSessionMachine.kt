package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.ai.AiRequestUsage
import com.xiaomanjun.sleepdownschedule.core.ai.AiUsageTotals
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivity
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportWaitPhase
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified observable snapshot of the active AI import session consumed by progress UI,
 * foreground service, history persistence, and import preview.
 */
internal data class AiImportSessionState(
    val progress: AiEduImportProgress? = null,
    val liveReasoning: AiImportLiveReasoning = AiImportLiveReasoning(),
    val previewDraft: ImportDraft? = null,
    val historySelection: ImportDraft? = null,
    val finalImportRequest: AiEduFinalImportRequest? = null,
) {
    val phase: AiImportPhase? get() = progress?.phase
    val taskId: String get() = progress?.taskId.orEmpty()
}

/**
 * Single-owner synchronized state machine for an AI import session.
 *
 * All lifecycle transitions (begin, stream, checkpoint, pause, clarification, completion,
 * failure, recall, confirmation actions, and queued turn advancement) execute atomically
 * under one lock with generation/task-id guards so late callbacks from superseded tasks
 * can never corrupt live state.
 */
internal class AiImportSessionMachine {
    private val lock = Any()
    private val _state = MutableStateFlow(AiImportSessionState())
    val state: StateFlow<AiImportSessionState> = _state.asStateFlow()

    private val _progress = MutableStateFlow<AiEduImportProgress?>(null)
    val progress: StateFlow<AiEduImportProgress?> = _progress.asStateFlow()

    private val _liveReasoning = MutableStateFlow(AiImportLiveReasoning())
    val liveReasoning: StateFlow<AiImportLiveReasoning> = _liveReasoning.asStateFlow()

    private val _historySelection = MutableStateFlow<ImportDraft?>(null)
    val historySelection: StateFlow<ImportDraft?> = _historySelection.asStateFlow()

    private val _previewDraft = MutableStateFlow<ImportDraft?>(null)
    val previewDraft: StateFlow<ImportDraft?> = _previewDraft.asStateFlow()

    private val _finalImportRequest = MutableStateFlow<AiEduFinalImportRequest?>(null)
    val finalImportRequest: StateFlow<AiEduFinalImportRequest?> = _finalImportRequest.asStateFlow()

    private var reasoningGeneration = 0L
    private var checkpointGenerationClock = 0L

    private var onConfirm: (() -> Unit)? = null
    private var onSecondaryConfirm: (() -> Unit)? = null
    private var onScreenMode: (() -> Unit)? = null
    private var onCancel: (() -> Unit)? = null

    fun beginReasoning(taskId: String): (String) -> Unit = synchronized(lock) {
        if (activeProgressLocked(taskId) == null) {
            return@synchronized { _: String -> }
        }
        val generation = ++reasoningGeneration
        val currentReasoning = _liveReasoning.value
        publishLiveReasoningLocked(
            AiImportLiveReasoning(
                taskId = taskId,
                usage = currentReasoning.takeIf { it.taskId == taskId }?.usage ?: AiUsageTotals(),
                startedAtNanos = currentReasoning.takeIf { it.taskId == taskId }?.startedAtNanos ?: System.nanoTime()
            )
        )
        return@synchronized { text: String ->
            synchronized(lock) {
                val current = _progress.value
                if (generation == reasoningGeneration && current?.taskId == taskId && current.phase.active) {
                    publishLiveReasoningLocked(
                        _liveReasoning.value.copy(
                            taskId = taskId,
                            text = text,
                            waitPhase = AiImportWaitPhase.MODEL_OUTPUT,
                            activityAtNanos = System.nanoTime()
                        )
                    )
                }
            }
        }
    }

    fun updateStream(
        taskId: String,
        nativeReasoning: Boolean,
        output: String,
        nowNanos: Long = System.nanoTime()
    ) = synchronized(lock) {
        if (activeProgressLocked(taskId) != null) {
            publishLiveReasoningLocked(
                _liveReasoning.value.copy(
                    taskId = taskId,
                    nativeReasoning = nativeReasoning,
                    courses = completeStreamingCourses(output),
                    waitPhase = AiImportWaitPhase.MODEL_OUTPUT,
                    activityAtNanos = nowNanos
                )
            )
        }
    }

    fun updateActivity(taskId: String, activity: AiImportActivity) = synchronized(lock) {
        if (activeProgressLocked(taskId) != null) {
            // Presentation can be coalesced/delayed. It must not rewind the actual transport/tool clock.
            publishLiveReasoningLocked(_liveReasoning.value.copy(taskId = taskId, activity = activity))
        }
    }

    fun updateUsage(taskId: String, usage: AiRequestUsage) = synchronized(lock) {
        if (activeProgressLocked(taskId) != null) {
            publishLiveReasoningLocked(
                _liveReasoning.value.copy(usage = _liveReasoning.value.usage.plus(usage))
            )
        }
    }

    fun updateWaitPhase(
        taskId: String,
        phase: AiImportWaitPhase,
        nowNanos: Long = System.nanoTime()
    ) = synchronized(lock) {
        if (activeProgressLocked(taskId) != null) {
            publishLiveReasoningLocked(
                _liveReasoning.value.copy(
                    taskId = taskId,
                    waitPhase = phase,
                    activityAtNanos = nowNanos
                )
            )
        }
    }

    fun update(progress: AiEduImportProgress?) {
        synchronized(lock) {
            val current = _progress.value
            if (progress != null && current != null &&
                current.phase == AiImportPhase.RUNNING &&
                current.taskId.isNotBlank() &&
                (progress.taskId != current.taskId || progress.awaitingConfirmation)
            ) {
                // Stale confirmation or unrelated task snapshots cannot hijack an active running task.
                // Legitimate replacement must go through beginTask(...), beginConfirmation(...), or update(null).
                return
            }
            val next = if (progress != null && current != null && current.taskId == progress.taskId) {
                val merged = if (progress.checkpointRevision > current.checkpointRevision ||
                    progress.checkpointGeneration > current.checkpointGeneration
                ) progress else progress.withCheckpointsFrom(current)
                checkpointGenerationClock = maxOf(checkpointGenerationClock, merged.checkpointGeneration)
                merged
            } else {
                progress?.let { incoming ->
                    checkpointGenerationClock = maxOf(checkpointGenerationClock, incoming.checkpointGeneration)
                    if (incoming.checkpoints.isNotEmpty() || incoming.checkpointGeneration > 0L) {
                        incoming.copy(
                            checkpoints = immutableCheckpoints(incoming.checkpoints.map { it.forTask(incoming.taskId) }),
                            checkpointLineageId = incoming.checkpointLineageId.ifBlank { incoming.taskId }
                        )
                    } else {
                        incoming.copy(
                            checkpoints = emptyList(),
                            selectedCheckpointId = null,
                            checkpointSelectionLocked = false,
                            checkpointNotice = null,
                            checkpointRevision = 0,
                            checkpointLineageId = incoming.checkpointLineageId.ifBlank { incoming.taskId },
                            checkpointGeneration = 0
                        )
                    }
                }
            }
            publishProgressLocked(next)
            if (next?.selectedCheckpointId != null) restoreSelectedPreviewLocked()
            syncAggregateStateLocked()
        }
    }

    /** A new attempt only inherits stages when its caller explicitly names their previous task. */
    fun beginTask(
        progress: AiEduImportProgress,
        baseDraft: ImportDraft? = null,
        preserveCheckpointsFromTaskId: String? = null
    ) = synchronized(lock) {
        require(progress.taskId.isNotBlank()) { "导入任务标识不能为空" }
        val source = preserveCheckpointsFromTaskId?.let { taskId ->
            // Explicitly supplied history is independent of the live task being replaced.
            progress.takeIf { it.checkpoints.any { checkpoint -> checkpoint.taskId == taskId } }
                ?: _progress.value?.takeIf { it.taskId == taskId }
        }
        checkpointGenerationClock = maxOf(checkpointGenerationClock, source?.checkpointGeneration ?: 0L) + 1
        var next = progress.copy(
            checkpoints = immutableCheckpoints(
                source?.checkpoints.orEmpty()
                    .filter { it.taskId == preserveCheckpointsFromTaskId }
                    .map { it.forTask(progress.taskId, baseDraft?.config) }
            ),
            selectedCheckpointId = source?.selectedCheckpointId,
            checkpointSelectionLocked = source?.checkpointSelectionLocked ?: false,
            checkpointNotice = source?.checkpointNotice,
            checkpointRevision = source?.checkpointRevision ?: 0,
            checkpointLineageId = source?.checkpointLineageId?.ifBlank { preserveCheckpointsFromTaskId.orEmpty() }
                ?: progress.taskId,
            checkpointGeneration = checkpointGenerationClock
        )
        if (baseDraft != null) {
            next = appendImportCheckpoint(next, baseDraft, "修改前课表", AiImportCheckpointKind.BASELINE)
                .fold(onSuccess = { it.first }, onFailure = { next.copy(checkpointNotice = it.message) })
        }
        clearActionsLocked()
        _previewDraft.value = null
        _finalImportRequest.value = null
        publishProgressLocked(boundedCheckpointProgress(next))
        restoreSelectedPreviewLocked()
        syncAggregateStateLocked()
    }

    /** Explicitly starts a new confirmation session and binds its one-shot actions atomically. */
    fun beginConfirmation(
        progress: AiEduImportProgress,
        onConfirm: (() -> Unit)? = null,
        onSecondaryConfirm: (() -> Unit)? = null,
        onScreenMode: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null,
    ) = synchronized(lock) {
        clearActionsLocked()
        val incoming = progress.copy(
            awaitingConfirmation = true,
            finished = false,
            error = null,
            checkpoints = emptyList(),
            selectedCheckpointId = null,
            checkpointSelectionLocked = false,
            checkpointNotice = null,
            checkpointRevision = 0,
            checkpointLineageId = progress.checkpointLineageId.ifBlank { progress.taskId },
            checkpointGeneration = 0,
        )
        publishProgressLocked(incoming)
        this.onConfirm = onConfirm
        this.onSecondaryConfirm = onSecondaryConfirm
        this.onScreenMode = onScreenMode
        this.onCancel = onCancel
        syncAggregateStateLocked()
    }

    /**
     * Atomically verifies confirmation ownership, updates the prompt, consumes the one-shot confirm
     * callback, and invokes it outside the state lock so replaying a stale UI snapshot is a no-op.
     */
    fun confirmWithPrompt(expectedTaskId: String, prompt: String): Boolean {
        val action = synchronized(lock) {
            val current = _progress.value
            if (current == null || !current.awaitingConfirmation || current.taskId != expectedTaskId) {
                return@synchronized null
            }
            val callback = onConfirm ?: return@synchronized null
            clearActionsLocked()
            publishProgressLocked(current.copy(userPrompt = prompt))
            syncAggregateStateLocked()
            callback
        } ?: return false
        action.invoke()
        return true
    }

    /** Applies a recalled turn snapshot atomically, advancing the checkpoint generation clock. */
    fun applyRecall(expectedTaskId: String, recalled: AiEduImportProgress): Boolean = synchronized(lock) {
        val current = _progress.value ?: return@synchronized false
        if (current.taskId != expectedTaskId) return@synchronized false
        checkpointGenerationClock = maxOf(checkpointGenerationClock, recalled.checkpointGeneration)
        publishProgressLocked(recalled)
        if (recalled.selectedCheckpointId != null) restoreSelectedPreviewLocked()
        syncAggregateStateLocked()
        true
    }

    /**
     * Explicit transition: RUNNING/CONFIRMING -> WAITING_FOR_INPUT (user pause).
     * Captures live reasoning text and commits state BEFORE invoking [onPaused] so side-effect
     * exceptions cannot undo the state transition.
     */
    fun pauseTask(
        taskId: String,
        summary: String = "已停止当前解析。补充要求后可继续，已选材料会保留。",
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? {
        val paused = synchronized(lock) {
            val current = activeProgressLocked(taskId) ?: return null
            val next = current.copy(
                finished = true,
                awaitingConfirmation = false,
                awaitingUserInput = true,
                error = null,
                reasoningOutput = _liveReasoning.value.text,
                liveSummary = summary
            ).withCheckpointsFrom(current)
            publishProgressLocked(next)
            syncAggregateStateLocked()
            _progress.value
        } ?: return null
        onPaused()
        return paused
    }

    /**
     * Explicit transition: RUNNING -> WAITING_FOR_INPUT (model clarification requested).
     * Commits state before invoking [onPaused] so external exceptions cannot hide the waiting state.
     */
    fun requestClarification(
        taskId: String,
        questions: List<String>,
        summary: String,
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? {
        val waiting = synchronized(lock) {
            val current = activeProgressLocked(taskId) ?: return null
            val next = current.copy(
                finished = true,
                awaitingConfirmation = false,
                awaitingUserInput = true,
                clarificationQuestions = questions,
                reasoningOutput = _liveReasoning.value.text,
                liveSummary = summary,
                error = null
            ).withCheckpointsFrom(current)
            publishProgressLocked(next)
            syncAggregateStateLocked()
            _progress.value
        } ?: return null
        onPaused()
        return waiting
    }

    /** Explicit transition: active task -> FAILED. State commits before [onPaused] runs. */
    fun failTask(
        taskId: String,
        step: String,
        message: String,
        reasoningOutput: String = "",
        aiOutput: String = "",
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? {
        val failed = synchronized(lock) {
            val current = activeProgressLocked(taskId) ?: return null
            val next = current.copy(
                steps = current.steps + step,
                liveSummary = message,
                reasoningOutput = reasoningOutput.ifBlank { current.reasoningOutput },
                aiOutput = aiOutput.ifBlank { current.aiOutput },
                error = message,
                awaitingConfirmation = false,
                finished = true
            ).withCheckpointsFrom(current)
            publishProgressLocked(next)
            syncAggregateStateLocked()
            _progress.value
        } ?: return null
        onPaused()
        return failed
    }

    /** Explicit transition: active task -> COMPLETED. */
    fun completeTask(
        taskId: String,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = synchronized(lock) {
        val current = activeProgressLocked(taskId) ?: return@synchronized null
        val completed = transform(current)
            .copy(taskId = taskId, awaitingConfirmation = false, finished = true, error = null)
            .withCheckpointsFrom(current)
        publishProgressLocked(completed)
        syncAggregateStateLocked()
        _progress.value
    }

    /**
     * Explicit transition: COMPLETED -> FAILED when history persistence fails after preview
     * publication, preserving the published preview and any queued user input.
     *
     * State is committed BEFORE invoking [onLockedAction] so external notification or service
     * exceptions can never leave the session falsely reporting COMPLETED.
     */
    fun failCompletedHistorySave(
        completed: AiEduImportProgress,
        message: String,
        onLockedAction: () -> Unit
    ): Boolean {
        val transitioned = synchronized(lock) {
            if (!matchesCompletedTurnLocked(completed)) return@synchronized false
            val failed = completed.copy(error = message, awaitingConfirmation = false)
            publishProgressLocked(failed)
            if (failed.selectedCheckpointId != null) restoreSelectedPreviewLocked()
            syncAggregateStateLocked()
            true
        }
        if (!transitioned) return false
        onLockedAction()
        return true
    }

    /** Closing a turn and accepting the last message must be mutually exclusive. */
    fun acceptActiveInput(taskId: String, submit: () -> Boolean): Boolean = synchronized(lock) {
        activeProgressLocked(taskId) != null && submit()
    }

    fun publishCheckpoint(
        taskId: String,
        draft: ImportDraft,
        label: String = "已校验结果",
        kind: AiImportCheckpointKind = AiImportCheckpointKind.AI
    ): Result<AiImportCheckpoint> = synchronized(lock) {
        val current = activeProgressLocked(taskId)
            ?: return@synchronized Result.failure(IllegalStateException("导入任务已停止或已切换"))
        appendImportCheckpoint(current, draft, label, kind).map { (next, checkpoint) ->
            publishProgressLocked(next)
            restoreSelectedPreviewLocked()
            syncAggregateStateLocked()
            checkpoint
        }.onFailure {
            publishProgressLocked(current.copy(checkpointNotice = it.message))
            syncAggregateStateLocked()
        }
    }

    /** Atomically gate small task-owned side effects against a replacement attempt. */
    fun withCurrentTask(taskId: String, action: () -> Unit): Boolean = synchronized(lock) {
        if (_progress.value?.taskId != taskId) return@synchronized false
        action()
        true
    }

    fun reportHistoryFailure(progress: AiEduImportProgress) = synchronized(lock) {
        if (_progress.value === progress) {
            publishProgressLocked(progress.copy(checkpointNotice = "导入历史保存失败，当前预览已保留。"))
            syncAggregateStateLocked()
        }
    }

    /** A recall keeps the task ID but advances its generation. A late turn cannot reopen it. */
    fun withCompletedTurn(completed: AiEduImportProgress, action: () -> Unit): Boolean = synchronized(lock) {
        if (!matchesCompletedTurnLocked(completed)) return@synchronized false
        action()
        true
    }

    /** User history actions branch explicitly without changing a currently running workspace. */
    fun forkHistoryCheckpointProgress(progress: AiEduImportProgress): AiEduImportProgress = synchronized(lock) {
        val live = _progress.value?.takeIf { sameCheckpointLineage(it, progress) }
        val taskId = "history-${UUID.randomUUID()}"
        val checkpoints = (live?.checkpoints.orEmpty() + progress.checkpoints).distinctBy { it.id }
            .map { it.forTask(taskId) }
        require(
            checkpoints.size <= AiImportCheckpoint.MaxRetainedCount &&
                checkpoints.sumOf { it.retainedBytes }.toLong() <= AiImportCheckpoint.MaxRetainedBytes
        ) {
            AiImportCheckpoint.LimitMessage
        }
        if (live != null && checkpoints.map { it.id }.toSet() != live.checkpoints.map { it.id }.toSet()) {
            // Keep the shared immutable stages discoverable, without changing the live choice or run.
            publishProgressLocked(
                live.copy(
                    checkpoints = immutableCheckpoints(checkpoints.map { it.forTask(live.taskId) }),
                    checkpointRevision = live.checkpointRevision + 1
                )
            )
            syncAggregateStateLocked()
        }
        checkpointGenerationClock = maxOf(
            checkpointGenerationClock,
            progress.checkpointGeneration,
            live?.checkpointGeneration ?: 0L
        ) + 1
        progress.copy(
            taskId = taskId,
            checkpoints = immutableCheckpoints(checkpoints),
            checkpointLineageId = progress.checkpointLineageId.ifBlank { progress.taskId.ifBlank { taskId } },
            checkpointGeneration = checkpointGenerationClock
        )
    }

    fun selectCheckpoint(taskId: String, checkpointId: String): Result<ImportDraft> = synchronized(lock) {
        val current = _progress.value?.takeIf { it.taskId == taskId }
            ?: return@synchronized Result.failure(IllegalStateException("导入任务已切换"))
        val checkpoint = current.checkpoints.firstOrNull { it.id == checkpointId }
            ?: return@synchronized Result.failure(IllegalArgumentException("未找到这个阶段"))
        val base = checkpoint.restore().getOrElse { return@synchronized Result.failure(it) }.config
        selectImportCheckpoint(current, checkpointId, base).map { (next, draft) ->
            checkpointGenerationClock = maxOf(checkpointGenerationClock, next.checkpointGeneration) + 1
            publishProgressLocked(next.copy(checkpointGeneration = checkpointGenerationClock))
            _previewDraft.value = draft
            syncAggregateStateLocked()
            draft
        }
    }

    fun editCheckpointJson(taskId: String, checkpointId: String, json: String): Result<AiImportCheckpoint> =
        synchronized(lock) {
            val current = _progress.value?.takeIf { it.taskId == taskId }
                ?: return@synchronized Result.failure(IllegalStateException("导入任务已切换"))
            val checkpoint = current.checkpoints.firstOrNull { it.id == checkpointId }
                ?: return@synchronized Result.failure(IllegalArgumentException("未找到这个阶段"))
            val base = checkpoint.restore().getOrElse { return@synchronized Result.failure(it) }.config
            editImportCheckpoint(current, checkpointId, json, base).map { (next, edited) ->
                checkpointGenerationClock = maxOf(checkpointGenerationClock, next.checkpointGeneration) + 1
                publishProgressLocked(next.copy(checkpointGeneration = checkpointGenerationClock))
                restoreSelectedPreviewLocked()
                syncAggregateStateLocked()
                edited
            }.onFailure {
                publishProgressLocked(current.copy(checkpointNotice = it.message))
                syncAggregateStateLocked()
            }
        }

    fun setActions(
        onConfirm: (() -> Unit)? = null,
        onSecondaryConfirm: (() -> Unit)? = null,
        onScreenMode: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ) {
        synchronized(lock) {
            this.onConfirm = onConfirm
            this.onSecondaryConfirm = onSecondaryConfirm
            this.onScreenMode = onScreenMode
            this.onCancel = onCancel
        }
    }

    /** Publish a task update and its validated preview together, rejecting stopped/stale attempts. */
    fun updateActiveTask(
        taskId: String,
        preview: ImportDraft? = null,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = synchronized(lock) {
        val current = activeProgressLocked(taskId) ?: return@synchronized null
        var next = transform(current).copy(taskId = taskId).withCheckpointsFrom(current)
        if (preview != null) {
            next = appendImportCheckpoint(next, preview, "完成结果", AiImportCheckpointKind.AI)
                .fold(onSuccess = { it.first }, onFailure = { next.copy(checkpointNotice = it.message) })
        }
        publishProgressLocked(next)
        if (preview != null) restoreSelectedPreviewLocked()
        syncAggregateStateLocked()
        _progress.value
    }

    fun clearActions() {
        synchronized(lock) {
            clearActionsLocked()
        }
    }

    fun confirm() = consumeAction { onConfirm }

    fun secondaryConfirm() = consumeAction { onSecondaryConfirm }

    fun useScreenMode() = consumeAction { onScreenMode }

    fun cancel() {
        val action = synchronized(lock) {
            val callback = onCancel
            clearActionsLocked()
            _progress.value?.takeIf { it.awaitingConfirmation }?.let { current ->
                _previewDraft.value = null
                update(current.copy(awaitingConfirmation = false, finished = true, returnToBrowser = true))
            }
            callback
        }
        action?.invoke()
    }

    fun selectHistoryDraft(draft: ImportDraft) {
        synchronized(lock) {
            _historySelection.value = draft
            syncAggregateStateLocked()
        }
    }

    fun consumeHistoryDraft() {
        synchronized(lock) {
            _historySelection.value = null
            syncAggregateStateLocked()
        }
    }

    fun setPreviewDraft(draft: ImportDraft?) {
        synchronized(lock) {
            val current = _progress.value
            if (current?.selectedCheckpointId != null) {
                restoreSelectedPreviewLocked()
            } else {
                _previewDraft.value = draft?.let {
                    runCatching { ScheduleImportParser.validateEditedDraft(it) }.getOrNull()
                }
            }
            syncAggregateStateLocked()
        }
    }

    fun requestFinalImport(
        draft: ImportDraft,
        createNewSchedule: Boolean,
        expectedScheduleId: Int,
        liveTaskId: String? = null
    ) {
        val verified = liveTaskId?.let { taskId ->
            EduVerifiedScripts.current.value?.takeIf { it.proposal.taskId == taskId && it.matchesDraft(draft) }
        }
        synchronized(lock) {
            _finalImportRequest.value = AiEduFinalImportRequest(draft, createNewSchedule, expectedScheduleId, verified)
            syncAggregateStateLocked()
        }
    }

    fun claimFinalImportRequest(request: AiEduFinalImportRequest): Boolean = synchronized(lock) {
        val claimed = _finalImportRequest.compareAndSet(request, null)
        if (claimed) syncAggregateStateLocked()
        claimed
    }

    private fun activeProgressLocked(taskId: String): AiEduImportProgress? =
        _progress.value?.takeIf { it.taskId == taskId && it.phase.active }

    private fun matchesCompletedTurnLocked(completed: AiEduImportProgress): Boolean {
        val current = _progress.value ?: return false
        return current.taskId == completed.taskId &&
            current.checkpointGeneration == completed.checkpointGeneration &&
            current.phase == AiImportPhase.COMPLETED
    }

    private fun consumeAction(selector: () -> (() -> Unit)?) {
        val action = synchronized(lock) {
            selector().also { clearActionsLocked() }
        }
        action?.invoke()
    }

    private fun clearActionsLocked() {
        onConfirm = null
        onSecondaryConfirm = null
        onScreenMode = null
        onCancel = null
    }

    private fun publishLiveReasoningLocked(next: AiImportLiveReasoning) {
        _liveReasoning.value = next
        syncAggregateStateLocked()
    }

    private fun publishProgressLocked(next: AiEduImportProgress?) {
        if (next?.taskId != _progress.value?.taskId || next == null) {
            reasoningGeneration++
            _liveReasoning.value = AiImportLiveReasoning(taskId = next?.taskId.orEmpty())
            _previewDraft.value = null
        }
        _progress.value = next
        if (next?.awaitingConfirmation == true && !next.requestSent && next.checkpoints.isEmpty()) {
            _previewDraft.value = null
        }
        if (next == null || (next.finished && !next.awaitingConfirmation)) clearActionsLocked()
    }

    private fun restoreSelectedPreviewLocked() {
        val current = _progress.value
        _previewDraft.value = current?.checkpoints?.firstOrNull {
            it.id == current.selectedCheckpointId && it.taskId == current.taskId
        }?.restore()?.getOrNull()
    }

    private fun syncAggregateStateLocked() {
        _state.value = AiImportSessionState(
            progress = _progress.value,
            liveReasoning = _liveReasoning.value,
            previewDraft = _previewDraft.value,
            historySelection = _historySelection.value,
            finalImportRequest = _finalImportRequest.value,
        )
    }
}

private fun AiEduImportProgress.withCheckpointsFrom(source: AiEduImportProgress): AiEduImportProgress = copy(
    checkpoints = source.checkpoints,
    selectedCheckpointId = source.selectedCheckpointId,
    checkpointSelectionLocked = source.checkpointSelectionLocked,
    checkpointNotice = source.checkpointNotice,
    checkpointRevision = source.checkpointRevision,
    checkpointLineageId = source.checkpointLineageId,
    checkpointGeneration = source.checkpointGeneration,
)
