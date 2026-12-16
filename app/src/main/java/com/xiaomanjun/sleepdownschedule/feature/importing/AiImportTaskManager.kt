package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.AiImportForegroundService
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource

import android.content.Context
import android.os.PowerManager
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaGate
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.ManagedAiRemoteConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivity
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportClarificationRequired
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportWaitPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.aiRawResponseBody
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.appendAiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.extractAiReasoningForDisplay
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.sanitizeAiOutputForDisplay

private typealias RestartableAiImportRequest = suspend (
    AiImportInteraction, (AiImportHttpPhase) -> Unit, (String) -> Unit
) -> Result<AiScheduleImportResult>

/** Owns the single active AI import after the user has confirmed sending its input. */
object AiImportTaskManager {
    const val EXTRA_TASK_ID = "ai_import_task_id"

    private val pendingTasks = ConcurrentHashMap<String, suspend () -> Unit>()
    private data class RestartableImport(
        val taskId: String, val config: ScheduleConfigEntity, val settings: AiImportSettings,
        val interaction: AiImportInteraction, val request: RestartableAiImportRequest? = null,
        val acceptsFiles: Boolean = false,
        val resumeRevision: ((Context, AiEduImportProgress, String) -> String)? = null,
        val quotaActionId: String = taskId,
        val lineageId: String = taskId
    )
    @Volatile private var restartableImport: RestartableImport? = null
    @Volatile private var lastInitialImport: RestartableImport? = null
    private val inboxes = ConcurrentHashMap<String, com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox<com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput>>()
    private val emptyInputs = kotlinx.coroutines.flow.MutableStateFlow<List<com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Input<com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput>>>(emptyList())
    internal fun observeInputs(taskId: String) = inboxes[taskId]?.inputs ?: emptyInputs
    internal fun submitInput(taskId: String, input: com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput,
                             mode: com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Mode): Boolean {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return false
        if (AiEduImportProgressSession.progress.value?.let { it.taskId == taskId && !it.finished } != true) return false
        if (input.text.isBlank() || input.text.length > 6_000) return false
        return task.interaction.mailbox.trySubmit(input, mode) != null
    }
    internal fun replaceInput(taskId: String, id: String, input: com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput) = inboxes[taskId]?.replace(id, input) == true
    internal fun removeInput(taskId: String, id: String) { inboxes[taskId]?.remove(id) }
    internal fun steerInput(taskId: String, id: String) = inboxes[taskId]?.steer(id) == true
    internal fun canSupplementFiles(taskId: String): Boolean =
        restartableImport?.let { it.taskId == taskId && it.acceptsFiles } == true

    internal fun submitSupplementalFiles(taskId: String, input: com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput): Boolean {
        val task = restartableImport?.takeIf { it.taskId == taskId && it.acceptsFiles } ?: return false
        if (AiEduImportProgressSession.progress.value?.let { it.taskId == taskId && !it.finished } != true) return false
        return task.interaction.submitFiles(input)
    }

    fun canInterrupt(taskId: String): Boolean = restartableImport?.taskId == taskId

    internal fun canRestartInitial(taskId: String, lineageId: String = ""): Boolean {
        val retained = lastInitialImport ?: return false
        if (retained.request == null) return false
        return retained.taskId == taskId ||
            (lineageId.isNotBlank() && retained.lineageId == lineageId)
    }

