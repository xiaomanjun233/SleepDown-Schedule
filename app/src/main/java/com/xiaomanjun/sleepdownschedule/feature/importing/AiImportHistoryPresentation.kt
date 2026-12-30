package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionCheck
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsForwardIndicator
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AiImportHistoryRowContent(
    entry: AiImportHistoryEntry,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    checkedForDeletion: Boolean? = null,
    selectionEnabled: Boolean = true,
) {
    val locale = LocalConfiguration.current.locales[0]
    val (date, time) = remember(entry.createdAt, locale) {
        val created = Date(entry.createdAt)
        DateFormat.getDateInstance(DateFormat.SHORT, locale).format(created) to
            DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(created)
    }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(entry.title, color = textColor, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ImportHistoryChip(date, textColor, Icons.Outlined.DateRange)
                ImportHistoryChip(time, textColor, Icons.Outlined.Schedule)
                ImportHistoryChip(entry.sourceSummary.ifBlank { stringResource(R.string.import_history_default_source) }, textColor)
            }
        }
        if (checkedForDeletion == null) {
            SettingsForwardIndicator()
        } else {
            CardSelectionCheck(checkedForDeletion, selectionEnabled,
                dark = MaterialTheme.colorScheme.background.luminance() < .5f)
        }
    }
}

@Composable
private fun ImportHistoryChip(label: String, textColor: Color, icon: ImageVector? = null) {
    val foreground = textColor.copy(alpha = 0.78f)
    Row(
        modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
            RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(it, null, Modifier.size(13.dp), tint = foreground.copy(alpha = 0.68f)) }
        Text(
            label,
            color = foreground,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false))
        )
    }
}

internal fun historyConversationProgress(
    entry: AiImportHistoryEntry,
    draft: ImportDraft,
    resources: Resources? = null
): AiEduImportProgress {
    entry.context?.let { progress ->
        return progress.copy(
            awaitingConfirmation = false,
            confirmActionLabel = "",
            secondaryConfirmActionLabel = "",
            screenModeActionLabel = "",
            cancelActionLabel = "",
            finished = true,
            error = null
        )
    }
    val regularImport = draft.source == ImportDraftSource.STANDARD
    val formattedDate = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.createdAt))
    return AiEduImportProgress(
        routeLabel = entry.sourceSummary.ifBlank {
            resources?.getString(R.string.import_history_default_source) ?: "课表导入"
        },
        steps = listOf(
            resources?.getString(R.string.import_history_step_loaded) ?: "已读取导入记录",
            resources?.getString(R.string.import_history_step_restored) ?: "已恢复导入结果",
            resources?.getString(R.string.import_history_step_ready) ?: "本地校验通过，可继续修改"
        ),
        requestPreview = resources?.getString(R.string.import_history_record_time, formattedDate)
            ?: "记录时间：$formattedDate",
        pageText = if (regularImport) "" else buildString {
            if (entry.sourceSummary.isNotBlank()) appendLine(entry.sourceSummary)
            append(
                resources?.getString(
                    R.string.import_history_restored_summary,
                    draft.courses.size,
                    draft.periods.size,
                    draft.config.totalWeeks
                ) ?: "已恢复 ${draft.courses.size} 门课程、${draft.periods.size} 个节次、${draft.config.totalWeeks} 周配置。"
            )
        },
        userPrompt = if (regularImport) "" else entry.prompt.ifBlank {
            resources?.getString(R.string.import_history_default_prompt) ?: "帮我按规则导入这份课表"
        },
        attachmentTitle = if (regularImport) "" else entry.sourceSummary.ifBlank {
            resources?.getString(R.string.import_history_default_attachment) ?: "历史导入上下文"
        },
        requestSent = true,
        finished = true
    )
}
