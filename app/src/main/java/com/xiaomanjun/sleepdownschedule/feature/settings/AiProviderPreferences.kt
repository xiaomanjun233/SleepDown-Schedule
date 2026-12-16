package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import kotlin.math.max

@Composable
internal fun AiCompatibleModelsEditor(
    config: ScheduleConfigEntity,
    value: String,
    onValueChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        com.itos.coui.text.Text(text = "兼容站模型列表", kind = com.itos.coui.text.CouiTextKind.ItemTitle)
        com.itos.coui.text.Text(
            text = "每行一个模型 ID，第一项用于新建接口的默认模型。",
            kind = com.itos.coui.text.CouiTextKind.ItemSummary,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DialogCapsuleField(
            value = value,
            onValueChange = onValueChange,
            placeholder = "模型 ID",
            config = config,
            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
            minLines = 4,
        )
    }
}

@Composable
internal fun AiProviderPickerRow(
    presets: List<AiProviderProfile>,
    selectedProviderId: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (String) -> Unit,
    onAddCustomProvider: () -> Unit
) {
    val selectedIndex = presets.indexOfFirst { it.id == selectedProviderId }.coerceAtLeast(0)
    SleepDownLiquidDropdownPreference(
        items = presets.map { it.displayName } + "新增自定义接口",
        selectedIndex = selectedIndex,
        title = "服务商",
        summary = "选择 AI 对话与课表导入所使用的服务",
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        onSelectedIndexChange = { index ->
            if (index == presets.size) {
                onAddCustomProvider()
            } else {
                presets.getOrNull(index)?.let { onSelected(it.id) }
            }
        }
    )
}

internal fun quotaRingCenterLabel(bucket: FreeAiQuotaBucket?, refreshing: Boolean): String = when {
    bucket == null -> if (refreshing) "…" else "--"
    bucket.isUnlimited -> "∞"
    bucket.isPaused -> "0"
    bucket.remaining != null -> bucket.remaining.toString()
    else -> bucket.limit.toString()
}

internal fun quotaRingSubtitle(
    bucket: FreeAiQuotaBucket?,
    refreshing: Boolean,
    syncError: String? = null
): String = when {
    !syncError.isNullOrBlank() -> "同步失败：$syncError"
    bucket == null -> if (refreshing) "正在同步今日额度…" else "每日 00:00（北京时间）自动重置"
    bucket.isUnlimited -> "不限次数"
    bucket.isPaused -> "暂未开放（0 次/日）"
    bucket.used != null -> "已用 ${bucket.used} / ${bucket.limit} 次 · 00:00 重置"
    else -> "每日限 ${bucket.limit} 次 · 00:00 重置"
}
