package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogHeader
import com.xiaomanjun.sleepdownschedule.ui.designsystem.drawContinuousRoundRect
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

@Composable
fun DialogHeader(
    title: String,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    config: ScheduleConfigEntity = defaultConfig()
) {
    LiquidDialogHeader(
        title,
        onCancel,
        backdrop,
        config,
        modifier = modifier,
        buttonBlurRadius = 8.dp,
        onConfirm = onSave
    )
}

@Composable
fun NormalizedDialogHeader(
    title: String,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    LiquidDialogHeader(title, onCancel, backdrop, config, onConfirm = onSave)
}

/** Allows the morphing editor host to defer the header's heavy variable-radius shader until Open. */
internal val LocalCourseEditorHeaderBlurEnabled = compositionLocalOf { true }

/** Fixed glass header for add/edit forms; only the fields beneath it are scrollable. */
@Composable
internal fun CourseEditorFixedHeader(
    title: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    gradientBackdrop: Backdrop? = backdrop
) {
    val headerBlurEnabled = LocalCourseEditorHeaderBlurEnabled.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(82.dp)
    ) {
        // Fade the header's backdrop into the form rather than drawing a hard horizontal strip.
        // Skip the 32-tap variable-radius pass while the shell is actively morphing (matching Glow).
        if (headerBlurEnabled) {
            ProgressiveBackdropBlur(
                backdrop = gradientBackdrop,
                modifier = Modifier.fillMaxSize(),
                tintColor = ComposeColor.Transparent,
                height = 82.dp,
                blurRadius = 26.dp,
                tintIntensity = 0f,
                direction = ProgressiveBlurDirection.TopToBottom,
                topMaskFadeStart = 0.30f,
                topMaskFadeEnd = 1f,
                topTintFadeStart = 0.30f,
                topTintFadeEnd = 1f,
                radiusFadeStart = 0.42f,
                fallbackTintStops = listOf(
                    0f to ComposeColor.Transparent,
                    1f to ComposeColor.Transparent
                )
            )
        }
        LiquidDialogHeader(
            title = title,
            onDismiss = onCancel,
            backdrop = backdrop,
            config = config,
            modifier = Modifier.fillMaxWidth().height(70.dp).then(contentModifier),
            buttonBlurRadius = 4.dp,
            onConfirm = onSave
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProjectPagerIndicator(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownPagerIndicator(
        pagerState, pageCount, modifier, backdrop = backdrop)
}
