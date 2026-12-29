package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.AddMenuLiquidItem
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMenuSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMenuSurfaceRequest
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle
import com.xiaomanjun.sleepdownschedule.model.HomeMode

// The home overflow already draws a liquid droplet from the button into the menu.
// The compact course shortcut keeps its own menu material.
@Composable
internal fun homeMenuSurfaceRenderer(compact: Boolean = false) =
    if (compact || com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesGlowMaterials)
        LocalNativeMenuSurfaceRenderer.current else null

// A cancelled Android gesture can arrive as a consumed synthetic up. Check BEFORE consuming.
internal fun PointerEvent.isMenuRelease(change: PointerInputChange): Boolean =
    type == PointerEventType.Release && changes.size == 1 && change.changedToUp() &&
        (motionEvent?.actionMasked == android.view.MotionEvent.ACTION_UP || motionEvent == null)

@Composable
internal fun HomeAddMenuMorphPanel(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    actions: List<AddMenuAction>,
    homeMode: HomeMode,
    onHomeModeChange: (HomeMode) -> Unit,
    targetSizeProvider: () -> IntSize,
    surfaceAlphaProvider: () -> Float,
    contentAlphaProvider: () -> Float,
    contentBlurRadiusPxProvider: () -> Float = { 0f },
    externalHighlightedIndex: Int = -1,
    retainSurface: Boolean = false,
    warmupSurface: Boolean = false,
    onSurfaceDrawn: () -> Unit = {},
    interactive: Boolean,
    shape: Shape,
    modifier: Modifier,
    showModeSwitch: Boolean = true,
    actionItemHeight: Dp = HomeAddMenuActionItemHeightDp.dp,
    compactActions: Boolean = false,
    shadowEnabled: Boolean = true,
    externalSurface: Boolean = false,
    contentScaleProvider: () -> Float = { 1f },
    contentOffsetProvider: () -> Float = { 0f },
) {
    var highlightedIndex by remember { mutableIntStateOf(-1) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val itemStepPx = with(density) {
        (actionItemHeight + HomeAddMenuActionGapDp.dp).toPx()
    }
    val contentTopPadding = if (compactActions) CourseShortcutContentPaddingDp.dp else HomeAddMenuContentTopPaddingDp.dp
    val modeHeightPx = with(density) { if (showModeSwitch) HomeAddMenuModeHeightDp.dp.toPx() else 0f }
    val actionTopPx = with(density) {
        if (!showModeSwitch) 0f else (
            HomeAddMenuModeHeightDp + HomeAddMenuSectionGapDp * 2f +
                HomeAddMenuDividerHeightDp
            ).dp.toPx()
    }
    val homeStyle = LocalHomeMaterialStyle.current.takeIf { !compactActions }
    val menuConfig = remember(config, homeStyle) {
        if (homeStyle != null) config.copy(wallpaperUri = null) else config
    }
    val lightGlass = glassUsesLightStyle(menuConfig)
    val textColor = homeStyle?.foreground?.let { Color(it) } ?: glassForegroundColor(menuConfig)
    val contentHorizontalPadding = if (compactActions) {
        (CourseShortcutContentPaddingDp + 1f - HomeAddMenuActionColumnInsetDp).dp
    } else {
        (HomeAddMenuConcentricInsetDp - HomeAddMenuActionColumnInsetDp).dp
    }
    val contentTopPaddingPx = with(density) { contentTopPadding.toPx() }
    val contentHorizontalPaddingPx = with(density) { contentHorizontalPadding.toPx() }
    val showSurface by remember(retainSurface, surfaceAlphaProvider, backdrop) {
        derivedStateOf { retainSurface || backdrop == null || surfaceAlphaProvider() > 0.005f }
    }

    fun hitIndex(y: Float): Int {
        if (!interactive) return -1
        // Keep one continuous action hit region below the mode switch. The divider is decoration,
        // not a separate pointer target, and row spacing is assigned to the preceding row.
        return homeAddMenuHitIndex(
            y = y - contentTopPaddingPx,
            modeHeight = modeHeightPx,
            actionTop = actionTopPx,
            actionStep = itemStepPx,
            actionCount = actions.size
        )
    }

    val unifiedMenuGestureModifier = if (interactive) {
        Modifier.pointerInput(actions, homeMode, showModeSwitch, actionItemHeight, compactActions) {
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial
                )
                highlightedIndex = hitIndex(down.position.y)
                down.consume()
                var lastPosition = down.position
                var completedNormally = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                        lastPosition = change.position
                        if (!change.pressed) {
                            completedNormally = event.isMenuRelease(change)
                            change.consume()
                            break
                        }
                        change.consume()
                        val nextIndex = if (change.position.x !in 0f..size.width.toFloat()) {
                            -1
                        } else hitIndex(change.position.y)
                        if (nextIndex != highlightedIndex) {
                            highlightedIndex = nextIndex
                            if (nextIndex in actions.indices) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
                } finally {
                    val index = if (lastPosition.x in 0f..size.width.toFloat()) hitIndex(lastPosition.y) else -1
                    highlightedIndex = -1
                    if (completedNormally) {
                        val innerY = lastPosition.y - contentTopPaddingPx
                        val innerX = lastPosition.x - contentHorizontalPaddingPx
                        val innerWidth = (size.width - contentHorizontalPaddingPx * 2f).coerceAtLeast(1f)
                        if (showModeSwitch && innerY in 0f..modeHeightPx && lastPosition.x in 0f..size.width.toFloat()) {
                            val targetMode = HomeMode.entries[
                                ((innerX / innerWidth) * HomeMode.entries.size)
                                    .toInt()
                                    .coerceIn(HomeMode.entries.indices)
                            ]
                            if (targetMode != homeMode) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHomeModeChange(targetMode)
                            }
                        } else if (index in actions.indices) {
                            actions[index].onClick()
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    @Composable
    fun MenuContent() {
        @Composable
        fun RowScope.ModeTile(mode: HomeMode, iconRes: Int, label: String) {
            val selected = homeMode == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = if (selected) 1f else 0.62f }
                    .clearAndSetSemantics {
                        contentDescription = label
                        this.selected = selected
                        role = androidx.compose.ui.semantics.Role.Tab
                        if (interactive) onClick(label) {
                            if (!selected) onHomeModeChange(mode)
                            true
                        } else disabled()
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(homeActionIconPainter(iconRes, selected = selected), contentDescription = null, modifier = Modifier.size(21.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        Column(
            modifier = Modifier
                .layout { measurable, _ ->
                    val targetSize = targetSizeProvider()
                    val width = targetSize.width.coerceAtLeast(1)
                    val height = targetSize.height.coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(width, height) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    val contentAlpha = contentAlphaProvider()
                    alpha = contentAlpha
                    scaleX = contentScaleProvider()
                    scaleY = scaleX
                    translationY = contentOffsetProvider()
                    val blurPx = if (contentAlpha > 0.01f) {
                        contentBlurRadiusPxProvider()
                    } else {
                        0f
                    }
                    compositingStrategy = if (blurPx > 0.01f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    renderEffect = if (blurPx > 0.01f) {
                        BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    } else {
                        null
                    }
                }
                .then(unifiedMenuGestureModifier)
                .padding(
                    start = contentHorizontalPadding,
                    top = contentTopPadding,
                    end = contentHorizontalPadding,
                    bottom = if (compactActions) CourseShortcutContentPaddingDp.dp else (HomeAddMenuConcentricInsetDp - HomeAddMenuSelectionVerticalInsetDp).dp
                )
        ) {
            CompositionLocalProvider(LocalContentColor provides textColor) {
                if (showModeSwitch) {
                    Row(
                        modifier = Modifier
                            .width(150.dp)
                            .align(Alignment.CenterHorizontally)
                            .height(HomeAddMenuModeHeightDp.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ModeTile(HomeMode.Day, R.drawable.ic_day_view, stringResource(R.string.home_day_view))
                        ModeTile(HomeMode.Week, R.drawable.ic_week_view, stringResource(R.string.home_week_view))
                    }
                    Spacer(Modifier.height(HomeAddMenuSectionGapDp.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(HomeAddMenuDividerHeightDp.dp)
                            .background(textColor.copy(alpha = 0.14f))
                    )
                    Spacer(Modifier.height(HomeAddMenuSectionGapDp.dp))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HomeAddMenuActionColumnInsetDp.dp),
                    verticalArrangement = Arrangement.spacedBy(HomeAddMenuActionGapDp.dp)
                ) {
                    actions.forEachIndexed { index, action ->
                        AddMenuLiquidItem(
                            config = menuConfig,
                            action = action,
                            itemHeight = actionItemHeight,
                            compactCapsule = compactActions,
                            foreground = textColor,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                role = androidx.compose.ui.semantics.Role.Button
                                if (interactive) onClick(action.label) {
                                    action.onClick()
                                    true
                                } else disabled()
                            },
                            highlighted = externalHighlightedIndex == index || highlightedIndex == index
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopEnd
    ) {
        val nativeSurface = homeMenuSurfaceRenderer(compactActions)
        if (externalSurface && nativeSurface == null) {
            MenuContent()
        } else if (showSurface || externalSurface) {
            val surfaceModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val surfaceAlpha = surfaceAlphaProvider()
                    alpha = if (warmupSurface) maxOf(0.001f, surfaceAlpha) else surfaceAlpha
                }
                .drawWithContent {
                    drawContent()
                    onSurfaceDrawn()
                }
            val nativeRendered = nativeSurface?.invoke(
                NativeMenuSurfaceRequest(
                com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest(
                    modifier = surfaceModifier, shape = shape,
                    dark = homeStyle?.dark ?: !lightGlass, renderSurface = !externalSurface, backdrop = backdrop
                ), neutral = homeStyle?.weatherMaterial == true)
            ) { MenuContent() } == true
            if (nativeRendered) {
                // Input and row animation remain with the existing menu host.
            } else if (backdrop != null) {
                LiquidButton(
                    onClick = {},
                    backdrop = backdrop,
                    modifier = surfaceModifier,
                    // Keep the same visual modifier nodes throughout the retained menu session.
                    // The host and unified action gesture still gate input by the actual phase.
                    isInteractive = (retainSurface || interactive) && !externalSurface,
                    clickTargetEnabled = false,
                    surfaceEnabled = !externalSurface,
                    // fillMaxSize already fixes the surface dimensions. Reading the animated
                    // target here used to recompose the entire source menu during handoff.
                    contentPadding = PaddingValues(0.dp),
                    blurRadius = LiquidChrome.popupBlur,
                    lensHeight = LiquidChrome.popupLensHeight,
                    lensAmount = LiquidChrome.lensAmount,
                    darkOverride = !lightGlass,
                    shadowEnabled = shadowEnabled,
                    shadowStyle = LiquidChrome.menuShadow,
                    pressExpansion = if (compactActions) 1.5.dp else 3.dp,
                    highlightRadiusMultiplier = 0.65f,
                    shape = shape,
                    surfaceColor = homeStyle?.let {
                        com.xiaomanjun.sleepdownschedule.core.ui.material.homeMaterialNeutralTint(it.dark)
                    } ?: LiquidChrome.popupTint(!lightGlass)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MenuContent()
                    }
                }
            } else {
                Box(
                    modifier = surfaceModifier.background(
                        color = if (appUsesDarkTheme(config)) Color(0xFF1C1C1E) else Color.White,
                        shape = shape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    MenuContent()
                }
            }
        }
    }
}
