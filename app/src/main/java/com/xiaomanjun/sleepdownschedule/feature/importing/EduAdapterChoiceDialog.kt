package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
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
        title = "发现可用教务适配",
        message = "本机已有 ${choices.size} 个匹配当前教务的适配，可直接抓取且不消耗 AI 额度。",
        actions = listOf(
            LiquidAlertAction(label = "取消", style = LiquidAlertActionStyle.Cancel,
                onClick = onDismiss),
            LiquidAlertAction(label = "改用 AI 导入", style = LiquidAlertActionStyle.Secondary,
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
                        selected.isSelfUseAdapter() -> "本地 · 我的适配"
                        selected.isAiDockAdapter() -> "AI 生成适配" +
                            selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                        else -> "拾光适配资源" +
                            selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                    }
                    LiquidDialogChoiceCard(
                        title = selected.displayName,
                        selected = false,
                        config = config,
                        badgeText = if (selected.isAiDockAdapter()) "AI 生成" else null,
                        description = sourceLabel,
                        onClick = { onDismiss(); onSelect(selected) }
                    )
                }
            }
        },
        scrollableMessageContent = true
    )
}
