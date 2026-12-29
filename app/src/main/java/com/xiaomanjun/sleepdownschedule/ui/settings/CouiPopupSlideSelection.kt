package com.xiaomanjun.sleepdownschedule.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.itos.coui.menu.CouiMenuPanelMetrics
import com.itos.coui.menu.CouiMenuSelectionIndicator
import com.itos.coui.menu.CouiMenuSelectionRow
import com.itos.coui.menu.CouiMenuStyle
import com.itos.coui.menu.couiMenuPanelScrollBar
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Shared slide-selection state across primary & secondary panels with COUI spring indicator tracking. */
internal class CouiPopupSlideState {
    class Viewport(val canScroll: () -> Boolean) {
        var coordinates: LayoutCoordinates? = null
        var contentCoordinates: LayoutCoordinates? = null
        var active: () -> Boolean = { true }
        var indicatorSession = mutableIntStateOf(0)
        var indicatorKey = mutableStateOf<Any?>(null)

        fun restartIndicator() {
            indicatorSession.intValue++
        }

        fun clearIndicator() {
            indicatorKey.value = null
            indicatorSession.intValue++
        }

        fun accepts(window: Offset): Boolean = active() && !canScroll() &&
            coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.contains(window) == true
    }

    class Item(
        val key: Any,
        var enabled: Boolean,
        var activate: () -> Unit,
    ) {
        var coordinates: LayoutCoordinates? = null
        var viewport: Viewport? = null
        var onHover: (() -> Unit)? = null
        var topInContentPx by mutableIntStateOf(0)
        var heightPx by mutableIntStateOf(0)
    }

    val items = linkedMapOf<Any, Item>()
    var highlighted by mutableStateOf<Any?>(null)
    var coordinates: LayoutCoordinates? = null
    var pointer by mutableStateOf<Offset?>(null)
    var hoverOrigin: Offset? = null

    fun hit(position: Offset): Any? {
        val host = coordinates?.takeIf { it.isAttached } ?: return null
        val window = host.localToWindow(position)
        return items.entries.lastOrNull { (_, item) ->
            item.enabled && item.viewport?.accepts(window) == true &&
                item.coordinates?.takeIf { it.isAttached }?.boundsInWindow()?.contains(window) == true
        }?.key
    }

    fun updateHighlight(next: Any?) {
        val prev = highlighted
        if (prev == next) return
        val prevViewport = prev?.let { items[it]?.viewport }
        val nextViewport = next?.let { items[it]?.viewport }
        if (next != null && nextViewport != null) {
            if (prev == null || prevViewport !== nextViewport) {
                nextViewport.restartIndicator()
            }
            nextViewport.indicatorKey.value = next
        }
        highlighted = next
    }
}

internal val LocalCouiSlideState = staticCompositionLocalOf<CouiPopupSlideState?> { null }
internal val LocalCouiSlideViewport = staticCompositionLocalOf<CouiPopupSlideState.Viewport?> { null }
internal val LocalCouiSlideActive = staticCompositionLocalOf<() -> Boolean> { { true } }
internal val LocalCouiInputEnabled = staticCompositionLocalOf { true }

