package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ui.layout.FloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.floatingInputPadding
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePicker
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentCapsuleSendButton
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentComposerTextField
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputCapsules
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputLiquidCapsule
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentSendLiquidButton
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import kotlin.math.roundToInt

/**
 * Renders the floating liquid-glass composer capsule and its queued-input / attachment chips
 * for both compact top-assistant and full-page Day Agent presentations.
 */
@Composable
internal fun BoxScope.DayAgentComposerBar(
    controller: DayAgentConversationController,
    config: ScheduleConfigEntity,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    queuedInputs: List<AgentMailbox.Input<AgentTaskInput>>,
    sending: Boolean,
    composerVisible: Boolean,
    homePresentation: Boolean,
    compactHomeInput: Boolean,
    anchoredTabletConversation: Boolean,
    homeHasReply: Boolean,
    composerBackdrop: Backdrop?,
    agentInputBackdrop: Backdrop?,
    foreground: Color,
    homeInputHeight: Dp,
    homeComposerWidth: Dp,
    windowWidth: Dp,
    answerWidth: Dp,
    targetRect: Rect,
    inputInsets: FloatingInputInsets,
    focusRequester: FocusRequester,
    runtimePickerState: AiRuntimePickerState,
    homeInputInteraction: InteractiveHighlight,
    homeExpandGesture: Modifier,
    inputCapsuleBounds: Rect,
    onInputCapsuleBoundsChanged: (Rect) -> Unit,
    textInputBounds: Rect,
    onTextInputBoundsChanged: (Rect) -> Unit,
    pendingCapsulesHeightPx: Int,
    onPendingCapsulesHeightChanged: (Int) -> Unit,
    onComposerTextHeightChanged: (Int) -> Unit,
    homeDropProgress: () -> Float,
    fullDropProgress: () -> Float,
    homeResponseProgress: () -> Float,
    expansionProgress: () -> Float,
    homeComposerTopPx: () -> Float,
    conversationGeometry: () -> Rect,
    hasImportFileAction: Boolean,
    onPickImage: () -> Unit,
    onPickImportFile: () -> Unit,
    onSend: () -> Unit,
    onToggleSend: () -> Unit,
    onRecallUserMessage: (Long) -> Unit,
) {
    val density = LocalDensity.current
    if (composerVisible) {
        AgentInputLiquidCapsule(
            backdrop = composerBackdrop,
            foreground = foreground,
            config = config,
            heightOverride = homeInputHeight.takeIf { homePresentation },
            expanded = false,
            sharedInteractiveHighlight = if (compactHomeInput) homeInputInteraction else null,
            surfaceVisibility = { if (homePresentation) fullDropProgress().coerceIn(0f, 1f) else 1f },
            modifier = (if (homePresentation) {
                Modifier.width(homeComposerWidth).offset {
                    IntOffset(
                        ((windowWidth - homeComposerWidth).toPx() / 2f).roundToInt(),
                        homeComposerTopPx().roundToInt()
                    )
                }.then(if (compactHomeInput && !homeHasReply) homeExpandGesture else Modifier).graphicsLayer {
                    alpha = ((homeDropProgress() - 0.35f) / 0.55f).coerceIn(0f, 1f)
                    alpha *= 1f - homeResponseProgress().coerceIn(0f, 1f) *
                        (1f - fullDropProgress().coerceIn(0f, 1f))
                }.drawWithContent {
                    val frame = conversationGeometry()
                    val left = (windowWidth.toPx() - homeComposerWidth.toPx()) / 2f
                    val top = homeComposerTopPx()
                    // The already laid-out input is revealed with the same moving shell.
                    clipRect(frame.left - left, frame.top - top, frame.right - left, frame.bottom - top) {
                        this@drawWithContent.drawContent()
                    }
                }
            } else {
                Modifier
                    .align(
                        if (anchoredTabletConversation) Alignment.BottomStart
                        else Alignment.BottomCenter
                    )
                    .then(
                        if (anchoredTabletConversation) {
                            Modifier
                                .offset(x = with(density) { targetRect.left.toDp() })
                                .width(answerWidth)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .floatingInputPadding(inputInsets)
                    .padding(
                        horizontal = if (anchoredTabletConversation) 0.dp else 14.dp,
                        vertical = 10.dp
                    )
                    .graphicsLayer {
                        val p = expansionProgress()
                        alpha = ((p - 0.12f) / 0.58f).coerceIn(0f, 1f)
                        val scale = 0.94f + 0.06f * p
                        scaleX = scale
                        scaleY = scale
                        translationY = 18.dp.toPx() * (1f - p)
                    }
            })
                .onGloballyPositioned { onInputCapsuleBoundsChanged(it.boundsInRoot()) },
            shape = if (controller.imageAttachments.isEmpty()) {
                RoundedRectangle(cornerRadius = 28.dp, style = RoundedCornerStyle.Continuous)
            } else {
                RoundedRectangle(cornerRadius = 26.dp, style = RoundedCornerStyle.Continuous)
            },
            tokens = GlassTokens.dialog(intensity = 1f).copy(
                blur = 16.dp,
                surfaceAlpha = if (homePresentation) 0.22f else if (appUsesDarkTheme(config)) 0.08f else 0.14f,
                shadowAlpha = 0.06f
            ),
            baseSurfaceColorOverride = if (homePresentation) Color.Black else Color.White,
            interactionEnabledAt = { _: Size, localOffset: Offset ->
                val rootOffset = Offset(
                    x = inputCapsuleBounds.left + localOffset.x,
                    y = inputCapsuleBounds.top + localOffset.y
                )
                compactHomeInput || !textInputBounds.contains(rootOffset)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (compactHomeInput) 12.dp else 8.dp,
                        end = if (compactHomeInput) 4.dp else 8.dp
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!compactHomeInput && (controller.attachmentUploadEnabled || hasImportFileAction)) {
                        AgentAttachmentPopup(
                            show = controller.attachmentMenuExpanded,
                            imagesEnabled = controller.attachmentUploadEnabled,
                            filesEnabled = hasImportFileAction,
                            config = config,
                            backdrop = agentInputBackdrop,
                            foreground = foreground,
                            onDismiss = { controller.attachmentMenuExpanded = false },
                            onToggle = { controller.attachmentMenuExpanded = !controller.attachmentMenuExpanded },
                            onImage = onPickImage,
                            onFile = onPickImportFile
                        )
                    }
                    if (compactHomeInput && controller.homeResponseVisible) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                controller.homeSubmittedText,
                                color = foreground,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            val recallTargetId = messages.lastOrNull { it.role == "user" }?.id
                            AgentMessageActionBar(
                                copyText = controller.homeSubmittedText,
                                tint = foreground,
                                onRecall = recallTargetId?.let { id -> { onRecallUserMessage(id) } }
                            )
                        }
                    } else {
                        AgentComposerTextField(
                            inputState = controller.inputState,
                            focusRequester = focusRequester,
                            foreground = foreground,
                            onBoundsChanged = onTextInputBoundsChanged,
                            multiline = homePresentation,
                            onHeightChanged = onComposerTextHeightChanged,
                            onSend = onSend,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!compactHomeInput) {
                        AiRuntimePicker(
                            state = runtimePickerState,
                            config = config,
                            backdrop = agentInputBackdrop,
                            labelMaxWidth = 72.dp,
                            embedded = true,
                            foregroundOverride = foreground,
                            onSettingsChanged = controller::updateAiSettings
                        )
                    }
                    val showStop = sending && controller.inputState.value.isBlank() && controller.imageAttachments.isEmpty()
                    if (compactHomeInput) {
                        AgentCapsuleSendButton(
                            sending = showStop,
                            enabled = !controller.attachmentProcessing &&
                                (sending || controller.inputState.value.isNotBlank() || controller.imageAttachments.isNotEmpty()),
                            onClick = onToggleSend
                        )
                    } else {
                        AgentSendLiquidButton(
                            backdrop = agentInputBackdrop,
                            sending = showStop,
                            onClick = onToggleSend
                        )
                    }
                }
            }
        }
    }
    if (composerVisible && inputCapsuleBounds.height > 0f) {
        AgentInputCapsules(
            inputs = queuedInputs,
            attachment = when {
                controller.attachmentProcessing -> "正在处理图片…"
                controller.imageAttachments.isNotEmpty() ->
                    if (controller.imageAttachments.size == 1) {
                        "图片 · ${controller.imageAttachments.single().sourceName}"
                    } else {
                        "${controller.imageAttachments.size} 张图片"
                    }
                else -> null
            },
            config = config,
            backdrop = composerBackdrop,
            foreground = foreground,
            onEdit = controller::editQueuedInput,
            onRemove = controller::removeQueuedInput,
            onRemoveAttachment = { controller.imageAttachments = emptyList() },
            onGuide = { next -> controller.guideQueuedInput(facts, next.id) },
            modifier = (if (anchoredTabletConversation) Modifier.width(answerWidth) else Modifier.fillMaxWidth())
                .onSizeChanged { onPendingCapsulesHeightChanged(it.height) }
                .offset {
                    IntOffset(
                        if (anchoredTabletConversation) targetRect.left.roundToInt() else 0,
                        (if (compactHomeInput) {
                            inputCapsuleBounds.bottom + 6.dp.toPx()
                        } else {
                            inputCapsuleBounds.top - pendingCapsulesHeightPx - 6.dp.toPx()
                        }).roundToInt().coerceAtLeast(0)
                    )
                }
                .graphicsLayer { alpha = ((expansionProgress() - 0.6f) / 0.4f).coerceIn(0f, 1f) }
        )
    }
}
