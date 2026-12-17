package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.os.PowerManager
import com.xiaomanjun.sleepdownschedule.AiImportForegroundService
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private typealias RestartableAiImportRequest = suspend (
    AiImportInteraction, (AiImportHttpPhase) -> Unit, (String) -> Unit
) -> Result<AiScheduleImportResult>

/** Owns the single active AI import after the user has confirmed sending its input. */
object AiImportTaskManager {
    const val EXTRA_TASK_ID = "ai_import_task_id"

    private val runs = AiImportRuns()
    private val slotLock = Any()
    private data class RestartableImport(
        val taskId: String, val config: ScheduleConfigEntity, val settings: AiImportSettings,
        val interaction: AiImportInteraction, val request: RestartableAiImportRequest? = null,
        val acceptsFiles: Boolean = false,
        val resumeRevision: ((Context, AiEduImportProgress, String) -> String)? = null,
        val quotaActionId: String = taskId,
        val lineageId: String = taskId
    )
    private var activeSlot: RestartableImport? = null
    private var initialSlot: RestartableImport? = null
    private var restartableImport: RestartableImport?
        get() = synchronized(slotLock) { activeSlot }
        set(value) = synchronized(slotLock) { activeSlot = value }
    private var lastInitialImport: RestartableImport?
        get() = synchronized(slotLock) { initialSlot }
        set(value) = synchronized(slotLock) { initialSlot = value }

    private fun releaseSlotIfMatching(taskId: String) {
        synchronized(slotLock) {
            if (activeSlot?.taskId == taskId) {
                activeSlot = null
            }
        }
    }
    private val emptyInputs = kotlinx.coroutines.flow.MutableStateFlow<List<AgentMailbox.Input<AgentTaskInput>>>(emptyList())
    internal fun observeInputs(taskId: String) = runs.mailbox(taskId)?.inputs ?: emptyInputs
    internal fun submitInput(taskId: String, input: AgentTaskInput,
                             mode: AgentMailbox.Mode): Boolean {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return false
        if (input.text.isBlank() || input.text.length > 6_000) return false
        return AiEduImportProgressSession.acceptActiveInput(taskId) {
            task.interaction.mailbox.trySubmit(input, mode) != null
        }
    }
    internal fun replaceInput(taskId: String, id: String, input: AgentTaskInput): Boolean {
        val inbox = runs.mailbox(taskId) ?: return false
        if (input.files.isEmpty()) return inbox.replace(id, input)
        if (inbox.paused) {
            val progress = AiEduImportProgressSession.progress.value
            if (!canSupplementFiles(taskId) || progress?.taskId != taskId || !progress.finished ||
                progress.selectedCheckpointId != null) return false
            return inbox.replace(id, input, AgentMailbox.Mode.STEER)
        }
        return submitSupplementalFiles(taskId, input, replaceId = id)
    }
    internal fun removeInput(taskId: String, id: String) { runs.mailbox(taskId)?.remove(id) }
    internal fun steerInput(taskId: String, id: String) = runs.mailbox(taskId)?.steer(id) == true
    internal fun canSupplementFiles(taskId: String): Boolean =
        restartableImport?.let { it.taskId == taskId && it.acceptsFiles } == true

    internal fun submitSupplementalFiles(taskId: String, input: AgentTaskInput, replaceId: String? = null): Boolean {
        val task = restartableImport?.takeIf { it.taskId == taskId && it.acceptsFiles } ?: return false
        return AiEduImportProgressSession.acceptActiveInput(taskId) { task.interaction.submitFiles(input, replaceId) }
    }

    fun canInterrupt(taskId: String): Boolean = restartableImport?.taskId == taskId

    internal fun canRestartInitial(taskId: String, lineageId: String = ""): Boolean {
        val retained = lastInitialImport ?: return false
        if (retained.request == null) return false
        return retained.taskId == taskId ||
            (lineageId.isNotBlank() && retained.lineageId == lineageId)
    }

    private fun cancelForRecall(context: Context, taskId: String) {
        val task = restartableImport?.takeIf { it.taskId == taskId }
        task?.interaction?.markCancelled()
        runs.cancel(taskId)
        runs.mailbox(taskId)?.pause()
        if (task != null) {
            (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
                task.interaction.disconnect()
            }
        }
        AiImportForegroundService.finishRouting(context.applicationContext, taskId)
    }

