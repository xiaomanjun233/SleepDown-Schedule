package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentBackgroundRunState
import com.xiaomanjun.sleepdownschedule.feature.conversation.followConversationBottom
import com.xiaomanjun.sleepdownschedule.feature.conversation.scrollToConversationEnd
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Message transcript LazyColumn shared between Today View card and Campus Life AI Assistant views. */
@Composable
internal fun ColumnScope.DayAgentConversationTranscript(
    dialogContext: Context,
    controller: DayAgentConversationController,
    style: DayAgentPageStyle,
    geometry: DayAgentPageLayout,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    backgroundRun: DayAgentBackgroundRunState,
    streamingAnswer: String,
    sourceVisual: DayAgentCardVisual,
    sourceActivityAccent: Color,
    freeChatQuotaBucket: FreeAiQuotaBucket?,
    conversationListState: LazyListState,
    onWeatherClick: (() -> Unit)?,
    onRecallUserMessage: (Long) -> Unit,
    onAgentAction: AgentActionHandler,
    onDismissAnimated: ((() -> Unit)?) -> Unit,
) {
    val density = LocalDensity.current
    SleepDownLazyColumn(
        state = conversationListState,
        modifier = Modifier.weight(1f).followConversationBottom(conversationListState, startAtEnd = true),
        contentPadding = PaddingValues(
            top = geometry.adaptiveMetrics.safeTop + geometry.topBarHeight,
            bottom = geometry.inputInsets.bottom + geometry.inputHeight +
                with(density) { geometry.pendingCapsulesHeightPx.toDp() } + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (messages.isEmpty() && backgroundRun.streamingText.isBlank()) {
            item {
                DayAgentCardVisualContent(
                    sourceVisual.copy(trailingStatus = sourceVisual.trailingStatus.takeIf { sourceVisual.weatherAlert }),
                    style.foreground,
                    sourceActivityAccent,
                    onWeatherClick = onWeatherClick,
                    decorated = false
                )
            }
        }
        items(messages, key = { it.id }) { message ->
            if (message.role == "user") {
                AgentUserMessage(message, dialogContext, style.foreground) {
                    onRecallUserMessage(message.id)
                }
            } else {
                AgentAssistantMessage(
                    message = message,
                    facts = facts,
                    confirmationSnapshots = controller.confirmationSnapshots,
                    actions = controller.actions,
                    backdrop = style.backdrop,
                    foreground = style.foreground,
                    answerTextStyle = style.answerTextStyle,
                    onConfirm = { key, plan ->
                        val dispatch = {
                            controller.actions.execute(key, plan, messages, message.id, onAgentAction)
                        }
                        if (plan.opensAnotherScreen()) {
                            onDismissAnimated(dispatch)
                        } else {
                            dispatch()
                        }
                    }
                )
            }
        }
        dayAgentProgress(
            run = backgroundRun,
            streamingAnswer = streamingAnswer,
            facts = facts,
            foreground = style.foreground,
            answerTextStyle = style.answerTextStyle,
            backdrop = style.backdrop,
            config = style.config,
            attachmentError = controller.attachmentError,
            quota = freeChatQuotaBucket,
            onOpenSettings = {
                onDismissAnimated { onAgentAction(agentSettingsPlan(dialogContext.resources)) {} }
            }
        )
    }
}

/** Floating scroll-to-latest button anchored above the conversation composer. */
@Composable
internal fun BoxScope.DayAgentConversationAccessories(
    conversationListState: LazyListState,
    scope: CoroutineScope,
    style: DayAgentPageStyle,
    geometry: DayAgentPageLayout,
) {
    val density = LocalDensity.current
    if (conversationListState.canScrollForward) {
        val pending = with(density) { geometry.pendingCapsulesHeightPx.toDp() }
        val bottom = geometry.inputInsets.bottom + geometry.inputHeight + 16.dp + pending
        val jumpLabel = stringResource(R.string.ai_jump_latest)
        DialogLiquidButton(
            backdrop = style.composerBackdrop,
            label = jumpLabel,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = bottom).size(44.dp),
            height = 44.dp,
            horizontalPadding = 0.dp,
            monochromeNeutral = true,
            onClick = { scope.launch { conversationListState.scrollToConversationEnd() } }
        ) {
            Icon(
                painterResource(R.drawable.ic_arrow_back),
                contentDescription = jumpLabel,
                tint = style.foreground,
                modifier = Modifier.size(22.dp).rotate(-90f)
            )
        }
    }
}
