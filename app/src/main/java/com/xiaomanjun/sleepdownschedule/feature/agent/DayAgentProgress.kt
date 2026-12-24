package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentThinking
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentBackgroundRunState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentOperationLiquidButton
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunStatusRow
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunTrace
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

internal fun agentSettingsPlan(resources: Resources? = null) = AgentPlan(
    listOf(
        AgentValidatedAction(
            type = AgentValidatedActionType.OPEN_SETTINGS,
            settingsPage = "AI_IMPORT",
            summary = resources?.getString(R.string.assistant_configure_api_key) ?: "配置 API Key"
        )
    )
)

/** Keep actual operations visible across the next model request, including sub-frame tool calls. */
internal fun LazyListScope.dayAgentWork(
    run: DayAgentBackgroundRunState,
    compact: Boolean,
    foreground: Color
) {
    val statuses = run.statuses
    if (!run.running) {
        if (statuses.isEmpty() && !run.stopped) return
        item(key = "active-agent-work") {
            if (compact) {
                if (run.stopped) Text(androidx.compose.ui.res.stringResource(com.xiaomanjun.sleepdownschedule.R.string.ai_stopped), color = foreground)
            } else {
                var expanded by remember { mutableStateOf(false) }
                AgentRunTrace(
                    statuses, expanded, foreground, active = false, onToggle = { expanded = !expanded },
                    failed = run.error != null, stopped = run.stopped
                )
            }
        }
        return
    }
    if (statuses.isEmpty() && run.streamingText.isBlank()) {
        item(key = "active-agent-work") { AgentRunStatusRow(AgentThinking, foreground, shimmer = true) }
        return
    }
    val first = if (compact) (statuses.size - 3).coerceAtLeast(0) else 0
    items(count = statuses.size - first, key = { "agent-step-${first + it}" }) { offset ->
        val index = first + offset
        val status = statuses[index]
        if (status.phase == AgentItemPhase.COMMENT) {
            status.detail?.takeIf(String::isNotBlank)?.let { report ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(androidx.compose.ui.res.stringResource(com.xiaomanjun.sleepdownschedule.R.string.ai_report), color = foreground.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                    AgentMarkdownText(report, foreground.copy(alpha = 0.88f), MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            val active = index == statuses.lastIndex &&
                (status.phase == AgentItemPhase.WORKING || status.phase == AgentItemPhase.RUNNING)
            AgentRunStatusRow(
                status.withToolLabel(),
                foreground, shimmer = active
            )
        }
    }
}

internal fun LazyListScope.dayAgentProgress(
    run: DayAgentBackgroundRunState,
    streamingAnswer: String,
    facts: DayAgentFacts,
    compact: Boolean,
    foreground: Color,
    answerTextStyle: TextStyle,
    homePresentation: Boolean,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    attachmentError: String?,
    quota: FreeAiQuotaBucket?,
    onOpenSettings: () -> Unit
) {
    dayAgentWork(run, compact, foreground)
    if (streamingAnswer.isNotBlank()) {
        item(key = "agent-stream") {
            val text = remember(streamingAnswer, facts.sourceHash) {
                parseAgentActions(streamingAnswer, facts).displayText
            }
            AgentMarkdownText(text, foreground, answerTextStyle, spacious = homePresentation)
        }
    }
    val exhausted = quota?.isExhausted == true
    (run.error ?: attachmentError)?.let { message ->
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                if (run.error != null && (run.quotaExceeded || exhausted)) {
                    AgentSettingsButton(backdrop, onOpenSettings)
                }
            }
        }
    }
    if (run.error == null && !run.running && exhausted) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val exhaustedHint = if (quota.isPaused) {
                    stringResource(R.string.assistant_free_chat_paused_hint)
                } else {
                    stringResource(R.string.assistant_free_chat_exhausted_hint, quota.limit, quota.limit)
                }
                Text(
                    exhaustedHint,
                    color = foreground.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.labelMedium
                )
                AgentSettingsButton(backdrop, onOpenSettings)
            }
        }
    }
}

@Composable
private fun AgentSettingsButton(backdrop: Backdrop?, onClick: () -> Unit) {
    AgentOperationLiquidButton(
        text = stringResource(R.string.assistant_configure_api_key), backdrop = backdrop, destructive = false, applied = false,
        modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
        onClick = onClick
    )
}
