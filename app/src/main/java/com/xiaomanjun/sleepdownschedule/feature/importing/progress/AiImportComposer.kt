package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.interaction.softBlurEnter
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePicker
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.conversation.ComposerFocus
import com.xiaomanjun.sleepdownschedule.feature.conversation.ConversationComposer

@Composable
internal fun AiEduConversationComposer(
    value: String,
    sending: Boolean,
    canInterrupt: Boolean,
    awaitingUserInput: Boolean,
    onStop: () -> Unit,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    runtimePickerState: AiRuntimePickerState,
    textColor: Color,
    attachmentVisible: Boolean,
    hasSupplementalFiles: Boolean,
    canSendWithoutText: Boolean,
    readingAttachment: Boolean,
    onAddAttachment: (() -> Unit)?,
    composerFocus: ComposerFocus,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    val showStop = sending && canInterrupt && value.isBlank() && !hasSupplementalFiles
    ConversationComposer(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(when {
            awaitingUserInput -> R.string.import_composer_hint_answer
            sending && canInterrupt -> R.string.import_composer_hint_queue
            attachmentVisible -> R.string.import_composer_hint_rules
            else -> R.string.import_composer_hint_revise
        }),
        composerFocus = composerFocus,
        foreground = textColor,
        backdrop = backdrop,
        config = config,
        showStop = showStop,
        actionEnabled = showStop || (!readingAttachment &&
            (value.isNotBlank() || hasSupplementalFiles || canSendWithoutText)),
        onSend = onSend,
        onAction = if (showStop) onStop else onSend,
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).softBlurEnter(),
        trailingTools = {
            AiRuntimePicker(
                state = runtimePickerState, config = config, backdrop = backdrop,
                labelMaxWidth = 152.dp, embedded = true, foregroundOverride = textColor
            )
        },
    ) {
        if (onAddAttachment != null) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onAddAttachment),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_add_course), stringResource(R.string.import_composer_add_attachment),
                    tint = textColor, modifier = Modifier.size(24.dp))
            }
        }
    }
}
