package com.xiaomanjun.sleepdownschedule.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop

/** 挂在触发值所在 Row 内，让 COUI 锚点展开取得实际控件的窗口坐标。 */
@Composable
internal fun SettingsDropdownPopup(
    items: List<String>,
    selectedIndex: Int,
    show: Boolean,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    maxHeight: Dp,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSelected: (Int) -> Unit,
    collapseContent: @Composable () -> Unit,
) {
    val dark = appUsesDarkTheme(config)
    val style = rememberCouiPopupMenuStyle(dark)
    val settingsBackdrop = LocalSettingsPopupBackdrop.current
    val dialogBackdrop = LocalCenteredDialogSceneBackdrop.current
    val effectiveBackdrop = settingsBackdrop ?: dialogBackdrop ?: backdrop
    val binding = rememberCouiPopupBackdropSource(effectiveBackdrop)
    CouiMorphDropdownPopup(
        items = items,
        selectedIndex = selectedIndex,
        show = show,
        style = style,
        backdrop = binding.source,
        blurEnabled = binding.blurEnabled,
        maxHeight = maxHeight,
        renderInRootScaffold = false,
        excludeFromBackdropCapture = binding.needsSceneCapture,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
        onSelected = onSelected,
        collapseContent = collapseContent,
    )
}

/** COUI 负责设置行，改编 COUI 菜单引擎负责锚点展开、面板材质、选中态和滑动选择。 */
@Composable
internal fun CouiSettingsDropdownPreference(
    items: List<String>, selectedIndex: Int, title: String, modifier: Modifier,
    summary: String?, badge: String?, padding: PaddingValues, maxHeight: Dp,
    enabled: Boolean, backdrop: Backdrop?, config: ScheduleConfigEntity,
    onExpandedChange: (Boolean) -> Unit, onSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var transferred by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(expanded) {
        if (expanded) {
            repeat(2) { withFrameNanos {} }
            transferred = true
        }
    }
    fun expand(value: Boolean) {
        if (expanded != value) { expanded = value; onExpandedChange(value) }
    }
    val trigger: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = items.getOrNull(selectedIndex).orEmpty(), kind = CouiTextKind.ItemValue,
                color = CouiTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp))
            Icon(CouiIcons.Popup, null, Modifier.padding(start = 4.dp).size(14.dp, 24.dp),
                tint = Color(if (CouiTheme.isDark) 0x4DFFFFFF else 0x42000000))
        }
    }
    Box(modifier) {
        Item(enabled = enabled && items.isNotEmpty(),
            contentPadding = padding,
            onClick = {
                expand(!expanded)
                if (expanded) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            },
            trailing = {
                Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.graphicsLayer { alpha = if (transferred) 0f else 1f }) { trigger() }
                    SettingsDropdownPopup(items = items, selectedIndex = selectedIndex,
                        show = expanded, backdrop = backdrop, config = config, maxHeight = maxHeight,
                        onDismiss = { expand(false) }, onDismissFinished = { transferred = false },
                        onSelected = onSelected, collapseContent = trigger)
                }
            }, summary = summary?.takeIf { it.isNotBlank() }?.let { {
                Text(text = it, kind = CouiTextKind.ItemSummary,
                    color = CouiTheme.colorScheme.onSurfaceVariant)
            } }) {
            Row {
                Text(text = title, kind = CouiTextKind.ItemTitle, modifier = Modifier.weight(1f, false))
                badge?.let { PreferenceBadge(it) }
            }
        }
    }
}
