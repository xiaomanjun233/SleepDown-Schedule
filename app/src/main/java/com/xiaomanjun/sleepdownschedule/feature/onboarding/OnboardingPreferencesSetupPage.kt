package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconStyle
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

/**
 * Step 4: Standard COUI settings layout for basic appearance & layout preferences:
 * - Launcher icon style (`看板娘` vs `简约`)
 * - Default home view (`日视图` vs `周视图`, aligned with `SettingsThemeModeUi`)
 */
@Composable
internal fun OnboardingPreferencesSetupPage(
    title: String,
    reducedMotion: Boolean,
    config: ScheduleConfigEntity,
    onUpdateGeneralConfig: (ScheduleConfigEntity) -> Unit,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    var iconStyle by remember(context) { mutableStateOf(AppIconManager.currentStyle(context)) }
    val normalizedHomeMode = if (config.defaultHomeMode == HomeStartMode.WEEK) {
        HomeStartMode.WEEK
    } else {
        HomeStartMode.DAY
    }
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.PreferencesSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        // Group 1: Launcher Icon Style
        CouiGroup(
            title = strings.getString(R.string.guide_app_icon),
            footer = strings.getString(R.string.guide_app_icon_hint),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconStyleChoiceOption(
                    label = strings.getString(AppIconStyle.KANBAN.labelRes),
                    iconRes = R.mipmap.ic_launcher_kanban_light,
                    selected = iconStyle == AppIconStyle.KANBAN,
                    onClick = {
                        iconStyle = AppIconStyle.KANBAN
                        AppIconManager.setStyle(context, AppIconStyle.KANBAN)
                    },
                    modifier = Modifier.weight(1f),
                )
                IconStyleChoiceOption(
                    label = strings.getString(AppIconStyle.MINIMAL.labelRes),
                    iconRes = R.mipmap.ic_launcher_light,
                    selected = iconStyle == AppIconStyle.MINIMAL,
                    onClick = {
                        iconStyle = AppIconStyle.MINIMAL
                        AppIconManager.setStyle(context, AppIconStyle.MINIMAL)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Group 2: Default Home View
        CouiGroup(
            title = strings.getString(R.string.guide_default_view),
            footer = strings.getString(R.string.guide_default_view_hint),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeViewChoiceOption(
                    label = strings.getString(R.string.settings_day),
                    isWeek = false,
                    selected = normalizedHomeMode == HomeStartMode.DAY,
                    onClick = { onUpdateGeneralConfig(config.copy(defaultHomeMode = HomeStartMode.DAY)) },
                    modifier = Modifier.weight(1f),
                )
                HomeViewChoiceOption(
                    label = strings.getString(R.string.settings_week),
                    isWeek = true,
                    selected = normalizedHomeMode == HomeStartMode.WEEK,
                    onClick = { onUpdateGeneralConfig(config.copy(defaultHomeMode = HomeStartMode.WEEK)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun IconStyleChoiceOption(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val scheme = CouiTheme.colorSchemeFor(false)
    val labelColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "icon-label-$label",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = strings.getString(R.string.guide_icon_style, label) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier
                .size(58.dp)
                .clip(CouiShape(15.dp, 2f)),
        )
        Spacer(Modifier.height(16.dp))
        BasicText(
            text = label,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = labelColor,
            ),
        )
        Spacer(Modifier.height(10.dp))
        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}

@Composable
private fun HomeViewChoiceOption(
    label: String,
    isWeek: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val scheme = CouiTheme.colorSchemeFor(false)
    val labelColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "view-label-$label",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = strings.getString(R.string.guide_home_view, label) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Matches SettingsThemeModeUi exact 70.dp / 180:392 native vector phone preview
        Image(
            painter = painterResource(
                if (isWeek) R.drawable.theme_preview_week_light else R.drawable.theme_preview_day_light,
            ),
            contentDescription = null,
            modifier = Modifier
                .widthIn(max = 70.dp)
                .fillMaxWidth()
                .aspectRatio(180f / 392f),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(Modifier.height(20.dp))
        BasicText(
            text = label,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = labelColor,
            ),
        )
        Spacer(Modifier.height(10.dp))
        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}
