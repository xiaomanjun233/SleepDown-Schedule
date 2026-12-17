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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.layout.FloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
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
    config: ScheduleConfigEntity,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    visibleMessages: List<AgentMessageEntity>,
    backgroundRun: DayAgentBackgroundRunState,
    streamingText: String,
    streamingAnswer: String,
    initialText: String,
    sourceVisual: DayAgentCardVisual,
    sourceActivityAccent: Color,
    foreground: Color,
    answerTextStyle: TextStyle,
    backdrop: Backdrop?,
    freeChatQuotaBucket: FreeAiQuotaBucket?,
    conversationListState: LazyListState,
    adaptiveMetrics: HomeAdaptiveMetrics,
    inputInsets: FloatingInputInsets,
    homePresentation: Boolean,
    fullConversationLayout: Boolean,
    anchoredTabletConversation: Boolean,
    homeTopBarHeight: Dp,
    homeInputHeight: Dp,
    homeAnswerLimit: Dp,
    pendingCapsulesHeightPx: Int,
    onHomeAnswerHeightChanged: (Int) -> Unit,
    onWeatherClick: (() -> Unit)?,
    onRecallUserMessage: (Long) -> Unit,
    onAgentAction: AgentActionHandler,
    onDismissAnimated: ((() -> Unit)?) -> Unit,
) {
    val density = LocalDensity.current
    val compactConversation = homePresentation && !fullConversationLayout
    SleepDownLazyColumn(
        state = conversationListState,
        modifier = if (homePresentation && !fullConversationLayout) {
            Modifier.heightIn(max = homeAnswerLimit).onSizeChanged {
                onHomeAnswerHeightChanged(it.height)
            }
        } else {
            Modifier.weight(1f).followConversationBottom(conversationListState, startAtEnd = true)
        },
        contentPadding = PaddingValues(
            top = if (homePresentation && fullConversationLayout) adaptiveMetrics.safeTop + homeTopBarHeight
            else if (!homePresentation) 34.dp else 0.dp,
            bottom = if (homePresentation && fullConversationLayout) {
                inputInsets.bottom + homeInputHeight + with(density) { pendingCapsulesHeightPx.toDp() } + 24.dp
            } else if (anchoredTabletConversation) {
                58.dp + with(density) { pendingCapsulesHeightPx.toDp() }
            } else if (homePresentation) {
                4.dp
            } else {
                16.dp
            }
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (messages.isEmpty() && streamingText.isBlank() && (!homePresentation || fullConversationLayout)) {
            item {
                if (homePresentation) {
                    DayAgentCardVisualContent(
                        sourceVisual.copy(trailingStatus = sourceVisual.trailingStatus.takeIf { sourceVisual.weatherAlert }),
                        foreground,
                        sourceActivityAccent,
                        onWeatherClick = onWeatherClick,
                        decorated = false
                    )
                } else {
                    AgentMarkdownText(initialText, foreground, MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(visibleMessages, key = { it.id }) { message ->
            if (message.role == "user") {
                AgentUserMessage(message, dialogContext, foreground) {
                    onRecallUserMessage(message.id)
                }
            } else {
                AgentAssistantMessage(
                    message = message,
                    facts = facts,
                    confirmationSnapshots = controller.confirmationSnapshots,
                    actions = controller.actions,
                    config = config,
                    backdrop = backdrop,
                    foreground = foreground,
                    answerTextStyle = answerTextStyle,
                    compactConversation = compactConversation,
                    homePresentation = homePresentation,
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
            foreground = foreground,
            answerTextStyle = answerTextStyle,
            homePresentation = homePresentation,
            backdrop = backdrop,
            config = config,
            attachmentError = controller.attachmentError,
            quota = freeChatQuotaBucket,
            onOpenSettings = {
                onDismissAnimated { onAgentAction(agentSettingsPlan()) {} }
            }
        )
    }
}

/** Floating scroll-to-latest button and compact drag handle anchored to the conversation card. */
@Composable
internal fun BoxScope.DayAgentConversationAccessories(
    conversationListState: LazyListState,
    scope: CoroutineScope,
    composerBackdrop: Backdrop?,
    foreground: Color,
    inputInsets: FloatingInputInsets,
    homePresentation: Boolean,
    fullConversationLayout: Boolean,
    anchoredTabletConversation: Boolean,
    homeFullScreen: Boolean,
    homeHasReply: Boolean,
    closing: Boolean,
    homeInputHeight: Dp,
    homeHandleHeight: Dp,
    pendingCapsulesHeightPx: Int,
    homeResponseProgress: () -> Float,
    onExpandFullScreen: () -> Unit,
    onDismissAnimated: () -> Unit,
) {
    val density = LocalDensity.current
    if ((!homePresentation || fullConversationLayout) && conversationListState.canScrollForward) {
        val bottom = if (homePresentation) inputInsets.bottom + homeInputHeight + 16.dp
        else if (anchoredTabletConversation) 64.dp else 12.dp
        DialogLiquidButton(
            backdrop = composerBackdrop,
            label = "回到最新",
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = bottom + with(density) { pendingCapsulesHeightPx.toDp() }).size(44.dp),
            height = 44.dp,
            horizontalPadding = 0.dp,
            monochromeNeutral = true,
            onClick = { scope.launch { conversationListState.scrollToConversationEnd() } }
        ) {
            Icon(
                painterResource(R.drawable.ic_arrow_back),
                contentDescription = "回到最新",
                tint = foreground,
                modifier = Modifier.size(22.dp).rotate(-90f)
            )
        }
    }
    if (homePresentation && !homeFullScreen && homeHasReply) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(homeHandleHeight)
                .graphicsLayer {
                    alpha = homeResponseProgress().coerceIn(0f, 1f)
                }
                .semantics {
                    contentDescription = "下拉进入全屏，上滑关闭 AI 助理"
                    customActions = listOf(CustomAccessibilityAction("关闭 AI 助理") { onDismissAnimated(); true })
                }
                .pointerInput(homeHasReply, closing) {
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
