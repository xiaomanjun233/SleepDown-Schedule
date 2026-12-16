package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.softBlurEnter
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.core.ui.text.*
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputLiquidCapsule
import com.xiaomanjun.sleepdownschedule.feature.importing.history.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePicker
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState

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
    onAddAttachment: (() -> Unit)?,
    focusRequester: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    val showStop = sending && canInterrupt && value.isBlank() && !hasSupplementalFiles
    AgentInputLiquidCapsule(
        backdrop = backdrop,
        config = config,
        foreground = textColor,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp).softBlurEnter(),
        shape = Capsule(),
        expanded = false,
        heightOverride = 56.dp,
        wrapContentHeight = true,
        tokens = GlassTokens.dialog().copy(surfaceAlpha = if (glassUsesLightStyle(config)) 0.14f else 0.08f),
        baseSurfaceColorOverride = Color.White,
        interactionEnabledAt = { _, _ -> true }
    ) {
        Column(
            Modifier
                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onAddAttachment != null) {
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onAddAttachment),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_add_course), "添加附件", tint = textColor, modifier = Modifier.size(24.dp))
                    }
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester).padding(horizontal = 10.dp),
                    textStyle = AiImportTextStyles.Input.copy(color = textColor),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    maxLines = 4,
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isBlank()) {
                                AutoFitSingleLineText(
                                    text = if (awaitingUserInput) {
                                        "回答问题，或补充导入要求…"
                                    } else if (sending && canInterrupt) {
                                        "发送补充要求，加入待处理消息…"
                                    } else if (attachmentVisible) {
                                        "帮我按规则导入…"
                                    } else {
                                        "告诉 AI 哪里需要修改…"
                                    },
                                    color = LocalAiImportTextColors.current.muted,
                                    style = AiImportTextStyles.Input
                                )
                            }
                            inner()
                        }
                    }
                )
                AiRuntimePicker(
                    state = runtimePickerState,
                    config = config,
                    backdrop = backdrop,
                    foregroundOverride = textColor
                )
                if (backdrop != null) {
                    LiquidButton(
                        onClick = { if (showStop) onStop() else onSend() },
                        backdrop = backdrop,
                        modifier = Modifier.size(40.dp),
                        height = 40.dp,
                        surfaceColor = controlAccentColor(Color(0xFF0A84FF)).copy(alpha = 0.88f),
                        tint = controlAccentColor(Color(0xFF0A84FF)),
                        contentPadding = PaddingValues(0.dp),
                        blurRadius = 4.dp,
                        lensHeight = 14.dp,
                        lensAmount = 18.dp,
                        chromaticAberration = false
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (showStop) "■" else "↑", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(controlAccentColor(Color(0xFF0A84FF))).clickable {
                            if (showStop) onStop() else onSend()
                        },
                        contentAlignment = Alignment.Center
                    ) { Text(if (showStop) "■" else "↑", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
