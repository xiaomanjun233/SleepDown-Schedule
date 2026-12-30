package com.xiaomanjun.sleepdownschedule.ui.designsystem
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalButtonMaterial
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidPanel
import com.sleepdown.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.glass.ui.*

enum class LiquidDialogSize {
    Standard,
    Compact
}

enum class LiquidAlertActionStyle {
    Primary,
    Secondary,
    Destructive,
    Cancel
}

/** Vertical actions: colored recommendation first, ordinary/destructive actions next, cancel last. */
internal fun LiquidAlertActionStyle.verticalOrder(): Int = when (this) {
    LiquidAlertActionStyle.Primary -> 0
    LiquidAlertActionStyle.Secondary -> 1
    LiquidAlertActionStyle.Destructive -> 2
    LiquidAlertActionStyle.Cancel -> 3
}

data class LiquidAlertAction(
    val label: String,
    val style: LiquidAlertActionStyle,
    val enabled: Boolean = true,
    val dismissOnClick: Boolean = true,
    val onClick: () -> Unit
)

@Composable
fun LiquidDialogSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    size: LiquidDialogSize = LiquidDialogSize.Standard,
    blurRadius: Dp = LiquidChrome.overlayBlur,
    followGlassContrast: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val windowSize = with(density) {
        LocalWindowInfo.current.containerSize.let { DpSize(it.width.toDp(), it.height.toDp()) }
    }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val safeHeight = (
        windowSize.height -
            safeInsets.calculateTopPadding() -
            safeInsets.calculateBottomPadding() -
            32.dp
        ).coerceAtLeast(280.dp)
    val dialogWidth = (windowSize.width * 0.92f).coerceAtMost(SleepDownDesignTokens.Dialog.MaxWidth)
    val dialogMaxHeight = (safeHeight * 0.82f).coerceAtMost(SleepDownDesignTokens.Dialog.MaxHeight)
    val shape = RoundedRectangle(SleepDownDesignTokens.Dialog.ContainerCorner)
    // Most full dialogs own an opaque-enough material layer and therefore follow the app theme.
    // Home destinations can opt into the sampled glass domain when the wallpaper remains the
    // visible material behind the whole form.
    val dark = if (followGlassContrast) {
        !glassUsesLightStyle(config)
    } else {
        appUsesDarkTheme(config)
    }
    val textColor = if (followGlassContrast) {
        sleepDownGlassForegroundColor(config)
    } else if (dark) {
        Color.White
    } else {
        Color(0xFF111111)
    }
    val surfaceColor = LiquidChrome.overlayTint(dark)
    val panelModifier = modifier
        .width(dialogWidth)
        .then(
            if (size == LiquidDialogSize.Standard) {
                Modifier.height(dialogMaxHeight)
            } else {
                Modifier.heightIn(max = dialogMaxHeight)
            }
        )

    val panelContent: @Composable BoxScope.() -> Unit = {
        CompositionLocalProvider(LocalContentColor provides textColor) {
            Box(
                modifier = (if (size == LiquidDialogSize.Standard) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .clip(shape),
                content = content
            )
        }
    }

    if (!com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion()) {
        com.xiaomanjun.sleepdownschedule.glass.ui.MorphDialogSurface(
            surfaceColor = surfaceColor, shape = shape, modifier = panelModifier,
            backdrop = backdrop, blurRadius = blurRadius,
            lensHeight = LiquidChrome.overlayLensHeight,
            lensAmount = LiquidChrome.overlayLensAmount,
            darkOverride = dark,
            containerOptics = true
        ) { panelContent() }
    } else if (backdrop != null) {
        LiquidPanel(
            backdrop = backdrop,
            modifier = panelModifier,
            shape = shape,
            surfaceColor = surfaceColor,
            blurRadius = blurRadius,
            darkOverride = dark,
            content = panelContent
        )
    } else {
        Box(
            modifier = panelModifier
                .clip(shape)
                .background(if (dark) Color(0xFF1E1E1E) else Color.White),
            content = panelContent
        )
    }
}

@Composable
fun CenterLiquidDialog(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    size: LiquidDialogSize = LiquidDialogSize.Standard,
    followGlassContrast: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalControlDialogSurface.current) {
        Column(modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SleepDownDesignTokens.Dialog.ContentSpacing),
            content = content)
        return
    }
    LiquidDialogSurface(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        size = size,
        followGlassContrast = followGlassContrast
    ) {
        Column(
            modifier = if (size == LiquidDialogSize.Standard) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SleepDownDesignTokens.Dialog.ContentSpacing),
            content = content
        )
    }
}

