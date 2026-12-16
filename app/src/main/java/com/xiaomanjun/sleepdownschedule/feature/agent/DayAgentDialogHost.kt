package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.quantizeHomeProgressiveBackdropBlurProgress
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens

@Composable
internal fun DayAgentHostWindowEffect(homePresentation: Boolean) {
    val dialogContext = LocalContext.current
    val hostWindow = remember(dialogContext) { dialogContext.findAgentHostActivity()?.window }
    DisposableEffect(hostWindow, homePresentation) {
        val previousSoftInputMode = hostWindow?.attributes?.softInputMode
        hostWindow?.let(::keepHostBehindAgentIme)
        // Both entry points share MainActivity. Insets must reach Compose throughout the IME
        // animation, including the day-card conversation. Fitted decor can defer the bottom
        // inset until the final layout, leaving the composer behind the rising keyboard.
        if (hostWindow != null) {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(hostWindow, false)
        }
        onDispose {
            if (previousSoftInputMode != null) {
                hostWindow.setSoftInputMode(previousSoftInputMode)
            }
            if (hostWindow != null) {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(hostWindow, true)
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun keepHostBehindAgentIme(window: Window) {
    // The Agent dialog owns IME resizing for its floating input. Keep the Activity window at its
    // original height so the home Dock stays underneath the keyboard on phones and tablets.
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
}

private tailrec fun Context.findAgentHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findAgentHostActivity()
    else -> null
}

@Composable
internal fun DayAgentDialogMaterial(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier,
    sourceCornerRadius: Dp,
    shape: () -> Shape,
    sourceTokens: GlassTokens,
    expansion: State<Float>,
    content: @Composable () -> Unit
) {
    val blurProgress by remember(expansion) {
        derivedStateOf {
            quantizeHomeProgressiveBackdropBlurProgress(agentSmoothStep(0.06f, 0.82f, expansion.value))
        }
    }
    val expandedBlur = DayAgentHomeBackdropBlur * 2f
    val nativeBlur = DayAgentCardNativeBlurRadius + (expandedBlur - DayAgentCardNativeBlurRadius) * blurProgress
    val liquidBlur = sourceTokens.blur + (expandedBlur - sourceTokens.blur) * blurProgress
    GlassSurface(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        shape = RoundedRectangle(sourceCornerRadius),
        shapeProvider = shape,
        tokens = sourceTokens.copy(blur = liquidBlur),
        nativeMaterial = true,
        nativeDockMaterial = true,
        nativeBlurRadius = nativeBlur,
        nativeFollowLightIntensityScale = 0.45f,
        content = content
    )
}
