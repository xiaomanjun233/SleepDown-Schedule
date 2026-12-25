package com.xiaomanjun.sleepdownschedule.ui.settings

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.menu.CouiDynamicSubRectShape
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuMaterialSource
import com.itos.coui.menu.CouiMenuPanelBox
import com.itos.coui.menu.CouiMenuPanelMetrics
import com.itos.coui.menu.CouiMenuSelectionIndicator
import com.itos.coui.menu.CouiMenuSelectionRow
import com.itos.coui.menu.CouiMenuSpotlightBridge
import com.itos.coui.menu.CouiMenuStyle
import com.itos.coui.menu.couiMenuPanelScrollBar
import com.itos.coui.menu.observeCouiMenuSpotlight
import com.itos.coui.menu.rememberCouiMenuSpotlightBridge
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiCapsuleShape
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Alignment of a COUI popup relative to its anchor. */
internal enum class CouiPopupAlign {
    Start,
    End,
    TopStart,
    TopEnd,
    BottomStart,
    BottomEnd,
}

private fun CouiPopupAlign.resolve(layoutDirection: LayoutDirection): CouiPopupAlign {
    if (layoutDirection == LayoutDirection.Ltr) return this
    return when (this) {
        CouiPopupAlign.Start -> CouiPopupAlign.End
        CouiPopupAlign.End -> CouiPopupAlign.Start
        CouiPopupAlign.TopStart -> CouiPopupAlign.TopEnd
        CouiPopupAlign.TopEnd -> CouiPopupAlign.TopStart
        CouiPopupAlign.BottomStart -> CouiPopupAlign.BottomEnd
        CouiPopupAlign.BottomEnd -> CouiPopupAlign.BottomStart
    }
}

@Stable
internal interface CouiPopupPositionProvider {
    fun calculatePosition(
        anchorBounds: IntRect,
        windowBounds: IntRect,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
        popupMargin: IntRect,
        alignment: CouiPopupAlign,
    ): IntOffset

    fun getMargins(): PaddingValues
}

internal object CouiPopupDefaults {
    // Existing anchor-morph timing tracks preserved verbatim.
    val PanelEnterSpec = spring<Float>(0.77f, 220f, 0.0001f)
    val PanelExitSpec = spring<Float>(0.85f, 650f, 0.0001f)
    val OriginEnterSpec = spring<Float>(0.77f, 420f, 0.0001f)
    val OriginExitSpec = tween<Float>(340, easing = CubicBezierEasing(0f, 0f, 0f, 1f))
    val NonMorphEnterSpec = spring<Float>(0.78f, 232f, 0.0001f)
    val NonMorphExitSpec = spring<Float>(0.78f, 400f, 0.0001f)
    val AlphaEnterSpec = tween<Float>(durationMillis = 120)
    val AlphaExitSpec = tween<Float>(durationMillis = 320)
    val ResetSpec = spring<Float>(0.82f, 362.5f, 0.0001f)

    // COUI-Kit submenu spring and 90% parent scale.
    const val SubMenuSpringDamping = 1f
    const val SubMenuSpringStiffness = 322.2728f
    const val ArrowSpringDamping = 0.95f
    const val PrimaryShrunkScale = 0.9f
    const val NonMorphScaleFrom = 0.15f
    const val NonMorphScaleRange = 1f - NonMorphScaleFrom

    val MorphRoom = 14.dp
    val MinPopupHeight = 50.dp
    const val MaxItemsForWidth = 8

