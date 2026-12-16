package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import com.xiaomanjun.sleepdownschedule.AiImportForegroundService
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportWaitPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.appendAiImportReport

/** Connect one attempt to its own stream, notification and checkpoint progress. */
internal class AiImportProgressReporter(
    private val context: Context,
    private val taskId: String,
    interaction: AiImportInteraction
) {
    init {
        interaction.onAcceptedInput = { input -> recordUserInput(input) }
        interaction.onTransportPhase = { phase -> recordTransportPhase(phase) }
        interaction.onStream = { native, output -> AiEduImportProgressSession.updateStream(taskId, native, output) }
        interaction.onActivity = { activity -> AiEduImportProgressSession.updateActivity(taskId, activity) }
        interaction.onExecutionStep = { step -> recordExecutionStep(step) }
        interaction.onProgressReport = { report -> recordProgressReport(report) }
        interaction.onUsage = { usage -> AiEduImportProgressSession.updateUsage(taskId, usage) }
    }

    fun update(transform: (AiEduImportProgress) -> AiEduImportProgress): AiEduImportProgress? =
        AiEduImportProgressSession.updateActiveTask(taskId, transform = transform)

    fun uploadProgress(upload: String): (AiImportHttpPhase) -> Unit {
        var started = false
        return { phase ->
            when (phase) {
                AiImportHttpPhase.BODY_WRITE_START -> if (!started) {
                    started = true
                    step("正在上传材料", upload)
                }
                AiImportHttpPhase.BODY_WRITE_END, AiImportHttpPhase.FIRST_EVENT, AiImportHttpPhase.BODY_READ_START ->
                    update { progress -> if (progress.requestSent) progress else progress.copy(requestSent = true) }
                else -> Unit
            }
        }
    }

    fun step(
        step: String,
        summary: String
    ) {
        AiEduImportProgressSession.updateWaitPhase(taskId, AiImportWaitPhase.LOCAL_OPERATION)
        val updated = update { progress ->
            progress.copy(
                steps = (if (step in progress.steps) progress.steps else progress.steps + step).takeLast(100),
                liveSummary = summary,
                activityReports = appendAiImportReport(progress.activityReports, AiImportReport(summary, AiImportReportKind.EXECUTION)),
            )
        }
        if (updated != null) AiEduImportProgressSession.withCurrentTask(taskId) {
            AiImportForegroundService.update(context, taskId, step)
        }
    }

    fun summary(summary: String) {
        update { progress -> progress.copy(liveSummary = summary) }
    }

    private fun recordExecutionStep(step: String) {
        AiEduImportProgressSession.updateWaitPhase(taskId, AiImportWaitPhase.LOCAL_OPERATION)
        update { progress -> progress.copy(
            steps = if (progress.steps.lastOrNull() == step) progress.steps else (progress.steps + step).takeLast(100),
            liveSummary = step,
            activityReports = appendAiImportReport(progress.activityReports, AiImportReport(step, AiImportReportKind.EXECUTION))
        ) }
    }

    private fun recordTransportPhase(phase: AiImportHttpPhase) {
        AiEduImportProgressSession.updateWaitPhase(taskId, when (phase) {
            AiImportHttpPhase.STREAM_END -> AiImportWaitPhase.LOCAL_OPERATION
            AiImportHttpPhase.FIRST_EVENT, AiImportHttpPhase.BODY_READ_START -> AiImportWaitPhase.MODEL_OUTPUT
            else -> AiImportWaitPhase.SERVICE_RESPONSE
        })
    }

    private fun recordProgressReport(report: String) {
        update { progress -> progress.copy(activityReports = appendAiImportReport(
            progress.activityReports, AiImportReport(report, AiImportReportKind.MODEL))) }
    }

    private fun recordUserInput(input: AgentTaskInput) {
        val message = if (input.files.isEmpty()) input.text
            else "${input.text}\n已补充附件：${input.files.joinToString("、") { it.displayName }}".trim()
        update { progress -> progress.copy(
            requestInstructions = progress.requestInstructions.ifBlank { progress.userPrompt } + "\n用户补充：${input.text}",
            screenshotPreviews = progress.screenshotPreviews + input.allImages.mapIndexed { index, image -> RenderedPageImage(progress.screenshotPreviews.size + index, image.mimeType, image.base64) },
            activityReports = appendAiImportReport(progress.activityReports, AiImportReport(message, AiImportReportKind.USER))) }
    }
}
