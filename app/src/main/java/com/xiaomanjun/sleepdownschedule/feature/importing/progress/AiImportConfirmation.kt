package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.text.*
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedCoursesForPreview
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.importing.ImportPreviewCourseCard
import com.xiaomanjun.sleepdownschedule.feature.importing.history.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActions

@Composable
internal fun AiEduConversationTurnReply(
    turn: AiEduImportConversationTurn,
    textColor: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AiImportLegacyProgress(turn.activityReports, turn.reasoningOutput)
        if (turn.status != "已完成") Text(turn.status,
            color = if (turn.status == "已停止，等待补充") LocalAiImportTextColors.current.secondary else MaterialTheme.colorScheme.error,
            style = AiImportTextStyles.Secondary)
        if (turn.assistantMessage.isNotBlank()) {
            AgentMarkdownText(turn.assistantMessage, textColor, AiImportTextStyles.Body)
            AgentMessageActionBar(
                copyText = turn.assistantMessage,
                tint = textColor,
                alignEnd = false
            )
        }
    }
}

@Composable
internal fun AiEduCaptureConfirmation(
    progress: AiEduImportProgress,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    textColor: Color,
    onScreenModeRequested: () -> Unit
) {
    val hasVisualCaptureAction = progress.screenModeActionLabel.isNotBlank()
    val hasCapturedText = progress.hasReadablePageText ?: progress.pageText.isNotBlank()
    val hasCapturedVisual = progress.screenshotPreviews.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            progress.confirmationTitle.ifBlank {
                if (hasCapturedText || hasCapturedVisual) "确认发送课表资料" else "未能可靠读取课表文字"
            },
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            progress.confirmationMessage.ifBlank { if (hasCapturedVisual) {
                "已生成高清分页截图，请核对上方附件。截图将按顺序发送，重叠区域仅用于对齐校验，不会重复导入课程。"
            } else if (!hasCapturedText && hasVisualCaptureAction) {
                "该页面可能包含图片或无法直接提取文字，可进入高清识屏按页截取清晰视图，确认后发送给 AI 识别。"
            } else if (hasCapturedText && hasVisualCaptureAction) {
                "已提取页面文字；若页面包含图片或复杂排版，也可改用高清识屏截取清晰视图。"
            } else if (hasCapturedText) {
                "已提取页面文字。如需识别图片或复杂排版，请先切换支持识图的模型再使用高清识屏。"
            } else {
                "当前模型不支持图片识别，请切换支持识图的模型，或返回可提取文字的课表页面。"
            } },
            color = LocalAiImportTextColors.current.secondary,
            style = MaterialTheme.typography.bodyMedium
        )
        val actions = if (!hasCapturedText && !hasCapturedVisual && hasVisualCaptureAction) {
            listOfNotNull(
                LiquidAlertAction(
                    progress.screenModeActionLabel.ifBlank { "进入高清识屏" },
                    LiquidAlertActionStyle.Primary,
                    onClick = onScreenModeRequested
                ),
                progress.confirmActionLabel.takeIf { it.isNotBlank() }?.let { label ->
                    LiquidAlertAction(
                        label,
                        LiquidAlertActionStyle.Secondary,
                        onClick = AiEduImportProgressSession::confirm
                    )
                },
                LiquidAlertAction(
                    progress.cancelActionLabel.ifBlank { "返回重抓" },
                    LiquidAlertActionStyle.Cancel,
                    onClick = AiEduImportProgressSession::cancel
                )
            )
        } else {
            listOfNotNull(
                progress.confirmActionLabel.takeIf { it.isNotBlank() }?.let { label ->
                    LiquidAlertAction(
                        label,
                        LiquidAlertActionStyle.Primary,
                        onClick = AiEduImportProgressSession::confirm
                    )
                },
                progress.screenModeActionLabel.takeIf { it.isNotBlank() }?.let { label ->
                    LiquidAlertAction(
                        label,
                        LiquidAlertActionStyle.Secondary,
                        onClick = onScreenModeRequested
                    )
                },
                progress.secondaryConfirmActionLabel
                    .takeIf { progress.screenModeActionLabel.isBlank() && it.isNotBlank() }
                    ?.let { label ->
                        LiquidAlertAction(
                            label,
                            LiquidAlertActionStyle.Secondary,
                            onClick = AiEduImportProgressSession::secondaryConfirm
                        )
                    },
                LiquidAlertAction(
                    progress.cancelActionLabel.ifBlank { "返回重抓" },
                    LiquidAlertActionStyle.Cancel,
                    onClick = AiEduImportProgressSession::cancel
                )
            )
        }.take(3)
        if (actions.isNotEmpty()) {
            LiquidAlertActions(actions, backdrop, config)
        }
    }
}

@Composable
internal fun AiEduInlineImportPreview(
    draft: ImportDraft,
    textColor: Color,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    onCreateNew: () -> Unit,
    onOverwrite: () -> Unit,
    scriptSaveLabel: String? = null,
    autoUploadEduAdapter: Boolean = true,
    scriptUsesManagedFreeAi: Boolean = true,
    onSaveScript: (() -> Unit)? = null
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "导入预览",
            color = textColor,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "${draft.courses.size} 门课程 · ${draft.config.totalWeeks} 周 · ${draft.periods.size} 个节次",
            color = LocalAiImportTextColors.current.muted,
            style = AiImportTextStyles.Caption
        )
        remember(draft) { draft.resolvedCoursesForPreview() }.forEach { course ->
            ImportPreviewCourseCard(course, draft.periods, draft.config)
        }
        remember(draft) { importConflictNotice(draft) }?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (onSaveScript != null) {
            Text(
                when {
                    !scriptUsesManagedFreeAi -> "使用自有接口导入时，保存课表后会询问是否保存本地或上传脚本。"
                    autoUploadEduAdapter -> "导入成功后，脚本会保存到我的适配并上传。"
                    else -> "已关闭自动上传适配器，当前无法使用免费额度。"
                },
                color = LocalAiImportTextColors.current.muted,
                style = AiImportTextStyles.Caption
            )
        }
        LiquidAlertActions(
            actions = listOf(
                LiquidAlertAction("创建新课表", LiquidAlertActionStyle.Primary, onClick = onCreateNew),
                LiquidAlertAction("覆盖当前课表", LiquidAlertActionStyle.Destructive, onClick = onOverwrite)
            ),
            backdrop = backdrop,
            config = config
        )
        if (scriptSaveLabel != null) LiquidAlertActions(
            actions = listOf(LiquidAlertAction(scriptSaveLabel, LiquidAlertActionStyle.Secondary,
                enabled = onSaveScript != null, onClick = { onSaveScript?.invoke() })),
            backdrop = backdrop, config = config
        )
    }
}
