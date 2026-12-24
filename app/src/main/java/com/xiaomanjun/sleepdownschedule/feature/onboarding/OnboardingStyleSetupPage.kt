package com.xiaomanjun.sleepdownschedule.feature.onboarding

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import kotlin.math.PI

/**
 * Modeled after ColorOS 17 visual preference card with highly distinct miniature SleepDown UI previews
 * for `凝光视效` (ColorOS satin-frost + live animated luminous contour rim reacting to the `流光轮廓` toggle)
 * vs `液态玻璃` (vivid high-contrast wallpaper refracting through crystal lens cards & chromatic specular dock).
 */
@Composable
internal fun OnboardingStyleSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val visualPrefs = remember(context) { VisualEffectsPreferences.get(context) }
    var selectedMode by remember { mutableStateOf(visualPrefs.mode.value) }
    var contourEnabled by remember { mutableStateOf(GlowMaterialPreferences.contourGlowEnabled) }
    val contourInteractive = selectedMode == VisualEffectMode.Glow
    val pageColors = onboardingCouiPageColors()

    val selectMode: (VisualEffectMode) -> Unit = { mode ->
        selectedMode = mode
        visualPrefs.select(mode)
    }

    OnboardingScrollableStepPage(
        step = OnboardingStep.StyleSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = strings.getString(R.string.settings_visual),
            footer = strings.getString(R.string.guide_style_hint),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VisualModePhoneChoice(
                    title = strings.getString(VisualEffectMode.Glow.labelRes),
                    subtitle = strings.getString(R.string.guide_glow_hint),
                    isGlow = true,
                    contourActive = contourEnabled,
                    selected = selectedMode == VisualEffectMode.Glow,
                    reducedMotion = reducedMotion,
                    onClick = { selectMode(VisualEffectMode.Glow) },
                    modifier = Modifier.weight(1f),
                )
                VisualModePhoneChoice(
                    title = strings.getString(VisualEffectMode.LiquidGlass.labelRes),
                    subtitle = strings.getString(R.string.guide_glass_hint),
                    isGlow = false,
                    contourActive = false,
                    selected = selectedMode == VisualEffectMode.LiquidGlass,
                    reducedMotion = reducedMotion,
                    onClick = { selectMode(VisualEffectMode.LiquidGlass) },
                    modifier = Modifier.weight(1f),
                )
            }

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_edges),
                summary = if (contourInteractive) strings.getString(R.string.guide_edges_hint)
                else strings.getString(R.string.guide_glow_only),
                checked = contourEnabled,
                enabled = contourInteractive,
                onCheckedChange = { checked ->
                    contourEnabled = checked
                    GlowMaterialPreferences.setContourGlowEnabled(context, checked)
                },
            )
        }
    }
}

@Composable
private fun VisualModePhoneChoice(
    title: String,
    subtitle: String,
    isGlow: Boolean,
    contourActive: Boolean,
    selected: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiTheme.colorSchemeFor(false)
    val titleColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "phone-title-$title",
    )
    val contourAlpha by animateFloatAsState(
        targetValue = if (isGlow && contourActive) 1f else 0f,
        animationSpec = tween(260),
        label = "phone-contour-$title",
    )
    val shimmer = if (reducedMotion) null else {
        rememberInfiniteTransition(label = "mini-phone-$title").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)),
            label = "mini-phone-shimmer-$title",
        )
    }

    val choiceInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = choiceInteraction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Matches SettingsThemeModeUi's slender 180:392 flat schematic phone proportion & style
        SchematicVisualModePhonePreview(
            isGlow = isGlow,
            contourAlphaProvider = { contourAlpha },
            shimmerProvider = { shimmer?.value ?: 0.55f },
            modifier = Modifier
                .widthIn(max = 78.dp)
                .fillMaxWidth()
                .aspectRatio(180f / 392f),
        )

        Spacer(Modifier.height(20.dp))

        BasicText(
            text = title,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = titleColor,
            ),
        )

        Spacer(Modifier.height(2.dp))

        CouiText(
            text = subtitle,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(10.dp))

        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}
