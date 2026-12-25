package com.itos.coui.menu

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiSpotlightTouch
import com.itos.coui.effect.CouiStateProgress
import com.itos.coui.input.isCouiTouchCancelled
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion

/** Observes pointer coordinates in Initial pass without consuming, forwarding to one [CouiMenuPanelBox] spotlight. */
class CouiMenuSpotlightBridge {
    internal var surfaceCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    internal var touch: CouiSpotlightTouch by mutableStateOf(CouiSpotlightTouch(Offset.Unspecified, false))

    fun clear() {
        if (touch.pressed) touch = touch.copy(pressed = false)
    }
}

@Composable
fun rememberCouiMenuSpotlightBridge(): CouiMenuSpotlightBridge = remember { CouiMenuSpotlightBridge() }

fun Modifier.observeCouiMenuSpotlight(
    bridge: CouiMenuSpotlightBridge,
    enabled: Boolean,
): Modifier = if (!enabled) this else pointerInput(bridge, enabled) {
    try {
        awaitPointerEventScope {
            var hostCoordinates: LayoutCoordinates? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val active = event.changes.firstOrNull { it.pressed }
                if (active == null || event.isCouiTouchCancelled()) {
                    bridge.clear()
                    continue
                }
                val surface = bridge.surfaceCoordinates?.takeIf { it.isAttached }
                if (surface == null) {
                    bridge.clear()
                    continue
                }
                val local = if (hostCoordinates != null && hostCoordinates.isAttached) {
                    surface.localPositionOf(hostCoordinates, active.position)
                } else {
                    active.position
                }
                if (local.x.isFinite() && local.y.isFinite()) {
                    bridge.touch = CouiSpotlightTouch(local, pressed = true)
                } else {
                    bridge.clear()
                }
            }
        }
    } finally {
        bridge.clear()
    }
}

fun Modifier.observeCouiMenuSpotlight(
    bridge: CouiMenuSpotlightBridge,
    enabled: Boolean,
    hostCoordinates: () -> LayoutCoordinates?,
): Modifier = if (!enabled) this else pointerInput(bridge, enabled) {
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val active = event.changes.firstOrNull { it.pressed }
                if (active == null || event.isCouiTouchCancelled()) {
                    bridge.clear()
                    continue
                }
                val surface = bridge.surfaceCoordinates?.takeIf { it.isAttached }
                val host = hostCoordinates()?.takeIf { it.isAttached }
                if (surface == null) {
                    bridge.clear()
                    continue
                }
                val local = if (host != null) {
                    surface.localPositionOf(host, active.position)
                } else {
                    active.position
                }
                if (local.x.isFinite() && local.y.isFinite()) {
                    bridge.touch = CouiSpotlightTouch(local, pressed = true)
                } else {
                    bridge.clear()
                }
            }
        }
    } finally {
        bridge.clear()
    }
}

/** Public layout constants matching COUI-Kit [Menu] geometry. */
object CouiMenuPanelMetrics {
    val MinWidth: Dp = CouiMenuMinWidth
    val MinWidthWithSubMenu: Dp = CouiMenuMinWidthWithSubMenu
    val MaxWidth: Dp = CouiMenuMaxWidth
    val RowMinHeight: Dp = CouiMenuItemHeight
    val ContentVerticalPadding: Dp = CouiMenuContentVerticalPadding
    val ItemHorizontalInset: Dp = CouiMenuItemStateHorizontalInset
    val ItemVerticalInset: Dp = CouiMenuItemStateVerticalInset
    val SubMenuMergeThreshold: Float = CouiMenuDefaults.subMenuMergeThreshold
}

/**
 * Renders one authentic COUI-Kit [Menu] panel (CouiShape, Kawase 160 blur + CouiEdge contour +
 * single Offscreen spotlight + real window-space CouiShadowRenderer + soft ambient/contact shadow +
 * CouiTouchMotion elastic deformation) while letting the host own open/close morph geometry,
 * slide-selection, and cascading transitions.
 */
