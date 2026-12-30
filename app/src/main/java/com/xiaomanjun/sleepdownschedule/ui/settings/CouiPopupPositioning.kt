package com.xiaomanjun.sleepdownschedule.ui.settings

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuStyle
import com.itos.coui.shape.CouiCapsuleShape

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
internal data class CouiPopupWindowInfo(
    val windowBounds: IntRect,
    val popupMargin: IntRect,
)

@Composable
internal fun rememberCouiPopupWindowInfo(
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
