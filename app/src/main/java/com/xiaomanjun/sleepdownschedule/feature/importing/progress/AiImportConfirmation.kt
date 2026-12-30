package com.xiaomanjun.sleepdownschedule.feature.importing.progress
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import androidx.compose.ui.Alignment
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.text.*
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedCoursesForPreview
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.importing.ImportPreviewCourseCard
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
        if (turn.status != "已完成") {
            val isStoppedWaiting = turn.status == "已停止，等待补充"
            Text(
                if (isStoppedWaiting) stringResource(R.string.import_turn_stopped_waiting) else turn.status,
                color = if (isStoppedWaiting) LocalAiImportTextColors.current.secondary else MaterialTheme.colorScheme.error,
                style = AiImportTextStyles.Secondary
            )
        }
        if (turn.assistantMessage.isNotBlank()) {
            AgentMarkdownText(turn.assistantMessage, textColor, AiImportTextStyles.Body)
            AgentMessageActionBar(
                copyText = turn.assistantMessage,
                tint = textColor,
                modifier = Modifier.align(Alignment.End)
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
) {
    val hasCapturedText = progress.hasReadablePageText ?: progress.pageText.isNotBlank()
    val hasCapturedVisual = progress.screenshotPreviews.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            progress.confirmationTitle.ifBlank { stringResource(R.string.import_confirm_send_title) },
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            progress.confirmationMessage.ifBlank {
                when {
                    hasCapturedVisual -> stringResource(R.string.import_confirm_send_visual)
                    hasCapturedText -> stringResource(R.string.import_confirm_send_text)
                    else -> stringResource(R.string.import_confirm_send_material)
                }
            },
            style = MaterialTheme.typography.bodyMedium
        )
        LiquidAlertActions(
            listOf(
                LiquidAlertAction(progress.confirmActionLabel.ifBlank { stringResource(R.string.import_confirm_send_action) }, LiquidAlertActionStyle.Primary) {
                    AiEduImportProgressSession.confirmWithPrompt(progress.taskId)
                },
                LiquidAlertAction(progress.cancelActionLabel.ifBlank { stringResource(R.string.action_cancel) }, LiquidAlertActionStyle.Cancel) {
                    AiEduImportProgressSession.cancel(progress.taskId)
                }
            ), backdrop, config
        )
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
    onSaveScript: (() -> Unit)? = null,
    showScriptHint: Boolean = onSaveScript != null
) {
    val resources = LocalContext.current.resources
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.import_preview_title),
            color = textColor,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(R.string.import_preview_summary_compact, draft.courses.size, draft.config.totalWeeks, draft.periods.size),
            color = LocalAiImportTextColors.current.muted,
            style = AiImportTextStyles.Caption
        )
        remember(draft) { draft.resolvedCoursesForPreview() }.forEach { course ->
            ImportPreviewCourseCard(course, draft.periods, draft.config)
        }
        remember(draft, resources) { importConflictNotice(draft, resources) }?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (showScriptHint) {
            Text(
                stringResource(
                    when {
                        !scriptUsesManagedFreeAi -> R.string.import_script_hint_own_api
                        autoUploadEduAdapter -> R.string.import_script_hint_auto_upload
                        else -> R.string.import_script_hint_free_blocked
                    }
                ),
                color = LocalAiImportTextColors.current.muted,
                style = AiImportTextStyles.Caption
            )
        }
        LiquidAlertActions(
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.import_create_new), LiquidAlertActionStyle.Primary, onClick = onCreateNew),
                LiquidAlertAction(stringResource(R.string.import_overwrite_current), LiquidAlertActionStyle.Destructive, onClick = onOverwrite)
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