@Composable
fun LiquidDialogHeader(
    title: String,
    onDismiss: () -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    buttonBlurRadius: Dp = LiquidChrome.blur,
    buttonLightStyleOverride: Boolean? = null,
    onConfirm: (() -> Unit)? = null
) {
    val inheritedContentColor = LocalContentColor.current
    val titleColor = if (inheritedContentColor == Color.Unspecified) {
        sleepDownPanelForegroundColor(config)
    } else {
        inheritedContentColor
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SleepDownDesignTokens.Dialog.HeaderHeight)
            .padding(horizontal = SleepDownDesignTokens.Dialog.HorizontalPadding)
    ) {
        DialogLiquidButton(
            backdrop,
            stringResource(R.string.ui_cancel),
            onDismiss,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(y = 4.dp),
            role = DialogButtonRole.Cancel,
            blurRadius = buttonBlurRadius,
            lightStyleOverride = buttonLightStyleOverride
        )
        Text(
            text = title,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 4.dp)
                .padding(horizontal = 58.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            maxLines = 1
        )
        if (onConfirm != null) {
            DialogLiquidButton(
                backdrop,
                stringResource(R.string.ui_done),
                onConfirm,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(y = 4.dp),
                role = DialogButtonRole.Confirm,
                blurRadius = buttonBlurRadius,
                lightStyleOverride = buttonLightStyleOverride
            )
        }
    }
}

@Composable
fun ColumnScope.LiquidDialogBody(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = SleepDownDesignTokens.Dialog.HorizontalPadding),
        content = content
    )
}

