package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle

@Composable
internal fun OnboardingRadioOptionItem(
    title: String,
    badge: String?,
    summary: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        modifier = Modifier.semantics {
            role = Role.RadioButton
            this.selected = selected
            contentDescription = title
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(OnboardingTokens.AccentBlue.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        BasicText(
                            text = badge,
                            style = rememberCouiTextStyle(CouiTextKind.GroupFooter).copy(
                                color = OnboardingTokens.AccentBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        },
        summary = summary?.let { text ->
            { CouiText(text = text, kind = CouiTextKind.ItemSummary, color = pageColors.summary) }
        },
        trailing = {
            RadioButton(
                selected = selected,
                colors = CouiRadioButtonDefaults.colors(OnboardingTokens.AccentBlue, dark = false),
            )
        },
        onClick = onClick,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}
