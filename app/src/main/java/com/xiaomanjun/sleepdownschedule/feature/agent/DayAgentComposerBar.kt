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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePicker
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputCapsules
import com.xiaomanjun.sleepdownschedule.feature.conversation.ComposerFocus
import com.xiaomanjun.sleepdownschedule.feature.conversation.ConversationComposer
import kotlin.math.roundToInt

/** Visual styling shared across Day Agent conversation subcomponents. */
@Stable
internal data class DayAgentPageStyle(
    val config: ScheduleConfigEntity,
    val foreground: Color,
    val answerTextStyle: TextStyle,
    val backdrop: Backdrop?,
    val composerBackdrop: Backdrop?,
)

/** Computed layout dimensions shared between the Day Agent transcript and composer bar. */
@Stable
internal data class DayAgentPageLayout(
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val inputInsets: FloatingInputInsets,
    val topBarHeight: Dp,
    val inputHeight: Dp,
    val composerWidth: Dp,
    val pendingCapsulesHeightPx: Int,
)

@Composable
internal fun BoxScope.DayAgentComposerBar(
    controller: DayAgentConversationController,
    style: DayAgentPageStyle,
    geometry: DayAgentPageLayout,
    facts: DayAgentFacts,
    queuedInputs: List<AgentMailbox.Input<AgentTaskInput>>,
    sending: Boolean,
    composerFocus: ComposerFocus,
    runtimePickerState: AiRuntimePickerState,
    inputCapsuleBounds: Rect,
    onBoundsChanged: (Rect) -> Unit,
    onPendingHeightChanged: (Int) -> Unit,
    onHeightChanged: (Int) -> Unit,
    onPickImage: () -> Unit,
    onPickImportFile: () -> Unit,
    onSend: () -> Unit,
    onToggleSend: () -> Unit,
) {
    val strings = LocalContext.current.resources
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
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = geometry.inputInsets.bottom + 8.dp)
            .width(geometry.composerWidth)
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .onSizeChanged { onHeightChanged(it.height) },
        trailingTools = {
            AiRuntimePicker(
                state = runtimePickerState,
                config = style.config,
                backdrop = style.composerBackdrop,
                labelMaxWidth = 152.dp,
                embedded = true,
                foregroundOverride = style.foreground,
                onSettingsChanged = controller::updateAiSettings
            )
        },
    ) {
        AgentAttachmentPopup(
            show = controller.attachmentMenuExpanded,
            imagesEnabled = controller.attachmentUploadEnabled,
            filesEnabled = true,
            config = style.config,
            backdrop = style.composerBackdrop,
            foreground = style.foreground,
            onDismiss = { controller.attachmentMenuExpanded = false },
            onToggle = { controller.attachmentMenuExpanded = !controller.attachmentMenuExpanded },
            onImage = onPickImage,
            onFile = onPickImportFile
        )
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
            modifier = Modifier.fillMaxWidth()
                .onSizeChanged { onPendingHeightChanged(it.height) }
                .offset {
                    IntOffset(
                        0,
                        (inputCapsuleBounds.top - geometry.pendingCapsulesHeightPx - 6.dp.toPx())
                            .roundToInt().coerceAtLeast(0)
                    )
                }
        )
    }
}
