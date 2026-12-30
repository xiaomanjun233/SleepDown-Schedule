package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.itos.coui.button.CouiButton
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Footer
import com.itos.coui.layout.Item
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiCornerWeight
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidSearchBar
import com.xiaomanjun.sleepdownschedule.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.settings.PreferenceBadge
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlSegments
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SegmentControlRequest
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDropdownPopup

/**
 * Standard COUI-Kit grouped card container using ColorOS 17 Control Center translucent card
 * parameters and blurred backdrop (`24dp / 2.5f` matching `SettingsGroup`).
 */
@Composable
internal fun CampusCouiGroup(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    headerActions: @Composable RowScope.() -> Unit = {},
    horizontalMargin: Dp = CouiPageDefaults.horizontalMargin,
    topSpacing: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CouiTheme.colorScheme
    val resolvedTop = topSpacing
        ?: if (title.isNullOrEmpty()) CouiPageDefaults.groupSpacing else CouiPageDefaults.categoryTopSpacing
    Column(modifier.fillMaxWidth().padding(top = resolvedTop)) {
        if (!title.isNullOrEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 8.dp)
                    .heightIn(min = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.GroupTitle,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    textAlign = TextAlign.Start,
                )
                headerActions()
            }
        }
        val embedded = LocalCampusEmbeddedSettings.current
        if (embedded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin)
                    .clip(CouiShape(CampusControlTokens.GroupCornerRadius, CampusControlTokens.GroupCornerWeight))
                    .background(colors.container),
                content = content,
            )
        } else {
            CampusControlCardSurface(
                backdrop = backdrop,
                preblurred = LocalCampusCardPreblurred.current,
                dialogCard = false,
                dark = true,
                cornerRadius = CampusControlTokens.GroupCornerRadius,
                cornerWeight = CampusControlTokens.GroupCornerWeight,
                interactiveSpotlight = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin),
            ) {
                Column(modifier = Modifier.fillMaxWidth(), content = content)
            }
        }
        if (!footer.isNullOrEmpty()) {
            Footer(text = footer, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun CampusCouiDivider(startIndent: Dp = CouiPageDefaults.rowPadding) {
    Divider(
        startIndent = startIndent,
        endIndent = CouiPageDefaults.rowPadding,
        color = CouiTheme.colorScheme.outlineVariant,
    )
}

@Composable
internal fun CampusCouiItem(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    valueColor: Color = Color.Unspecified,
    titleColor: Color = Color.Unspecified,
    icon: (@Composable () -> Unit)? = null,
    iconSize: Dp = CouiPageDefaults.iconSize,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    maxTitleLines: Int = 2,
    maxSummaryLines: Int = 4,
) {
    val colors = CouiTheme.colorScheme
    val resolvedTitleColor = if (titleColor != Color.Unspecified) titleColor
    else colors.onSurface.copy(alpha = if (enabled) 1f else 0.3f)
    val resolvedValueColor = if (valueColor != Color.Unspecified) valueColor else colors.onSurfaceVariant
    Item(
        modifier = modifier,
        icon = icon,
        iconSize = iconSize,
        onClick = onClick,
        enabled = enabled,
        dark = CouiTheme.isDark,
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = resolvedTitleColor,
                maxLines = maxTitleLines,
                overflow = TextOverflow.Ellipsis,
            )
        },
        summary = summary?.takeIf { it.isNotEmpty() }?.let { text ->
            {
                CouiText(
                    text = text,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.onSurfaceVariant,
                    maxLines = maxSummaryLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailing = {
            if (trailing != null) {
                trailing()
            } else if (!value.isNullOrEmpty()) {
                CouiText(
                    text = value,
                    kind = CouiTextKind.ItemValue,
                    color = resolvedValueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        },
    )
}

@Composable
internal fun CampusCouiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    destructive: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    backdrop: Backdrop? = LocalCampusButtonBackdrop.current,
    compact: Boolean = false,
) {
    val embedded = LocalCampusEmbeddedSettings.current
    val isDark = CouiTheme.isDark
    val effectiveEnabled = enabled && !loading
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance

    // Pull-down Campus Life inner pages: light/dark-invariant neutral frosted glass buttons
    // matching the Control Center card material (no dark-mode black slabs or blue accents).
    if (!embedded) {
        val isHighlighted = primary && !destructive
        val minimum = if (compact) 34.dp else CouiButtonDefaults.minHeight
        val width = if (compact) Modifier else Modifier.fillMaxWidth()
        val textColor = when {
            destructive -> CampusControlTokens.StatusError.copy(alpha = if (effectiveEnabled) 0.96f else 0.45f)
            isHighlighted -> CampusControlTokens.HighlightTextPrimary.copy(alpha = if (effectiveEnabled) 1f else 0.45f)
            else -> CampusControlTokens.TextPrimary.copy(alpha = if (effectiveEnabled) 1f else 0.45f)
        }
        val standard = CouiButtonDefaults.textStyle()
        val textStyle = standard.copy(
            color = textColor,
            fontSize = if (compact) 14.sp else standard.fontSize,
            lineHeight = if (compact) 18.sp else standard.lineHeight,
            textAlign = TextAlign.Center,
        )
        val touch = rememberCouiTouchMotion(compact && effectiveEnabled)
        val press = rememberCouiPressMotion()
        val interactionSource = remember { MutableInteractionSource() }
        CampusControlCardSurface(
            backdrop = backdrop,
            preblurred = LocalCampusCardPreblurred.current,
            highlighted = isHighlighted,
            dialogCard = false,
            dark = true,
            cornerRadius = if (compact) 17.dp else 24.dp,
            cornerWeight = 2f,
            controlOutline = compact,
            modifier = modifier
                .then(width)
                .heightIn(min = minimum)
                .then(if (compact) Modifier.couiTouchMotion(touch, effectiveEnabled) else Modifier)
                .couiPressMotion(press, enabled = effectiveEnabled, cancelOnConsumedMove = true)
                .graphicsLayer {
                    translationX = touch.translationX.value
                    translationY = touch.translationY.value
                    scaleX = touch.scaleX.value * press.scale.value
                    scaleY = touch.scaleY.value * press.scale.value
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = effectiveEnabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            Row(
                modifier = Modifier
                    .then(width)
                    .heightIn(min = minimum)
                    .padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = textColor,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BasicText(
                    text = text,
                    style = textStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val accent = CouiTheme.colorScheme.accent
    val activeAccent = if (destructive) CampusControlTokens.statusError(isDark) else accent
    val isAccent = primary || destructive
    val materialEnabled = LocalCouiMaterialEnabled.current && !superPerformance

    if (backdrop != null && Build.VERSION.SDK_INT >= 31 && materialEnabled) {
        val textColor = when {
            destructive -> Color.White.copy(alpha = if (effectiveEnabled) 1f else 0.45f)
            primary -> CouiTheme.colorScheme.onAccent.copy(alpha = if (effectiveEnabled) 1f else 0.45f)
            else -> CouiTheme.colorScheme.onSurface.copy(alpha = if (effectiveEnabled) 1f else 0.45f)
        }
        val textStyle = CouiButtonDefaults.textStyle().copy(
            color = textColor,
            textAlign = TextAlign.Center,
        )
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            LiquidButton(
                onClick = onClick,
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                enabled = effectiveEnabled,
                height = CouiButtonDefaults.minHeight,
                shape = CouiCapsuleShape,
                tint = if (isAccent) activeAccent else Color.Unspecified,
                surfaceColor = when {
                    destructive -> activeAccent.copy(alpha = 0.86f)
                    primary -> accent.copy(alpha = 0.68f)
                    else -> Color.Unspecified
                },
                nativePrimaryColor = if (isAccent) activeAccent else Color.Unspecified,
                nativeDarkOverride = isDark,
                darkOverride = isDark,
                nativeTranslucentAccent = isAccent,
                blurRadius = 8.dp,
                lensHeight = 14.dp,
                lensAmount = 18.dp,
                chromaticAberration = false,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = textColor,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BasicText(
                    text = text,
                    style = textStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val colors = if (isAccent) CouiButtonDefaults.primaryColors(activeAccent)
    else CouiButtonDefaults.secondaryColors(dark = isDark, material = materialEnabled)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CouiButton(
            modifier = Modifier.fillMaxWidth(),
            text = text,
            onClick = onClick,
            dark = isDark,
            enabled = effectiveEnabled,
            style = if (isAccent) CouiButtonStyle.Primary else CouiButtonStyle.Secondary,
            colors = colors,
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .size(16.dp),
                strokeWidth = 2.dp,
                color = when {
                    destructive -> Color.White
                    primary -> CouiTheme.colorScheme.onAccent
                    else -> CouiTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
internal fun CampusCouiSegmented(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = true,
    backdrop: Backdrop? = null,
    couiBackdropOverride: com.itos.coui.backdrop.CouiBackdrop? = null,
) {
    val embedded = LocalCampusEmbeddedSettings.current
    val isDark = if (embedded) CouiTheme.isDark else true
    val materialEnabled = LocalCouiMaterialEnabled.current && !AppMaterialPreferences.effectiveSuperPerformance
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials && !AppMaterialPreferences.effectiveSuperPerformance
    val containerFill = when {
        !embedded -> Color(0x28FFFFFF)
        isDark -> Color(0x28FFFFFF)
        else -> Color(0x14000000)
    }
    val indicatorFill = when {
        !embedded -> Color(0x4DFFFFFF)
        isDark -> Color(0x47FFFFFF)
        else -> Color(0xF0FFFFFF)
    }
    if (!usesGlow && backdrop != null && materialEnabled) {
        ControlSegments(
            SegmentControlRequest(
                labels = labels,
                selected = selectedIndex,
                onSelected = onSelected,
                modifier = modifier.fillMaxWidth(),
                dark = isDark,
                height = if (small) 34.dp else 40.dp,
                backdrop = backdrop,
            ),
            highContrast = !embedded,
        )
        return
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val contourEnabled = LocalCouiContourGlowEnabled.current
        val lightUnderlay = LocalCampusLightUnderlay.current
        val surfaceFill = if (isDark) CampusControlTokens.translucentChromeFill(lightUnderlay)
        else Color(0x14000000)
        val lightSurface = if (usesGlow && materialEnabled) {
            rememberCampusGlowLightSurfaceModifier(
                shape = CouiCapsuleShape,
                surfaceColor = surfaceFill,
                contourStyle = CouiContourStyle.MaterialCapsule,
                contourEnabled = contourEnabled,
                lineAlpha = if (isDark) 0.44f else 0.36f,
                innerGlowAlpha = if (isDark) 0.08f else 0.05f,
                edgeWidthDp = 2.0f,
                cornerWeight = 1f,
            )
        } else null
        SegmentedControl(
            modifier = modifier.fillMaxWidth(),
            labels = labels,
            selectedIndex = selectedIndex,
            onSelected = onSelected,
            backdrop = if (lightSurface != null || !materialEnabled) null else couiBackdropOverride,
            dark = isDark,
            small = small,
            containerColor = if (lightSurface != null) Color.Transparent else containerFill,
            indicatorColor = indicatorFill,
            themeTint = if (embedded) CouiTheme.materialTintFor(isDark) else Color.Transparent,
            surfaceModifier = lightSurface,
        )
        return
    }
    val outerHeight = if (small) 34.dp else 40.dp
    val innerHeight = if (small) 30.dp else 36.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(outerHeight)
            .clip(CouiCapsuleShape)
            .background(containerFill)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(innerHeight)
                    .clip(CouiCapsuleShape)
                    .then(if (selected) Modifier.background(indicatorFill) else Modifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelected(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                CouiText(
                    text = label,
                    kind = if (small) CouiTextKind.ItemValue else CouiTextKind.ItemTitle,
                    color = if (selected) CouiTheme.colorScheme.onSurface else CouiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** COUI-Kit Settings-style borderless inline form field inside a [CampusCouiGroup]. */
@Composable
internal fun CampusCouiTextFieldRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    isSecret: Boolean = false,
    secretVisible: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
) {
    val colors = CouiTheme.colorScheme
    val inputStyle = rememberCouiTextStyle(CouiTextKind.Search).copy(color = colors.onSurface)
    val hintStyle = rememberCouiTextStyle(CouiTextKind.Search).copy(color = colors.onSurfaceVariant.copy(alpha = 0.65f))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (label.isNullOrBlank()) 48.dp else 56.dp)
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (!label.isNullOrBlank()) {
                CouiText(
                    text = label,
                    kind = CouiTextKind.GroupTitle,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
            Box(Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = placeholder,
                        style = hintStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = inputStyle,
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = keyboardOptions,
                    visualTransformation = if (isSecret && !secretVisible) PasswordVisualTransformation() else VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
internal fun CampusCouiNoticeGroup(
    text: String,
    backdrop: Backdrop?,
    isError: Boolean = false,
    isSuccess: Boolean = false,
) {
    val icon = when {
        isError -> Icons.Rounded.ErrorOutline
        isSuccess -> Icons.Rounded.CheckCircleOutline
        else -> Icons.Rounded.Info
    }
    val isDark = CouiTheme.isDark
    val tint = when {
        isError -> CampusControlTokens.statusError(isDark)
        isSuccess -> CampusControlTokens.statusSuccess(isDark)
        else -> CampusControlTokens.statusWarning(isDark)
    }
    CampusCouiGroup(backdrop = backdrop, topSpacing = 12.dp) {
        Item(
            icon = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
            iconSize = 20.dp,
            dark = CouiTheme.isDark,
            title = {
                CouiText(
                    text = text,
                    kind = CouiTextKind.ItemSummary,
                    color = CouiTheme.colorScheme.onSurface,
                )
            },
        )
    }
}

@Composable
internal fun CampusCouiBadge(
    label: String,
    tint: Color = CampusControlTokens.AccentSchool,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val badgeColor = if (selected) tint else CouiTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .then(
                if (onClick != null) Modifier.clip(CouiCapsuleShape).clickable(role = Role.Button, onClick = onClick)
                else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        PreferenceBadge(text = label, color = badgeColor)
    }
}

@Composable
internal fun CampusCouiEmptyGroup(
    message: String,
    backdrop: Backdrop?,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    CampusCouiGroup(backdrop = backdrop) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CouiText(
                text = message,
                kind = CouiTextKind.ItemSummary,
                color = CouiTheme.colorScheme.onSurfaceVariant,
            )
            if (actionText != null && onAction != null) {
                CampusCouiButton(
                    text = actionText,
                    onClick = onAction,
                    primary = true,
                )
            }
        }
    }
}

@Composable
internal fun CampusCouiActionBar(
    contentPadding: PaddingValues = PaddingValues(horizontal = CouiPageDefaults.horizontalMargin, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/**
 * Reuses COUI-Kit [SearchBar] (Glow API 34+) or SleepDown's [LiquidSearchBar] (fallback/LiquidGlass),
 * matching the exact Edu Import search dock width (`fullWidth` on phones, `50%` on large screens)
 * and using neutral Control Center frosted glass when hosted in pull-down Campus Life.
 */
@Composable
internal fun CampusFloatingSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val embedded = LocalCampusEmbeddedSettings.current
    val isDark = if (embedded) CouiTheme.isDark else true
    val materialEnabled = LocalCouiMaterialEnabled.current && !AppMaterialPreferences.effectiveSuperPerformance
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials && !AppMaterialPreferences.effectiveSuperPerformance
    val isLargeScreen = rememberHomeAdaptiveMetrics().isLargeScreen
    val sideInset = LocalCampusSecondaryHorizontalInset.current
    val imeLift = LocalCampusImeLift.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val nativeChromeBackdrop = LocalCampusChromeCouiBackdrop.current
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (usesGlow && materialEnabled && Build.VERSION.SDK_INT >= 34 && (nativeChromeBackdrop != null || backdrop != null)) {
            val width = when {
                !embedded && sideInset > 0.dp -> (maxWidth - sideInset * 2).coerceIn(minOf(260.dp, maxWidth), maxWidth)
                isLargeScreen -> (maxWidth * 0.5f).coerceIn(minOf(260.dp, maxWidth), maxWidth)
                else -> maxWidth
            }
            val state = rememberCouiSearchBarState(expanded)
            val source = nativeChromeBackdrop ?: rememberCouiGlassBackdrop(backdrop!!)
            val lightUnderlay = LocalCampusLightUnderlay.current
            // In light-mode Settings, reuse COUI's native SearchBar material over the scrolling list
            // producer instead of a near-white flat tint that blends into the #F0F1F2 page background.
            val lightSurfaceColor = if (isDark) {
                CampusControlTokens.translucentChromeFill(lightUnderlay)
            } else if (!embedded) {
                CampusControlTokens.TranslucentChromeLightFill
            } else null
            BackHandler(expanded) { expanded = false }
            SearchBar(
                modifier = Modifier.width(width),
                state = state,
                query = value,
                onQueryChange = onValueChange,
                onExpandedChange = { expanded = it },
                placeholder = placeholder,
                cancelText = stringResource(if (value.isBlank()) R.string.ui_cancel else R.string.ui_search),
                clearDescription = stringResource(R.string.ui_clear_search),
                dark = isDark,
                backdrop = source,
                themeTint = if (embedded) CouiTheme.materialTintFor(isDark) else Color.Transparent,
                surfaceMaterial = if (!embedded) CampusNeutralControlMaterial.controlMaterial(
                    capsule = true,
                    blurredUnderlay = nativeChromeBackdrop != null,
                ) else null,
                lightweightSurfaceColor = lightSurfaceColor,
                onSearch = { focusManager.clearFocus() },
                onAction = { if (value.isBlank()) expanded = false },
            )
        } else {
            val dockWidth = when {
                !embedded && sideInset > 0.dp -> (maxWidth - sideInset * 2 - 32.dp).coerceAtLeast(260.dp)
                isLargeScreen -> (maxWidth * 0.5f).coerceAtLeast(260.dp)
                else -> (maxWidth - 32.dp).coerceAtLeast(120.dp)
            }
            LiquidSearchBar(
                query = value,
                onQueryChange = onValueChange,
                expanded = expanded || imeLift > 20.dp || value.isNotEmpty(),
                onExpandedChange = { expanded = it },
                placeholder = placeholder,
                actionLabel = stringResource(if (value.isBlank()) R.string.ui_cancel else R.string.ui_search),
                dark = isDark,
                backdrop = if (materialEnabled) backdrop else null,
                modifier = Modifier.width(dockWidth),
            )
        }
    }
}

/**
 * Dropdown preference row reusing SleepDown's public [SettingsDropdownPopup] (anchored
 * morph, COUI-Kit blur/edge/spotlight, slide selection, and [CouiIcons.Popup] trigger chevron).
 */
@Composable
internal fun CampusCouiDropdownItem(
    title: String,
    summary: String?,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    config: ScheduleConfigEntity? = null,
    inline: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    var transferred by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val colors = CouiTheme.colorScheme
    val embedded = LocalCampusEmbeddedSettings.current
    val popupConfig = remember(config, embedded) {
        val base = config ?: defaultConfig()
        if (embedded) base else base.copy(followSystemDarkMode = false, darkMode = true)
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            repeat(2) { withFrameNanos {} }
            transferred = true
        }
    }
    val trigger: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CouiText(
                text = items.getOrElse(selectedIndex) { "" },
                kind = CouiTextKind.ItemValue,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            Icon(
                imageVector = CouiIcons.Popup,
                contentDescription = null,
                tint = Color(if (!embedded || CouiTheme.isDark) 0x4DFFFFFF else 0x42000000),
                modifier = Modifier.padding(start = 4.dp).size(14.dp, 24.dp),
            )
        }
    }
    val toggle = {
        expanded = !expanded
        if (expanded) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
    }
    val active = enabled && items.isNotEmpty()
    val anchor: @Composable () -> Unit = {
        Row(
            modifier = if (inline) Modifier.clickable(enabled = active, role = Role.Button, onClickLabel = title, onClick = toggle)
                .heightIn(min = 36.dp) else Modifier.padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.graphicsLayer { alpha = if (transferred) 0f else 1f }) { trigger() }
            SettingsDropdownPopup(
                items = items,
                selectedIndex = selectedIndex,
                show = expanded,
                backdrop = backdrop,
                config = popupConfig,
                maxHeight = 318.dp,
                onDismiss = { expanded = false },
                onDismissFinished = { transferred = false },
                onSelected = onSelectedIndexChange,
                collapseContent = trigger,
            )
        }
    }
    if (inline) anchor()
    else CampusCouiItem(title = title, summary = summary, enabled = active, onClick = toggle, trailing = anchor)
}

/**
 * Flexible capsule input field rendered with single-pass [CampusControlCardSurface] (pull-down
 * Campus Life neutral frosted glass, directly clipped spotlight + tactile flex) or crisp COUI
 * capsule surface inside opaque Settings cards, avoiding floating caustic overflow and offscreen
 * spotlight blend artifacts.
 */
@Composable
internal fun CampusFlexibleCapsuleInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    label: String? = null,
    isSecret: Boolean = false,
    secretVisible: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val embedded = LocalCampusEmbeddedSettings.current
    val isDark = if (embedded) CouiTheme.isDark else true
    val colors = CouiTheme.colorScheme
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val resolvedBackdrop = LocalCampusButtonBackdrop.current ?: backdrop
    val inputStyle = rememberCouiTextStyle(CouiTextKind.Search).copy(color = colors.onSurface)
    val hintStyle = rememberCouiTextStyle(CouiTextKind.Search).copy(color = colors.onSurfaceVariant.copy(alpha = 0.65f))
    val capsuleShape = CouiCapsuleShape

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!label.isNullOrBlank()) {
            CouiText(
                text = label,
                kind = CouiTextKind.GroupTitle,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
        val fieldContent: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CouiMessageInputBarDefaults.minHeight)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        androidx.compose.foundation.text.BasicText(
                            text = placeholder,
                            style = hintStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = inputStyle,
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = keyboardOptions,
                        visualTransformation = if (isSecret && !secretVisible) PasswordVisualTransformation() else VisualTransformation.None,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                trailing?.invoke()
            }
        }
        if (!embedded) {
            val press = rememberCouiPressMotion()
            val touch = rememberCouiTouchMotion(expanded = !superPerformance)
            CampusControlCardSurface(
                backdrop = resolvedBackdrop,
                highlighted = false,
                dialogCard = false,
                dark = true,
                controlOutline = true,
                cornerRadius = 999.dp,
                cornerWeight = 2f,
                interactiveSpotlight = !superPerformance,
                modifier = Modifier
                    .fillMaxWidth()
                    .couiPressMotion(press, enabled = !superPerformance, cancelOnConsumedMove = true)
                    .couiTouchMotion(touch, expanded = !superPerformance)
                    .graphicsLayer {
                        scaleX = press.scale.value * touch.scaleX.value
                        scaleY = press.scale.value * touch.scaleY.value
                        translationX = touch.translationX.value
                        translationY = touch.translationY.value
                    },
            ) {
                fieldContent()
            }
        } else {
            val press = rememberCouiPressMotion()
            val (observe, light) = rememberCouiSpotlight(
                interactive = !superPerformance && Build.VERSION.SDK_INT >= 33,
                preset = SpotlightPreset.OpaqueMedium2,
                dark = isDark,
                cancelOnConsumedMove = true,
            )
            val surfaceFill = if (isDark) Color(0x24FFFFFF) else Color(0x0D000000)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(observe)
                    .couiPressMotion(press, enabled = !superPerformance, cancelOnConsumedMove = true)
                    .graphicsLayer {
                        scaleX = press.scale.value
                        scaleY = press.scale.value
                    }
                    .clip(capsuleShape)
                    .drawBehind {
                        drawRect(surfaceFill)
                        light?.invoke(this)
                    }
                    .border(0.75.dp, colors.outlineVariant, capsuleShape),
            ) {
                fieldContent()
            }
        }
    }
}

@Composable
internal fun CampusTopBarActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    painter: Painter? = null,
    contentDescription: String,
    loading: Boolean = false,
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    onClick: () -> Unit,
) {
    val embedded = LocalCampusEmbeddedSettings.current
    val isDark = if (embedded) CouiTheme.isDark else true
    val onSurface = CouiTheme.colorScheme.onSurface
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val materialEnabled = LocalCouiMaterialEnabled.current && !AppMaterialPreferences.effectiveSuperPerformance
    val glyph: @Composable () -> Unit = {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = onSurface,
            )
        } else if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = contentDescription,
                tint = onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                modifier = Modifier.size(21.dp),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
    if (materialEnabled && usesGlow && Build.VERSION.SDK_INT >= 34) {
        if (!embedded) {
            CampusGlowCircleButton(
                onClick = onClick,
                enabled = enabled && !loading,
                dark = true,
            ) {
                glyph()
            }
        } else {
            TopAppBarButton(
                onClick = onClick,
                enabled = enabled && !loading,
                style = CouiTopAppBarButtonDefaults.style(dark = isDark),
                themeTint = Color.Unspecified,
            ) {
                glyph()
            }
        }
        return
    }
    if (materialEnabled && !usesGlow && backdrop != null) {
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            enabled = enabled && !loading,
            modifier = Modifier.size(40.dp),
            height = 40.dp,
            shape = Capsule(),
            surfaceColor = if (embedded) Color.Unspecified else Color(0x45494C54),
            contentPadding = PaddingValues(0.dp),
            darkOverride = isDark,
        ) {
            glyph()
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isDark) Color(0x28FFFFFF) else Color(0x14000000))
            .couiButtonFeedback(dark = isDark, interactionSource = source, enabled = enabled && !loading)
            .clickable(source, null, enabled = enabled && !loading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        glyph()
    }
}

@SuppressLint("SimpleDateFormat")
internal fun campusFormatTimestamp(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    return java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timeMs))
}
