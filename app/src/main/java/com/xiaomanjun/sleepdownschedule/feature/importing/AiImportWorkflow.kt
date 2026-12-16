package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import com.xiaomanjun.sleepdownschedule.AiImportForegroundService
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaGate
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.ManagedAiRemoteConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportClarificationRequired
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.aiRawResponseBody
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.extractAiReasoningForDisplay
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.sanitizeAiOutputForDisplay
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One confirmed import, including bounded format repair and subsequent draft revisions. */
internal class AiImportWorkflow(
    private val context: Context,
    private val taskId: String,
    private val interaction: AiImportInteraction,
    private val settings: AiImportSettings,
    private val release: () -> Unit
) {
    private val reporter = AiImportProgressReporter(context, taskId, interaction)

    suspend fun runTask(
        scheduleConfig: ScheduleConfigEntity,
        quotaActionId: String,
        alreadyConsumedQuota: () -> Boolean,
        request: suspend ((AiImportHttpPhase) -> Unit, (String) -> Unit) -> Result<AiScheduleImportResult>
    ) {
        reporter.step("正在整理输入", "正在整理课程材料，准备发送给 AI。")
        val onHttpPhase = reporter.uploadProgress(
            "正在上传课表材料。", "材料已发送，正在等待模型响应。", "模型已响应，正在等待摘要和课程结果。"
        )
        val onReasoningUpdate = AiEduImportProgressSession.beginReasoning(taskId)
        val result = request(onHttpPhase, onReasoningUpdate)
        currentCoroutineContext().ensureActive()
        val aiResult = result.getOrElse { error ->
            finishFailure(error, "AI 请求失败", "材料还有关键信息需要确认，请回答下面的问题后继续。")
            return
        }
        reporter.update {
            it.copy(
                reasoningOutput = aiResult.reasoningOutput,
                aiOutput = aiResult.rawOutput
            )
        }
        reporter.step("正在校验课程数据", "正在检查星期、节次、周次和重复课程。")
        val repaired = AiImportRepairManager.parseWithRepair(
            initialResult = aiResult,
            scheduleConfig = scheduleConfig,
            onRepairAttempt = { attempt, _ ->
                reporter.step("正在修复课程数据（$attempt/${AiImportRepairManager.MaxRepairAttempts}）",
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
                                reporter.summary("修复请求已发送，正在等待模型返回 JSON。")
                            }
                        },
                        onReasoningUpdate = AiEduImportProgressSession.beginReasoning(taskId)
                    ).onSuccess { repairResult ->
                        reporter.update { progress ->
                            progress.copy(
                                reasoningOutput = repairResult.reasoningOutput.ifBlank { progress.reasoningOutput },
                                aiOutput = repairResult.rawOutput
                            )
                        }
                    }
                }
            }
        ).getOrElse { error ->
            finishFailure(error, "课程数据校验失败")
            return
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
                finishFailure(error, "每日免费 AI 额度校验失败")
                return
            }
        }
        reporter.step("正在生成导入预览", "课程数据已通过校验，正在整理导入预览。")
        val preview = parsed.copy(source = ImportDraftSource.AI_EDU)
        AiEduImportProgressSession.publishCheckpoint(taskId, preview, "识别结果").getOrElse { error ->
            finishFailure(error, "无法保存导入阶段")
            return
        }
        val completed = reporter.update {
            it.copy(
                steps = it.steps + "完成",
                liveSummary = "已整理出 ${preview.courses.size} 门课程，可以检查导入预览。",
                assistantMessage = aiResult.routeMessage,
                requestSent = true,
                finished = true,
                error = null
            )
        } ?: return
        val selected = completed.selectedImportDraft() ?: return
        if (!saveTurn(completed) { AiImportHistoryStore.record(context, selected, completed) }) return
        val next = nextTurn(selected, completed) ?: return
        reviseUntilIdle(next, historicalEntryId = null)
    }

    private data class Revision(
        val draft: ImportDraft,
        val instruction: String,
        val progress: AiEduImportProgress,
        val quotaActionId: String
    )

    suspend fun runRevision(
        baseDraft: ImportDraft,
        instruction: String,
        baseProgress: AiEduImportProgress,
        historicalEntryId: String?,
        quotaActionId: String
    ) {
        reviseUntilIdle(Revision(baseDraft, instruction, baseProgress, quotaActionId), historicalEntryId)
    }

    private suspend fun reviseUntilIdle(initial: Revision, historicalEntryId: String?) {
        var turn = initial
        while (true) {
            currentCoroutineContext().ensureActive()
            interaction.checkActive()
            turn = reviseOnce(turn, historicalEntryId) ?: return
        }
    }

    private suspend fun reviseOnce(turn: Revision, historicalEntryId: String?): Revision? {
        val (baseDraft, instruction, baseProgress, quotaActionId) = turn
        reporter.step("正在整理输入", "正在整理修改要求、现有课程和原始材料。")
        val onHttpPhase = reporter.uploadProgress(
            "正在上传修改要求和课表材料。", "修改材料已发送，正在等待模型响应。", "模型已响应，正在等待课表修改结果。"
        )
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
                    val selected = progress.selectedImportDraft() ?: throw CancellationException("导入阶段已失效")
                    saveRevision(historicalEntryId, baseDraft, selected, progress)
                },
                quotaActionId = quotaActionId)
            .getOrElse { error ->
                finishFailure(error, "AI 修改请求失败")
                return null
            }
        currentCoroutineContext().ensureActive()
        reporter.update {
            it.copy(reasoningOutput = result.reasoningOutput, aiOutput = result.rawOutput)
        }
        reporter.step("正在校验课程数据", "正在检查修改后的星期、节次和周次。")
        val revised = ScheduleImportParser.parseStoredDraft(
            result.output.ifBlank { result.rawOutput },
            baseDraft.config
        ).getOrElse { error ->
            finishFailure(error, "修改结果校验失败")
            return null
        }.copy(source = ImportDraftSource.AI_EDU)
        reporter.step("正在生成导入预览", "修改结果已通过校验，正在更新导入预览。")
        AiEduImportProgressSession.publishCheckpoint(taskId, revised, "完成结果").getOrElse { error ->
            finishFailure(error, "无法保存导入阶段")
            return null
        }
        val completed = reporter.update {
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
                error = null
            )
        } ?: return null
        val selected = completed.selectedImportDraft() ?: return null
        if (!saveTurn(completed) { saveRevision(historicalEntryId, baseDraft, selected, completed) }) return null
        return nextTurn(selected, completed)
    }

    // The preview is already published. A storage error cannot go through updateActiveTask,
    // which intentionally rejects finished turns. Keep the selection and any pending input.
    private fun saveTurn(completed: AiEduImportProgress, save: () -> Unit): Boolean {
        try {
            save()
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val message = "导入历史保存失败，当前预览已保留，请检查设备存储空间。"
            AiEduImportProgressSession.withCompletedTurn(completed) {
                interaction.checkActive()
                interaction.mailbox.pause()
                AiEduImportProgressSession.update(completed.copy(error = message))
                AiImportForegroundService.fail(context, taskId, message)
            }
            return false
        }
    }

    private fun saveRevision(
        historicalEntryId: String?,
        baseDraft: ImportDraft,
        selected: ImportDraft,
        progress: AiEduImportProgress
    ) {
        if (historicalEntryId != null) AiImportHistoryStore.update(context, historicalEntryId, selected, progress)
        else AiImportHistoryStore.updateMatching(context, baseDraft, selected, progress)
    }

    /** A queued message starts a new turn in the same task. Do not re-enter runRevision recursively. */
    private fun nextTurn(draft: ImportDraft, completed: AiEduImportProgress): Revision? {
        interaction.checkActive()
        var revision: Revision? = null
        val advanced = AiEduImportProgressSession.withCompletedTurn(completed) {
            interaction.checkActive()
            val next = interaction.mailbox.nextQueued()
            if (next == null) {
                release()
                AiImportForegroundService.complete(context, taskId, draft.courses.size)
            } else {
                val updated = startQueuedTurn(completed, draft, next)
                AiEduImportProgressSession.update(updated)
                revision = Revision(
                    draft, next.text, completed.copy(screenshotPreviews = updated.screenshotPreviews),
                    quotaActionId = UUID.randomUUID().toString()
                )
            }
        }
        // Selecting a different checkpoint while history was being saved supersedes this
        // result. End the service without consuming the queue or posting the stale result.
        if (!advanced) AiEduImportProgressSession.withCurrentTask(taskId) {
            interaction.checkActive()
            if (AiEduImportProgressSession.progress.value?.finished == true) {
                release()
                AiImportForegroundService.finishRouting(context, taskId)
            }
        }
        return revision
    }

    private fun startQueuedTurn(
        completed: AiEduImportProgress,
        draft: ImportDraft,
        next: AgentTaskInput
    ): AiEduImportProgress {
        return completed.copy(
            userPrompt = next.text, requestInstructions = next.text, finished = false,
            awaitingUserInput = false, clarificationQuestions = emptyList(), assistantMessage = "",
            aiOutput = "", reasoningOutput = "", activityReports = emptyList(), steps = emptyList(), error = null,
            screenshotPreviews = completed.screenshotPreviews + next.allImages.mapIndexed { index, image ->
                RenderedPageImage(completed.screenshotPreviews.size + index, image.mimeType, image.base64)
            },
            conversationTurns = archiveImportTurn(completed, draft)
        )
    }

    fun finishFailure(
        error: Throwable,
        step: String,
        clarificationSummary: String = "请补充下面的信息后继续。"
    ) {
        if (error is CancellationException) throw error
        if (error is AiImportClarificationRequired) {
            val waiting = reporter.update {
                interaction.mailbox.pause()
                it.copy(
                    finished = true, awaitingUserInput = true, clarificationQuestions = error.questions,
                    reasoningOutput = AiEduImportProgressSession.liveReasoning.value.text,
                    liveSummary = clarificationSummary, error = null
                )
            }
            if (waiting != null) {
                saveInterruptedImport(context, waiting)
                AiImportForegroundService.finishRouting(context, taskId)
            }
            return
        }
        val rawBody = error.aiRawResponseBody().orEmpty()
        val updated = reporter.update { progress ->
            interaction.mailbox.pause()
            progress.copy(
                steps = progress.steps + step,
                liveSummary = error.message ?: step,
                reasoningOutput = extractAiReasoningForDisplay(rawBody).ifBlank { progress.reasoningOutput },
                aiOutput = sanitizeAiOutputForDisplay(rawBody).ifBlank { progress.aiOutput },
                error = error.message ?: step,
                finished = true
            )
        }
        if (updated != null) {
            saveInterruptedImport(context, updated)
            AiEduImportProgressSession.withCurrentTask(taskId) {
                AiImportForegroundService.fail(context, taskId, error.message ?: step)
            }
        }
    }
}

internal fun AiEduImportProgress.selectedImportDraft(): ImportDraft? = checkpoints.firstOrNull {
    it.id == selectedCheckpointId && it.taskId == taskId
}?.restore()?.getOrNull()

/** Failure to persist a stopped task must not replace its original error or strand its service. */
internal fun saveInterruptedImport(context: Context, progress: AiEduImportProgress) {
    val draft = progress.selectedImportDraft() ?: return
    try {
        AiImportHistoryStore.updateMatching(context, draft, draft, progress)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        AiEduImportProgressSession.reportHistoryFailure(progress)
    }
}
