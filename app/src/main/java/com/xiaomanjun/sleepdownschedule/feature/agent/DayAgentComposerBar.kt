package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ui.layout.FloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.floatingInputPadding
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePicker
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputCapsules
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.conversation.ComposerFocus
import com.xiaomanjun.sleepdownschedule.feature.conversation.ConversationComposer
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
    val composerOverlap: Dp,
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
    composerFocus: ComposerFocus,
    runtimePickerState: AiRuntimePickerState,
    homeInputInteraction: InteractiveHighlight,
    homeExpandGesture: Modifier,
    inputCapsuleBounds: Rect,
    onBoundsChanged: (Rect) -> Unit,
    onPendingHeightChanged: (Int) -> Unit,
    onHeightChanged: (Int) -> Unit,
    hasImportFileAction: Boolean,
    onPickImage: () -> Unit,
    onPickImportFile: () -> Unit,
    onSend: () -> Unit,
    onToggleSend: () -> Unit,
    onRecallUserMessage: (Long) -> Unit,
) {
    val strings = LocalContext.current.resources
    val density = LocalDensity.current
    if (composerVisible) {
        val input = controller.inputState.value
        val hasImages = controller.imageAttachments.isNotEmpty()
        ConversationComposer(
            value = input,
            onValueChange = { controller.inputState.value = it },
            placeholder = strings.getString(R.string.home_prompt),
            composerFocus = composerFocus,
            foreground = style.foreground,
            backdrop = style.composerBackdrop,
            config = style.config,
            compact = style.compactHomeInput,
            showStop = sending && input.isBlank() && !hasImages,
            actionEnabled = !controller.attachmentProcessing && (sending || input.isNotBlank() || hasImages),
            onSend = onSend,
            onAction = onToggleSend,
            sharedHighlight = homeInputInteraction.takeIf { style.compactHomeInput },
            surfaceVisibility = { if (style.homePresentation) motion.fullDropProgress().coerceIn(0f, 1f) else 1f },
            submittedContent = if (style.compactHomeInput && controller.homeResponseVisible) {
                {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(controller.homeSubmittedText, color = style.foreground,
                            style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        val recallTargetId = messages.lastOrNull { it.role == "user" }?.id
                        AgentMessageActionBar(
                            copyText = controller.homeSubmittedText,
                            tint = style.foreground,
                            onRecall = recallTargetId?.let { id -> { onRecallUserMessage(id) } }
                        )
                    }
                }
            } else null,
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
                .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
                .onSizeChanged { onHeightChanged(it.height) },
            trailingTools = {
                AiRuntimePicker(
                    state = runtimePickerState,
                    config = style.config,
                    backdrop = style.agentInputBackdrop,
                    labelMaxWidth = 152.dp,
                    embedded = true,
                    foregroundOverride = style.foreground,
                    onSettingsChanged = controller::updateAiSettings
                )
            },
        ) {
            if (controller.attachmentUploadEnabled || hasImportFileAction) {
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
        }
    }
    if (composerVisible && inputCapsuleBounds.height > 0f) {
        AgentInputCapsules(
            inputs = queuedInputs,
            attachment = when {
                controller.attachmentProcessing -> strings.getString(R.string.assistant_processing_image)
                controller.imageAttachments.isNotEmpty() ->
                    if (controller.imageAttachments.size == 1) {
                        strings.getString(R.string.assistant_image, controller.imageAttachments.single().sourceName)
                    } else {
                        strings.getString(R.string.assistant_images, controller.imageAttachments.size)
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
                .onSizeChanged { onPendingHeightChanged(it.height) }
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
