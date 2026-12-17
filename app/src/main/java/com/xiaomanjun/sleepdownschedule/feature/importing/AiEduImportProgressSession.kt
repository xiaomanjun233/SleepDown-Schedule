package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.*


import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivity
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportWaitPhase

data class AiEduImportProgress(
    val taskId: String = "",
    val steps: List<String> = emptyList(),
    val routeLabel: String = "",
    val requestPreview: String = "",
    val pageText: String = "",
    val hasReadablePageText: Boolean? = null,
    val screenshotPreviews: List<RenderedPageImage> = emptyList(),
    val userPrompt: String = "帮我按规则导入这份课表",
    val requestInstructions: String = "",
    val attachmentTitle: String = "",
    val requestSent: Boolean = false,
    val reasoningOutput: String = "",
    val aiOutput: String = "",
    val assistantMessage: String = "",
    /** Human-readable state while the model is still processing the active request. */
    val liveSummary: String = "",
    val awaitingConfirmation: Boolean = false,
    val awaitingUserInput: Boolean = false,
    val clarificationQuestions: List<String> = emptyList(),
    val confirmActionLabel: String = "",
    val secondaryConfirmActionLabel: String = "",
    val screenModeActionLabel: String = "",
    val cancelActionLabel: String = "返回重抓",
    val confirmationTitle: String = "",
    val confirmationMessage: String = "",
    val returnToBrowser: Boolean = false,
    val finished: Boolean = false,
    val error: String? = null,
    val conversationTurns: List<AiEduImportConversationTurn> = emptyList(),
    val checkpoints: List<AiImportCheckpoint> = emptyList(),
    val selectedCheckpointId: String? = null,
    val checkpointSelectionLocked: Boolean = false,
    val checkpointNotice: String? = null,
    val checkpointRevision: Long = 0,
    val checkpointLineageId: String = "",
    val checkpointGeneration: Long = 0,
    val activityReports: List<AiImportReport> = emptyList()
)

/** A pause ends the current turn but still awaits user input. Confirmation belongs to a live task. */
internal enum class AiImportPhase(val active: Boolean = false) {
    RUNNING(true), CONFIRMING(true), WAITING_FOR_INPUT, COMPLETED, FAILED
}

internal val AiEduImportProgress.phase: AiImportPhase get() = when {
    awaitingUserInput -> AiImportPhase.WAITING_FOR_INPUT
    error != null -> AiImportPhase.FAILED
    finished -> AiImportPhase.COMPLETED
    awaitingConfirmation -> AiImportPhase.CONFIRMING
    else -> AiImportPhase.RUNNING
}

data class AiEduImportConversationTurn(
    val userPrompt: String,
    val reasoningOutput: String = "",
    val aiOutput: String = "",
    val artifactPayload: String = "",
    val status: String = "已完成",
    val assistantMessage: String = "",
    val activityReports: List<AiImportReport> = emptyList()
)

internal fun archiveImportTurn(progress: AiEduImportProgress, draft: ImportDraft? = null): List<AiEduImportConversationTurn> {
    val turn = AiEduImportConversationTurn(progress.userPrompt, progress.reasoningOutput, progress.aiOutput,
        progress.checkpoints.lastOrNull { it.taskId == progress.taskId }?.payload
            ?: draft?.let { draftToPayload(it).toString() }.orEmpty(),
        when { progress.error != null -> progress.error; progress.awaitingUserInput -> "已停止，等待补充"; else -> "已完成" },
        progress.assistantMessage, progress.activityReports)
    val previous = progress.conversationTurns
    val archived = if (previous.lastOrNull()?.let { it.userPrompt == turn.userPrompt && it.aiOutput == turn.aiOutput } == true)
        previous.dropLast(1) + turn else previous + turn
    return boundedImportConversationTurns(archived)
}

internal data class AiImportRecallResult(
    val progress: AiEduImportProgress,
    val recalledPrompt: String,
    val restoredDraft: ImportDraft?,
)

