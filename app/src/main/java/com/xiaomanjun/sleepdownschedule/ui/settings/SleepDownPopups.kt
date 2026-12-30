package com.xiaomanjun.sleepdownschedule.ui.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogRenderInRootScaffold
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsEnabled

@Composable
internal fun SleepDownLiquidDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    summary: String? = null,
    selectedBadgeText: String? = null,
    insideMargin: PaddingValues = settingsPreferencePadding(),
    maxHeight: Dp = 318.dp,
    compactTextStyle: TextStyle? = null,
    @Suppress("UNUSED_PARAMETER") expanded: Boolean? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") showAnchorPressFeedback: Boolean = true,
    onExpandedChange: (Boolean) -> Unit = {},
    onSelectedIndexChange: (Int) -> Unit
) {
    if (LocalCouiSettingsEnabled.current) {
        CouiSettingsDropdownPreference(
            items, selectedIndex, title, modifier, summary, selectedBadgeText,
            insideMargin, maxHeight, enabled, backdrop, config, onExpandedChange, onSelectedIndexChange,
        )
        return
    }
    // Compact row host (e.g., PersonalizePanel) using our COUI-Kit anchor-morph popup directly.
    val dark = appUsesDarkTheme(config)
    val settingsBackdrop = LocalSettingsPopupBackdrop.current
    val dialogBackdrop = LocalCenteredDialogSceneBackdrop.current
    val completeUnderlayBackdrop = settingsBackdrop ?: dialogBackdrop ?: backdrop
    val renderInRootScaffold = LocalCenteredDialogRenderInRootScaffold.current
    val binding = rememberCouiPopupBackdropSource(completeUnderlayBackdrop)
    val style = rememberCouiPopupMenuStyle(dark)
    var popupExpanded by remember { mutableStateOf(false) }
    var transferred by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val foreground = LocalContentColor.current
    val secondaryColor = foreground.copy(alpha = 0.72f)
    val titleStyle = compactTextStyle ?: MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    val valueStyle = compactTextStyle ?: MaterialTheme.typography.bodyMedium

    LaunchedEffect(popupExpanded) {
        if (popupExpanded) {
            repeat(2) { withFrameNanos {} }
            transferred = true
        }
    }
    fun setExpanded(value: Boolean) {
        if (popupExpanded != value) {
            popupExpanded = value
            onExpandedChange(value)
        }
    }
    val trigger: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = items.getOrNull(selectedIndex).orEmpty(),
                style = valueStyle,
                color = if (enabled) secondaryColor else secondaryColor.copy(alpha = 0.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            Icon(
                imageVector = CouiIcons.Popup,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(14.dp, 24.dp),
                tint = Color(if (dark) 0x4DFFFFFF else 0x42000000),
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled && items.isNotEmpty(),
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    val next = !popupExpanded
                    setExpanded(next)
                    if (next) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                },
            )
            .padding(insideMargin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = if (enabled) foreground else foreground.copy(alpha = 0.38f),
                )
                selectedBadgeText?.let { PreferenceBadge(it) }
            }
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                )
            }
        }
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { alpha = if (transferred) 0f else 1f }) { trigger() }
            CouiMorphDropdownPopup(
                items = items,
                selectedIndex = selectedIndex,
                show = popupExpanded,
                style = style,
                backdrop = binding.source,
                blurEnabled = binding.blurEnabled,
                maxHeight = maxHeight,
                renderInRootScaffold = renderInRootScaffold,
                excludeFromBackdropCapture = binding.needsSceneCapture,
                onDismiss = { setExpanded(false) },
                onDismissFinished = { transferred = false },
                onSelected = onSelectedIndexChange,
                collapseContent = trigger,
            )
        }
    }
}

@Composable
internal fun SleepDownLiquidCascadingPopup(
    show: Boolean,
    items: List<SleepDownLiquidMenuItem>,
    onDismissRequest: () -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    panelMinWidth: Dp = Dp.Unspecified,
    menuMaxHeight: Dp? = null,
    horizontalSafeInset: Dp = 0.dp,
    collapseOnSelection: Boolean = true,
    morphFromAnchor: Boolean = false,
    collapseContent: (@Composable () -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    alignment: CouiPopupAlign = CouiPopupAlign.End,
    morphHorizontalInset: Dp = 7.dp,
    positionProvider: CouiPopupPositionProvider? = null,
) {
    val dark = appUsesDarkTheme(config)
    val style = rememberCouiPopupMenuStyle(dark)
    val settingsBackdrop = LocalSettingsPopupBackdrop.current
    val dialogBackdrop = LocalCenteredDialogSceneBackdrop.current
    val completeUnderlayBackdrop = settingsBackdrop ?: dialogBackdrop ?: backdrop
    val renderInRootScaffold = LocalCenteredDialogRenderInRootScaffold.current
    val binding = rememberCouiPopupBackdropSource(completeUnderlayBackdrop)
    val density = LocalDensity.current
    val resolvedPositionProvider = positionProvider ?: remember(horizontalSafeInset, morphFromAnchor, morphHorizontalInset, density) {
        CouiUpwardPositionProvider(
            horizontalSafeInset = horizontalSafeInset,
            overlapAnchor = morphFromAnchor,
            morphHorizontalInset = if (morphFromAnchor) with(density) { morphHorizontalInset.roundToPx() } else 0,
            morphVerticalInset = if (morphFromAnchor) with(density) { 5.dp.roundToPx() } else 0,
        )
    }
    CouiCascadingMenuPopup(
        show = show,
        items = items,
        style = style,
        backdrop = binding.source,
        blurEnabled = binding.blurEnabled,
        positionProvider = resolvedPositionProvider,
        alignment = alignment,
        minWidth = panelMinWidth,
        maxHeight = menuMaxHeight,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = binding.needsSceneCapture,
        collapseOnSelection = collapseOnSelection,
        morphFromAnchor = morphFromAnchor,
        collapseContent = collapseContent,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    )
}
