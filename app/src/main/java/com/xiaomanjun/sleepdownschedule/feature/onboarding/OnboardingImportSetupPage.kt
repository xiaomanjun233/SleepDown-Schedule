package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.xiaomanjun.sleepdownschedule.R

/**
 * Step 8 (New Users Only): Lets users choose whether to import their first timetable now or skip
 * cleanly into Home, alongside a read-only overview of SleepDown's supported import channels.
 */
@Composable
internal fun OnboardingImportSetupPage(
    title: String,
    reducedMotion: Boolean,
    wantImport: Boolean,
    onSelectWantImport: (Boolean) -> Unit,
    hasExistingCourses: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.ImportSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = strings.getString(R.string.guide_import_question),
            footer = strings.getString(R.string.guide_import_later),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            if (hasExistingCourses) {
                CouiItem(
                    title = {
                        CouiText(
                            text = strings.getString(R.string.guide_imported),
                            kind = CouiTextKind.ItemTitle,
                            color = OnboardingTokens.AccentBlue,
                        )
                    },
                    summary = {
                        CouiText(
                            text = strings.getString(R.string.guide_imported_hint),
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    },
                    dark = false,
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                )
            } else {
                OnboardingRadioOptionItem(
                    title = strings.getString(R.string.guide_import_first),
                    badge = strings.getString(R.string.guide_recommended),
                    summary = strings.getString(R.string.guide_import_first_hint),
                    selected = wantImport,
                    onClick = { onSelectWantImport(true) },
                )
                CouiDivider(color = pageColors.divider)
                OnboardingRadioOptionItem(
                    title = strings.getString(R.string.guide_import_skip),
                    badge = null,
                    summary = strings.getString(R.string.guide_import_skip_hint),
                    selected = !wantImport,
                    onClick = { onSelectWantImport(false) },
                )
            }
        }

        CouiGroup(
            title = strings.getString(R.string.guide_import_methods),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_school_import,
                title = strings.getString(R.string.guide_university),
                summary = strings.getString(R.string.guide_university_hint),
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_ai_import,
                title = strings.getString(R.string.guide_ai_import),
                summary = strings.getString(R.string.guide_ai_import_hint),
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_share_schedule,
                title = strings.getString(R.string.guide_codes),
                summary = strings.getString(R.string.guide_codes_hint),
            )
        }
    }
}

@Composable
private fun ImportCapabilityInfoRow(
    iconRes: Int,
    title: String,
    summary: String,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        icon = {
            Icon(
                painter = homeActionIconPainter(iconRes),
                contentDescription = null,
                tint = OnboardingTokens.AccentBlue,
                modifier = Modifier.size(22.dp),
            )
        },
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = pageColors.title,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
        },
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}
