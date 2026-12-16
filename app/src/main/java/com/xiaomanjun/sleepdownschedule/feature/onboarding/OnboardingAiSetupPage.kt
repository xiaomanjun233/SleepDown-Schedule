package com.xiaomanjun.sleepdownschedule.feature.onboarding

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
            title = "AI 服务",
            footer = "默认启用每日免费 AI，随时可在「设置 → AI 设置」切换模型或填写自有 Key",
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
                title = "开启 AI 助手",
                summary = if (aiEnabled) {
                    "已启用，支持自然语言查课、调课与智能导课"
                } else {
                    "已关闭，仅保留本地离线课表计算"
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
            title = "AI 使用习惯",
            footer = "可根据个人习惯随时在「设置 → 今日 AI 助理」重新调整；日视图默认展示助理卡片，不再弹窗询问",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiSwitchItem(
                title = "日视图 AI 助理卡片",
                summary = "在今日页面显示下节课倒计时与对话入口",
                checked = todayCardEnabled,
                enabled = aiEnabled,
                onCheckedChange = { enabled ->
                    todayCardEnabled = enabled
                    DayAgentPreferences.setEnabled(context, enabled, markDecided = true)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = "周视图下拉呼出助理",
                summary = "在周视图顶栏下拉快速打开全屏 AI 对话",
                checked = weekPullEnabled,
                enabled = aiEnabled && todayCardEnabled,
                onCheckedChange = { enabled ->
                    weekPullEnabled = enabled
                    DayAgentPreferences.setWeekAssistantEnabled(context, enabled)
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = "记住我的偏好与习惯",
                summary = "允许助理跨对话记住你的作息与常用调整习惯",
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
