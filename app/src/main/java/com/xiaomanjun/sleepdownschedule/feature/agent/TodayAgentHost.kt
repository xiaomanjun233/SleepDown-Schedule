package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import java.time.LocalDate
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences

@Composable
internal fun TodayAgentHost(
    state: AppState,
    date: LocalDate,
    backdrop: Backdrop?,
    collapsed: Boolean,
    isActive: Boolean = true,
    onOpen: (DayAgentCardSource) -> Boolean,
    onPrepareOpen: suspend () -> Unit = {},
) {
    val context = LocalContext.current
    val preferenceVersion by DayAgentPreferences.changes.collectAsStateWithLifecycle(initialValue = 0L)
    val weatherEnabled = remember(context, preferenceVersion) { DayAgentPreferences.isWeatherEnabled(context) }
    val aiSettingsVersion by AiImportSettingsStore.changes.collectAsStateWithLifecycle()
    val hasAi = remember(context, aiSettingsVersion) {
        AiImportSettingsStore.resolveAvailableSettings(context) != null ||
            AiImportSettingsStore.load(context).profile.id == AiProviderPresets.dailyFree.id
    }

    TodayAgentCard(
        state = state,
        date = date,
        backdrop = backdrop,
        collapsed = collapsed,
        isActive = isActive,
        weatherEnabled = weatherEnabled,
        hasApiKey = hasAi,
        onOpen = onOpen,
        onPrepareOpen = onPrepareOpen,
    )
}