@Composable
fun LiquidDialogFooter(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = SleepDownDesignTokens.Dialog.HorizontalPadding,
                vertical = SleepDownDesignTokens.Field.SingleLineVerticalPadding
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun LiquidDialogChoiceCard(
    title: String,
    selected: Boolean,
    config: ScheduleConfigEntity,
    onClick: () -> Unit,
    description: String = "",
    badgeText: String? = null
) {
    val foreground = sleepDownPanelForegroundColor(config)
    val dark = appUsesDarkTheme(config)
    val accent = controlAccentColor(Color(0xFF0A84FF))
    val optionSelected = selected
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = optionSelected
            },
        shape = RoundedRectangle(
            cornerRadius = SleepDownDesignTokens.CenteredDialog.Corner -
                SleepDownDesignTokens.CenteredDialog.ContentPadding -
                SleepDownDesignTokens.CenteredDialog.AlertTextHorizontalInset,
            style = RoundedCornerStyle.Continuous
        ),
        color = if (selected) {
            accent.copy(alpha = if (dark) 0.24f else 0.13f)
        } else {
            foreground.copy(alpha = if (dark) 0.09f else 0.055f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent.copy(alpha = 0.88f) else foreground.copy(alpha = 0.14f)
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = foreground, style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold)
                badgeText?.let {
                    Text(it, color = accent, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 4.dp).clip(Capsule())
                            .background(accent.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                if (description.isNotBlank()) {
                    Text(description, color = foreground.copy(alpha = 0.62f),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(
                modifier = Modifier.size(20.dp).clip(Capsule())
                    .background(if (selected) accent else foreground.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(Modifier.size(8.dp).clip(Capsule()).background(Color.White))
                }
            }
        }
    }
}

@Composable
private fun LiquidAlertContent(
    title: String,
    message: String,
    actions: List<LiquidAlertAction>,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    messageMaxHeight: Dp,
    scrollableMessageContent: Boolean,
    messageContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Alerts own their material tint, so their foreground must follow that stable surface rather
    // than the wallpaper behind the dim layer.
    val foreground = sleepDownPanelForegroundColor(config)
    // One- and two-action alerts share the accepted single-row action layout. Only their
    // single-line copy path tightens; action geometry and bottom/side insets stay unchanged.
    var messageLineCount by remember(message) { mutableStateOf(0) }
    val messageSingleLine = messageLineCount == 1
    val compact = actions.size <= 2
    val compactSingleLine = compact && messageSingleLine
    val copyLift = if (messageLineCount == 2) {
        -SleepDownDesignTokens.CenteredDialog.ThreeLineAlertTextLift
    } else {
        0.dp
    }
    Column(
        modifier = modifier.padding(
            top = (if (compactSingleLine) {
                SleepDownDesignTokens.CenteredDialog.CompactAlertTopInset
            } else if (compact) {
                SleepDownDesignTokens.CenteredDialog.CompactMultilineAlertTopInset
            } else {
                SleepDownDesignTokens.CenteredDialog.AlertTopInset
            }) -
                SleepDownDesignTokens.CenteredDialog.AlertVerticalPadding
        )
    ) {
        Text(
            text = title,
            modifier = Modifier
                .offset(y = copyLift)
                .padding(
                    horizontal = SleepDownDesignTokens.CenteredDialog.AlertTextHorizontalInset
                ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = foreground
        )
        Spacer(
            Modifier.height(
                if (compactSingleLine) {
                    SleepDownDesignTokens.CenteredDialog.CompactTitleContentSpacing
                } else if (compact) {
                    SleepDownDesignTokens.CenteredDialog.CompactMultilineTitleContentSpacing
                } else {
                    SleepDownDesignTokens.CenteredDialog.TitleContentSpacing
                }
            )
        )
        if (messageContent != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = SleepDownDesignTokens.CenteredDialog.AlertTextHorizontalInset
                    )
                    .then(if (scrollableMessageContent) Modifier.weight(1f, fill = false) else Modifier)
                    .heightIn(max = messageMaxHeight)
                    .then(if (scrollableMessageContent) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            ) {
                messageContent()
            }
        } else {
            Text(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = copyLift)
                    .padding(
                        horizontal = SleepDownDesignTokens.CenteredDialog.AlertTextHorizontalInset
                    )
                    .heightIn(max = messageMaxHeight)
                    .verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                color = foreground.copy(alpha = 0.68f),
                onTextLayout = { result -> messageLineCount = result.lineCount }
            )
        }
        Spacer(
            Modifier.height(
                if (messageSingleLine) {
                    if (compact) {
                        SleepDownDesignTokens.CenteredDialog.CompactSingleLineActionSpacing
                    } else {
                        SleepDownDesignTokens.CenteredDialog.AlertSingleLineActionSpacing
                    }
                } else {
                    if (compact) {
                        SleepDownDesignTokens.CenteredDialog.CompactMessageActionSpacing
                    } else {
                        SleepDownDesignTokens.CenteredDialog.MessageActionSpacing
                    }
                }
            )
        )
        LiquidAlertActions(
            actions = actions,
            backdrop = backdrop,
            config = config
        )
    }
}

@Composable
fun LiquidAlertActions(
    actions: List<LiquidAlertAction>,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier
) {
    require(actions.size in 1..3) { "LiquidAlertActions supports one to three actions" }
    LocalControlDialogActionBar.current?.let { render ->
        render(actions, modifier)
        return
    }
    if (actions.size <= 2) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                SleepDownDesignTokens.CenteredDialog.ActionSpacing
            )
        ) {
            actions.forEach { action ->
                LiquidAlertActionButton(action, backdrop, config, Modifier.weight(1f))
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(
                SleepDownDesignTokens.CenteredDialog.ActionSpacing
            )
        ) {
            actions.forEach { action ->
                LiquidAlertActionButton(action, backdrop, config, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun LiquidAlertDialog(
    title: String,
    message: String,
    actions: List<LiquidAlertAction>,
    config: ScheduleConfigEntity,
    onDismissRequest: () -> Unit,
    messageMaxHeight: Dp = 240.dp,
    scrollableMessageContent: Boolean = false,
    useWindowBackdrop: Boolean = true,
    messageContent: (@Composable () -> Unit)? = null
) {
    ControlAlertDialog(AlertDialogRequest(
        title, message, actions, appUsesDarkTheme(config), onDismissRequest,
        messageMaxHeight, scrollableMessageContent, messageContent, useWindowBackdrop = useWindowBackdrop,
    ))
}

@Composable
private fun LiquidAlertActionButton(
    action: LiquidAlertAction,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier
) {
    val baseContentColor = when (action.style) {
        LiquidAlertActionStyle.Primary -> Color.White
        LiquidAlertActionStyle.Secondary, LiquidAlertActionStyle.Cancel -> sleepDownPanelForegroundColor(config)
        LiquidAlertActionStyle.Destructive -> Color(0xFFFF453A)
    }
    val contentColor = baseContentColor.copy(alpha = if (action.enabled) 1f else 0.38f)
    val dark = appUsesDarkTheme(config)
    val baseSurfaceColor = when (action.style) {
        LiquidAlertActionStyle.Primary -> controlAccentColor(
            if (dark) Color(0xFF099AFF) else Color(0xFF0A84FF)
        ).copy(alpha = if (dark) 0.82f else 0.90f)
        LiquidAlertActionStyle.Secondary, LiquidAlertActionStyle.Cancel -> if (dark) {
            Color(0xFF363639).copy(alpha = 0.76f)
        } else {
            Color(0xFFD6D9DF).copy(alpha = 0.80f)
        }
        // Destructive actions share the same neutral glass as secondary actions. Their red label
        // is the only destructive accent, matching the reference alert behavior.
        LiquidAlertActionStyle.Destructive -> if (dark) {
            Color(0xFF363639).copy(alpha = 0.76f)
        } else {
            Color(0xFFD6D9DF).copy(alpha = 0.80f)
        }
    }
    val surfaceColor = if (action.enabled) {
        baseSurfaceColor
    } else {
        baseSurfaceColor.copy(alpha = (baseSurfaceColor.alpha * 0.45f).coerceAtLeast(0.12f))
    }
    val shape = Capsule()
        LiquidButton(
            onClick = if (action.enabled) action.onClick else ({ }),
            enabled = action.enabled,
            nativePrimaryColor = if (action.style == LiquidAlertActionStyle.Primary) MaterialTheme.colorScheme.primary else Color.Unspecified,
            nativeDarkOverride = dark,
            backdrop = backdrop,
            modifier = modifier,
            isInteractive = false,
            staticPressDimAlpha = 0.12f,
            height = SleepDownDesignTokens.CenteredDialog.ActionHeight,
            shape = shape,
            surfaceColor = surfaceColor,
            contentPadding = PaddingValues(horizontal = 16.dp),
            blurRadius = 12.dp,
            lensHeight = 4.dp,
            lensAmount = 6.dp,
            chromaticAberration = false,
            shadowEnabled = false,
            highlightEnabled = false
        ) {
            Text(
                text = action.label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
}

enum class DialogButtonRole { Neutral, Confirm, Cancel }

@Composable
fun DialogLiquidButton(
    backdrop: Backdrop?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: DialogButtonRole = DialogButtonRole.Neutral,
    iconRes: Int? = null,
    blurRadius: Dp = LiquidChrome.blur,
    destructiveFilled: Boolean = false,
    monochromeNeutral: Boolean = false,
    lightStyleOverride: Boolean? = null,
    highContrast: Boolean = false,
    roundIcon: Boolean = false,
    shadowEnabled: Boolean = true,
    shadowStyle: Shadow = Shadow.Default,
    height: Dp = 40.dp,
    horizontalPadding: Dp = 18.dp,
    enabled: Boolean = true,
    content: (@Composable () -> Unit)? = null
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useMonochromeNeutral = role == DialogButtonRole.Neutral && monochromeNeutral
    val materialForeground = LocalNativeMaterialForeground.current
    val controlDark = lightStyleOverride?.not()
        ?: materialForeground.takeUnless { it == Color.Unspecified }?.let { it.luminance() > 0.5f }
        ?: LocalContentColor.current.takeUnless { it == Color.Unspecified }?.let { it.luminance() > 0.5f }
        ?: darkTheme
    val useRoundIcon = roundIcon && role != DialogButtonRole.Neutral
    val resolvedIconRes = iconRes ?: when {
        useRoundIcon && role == DialogButtonRole.Cancel -> R.drawable.ic_close
        useRoundIcon && role == DialogButtonRole.Confirm -> R.drawable.ic_check
        else -> null
    }
    val glow = LocalButtonMaterial.current != null
    val glowOpaque = glow && !com.itos.coui.theme.LocalCouiMaterialEnabled.current
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val neutralFlat = (superPerformance || glowOpaque) && !highContrast && role != DialogButtonRole.Confirm && !destructiveFilled
    val textColor = if (glow) {
        if (role == DialogButtonRole.Confirm || destructiveFilled || controlDark) Color.White else Color.Black
    } else if (neutralFlat) {
        if (controlDark) Color.White else Color.Black
    } else if (highContrast) Color.White else when (role) {
        DialogButtonRole.Confirm -> Color.White
        DialogButtonRole.Cancel -> Color.White
        DialogButtonRole.Neutral -> if (useMonochromeNeutral) {
            if (controlDark) Color.White else Color.Black
        } else MaterialTheme.colorScheme.primary
    }
    val surfaceColor = if (neutralFlat) com.xiaomanjun.sleepdownschedule.glass.flatControlColor(controlDark) else if (highContrast) {
        Color.Black.copy(alpha = if (controlDark) 0.62f else 0.52f)
    } else when (role) {
        DialogButtonRole.Confirm -> controlAccentColor(
            if (com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsEnabled.current)
                MaterialTheme.colorScheme.primary else Color(0xFF0A84FF))
            .copy(alpha = if (glowOpaque) 1f else 0.82f)
        DialogButtonRole.Cancel -> if (destructiveFilled) {
            Color(0xFFFF453A).copy(alpha = if (glowOpaque) 1f else 0.78f)
        } else {
            Color.Black.copy(alpha = if (controlDark) 0.42f else 0.30f)
        }
        DialogButtonRole.Neutral -> if (useMonochromeNeutral) {
            (if (controlDark) Color.Black else Color.White)
                .copy(alpha = if (controlDark) 0.46f else 0.62f)
        } else Color.Transparent
    }
        LiquidButton(
            onClick = { if (enabled) onClick() },
            backdrop = backdrop,
            modifier = (if (useRoundIcon) modifier.size(42.dp) else modifier)
                .semantics { if (!enabled) disabled() },
            enabled = enabled,
            clickTargetEnabled = true,
            nativePrimaryColor = when {
                destructiveFilled -> Color(0xFFFF453A)
                role == DialogButtonRole.Confirm -> MaterialTheme.colorScheme.primary
                else -> Color.Unspecified
            },
            nativeDarkOverride = controlDark,
            isInteractive = enabled,
            height = if (useRoundIcon) 42.dp else height,
            surfaceColor = surfaceColor,
            flatOpacity = 0.90f,
            contentPadding = if (useRoundIcon) PaddingValues(0.dp) else PaddingValues(horizontal = horizontalPadding),
            blurRadius = blurRadius,
            lensHeight = LiquidChrome.lensHeight,
            lensAmount = LiquidChrome.lensAmount,
            chromaticAberration = false,
            shadowEnabled = shadowEnabled,
            shadowStyle = shadowStyle
        ) {
            if (content != null) content() else {
                resolvedIconRes?.let {
                    Icon(painterResource(it), contentDescription = label, modifier = Modifier.size(20.dp), tint = textColor.copy(alpha = if (enabled) 1f else 0.38f))
                }
                if (!useRoundIcon) {
                    Text(
                        label,
                        color = textColor.copy(alpha = if (enabled) 1f else 0.38f),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
}

@Composable
fun DialogCapsuleField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    minLines: Int = 1,
    cornerRadius: Dp? = null,
    fieldTextColor: Color? = null,
    fieldLightStyleOverride: Boolean? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = if (minLines == 1) ImeAction.Done else ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = if (keyboardType == KeyboardType.Password)
        PasswordVisualTransformation() else VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val materialForeground = LocalNativeMaterialForeground.current
    val requestedForeground = fieldTextColor
        ?: materialForeground.takeUnless { it == Color.Unspecified }
        ?: LocalContentColor.current.takeUnless { it == Color.Unspecified }
    val dark = fieldLightStyleOverride?.not()
        ?: requestedForeground?.let { it.luminance() > 0.5f }
        ?: appUsesDarkTheme(config)
    val fieldBase = if (dark) Color(0xFF2C2C2E) else Color.White
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val background = if (superPerformance) com.xiaomanjun.sleepdownschedule.glass.flatControlColor(dark)
        else fieldBase.copy(alpha = if (dark) 0.54f else 0.70f)
    val fieldShape = RoundedRectangle(cornerRadius ?: if (minLines == 1)
        SleepDownDesignTokens.Field.SingleLineCorner else SleepDownDesignTokens.Field.MultiLineCorner)
    val foreground = requestedForeground ?: if (dark) Color.White else Color(0xFF111111)
    val textColor = if (enabled) foreground else foreground.copy(alpha = foreground.alpha * 0.48f)
    val verticalPadding = if (minLines == 1) SleepDownDesignTokens.Field.SingleLineVerticalPadding
        else SleepDownDesignTokens.Field.MultiLineVerticalPadding
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        minLines = minLines,
        singleLine = minLines == 1,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction
        ),
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
        cursorBrush = SolidColor(textColor),
        modifier = modifier
            .clip(fieldShape)
            .background(background)
            .then(if (superPerformance) Modifier.border(1.dp,
                com.xiaomanjun.sleepdownschedule.glass.flatControlBorder(dark), fieldShape) else Modifier)
            .padding(
                horizontal = SleepDownDesignTokens.Field.HorizontalPadding,
                vertical = if (trailingContent == null) verticalPadding else 0.dp
            ),
        decorationBox = { innerTextField ->
            val input: @Composable () -> Unit = {
                Box {
                    if (value.isBlank()) {
                        Text(
                            placeholder,
                            color = textColor.copy(alpha = 0.52f),
                            maxLines = if (minLines == 1) 1 else 2,
                            overflow = TextOverflow.Clip
                        )
                    }
                    innerTextField()
                }
            }
            if (trailingContent == null) input() else {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).padding(vertical = verticalPadding)) { input() }
                    trailingContent()
                }
            }
        }
    )
}
