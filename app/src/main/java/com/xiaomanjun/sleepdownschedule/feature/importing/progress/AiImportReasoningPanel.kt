package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunStatusRow
import com.xiaomanjun.sleepdownschedule.feature.importing.aiImportStepStatus
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgressSession
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivitySource
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.remainingAiImportPublicText

/** Live status stays in this leaf; completed reports live in the persistent transcript above it. */
@Composable
internal fun AiImportReasoningPanel(taskId: String, reports: List<AiImportReport>) {
    val live by AiEduImportProgressSession.liveReasoning.collectAsStateWithLifecycle()
    if (live.taskId != taskId) return
    val activity = live.activity
    val publicActivity = activity?.takeUnless { it.source == AiImportActivitySource.STATUS }?.text.orEmpty()
    val text = remainingAiImportPublicText(live.text.takeIf(String::isNotBlank) ?: publicActivity, reports)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (text.isNotBlank()) {
            AiImportTranscriptEntry(AiImportReport(text, AiImportReportKind.MODEL), streaming = true)
        } else if (activity?.source == AiImportActivitySource.STATUS &&
            activity.text.isNotBlank() && activity.text != reports.lastOrNull()?.text) {
            AgentRunStatusRow(aiImportStepStatus(activity.text), LocalAiImportTextColors.current.primary,
                shimmer = true, appearance = aiImportTraceAppearance())
        }
    }
}
