package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeInitialTopInset
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.HomeAddMenuSelectionCornerDp
import com.xiaomanjun.sleepdownschedule.feature.course.editor.curvedCourseEditorRect
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.contentRectPx
import com.xiaomanjun.sleepdownschedule.transition.legacy.AnchoredPanelMotion
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.lerpHomeMorph
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeMorphSmoothStep
import kotlin.math.min

internal const val HomeAddMenuTargetCornerDp = 30f
internal const val HomeAddMenuConcentricInsetDp =
    HomeAddMenuTargetCornerDp - HomeAddMenuSelectionCornerDp
private const val HomeAddMenuActionContentWidthDp = 172f
internal const val HomeAddMenuActionColumnInsetDp = 2f
internal const val HomeAddMenuSelectionVerticalInsetDp = 1f
internal const val HomeAddMenuContentTopPaddingDp = 6f
internal const val HomeAddMenuModeHeightDp = 52f
internal const val HomeAddMenuSectionGapDp = 4f
internal const val HomeAddMenuDividerHeightDp = 1f
internal const val HomeAddMenuActionItemHeightDp = 40f
internal const val HomeAddMenuActionGapDp = 0f
internal const val CourseShortcutContentPaddingDp = 5f

internal fun homeAddMenuTargetRect(
    source: Rect,
    rootSize: IntSize,
    density: Float,
    actionCount: Int,
    adaptiveMetrics: HomeAdaptiveMetrics? = null,
    showModeSwitch: Boolean = true,
    actionItemHeightDp: Float = HomeAddMenuActionItemHeightDp
): Rect {
    // R_outer - R_inner = 30dp - 19dp = 11dp. Derive the shell from the compact 172dp
    // action-content width so the selected capsule has identical left, right and bottom insets.
    val width = (HomeAddMenuActionContentWidthDp + HomeAddMenuConcentricInsetDp * 2f) * density
    val height = (
        HomeAddMenuContentTopPaddingDp +
            (if (showModeSwitch) HomeAddMenuModeHeightDp +
                HomeAddMenuSectionGapDp * 2f + HomeAddMenuDividerHeightDp else 0f) +
            actionItemHeightDp * actionCount +
            HomeAddMenuActionGapDp * (actionCount - 1).coerceAtLeast(0) +
            (HomeAddMenuConcentricInsetDp - HomeAddMenuSelectionVerticalInsetDp)
        ) * density
    val marginPx = 12f * density
    val sourceGapPx = 4f * density
    val safeBounds = adaptiveMetrics?.contentRectPx(rootSize, density)
        ?: Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    val proposedTop = source.bottom + sourceGapPx
    val proposed = Rect(
        left = source.right - width,
        top = proposedTop,
        right = source.right,
        bottom = proposedTop + height
    )
    val clamped = clampHomeMorphTarget(proposed, rootSize, marginPx, safeBounds)
    // Preserve the capsule's exact trailing edge whenever the panel fits. The generic clamp keeps
    // the vertical/safe-area guarantees, while this final horizontal placement avoids reintroducing
    // a fixed 12dp inward shift when the capsule itself intentionally sits 8dp or 11dp from screen.
    val minimumRight = safeBounds.left + marginPx + clamped.width
    val alignedRight = source.right.coerceIn(minimumRight, safeBounds.right)
    return Rect(
        left = alignedRight - clamped.width,
        top = clamped.top,
        right = alignedRight,
        bottom = clamped.bottom
    )
}

internal fun homeAddMenuHitIndex(
    y: Float,
    modeHeight: Float,
    actionTop: Float,
    actionStep: Float,
    actionCount: Int
): Int {
    if (y <= modeHeight || actionCount <= 0 || actionStep <= 0f) return -1
    val actionY = (y - actionTop).coerceAtLeast(0f)
    return (actionY / actionStep).toInt().takeIf { it in 0 until actionCount } ?: -1
}

internal fun homeAddMenuShellClipEnabled(phase: HomeAnchoredOverlayPhase): Boolean =
    phase != HomeAnchoredOverlayPhase.Idle && phase != HomeAnchoredOverlayPhase.Open

