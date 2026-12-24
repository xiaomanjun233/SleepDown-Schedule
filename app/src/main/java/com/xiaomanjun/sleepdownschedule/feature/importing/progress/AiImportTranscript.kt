package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.xiaomanjun.sleepdownschedule.feature.conversation.agentRunStatusIcon
import com.xiaomanjun.sleepdownschedule.feature.conversation.displayText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.normalizeAiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.importPublicProgressText
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.runtime.saveable.rememberSaveable
import com.xiaomanjun.sleepdownschedule.feature.importing.aiImportStepStatus
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunTrace

internal val AiImportTranscriptIndent = 24.dp

/** Public model progress remains in the conversation; technical activity is available on demand. */
@Composable
internal fun AiImportTranscriptEntry(
    report: AiImportReport,
    streaming: Boolean = false,
    showReportHeading: Boolean = false
) {
    val model = report.kind == AiImportReportKind.MODEL
    val colors = LocalAiImportTextColors.current
    if (report.kind == AiImportReportKind.USER) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SelectionContainer {
                Text(
                    report.text,
                    color = colors.primary,
                    style = AiImportTextStyles.Body,
                    modifier = Modifier.fillMaxWidth(0.86f)
                        .clip(com.kyant.shapes.RoundedRectangle(20.dp))
                        .background(
                            if (colors.primary.luminance() > 0.5f) androidx.compose.ui.graphics.Color(0xFF142D49)
                            else androidx.compose.ui.graphics.Color(0xFFDCEBFF)
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            AgentMessageActionBar(
                copyText = report.text,
                tint = colors.primary,
            )
        }
        return
    }
    val step = if (model) null else aiImportStepStatus(report.text, report.phase)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(16.dp, 20.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(step?.let(::agentRunStatusIcon) ?: R.drawable.ic_agent_comment), contentDescription = null,
                tint = colors.muted, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f)) {
            if (model && showReportHeading) {
                Text(androidx.compose.ui.res.stringResource(com.xiaomanjun.sleepdownschedule.R.string.ai_report), color = colors.muted, style = AiImportTextStyles.Operation)
            }
            if (model) AgentMarkdownText(report.text, colors.secondary, AiImportTextStyles.Progress, streaming = streaming)
            else Text(step?.displayText(LocalContext.current.resources) ?: report.text, color = colors.muted, style = AiImportTextStyles.Operation)
        }
    }
}
/** Keep model narration in place; only adjacent execution events share one collapsible group. */
internal fun groupAiImportReports(reports: List<AiImportReport>): List<Pair<Int, List<AiImportReport>>> {
    val groups = mutableListOf<Pair<Int, MutableList<AiImportReport>>>()
    reports.forEachIndexed { index, raw ->
        val report = normalizeAiImportReport(raw)
        if (report.text.isBlank()) return@forEachIndexed
        val previous = groups.lastOrNull()?.second?.lastOrNull()
        if (previous?.text == report.text && previous.phase == report.phase && previous.kind != AiImportReportKind.USER && report.kind != AiImportReportKind.USER) {
            // Keep public narration when two channels report exactly the same event.
            if (previous.kind == AiImportReportKind.MODEL || report.kind == AiImportReportKind.EXECUTION) return@forEachIndexed
            groups.last().second.removeAt(groups.last().second.lastIndex)
            if (groups.last().second.isEmpty()) groups.removeAt(groups.lastIndex)
        }
        if (report.kind == AiImportReportKind.EXECUTION && groups.lastOrNull()?.second?.lastOrNull()?.kind == report.kind)
            groups.last().second += report
        else groups += index to mutableListOf(report)
    }
    return groups
}

@Composable
internal fun AiImportToolGroup(reports: List<AiImportReport>, live: Boolean = false) {
    if (live) {
        // Leave the latest operations visible even when they finished inside one frame.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (reports.size > 3) AiImportToolGroup(reports.dropLast(3))
            reports.takeLast(3).forEach { AiImportTranscriptEntry(it) }
        }
        return
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val steps = remember(reports) { reports.map { aiImportStepStatus(it.text, it.phase) } }
    AgentRunTrace(
        statuses = steps, expanded = expanded, foreground = LocalAiImportTextColors.current.primary,
        active = false, onToggle = { expanded = !expanded }, appearance = aiImportTraceAppearance()
    )
}

@Composable
internal fun AiImportLegacyProgress(reports: List<AiImportReport>, summary: String, steps: List<String> = emptyList()) {
    val legacySteps = steps.takeIf { reports.none { report -> report.kind == AiImportReportKind.EXECUTION } }.orEmpty()
    val legacySummary = summary.takeIf { reports.none { report -> report.kind == AiImportReportKind.MODEL } }
        ?.let(::importPublicProgressText).orEmpty()
    if (legacySummary.isBlank() && legacySteps.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (legacySummary.isNotBlank()) AiImportTranscriptEntry(AiImportReport(legacySummary, AiImportReportKind.MODEL))
        if (legacySteps.isNotEmpty()) AiImportToolGroup(legacySteps.distinct().map { AiImportReport(it, AiImportReportKind.EXECUTION) })
    }
}
