package com.xiaomanjun.sleepdownschedule.ui.settings

import com.xiaomanjun.sleepdownschedule.core.ui.settings.PreferenceLabel
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.sleepdown.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.itos.coui.icons.CouiIcons
import com.xiaomanjun.sleepdownschedule.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.NotificationMode
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.controls.ConicGlowProgressRing
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidControlToggle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsEnabled
import kotlin.math.min
import kotlinx.coroutines.flow.map
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback

@Composable
internal fun SettingsFallbackChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = Capsule()
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SettingsNavigationRow(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    selected: Boolean = false,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    leadingIconTint: ComposeColor = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    minHeight: Dp? = null,
    badgeColor: ComposeColor = MaterialTheme.colorScheme.primary,
    badgeOutlined: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val neutralSelection = MaterialTheme.colorScheme.onSurface
    val iconTint = if (leadingIconTint != ComposeColor.Unspecified &&
        MaterialTheme.colorScheme.background.luminance() < 0.5f
    ) {
        androidx.compose.ui.graphics.lerp(leadingIconTint, ComposeColor.White, 0.18f)
    } else leadingIconTint
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsArrowPreference(
            title = title,
            summary = subtitle,
            enabled = enabled,
            startAction = leadingIcon?.let { icon -> {
                icon.let {
                    Icon(it, contentDescription = null, tint = iconTint,
                        modifier = Modifier.size(23.dp))
                }
            } },
            modifier = Modifier
                .fillMaxWidth()
                .then(minHeight?.let { Modifier.heightIn(min = it) } ?: Modifier)
                .background(
                    neutralSelection.copy(alpha = if (selected) 0.10f else 0f)
                ),
            insideMargin = settingsPreferencePadding(),
            endActions = {
                if (badgeText != null) {
                    if (badgeOutlined) {
                        com.xiaomanjun.sleepdownschedule.core.ui.settings.PreferenceBadge(
                            text = badgeText,
                            color = badgeColor,
                            outlined = true,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    } else {
                        Text(
                            badgeText,
                            color = badgeColor,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(Capsule())
                                .background(badgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                trailingAction?.invoke()
            },
            onClick = onClick
        )
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle == null) 58.dp else 70.dp)
            .background(
                neutralSelection.copy(
                    alpha = when {
                        pressed -> 0.12f
                        selected -> 0.10f
                        else -> 0f
                    }
                )
            )
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(start = 20.dp, end = if (leadingIcon != null) 28.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon?.let {
            Icon(it, contentDescription = null, tint = iconTint,
                modifier = Modifier.padding(start = 4.dp, end = 8.dp).size(23.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badgeText != null) {
            if (badgeOutlined) {
                com.xiaomanjun.sleepdownschedule.core.ui.settings.PreferenceBadge(
                    text = badgeText, color = badgeColor, outlined = true,
                )
            } else Text(
                badgeText,
                color = badgeColor,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clip(Capsule())
                    .background(badgeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        trailingAction?.invoke()
        Text(">", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The unified forward indicator every row uses when it opens a secondary surface. Rows that cannot
 * be a plain [SettingsNavigationRow] still reuse the current settings family's arrow.
 */
@Composable
internal fun SettingsForwardIndicator(modifier: Modifier = Modifier) {
    val dark = if (LocalCouiSettingsEnabled.current) com.itos.coui.theme.CouiTheme.isDark
    else MaterialTheme.colorScheme.background.luminance() < 0.5f
    CouiForwardIndicator(
        modifier = modifier,
        tint = ComposeColor(if (dark) 0x4DFFFFFF else 0x42000000),
    )
}

@Composable
internal fun CouiForwardIndicator(
    tint: ComposeColor,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    Icon(
        imageVector = CouiIcons.Next,
        contentDescription = contentDescription,
        modifier = modifier.size(width = 12.dp, height = 24.dp),
        tint = tint
    )
}

@Composable
fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, backdrop: Backdrop?, enabled: Boolean = true, badgeText: String? = null, compact: Boolean = false, onCheckedChange: (Boolean) -> Unit) {
    if (LocalCouiSettingsEnabled.current && !LocalCouiLiquidMaterial.current) {
        val interaction = remember { MutableInteractionSource() }
        val view = LocalView.current
        val dark = com.itos.coui.theme.CouiTheme.isDark
        // 原版由整行承担 48dp 命中区；子开关只测量 24dp 轨道，避免再叠一个 48dp 点击区。
        SettingsBasicComponent(modifier = Modifier.fillMaxWidth()
            .couiButtonFeedback(dark, interaction, enabled, list = true)
            .toggleable(checked, interaction, null, enabled, Role.Switch) { target ->
                view.performCouiHapticFeedback(CouiHapticFeedback.Switch)
                onCheckedChange(target)
            },
            insideMargin = settingsPreferencePadding(compact), enabled = enabled,
            endActions = {
                com.itos.coui.switch.Switch(modifier = Modifier.padding(start = 16.dp),
                    checked = checked, onCheckedChange = null, onDragCheckedChange = onCheckedChange,
                    enabled = enabled, interactionSource = interaction,
                    colors = com.itos.coui.switch.CouiSwitchDefaults.colors(
                        com.itos.coui.theme.CouiTheme.colorScheme.accent,
                        com.itos.coui.theme.CouiTheme.isDark).copy(
                        focusOutline = com.itos.coui.theme.CouiTheme.colorScheme.accent.copy(alpha = .4f)))
            }) { SettingsPreferenceText(title, subtitle, badgeText, enabled) }
        return
    }
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsInteractivePreference(
            title = title,
            summary = subtitle.takeIf { it.isNotBlank() },
            badgeText = badgeText,
            compact = compact,
            controlWidth = 52.dp,
            controlHeight = 24.dp,
            enabled = enabled
        ) {
            LiquidControlToggle(checked, onCheckedChange, backdrop, enabled = enabled, compact = true)
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 52.dp else if (subtitle.isBlank()) 56.dp else 76.dp)
            .graphicsLayer(alpha = if (enabled) 1f else 0.48f)
            .padding(horizontal = if (compact) 4.dp else 20.dp, vertical = if (compact) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .offset(y = 1.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            PreferenceLabel(title, badgeText)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        LiquidControlToggle(checked, onCheckedChange, backdrop, enabled = enabled, compact = true)
    }
}

@Composable
fun SettingsActionRow(
    title: String,
    subtitle: String?,
    buttonText: String,
    iconRes: Int,
    backdrop: Backdrop?,
    destructive: Boolean = false,
    badgeText: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsBasicComponent(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = settingsPreferencePadding(),
            endActions = {
                DialogLiquidButton(
                    backdrop = backdrop,
                    label = buttonText,
                    onClick = onClick,
                    role = if (destructive) DialogButtonRole.Cancel else DialogButtonRole.Confirm,
                    iconRes = iconRes,
                    destructiveFilled = destructive,
                    enabled = enabled,
                )
            }
        ) { SettingsPreferenceText(title, subtitle, badgeText) }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .offset(y = 1.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            PreferenceLabel(title, badgeText)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        DialogLiquidButton(
            backdrop = backdrop,
            label = buttonText,
            onClick = onClick,
            role = if (destructive) DialogButtonRole.Cancel else DialogButtonRole.Confirm,
            iconRes = iconRes,
            destructiveFilled = destructive,
            enabled = enabled,
        )
    }
}

@Composable
fun SettingsValueRow(title: String, value: String, compact: Boolean = false, valueOnRight: Boolean = false) {
    if (compact && !valueOnRight && (LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsBasicComponent(title = title, summary = value, modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp))
        return
    }
    if (compact && !valueOnRight) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(value, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsBasicComponent(
            title = title,
            modifier = Modifier.fillMaxWidth(),
            insideMargin = settingsPreferencePadding(compact),
            endActions = {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 52.dp else 58.dp)
            .padding(horizontal = if (compact) 4.dp else 20.dp, vertical = if (compact) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .offset(y = 1.dp)
        )
        Text(value, modifier = Modifier.then(if (valueOnRight) Modifier.weight(2f) else Modifier).offset(y = 1.dp),
            textAlign = TextAlign.End,
            style = if (valueOnRight) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsPickerValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    valueBelowTitle: Boolean = false
) {
    val strings = LocalContext.current.resources
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsArrowPreference(
            title = title,
            summary = value.ifBlank { strings.getString(R.string.settings_value_unset) }.takeIf { valueBelowTitle },
            endActions = {
                if (!valueBelowTitle) {
                    Text(
                        value.ifBlank { strings.getString(R.string.settings_value_unset) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth(),
            insideMargin = settingsPreferencePadding(compact)
        )
        return
    }
    if (valueBelowTitle) {
        Column(modifier.fillMaxWidth().heightIn(min = 52.dp)
            .graphicsLayer(alpha = if (enabled) 1f else 0.48f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(value.ifBlank { strings.getString(R.string.settings_value_unset) }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 52.dp else 58.dp)
            .graphicsLayer(alpha = if (enabled) 1f else 0.48f)
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .offset(y = 1.dp)
        )
        Text(value.ifBlank { strings.getString(R.string.settings_value_unset) }, modifier = Modifier.offset(y = 1.dp).widthIn(min = 88.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
fun SettingsInfoRow(title: String, body: String, badgeText: String? = null) {
    if ((LocalCouiSettingsEnabled.current || LocalSleepDownSettingsTheme.current)) {
        SettingsBasicComponent(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = settingsPreferencePadding()
        ) { SettingsPreferenceText(title, body, badgeText) }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PreferenceLabel(title, badgeText)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
    }
}

@Composable
fun SettingsConicQuotaRow(
    title: String,
    centerLabel: String,
    progress: Float,
    accent: ComposeColor,
    darkSurface: Boolean,
    subtitle: String? = null,
    glowEnabled: Boolean = true
) {
    val couiEnabled = LocalCouiSettingsEnabled.current
    val couiColors = com.itos.coui.theme.CouiTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                if (couiEnabled || LocalSleepDownSettingsTheme.current) settingsPreferencePadding()
                else PaddingValues(horizontal = 20.dp, vertical = 14.dp)
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            if (couiEnabled) {
                com.itos.coui.text.Text(
                    text = title,
                    kind = com.itos.coui.text.CouiTextKind.ItemTitle,
                    color = couiColors.onSurface
                )
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            if (!subtitle.isNullOrBlank()) {
                if (couiEnabled) {
                    com.itos.coui.text.Text(
                        text = subtitle,
                        kind = com.itos.coui.text.CouiTextKind.ItemSummary,
                        color = couiColors.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        ConicGlowProgressRing(
            progress = progress,
            accent = accent,
            centerText = centerLabel,
            darkSurface = darkSurface,
            glowEnabled = glowEnabled
        )
    }
}

@Composable
private fun SettingsInteractivePreference(
    title: String,
    summary: String? = null,
    controlWidth: Dp,
    controlHeight: Dp = 42.dp,
    enabled: Boolean = true,
    badgeText: String? = null,
    compact: Boolean = false,
    content: @Composable () -> Unit
) {
    SettingsBasicComponent(
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(alpha = if (enabled) 1f else 0.48f),
        insideMargin = settingsPreferencePadding(compact),
        endActions = {
            // Measure the multiline label and its control in the same COUI Item. A separate
            // overlay could retain the first-pass center while the summary wrapped on entry.
            Box(Modifier.size(controlWidth, controlHeight),
                contentAlignment = Alignment.Center) {
                content()
            }
        }
    ) { SettingsPreferenceText(title, summary, badgeText, enabled) }
}

@Composable
fun SettingsChoiceRow(title: String, selected: NotificationMode, backdrop: Backdrop?, config: ScheduleConfigEntity, onSelected: (NotificationMode) -> Unit) {
    val strings = LocalContext.current.resources
    val modes = NotificationMode.entries
    SleepDownLiquidDropdownPreference(
        items = modes.map {
            when (it) {
                NotificationMode.STANDARD -> strings.getString(R.string.settings_notification_standard)
                NotificationMode.LIVE_UPDATE -> strings.getString(R.string.settings_notification_live)
            }
        },
        selectedIndex = modes.indexOf(selected).coerceAtLeast(0),
        title = title,
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = settingsPreferencePadding(),
        maxHeight = 240.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> onSelected(modes[index.coerceIn(modes.indices)]) }
    )
}

@Composable
fun SettingsLiveUpdateChipTextRow(
    selected: LiveUpdateChipTextMode,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (LiveUpdateChipTextMode) -> Unit
) {
    val strings = LocalContext.current.resources
    val options = listOf(
        LiveUpdateChipTextMode.LOCATION,
        LiveUpdateChipTextMode.COUNTDOWN,
        LiveUpdateChipTextMode.NORMAL
    )
    val labels = listOf(
        strings.getString(R.string.settings_live_chip_location),
        strings.getString(R.string.settings_live_chip_countdown),
        strings.getString(R.string.settings_live_chip_course)
    )
    // SHORT was removed from the settings surface. Treat old saved rows as the new course-name
    // mode so opening this page never appears to select an invisible option.
    val visibleSelected = if (selected == LiveUpdateChipTextMode.SHORT) {
        LiveUpdateChipTextMode.NORMAL
    } else {
        selected
    }
    SleepDownLiquidDropdownPreference(
        items = labels,
        selectedIndex = options.indexOf(visibleSelected).coerceAtLeast(0),
        title = strings.getString(R.string.settings_live_chip_title),
        backdrop = backdrop,
        config = config,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = settingsPreferencePadding(),
        maxHeight = 260.dp,
        onExpandedChange = {},
        onSelectedIndexChange = { index -> onSelected(options[index.coerceIn(options.indices)]) }
    )
}

@Composable
fun SettingsActionButton(
    label: String,
    backdrop: Backdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    monochrome: Boolean = false,
    glowing: Boolean = false,
    badgeText: String? = null,
    enabled: Boolean = true
) {
    val actionModifier = if (enabled) modifier else modifier.graphicsLayer { alpha = 0.45f }.semantics { disabled() }
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val monochromeSurface = if (darkTheme) ComposeColor.Black else ComposeColor.White
    val tint = when {
        destructive -> ComposeColor(0xFFFF453A)
        monochrome -> monochromeSurface
        else -> MaterialTheme.colorScheme.primary
    }
    val textColor = if (monochrome) {
        if (darkTheme) ComposeColor.White else ComposeColor.Black
    } else {
        ComposeColor.White
    }
    if (backdrop != null) {
        LiquidButton(
            onClick = { if (enabled) onClick() },
            enabled = enabled,
            backdrop = backdrop,
            modifier = if (badgeText == null) actionModifier else actionModifier.heightIn(min = 42.dp),
            height = if (badgeText == null) 42.dp else Dp.Unspecified,
            tint = tint,
            nativePrimaryColor = if (monochrome) ComposeColor.Unspecified else tint,
            nativeTranslucentAccent = glowing && !destructive,
            surfaceColor = tint.copy(
                alpha = when {
                    destructive -> 0.86f
                    monochrome && darkTheme -> 0.58f
                    monochrome -> 0.74f
                    glowing -> 0.64f
                    else -> 0.84f
                }
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (badgeText == null) 0.dp else 6.dp),
            shadowStyle = if (glowing) Shadow(radius = 14.dp, color = tint.copy(alpha = 0.26f)) else Shadow.Default,
            blurRadius = if (glowing) 8.dp else 4.dp,
            lensHeight = 14.dp,
            lensAmount = 18.dp,
            chromaticAberration = false
        ) {
            PreferenceLabel(label, badgeText, style = MaterialTheme.typography.labelLarge,
                color = textColor, badgeColor = textColor, centered = true, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Box(
            modifier = actionModifier
                .clip(Capsule())
                .background(
                    tint.copy(
                        alpha = when {
                            destructive -> 0.90f
                            monochrome && darkTheme -> 0.72f
                            monochrome -> 0.88f
                            else -> 0.88f
                        }
                    )
                )
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            PreferenceLabel(label, badgeText, style = MaterialTheme.typography.labelLarge,
                color = textColor, badgeColor = textColor, centered = true, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SettingsPreferenceText(title: String, summary: String?, badge: String?, enabled: Boolean = true) {
    if (LocalCouiSettingsEnabled.current) {
        val colors = com.itos.coui.theme.CouiTheme.colorScheme
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.itos.coui.text.Text(text = title, kind = com.itos.coui.text.CouiTextKind.ItemTitle,
                color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = .3f),
                modifier = Modifier.weight(1f, fill = false))
            if (badge != null) Text(badge, style = MaterialTheme.typography.labelSmall,
                color = colors.accent, modifier = Modifier.padding(start = 6.dp))
        }
        if (!summary.isNullOrEmpty()) com.itos.coui.text.Text(text = summary,
            kind = com.itos.coui.text.CouiTextKind.ItemSummary,
            color = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = .3f))
        return
    }
    val titleColor = if (enabled) MaterialTheme.colorScheme.onBackground
    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
    if (badge == null) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = titleColor,
        )
    } else {
        PreferenceLabel(title, badge, style = MaterialTheme.typography.titleMedium, color = titleColor)
    }
    if (summary != null) {
        Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
        )
    }
}
