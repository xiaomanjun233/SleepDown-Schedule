package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.menu.Menu
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuPlacement
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import com.xiaomanjun.sleepdownschedule.core.ui.material.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import kotlin.math.roundToInt

@Composable
private fun rememberCouiMenuBlurOverride(): Boolean {
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    return !AppMaterialPreferences.effectiveSuperPerformance &&
        (!usesGlow || GlowMaterialPreferences.visualBlurEnabled)
}

@Composable
private fun List<AddMenuAction>.couiItems() = mapIndexed { index, action ->
    CouiMenuItem(index, action.label, icon = action.imageVector,
        iconPainter = if (action.imageVector == null) action.iconRes?.let { homeActionIconPainter(it) } else null,
        iconTint = action.iconTint, textColor = action.textTint, checked = action.checked)
}

@Composable
private fun actionMenuStyle(dark: Boolean, placement: CouiMenuPlacement) =
    CouiMenuDefaults.style(dark).copy(
        placement = placement,
        itemShape = CouiCapsuleShape,
        pressMaskOnForeground = true,
        itemTextStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp,
            fontWeight = FontWeight.Normal, letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true)),
    )

/** 动作即时提交。分类等复选项可以在同一次展开中连续调整。 */
@Composable
internal fun GlowOverflowMenuButton(dark: Boolean, interactive: Boolean, actions: List<AddMenuAction>,
    modifier: Modifier, containerColor: Color = Color.Unspecified, menuWidth: Dp = 196.dp,
    keepOpenOnSelection: Boolean = false,
    content: @Composable (onClick: () -> Unit) -> Unit) {
    var mounted by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var shownActions by remember { mutableStateOf(emptyList<AddMenuAction>()) }
    val latestActions by rememberUpdatedState(actions)
    val displayedActions = if (expanded && keepOpenOnSelection) actions else shownActions
    val items = displayedActions.couiItems()
    val onBounds = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeOverflowMenuBounds.current
    Box(modifier) {
        content {
            if (interactive && latestActions.isNotEmpty() && !submitted) {
                if (!mounted) shownActions = latestActions.toList()
                mounted = true
                expanded = true
            }
        }
        if (mounted) {
            val style = actionMenuStyle(dark, CouiMenuPlacement.AnchorCenter)
            val blurOverride = rememberCouiMenuBlurOverride()
            Menu(modifier = if (menuWidth.isSpecified) Modifier.width(menuWidth) else Modifier,
                expanded = expanded, items = items,
                style = if (containerColor.isSpecified) style.copy(colors = style.colors.copy(container = containerColor)) else style,
                offset = DpOffset(0.dp, 8.dp),
                onDismissRequest = {
                    shownActions = displayedActions
                    expanded = false
                },
                onItemClick = { item ->
                    val action = displayedActions.getOrNull(item.value)
                    if (expanded && !submitted && action != null) {
                        if (!keepOpenOnSelection) {
                            submitted = true
                            expanded = false
                        }
                        action.onClick()
                    }
                },
                onDismissFinished = {
                    submitted = false
                    mounted = false
                }, onMenuPositioned = { onBounds?.invoke(it) },
                blurOverride = blurOverride)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { submitted = false; expanded = false; mounted = false }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

@Composable
internal fun GlowCourseShortcutMenu(session: Any, bounds: Rect, dark: Boolean,
    actions: List<AddMenuAction>, closing: Boolean, onDismiss: () -> Unit,
    bindDismiss: (((() -> Unit) -> Unit)?) -> Unit, anchorFraction: Float) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val placement = when {
        (anchorFraction > 0.5f) != rtl -> CouiMenuPlacement.AnchorEnd
        else -> CouiMenuPlacement.AnchorStart
    }
    var expanded by remember(session) { mutableStateOf(true) }
    var finished by remember(session) { mutableStateOf(false) }
    var waiter by remember(session) { mutableStateOf<(() -> Unit)?>(null) }
    var submitted by remember(session) { mutableStateOf(false) }
    val latestBind by rememberUpdatedState(bindDismiss)
    val latestActions by rememberUpdatedState(actions)
    val items = actions.couiItems()
    val blurOverride = rememberCouiMenuBlurOverride()
    // 真实布局把课程的 root 坐标换成窗口坐标，适用于横屏、分屏和系统安全区。
    Box(Modifier.absoluteOffset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
        .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })) {
        Menu(modifier = Modifier.width(196.dp), expanded = expanded && !closing, items = items,
            style = actionMenuStyle(dark, placement), offset = DpOffset(0.dp, 8.dp),
            onDismissRequest = onDismiss,
            onItemClick = { item ->
                if (!closing && expanded && !submitted) {
                    submitted = true
                    expanded = false
                    latestActions.getOrNull(item.value)?.onClick?.invoke()
                }
            },
            onDismissFinished = {
                finished = true
                val done = waiter
                waiter = null
                done?.invoke()
            },
            blurOverride = blurOverride)
    }
    DisposableEffect(session) {
        latestBind { after ->
            if (finished) after() else { waiter = after; expanded = false }
        }
        onDispose {
            latestBind(null)
            val done = waiter
            waiter = null
            done?.invoke()
        }
    }
}
