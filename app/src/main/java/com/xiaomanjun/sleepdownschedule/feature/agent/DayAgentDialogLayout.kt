package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics

internal class DayAgentDialogLayout(
    val anchoredTabletConversation: Boolean,
    val sourceRect: Rect,
    val targetRect: Rect,
    val sourceRadiusPx: Float,
    val targetRadiusPx: Float,
    val answerWidth: Dp,
    val answerMaxHeight: Dp
)

/** Window geometry is independent of incoming messages, keyboard animation and the morph fraction. */
@Composable
internal fun rememberDayAgentDialogLayout(
    metrics: HomeAdaptiveMetrics,
    source: Rect,
    sourceCornerRadius: Dp,
    homePresentation: Boolean
): DayAgentDialogLayout {
    val density = LocalDensity.current
    val statusTop = if (metrics.isLargeScreen) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return remember(metrics, source, sourceCornerRadius, homePresentation, density, statusTop) {
        with(density) {
            if (!homePresentation && metrics.isTabletLandscape) {
                val target = tabletDayAgentConversationTargetRect(
                    source, metrics.screenHeight.toPx(), this.density, metrics.safeBottom
                )
                return@remember DayAgentDialogLayout(
                    anchoredTabletConversation = true,
                    sourceRect = tabletDayAgentConversationSourceRect(source, this.density),
                    targetRect = target,
                    sourceRadiusPx = 4.dp.toPx(),
                    targetRadiusPx = 28.dp.toPx(),
                    answerWidth = target.width.toDp(),
                    answerMaxHeight = target.height.toDp()
                )
            }
            val width: Dp
            val height: Dp
            val left: Dp
            val top: Dp
            if (metrics.isLargeScreen) {
                width = minOf(metrics.screenWidth - metrics.tabletContentMargin * 2f, 760.dp)
                val availableTop = metrics.tabletContentTop
                height = minOf(metrics.screenHeight - availableTop - metrics.safeBottom - 36.dp, 640.dp)
                left = (metrics.screenWidth - width) / 2f
                val availableBottom = metrics.screenHeight - metrics.safeBottom - 18.dp
                top = (availableTop + (availableBottom - availableTop - height) / 2f).coerceAtLeast(availableTop)
            } else {
                width = metrics.screenWidth - 28.dp
                height = (metrics.screenHeight * 0.58f).coerceIn(280.dp, 560.dp)
                left = 14.dp
                top = statusTop + (metrics.screenHeight * 0.018f).coerceIn(10.dp, 20.dp)
            }
            DayAgentDialogLayout(
                anchoredTabletConversation = false,
                sourceRect = source,
                targetRect = Rect(left.toPx(), top.toPx(), left.toPx() + width.toPx(), top.toPx() + height.toPx()),
                sourceRadiusPx = sourceCornerRadius.toPx(),
                targetRadiusPx = 32.dp.toPx(),
                answerWidth = width,
                answerMaxHeight = height
            )
        }
    }
}
