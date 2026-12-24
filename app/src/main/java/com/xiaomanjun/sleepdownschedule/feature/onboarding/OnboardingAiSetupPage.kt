package com.xiaomanjun.sleepdownschedule.feature.onboarding

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore

/**
 * Step 6: Dedicated AI Assistant switch and usage-habit preferences
 * (Today AI card, Week pull-down assistant, and long-term memory).
 */
@Composable
internal fun OnboardingAiSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    preparing: Boolean = false,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()

    var aiEnabled by remember(context, preparing) {
        val configured = !preparing && AiImportSettingsStore.load(context).profile.id != AiProviderPresets.none.id
        val freeAiEnabled = !AiImportSettingsStore.isManagedFreeDeclined(context)
        mutableStateOf(configured || freeAiEnabled)
    }
    var todayCardEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isEnabled(context)) }
    var weekPullEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isWeekAssistantEnabled(context)) }
    var memoryEnabled by remember(context) { mutableStateOf(DayAgentPreferences.isMemoryEnabled(context)) }

    OnboardingScrollableStepPage(
        step = OnboardingStep.AiSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = strings.getString(R.string.guide_ai_service),
            footer = strings.getString(R.string.guide_ai_service_info),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiSwitchItem(
                icon = {
                    Icon(
                        imageVector = CouiIcons.Filled.AI,
                        contentDescription = null,
                        tint = OnboardingTokens.AccentBlue,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = strings.getString(R.string.guide_ai_enable),
                summary = if (aiEnabled) {
                    strings.getString(R.string.guide_ai_enabled)
                } else {
                    strings.getString(R.string.guide_ai_disabled)
                },
                checked = aiEnabled,
                onCheckedChange = { enabled ->
                    aiEnabled = enabled
                    if (enabled) {
                        if (AiImportSettingsStore.hasUserConfiguredApiKey(context)) {
                            AiImportSettingsStore.activateAvailableSettings(context)
                        } else {
                            AiImportSettingsStore.enableManagedFreeAi(context)
                        }
                    } else {
                        AiImportSettingsStore.declineManagedFreeAi(context)
                        AiImportSettingsStore.save(context, AiImportSettings(AiProviderPresets.none, ""))
                    }
                    DayAgentPreferences.setEnabled(context, enabled && todayCardEnabled, markDecided = true)
                },
            )
        }

        CouiGroup(
            title = strings.getString(R.string.guide_ai_preferences),
            footer = strings.getString(R.string.guide_ai_preferences_info),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_ai_day_card),
                summary = strings.getString(R.string.guide_ai_day_hint),
                checked = todayCardEnabled,
                enabled = aiEnabled,
                onCheckedChange = { enabled ->
                    todayCardEnabled = enabled
                    DayAgentPreferences.setEnabled(context, enabled, markDecided = true)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_ai_week),
                summary = strings.getString(R.string.guide_ai_week_hint),
                checked = weekPullEnabled,
                enabled = aiEnabled && todayCardEnabled,
                onCheckedChange = { enabled ->
                    weekPullEnabled = enabled
                    DayAgentPreferences.setWeekAssistantEnabled(context, enabled)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_ai_memory),
                summary = strings.getString(R.string.guide_ai_memory_info),
                checked = memoryEnabled,
                enabled = aiEnabled && todayCardEnabled,
                onCheckedChange = { enabled ->
                    memoryEnabled = enabled
                    DayAgentPreferences.setMemoryEnabled(context, enabled)
                },
            )
        }
    }
}
