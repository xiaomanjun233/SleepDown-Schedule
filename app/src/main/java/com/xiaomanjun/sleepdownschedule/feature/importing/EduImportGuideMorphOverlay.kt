package com.xiaomanjun.sleepdownschedule.feature.importing

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.glass.ui.EduImportGuideSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.fixedGuideContentSize
import com.xiaomanjun.sleepdownschedule.glass.ui.platformMotionBlurRenderEffect
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberEduImportGuideMotion
import com.xiaomanjun.sleepdownschedule.transition.legacy.detailMotionBlurRadiusDp
import kotlinx.coroutines.delay

@Composable
internal fun EduImportGuideMorphOverlay(
    adapter: EduAdapter,
    config: ScheduleConfigEntity,
    backdrop: Backdrop,
    visible: Boolean,
    expanded: Boolean,
    statusText: String?,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    guideText: String? = null,
    primaryActionLabel: String? = null
) {
    val resolvedGuideText = guideText ?: stringResource(R.string.import_browser_default_guide)
    val isLargeScreen = rememberHomeAdaptiveMetrics().isLargeScreen
    val density = LocalDensity.current
    val view = LocalView.current
    com.xiaomanjun.sleepdownschedule.core.ui.interaction.TopSurfaceStatusBar(hidden = visible)
    val islandMotion = rememberEduImportGuideMotion()
    val openMorphEasing = remember { CubicBezierEasing(0.20f, 0.48f, 0.18f, 1f) }
    val closeMorphEasing = remember { CubicBezierEasing(0.32f, 0f, 0.22f, 1f) }
    var handleDragY by remember(adapter) { mutableFloatStateOf(0f) }
    val visibleAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) 300 else 200,
            easing = if (visible) openMorphEasing else closeMorphEasing
        ),
        label = "edu-import-guide-visible"
    )
    val islandPress = remember { MutableInteractionSource() }
    val islandPressed by islandPress.collectIsPressedAsState()
    val pressProgress = animateFloatAsState(if (islandPressed) 1f else 0f,
        animationSpec = tween(if (islandPressed) 85 else 145), label = "edu-guide-press")
    val collapse by rememberUpdatedState(onCollapse)
    LaunchedEffect(visible, expanded) {
        islandMotion.animateTo(if (visible && expanded) 1f else 0f)
    }
    val activeStatus = statusText?.trim()?.takeIf { it.isNotEmpty() }
    val collapsedStatus = activeStatus?.take(7)
        ?: stringResource(if (primaryActionLabel != null) R.string.import_guide_collapsed_login else R.string.import_guide_collapsed_importing)
    val collapsedStatusStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.SemiBold
    )
    val textMeasurer = rememberTextMeasurer()
    val collapsedStatusWidth = with(density) {
        textMeasurer.measure(
            text = collapsedStatus,
            style = collapsedStatusStyle,
            maxLines = 1
        ).size.width.toDp()
    }
    LaunchedEffect(visible, expanded, activeStatus) {
        if (visible && expanded) {
            delay(5_000)
            onCollapse()
        }
    }
    val geometryProgress = islandMotion.drop.value.coerceIn(-0.04f, 1.04f)
    val widthProgress = islandMotion.spread.value.coerceIn(-0.04f, 1.04f)
    val synchronizedProgress = geometryProgress.coerceIn(0f, 1f)
    val foreground = ComposeColor.White
    val contentMotionBlurPx =
        detailMotionBlurRadiusDp(synchronizedProgress) * 0.75f * density.density

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { clip = false }
            .zIndex(10_000f)
    ) {
        val rootInsets = ViewCompat.getRootWindowInsets(view)
        val statusBarHeightPx = rootInsets
            ?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
            ?.top
            ?.takeIf { it > 0 }
            ?: WindowInsets.statusBars.getTop(density)
        val statusBarHeight = with(density) { statusBarHeightPx.toDp() }
        val topCutoutRects = rootInsets?.displayCutout?.boundingRects.orEmpty()
            .filter { it.top <= statusBarHeightPx }
        val cutoutBounds = if (topCutoutRects.isEmpty()) {
            null
        } else {
            android.graphics.Rect(
                topCutoutRects.minOf { it.left },
                topCutoutRects.minOf { it.top },
                topCutoutRects.maxOf { it.right },
                topCutoutRects.maxOf { it.bottom }
            )
        }
        val cutoutWidth = with(density) { (cutoutBounds?.width() ?: 0).toDp() }
        val cutoutHeight = with(density) { (cutoutBounds?.height() ?: 0).toDp() }
        val cameraContentGap = maxOf(cutoutWidth + 18.dp, 42.dp)
        val collapsedSideWidth = maxOf(34.dp, collapsedStatusWidth + 13.dp)
        val targetCollapsedWidth = maxOf(
            150.dp,
            cameraContentGap + collapsedSideWidth * 2f
        )
            .coerceAtMost((maxWidth - 12.dp).coerceAtLeast(0.dp))
        val collapsedWidth by animateDpAsState(
            targetValue = targetCollapsedWidth,
            animationSpec = tween(durationMillis = 240, easing = openMorphEasing),
            label = "edu-import-guide-collapsed-width"
        )
        val collapsedHeight = maxOf(32.dp, cutoutHeight + 2.dp).coerceAtMost(38.dp)
        val cameraCenterX = cutoutBounds?.let { bounds ->
            with(density) { bounds.centerX().toDp() }
        } ?: maxWidth / 2f
        val cameraCenterY = cutoutBounds?.let { bounds ->
            with(density) { bounds.centerY().toDp() }
        } ?: statusBarHeight / 2f
        val collapsedLeft = (cameraCenterX - collapsedWidth / 2f).coerceIn(
            6.dp,
            (maxWidth - collapsedWidth - 6.dp).coerceAtLeast(6.dp)
        )
        val collapsedTop = (cameraCenterY - collapsedHeight / 2f).coerceAtLeast(3.dp)
        val expandedSafeInset = 8.dp
        val guideHeaderHeight = maxOf(statusBarHeight, 38.dp)
        val guideContentTopPadding = (guideHeaderHeight - 6.dp).coerceAtLeast(32.dp)
        val expandedWidth = if (isLargeScreen) {
            (maxWidth * 0.5f).coerceAtLeast(collapsedWidth)
        } else {
            (maxWidth - expandedSafeInset * 2f).coerceAtLeast(collapsedWidth)
        }
        val expandedHeight = (guideHeaderHeight + 126.dp)
            .coerceAtMost((maxHeight - expandedSafeInset * 2f).coerceAtLeast(collapsedHeight))
        val cardWidth = collapsedWidth + (expandedWidth - collapsedWidth) * widthProgress
        val cardHeight = collapsedHeight + (expandedHeight - collapsedHeight) * geometryProgress
        val expandedLeft = (maxWidth - expandedWidth) / 2f
        val cardLeft = collapsedLeft + (expandedLeft - collapsedLeft) * widthProgress
        val cardTop = collapsedTop + (expandedSafeInset - collapsedTop) * geometryProgress

        fun roundedCornerRadius(position: Int): Dp? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            return view.rootWindowInsets
                ?.getRoundedCorner(position)
                ?.radius
                ?.takeIf { it > 0 }
                ?.let { with(density) { it.toDp() } }
        }

        val fallbackBodyCorner = 30.dp
        val expandedBodyCorner = listOfNotNull(
            roundedCornerRadius(android.view.RoundedCorner.POSITION_TOP_LEFT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_TOP_RIGHT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_BOTTOM_LEFT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)
        ).maxOrNull() ?: fallbackBodyCorner
        val collapsedCorner = collapsedHeight / 2f
        val cardCorner = collapsedCorner +
            (expandedBodyCorner - collapsedCorner) * synchronizedProgress
        val cardShape = RoundedRectangle(cardCorner)
        val expandedContentAlpha = synchronizedProgress
        val collapsedContentAlpha = 1f - synchronizedProgress
        val handleCollapseThreshold = with(density) { 18.dp.toPx() }

        // A morphing panel must own its corners instead of inheriting a COUIButton capsule rim.
        Box(
            modifier = Modifier.align(Alignment.TopStart)
                .offset(x = cardLeft, y = cardTop).width(cardWidth).height(cardHeight)
                .graphicsLayer {
                    alpha = visibleAlpha
                    scaleX = 1f - pressProgress.value * 0.045f
                    scaleY = 1f - pressProgress.value * 0.045f
                    clip = false
                }
                .clickable(
                    interactionSource = islandPress,
                    indication = null, enabled = visible && !expanded, onClick = onExpand
                )
                .pointerInput(visible, expanded, handleCollapseThreshold) {
                    if (visible && expanded) detectVerticalDragGestures(
                        onDragStart = { handleDragY = 0f },
                        onDragCancel = { handleDragY = 0f },
                        onDragEnd = {
                            if (handleDragY <= -handleCollapseThreshold) collapse()
                            handleDragY = 0f
                        },
                    ) { _, dragAmount -> handleDragY += dragAmount }
                }
        ) {
            EduImportGuideSurface(backdrop, config, cardShape, solidShade = geometryProgress < 0.04f, modifier = Modifier.fillMaxSize(),
                glow = expanded && geometryProgress >= 0.04f) {
            Box(Modifier.fillMaxSize().clip(cardShape).drawBehind {
                if (pressProgress.value > 0f) drawRect(ComposeColor.White.copy(alpha = 0.16f * pressProgress.value))
            }) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fixedGuideContentSize(collapsedWidth, collapsedHeight)
                        .padding(horizontal = 13.dp)
                        .graphicsLayer {
                            alpha = collapsedContentAlpha
                            scaleX = 1f - 0.04f * synchronizedProgress
                            scaleY = 1f - 0.04f * synchronizedProgress
                            compositingStrategy = if (contentMotionBlurPx > 0.01f) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                            renderEffect = platformMotionBlurRenderEffect(contentMotionBlurPx)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_school_import),
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = collapsedStatus,
                        color = foreground,
                        style = collapsedStatusStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier
                        .fixedGuideContentSize(expandedWidth, expandedHeight)
                        .graphicsLayer {
                            alpha = expandedContentAlpha
                            translationY = (1f - expandedContentAlpha) * 6.dp.toPx()
                        }
                        .padding(
                            start = 18.dp,
                            top = guideContentTopPadding,
                            end = 18.dp,
                            bottom = 6.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedRectangle(12.dp))
                                .background(foreground.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_school_import),
                                contentDescription = null,
                                tint = foreground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = primaryActionLabel ?: adapter.school.name,
                                color = foreground,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (primaryActionLabel != null) adapter.school.name
                                    else stringResource(
                                        R.string.import_guide_author,
                                        adapter.maintainer.ifBlank { stringResource(R.string.import_guide_community) }
                                    ),
                                color = foreground.copy(alpha = 0.66f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (primaryActionLabel == null && adapter.description.isNotBlank()) {
                        Text(
                            text = adapter.description,
                            modifier = Modifier.fillMaxWidth(),
                            color = foreground.copy(alpha = 0.56f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(foreground.copy(alpha = 0.14f))
                    )
                    Text(
                        text = activeStatus
                            ?: resolvedGuideText,
                        color = foreground.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    translationY = handleDragY.coerceIn(-10f, 8f) * 0.25f
                                }
                                .width(38.dp)
                                .height(4.dp)
                                .clip(Capsule())
                                .background(foreground.copy(alpha = 0.34f))
                        )
                    }
                }
            }
            }
        }
    }
}
