package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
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
        com.itos.coui.text.Text(text = stringResource(R.string.settings_detail_compat_models), kind = com.itos.coui.text.CouiTextKind.ItemTitle)
        com.itos.coui.text.Text(
            text = stringResource(R.string.settings_detail_compat_models_summary),
            kind = com.itos.coui.text.CouiTextKind.ItemSummary,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DialogCapsuleField(
            value = value,
            onValueChange = onValueChange,
            placeholder = stringResource(R.string.settings_detail_model_id),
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
        items = presets.map { it.displayName } + stringResource(R.string.settings_detail_add_custom_provider),
        selectedIndex = selectedIndex,
        title = stringResource(R.string.settings_detail_provider),
        summary = stringResource(R.string.settings_detail_provider_summary),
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
    syncError: String? = null,
    resources: Resources? = null
): String = when {
    !syncError.isNullOrBlank() -> resources?.getString(R.string.settings_detail_quota_sync_failed, syncError) ?: "同步失败：$syncError"
    bucket == null -> if (refreshing) {
        resources?.getString(R.string.settings_detail_quota_syncing) ?: "正在同步今日额度…"
    } else {
        resources?.getString(R.string.settings_detail_quota_reset_hint) ?: "每日 00:00（北京时间）自动重置"
    }
    bucket.isUnlimited -> resources?.getString(R.string.settings_detail_quota_unlimited) ?: "不限次数"
    bucket.isPaused -> resources?.getString(R.string.settings_detail_quota_paused) ?: "暂未开放（0 次/日）"
    bucket.used != null -> resources?.getString(R.string.settings_detail_quota_used, bucket.used, bucket.limit) ?: "已用 ${bucket.used} / ${bucket.limit} 次 · 00:00 重置"
    else -> resources?.getString(R.string.settings_detail_quota_limit, bucket.limit) ?: "每日限 ${bucket.limit} 次 · 00:00 重置"
}