internal fun Modifier.couiSlideSelectionInput(
    state: CouiPopupSlideState,
    haptic: HapticFeedback,
): Modifier = onGloballyPositioned { state.coordinates = it }
    .pointerInput(state, haptic) {
        coroutineScope {
            val hoverJob = launch {
                snapshotFlow { state.highlighted }.collectLatest { key ->
                    val item = key?.let { state.items[it] } ?: return@collectLatest
                    if (item.onHover == null) return@collectLatest
                    delay(350)
                    val point = state.pointer ?: return@collectLatest
                    if (state.hit(point) == key && state.hoverOrigin == null) {
                        state.hoverOrigin = point
                        state.updateHighlight(null)
                        item.onHover?.invoke()
                    }
                }
            }
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val initialItem = state.hit(down.position) ?: return@awaitEachGesture
                    state.pointer = down.position
                    state.hoverOrigin = null
                    state.updateHighlight(initialItem)
                    down.consume()
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            state.pointer = change.position
                            if (state.hoverOrigin?.let { (change.position - it).getDistance() > viewConfiguration.touchSlop } == true) {
                                state.hoverOrigin = null
                            }
                            val next = if (state.hoverOrigin == null) state.hit(change.position) else null
                            if (next != state.highlighted) {
                                state.updateHighlight(next)
                                if (next != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val released = change.changedToUpIgnoreConsumed()
                            change.consume()
                            if (!change.pressed) {
                                val action = if (released) next?.let { state.items[it] }?.takeIf { it.enabled }?.activate else null
                                state.updateHighlight(null)
                                state.pointer = null
                                action?.invoke()
                                break
                            }
                        }
                    } finally {
                        state.updateHighlight(null)
                        state.pointer = null
                        state.hoverOrigin = null
                    }
                }
            } finally {
                hoverJob.cancel()
            }
        }
    }

@Composable
internal fun CouiPopupColumn(
    style: CouiMenuStyle,
    minWidth: Dp,
    maxWidth: Dp,
    expanded: Boolean,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    val inheritedSlide = LocalCouiSlideState.current
    val slide = remember(inheritedSlide) { inheritedSlide ?: CouiPopupSlideState() }
    val viewport = remember(scrollState) { CouiPopupSlideState.Viewport { scrollState.maxValue > 0 } }
    val active = LocalCouiSlideActive.current
    val inputEnabled = LocalCouiInputEnabled.current
    SideEffect { viewport.active = active }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val measurePolicy = remember(minWidth, maxWidth) {
        object : MeasurePolicy {
            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val minPx = minWidth.roundToPx()
                val maxPx = maxWidth.roundToPx()
                var maxIntrinsic = 0
                for (i in measurables.indices) {
                    val w = measurables[i].maxIntrinsicWidth(constraints.maxHeight)
                    if (w > maxIntrinsic) maxIntrinsic = w
                }
                val upper = maxOf(maxPx, constraints.minWidth).coerceAtMost(constraints.maxWidth)
                val lower = maxOf(minPx, constraints.minWidth).coerceAtMost(upper)
                val listWidth = maxIntrinsic.coerceIn(lower, upper)
                val childConstraints = constraints.copy(minWidth = listWidth, maxWidth = listWidth, minHeight = 0)
                val placeables = ArrayList<Placeable>(measurables.size)
                var listHeight = 0
                for (i in measurables.indices) {
                    val p = measurables[i].measure(childConstraints)
                    placeables.add(p)
                    listHeight += p.height
                }
                return layout(listWidth, listHeight) {
                    var currentY = 0
                    for (i in placeables.indices) {
                        val p = placeables[i]
                        p.placeRelative(0, currentY)
                        currentY += p.height
                    }
                }
            }

            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
                val minPx = minWidth.roundToPx()
                val maxPx = maxWidth.roundToPx()
                var maxIntrinsic = 0
                for (i in measurables.indices) {
                    val w = measurables[i].maxIntrinsicWidth(Int.MAX_VALUE)
                    if (w > maxIntrinsic) maxIntrinsic = w
                }
                val listWidth = if (width == Constraints.Infinity) maxIntrinsic.coerceIn(minPx, maxPx)
                else width.coerceIn(0, maxPx)
                var height = 0
                for (i in measurables.indices) {
                    height += measurables[i].minIntrinsicHeight(listWidth)
                }
                return height
            }
        }
    }

    DisposableEffect(viewport) { onDispose { viewport.clearIndicator() } }

    Box(
        modifier = Modifier
            .focusGroup()
            .height(IntrinsicSize.Min)
            .onGloballyPositioned { viewport.coordinates = it }
            .then(if (inheritedSlide == null) Modifier.couiSlideSelectionInput(slide, haptic) else Modifier)
            .couiMenuPanelScrollBar(scrollState, expanded = expanded, scrollEnabled = inputEnabled, dark = style.colors.surface.luminance() < 0.5f)
            .verticalScroll(scrollState, enabled = inputEnabled)
            .semantics { isTraversalGroup = true },
    ) {
        Box(
            modifier = Modifier
                .padding(vertical = CouiMenuPanelMetrics.ContentVerticalPadding)
                .onGloballyPositioned { viewport.contentCoordinates = it },
        ) {
            Box(Modifier.matchParentSize()) {
                val indKey = viewport.indicatorKey.value
                val indItem = indKey?.let { slide.items[it] }
                val indVisible = slide.highlighted != null && slide.highlighted == indKey
                val session = viewport.indicatorSession.intValue
                key(session) {
                    CouiMenuSelectionIndicator(
                        style = style,
                        itemTop = indItem?.let { with(density) { it.topInContentPx.toDp() } },
                        itemHeight = indItem?.heightPx?.takeIf { it > 0 }?.let { with(density) { it.toDp() } }
                            ?: CouiMenuPanelMetrics.RowMinHeight,
                        visible = indVisible,
                        session = session,
                        onFadeOutFinished = {
                            if (slide.highlighted == null) viewport.indicatorKey.value = null
                        },
                    )
                }
            }
            CompositionLocalProvider(
                LocalCouiSlideState provides slide,
                LocalCouiSlideViewport provides viewport,
            ) {
                Layout(content = content, measurePolicy = measurePolicy)
            }
        }
    }
}

