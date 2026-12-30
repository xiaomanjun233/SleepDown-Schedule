package com.xiaomanjun.sleepdownschedule.ui.settings

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.menu.CouiDynamicSubRectShape
import com.itos.coui.menu.CouiMenuMaterialSource
import com.itos.coui.menu.CouiMenuPanelBox
import com.itos.coui.menu.CouiMenuPanelMetrics
import com.itos.coui.menu.CouiMenuSpotlightBridge
import com.itos.coui.menu.CouiMenuStyle
import com.itos.coui.menu.observeCouiMenuSpotlight
import com.itos.coui.menu.rememberCouiMenuSpotlightBridge
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Records the parent anchor bounds in window coordinates without wrapping the anchor layout. */
@Composable
private fun rememberCouiPopupAnchorBounds(): IntRect {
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
        },
    )
    return parentBounds
}

/** Shared predictive-back registration for overlay popups rendered through [CouiPopupOverlayEntry]. */
@Composable
private fun CouiPopupPredictiveBackEffect(
    enabled: Boolean,
    onBackProgress: suspend (remainingFraction: Float) -> Unit,
    onBackCancelled: () -> Unit,
    onBackCompleted: () -> Unit,
) {
    val navigationOwner = LocalNavigationEventDispatcherOwner.current
    val currentOnBackProgress by rememberUpdatedState(onBackProgress)
    val currentOnBackCancelled by rememberUpdatedState(onBackCancelled)
    val currentOnBackCompleted by rememberUpdatedState(onBackCompleted)
    val backHandler = remember {
        object : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, true, false) {
            override fun onBackCancelled() {
                currentOnBackCancelled()
            }

            override fun onBackCompleted() {
                currentOnBackCompleted()
            }
        }
    }
    SideEffect { backHandler.isBackEnabled = enabled }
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
                currentOnBackProgress(1f - state.latestEvent.progress)
            }
        }
    }
}

private class CouiMorphAnchor {
    var origin: TransformOrigin = TransformOrigin.Center
    var size: IntSize = IntSize.Zero
    var center: Offset? = null
}

/**
 * Anchor-morphing renderer backed directly by COUI-Kit's [CouiMenuPanelBox].
 * Preserves SleepDown spring morph tracks (independent width/height + origin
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

    val parentBounds = rememberCouiPopupAnchorBounds()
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
        CouiPopupPredictiveBackEffect(
            enabled = show,
            onBackProgress = { inv ->
                fractionProgress.snapTo(inv)
                originProgress.snapTo(inv)
            },
            onBackCancelled = {
                coroutineScope.launch {
                    joinAll(
                        launch { fractionProgress.animateTo(1f, tween(150)) },
                        launch { originProgress.animateTo(1f, tween(150)) },
                    )
                }
            },
            onBackCompleted = { currentOnDismiss() },
        )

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

    val parentBounds = rememberCouiPopupAnchorBounds()
    if (parentBounds == IntRect.Zero) return

    val windowInfo = rememberCouiPopupWindowInfo(positionProvider)
    val rowBoundsByKey = remember { mutableStateMapOf<String, Pair<Int, Int>>() }

    CouiPopupOverlayEntry(
        visible = internalVisible.value,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = excludeFromBackdropCapture,
    ) {
        CouiPopupPredictiveBackEffect(
            enabled = show,
            onBackProgress = { inv ->
                if (expandedItem != null) {
                    expandFraction.snapTo(inv)
                    primaryScale.snapTo(1f + (CouiPopupDefaults.PrimaryShrunkScale - 1f) * inv)
                    maskAlpha.snapTo(inv)
                } else {
                    enterFraction.snapTo(inv)
                    originFraction.snapTo(inv)
                    enterAlpha.snapTo(inv)
                }
            },
            onBackCancelled = {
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
            },
            onBackCompleted = {
                if (expandedItem != null) expandedItem = null else currentOnDismiss()
            },
        )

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
                    val standardMinWidth = if (items.any { it.children.isNotEmpty() }) {
                        CouiMenuPanelMetrics.MinWidthWithSubMenu
                    } else {
                        CouiMenuPanelMetrics.MinWidth
                    }
                    val resolvedMinWidth = if (minWidth.isSpecified) {
                        maxOf(minWidth, standardMinWidth)
                    } else {
                        standardMinWidth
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