internal fun rollbackAiImportToTurn(
    current: AiEduImportProgress,
    targetTurnIndex: Int,
    config: ScheduleConfigEntity,
    allowRestartInitial: Boolean,
): AiImportRecallResult? {
    val archived = current.conversationTurns
    val totalTurns = archived.size + 1
    if (targetTurnIndex !in 0 until totalTurns) return null
    val effectiveTaskId = current.taskId.ifBlank { "recalled-${UUID.randomUUID()}" }
    val nextGeneration = current.checkpointGeneration + 1
    if (targetTurnIndex == 0) {
        if (!allowRestartInitial) return null
        val recalledPrompt = archived.firstOrNull()?.userPrompt ?: current.userPrompt
        val nextProgress = current.copy(
            taskId = effectiveTaskId,
            userPrompt = recalledPrompt,
            requestInstructions = "",
            conversationTurns = emptyList(),
            checkpoints = emptyList(),
            selectedCheckpointId = null,
            checkpointSelectionLocked = false,
            checkpointNotice = null,
            checkpointRevision = current.checkpointRevision + 1,
            checkpointGeneration = nextGeneration,
            activityReports = emptyList(),
            steps = emptyList(),
            reasoningOutput = "",
            aiOutput = "",
            assistantMessage = "",
            clarificationQuestions = emptyList(),
            error = null,
            requestSent = false,
            finished = true,
            awaitingConfirmation = false,
            awaitingUserInput = true,
            liveSummary = "已撤回消息，修改后点击发送即可重新解析。",
        )
        return AiImportRecallResult(
            progress = nextProgress,
            recalledPrompt = recalledPrompt,
            restoredDraft = null,
        )
    }

    val recalledPrompt = if (targetTurnIndex < archived.size) {
        archived[targetTurnIndex].userPrompt
    } else {
        current.userPrompt
    }
    val previousTurn = archived[targetTurnIndex - 1]
    val remainingArchived = archived.take(targetTurnIndex - 1)
    val allowedPayloads = (remainingArchived.map { it.artifactPayload } + previousTurn.artifactPayload)
        .filter { it.isNotBlank() }
        .toSet()
    val retainedCheckpoints = current.checkpoints
        .filter { it.payload in allowedPayloads }
        .map { it.forTask(effectiveTaskId, config) }
        .toMutableList()
    val restoredDraft = previousTurn.artifactPayload.takeIf { it.isNotBlank() }?.let { payload ->
        parseCheckpointDraft(payload, config).getOrNull()
    } ?: retainedCheckpoints.lastOrNull()?.restore(config)?.getOrNull()
    if (restoredDraft != null && previousTurn.artifactPayload.isNotBlank() &&
        retainedCheckpoints.none { it.payload == previousTurn.artifactPayload }
    ) {
        retainedCheckpoints += AiImportCheckpoint.create(
            taskId = effectiveTaskId,
            draft = restoredDraft,
            label = "恢复阶段",
            kind = AiImportCheckpointKind.BASELINE,
        )
    }
    val selectedCheckpointId = retainedCheckpoints.lastOrNull {
        previousTurn.artifactPayload.isNotBlank() && it.payload == previousTurn.artifactPayload
    }?.id ?: retainedCheckpoints.lastOrNull()?.id
    val requestInstructions = (remainingArchived.map { it.userPrompt } + previousTurn.userPrompt)
        .filter { it.isNotBlank() }
        .joinToString("\n用户补充：")
    val nextProgress = current.copy(
        taskId = effectiveTaskId,
        userPrompt = previousTurn.userPrompt,
        requestInstructions = requestInstructions,
        reasoningOutput = previousTurn.reasoningOutput,
        aiOutput = previousTurn.aiOutput,
        assistantMessage = previousTurn.assistantMessage,
        activityReports = previousTurn.activityReports,
        conversationTurns = remainingArchived,
        checkpoints = immutableCheckpoints(retainedCheckpoints),
        selectedCheckpointId = selectedCheckpointId,
        checkpointSelectionLocked = false,
        checkpointNotice = null,
        checkpointRevision = current.checkpointRevision + 1,
        checkpointGeneration = nextGeneration,
        clarificationQuestions = emptyList(),
        awaitingConfirmation = false,
        awaitingUserInput = previousTurn.status == "已停止，等待补充",
        requestSent = true,
        finished = true,
        error = null,
        liveSummary = "已撤回消息，修改后可重新发送。",
    )
    return AiImportRecallResult(
        progress = nextProgress,
        recalledPrompt = recalledPrompt,
        restoredDraft = restoredDraft,
    )
}

/** Maps the import pipeline onto the same user-visible execution vocabulary as Today Agent. */
fun aiEduAgentRunStatuses(progress: AiEduImportProgress): List<AgentRunStatus> =
    progress.steps.map { aiImportStepStatus(it) }