@Composable
internal fun CouiPopupRow(
    style: CouiMenuStyle,
    item: SleepDownLiquidMenuItem,
    selected: Boolean,
    hasSubmenu: Boolean,
    submenuExpanded: Boolean = false,
    indicatorRotation: (() -> Float)? = null,
    onLocalRowBounds: ((topInContentPx: Int, heightPx: Int) -> Unit)? = null,
    onActivate: () -> Unit,
) {
    val inputEnabled = item.enabled && LocalCouiInputEnabled.current
    val currentActivate by rememberUpdatedState(onActivate)
    val slide = LocalCouiSlideState.current
    val viewport = LocalCouiSlideViewport.current
    val slideKey = remember { Any() }
    val slideItem = remember(slideKey) {
        CouiPopupSlideState.Item(slideKey, inputEnabled) { currentActivate() }
    }
    SideEffect {
        slideItem.enabled = inputEnabled
        slideItem.activate = { currentActivate() }
        slideItem.viewport = viewport
        slideItem.onHover = if (hasSubmenu) ({ currentActivate() }) else null
        slide?.items?.set(slideKey, slideItem)
    }
    DisposableEffect(slide, slideKey) { onDispose { slide?.items?.remove(slideKey) } }

    val sharedMaskVisible = viewport?.indicatorKey?.value != null
    val iconRenderer: (@Composable (Modifier, Color) -> Unit)? = item.iconRes?.let { resId ->
        { mod, tint ->
            Icon(
                painter = painterResource(resId),
                contentDescription = null,
                tint = tint,
                modifier = mod,
            )
        }
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .onGloballyPositioned { coords ->
            slideItem.coordinates = coords
            slideItem.heightPx = coords.size.height
            val contentCoords = viewport?.contentCoordinates
            if (contentCoords != null && contentCoords.isAttached && coords.isAttached) {
                val topInContent = contentCoords.localPositionOf(coords, Offset.Zero).y.roundToInt()
                slideItem.topInContentPx = topInContent
                onLocalRowBounds?.invoke(topInContent, coords.size.height)
            }
        }
        .semantics { contentDescription = listOfNotNull(item.text, item.summary).joinToString(", ") }

    CouiMenuSelectionRow(
        style = style,
        text = item.text,
        modifier = rowModifier,
        summary = item.summary,
        icon = iconRenderer,
        enabled = inputEnabled,
        selected = selected,
        submenu = hasSubmenu,
        submenuExpanded = submenuExpanded,
        sharedMaskVisible = sharedMaskVisible,
        indicatorRotation = indicatorRotation,
        onClick = { currentActivate() },
    )
}
