package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentBackgroundRunState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.followConversationBottom
import com.xiaomanjun.sleepdownschedule.feature.conversation.scrollToConversationEnd
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Message transcript LazyColumn shared between compact top-assistant and full-page Day Agent views. */
@Composable
internal fun ColumnScope.DayAgentConversationTranscript(
    dialogContext: Context,
    controller: DayAgentConversationController,
    style: DayAgentDialogStyle,
    geometry: DayAgentDialogGeometry,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    visibleMessages: List<AgentMessageEntity>,
    backgroundRun: DayAgentBackgroundRunState,
    streamingAnswer: String,
    initialText: String,
    sourceVisual: DayAgentCardVisual,
    sourceActivityAccent: Color,
    freeChatQuotaBucket: FreeAiQuotaBucket?,
    conversationListState: LazyListState,
    onHomeAnswerHeightChanged: (Int) -> Unit,
    onWeatherClick: (() -> Unit)?,
    onRecallUserMessage: (Long) -> Unit,
    onAgentAction: AgentActionHandler,
    onDismissAnimated: ((() -> Unit)?) -> Unit,
) {
    val density = LocalDensity.current
    val compactConversation = style.homePresentation && !style.fullConversationLayout
    SleepDownLazyColumn(
        state = conversationListState,
        modifier = if (compactConversation) {
            Modifier.heightIn(max = geometry.homeAnswerLimit).onSizeChanged {
                onHomeAnswerHeightChanged(it.height)
            }
        } else {
            Modifier.weight(1f).followConversationBottom(conversationListState, startAtEnd = true)
        },
        contentPadding = PaddingValues(
            top = if (style.homePresentation && style.fullConversationLayout) {
                geometry.adaptiveMetrics.safeTop + geometry.homeTopBarHeight
            } else if (!style.homePresentation) {
                34.dp
            } else {
                0.dp
            },
            bottom = if (style.homePresentation && style.fullConversationLayout) {
                geometry.inputInsets.bottom + geometry.homeInputHeight +
                    with(density) { geometry.pendingCapsulesHeightPx.toDp() } + 24.dp
            } else if (style.anchoredTabletConversation) {
                maxOf(58.dp + with(density) { geometry.pendingCapsulesHeightPx.toDp() }, geometry.composerOverlap + 16.dp)
            } else if (style.homePresentation) {
                4.dp
            } else {
                geometry.composerOverlap + 16.dp
            }
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (messages.isEmpty() && backgroundRun.streamingText.isBlank() &&
            (!style.homePresentation || style.fullConversationLayout)
        ) {
            item {
                if (style.homePresentation) {
                    DayAgentCardVisualContent(
                        sourceVisual.copy(trailingStatus = sourceVisual.trailingStatus.takeIf { sourceVisual.weatherAlert }),
                        style.foreground,
                        sourceActivityAccent,
                        onWeatherClick = onWeatherClick,
                        decorated = false
                    )
                } else {
                    AgentMarkdownText(initialText, style.foreground, MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(visibleMessages, key = { it.id }) { message ->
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
                    compactConversation = compactConversation,
                    homePresentation = style.homePresentation,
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
            compact = compactConversation,
            foreground = style.foreground,
            answerTextStyle = style.answerTextStyle,
            homePresentation = style.homePresentation,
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

/** Floating scroll-to-latest button and compact drag handle anchored to the conversation card. */
@Composable
internal fun BoxScope.DayAgentConversationAccessories(
    conversationListState: LazyListState,
    scope: CoroutineScope,
    style: DayAgentDialogStyle,
    geometry: DayAgentDialogGeometry,
    motion: DayAgentDialogMotion,
    onExpandFullScreen: () -> Unit,
    onDismissAnimated: () -> Unit,
) {
    val density = LocalDensity.current
    if ((!style.homePresentation || style.fullConversationLayout) && conversationListState.canScrollForward) {
        val pending = with(density) { geometry.pendingCapsulesHeightPx.toDp() }
        val bottom = when {
            style.homePresentation -> geometry.inputInsets.bottom + geometry.homeInputHeight + 16.dp + pending
            style.anchoredTabletConversation -> maxOf(64.dp + pending, geometry.composerOverlap + 12.dp)
            else -> geometry.composerOverlap + 12.dp
        }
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
    if (style.homePresentation && !style.homeFullScreen && style.homeHasReply) {
        val gestureLabel = stringResource(R.string.ai_assistant_gestures)
        val closeLabel = stringResource(R.string.ai_assistant_close)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(geometry.homeHandleHeight)
                .graphicsLayer {
                    alpha = motion.homeResponseProgress().coerceIn(0f, 1f)
                }
                .semantics {
                    contentDescription = gestureLabel
                    customActions = listOf(CustomAccessibilityAction(closeLabel) { onDismissAnimated(); true })
                }
                .pointerInput(style.homeHasReply, style.closing) {
                    var dragY = 0f
                    val dismissThreshold = 24.dp.toPx()
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onDragCancel = { dragY = 0f },
                        onDragEnd = {
                            if (dragY <= -dismissThreshold) onDismissAnimated()
                            dragY = 0f
                        }
                    ) { change, distance ->
                        dragY += distance
                        change.consume()
                    }
                }
                .clickable(role = Role.Button, onClick = onExpandFullScreen),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(36.dp, 4.dp).clip(Capsule()).background(Color.White.copy(alpha = 0.65f)))
        }
    }
}