    internal fun recallToTurn(
        context: Context,
        current: AiEduImportProgress,
        targetTurnIndex: Int,
        config: ScheduleConfigEntity,
        historicalEntryId: String? = null
    ): AiImportRecallResult? {
        val live = AiEduImportProgressSession.progress.value
        val ownsLiveTask = live?.taskId == current.taskId
        if (historicalEntryId == null && !ownsLiveTask) return null
        val allowInitial = current.awaitingConfirmation ||
            canRestartInitial(current.taskId, current.checkpointLineageId)
        val result = rollbackAiImportToTurn(
            current = current,
            targetTurnIndex = targetTurnIndex,
            config = config,
            allowRestartInitial = allowInitial
        ) ?: return null
        val appContext = context.applicationContext
        if (ownsLiveTask && (!current.finished || restartableImport?.taskId == current.taskId)) {
            cancelForRecall(context, current.taskId)
        }
        if (ownsLiveTask && targetTurnIndex == 0 && !current.awaitingConfirmation) {
            synchronized(slotLock) {
                initialSlot?.let { retained ->
                    activeSlot = retained.copy(
                        taskId = result.progress.taskId,
                        lineageId = result.progress.checkpointLineageId.ifBlank { retained.lineageId }
                    )
                }
            }
        } else if (ownsLiveTask) {
            releaseSlotIfMatching(current.taskId)
        }
        if (historicalEntryId == null) {
            AiEduImportProgressSession.applyRecall(current.taskId, result.progress)
        }
        val restored = result.restoredDraft
        if (restored != null) {
            (appContext as? ApplicationScopeOwner)?.applicationScope?.launch(Dispatchers.IO) {
                if (historicalEntryId != null) {
                    AiImportHistoryStore.update(appContext, historicalEntryId, restored, result.progress)
                } else {
                    AiImportHistoryStore.updateMatching(appContext, restored, restored, result.progress)
                }
            }
        }
        return result
    }