@Composable
fun CouiMenuPanelBox(
    style: CouiMenuStyle,
    backdrop: CouiBackdrop?,
    modifier: Modifier = Modifier,
    surfaceModifier: Modifier = Modifier,
    blurEnabled: Boolean? = null,
    interactive: Boolean = true,
    touchMotion: CouiTouchMotion = rememberCouiTouchMotion(false),
    parentTouchMotion: CouiTouchMotion? = null,
    panelAlpha: () -> Float = { 1f },
    shadowAlpha: () -> Float = panelAlpha,
    clipShape: Shape = style.shape,
    clipTop: (() -> Float)? = null,
    clipHeight: (() -> Float)? = null,
    transitionProgress: (() -> Float)? = null,
    collapseBlend: (() -> Float)? = null,
    mergeSource: CouiMenuMaterialSource? = null,
    onMaterialSource: ((CouiMenuMaterialSource?) -> Unit)? = null,
    onSurfacePositioned: ((LayoutCoordinates) -> Unit)? = null,
    inputTarget: ((Offset, Boolean) -> LayoutCoordinates?)? = null,
    spotlightBridge: CouiMenuSpotlightBridge? = null,
    attachTouchInput: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalCouiMenuStyle provides style) {
        val stationaryMotion = remember { CouiMenuMotion(stationary = true) }
        val shadow = rememberCouiMenuShadow(
            shape = clipShape,
            motion = stationaryMotion,
            touchMotion = touchMotion,
            transitionProgress = transitionProgress,
            parentTouchMotion = parentTouchMotion,
            nodeAlpha = panelAlpha,
            outlineAlpha = shadowAlpha,
            clipTopProvider = clipTop,
            clipHeightProvider = clipHeight,
        )
        val useMaterial = backdrop != null
        val material = if (useMaterial) {
            couiMenuMaterial(
                backdrop = backdrop,
                shape = clipShape,
                interactive = interactive,
                motion = stationaryMotion,
                touchMotion = touchMotion,
                themeTintEnabled = style.themeTint.isSpecified && style.themeTint.alpha > 0f,
                inputTarget = inputTarget,
                transitionProgress = transitionProgress,
                parentTouchMotion = parentTouchMotion,
                collapseBlend = collapseBlend,
                mergeSource = mergeSource,
                externalTouch = spotlightBridge?.let { b -> { b.touch } },
                blurOverride = blurEnabled,
            )
        } else {
            CouiMenuMaterial()
        }
        SideEffect { onMaterialSource?.invoke(material.source) }
        val fallbackColor = if (useMaterial) Color.Transparent else style.colors.surface.copy(alpha = 1f)
        val fallbackModifier = when {
            useMaterial -> Modifier
            clipShape is CouiDynamicSubRectShape -> Modifier.drawWithCache {
                val bgPath = Path()
                onDrawWithContent {
                    transitionProgress?.invoke()
                    bgPath.rewind()
                    bgPath.addOutline(clipShape.createOutline(size, layoutDirection, this))
                    drawPath(bgPath, fallbackColor)
                    drawContent()
                }
            }
            else -> Modifier.background(fallbackColor, clipShape)
        }
        val clipModifier = if (clipShape is CouiDynamicSubRectShape) {
            Modifier.drawWithCache {
                val dynamicPath = Path()
                onDrawWithContent {
                    transitionProgress?.invoke()
                    dynamicPath.rewind()
                    dynamicPath.addOutline(clipShape.createOutline(size, layoutDirection, this))
                    clipPath(dynamicPath) { this@onDrawWithContent.drawContent() }
                }
            }
        } else {
            Modifier.clip(clipShape)
        }
        val panelTransform = Modifier.graphicsLayer {
            val sx = if (parentTouchMotion == null) touchMotion.scaleX.value
            else parentTouchMotion.scaleX.value + touchMotion.scaleX.value - 1f
            val sy = if (parentTouchMotion == null) touchMotion.scaleY.value
            else parentTouchMotion.scaleY.value + touchMotion.scaleY.value - 1f
            scaleX = sx
            scaleY = sy
            translationX = touchMotion.translationX.value + (parentTouchMotion?.translationX?.value ?: 0f)
            translationY = touchMotion.translationY.value + (parentTouchMotion?.translationY?.value ?: 0f)
            alpha = panelAlpha().coerceIn(0f, 1f)
            transformOrigin = TransformOrigin.Center
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        val touchInputModifier = if (attachTouchInput && spotlightBridge == null) material.input else Modifier
        Box(
            modifier = modifier.then(shadow.drawing),
            propagateMinConstraints = true,
        ) {
            Box(
                modifier = surfaceModifier
                    .then(panelTransform)
                    .then(shadow.surface)
                    .onGloballyPositioned { coords ->
                        spotlightBridge?.surfaceCoordinates = coords
                        onSurfacePositioned?.invoke(coords)
                    }
                    .then(fallbackModifier)
                    .then(clipModifier)
                    .then(material.drawing)
                    .then(touchInputModifier),
                propagateMinConstraints = true,
                content = content,
            )
        }
    }
}

/**
 * Renders one COUI-Kit [Menu] row while preserving SleepDown's neutral dropdown selection state:
 * transparent row background (no blue selected pill), normal `onSurface` text/icon color, and a
 * neutral trailing checkmark on selected non-submenu rows; submenu rows show the animated COUI
 * popup-next indicator.
 */
