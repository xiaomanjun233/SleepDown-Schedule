package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.view.WindowCompat
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import android.view.WindowManager
import android.view.ViewTreeObserver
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
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.quantizeHomeProgressiveBackdropBlurProgress
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens

@Composable
internal fun DayAgentHostWindowEffect() {
    val window = LocalContext.current.findActivity()?.window ?: return
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(window, lifecycle, view, focus, keyboard) {
        val previousMode = window.attributes.softInputMode
        fun applyAgentWindowPolicy() {
            window.setSoftInputMode(
                (window.attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            )
            view.requestApplyInsets()
        }
        // The root popup and Home share this window. Only the composer consumes the IME.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyAgentWindowPolicy()
        // Returning from Recents can restore the Activity's default pan mode after onResume.
        val windowFocus = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) applyAgentWindowPolicy()
        }
        val tree = view.viewTreeObserver
        tree.addOnWindowFocusChangeListener(windowFocus)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                keyboard?.hide()
                focus.clearFocus(force = true)
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (tree.isAlive) tree.removeOnWindowFocusChangeListener(windowFocus)
            WindowCompat.setDecorFitsSystemWindows(window, android.os.Build.VERSION.SDK_INT < 35)
            // WindowCompat may rewrite the adjust policy while restoring decor fitting. Apply the
            // caller's original mode last so leaving the conversation cannot leave ADJUST_NOTHING
            // on the host Activity.
            window.setSoftInputMode(previousMode)
            if (window.attributes.softInputMode != previousMode) {
                window.attributes = window.attributes.apply { softInputMode = previousMode }
            }
        }
    }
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
        nativeFollowLightIntensityScale = 1f - 0.55f * blurProgress,
        content = content
    )
}
