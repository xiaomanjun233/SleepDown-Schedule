package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
    // A previous round's last fragment must not cover a new tool or another thinking pass.
    if (activity?.source == AiImportActivitySource.STATUS && activity.text.isNotBlank()) {
        val last = reports.lastOrNull()
        if (last?.kind != AiImportReportKind.EXECUTION ||
            (last.text != activity.text && !last.text.startsWith("${activity.text} · "))) {
            AgentRunStatusRow(aiImportStepStatus(activity.text), LocalAiImportTextColors.current.primary,
                shimmer = true, appearance = aiImportTraceAppearance())
        }
        return
    }
    // MODEL_PROGRESS is committed synchronously before the coalesced activity arrives.
    if (activity?.source == AiImportActivitySource.MODEL_PROGRESS) return
    val text = remember(live.text, activity, reports) {
        remainingAiImportPublicText(live.text.ifBlank { activity?.text.orEmpty() }, reports)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (text.isNotBlank()) {
            AiImportTranscriptEntry(AiImportReport(text, AiImportReportKind.MODEL), streaming = true, showReportHeading = true)
        }
    }
}
