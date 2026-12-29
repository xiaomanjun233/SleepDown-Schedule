package com.xiaomanjun.sleepdownschedule.feature.agent

import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.view.WindowCompat
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import androidx.compose.ui.platform.LocalContext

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
        // The conversation and Home share this window. Only the composer consumes the IME.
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