internal fun aiImportStepStatus(step: String, recordedPhase: AgentItemPhase? = null): AgentRunStatus {
    val icon = when {
        step.contains("页面") || step.contains("DOM") || step.contains("截图") || step.contains("识屏") ->
            AgentRunStatusIcon.SEARCH
        step.contains("配置") -> AgentRunStatusIcon.SETTINGS
        step.contains("校验") || step.contains("预览") || step.contains("课表") ->
            AgentRunStatusIcon.SCHEDULE
        else -> AgentRunStatusIcon.THINKING
    }
    if (recordedPhase != null) return AgentRunStatus(icon = icon, text = step, phase = recordedPhase)
    // Import history predates typed events. Decode only the local suffixes we emit.
    val phase = when {
        step.endsWith(" · 未完成") -> AgentItemPhase.FAILED
        step.endsWith(" · 已复用") -> AgentItemPhase.RETRIEVED
        else -> AgentItemPhase.LEGACY
    }
    val text = if (phase == AgentItemPhase.LEGACY) step else step.substringBeforeLast(" · ")
    return AgentRunStatus(icon = icon, text = text, phase = phase)
}

/**
 * Process-local facade over [AiImportSessionMachine] bridging the import WebView/manual flow,
 * background service, history store, and dedicated progress Activity.
 *
 * Actions are one-shot: choosing any confirmation path releases every captured callback before
 * invoking the selected one. Terminal progress also releases callbacks, preventing an Activity or
 * captured WebView from being retained after the task has finished.
 */
object AiEduImportProgressSession {
    internal val machine = AiImportSessionMachine()

    internal val sessionState: StateFlow<AiImportSessionState> get() = machine.state
    val progress: StateFlow<AiEduImportProgress?> get() = machine.progress
    internal val liveReasoning: StateFlow<AiImportLiveReasoning> get() = machine.liveReasoning
    val historySelection: StateFlow<ImportDraft?> get() = machine.historySelection
    val previewDraft: StateFlow<ImportDraft?> get() = machine.previewDraft
    internal val finalImportRequest: StateFlow<AiEduFinalImportRequest?> get() = machine.finalImportRequest

    internal fun beginReasoning(taskId: String): (String) -> Unit = machine.beginReasoning(taskId)

    internal fun updateStream(
        taskId: String,
        nativeReasoning: Boolean,
        output: String,
        nowNanos: Long = System.nanoTime()
    ) = machine.updateStream(taskId, nativeReasoning, output, nowNanos)

    internal fun updateActivity(taskId: String, activity: AiImportActivity) =
        machine.updateActivity(taskId, activity)

    internal fun updateUsage(
        taskId: String,
        usage: com.xiaomanjun.sleepdownschedule.core.ai.AiRequestUsage
    ) = machine.updateUsage(taskId, usage)

    internal fun updateWaitPhase(
        taskId: String,
        phase: AiImportWaitPhase,
        nowNanos: Long = System.nanoTime()
    ) = machine.updateWaitPhase(taskId, phase, nowNanos)

    fun update(progress: AiEduImportProgress?) = machine.update(progress)

    /** A new attempt only inherits stages when its caller explicitly names their previous task. */
    fun beginTask(
        progress: AiEduImportProgress,
        baseDraft: ImportDraft? = null,
        preserveCheckpointsFromTaskId: String? = null
    ) = machine.beginTask(progress, baseDraft, preserveCheckpointsFromTaskId)

    internal fun beginConfirmation(
        progress: AiEduImportProgress,
        onConfirm: (() -> Unit)? = null,
        onSecondaryConfirm: (() -> Unit)? = null,
        onScreenMode: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null,
    ) = machine.beginConfirmation(progress, onConfirm, onSecondaryConfirm, onScreenMode, onCancel)

    internal fun confirmWithPrompt(expectedTaskId: String, prompt: String): Boolean =
        machine.confirmWithPrompt(expectedTaskId, prompt)

    internal fun applyRecall(expectedTaskId: String, recalled: AiEduImportProgress): Boolean =
        machine.applyRecall(expectedTaskId, recalled)