@Composable
fun CouiMenuSelectionRow(
    style: CouiMenuStyle,
    text: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: (@Composable (Modifier, Color) -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    submenu: Boolean = false,
    submenuExpanded: Boolean = false,
    sharedMaskVisible: Boolean = false,
    indicatorRotation: (() -> Float)? = null,
    onClick: (() -> Unit)? = null,
) {
    CompositionLocalProvider(LocalCouiMenuStyle provides style) {
        val interactionSource = remember { MutableInteractionSource() }
        val onSurfaceColor = style.colors.onSurface
        val showCheckmark = selected && !submenu
        val textColor = if (enabled) {
            onSurfaceColor
        } else {
            onSurfaceColor.copy(alpha = CouiMenuDefaults.disabledContentAlpha)
        }
        val checkmarkColor = style.colors.onSurfaceVariant
        val role = if (submenu) Role.Button else Role.RadioButton
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = CouiMenuItemHeight)
                .padding(horizontal = CouiMenuItemStateHorizontalInset, vertical = CouiMenuItemStateVerticalInset)
                .clip(style.itemShape)
                .then(couiMenuItemMask(interactionSource, enabled && onClick != null, sharedMaskVisible, dark = style.isDark))
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            enabled = enabled,
                            interactionSource = interactionSource,
                            indication = null,
                            role = role,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(
                    horizontal = CouiMenuItemContentHorizontalPadding,
                    vertical = CouiMenuItemContentVerticalPadding - CouiMenuItemStateVerticalInset,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                icon(Modifier.size(CouiMenuItemIconSize), textColor)
                Spacer(Modifier.width(CouiMenuItemIconSpacing))
            }
            CouiMenuLabel(
                style = style,
                text = text,
                textColor = textColor,
                onSurface = onSurfaceColor,
                enabled = enabled,
                submenu = submenu,
                expanded = submenuExpanded,
                checkmark = showCheckmark,
                summary = summary,
                indicatorRotation = indicatorRotation,
                checkmarkTint = checkmarkColor,
            )
        }
    }
}

/** Public wrapper exposing COUI-Kit's spring-gliding press/slide-selection capsule indicator. */
@Composable
fun CouiMenuSelectionIndicator(
    style: CouiMenuStyle,
    itemTop: Dp?,
    itemHeight: Dp,
    visible: Boolean,
    session: Int,
    onFadeOutFinished: () -> Unit,
    pressHandoff: Boolean = false,
) {
    CompositionLocalProvider(LocalCouiMenuStyle provides style) {
        val progress = remember(session) { CouiStateProgress() }
        CouiMenuPressedIndicator(
            itemTop = itemTop,
            visible = visible,
            progress = progress,
            pressHandoff = pressHandoff,
            onFadeOutFinished = onFadeOutFinished,
            itemHeight = itemHeight,
        )
    }
}

/** Public wrapper exposing COUI-Kit's native menu scrollbar for scrollable popup panels. */
@Composable
fun Modifier.couiMenuPanelScrollBar(
    scrollState: ScrollState,
    expanded: Boolean,
    scrollEnabled: Boolean,
    dark: Boolean,
): Modifier {
    val bar = remember(scrollState) { CouiMenuScrollBar(scrollState) }
    return then(
        couiMenuScrollBar(
            bar = bar,
            visible = expanded,
            enabled = scrollEnabled,
            dark = dark,
            contentPadding = CouiMenuContentVerticalPadding,
        )
    )
}

/**
 * Continuous COUI superellipse clip shape for a dynamic sub-rectangle inside a larger container
 * (used by cascading secondary morphs and directional reveal clips without falling back to
 * plain circular RoundRects or foreign squircles).
 */
class CouiDynamicSubRectShape(
    private val base: Shape,
    private val rectProvider: (Size) -> Rect,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rect = rectProvider(size)
        val w = rect.width.coerceAtLeast(0f)
        val h = rect.height.coerceAtLeast(0f)
        if (w <= 0f || h <= 0f) return Outline.Rectangle(Rect.Zero)
        val outline = base.createOutline(Size(w, h), layoutDirection, density)
        val offset = Offset(rect.left, rect.top)
        val path = Path()
        when (outline) {
            is Outline.Generic -> path.addPath(outline.path, offset)
            is Outline.Rounded -> {
                val rr = outline.roundRect
                path.addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = rr.left + offset.x,
                        top = rr.top + offset.y,
                        right = rr.right + offset.x,
                        bottom = rr.bottom + offset.y,
                        topLeftCornerRadius = rr.topLeftCornerRadius,
                        topRightCornerRadius = rr.topRightCornerRadius,
                        bottomRightCornerRadius = rr.bottomRightCornerRadius,
                        bottomLeftCornerRadius = rr.bottomLeftCornerRadius,
                    )
                )
            }
            is Outline.Rectangle -> path.addRect(outline.rect.translate(offset))
        }
        return Outline.Generic(path)
    }
}