    internal fun cancelForRecall(context: Context, taskId: String) {
        val task = restartableImport?.takeIf { it.taskId == taskId }
        task?.interaction?.mailbox?.pause()
        task?.interaction?.markCancelled()
        pendingTasks.remove(taskId)
        inboxes[taskId]?.pause()
        activeJob?.cancel()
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
        if (!current.finished || restartableImport?.taskId == current.taskId) {
            cancelForRecall(context, current.taskId)
        }
        val allowInitial = current.awaitingConfirmation ||
            canRestartInitial(current.taskId, current.checkpointLineageId)
        val result = rollbackAiImportToTurn(
            current = current,
            targetTurnIndex = targetTurnIndex,
            config = config,
            allowRestartInitial = allowInitial
        ) ?: return null
        val appContext = context.applicationContext
        if (targetTurnIndex == 0 && !current.awaitingConfirmation) {
            lastInitialImport?.let { retained ->
                restartableImport = retained.copy(
                    taskId = result.progress.taskId,
                    lineageId = result.progress.checkpointLineageId.ifBlank { retained.lineageId }
                )
            }
        } else {
            restartableImport = null
        }
        if (historicalEntryId == null) {
            AiEduImportProgressSession.update(result.progress)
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
        val retained = lastInitialImport?.takeIf { it.request != null } ?: return null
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
        if (current.finished) return current.awaitingUserInput
        task.interaction.mailbox.pause()
        task.interaction.markCancelled()
        pendingTasks.remove(taskId)
        val paused = update(taskId) { it.copy(
            finished = true, awaitingUserInput = true, error = null,
            reasoningOutput = AiEduImportProgressSession.liveReasoning.value.text,
            liveSummary = "已停止当前解析。补充要求后可继续，已选材料会保留。"
        ) } ?: return false
        paused.selectedDraft()?.let { draft ->
            (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
                AiImportHistoryStore.updateMatching(context, draft, draft, paused)
            }
        }
        activeJob?.cancel()
        (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
            task.interaction.disconnect()
        }
        AiImportForegroundService.finishRouting(context, taskId)
        return true
    }

    private fun cancelPreviousAttempt(context: Context) {
        val previous = restartableImport
        previous?.interaction?.markCancelled()
        activeJob?.cancel()
        restartableImport = null
        if (previous != null) {
            (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
                previous.interaction.disconnect()
            }
        }
    }

    fun continueImport(context: Context, taskId: String, instruction: String, files: List<AiImportFile> = emptyList()): String? {
        val task = restartableImport?.takeIf { it.taskId == taskId } ?: return null
        var current = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId }
            ?: return null
        if (instruction.isBlank()) return null
        if (files.isNotEmpty() && (!task.acceptsFiles || !current.finished || current.selectedDraft() != null)) return null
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
        current.selectedDraft()?.let { selected ->
            return startRevision(context, selected, instruction.trim(), current, task.settings, null)
        }
        task.resumeRevision?.let { return it(context, current, instruction.trim()) }
        if (files.isNotEmpty() && task.interaction.mailbox.trySubmit(
                com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput(instruction.trim(), files = files),
                com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Mode.STEER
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
        AiEduImportProgressSession.clearActions()
        AiEduImportProgressSession.setPreviewDraft(null)
        AiEduImportProgressSession.update(initialProgress.copy(taskId = taskId,
            awaitingConfirmation = false, finished = false, error = null,
            liveSummary = "正在判断可用的通用教务工具。"))
        pendingTasks.clear()
        pendingTasks[taskId] = {
            try {
                val decision = requestAiEduRouting(fingerprint, settings) { phase ->
                    if (phase == AiImportHttpPhase.BODY_WRITE_END) {
                        update(taskId) { it.copy(requestSent = true) }
                    }
                }
                update(taskId) { it.copy(aiOutput = decision, finished = true,
                    liveSummary = "教务识别完成，正在准备导入方式。") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Route failure can always return to the local text preview; do not retry or
                // attach a server response that might echo page data to the routing history.
                update(taskId) { it.copy(finished = true, aiOutput = "",
                    liveSummary = "教务识别未完成，可继续使用页面文本解析。") }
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
        val inheritedInbox = inboxes[baseProgress.taskId]
        val appContext = context.applicationContext
        cancelPreviousAttempt(appContext)
        val taskId = UUID.randomUUID().toString()
        val effectiveQuotaActionId = quotaActionId ?: taskId
        val interaction = AiImportInteraction(instruction)
        if (inheritedInbox != null) interaction.mailbox = inheritedInbox
        interaction.mailbox.resume()
        inboxes[taskId] = interaction.mailbox
        interaction.onAcceptedInput = { input -> recordUserInput(taskId, input) }
        interaction.onTransportPhase = { phase -> recordTransportPhase(taskId, phase) }
        interaction.onStream = { native, output -> AiEduImportProgressSession.updateStream(taskId, native, output) }
        interaction.onActivity = { activity -> publishActivity(taskId, activity) }
        interaction.onExecutionStep = { step -> recordExecutionStep(taskId, step) }
        interaction.onProgressReport = { report -> recordProgressReport(taskId, report) }
        interaction.onUsage = { usage -> AiEduImportProgressSession.updateUsage(taskId, usage) }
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
        pendingTasks.clear()
        pendingTasks[taskId] = {
            try {
                runRevision(
                    context = appContext,
                    taskId = taskId,
                    baseDraft = baseDraft,
                    instruction = instruction,
                    baseProgress = baseProgress,
                    settings = settings,
                    historicalEntryId = historicalEntryId,
                    interaction = interaction,
                    quotaActionId = effectiveQuotaActionId
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                finishFailure(appContext, taskId, error, "AI 修改任务未完成")
            }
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
        val inheritedInbox = preserveCheckpointsFromTaskId?.let(inboxes::get)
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
        inboxes[taskId] = interaction.mailbox
        interaction.onAcceptedInput = { input -> recordUserInput(taskId, input) }
        interaction.onTransportPhase = { phase -> recordTransportPhase(taskId, phase) }
        interaction.onStream = { native, output -> AiEduImportProgressSession.updateStream(taskId, native, output) }
        interaction.onActivity = { activity -> publishActivity(taskId, activity) }
        interaction.onExecutionStep = { step -> recordExecutionStep(taskId, step) }
        interaction.onProgressReport = { report -> recordProgressReport(taskId, report) }
        interaction.onUsage = { usage -> AiEduImportProgressSession.updateUsage(taskId, usage) }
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
        pendingTasks.clear()
        pendingTasks[taskId] = {
            try {
                runTask(
                    context = appContext,
                    taskId = taskId,
                    scheduleConfig = scheduleConfig,
                    settings = settings,
                    interaction = interaction,
                    quotaActionId = effectiveQuotaActionId,
                    alreadyConsumedQuota = alreadyConsumedQuota
                ) { phase, reasoning ->
                    request(interaction, phase, reasoning)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                finishFailure(appContext, taskId, error, "AI 导入任务未完成")
            }
        }
        AiImportForegroundService.start(appContext, taskId, "正在整理输入")
        return taskId
    }

    @Volatile
    private var activeJob: Job? = null

    // The workflow runs on the process application scope, not on the foreground service:
    // OEM battery guards may stop the service at any moment while the app is backgrounded,
    // and the in-flight AI request must survive that instead of dying with the service scope.
    internal fun launchPending(context: Context, taskId: String): Job? {
        val task = pendingTasks.remove(taskId) ?: return null
        activeJob?.cancel()
        val appContext = context.applicationContext
        val scope = (appContext as ApplicationScopeOwner).applicationScope
        return scope.launch(Dispatchers.IO) {
            // Each attempt owns its lock; cancelling an old attempt cannot release the new one.
            val wakeLock = acquireWakeLock(appContext)
            try {
                task()
            } finally {
                wakeLock?.takeIf { it.isHeld }?.release()
            }
        }.also { activeJob = it }
    }

    private fun acquireWakeLock(context: Context): PowerManager.WakeLock? =
        context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepDown:ai_import")
            ?.apply { acquire(AI_IMPORT_WAKE_LOCK_TIMEOUT_MILLIS) }

    private suspend fun runTask(
        context: Context,
        taskId: String,
        scheduleConfig: ScheduleConfigEntity,
        settings: AiImportSettings,
        interaction: AiImportInteraction,
        quotaActionId: String,
        alreadyConsumedQuota: () -> Boolean,
        request: suspend ((AiImportHttpPhase) -> Unit, (String) -> Unit) -> Result<AiScheduleImportResult>
    ) = coroutineScope {
        appendMainStep(taskId, context, "正在整理输入", "正在整理课程材料，准备发送给 AI。")
        val onHttpPhase: (AiImportHttpPhase) -> Unit = { phase ->
            when (phase) {
                AiImportHttpPhase.BODY_WRITE_START ->
                    appendMainStep(taskId, context, "正在上传材料", "正在上传课表材料。")
                AiImportHttpPhase.BODY_WRITE_END ->
                    appendMainStep(taskId, context, "已发送给 AI", "材料已发送，正在等待模型响应。")
                AiImportHttpPhase.FIRST_EVENT,
                AiImportHttpPhase.BODY_READ_START -> {
                    appendMainStep(taskId, context, "AI 正在解析课程", "模型已响应，正在等待摘要和课程结果。")
                }
                else -> Unit
            }
        }
        val onReasoningUpdate = AiEduImportProgressSession.beginReasoning(taskId)
        val result = request(onHttpPhase, onReasoningUpdate)
        currentCoroutineContext().ensureActive()
        val aiResult = result.getOrElse { error ->
            if (error is AiImportClarificationRequired) {
                val waiting = update(taskId) { it.copy(
                    finished = true, awaitingUserInput = true, clarificationQuestions = error.questions,
                    reasoningOutput = AiEduImportProgressSession.liveReasoning.value.text,
                    liveSummary = "材料还有关键信息需要确认，请回答下面的问题后继续。", error = null
                ) }
                if (waiting != null) AiImportForegroundService.finishRouting(context, taskId)
                return@coroutineScope
            }
            finishFailure(context, taskId, error, "AI 请求失败")
            return@coroutineScope
        }
        update(taskId) {
            it.copy(
                reasoningOutput = aiResult.reasoningOutput,
                aiOutput = aiResult.rawOutput
            )
        }
        appendMainStep(taskId, context, "正在校验课程数据", "正在检查星期、节次、周次和重复课程。")
        val repaired = AiImportRepairManager.parseWithRepair(
            initialResult = aiResult,
            scheduleConfig = scheduleConfig,
            onRepairAttempt = { attempt, _ ->
                appendMainStep(
                    taskId,
                    context,
                    "正在修复课程数据（$attempt/${AiImportRepairManager.MaxRepairAttempts}）",
                    "AI 返回格式需要调整，正在自动修复，不会重新上传原始材料。"
                )
            },
            requestRepair = { output, failure, _ ->
                currentCoroutineContext().ensureActive()
                val repairSettings = aiResult.managedRouteId?.let { route ->
                    ManagedAiRemoteConfig
                        .managedFreeCandidates(context, settings.profile.reasoningEffort)
                        .firstOrNull { it.managedRouteId == route }
                } ?: settings.takeIf { aiResult.managedRouteId == null }
                if (repairSettings == null) {
                    Result.failure(IllegalStateException("原解析配置已失效，无法继续修复，请重新导入。"))
                } else {
                    AiScheduleImportService(context, interaction).repairScheduleJson(
                        output = output,
                        failure = failure,
                        settings = repairSettings,
                        onHttpPhase = { phase ->
                            if (phase == AiImportHttpPhase.BODY_WRITE_END) {
                                updateMicroStatus(taskId, "修复请求已发送，正在等待模型返回 JSON。")
                            }
                        },
                        onReasoningUpdate = AiEduImportProgressSession.beginReasoning(taskId)
                    ).onSuccess { repairResult ->
                        update(taskId) { progress ->
                            progress.copy(
                                reasoningOutput = repairResult.reasoningOutput.ifBlank { progress.reasoningOutput },
                                aiOutput = repairResult.rawOutput
                            )
                        }
                    }
                }
            }
        ).getOrElse { error ->
            finishFailure(context, taskId, error, "课程数据校验失败")
            return@coroutineScope
        }
        val parsed = repaired.draft
        currentCoroutineContext().ensureActive()
        if (!alreadyConsumedQuota()) {
            runCatching {
                FreeAiQuotaGate.consumeIfManagedFree(
                    context = context,
                    isManagedFree = AiProviderPresets.isManagedFreeId(settings.profile.id),
                    kind = FreeAiQuotaKind.IMPORT,
                    actionId = quotaActionId
                )
            }.onFailure { error ->
                if (error is CancellationException) throw error
                finishFailure(context, taskId, error, "每日免费 AI 额度校验失败")
                return@coroutineScope
            }
        }
        appendMainStep(taskId, context, "正在生成导入预览", "课程数据已通过校验，正在整理导入预览。")
        val preview = parsed.copy(source = ImportDraftSource.AI_EDU)
        AiEduImportProgressSession.publishCheckpoint(taskId, preview, "识别结果").getOrElse { error ->
            finishFailure(context, taskId, error, "无法保存导入阶段")
            return@coroutineScope
        }
        val completed = AiEduImportProgressSession.updateActiveTask(taskId, preview) {
            it.copy(
                steps = it.steps + "完成",
                liveSummary = "已整理出 ${preview.courses.size} 门课程，可以检查导入预览。",
                assistantMessage = aiResult.routeMessage,
                requestSent = true,
                finished = true,
                error = null
            )
        } ?: return@coroutineScope
        val selected = completed.selectedDraft() ?: return@coroutineScope
        AiImportHistoryStore.record(context, selected, completed)
        if (runQueued(context, taskId, selected, completed, settings, null, interaction)) return@coroutineScope
        if (restartableImport?.taskId == taskId) restartableImport = null
        AiEduImportProgressSession.withCurrentTask(taskId) {
            AiImportForegroundService.complete(context, taskId, selected.courses.size)
        }
    }

    private suspend fun runRevision(
        context: Context,
        taskId: String,
        baseDraft: ImportDraft,
        instruction: String,
        baseProgress: AiEduImportProgress,
        settings: AiImportSettings,
        historicalEntryId: String?,
        interaction: AiImportInteraction,
        quotaActionId: String = taskId
    ): Unit = coroutineScope {
        appendMainStep(taskId, context, "正在整理输入", "正在整理修改要求、现有课程和原始材料。")
        val onHttpPhase: (AiImportHttpPhase) -> Unit = { phase ->
            when (phase) {
                AiImportHttpPhase.BODY_WRITE_START ->
                    appendMainStep(taskId, context, "正在上传材料", "正在上传修改要求和课表材料。")
                AiImportHttpPhase.BODY_WRITE_END ->
                    appendMainStep(taskId, context, "已发送给 AI", "修改材料已发送，正在等待模型响应。")
                AiImportHttpPhase.FIRST_EVENT,
                AiImportHttpPhase.BODY_READ_START -> {
                    appendMainStep(taskId, context, "AI 正在解析课程", "模型已响应，正在等待课表修改结果。")
                }
                else -> Unit
            }
        }
        val result = AiScheduleImportService(context, interaction)
            .reviseSchedule(
                context.applicationContext as AiDraftReviser,
                baseDraft, instruction, baseProgress, settings, onHttpPhase,
                AiEduImportProgressSession.beginReasoning(taskId),
                onCheckpoint = { draft, label ->
                    interaction.checkActive()
                    AiEduImportProgressSession.publishCheckpoint(taskId, draft, label).getOrThrow()
                    val progress = AiEduImportProgressSession.progress.value?.takeIf { it.taskId == taskId }
                        ?: throw CancellationException("导入任务已切换")
                    val selected = progress.selectedDraft() ?: throw CancellationException("导入阶段已失效")
                    if (historicalEntryId != null) AiImportHistoryStore.update(context, historicalEntryId, selected, progress)
                    else AiImportHistoryStore.updateMatching(context, baseDraft, selected, progress)
                },
                quotaActionId = quotaActionId)
            .getOrElse { error ->
                finishFailure(context, taskId, error, "AI 修改请求失败")
                return@coroutineScope
            }
        currentCoroutineContext().ensureActive()
        update(taskId) {
            it.copy(reasoningOutput = result.reasoningOutput, aiOutput = result.rawOutput)
        }
        appendMainStep(taskId, context, "正在校验课程数据", "正在检查修改后的星期、节次和周次。")
        val revised = ScheduleImportParser.parseStoredDraft(
            result.output.ifBlank { result.rawOutput },
            baseDraft.config
        ).getOrElse { error ->
            finishFailure(context, taskId, error, "修改结果校验失败")
            return@coroutineScope
        }.copy(source = ImportDraftSource.AI_EDU)
        appendMainStep(taskId, context, "正在生成导入预览", "修改结果已通过校验，正在更新导入预览。")
        AiEduImportProgressSession.publishCheckpoint(taskId, revised, "完成结果").getOrElse { error ->
            finishFailure(context, taskId, error, "无法保存导入阶段")
            return@coroutineScope
        }
        val completed = AiEduImportProgressSession.updateActiveTask(taskId, revised) {
            it.copy(
                steps = it.steps + "完成",
                userPrompt = instruction,
                requestSent = true,
                reasoningOutput = result.reasoningOutput,
                aiOutput = result.rawOutput,
                assistantMessage = result.routeMessage,
                liveSummary = result.reasoningOutput.ifBlank {
                    "本轮已按你的要求更新课表，并通过本地校验。"
                },
                finished = true,
                error = null,
                conversationTurns = it.conversationTurns
            )
        } ?: return@coroutineScope
        val selected = completed.selectedDraft() ?: return@coroutineScope
        if (historicalEntryId != null) {
            AiImportHistoryStore.update(context, historicalEntryId, selected, completed)
        } else {
            AiImportHistoryStore.updateMatching(context, baseDraft, selected, completed)
        }
        if (runQueued(context, taskId, selected, completed, settings, historicalEntryId, interaction)) return@coroutineScope
        if (restartableImport?.taskId == taskId) restartableImport = null
        AiEduImportProgressSession.withCurrentTask(taskId) {
            AiImportForegroundService.complete(context, taskId, selected.courses.size)
        }
    }

    private fun appendMainStep(
        taskId: String,
        context: Context,
        step: String,
        summary: String
    ) {
        AiEduImportProgressSession.updateWaitPhase(taskId, AiImportWaitPhase.LOCAL_OPERATION)
        val updated = update(taskId) { progress ->
            progress.copy(
                steps = (if (step in progress.steps) progress.steps else progress.steps + step).takeLast(100),
                liveSummary = summary,
                activityReports = appendAiImportReport(progress.activityReports, AiImportReport(summary, AiImportReportKind.EXECUTION)),
                requestSent = progress.requestSent || step == "已发送给 AI" || step == "AI 正在解析课程"
            )
        }
        if (updated != null) AiEduImportProgressSession.withCurrentTask(taskId) {
            AiImportForegroundService.update(context, taskId, step)
        }
    }

    private fun updateMicroStatus(taskId: String, summary: String) {
        update(taskId) { progress -> progress.copy(liveSummary = summary) }
    }

    private fun publishActivity(taskId: String, activity: AiImportActivity) {
        AiEduImportProgressSession.updateActivity(taskId, activity)
    }

    private fun recordExecutionStep(taskId: String, step: String) {
        AiEduImportProgressSession.updateWaitPhase(taskId, AiImportWaitPhase.LOCAL_OPERATION)
        update(taskId) { progress -> progress.copy(
            steps = if (progress.steps.lastOrNull() == step) progress.steps else (progress.steps + step).takeLast(100),
            liveSummary = step,
            activityReports = appendAiImportReport(progress.activityReports, AiImportReport(step, AiImportReportKind.EXECUTION))
        ) }
    }

    private fun recordTransportPhase(taskId: String, phase: AiImportHttpPhase) {
        AiEduImportProgressSession.updateWaitPhase(taskId, when (phase) {
            AiImportHttpPhase.STREAM_END -> AiImportWaitPhase.LOCAL_OPERATION
            AiImportHttpPhase.FIRST_EVENT, AiImportHttpPhase.BODY_READ_START -> AiImportWaitPhase.MODEL_OUTPUT
            else -> AiImportWaitPhase.SERVICE_RESPONSE
        })
    }

    private fun recordProgressReport(taskId: String, report: String) {
        update(taskId) { progress -> progress.copy(activityReports = appendAiImportReport(
            progress.activityReports, AiImportReport(report, AiImportReportKind.MODEL))) }
    }

    private fun recordUserInput(taskId: String, input: com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput) {
        val message = if (input.files.isEmpty()) input.text
            else "${input.text}\n已补充附件：${input.files.joinToString("、") { it.displayName }}".trim()
        update(taskId) { progress -> progress.copy(
            requestInstructions = progress.requestInstructions.ifBlank { progress.userPrompt } + "\n用户补充：${input.text}",
            screenshotPreviews = progress.screenshotPreviews + input.allImages.mapIndexed { index, image -> RenderedPageImage(progress.screenshotPreviews.size + index, image.mimeType, image.base64) },
            activityReports = appendAiImportReport(progress.activityReports, AiImportReport(message, AiImportReportKind.USER))) }
    }

    private suspend fun runQueued(context: Context, taskId: String, draft: ImportDraft, completed: AiEduImportProgress,
                                  settings: AiImportSettings, historicalEntryId: String?, interaction: AiImportInteraction): Boolean {
        interaction.checkActive()
        if (AiEduImportProgressSession.progress.value?.taskId != taskId) return false
        val next = interaction.mailbox.nextQueued() ?: return false
        val updated = completed.copy(userPrompt = next.text, requestInstructions = next.text, finished = false,
            awaitingUserInput = false, clarificationQuestions = emptyList(), assistantMessage = "", aiOutput = "", reasoningOutput = "",
            activityReports = emptyList(), steps = emptyList(), error = null,
            screenshotPreviews = completed.screenshotPreviews + next.allImages.mapIndexed { index, image -> RenderedPageImage(completed.screenshotPreviews.size + index, image.mimeType, image.base64) },
            conversationTurns = archiveImportTurn(completed, draft))
        AiEduImportProgressSession.update(updated)
        runRevision(context, taskId, draft, next.text, completed.copy(screenshotPreviews = updated.screenshotPreviews), settings, historicalEntryId, interaction, quotaActionId = UUID.randomUUID().toString())
        return true
    }

    private fun finishFailure(
        context: Context,
        taskId: String,
        error: Throwable,
        step: String
    ) {
        inboxes[taskId]?.pause()
        if (error is AiImportClarificationRequired) {
            val waiting = update(taskId) { it.copy(
                finished = true, awaitingUserInput = true, clarificationQuestions = error.questions,
                reasoningOutput = AiEduImportProgressSession.liveReasoning.value.text,
                liveSummary = "请补充下面的信息后继续。", error = null
            ) }
            if (waiting != null) {
                waiting.selectedDraft()?.let { draft ->
                    AiImportHistoryStore.updateMatching(context, draft, draft, waiting)
                }
                AiImportForegroundService.finishRouting(context, taskId)
            }
            return
        }
        val rawBody = error.aiRawResponseBody().orEmpty()
        val updated = update(taskId) { progress ->
            progress.copy(
                steps = progress.steps + step,
                liveSummary = error.message ?: step,
                reasoningOutput = extractAiReasoningForDisplay(rawBody).ifBlank { progress.reasoningOutput },
                aiOutput = sanitizeAiOutputForDisplay(rawBody).ifBlank { progress.aiOutput },
                requestSent = progress.requestSent,
                error = error.message ?: step,
                finished = true
            )
        }
        if (updated != null) {
            updated.selectedDraft()?.let { draft ->
                AiImportHistoryStore.updateMatching(context, draft, draft, updated)
            }
            AiEduImportProgressSession.withCurrentTask(taskId) {
                AiImportForegroundService.fail(context, taskId, error.message ?: step)
            }
        }
    }

    private fun update(
        taskId: String,
        transform: (AiEduImportProgress) -> AiEduImportProgress
    ): AiEduImportProgress? = AiEduImportProgressSession.updateActiveTask(taskId, transform = transform)

    private fun AiEduImportProgress.selectedDraft(): ImportDraft? = checkpoints.firstOrNull {
        it.id == selectedCheckpointId && it.taskId == taskId
    }?.restore()?.getOrNull()

    private const val AI_IMPORT_WAKE_LOCK_TIMEOUT_MILLIS = 30L * 60L * 1_000L
}
