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
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.text.TextStyle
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
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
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

/** Visual styling and presentation mode shared across Day Agent conversation subcomponents. */
@Stable
internal data class DayAgentDialogStyle(
    val config: ScheduleConfigEntity,
    val foreground: Color,
    val answerTextStyle: TextStyle,
    val backdrop: Backdrop?,
    val composerBackdrop: Backdrop?,
    val agentInputBackdrop: Backdrop?,
    val homePresentation: Boolean,
    val compactHomeInput: Boolean,
    val fullConversationLayout: Boolean,
    val anchoredTabletConversation: Boolean,
    val homeFullScreen: Boolean,
    val homeHasReply: Boolean,
    val closing: Boolean,
)

/** Computed layout dimensions shared between the Day Agent transcript and composer bar. */
@Stable
internal data class DayAgentDialogGeometry(
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val inputInsets: FloatingInputInsets,
    val windowWidth: Dp,
    val answerWidth: Dp,
    val targetRect: Rect,
    val homeTopBarHeight: Dp,
    val homeInputHeight: Dp,
    val homeComposerWidth: Dp,
    val homeAnswerLimit: Dp,
    val homeHandleHeight: Dp,
    val pendingCapsulesHeightPx: Int,
)

/** Frame-read animation progress and live geometry providers for the Day Agent shell. */
@Stable
internal class DayAgentDialogMotion(
    val homeDropProgress: () -> Float,
    val fullDropProgress: () -> Float,
    val homeResponseProgress: () -> Float,
    val expansionProgress: () -> Float,
    val homeComposerTopPx: () -> Float,
    val conversationGeometry: () -> Rect,
)

/**
 * Renders the floating liquid-glass composer capsule and its queued-input / attachment chips
 * for both compact top-assistant and full-page Day Agent presentations.
 */
