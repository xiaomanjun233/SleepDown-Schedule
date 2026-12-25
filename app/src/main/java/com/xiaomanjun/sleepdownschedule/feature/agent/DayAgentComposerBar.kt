package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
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
    val fullPageStyle: Boolean,
    val anchoredTabletConversation: Boolean,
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
    val fullPageTopBarHeight: Dp,
    val fullPageInputHeight: Dp,
    val fullPageComposerWidth: Dp,
    val pendingCapsulesHeightPx: Int,
)

/** Frame-read animation progress and live geometry providers for the Day Agent shell. */
@Stable
internal class DayAgentDialogMotion(
    val expansionProgress: () -> Float,
    val fullPageComposerTopPx: () -> Float,
)

/**
 * Renders the floating liquid-glass composer capsule and its queued-input / attachment chips
 * for Today View card and Campus Life full-page Day Agent presentations.
 */
@Composable
internal fun BoxScope.DayAgentComposerBar(
    controller: DayAgentConversationController,
    style: DayAgentDialogStyle,
    geometry: DayAgentDialogGeometry,
    motion: DayAgentDialogMotion,
    facts: DayAgentFacts,
    queuedInputs: List<AgentMailbox.Input<AgentTaskInput>>,
    sending: Boolean,
    composerFocus: ComposerFocus,
    runtimePickerState: AiRuntimePickerState,
    inputCapsuleBounds: Rect,
    onBoundsChanged: (Rect) -> Unit,
    onPendingHeightChanged: (Int) -> Unit,
    onHeightChanged: (Int) -> Unit,
    hasImportFileAction: Boolean,
    onPickImage: () -> Unit,
    onPickImportFile: () -> Unit,
    onSend: () -> Unit,
    onToggleSend: () -> Unit,
) {
    val strings = LocalContext.current.resources
    val density = LocalDensity.current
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
        showStop = sending && input.isBlank() && !hasImages,
        actionEnabled = !controller.attachmentProcessing && (sending || input.isNotBlank() || hasImages),
        onSend = onSend,
        onAction = onToggleSend,
        modifier = (if (style.fullPageStyle) {
            Modifier.width(geometry.fullPageComposerWidth).offset {
                IntOffset(
                    ((geometry.windowWidth - geometry.fullPageComposerWidth).toPx() / 2f).roundToInt(),
                    motion.fullPageComposerTopPx().roundToInt()
                )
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
    if (inputCapsuleBounds.height > 0f) {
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
                        (inputCapsuleBounds.top - geometry.pendingCapsulesHeightPx - 6.dp.toPx())
                            .roundToInt().coerceAtLeast(0)
                    )
                }
                .graphicsLayer { alpha = ((motion.expansionProgress() - 0.6f) / 0.4f).coerceIn(0f, 1f) }
        )
    }
}