    internal fun pauseTask(
        taskId: String,
        summary: String = "已停止当前解析。补充要求后可继续，已选材料会保留。",
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? = machine.pauseTask(taskId, summary, onPaused)

    internal fun requestClarification(
        taskId: String,
        questions: List<String>,
        summary: String,
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? = machine.requestClarification(taskId, questions, summary, onPaused)

    internal fun failTask(
        taskId: String,
        step: String,
        message: String,
        reasoningOutput: String = "",
        aiOutput: String = "",
        onPaused: () -> Unit = {}
    ): AiEduImportProgress? = machine.failTask(taskId, step, message, reasoningOutput, aiOutput, onPaused)

    internal fun completeTask(
        taskId: String,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = machine.completeTask(taskId, transform)

    internal fun failCompletedHistorySave(
        completed: AiEduImportProgress,
        message: String,
        onLockedAction: () -> Unit
    ): Boolean = machine.failCompletedHistorySave(completed, message, onLockedAction)

    /** Closing a turn and accepting the last message must be mutually exclusive. */
    internal fun acceptActiveInput(taskId: String, submit: () -> Boolean): Boolean =
        machine.acceptActiveInput(taskId, submit)

    fun publishCheckpoint(
        taskId: String,
        draft: ImportDraft,
        label: String = "已校验结果",
        kind: AiImportCheckpointKind = AiImportCheckpointKind.AI
    ): Result<AiImportCheckpoint> = machine.publishCheckpoint(taskId, draft, label, kind)

    /** Atomically gate small task-owned side effects against a replacement attempt. */
    internal fun withCurrentTask(taskId: String, action: () -> Unit): Boolean =
        machine.withCurrentTask(taskId, action)

    internal fun reportHistoryFailure(progress: AiEduImportProgress) =
        machine.reportHistoryFailure(progress)

    /** A recall keeps the task ID but advances its generation. A late turn cannot reopen it. */
    internal fun withCompletedTurn(completed: AiEduImportProgress, action: () -> Unit): Boolean =
        machine.withCompletedTurn(completed, action)

    /** User history actions branch explicitly without changing a currently running workspace. */
    internal fun forkHistoryCheckpointProgress(progress: AiEduImportProgress): AiEduImportProgress =
        machine.forkHistoryCheckpointProgress(progress)

    fun selectCheckpoint(taskId: String, checkpointId: String): Result<ImportDraft> =
        machine.selectCheckpoint(taskId, checkpointId)

    fun editCheckpointJson(taskId: String, checkpointId: String, json: String): Result<AiImportCheckpoint> =
        machine.editCheckpointJson(taskId, checkpointId, json)

    fun setActions(
        onConfirm: (() -> Unit)? = null,
        onSecondaryConfirm: (() -> Unit)? = null,
        onScreenMode: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ) = machine.setActions(onConfirm, onSecondaryConfirm, onScreenMode, onCancel)

    /** Publish a task update and its validated preview together, rejecting stopped/stale attempts. */
    internal fun updateActiveTask(
        taskId: String,
        preview: ImportDraft? = null,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = machine.updateActiveTask(taskId, preview, transform)

    fun clearActions() = machine.clearActions()

    fun confirm() = machine.confirm()

    fun secondaryConfirm() = machine.secondaryConfirm()

    fun useScreenMode() = machine.useScreenMode()

    fun cancel() = machine.cancel()

    fun selectHistoryDraft(draft: ImportDraft) = machine.selectHistoryDraft(draft)

    fun consumeHistoryDraft() = machine.consumeHistoryDraft()

    fun setPreviewDraft(draft: ImportDraft?) = machine.setPreviewDraft(draft)

    internal fun requestFinalImport(
        draft: ImportDraft,
        createNewSchedule: Boolean,
        expectedScheduleId: Int,
        liveTaskId: String? = null
    ) = machine.requestFinalImport(draft, createNewSchedule, expectedScheduleId, liveTaskId)

    internal fun claimFinalImportRequest(request: AiEduFinalImportRequest): Boolean =
        machine.claimFinalImportRequest(request)
}

internal data class AiImportLiveReasoning(val taskId: String = "", val text: String = "",
    val nativeReasoning: Boolean = false, val courses: List<CourseEntity> = emptyList(),
    val activity: AiImportActivity? = null, val activityAtNanos: Long = System.nanoTime(),
    val waitPhase: AiImportWaitPhase = AiImportWaitPhase.LOCAL_OPERATION,
    val startedAtNanos: Long = System.nanoTime(),
    val usage: com.xiaomanjun.sleepdownschedule.core.ai.AiUsageTotals = com.xiaomanjun.sleepdownschedule.core.ai.AiUsageTotals())

internal data class AiEduFinalImportRequest(
    val draft: ImportDraft,
    val createNewSchedule: Boolean,
    val expectedScheduleId: Int,
    val verifiedScript: EduVerifiedScript?
)