@Composable
internal fun BoxScope.DayAgentComposerBar(
    controller: DayAgentConversationController,
    style: DayAgentDialogStyle,
    geometry: DayAgentDialogGeometry,
    motion: DayAgentDialogMotion,
    facts: DayAgentFacts,
    messages: List<AgentMessageEntity>,
    queuedInputs: List<AgentMailbox.Input<AgentTaskInput>>,
    sending: Boolean,
    composerVisible: Boolean,
    focusRequester: FocusRequester,
    runtimePickerState: AiRuntimePickerState,
    homeInputInteraction: InteractiveHighlight,
    homeExpandGesture: Modifier,
    inputCapsuleBounds: Rect,
    textInputBounds: Rect,
    onBoundsChanged: (inputCapsule: Rect?, textInput: Rect?, pendingCapsulesHeight: Int?, composerTextHeight: Int?) -> Unit,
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
            backdrop = style.composerBackdrop,
            foreground = style.foreground,
            config = style.config,
            heightOverride = geometry.homeInputHeight.takeIf { style.homePresentation },
            expanded = false,
            sharedInteractiveHighlight = if (style.compactHomeInput) homeInputInteraction else null,
            surfaceVisibility = { if (style.homePresentation) motion.fullDropProgress().coerceIn(0f, 1f) else 1f },
            modifier = (if (style.homePresentation) {
                Modifier.width(geometry.homeComposerWidth).offset {
                    IntOffset(
                        ((geometry.windowWidth - geometry.homeComposerWidth).toPx() / 2f).roundToInt(),
                        motion.homeComposerTopPx().roundToInt()
                    )
                }.then(if (style.compactHomeInput && !style.homeHasReply) homeExpandGesture else Modifier).graphicsLayer {
                    alpha = ((motion.homeDropProgress() - 0.35f) / 0.55f).coerceIn(0f, 1f)
                    alpha *= 1f - motion.homeResponseProgress().coerceIn(0f, 1f) *
                        (1f - motion.fullDropProgress().coerceIn(0f, 1f))
                }.drawWithContent {
                    val frame = motion.conversationGeometry()
                    val left = (geometry.windowWidth.toPx() - geometry.homeComposerWidth.toPx()) / 2f
                    val top = motion.homeComposerTopPx()
                    // The already laid-out input is revealed with the same moving shell.
                    clipRect(frame.left - left, frame.top - top, frame.right - left, frame.bottom - top) {
                        this@drawWithContent.drawContent()
                    }
                }
            } else {
                Modifier
                    .align(
                        if (style.anchoredTabletConversation) Alignment.BottomStart
                        else Alignment.BottomCenter
                    )
                    .then(
                        if (style.anchoredTabletConversation) {
                            Modifier
                                .offset(x = with(density) { geometry.targetRect.left.toDp() })
                                .width(geometry.answerWidth)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .floatingInputPadding(geometry.inputInsets)
                    .padding(
                        horizontal = if (style.anchoredTabletConversation) 0.dp else 14.dp,
                        vertical = 10.dp
                    )
                    .graphicsLayer {
                        val p = motion.expansionProgress()
                        alpha = ((p - 0.12f) / 0.58f).coerceIn(0f, 1f)
                        val scale = 0.94f + 0.06f * p
                        scaleX = scale
                        scaleY = scale
                        translationY = 18.dp.toPx() * (1f - p)
                    }
            })
                .onGloballyPositioned { onBoundsChanged(it.boundsInRoot(), null, null, null) },
            shape = if (controller.imageAttachments.isEmpty()) {
                RoundedRectangle(cornerRadius = 28.dp, style = RoundedCornerStyle.Continuous)
            } else {
                RoundedRectangle(cornerRadius = 26.dp, style = RoundedCornerStyle.Continuous)
            },
            tokens = GlassTokens.dialog(intensity = 1f).copy(
                blur = 16.dp,
                surfaceAlpha = if (style.homePresentation) 0.22f else if (appUsesDarkTheme(style.config)) 0.08f else 0.14f,
                shadowAlpha = 0.06f
            ),
            baseSurfaceColorOverride = if (style.homePresentation) Color.Black else Color.White,
            interactionEnabledAt = { _: Size, localOffset: Offset ->
                val rootOffset = Offset(
                    x = inputCapsuleBounds.left + localOffset.x,
                    y = inputCapsuleBounds.top + localOffset.y
                )
                style.compactHomeInput || !textInputBounds.contains(rootOffset)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (style.compactHomeInput) 12.dp else 8.dp,
                        end = if (style.compactHomeInput) 4.dp else 8.dp
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!style.compactHomeInput && (controller.attachmentUploadEnabled || hasImportFileAction)) {
                        AgentAttachmentPopup(
                            show = controller.attachmentMenuExpanded,
                            imagesEnabled = controller.attachmentUploadEnabled,
                            filesEnabled = hasImportFileAction,
                            config = style.config,
                            backdrop = style.agentInputBackdrop,
                            foreground = style.foreground,
                            onDismiss = { controller.attachmentMenuExpanded = false },
                            onToggle = { controller.attachmentMenuExpanded = !controller.attachmentMenuExpanded },
                            onImage = onPickImage,
                            onFile = onPickImportFile
                        )
                    }
                    if (style.compactHomeInput && controller.homeResponseVisible) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                controller.homeSubmittedText,
                                color = style.foreground,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            val recallTargetId = messages.lastOrNull { it.role == "user" }?.id
                            AgentMessageActionBar(
                                copyText = controller.homeSubmittedText,
                                tint = style.foreground,
                                onRecall = recallTargetId?.let { id -> { onRecallUserMessage(id) } }
                            )
                        }
                    } else {
                        AgentComposerTextField(
                            inputState = controller.inputState,
                            focusRequester = focusRequester,
                            foreground = style.foreground,
                            onBoundsChanged = { onBoundsChanged(null, it, null, null) },
                            multiline = style.homePresentation,
                            onHeightChanged = { onBoundsChanged(null, null, null, it) },
                            onSend = onSend,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!style.compactHomeInput) {
                        AiRuntimePicker(
                            state = runtimePickerState,
                            config = style.config,
                            backdrop = style.agentInputBackdrop,
                            labelMaxWidth = 72.dp,
                            embedded = true,
                            foregroundOverride = style.foreground,
                            onSettingsChanged = controller::updateAiSettings
                        )
                    }
                    val showStop = sending && controller.inputState.value.isBlank() && controller.imageAttachments.isEmpty()
                    if (style.compactHomeInput) {
                        AgentCapsuleSendButton(
                            sending = showStop,
                            enabled = !controller.attachmentProcessing &&
                                (sending || controller.inputState.value.isNotBlank() || controller.imageAttachments.isNotEmpty()),
                            onClick = onToggleSend
                        )
                    } else {
                        AgentSendLiquidButton(
                            backdrop = style.agentInputBackdrop,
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
            config = style.config,
            backdrop = style.composerBackdrop,
            foreground = style.foreground,
            onEdit = controller::editQueuedInput,
            onRemove = controller::removeQueuedInput,
            onRemoveAttachment = { controller.imageAttachments = emptyList() },
            onGuide = { next -> controller.guideQueuedInput(facts, next.id) },
            modifier = (if (style.anchoredTabletConversation) Modifier.width(geometry.answerWidth) else Modifier.fillMaxWidth())
                .onSizeChanged { onBoundsChanged(null, null, it.height, null) }
                .offset {
                    IntOffset(
                        if (style.anchoredTabletConversation) geometry.targetRect.left.roundToInt() else 0,
                        (if (style.compactHomeInput) {
                            inputCapsuleBounds.bottom + 6.dp.toPx()
                        } else {
                            inputCapsuleBounds.top - geometry.pendingCapsulesHeightPx - 6.dp.toPx()
                        }).roundToInt().coerceAtLeast(0)
                    )
                }
                .graphicsLayer { alpha = ((motion.expansionProgress() - 0.6f) / 0.4f).coerceIn(0f, 1f) }
        )
    }
}
