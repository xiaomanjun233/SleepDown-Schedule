package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogChoiceCard

@Composable
internal fun EduAdapterChoiceDialog(
    choices: List<EduAdapter>,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onUseAi: () -> Unit,
    onSelect: (EduAdapter) -> Unit
) {
    LiquidAlertDialog(
        title = stringResource(R.string.import_adapter_choice_title),
        message = stringResource(R.string.import_adapter_choice_message, choices.size),
        actions = listOf(
            LiquidAlertAction(label = stringResource(R.string.action_cancel), style = LiquidAlertActionStyle.Cancel,
                onClick = onDismiss),
            LiquidAlertAction(label = stringResource(R.string.import_adapter_use_ai), style = LiquidAlertActionStyle.Secondary,
                onClick = {
                    onDismiss()
                    onUseAi()
                })
        ),
        config = config,
        onDismissRequest = onDismiss,
        messageContent = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                choices.forEach { selected ->
                    val sourceLabel = when {
                        selected.isSelfUseAdapter() -> stringResource(R.string.import_adapter_source_local)
                        selected.isAiGeneratedAdapter() -> stringResource(R.string.import_adapter_source_ai) +
                            selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                        selected.isAiDockAdapter() -> stringResource(R.string.import_adapter_source_community) +
                            selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                        else -> stringResource(R.string.import_adapter_source_shiguang) +
                            selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                    }
                    LiquidDialogChoiceCard(
                        title = selected.displayName,
                        selected = false,
                        config = config,
                        badgeText = if (selected.isAiGeneratedAdapter()) stringResource(R.string.import_badge_ai_generated) else null,
                        description = sourceLabel,
                        onClick = { onDismiss(); onSelect(selected) }
                    )
                }
            }
        },
        scrollableMessageContent = true
    )
}
