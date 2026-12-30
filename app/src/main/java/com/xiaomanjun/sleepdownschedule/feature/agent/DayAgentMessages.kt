package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.UnevenRoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.previewAgentPlan
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentOperationLiquidButton
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunTrace
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AgentUserMessage(
    message: AgentMessageEntity,
    dialogContext: Context,
    foreground: Color,
    onRecall: () -> Unit
) {
    val strings = LocalContext.current.resources
    val userContent = remember(message.content) {
        parseAgentMessageContent(message.content)
    }
    // Decode off the main thread and downsample to the preview
    // size; the original synchronous full-size decode ran inside
    // composition and janked scrolling past attachment messages.
    val sentPreviews by produceState<List<androidx.compose.ui.graphics.ImageBitmap>>(
        initialValue = emptyList(),
        userContent.attachmentFileNames
    ) {
        value = withContext(Dispatchers.IO) {
            userContent.attachmentFileNames.mapNotNull { fileName ->
                runCatching {
                    val path = File(
                        dialogContext.filesDir,
                        "agent_attachments/$fileName"
                    ).absolutePath
                    val bounds = BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    BitmapFactory.decodeFile(path, bounds)
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = maxOf(
                            1,
                            maxOf(bounds.outWidth, bounds.outHeight) / 512
                        )
                    }
                    BitmapFactory.decodeFile(path, options)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            if (sentPreviews.isNotEmpty()) Row(
                Modifier.width(280.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sentPreviews.forEach {
                    Image(
                        bitmap = it,
                        contentDescription = strings.getString(R.string.assistant_sent_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(176.dp)
                            .height(112.dp)
                            .clip(UnevenRoundedRectangle(14.dp, 14.dp, 4.dp, 14.dp))
                    )
                }
            }
            if (userContent.text.isNotBlank()) {
                SelectionContainer {
                    Text(
                        text = userContent.text,
                        modifier = Modifier
                            .background(
                                Color(0xFF168CFF).copy(alpha = 0.88f),
                                UnevenRoundedRectangle(18.dp, 18.dp, 4.dp, 18.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            AgentMessageActionBar(
                copyText = userContent.text,
                tint = foreground,
                onRecall = onRecall
            )
        }
    }
}

@Composable
internal fun AgentAssistantMessage(
    message: AgentMessageEntity,
    facts: DayAgentFacts,
    confirmationSnapshots: MutableMap<Pair<Long, String>, Pair<DayAgentFacts, ParsedAgentActions>>,
    actions: AgentConversationActions,
    backdrop: Backdrop?,
    foreground: Color,
    answerTextStyle: TextStyle,
    onConfirm: (String, AgentPlan) -> Unit
) {
    val strings = LocalContext.current.resources
    val messageParts = remember(message.content) {
        agentMessageParts(message.content)
    }
    val confirmationKey = message.id to messageParts.answer
    val previouslyApplied = actions.applied.any { it.startsWith("${message.id}:") }
    val confirmation = if (previouslyApplied && confirmationKey !in confirmationSnapshots) {
        facts to ParsedAgentActions(strings.getString(R.string.assistant_verified), emptyList())
    } else confirmationSnapshots.getOrPut(confirmationKey) {
        facts to parseAgentActions(messageParts.answer, facts)
    }
    val confirmationFacts = confirmation.first
    val parsed = confirmation.second
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (messageParts.statuses.isNotEmpty()) {
            var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
            AgentRunTrace(
                statuses = messageParts.statuses, expanded = expanded,
                foreground = foreground, active = false, onToggle = { expanded = !expanded }
            )
        }
        if (parsed.displayText.isNotBlank()) {
            AgentMarkdownText(parsed.displayText, foreground, answerTextStyle, spacious = true)
            AgentMessageActionBar(
                copyText = parsed.displayText,
                tint = foreground,
                modifier = Modifier.align(Alignment.End)
            )
        }
        val proposal = remember(parsed.actions) { agentConfirmationPlan(parsed.actions) }
        if (proposal != null) {
            val (planSuffix, plan) = proposal
            val actionKey = "${message.id}:$planSuffix"
            val alreadyApplied = actionKey in actions.applied
            val readOnlyHistory = actions.isReadOnlyHistoryMessage(message.id)
            val completedCount = (actions.completedSteps[actionKey] ?: 0).coerceIn(0, plan.actions.size)
            val executing = actionKey in actions.executing
            val preview = remember(plan, confirmationFacts.sourceHash) {
                previewAgentPlan(
                    before = confirmationFacts.semesterCourses,
                    plan = plan,
                    periodDefinitions = confirmationFacts.periodDefinitions
                )
            }
            AgentPlanConfirmation(plan, preview, confirmationFacts, foreground, alreadyApplied)
            actions.feedback[actionKey]?.let { result ->
                Text(
                    text = result.message,
                    color = if (result.success) {
                        Color(0xFF55C2FF)
                    } else {
                        Color(0xFFFF6B63)
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }
            val undo = actions.feedback[actionKey]?.undo
            if (alreadyApplied && undo != null) {
                AgentOperationLiquidButton(
                    text = strings.getString(R.string.assistant_undo),
                    backdrop = backdrop,
                    destructive = false,
                    applied = false,
                    enabled = !executing,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
                    onClick = { actions.undo(actionKey, undo) }
                )
            }
            AgentOperationLiquidButton(
                text = when {
                    alreadyApplied -> strings.getString(R.string.assistant_applied, agentPlanSummary(plan, strings))
                    readOnlyHistory -> strings.getString(R.string.assistant_history_readonly)
                    executing -> strings.getString(R.string.assistant_saving)
                    completedCount in 1 until plan.actions.size ->
                        strings.getString(R.string.assistant_resume_steps, completedCount, plan.actions.size)
                    else -> agentPlanButtonLabel(plan, strings)
                },
                backdrop = backdrop,
                destructive = !readOnlyHistory && plan.actions.any {
                    it.type == AgentValidatedActionType.DELETE ||
                        it.type == AgentValidatedActionType.DELETE_SCHEDULE
                },
                applied = alreadyApplied,
                enabled = !executing && !alreadyApplied && !readOnlyHistory,
                modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
                onClick = {
                    if (actionKey !in actions.applied && !readOnlyHistory) onConfirm(actionKey, plan)
                }
            )
        }
    }
}