    internal fun restartInitialImport(
        context: Context,
        progress: AiEduImportProgress,
        prompt: String
    ): String? {
        if (!canRestartInitial(progress.taskId, progress.checkpointLineageId)) return null
        val retained = lastInitialImport ?: return null
        val request = retained.request ?: return null
        val settings = AiImportSettingsStore.loadForRuntime(context) ?: AiImportSettingsStore.load(context)
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) return null
        return startTask(
            context = context,
            initialProgress = progress.copy(
                userPrompt = trimmed,
                requestInstructions = trimmed,
                conversationTurns = emptyList(),
                checkpoints = emptyList(),
                selectedCheckpointId = null,
                awaitingConfirmation = false,
                awaitingUserInput = false,
                clarificationQuestions = emptyList(),
                finished = false,
                error = null
            ),
            scheduleConfig = retained.config,
            settings = settings,
            acceptsFiles = retained.acceptsFiles,
            quotaActionId = retained.quotaActionId,
            request = request
        )
    }

    fun pauseImport(context: Context, taskId: String): Boolean {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return false
        val current = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId }
            ?: return false
        if (!current.phase.active) return current.phase == AiImportPhase.WAITING_FOR_INPUT
        val paused = AiEduImportProgressSession.pauseTask(taskId) {
            task.interaction.mailbox.pause()
        } ?: return false
        task.interaction.markCancelled()
        runs.cancel(taskId)
        val app = context.applicationContext
        val scope = (app as ApplicationScopeOwner).applicationScope
        scope.launch(Dispatchers.IO) {
            task.interaction.disconnect()
        }
        if (paused.selectedCheckpointId != null) scope.launch(Dispatchers.IO) {
            saveInterruptedImport(app, paused)
        }
        AiImportForegroundService.finishRouting(context, taskId)
        return true
    }

    private fun cancelPreviousAttempt(context: Context) {
        val previous = restartableImport
        previous?.interaction?.markCancelled()
        runs.clear()
        restartableImport = null
        if (previous != null) {
            (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
                previous.interaction.disconnect()
            }
        }
    }

    /** A text candidate becomes the prompt itself. Files must still reach the material reader. */
    internal fun continueQueuedInput(context: Context, taskId: String, id: String): String? {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return null
        val current = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId && it.finished }
            ?: return null
        val inbox = runs.mailbox(taskId)?.takeIf { it.paused && it === task.interaction.mailbox } ?: return null
        val input = inbox.inputs.value.firstOrNull { it.id == id }?.value ?: return null
        if (input.files.isNotEmpty()) {
            if (!task.acceptsFiles || current.selectedImportDraft() != null || !inbox.steer(id)) return null
        } else {
            // Remove before handing the inbox to the new task. The old ID no longer owns it afterwards.
            inbox.remove(id)
        }
        return continueImport(context, taskId, input.text.ifBlank { "核对补充的材料" })
    }

    fun continueImport(context: Context, taskId: String, instruction: String, files: List<AiImportFile> = emptyList()): String? {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return null
        var current = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId }
            ?: return null
        if (instruction.isBlank()) return null
        if (files.isNotEmpty() && (!task.acceptsFiles || !current.finished || current.selectedImportDraft() != null)) return null
        if (!current.finished) {
            if (!pauseImport(context, taskId)) return null
            current = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId } ?: return null
        }
        val prompt = buildString {
            appendLine(current.requestInstructions.ifBlank { current.userPrompt }.takeLast(15_000))
            if (current.clarificationQuestions.isNotEmpty()) {
                appendLine("待确认：${current.clarificationQuestions.joinToString("；")}")
            }
            append("用户补充：${instruction.trim()}")
        }
        // Once a validated artifact exists, continue from the user's current selection/manual
        // edit through Agent tools. Available source images accompany the selected draft for reference.
        current.selectedImportDraft()?.let { selected ->
            return startRevision(context, selected, instruction.trim(), current, task.settings, null)
        }
        task.resumeRevision?.let { return it(context, current, instruction.trim()) }
        if (files.isNotEmpty() && task.interaction.mailbox.trySubmit(
                AgentTaskInput(instruction.trim(), files = files),
                AgentMailbox.Mode.STEER
            ) == null) return null
        return startTask(context, current.copy(userPrompt = instruction.trim(), requestInstructions = prompt,
            conversationTurns = archiveImportTurn(current)), task.config, task.settings,
            preserveCheckpointsFromTaskId = taskId, acceptsFiles = task.acceptsFiles,
            quotaActionId = task.quotaActionId, request = task.request ?: return null)
    }

    /** Classification uses the existing transport/service, but never enters course JSON repair. */
    internal fun startEduRouting(
        context: Context,
        fingerprint: AiEduFingerprint,
        settings: AiImportSettings,
        initialProgress: AiEduImportProgress
    ): String {
        val appContext = context.applicationContext
        lastInitialImport = null
        cancelPreviousAttempt(appContext)
        val taskId = UUID.randomUUID().toString()
        AiEduImportProgressSession.beginTask(
            initialProgress.copy(
                taskId = taskId,
                awaitingConfirmation = false,
                finished = false,
                error = null,
                liveSummary = "正在判断可用的通用教务工具。"
            )
        )
        enqueue(appContext, taskId) {
            try {
                val decision = requestAiEduRouting(fingerprint, settings) { phase ->
                    if (phase == AiImportHttpPhase.BODY_WRITE_END) {
                        update(taskId) { it.copy(requestSent = true) }
                    }
                }
                AiEduImportProgressSession.completeTask(taskId) {
                    it.copy(
                        aiOutput = decision,
                        liveSummary = "教务识别完成，正在准备导入方式。"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Route failure can always return to the local text preview; do not retry or
                // attach a server response that might echo page data to the routing history.
                AiEduImportProgressSession.completeTask(taskId) {
                    it.copy(
                        aiOutput = "",
                        liveSummary = "教务识别未完成，可继续使用页面文本解析。"
                    )
                }
            } finally {
                AiImportForegroundService.finishRouting(appContext, taskId)
            }
        }
        AiImportForegroundService.start(appContext, taskId, "正在识别教务系统")
        return taskId
    }

    private fun activeQuotaActionId(interaction: AiImportInteraction): String? =
        restartableImport?.takeIf { it.interaction === interaction }?.quotaActionId

    fun startFileImport(
        context: Context,
        file: AiImportFile,
        settings: AiImportSettings,
        scheduleConfig: ScheduleConfigEntity,
        initialProgress: AiEduImportProgress
    ): String {
        val appContext = context.applicationContext
        return startTask(appContext, initialProgress, scheduleConfig, settings) { interaction, onHttpPhase, onReasoningUpdate ->
            AiScheduleImportService(appContext, interaction).parseScheduleFile(
                file = file,
                settings = settings,
                onHttpPhase = onHttpPhase,
                onReasoningUpdate = onReasoningUpdate,
                quotaActionId = activeQuotaActionId(interaction)
            )
        }
    }

    internal fun startFilesImport(
        context: Context, files: List<AiImportFile>, settings: AiImportSettings,
        scheduleConfig: ScheduleConfigEntity, initialProgress: AiEduImportProgress
    ): String {
        val appContext = context.applicationContext
        return startTask(appContext, initialProgress, scheduleConfig, settings) { interaction, phase, reasoning ->
            AiScheduleImportService(appContext, interaction).parseScheduleFiles(
                files = files,
                settings = settings,
                onHttpPhase = phase,
                onReasoningUpdate = reasoning,
                quotaActionId = activeQuotaActionId(interaction)
            )
        }
    }

    fun startTextImport(
        context: Context,
        text: String,
        sourceName: String,
        settings: AiImportSettings,
        scheduleConfig: ScheduleConfigEntity,
        initialProgress: AiEduImportProgress
    ): String {
        val appContext = context.applicationContext
        return startTask(appContext, initialProgress, scheduleConfig, settings) { interaction, onHttpPhase, onReasoningUpdate ->
            AiScheduleImportService(appContext, interaction).parseScheduleText(
                text = text,
                sourceName = sourceName,
                settings = settings,
                onHttpPhase = onHttpPhase,
                onReasoningUpdate = onReasoningUpdate,
                quotaActionId = activeQuotaActionId(interaction)
            )
        }
    }

    internal fun startCapturedPageImport(
        context: Context,
        text: String,
        screenshots: List<RenderedPageImage>,
        sourceName: String,
        warnings: List<String>,
        settings: AiImportSettings,
        scheduleConfig: ScheduleConfigEntity,
        initialProgress: AiEduImportProgress,
        readCurrentPage: (() -> String)? = null,
        eduWorkspace: AiEduWorkspace? = null
    ): String {
        val appContext = context.applicationContext
        val taskId = startTask(
            appContext,
            initialProgress,
            scheduleConfig,
            settings,
            acceptsFiles = eduWorkspace != null,
            alreadyConsumedQuota = { eduWorkspace?.hasConsumedQuota == true }
        ) { interaction, onHttpPhase, onReasoningUpdate ->
            interaction.checkActive()
            val bound = checkNotNull(restartableImport?.takeIf { it.interaction === interaction }) { "教务任务已切换" }
            eduWorkspace?.bindTask(bound.taskId)
            AiScheduleImportService(appContext, interaction).parseScheduleCapturedPage(
                text = text,
                screenshots = screenshots,
                sourceName = sourceName,
                warnings = warnings,
                settings = settings,
                onHttpPhase = onHttpPhase,
                onReasoningUpdate = onReasoningUpdate,
                readCurrentPage = readCurrentPage,
                eduWorkspace = eduWorkspace,
                quotaActionId = bound.quotaActionId
            )
        }
        eduWorkspace?.bindTask(taskId)
        return taskId
    }

    fun startRevision(
        context: Context,
        baseDraft: ImportDraft,
        instruction: String,
        baseProgress: AiEduImportProgress,
        settings: AiImportSettings,
        historicalEntryId: String?,
        quotaActionId: String? = null
    ): String {
        val inheritedInbox = runs.mailbox(baseProgress.taskId)
        val appContext = context.applicationContext
        cancelPreviousAttempt(appContext)
        val taskId = UUID.randomUUID().toString()
        val effectiveQuotaActionId = quotaActionId ?: taskId
        val interaction = AiImportInteraction(instruction)
        if (inheritedInbox != null) interaction.mailbox = inheritedInbox
        interaction.mailbox.resume()
        restartableImport = RestartableImport(taskId, baseDraft.config, settings, interaction,
            resumeRevision = { nextContext, progress, prompt ->
                startRevision(nextContext, baseDraft, prompt, progress, settings, historicalEntryId, effectiveQuotaActionId)
            },
            quotaActionId = effectiveQuotaActionId)
        AiEduImportProgressSession.beginTask(
            baseProgress.copy(
                taskId = taskId,
                steps = baseProgress.steps + "正在整理输入",
                userPrompt = instruction,
                conversationTurns = archiveImportTurn(baseProgress, baseDraft),
                awaitingUserInput = false,
                clarificationQuestions = emptyList(),
                liveSummary = "正在整理修改要求、现有课程和原始材料。",
                requestSent = false,
                reasoningOutput = "",
                aiOutput = "",
                assistantMessage = "",
                activityReports = emptyList(),
                finished = false,
                error = null
            ),
            baseDraft = baseDraft,
            preserveCheckpointsFromTaskId = baseProgress.taskId
        )
        enqueueImport(appContext, taskId, interaction, settings, "AI 修改任务未完成") {
            runRevision(baseDraft, instruction, baseProgress, historicalEntryId, effectiveQuotaActionId)
        }
        AiImportForegroundService.start(appContext, taskId, "正在整理输入")
        return taskId
    }

    private fun startTask(
        context: Context,
        initialProgress: AiEduImportProgress,
        scheduleConfig: ScheduleConfigEntity,
        settings: AiImportSettings,
        preserveCheckpointsFromTaskId: String? = null,
        acceptsFiles: Boolean = false,
        quotaActionId: String? = null,
        alreadyConsumedQuota: () -> Boolean = { false },
        request: RestartableAiImportRequest
    ): String {
        val inheritedInbox = preserveCheckpointsFromTaskId?.let(runs::mailbox)
        val inheritedFiles = restartableImport?.takeIf { it.taskId == preserveCheckpointsFromTaskId }
            ?.interaction?.supplementalFiles.orEmpty()
        val appContext = context.applicationContext
        cancelPreviousAttempt(appContext)
        val taskId = UUID.randomUUID().toString()
        val effectiveQuotaActionId = quotaActionId ?: taskId
        val interaction = AiImportInteraction(initialProgress.requestInstructions.ifBlank { initialProgress.userPrompt })
        interaction.supplementalFiles = inheritedFiles
        if (inheritedInbox != null) interaction.mailbox = inheritedInbox
        interaction.mailbox.resume()
        restartableImport = RestartableImport(
            taskId = taskId,
            config = scheduleConfig,
            settings = settings,
            interaction = interaction,
            request = request,
            acceptsFiles = acceptsFiles,
            quotaActionId = effectiveQuotaActionId,
            lineageId = initialProgress.checkpointLineageId.ifBlank { preserveCheckpointsFromTaskId ?: taskId }
        )
        if (preserveCheckpointsFromTaskId == null) {
            lastInitialImport = restartableImport
        }
        AiEduImportProgressSession.beginTask(
            initialProgress.copy(
                taskId = taskId,
                awaitingConfirmation = false,
                awaitingUserInput = false,
                clarificationQuestions = emptyList(),
                confirmActionLabel = "",
                secondaryConfirmActionLabel = "",
                screenModeActionLabel = "",
                cancelActionLabel = "",
                requestSent = false,
                reasoningOutput = "",
                aiOutput = "",
                assistantMessage = "",
                activityReports = emptyList(),
                finished = false,
                error = null
            ),
            preserveCheckpointsFromTaskId = preserveCheckpointsFromTaskId
        )
        enqueueImport(appContext, taskId, interaction, settings, "AI 导入任务未完成") {
            runTask(scheduleConfig, effectiveQuotaActionId, alreadyConsumedQuota) { phase, reasoning ->
                request(interaction, phase, reasoning)
            }
        }
        AiImportForegroundService.start(appContext, taskId, "正在整理输入")
        return taskId
    }

    // The process scope owns the workflow. The service may be recreated during an import.
    internal fun launchPending(context: Context, taskId: String): Job? {
        val scope = (context.applicationContext as ApplicationScopeOwner).applicationScope
        return runs.launchPending(taskId, scope)
    }

    private fun enqueueImport(
        context: Context,
        taskId: String,
        interaction: AiImportInteraction,
        settings: AiImportSettings,
        failureStep: String,
        execute: suspend AiImportWorkflow.() -> Unit
    ) {
        val workflow = AiImportWorkflow(context, taskId, interaction, settings) {
            releaseSlotIfMatching(taskId)
        }
        enqueue(context, taskId, interaction.mailbox) {
            try {
                workflow.execute()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                workflow.finishFailure(error, failureStep)
            }
        }
    }

    private fun enqueue(
        context: Context,
        taskId: String,
        mailbox: AgentMailbox<AgentTaskInput>? = null,
        task: suspend () -> Unit
    ) {
        runs.prepare(taskId, mailbox) {
            val wakeLock = acquireWakeLock(context)
            try {
                task()
            } finally {
                wakeLock?.takeIf { it.isHeld }?.release()
            }
        }
    }

    private fun acquireWakeLock(context: Context): PowerManager.WakeLock? =
        context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepDown:ai_import")
            ?.apply { acquire(AI_IMPORT_WAKE_LOCK_TIMEOUT_MILLIS) }

    private fun update(
        taskId: String,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = AiEduImportProgressSession.updateActiveTask(taskId, transform = transform)

    private const val AI_IMPORT_WAKE_LOCK_TIMEOUT_MILLIS = 30L * 60L * 1_000L
}
