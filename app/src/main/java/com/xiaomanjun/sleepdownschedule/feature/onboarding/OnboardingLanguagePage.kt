package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.locale.rememberLanguageSelection

@Composable
internal fun OnboardingLanguagePage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
) {
    val language = rememberLanguageSelection()
    val colors = onboardingCouiPageColors()
    OnboardingScrollableStepPage(OnboardingStep.Language, title, reducedMotion, onHeaderCollapseChanged) {
        CouiGroup(
            colors = colors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 8.dp,
            footer = stringResource(R.string.language_settings_path),
        ) {
            language.labels.forEachIndexed { index, label ->
                if (index != 0) CouiDivider(color = colors.divider)
                OnboardingRadioOptionItem(
                    title = label,
                    badge = null,
                    selected = language.selected.ordinal == index,
                    onClick = { language.select(index) },
                )
            }
        }
    }
}