    val DropdownPositionProvider: CouiPopupPositionProvider = object : CouiPopupPositionProvider {
        private val margins = PaddingValues(0.dp)
        override fun calculatePosition(
            anchorBounds: IntRect,
            windowBounds: IntRect,
            layoutDirection: LayoutDirection,
            popupContentSize: IntSize,
            popupMargin: IntRect,
            alignment: CouiPopupAlign,
        ): IntOffset {
            val offsetX = if (alignment.resolve(layoutDirection) == CouiPopupAlign.End) {
                anchorBounds.right - popupContentSize.width - popupMargin.right
            } else {
                anchorBounds.left + popupMargin.left
            }
            val offsetY = if (windowBounds.bottom - anchorBounds.bottom > popupContentSize.height) {
                anchorBounds.bottom + popupMargin.bottom
            } else if (anchorBounds.top - windowBounds.top > popupContentSize.height) {
                anchorBounds.top - popupContentSize.height - popupMargin.top
            } else {
                anchorBounds.top + anchorBounds.height / 2 - popupContentSize.height / 2
            }
            return IntOffset(
                x = offsetX.coerceIn(
                    windowBounds.left,
                    (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(windowBounds.left),
                ),
                y = offsetY.coerceIn(
                    (windowBounds.top + popupMargin.top).coerceAtMost(windowBounds.bottom - popupContentSize.height - popupMargin.bottom),
                    windowBounds.bottom - popupContentSize.height - popupMargin.bottom,
                ),
            )
        }

        override fun getMargins(): PaddingValues = margins
    }
}

internal class CouiUpwardPositionProvider(
    horizontalSafeInset: Dp,
    private val overlapAnchor: Boolean = false,
    private val morphHorizontalInset: Int = 0,
    private val morphVerticalInset: Int = 0,
) : CouiPopupPositionProvider {
    private val margins = PaddingValues(horizontal = horizontalSafeInset, vertical = 8.dp)

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowBounds: IntRect,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
        popupMargin: IntRect,
        alignment: CouiPopupAlign,
    ): IntOffset {
        val endAligned = when (alignment) {
            CouiPopupAlign.End,
            CouiPopupAlign.TopEnd,
            CouiPopupAlign.BottomEnd -> layoutDirection == LayoutDirection.Ltr
            else -> layoutDirection == LayoutDirection.Rtl
        }
        val preferredX = if (endAligned) {
            anchorBounds.right - popupContentSize.width - popupMargin.right + morphHorizontalInset
        } else {
            anchorBounds.left + popupMargin.left - morphHorizontalInset
        }
        val minX = windowBounds.left
        val maxX = (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(minX)
        val minY = windowBounds.top + popupMargin.top
        val maxY = (windowBounds.bottom - popupContentSize.height - popupMargin.bottom).coerceAtLeast(minY)
        return IntOffset(
            x = preferredX.coerceIn(minX, maxX),
            y = (if (overlapAnchor) anchorBounds.bottom - popupContentSize.height + morphVerticalInset
            else anchorBounds.top - popupContentSize.height - popupMargin.top).coerceIn(minY, maxY),
        )
    }

    override fun getMargins(): PaddingValues = margins
}

/** Matches COUI-Kit Home [Menu] typography and capsule row shape while preserving neutral selection state. */
@Composable
internal fun rememberCouiPopupMenuStyle(dark: Boolean): CouiMenuStyle {
    val base = CouiMenuDefaults.style(dark)
    return remember(base) {
        base.copy(
            itemShape = CouiCapsuleShape,
            pressMaskOnForeground = true,
            itemTextStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 21.sp,
                letterSpacing = 0.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
        )
    }
}

@Immutable
private data class CouiPopupWindowInfo(
    val windowBounds: IntRect,
    val popupMargin: IntRect,
)

@Composable
private fun rememberCouiPopupWindowInfo(
    positionProvider: CouiPopupPositionProvider,
): CouiPopupWindowInfo {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val layoutDirection = LocalLayoutDirection.current
    val displayCutout = WindowInsets.displayCutout
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars
    val captionBar = WindowInsets.captionBar
    val ime = WindowInsets.ime

    val margins = positionProvider.getMargins()
    val popupMargin = remember(layoutDirection, density, margins) {
        with(density) {
            IntRect(
                left = margins.calculateLeftPadding(layoutDirection).roundToPx(),
                top = margins.calculateTopPadding().roundToPx(),
                right = margins.calculateRightPadding(layoutDirection).roundToPx(),
                bottom = margins.calculateBottomPadding().roundToPx(),
            )
        }
    }
    val containerSize = windowInfo.containerSize
    val navigationBottom = navigationBars.getBottom(density) + captionBar.getBottom(density)
    val imeBottom = ime.getBottom(density)
    val windowBounds = remember(
        layoutDirection, density, displayCutout, statusBars, navigationBars, captionBar,
        navigationBottom, imeBottom, containerSize,
    ) {
        with(density) {
            IntRect(
                left = displayCutout.getLeft(this, layoutDirection),
                top = statusBars.getTop(this),
                right = containerSize.width - displayCutout.getRight(this, layoutDirection),
                bottom = containerSize.height - maxOf(navigationBottom, imeBottom),
            )
        }
    }
    return CouiPopupWindowInfo(windowBounds, popupMargin)
}

/** Shared slide-selection state across primary & secondary panels with COUI spring indicator tracking. */
private class CouiPopupSlideState {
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

private val LocalCouiSlideState = staticCompositionLocalOf<CouiPopupSlideState?> { null }
private val LocalCouiSlideViewport = staticCompositionLocalOf<CouiPopupSlideState.Viewport?> { null }
private val LocalCouiSlideActive = staticCompositionLocalOf<() -> Boolean> { { true } }
private val LocalCouiInputEnabled = staticCompositionLocalOf { true }

private fun Modifier.couiSlideSelectionInput(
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
private fun CouiPopupColumn(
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
                val widthCount = min(CouiPopupDefaults.MaxItemsForWidth, measurables.size)
                var maxIntrinsic = 0
                for (i in 0 until widthCount) {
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
                val widthCount = min(CouiPopupDefaults.MaxItemsForWidth, measurables.size)
                var maxIntrinsic = 0
                for (i in 0 until widthCount) {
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
private fun CouiPopupRow(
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

private class CouiMorphAnchor {
    var origin: TransformOrigin = TransformOrigin.Center
    var size: IntSize = IntSize.Zero
    var center: Offset? = null
}

/**
 * Anchor-morphing renderer backed directly by COUI-Kit's [CouiMenuPanelBox].
 * Preserves the exact Nexio/SleepDown spring morph tracks (independent width/height + origin
 * migration + overshoot room + trigger clone handoff + staggered label scale/alpha/motion blur)
 * while drawing 100% authentic COUI-Kit Menu material, CouiShape, CouiEdge, spotlight, and shadow.
 */
@Composable
private fun CouiMorphPanel(
    style: CouiMenuStyle,
    backdrop: CouiBackdrop?,
    blurEnabled: Boolean?,
    touchMotion: CouiTouchMotion,
    touchActive: Boolean,
    spotlightBridge: CouiMenuSpotlightBridge,
    fractionProgress: () -> Float,
    originProgress: () -> Float,
    isEntering: Boolean,
    anchor: CouiMorphAnchor,
    fallbackOrigin: TransformOrigin,
    onSizeChanged: (IntSize) -> Unit,
    onMaterialSource: ((CouiMenuMaterialSource?) -> Unit)? = null,
    collapseContent: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val room = with(density) { CouiPopupDefaults.MorphRoom.roundToPx().toFloat() }
    val fallbackSize = with(density) { 28.dp.toPx() }
    val extraWidth = with(density) { 14.dp.toPx() }
    val extraHeight = with(density) { 10.dp.toPx() }
    val blurSteps = remember(density) { arrayOfNulls<RenderEffect>(7) }
    var naturalSize by remember { mutableStateOf(IntSize.Zero) }
    var hostCoords by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }

    fun currentPanelRect(): Rect {
        val natural = naturalSize
        val f = fractionProgress()
        val origin = anchor.origin.takeIf { anchor.size != IntSize.Zero } ?: fallbackOrigin
        val startWidth = (anchor.size.width.takeIf { it > 0 }?.toFloat() ?: fallbackSize) + extraWidth
        val startHeight = (anchor.size.height.takeIf { it > 0 }?.toFloat() ?: fallbackSize) + extraHeight
        val rawWidth = startWidth + (natural.width - startWidth) * f
        val rawHeight = startHeight + (natural.height - startHeight) * f
        val widthScale = if (natural.width > 0) rawWidth / natural.width else 1f
        val migration = originProgress() * (1f - widthScale)
        val canvasWidth = natural.width + 2f * room
        val canvasHeight = natural.height + 2f * room
        val width = rawWidth.coerceIn(0f, canvasWidth)
        val height = rawHeight.coerceIn(0f, canvasHeight)
        val edgeCenter = Offset(
            origin.pivotFractionX * natural.width + (0.5f - origin.pivotFractionX) * startWidth,
            origin.pivotFractionY * natural.height + (0.5f - origin.pivotFractionY) * startHeight,
        )
        val anchorCorrection = ((anchor.center ?: edgeCenter) - edgeCenter) * (1f - f).coerceIn(0f, 1f)
        val x = (room + origin.pivotFractionX * (natural.width - rawWidth) +
            (0.5f - origin.pivotFractionX) * natural.width * migration + anchorCorrection.x)
            .coerceIn(0f, (canvasWidth - width).coerceAtLeast(0f))
        val y = (room + origin.pivotFractionY * (natural.height - rawHeight) +
            (0.5f - origin.pivotFractionY) * natural.height * migration + anchorCorrection.y)
            .coerceIn(0f, (canvasHeight - height).coerceAtLeast(0f))
        return Rect(x, y, x + width, y + height)
    }

    val panelAlpha: () -> Float = {
        (fractionProgress() * if (isEntering) 7f else 3.6f).coerceIn(0f, 1f)
    }
    val superPerf = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val touchInput = if (superPerf) Modifier else Modifier.couiTouchMotion(touchMotion, touchActive)
    val spotlightInput = if (superPerf) Modifier else Modifier.observeCouiMenuSpotlight(spotlightBridge, touchActive) { hostCoords }

    Layout(
        modifier = modifier
            .onGloballyPositioned { hostCoords = it }
            .then(touchInput)
            .then(spotlightInput),
        content = {
            // Slot 0: Authentic COUI-Kit Menu panel (CouiShape + Kawase 160 + CouiEdge + single spotlight + real CouiMenuShadow).
            CouiMenuPanelBox(
                style = style,
                backdrop = backdrop,
                blurEnabled = blurEnabled,
                interactive = touchActive && !superPerf,
                touchMotion = touchMotion,
                panelAlpha = panelAlpha,
                shadowAlpha = panelAlpha,
                clipShape = style.shape,
                transitionProgress = fractionProgress,
                onMaterialSource = onMaterialSource,
                spotlightBridge = spotlightBridge,
            ) {}
            // Slot 1: Menu labels measured once at natural size, clipped with exact CouiShape.
            Box(
                modifier = Modifier
                    .onSizeChanged(onSizeChanged)
                    .graphicsLayer {
                        if (!superPerf) {
                            scaleX = touchMotion.scaleX.value
                            scaleY = touchMotion.scaleY.value
                            translationX = touchMotion.translationX.value
                            translationY = touchMotion.translationY.value
                            transformOrigin = TransformOrigin.Center
                        }
                    }
                    .drawWithCache {
                        val clip = Path()
                        onDrawWithContent {
                            val rect = currentPanelRect()
                            val localW = rect.width.coerceAtLeast(0f)
                            val localH = rect.height.coerceAtLeast(0f)
                            if (localW > 0f && localH > 0f) {
                                clip.rewind()
                                val outline = style.shape.createOutline(Size(localW, localH), layoutDirection, this)
                                val offset = Offset(rect.left - room, rect.top - room)
                                when (outline) {
                                    is Outline.Generic -> clip.addPath(outline.path, offset)
                                    is Outline.Rounded -> clip.addRoundRect(
                                        androidx.compose.ui.geometry.RoundRect(
                                            outline.roundRect.left + offset.x,
                                            outline.roundRect.top + offset.y,
                                            outline.roundRect.right + offset.x,
                                            outline.roundRect.bottom + offset.y,
                                            outline.roundRect.topLeftCornerRadius,
                                            outline.roundRect.topRightCornerRadius,
                                            outline.roundRect.bottomRightCornerRadius,
                                            outline.roundRect.bottomLeftCornerRadius,
                                        )
                                    )
                                    is Outline.Rectangle -> clip.addRect(outline.rect.translate(offset))
                                }
                                clipPath(clip) { this@onDrawWithContent.drawContent() }
                            }
                        }
                    }
                    .graphicsLayer {
                        val rect = currentPanelRect()
                        val f = fractionProgress()
                        val from = if (isEntering) 0.22f else 0.30f
                        val to = if (isEntering) 0.62f else 0.78f
                        alpha = ((f - from) / (to - from)).coerceIn(0f, 1f)
                        scaleX = if (size.width > 0f) rect.width / size.width else 1f
                        scaleY = scaleX
                        translationX = (rect.left + rect.right - size.width) / 2f - room
                        translationY = (rect.top + rect.bottom - size.height) / 2f - room
                        val step = if (Build.VERSION.SDK_INT >= 31) {
                            (6f * (1f - abs(2f * f - 1f)).coerceIn(0f, 1f)).roundToInt()
                        } else 0
                        renderEffect = if (step == 0) null else blurSteps[step] ?: run {
                            val radius = step.dp.toPx()
                            BlurEffect(radius, radius, TileMode.Decal).also { blurSteps[step] = it }
                        }
                    },
            ) { content() }
            // Slot 2: Collapsing trigger clone (original value + chevron or icon) smoothly fading out/in.
            Box(
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .graphicsLayer {
                        val rect = currentPanelRect()
                        alpha = (1f - fractionProgress() * if (isEntering) 3.2f else 1.7f).coerceIn(0f, 1f)
                        translationX = (rect.left + rect.right - size.width) / 2f
                        translationY = (rect.top + rect.bottom - size.height) / 2f
                    },
            ) { collapseContent?.invoke() }
        },
    ) { measurables, constraints ->
        val roomPx = room.toInt()
        val labels = measurables[1].measure(constraints.offset(-roomPx * 2, -roomPx * 2))
        val measuredNatural = IntSize(labels.width, labels.height)
        if (naturalSize != measuredNatural) naturalSize = measuredNatural
        val canvasWidth = labels.width + roomPx * 2
        val canvasHeight = labels.height + roomPx * 2
        val rect = currentPanelRect()
        val panelW = rect.width.roundToInt().coerceAtLeast(1)
        val panelH = rect.height.roundToInt().coerceAtLeast(1)
        val material = measurables[0].measure(Constraints.fixed(panelW, panelH))
        val trigger = measurables[2].measure(
            Constraints(
                maxWidth = (anchor.size.width.takeIf { it > 0 } ?: labels.width).coerceAtLeast(0),
                maxHeight = constraints.maxHeight,
            )
        )
        layout(canvasWidth, canvasHeight) {
            material.place(rect.left.roundToInt(), rect.top.roundToInt())
            labels.place(roomPx, roomPx)
            trigger.place(0, 0)
        }
    }
}

/** Single-level anchor-morphing dropdown popup powered entirely by COUI-Kit Menu appearance. */
@Composable
internal fun CouiMorphDropdownPopup(
    items: List<String>,
    selectedIndex: Int,
    show: Boolean,
    style: CouiMenuStyle,
    backdrop: CouiBackdrop?,
    blurEnabled: Boolean?,
    maxHeight: Dp,
    renderInRootScaffold: Boolean,
    excludeFromBackdropCapture: Boolean = true,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSelected: (Int) -> Unit,
    collapseContent: @Composable () -> Unit,
) {
    val fractionProgress = remember { Animatable(0f) }
    val originProgress = remember { Animatable(0f) }
    val morphAnchor = remember { CouiMorphAnchor() }
    val internalVisible = remember { mutableStateOf(false) }
    var hostPositionInWindow by remember { mutableStateOf(Offset.Zero) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnDismissFinished by rememberUpdatedState(onDismissFinished)
    val currentOnSelected by rememberUpdatedState(onSelected)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(show) {
        if (show) {
            internalVisible.value = true
            launch { fractionProgress.animateTo(1f, CouiPopupDefaults.PanelEnterSpec) }
            launch { originProgress.animateTo(1f, CouiPopupDefaults.OriginEnterSpec) }
        } else {
            if (!internalVisible.value) return@LaunchedEffect
            launch { fractionProgress.animateTo(0f, CouiPopupDefaults.PanelExitSpec) }
            originProgress.animateTo(0f, CouiPopupDefaults.OriginExitSpec)
            fractionProgress.snapTo(0f)
            originProgress.snapTo(0f)
            internalVisible.value = false
            currentOnDismissFinished()
        }
    }

    if (!show && !internalVisible.value) return

    var parentBounds by remember { mutableStateOf(IntRect.Zero) }
    Spacer(
        modifier = Modifier.onGloballyPositioned { childCoords ->
            childCoords.parentLayoutCoordinates?.let { parent ->
                val pos = parent.positionInWindow()
                parentBounds = IntRect(
                    left = pos.x.toInt(),
                    top = pos.y.toInt(),
                    right = pos.x.toInt() + parent.size.width,
                    bottom = pos.y.toInt() + parent.size.height,
                )
            }
        }
    )
    if (parentBounds == IntRect.Zero) return

    val windowInfo = rememberCouiPopupWindowInfo(CouiPopupDefaults.DropdownPositionProvider)
    val menuItems = remember(items, selectedIndex) {
        items.mapIndexed { idx, label ->
            SleepDownLiquidMenuItem(
                key = "opt_$idx",
                text = label,
                selected = idx == selectedIndex,
                onClick = {
                    currentOnSelected(idx)
                    currentOnDismiss()
                },
            )
        }
    }

    CouiPopupOverlayEntry(
        visible = internalVisible.value,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = excludeFromBackdropCapture,
    ) {
        val navigationOwner = LocalNavigationEventDispatcherOwner.current
        val backHandler = remember(coroutineScope) {
            object : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, true, false) {
                override fun onBackCancelled() {
                    coroutineScope.launch {
                        joinAll(
                            launch { fractionProgress.animateTo(1f, tween(150)) },
                            launch { originProgress.animateTo(1f, tween(150)) },
                        )
                    }
                }

                override fun onBackCompleted() {
                    currentOnDismiss()
                }
            }
        }
        SideEffect { backHandler.isBackEnabled = show }
        DisposableEffect(navigationOwner, backHandler) {
            navigationOwner?.navigationEventDispatcher?.addHandler(
                backHandler,
                NavigationEventDispatcher.PRIORITY_OVERLAY,
            )
            onDispose { backHandler.remove() }
        }
        LaunchedEffect(backHandler) {
            snapshotFlow { backHandler.transitionState }.collect { state ->
                if (state is NavigationEventTransitionState.InProgress &&
                    state.direction == NavigationEventTransitionState.TRANSITIONING_BACK
                ) {
                    val inv = 1f - state.latestEvent.progress
                    fractionProgress.snapTo(inv)
                    originProgress.snapTo(inv)
                }
            }
        }

        val superPerf = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
        val touchMotion = rememberCouiTouchMotion(!superPerf && show)
        val spotlightBridge = rememberCouiMenuSpotlightBridge()
        val scrollState = rememberScrollState()
        val layoutDirection = LocalLayoutDirection.current

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { hostPositionInWindow = it.positionInWindow() }
                .pointerInput(Unit) { detectTapGestures(onTap = { currentOnDismiss() }) }
                .layout { measurable, constraints ->
                    val windowBounds = windowInfo.windowBounds
                    val popupMargin = windowInfo.popupMargin
                    val minHeightPx = CouiPopupDefaults.MinPopupHeight.roundToPx()
                    val chrome = CouiPopupDefaults.MorphRoom.roundToPx()
                    morphAnchor.size = parentBounds.size
                    val availableHeight = (windowBounds.height - popupMargin.top - popupMargin.bottom)
                        .coerceAtLeast(minHeightPx)
                    val panelMaxHeight = maxHeight.roundToPx().coerceIn(minHeightPx, availableHeight)
                    val placeable = measurable.measure(
                        constraints.copy(
                            maxHeight = (panelMaxHeight + chrome * 2).coerceAtMost(constraints.maxHeight),
                            minHeight = (minHeightPx + chrome * 2).coerceAtMost(constraints.maxHeight),
                            maxWidth = constraints.maxWidth,
                            minWidth = (CouiMenuPanelMetrics.MinWidth.roundToPx() + chrome * 2)
                                .coerceAtMost(constraints.maxWidth),
                        )
                    )
                    val measuredSize = IntSize(
                        (placeable.width - chrome * 2).coerceAtLeast(0),
                        (placeable.height - chrome * 2).coerceAtLeast(0),
                    )
                    val endAligned = layoutDirection == LayoutDirection.Ltr
                    val x = if (endAligned) parentBounds.right - measuredSize.width + 7.dp.roundToPx()
                    else parentBounds.left - 7.dp.roundToPx()
                    val y = when {
                        windowBounds.bottom - parentBounds.bottom > measuredSize.height ->
                            parentBounds.top - 5.dp.roundToPx()
                        parentBounds.top - windowBounds.top > measuredSize.height ->
                            parentBounds.bottom - measuredSize.height + 5.dp.roundToPx()
                        else -> parentBounds.top + (parentBounds.height - measuredSize.height) / 2
                    }
                    val calculatedOffset = IntOffset(
                        x.coerceIn(windowBounds.left, (windowBounds.right - measuredSize.width).coerceAtLeast(windowBounds.left)),
                        y.coerceIn(windowBounds.top, (windowBounds.bottom - measuredSize.height).coerceAtLeast(windowBounds.top)),
                    )
                    val adjustedOffset = IntOffset(
                        x = calculatedOffset.x - hostPositionInWindow.x.toInt() - chrome,
                        y = calculatedOffset.y - hostPositionInWindow.y.toInt() - chrome,
                    )
                    val rightAligned = abs(calculatedOffset.x + measuredSize.width - parentBounds.right) <
                        abs(calculatedOffset.x - parentBounds.left)
                    val popupCenterY = calculatedOffset.y + measuredSize.height / 2f
                    val anchorCenterY = parentBounds.top + parentBounds.height / 2f
                    morphAnchor.origin = TransformOrigin(
                        if (rightAligned) 1f else 0f,
                        if (popupCenterY > anchorCenterY) 0f else if (popupCenterY < anchorCenterY) 1f else 0.5f,
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(adjustedOffset)
                    }
                },
        ) {
            CouiMorphPanel(
                style = style,
                backdrop = backdrop,
                blurEnabled = blurEnabled,
                touchMotion = touchMotion,
                touchActive = show,
                spotlightBridge = spotlightBridge,
                fractionProgress = { fractionProgress.value },
                originProgress = { originProgress.value },
                isEntering = show,
                anchor = morphAnchor,
                fallbackOrigin = TransformOrigin(1f, 0f),
                onSizeChanged = {},
                collapseContent = collapseContent,
            ) {
                CouiPopupColumn(
                    style = style,
                    minWidth = CouiMenuPanelMetrics.MinWidth,
                    maxWidth = CouiMenuPanelMetrics.MaxWidth,
                    expanded = show,
                    scrollState = scrollState,
                ) {
                    menuItems.forEach { item ->
                        key(item.key) {
                            CouiPopupRow(
                                style = style,
                                item = item,
                                selected = item.selected,
                                hasSubmenu = false,
                                onActivate = item.onClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val SLOT_PRIMARY = "primary"
private const val SLOT_SECONDARY = "secondary"
private const val SLOT_SECONDARY_PROBE = "secondary_probe"

/** 2-level cascading popup powered entirely by COUI-Kit Menu appearance + existing morph & cascading springs. */
@Composable
internal fun CouiCascadingMenuPopup(
    show: Boolean,
    items: List<SleepDownLiquidMenuItem>,
    style: CouiMenuStyle,
    backdrop: CouiBackdrop?,
    blurEnabled: Boolean?,
    positionProvider: CouiPopupPositionProvider,
    alignment: CouiPopupAlign,
    minWidth: Dp,
    maxHeight: Dp?,
    renderInRootScaffold: Boolean,
    excludeFromBackdropCapture: Boolean = true,
    collapseOnSelection: Boolean,
    morphFromAnchor: Boolean,
    collapseContent: (@Composable () -> Unit)?,
    onDismissRequest: () -> Unit,
    onDismissFinished: (() -> Unit)?,
) {
    val internalVisible = remember { mutableStateOf(false) }
    val enterFraction = remember { Animatable(0f) }
    val originFraction = remember { Animatable(0f) }
    val enterAlpha = remember { Animatable(0f) }
    val morphAnchor = remember { CouiMorphAnchor() }

    var expandedItem by remember { mutableStateOf<SleepDownLiquidMenuItem?>(null) }
    var displayedItem by remember { mutableStateOf<SleepDownLiquidMenuItem?>(null) }
    var measuredSecondaryKey by remember { mutableStateOf<String?>(null) }
    val expandFraction = remember { Animatable(0f) }
    val primaryScale = remember { Animatable(1f) }
    val maskAlpha = remember { Animatable(0f) }

    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentOnDismissFinished by rememberUpdatedState(onDismissFinished)
    val coroutineScope = rememberCoroutineScope()

    var primarySize by remember { mutableStateOf(IntSize.Zero) }
    var hostPositionInWindow by remember { mutableStateOf(IntOffset.Zero) }
    var hostMeasured by remember { mutableStateOf(false) }
    val primaryScrollState = rememberScrollState()
    val slideState = remember { CouiPopupSlideState() }
    val slideHaptic = LocalHapticFeedback.current

    LaunchedEffect(show, morphFromAnchor) {
        if (show) {
            if (!internalVisible.value) {
                expandedItem = null
                displayedItem = null
                measuredSecondaryKey = null
                expandFraction.snapTo(0f)
                primaryScale.snapTo(1f)
                maskAlpha.snapTo(0f)
            }
            internalVisible.value = true
            snapshotFlow { primarySize to hostMeasured }.first { (size, ready) -> size != IntSize.Zero && ready }
            launch {
                enterFraction.animateTo(
                    1f,
                    if (morphFromAnchor) CouiPopupDefaults.PanelEnterSpec else CouiPopupDefaults.NonMorphEnterSpec,
                )
            }
            if (morphFromAnchor) launch { originFraction.animateTo(1f, CouiPopupDefaults.OriginEnterSpec) }
            launch { enterAlpha.animateTo(1f, CouiPopupDefaults.AlphaEnterSpec) }
        } else {
            if (!internalVisible.value) return@LaunchedEffect
            launch {
                enterFraction.animateTo(
                    0f,
                    if (morphFromAnchor) CouiPopupDefaults.PanelExitSpec else CouiPopupDefaults.NonMorphExitSpec,
                )
            }
            if (morphFromAnchor) originFraction.animateTo(0f, CouiPopupDefaults.OriginExitSpec)
            else enterAlpha.animateTo(0f, CouiPopupDefaults.AlphaExitSpec)
            enterFraction.snapTo(0f)
            originFraction.snapTo(0f)
            enterAlpha.snapTo(0f)
            expandedItem = null
            displayedItem = null
            measuredSecondaryKey = null
            expandFraction.snapTo(0f)
            primaryScale.snapTo(1f)
            maskAlpha.snapTo(0f)
            internalVisible.value = false
            currentOnDismissFinished?.invoke()
        }
    }

    LaunchedEffect(expandedItem) {
        val item = expandedItem
        if (!show && item == null) return@LaunchedEffect
        if (item != null) {
            displayedItem = item
            snapshotFlow { measuredSecondaryKey }.first { it == item.key }
            if (expandFraction.value == 0f) withFrameNanos { }
        }
        val target = if (item != null) 1f else 0f
        val mainSpec = spring<Float>(
            dampingRatio = CouiPopupDefaults.SubMenuSpringDamping,
            stiffness = CouiPopupDefaults.SubMenuSpringStiffness,
            visibilityThreshold = 0.001f,
        )
        launch {
            expandFraction.animateTo(target, mainSpec)
            if (target == 0f) {
                displayedItem = null
                measuredSecondaryKey = null
            }
        }
        launch {
            primaryScale.animateTo(
                if (target == 1f) CouiPopupDefaults.PrimaryShrunkScale else 1f,
                mainSpec,
            )
        }
        launch { maskAlpha.animateTo(target, mainSpec) }
    }

    if (!show && !internalVisible.value) return

    var parentBounds by remember { mutableStateOf(IntRect.Zero) }
    Spacer(
        modifier = Modifier.onGloballyPositioned { childCoords ->
            childCoords.parentLayoutCoordinates?.let { parent ->
                val pos = parent.positionInWindow()
                parentBounds = IntRect(
                    left = pos.x.toInt(),
                    top = pos.y.toInt(),
                    right = pos.x.toInt() + parent.size.width,
                    bottom = pos.y.toInt() + parent.size.height,
                )
            }
        }
    )
    if (parentBounds == IntRect.Zero) return

    val windowInfo = rememberCouiPopupWindowInfo(positionProvider)
    val rowBoundsByKey = remember { mutableStateMapOf<String, Pair<Int, Int>>() }

    CouiPopupOverlayEntry(
        visible = internalVisible.value,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = excludeFromBackdropCapture,
    ) {
        val navigationOwner = LocalNavigationEventDispatcherOwner.current
        val backHandler = remember(coroutineScope) {
            object : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, true, false) {
                override fun onBackCancelled() {
                    coroutineScope.launch {
                        if (expandedItem != null) {
                            val mainSpec = spring<Float>(
                                dampingRatio = CouiPopupDefaults.SubMenuSpringDamping,
                                stiffness = CouiPopupDefaults.SubMenuSpringStiffness,
                                visibilityThreshold = 0.001f,
                            )
                            joinAll(
                                launch { expandFraction.animateTo(1f, mainSpec) },
                                launch { primaryScale.animateTo(CouiPopupDefaults.PrimaryShrunkScale, mainSpec) },
                                launch { maskAlpha.animateTo(1f, mainSpec) },
                            )
                        } else {
                            joinAll(
                                launch { enterFraction.animateTo(1f, CouiPopupDefaults.ResetSpec) },
                                launch { originFraction.animateTo(1f, CouiPopupDefaults.OriginEnterSpec) },
                                launch { enterAlpha.animateTo(1f, CouiPopupDefaults.AlphaEnterSpec) },
                            )
                        }
                    }
                }

                override fun onBackCompleted() {
                    if (expandedItem != null) expandedItem = null else currentOnDismiss()
                }
            }
        }
        SideEffect { backHandler.isBackEnabled = show }
        DisposableEffect(navigationOwner, backHandler) {
            navigationOwner?.navigationEventDispatcher?.addHandler(
                backHandler,
                NavigationEventDispatcher.PRIORITY_OVERLAY,
            )
            onDispose { backHandler.remove() }
        }
        LaunchedEffect(backHandler) {
            snapshotFlow { backHandler.transitionState }.collect { state ->
                if (state is NavigationEventTransitionState.InProgress &&
                    state.direction == NavigationEventTransitionState.TRANSITIONING_BACK
                ) {
                    val inv = 1f - state.latestEvent.progress
                    if (expandedItem != null) {
                        expandFraction.snapTo(inv)
                        primaryScale.snapTo(1f + (CouiPopupDefaults.PrimaryShrunkScale - 1f) * inv)
                        maskAlpha.snapTo(inv)
                    } else {
                        enterFraction.snapTo(inv)
                        originFraction.snapTo(inv)
                        enterAlpha.snapTo(inv)
                    }
                }
            }
        }

        val superPerf = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
        val isPrimaryFrozen = expandedItem != null || displayedItem != null
        val primaryTouchMotion = rememberCouiTouchMotion(!superPerf && show && !isPrimaryFrozen)
        val secondaryTouchMotion = rememberCouiTouchMotion(!superPerf && show && expandedItem != null)
        val primarySpotlight = rememberCouiMenuSpotlightBridge()
        val secondarySpotlight = rememberCouiMenuSpotlightBridge()
        var primaryMaterialSource by remember { mutableStateOf<CouiMenuMaterialSource?>(null, neverEqualPolicy()) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1000f)
                .couiSlideSelectionInput(slideState, slideHaptic)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    hostPositionInWindow = IntOffset(pos.x.toInt(), pos.y.toInt())
                    hostMeasured = true
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        if (expandedItem != null) expandedItem = null else currentOnDismiss()
                    })
                },
        ) {
            CompositionLocalProvider(LocalCouiSlideState provides slideState) {
                SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                    val chrome = if (morphFromAnchor) CouiPopupDefaults.MorphRoom.roundToPx() else 0
                    morphAnchor.size = parentBounds.size
                    val windowBounds = windowInfo.windowBounds
                    val popupMargin = windowInfo.popupMargin
                    val availableHeightPx = (windowBounds.height - popupMargin.top - popupMargin.bottom)
                        .coerceAtLeast(CouiPopupDefaults.MinPopupHeight.roundToPx())
                    val resolvedMaxHeightPx = (maxHeight?.roundToPx() ?: availableHeightPx)
                        .coerceIn(CouiPopupDefaults.MinPopupHeight.roundToPx(), availableHeightPx)
                    val resolvedMinWidth = if (items.any { it.children.isNotEmpty() }) {
                        maxOf(minWidth, CouiMenuPanelMetrics.MinWidthWithSubMenu)
                    } else {
                        maxOf(minWidth, CouiMenuPanelMetrics.MinWidth)
                    }
                    val resolvedMaxWidth = maxOf(CouiMenuPanelMetrics.MaxWidth, resolvedMinWidth)
                    val minWidthPx = resolvedMinWidth.roundToPx().coerceAtMost(constraints.maxWidth)
                    val primaryConstraints = Constraints(
                        minWidth = (minWidthPx + chrome * 2).coerceAtMost(constraints.maxWidth),
                        maxWidth = constraints.maxWidth,
                        minHeight = 0,
                        maxHeight = (resolvedMaxHeightPx + chrome * 2).coerceAtMost(constraints.maxHeight),
                    )

                    val activeExpanded = displayedItem?.let { current ->
                        items.firstOrNull { it.children.isNotEmpty() && it.key == current.key }
                            ?: items.firstOrNull { it.children.isNotEmpty() && it.text == current.text }
                            ?: current
                    }

                    val primaryPlaceables = subcompose(SLOT_PRIMARY) {
                        val primaryBody: @Composable () -> Unit = {
                            CompositionLocalProvider(
                                LocalCouiSlideActive provides { !isPrimaryFrozen },
                                LocalCouiInputEnabled provides !isPrimaryFrozen,
                            ) {
                                Box {
                                    Box(Modifier.graphicsLayer {
                                        alpha = 1f - 0.7f * maskAlpha.value.coerceIn(0f, 1f)
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    }) {
                                        CouiPopupColumn(
                                            style = style,
                                            minWidth = resolvedMinWidth,
                                            maxWidth = resolvedMaxWidth,
                                            expanded = show && !isPrimaryFrozen,
                                            scrollState = primaryScrollState,
                                        ) {
                                            items.forEach { item ->
                                                key(item.key) {
                                                    val hasSub = item.children.isNotEmpty()
                                                    CouiPopupRow(
                                                        style = style,
                                                        item = item,
                                                        selected = item.selected || item.accent,
                                                        hasSubmenu = hasSub,
                                                        submenuExpanded = expandedItem?.key == item.key,
                                                        onLocalRowBounds = { topPx, heightPx ->
                                                            rowBoundsByKey[item.key] = topPx to heightPx
                                                        },
                                                        onActivate = {
                                                            if (isPrimaryFrozen) return@CouiPopupRow
                                                            if (hasSub) {
                                                                expandedItem = item
                                                            } else {
                                                                item.onClick()
                                                                if (collapseOnSelection) {
                                                                    currentOnDismiss()
                                                                }
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (isPrimaryFrozen) {
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .pointerInput(Unit) {
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(
                                                            requireUnconsumed = false,
                                                            pass = PointerEventPass.Initial,
                                                        )
                                                        down.consume()
                                                        var canceled = false
                                                        val slop = viewConfiguration.touchSlop
                                                        do {
                                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                                            event.changes.forEach { change ->
                                                                if ((change.position - down.position).getDistance() > slop) {
                                                                    canceled = true
                                                                }
                                                                change.consume()
                                                            }
                                                        } while (event.changes.any { it.pressed })
                                                        if (!canceled && expandedItem != null) {
                                                            expandedItem = null
                                                        }
                                                    }
                                                },
                                        )
                                    }
                                }
                            }
                        }

                        val depthModifier = Modifier
                            .then(if (isPrimaryFrozen) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                val s = primaryScale.value
                                scaleX = s
                                scaleY = s
                                transformOrigin = morphAnchor.origin
                            }

                        if (morphFromAnchor) {
                            CouiMorphPanel(
                                style = style,
                                backdrop = backdrop,
                                blurEnabled = blurEnabled,
                                touchMotion = primaryTouchMotion,
                                touchActive = show && !isPrimaryFrozen,
                                spotlightBridge = primarySpotlight,
                                fractionProgress = { enterFraction.value },
                                originProgress = { originFraction.value },
                                isEntering = show,
                                anchor = morphAnchor,
                                fallbackOrigin = TransformOrigin(1f, 1f),
                                onSizeChanged = {},
                                onMaterialSource = { primaryMaterialSource = it },
                                collapseContent = collapseContent,
                                modifier = depthModifier,
                                content = primaryBody,
                            )
                        } else {
                            var nonMorphHost by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
                            val revealShape = remember(style.shape) {
                                CouiDynamicSubRectShape(style.shape) { size ->
                                    val f = enterFraction.value.coerceIn(0f, 1f)
                                    val showAbove = morphAnchor.origin.pivotFractionY > 0.5f
                                    val visibleH = size.height * f
                                    val top = if (showAbove) size.height - visibleH else 0f
                                    Rect(0f, top, size.width, top + visibleH)
                                }
                            }
                            CouiMenuPanelBox(
                                style = style,
                                backdrop = backdrop,
                                blurEnabled = blurEnabled,
                                interactive = show && !isPrimaryFrozen && !superPerf,
                                touchMotion = primaryTouchMotion,
                                panelAlpha = { enterAlpha.value },
                                shadowAlpha = { (enterAlpha.value * enterFraction.value).coerceIn(0f, 1f) },
                                clipShape = revealShape,
                                transitionProgress = { enterFraction.value },
                                onMaterialSource = { primaryMaterialSource = it },
                                spotlightBridge = primarySpotlight,
                                surfaceModifier = Modifier.pointerInput(Unit) { detectTapGestures {} },
                                modifier = depthModifier
                                    .onGloballyPositioned { nonMorphHost = it }
                                    .then(if (superPerf) Modifier else Modifier.couiTouchMotion(primaryTouchMotion, show && !isPrimaryFrozen))
                                    .then(if (superPerf) Modifier else Modifier.observeCouiMenuSpotlight(primarySpotlight, show && !isPrimaryFrozen) { nonMorphHost })
                                    .graphicsLayer {
                                        val s = CouiPopupDefaults.NonMorphScaleFrom +
                                            CouiPopupDefaults.NonMorphScaleRange * enterFraction.value
                                        scaleX = s
                                        scaleY = s
                                        transformOrigin = morphAnchor.origin
                                    },
                                content = { primaryBody() },
                            )
                        }
                    }.map { it.measure(primaryConstraints) }

                    val primaryWidth = (primaryPlaceables.maxOfOrNull { it.width } ?: 0).let { (it - chrome * 2).coerceAtLeast(0) }
                    val primaryHeight = primaryPlaceables.sumOf { it.height }.let { (it - chrome * 2).coerceAtLeast(0) }
                    val primaryMeasuredSize = IntSize(primaryWidth, primaryHeight)
                    primarySize = primaryMeasuredSize

                    val primaryOffsetWindow = if (primaryMeasuredSize == IntSize.Zero) {
                        IntOffset.Zero
                    } else {
                        positionProvider.calculatePosition(
                            parentBounds, windowBounds, layoutDirection, primaryMeasuredSize, popupMargin, alignment,
                        )
                    }
                    morphAnchor.center = Offset(
                        parentBounds.left + parentBounds.width / 2f - primaryOffsetWindow.x,
                        parentBounds.top + parentBounds.height / 2f - primaryOffsetWindow.y,
                    )
                    morphAnchor.origin = TransformOrigin(
                        if (abs(primaryOffsetWindow.x + primaryWidth - parentBounds.right) <
                            abs(primaryOffsetWindow.x - parentBounds.left)) 1f else 0f,
                        if (primaryOffsetWindow.y + primaryHeight / 2f < parentBounds.top + parentBounds.height / 2f) 1f else 0f,
                    )

                    val contentPaddingPx = CouiMenuPanelMetrics.ContentVerticalPadding.roundToPx()
                    val primaryRect = IntRect(primaryOffsetWindow, primaryMeasuredSize)
                    val anchorRect = activeExpanded?.let { target ->
                        val (localTop, localHeight) = rowBoundsByKey[target.key] ?: run {
                            val idx = items.indexOfFirst { it.key == target.key }.coerceAtLeast(0)
                            val fallbackH = CouiMenuPanelMetrics.RowMinHeight.roundToPx()
                            (idx * fallbackH) to fallbackH
                        }
                        val rowTopInPrimary = (contentPaddingPx + localTop - primaryScrollState.value)
                            .coerceIn(0, (primaryMeasuredSize.height - localHeight).coerceAtLeast(0))
                        IntRect(
                            left = primaryRect.left,
                            top = primaryRect.top + rowTopInPrimary,
                            right = primaryRect.right,
                            bottom = primaryRect.top + rowTopInPrimary + localHeight,
                        )
                    }

                    data class SecondaryPlacement(val placeables: List<Placeable>, val secondaryRect: IntRect)

                    val secondaryPlacement: SecondaryPlacement? =
                        if (activeExpanded != null && anchorRect != null && primaryMeasuredSize != IntSize.Zero) {
                            val probeConstraints = Constraints(
                                minWidth = primaryWidth.coerceAtMost(constraints.maxWidth),
                                maxWidth = primaryWidth.coerceAtMost(constraints.maxWidth),
                                minHeight = 0,
                                maxHeight = resolvedMaxHeightPx.coerceAtMost(constraints.maxHeight),
                            )
                            val probeMeasured = subcompose(SLOT_SECONDARY_PROBE) {
                                CompositionLocalProvider(LocalCouiSlideState provides null, LocalCouiInputEnabled provides false) {
                                    Box(Modifier.clearAndSetSemantics {}, propagateMinConstraints = true) {
                                        CouiSecondaryColumn(
                                            style = style,
                                            triggerItem = activeExpanded,
                                            panelWidth = with(this@SubcomposeLayout) { primaryWidth.toDp() },
                                            expanded = false,
                                            onHeaderClick = {},
                                            onLeafSelected = {},
                                        )
                                    }
                                }
                            }.firstOrNull()?.measure(probeConstraints)
                            val secondarySize = probeMeasured?.let { IntSize(it.width, it.height) } ?: IntSize.Zero
                            if (secondarySize.width > 0 && secondarySize.height > 0) {
                                val safeLeft = windowBounds.left + popupMargin.left
                                val safeRight = windowBounds.right - popupMargin.right
                                val safeTop = windowBounds.top + popupMargin.top
                                val safeBottom = windowBounds.bottom - popupMargin.bottom
                                val showAbove = morphAnchor.origin.pivotFractionY > 0.5f
                                val secLeft = primaryRect.left.coerceIn(
                                    safeLeft,
                                    (safeRight - secondarySize.width).coerceAtLeast(safeLeft),
                                )
                                val maxBottom = if (showAbove) {
                                    maxOf(primaryRect.bottom, safeTop + secondarySize.height).coerceAtMost(safeBottom)
                                } else {
                                    safeBottom
                                }
                                val secTop = (anchorRect.top - contentPaddingPx).coerceIn(
                                    safeTop,
                                    (maxBottom - secondarySize.height).coerceAtLeast(safeTop),
                                )
                                val secondaryRect = IntRect(
                                    left = secLeft,
                                    top = secTop,
                                    right = secLeft + secondarySize.width,
                                    bottom = secTop + secondarySize.height,
                                )
                                val paddingPx = contentPaddingPx.toFloat()
                                val startY = anchorRect.top - secondaryRect.top - paddingPx
                                val startClipH = anchorRect.height.toFloat().coerceIn(1f, secondarySize.height.toFloat())

                                val secPlaceables = subcompose(SLOT_SECONDARY) {
                                    var secHost by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
                                    val secActive = show && expandedItem != null
                                    val collapseBlend: () -> Float = {
                                        val p = (expandFraction.value / CouiMenuPanelMetrics.SubMenuMergeThreshold).coerceIn(0f, 1f)
                                        1f - p * p * (3f - 2f * p)
                                    }
                                    val clipTopProvider: () -> Float = {
                                        paddingPx * (1f - expandFraction.value.coerceIn(0f, 1f))
                                    }
                                    val clipHeightProvider: () -> Float = {
                                        lerp(startClipH, secondarySize.height.toFloat(), expandFraction.value.coerceIn(0f, 1f))
                                    }
                                    val secondaryClipShape = remember(style.shape, paddingPx, startClipH, secondarySize.height) {
                                        CouiDynamicSubRectShape(style.shape) { size ->
                                            val t = clipTopProvider()
                                            val h = clipHeightProvider().coerceAtMost((size.height - t).coerceAtLeast(0f))
                                            Rect(0f, t, size.width, t + h)
                                        }
                                    }
                                    CompositionLocalProvider(
                                        LocalCouiSlideActive provides { expandFraction.value >= 0.9f },
                                        LocalCouiInputEnabled provides secActive,
                                    ) {
                                        CouiMenuPanelBox(
                                            style = style,
                                            backdrop = backdrop,
                                            blurEnabled = blurEnabled,
                                            interactive = secActive && !superPerf,
                                            touchMotion = secondaryTouchMotion,
                                            parentTouchMotion = primaryTouchMotion,
                                            panelAlpha = {
                                                if (morphFromAnchor) {
                                                    (enterFraction.value * if (show) 7f else 3.6f).coerceIn(0f, 1f)
                                                } else enterAlpha.value
                                            },
                                            shadowAlpha = { expandFraction.value.coerceIn(0f, 1f) },
                                            clipShape = secondaryClipShape,
                                            clipTop = clipTopProvider,
                                            clipHeight = clipHeightProvider,
                                            transitionProgress = { expandFraction.value },
                                            collapseBlend = collapseBlend,
                                            mergeSource = primaryMaterialSource,
                                            spotlightBridge = secondarySpotlight,
                                            surfaceModifier = Modifier.pointerInput(Unit) { detectTapGestures {} },
                                            modifier = Modifier
                                                .onGloballyPositioned { secHost = it }
                                                .then(if (superPerf) Modifier else Modifier.couiTouchMotion(secondaryTouchMotion, secActive))
                                                .then(if (superPerf) Modifier else Modifier.observeCouiMenuSpotlight(secondarySpotlight, secActive) { secHost })
                                                .graphicsLayer {
                                                    val p = expandFraction.value.coerceIn(0f, 1f)
                                                    val s = if (morphFromAnchor) 1f else {
                                                        CouiPopupDefaults.NonMorphScaleFrom +
                                                            CouiPopupDefaults.NonMorphScaleRange * enterFraction.value
                                                    }
                                                    scaleX = s
                                                    scaleY = s
                                                    translationY = startY * (1f - p)
                                                    transformOrigin = morphAnchor.origin
                                                },
                                        ) {
                                            CouiSecondaryColumn(
                                                style = style,
                                                triggerItem = activeExpanded,
                                                panelWidth = with(this@SubcomposeLayout) { secondarySize.width.toDp() },
                                                expanded = secActive,
                                                onHeaderClick = { expandedItem = null },
                                                onLeafSelected = { leaf ->
                                                    leaf.onClick()
                                                    if (collapseOnSelection) {
                                                        currentOnDismiss()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }.map { it.measure(Constraints.fixed(secondarySize.width, secondarySize.height)) }
                                SecondaryPlacement(secPlaceables, secondaryRect)
                            } else null
                        } else null

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val primaryDx = primaryOffsetWindow.x - hostPositionInWindow.x - chrome
                        val primaryDy = primaryOffsetWindow.y - hostPositionInWindow.y - chrome
                        var py = primaryDy
                        primaryPlaceables.forEach { p ->
                            p.place(primaryDx, py)
                            py += p.height
                        }
                        secondaryPlacement?.let { (placeables, secondaryRect) ->
                            val sx = secondaryRect.left - hostPositionInWindow.x
                            val sy = secondaryRect.top - hostPositionInWindow.y
                            placeables.forEach { it.place(sx, sy) }
                        }
                        measuredSecondaryKey = activeExpanded?.key.takeIf { secondaryPlacement != null }
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiSecondaryColumn(
    style: CouiMenuStyle,
    triggerItem: SleepDownLiquidMenuItem,
    panelWidth: Dp,
    expanded: Boolean,
    onHeaderClick: () -> Unit,
    onLeafSelected: (SleepDownLiquidMenuItem) -> Unit,
) {
    CouiPopupColumn(
        style = style,
        minWidth = panelWidth,
        maxWidth = panelWidth,
        expanded = expanded,
    ) {
        CouiPopupRow(
            style = style,
            item = triggerItem.copy(selected = false, accent = false),
            selected = false,
            hasSubmenu = true,
            submenuExpanded = true,
            onActivate = onHeaderClick,
        )
        triggerItem.children.forEach { child ->
            key(child.key) {
                CouiPopupRow(
                    style = style,
                    item = child,
                    selected = child.selected || child.accent,
                    hasSubmenu = false,
                    onActivate = { onLeafSelected(child) },
                )
            }
        }
    }
}
