package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText

@Composable
internal fun OnboardingCouiValueRow(
    title: String,
    summary: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        modifier = modifier.fillMaxWidth(),
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = if (enabled) pageColors.title else pageColors.disabled,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = if (enabled) pageColors.summary else pageColors.disabled,
            )
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CouiText(
                    text = value,
                    kind = CouiTextKind.ItemValue,
                    color = if (enabled) pageColors.summary else pageColors.disabled,
                )
                Icon(
                    imageVector = CouiIcons.Next,
                    contentDescription = null,
                    tint = if (enabled) pageColors.summary.copy(alpha = 0.72f) else pageColors.disabled,
                    modifier = Modifier.size(width = 11.dp, height = 20.dp),
                )
            }
        },
        onClick = onClick,
        enabled = enabled,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}