internal fun homePersonalizationTrajectoryGeometry(
    source: Rect,
    target: Rect,
    rawProgress: Float,
    targetCornerRadiusPx: Float,
    sourcePressedScale: Float = 1f,
    maximumArcPx: Float = Float.MAX_VALUE
): HomeAnchoredMorphGeometry {
    val raw = rawProgress.coerceIn(0f, 1f)
    val position = AnchoredPanelMotion.OpenPositionEasing.transform(raw)
    val size = AnchoredPanelMotion.OpenSizeEasing.transform(raw)
    val pressedScale = sourcePressedScale.coerceIn(1f, 1.16f)
    val insetX = source.width * (pressedScale - 1f) / 2f
    val insetY = source.height * (pressedScale - 1f) / 2f
    val pressedSource = Rect(source.left - insetX, source.top - insetY,
        source.right + insetX, source.bottom + insetY)
    val rect = curvedCourseEditorRect(
        source = pressedSource,
        target = target,
        positionProgress = position,
        sizeProgress = size,
        pulseScale = 1f,
        maxArcPx = maximumArcPx
    )
    val surfaceAlpha = homeMorphSmoothStep(0f, 0.32f, size)
    return HomeAnchoredMorphGeometry(
        rect = rect,
        cornerRadiusPx = lerpHomeMorph(
            min(source.width, source.height) * pressedScale / 2f, targetCornerRadiusPx, size
        ),
        sourceScale = lerpHomeMorph(pressedScale, 1f, size),
        sourceAlpha = 1f - surfaceAlpha,
        surfaceAlpha = surfaceAlpha,
        contentAlpha = homeMorphSmoothStep(0.72f, 1f, size),
        pathProgress = position,
        expansionProgress = size
    )
}

internal fun homePersonalizeTargetRect(
    rootSize: IntSize,
    density: Float,
    adaptiveMetrics: HomeAdaptiveMetrics? = null
): Rect {
    if (adaptiveMetrics != null) {
        val content = adaptiveMetrics.contentRectPx(rootSize, density)
        if (!adaptiveMetrics.isLargeScreen) {
            val maxHeightDp = content.height / density.coerceAtLeast(0.001f)
            val heightRatio = when {
                maxHeightDp < 520f -> 0.78f
                maxHeightDp < 700f -> 0.74f
                else -> 0.70f
            }
            val panelHeight = minOf(content.height * heightRatio, 680f * density)
                .coerceAtLeast(minOf(content.height, 280f * density))
            val panelWidth = (content.width * 0.95f).coerceAtLeast(1f)
            val proposed = Rect(
                left = content.left + (content.width - panelWidth) / 2f,
                top = content.top + (content.height - panelHeight) / 2f,
                right = content.left + (content.width + panelWidth) / 2f,
                bottom = content.top + (content.height + panelHeight) / 2f
            )
            return clampHomeMorphTarget(proposed, rootSize, 0f, content)
        }
        val landscape = adaptiveMetrics.isTabletLandscape
        val minWidth = minOf((if (landscape) 380f else 400f) * density, content.width)
        val panelWidth = minOf(
            content.width * if (landscape) 0.40f else 0.72f,
            (if (landscape) 448f else 480f) * density
        ).coerceAtLeast(minWidth)
        val panelHeight = minOf(
            content.height * if (landscape) 0.84f else 0.78f,
            (if (landscape) 760f else 720f) * density
        ).coerceAtLeast(minOf(content.height, 420f * density))
        val left = if (adaptiveMetrics.isTabletLandscape) {
            content.right - panelWidth
        } else {
            content.left + (content.width - panelWidth) / 2f
        }
        val top = content.top + (content.height - panelHeight) / 2f
        return Rect(
            left = left,
            top = top,
            right = left + panelWidth,
            bottom = top + panelHeight
        )
    }
    val rootWidth = rootSize.width.toFloat()
    val rootHeight = rootSize.height.toFloat()
    val maxHeightDp = rootHeight / density.coerceAtLeast(0.001f)
    val heightRatio = when {
        maxHeightDp < 520f -> 0.74f
        maxHeightDp < 700f -> 0.72f
        else -> 0.68f
    }
    val topClearance = (HomeInitialTopInset.value + 8f) * density
    val centeredSafeHeight = (rootHeight - topClearance * 2f).coerceAtLeast(280f * density)
    val panelHeight = minOf(rootHeight * heightRatio, centeredSafeHeight, 680f * density)
    val panelWidth = ((rootWidth - 32f * density).coerceAtLeast(1f) * 0.95f)
    val proposed = Rect(
        left = (rootWidth - panelWidth) / 2f,
        top = (rootHeight - panelHeight) / 2f,
        right = (rootWidth + panelWidth) / 2f,
        bottom = (rootHeight + panelHeight) / 2f
    )
    return clampHomeMorphTarget(proposed, rootSize, 12f * density)
}

internal fun clampHomeMorphTarget(
    target: Rect,
    rootSize: IntSize,
    marginPx: Float,
    bounds: Rect? = null
): Rect {
    if (rootSize.width <= 0 || rootSize.height <= 0) return Rect.Zero
    val safeBounds = bounds ?: Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    val minLeft = safeBounds.left + marginPx
    val minTop = safeBounds.top + marginPx
    val maxRight = safeBounds.right - marginPx
    val maxBottom = safeBounds.bottom - marginPx
    val availableWidth = (maxRight - minLeft).coerceAtLeast(1f)
    val availableHeight = (maxBottom - minTop).coerceAtLeast(1f)
    val width = min(target.width, availableWidth)
    val height = min(target.height, availableHeight)
    val left = target.left.coerceIn(minLeft, maxRight - width)
    val top = target.top.coerceIn(minTop, maxBottom - height)
    return Rect(left, top, left + width, top + height)
}
