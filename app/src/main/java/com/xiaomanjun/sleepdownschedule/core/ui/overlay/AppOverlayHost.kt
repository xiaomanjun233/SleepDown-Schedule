package com.xiaomanjun.sleepdownschedule.core.ui.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

/**
 * Tracks whether any mounted overlay requests a complete underlay backdrop capture so pages only
 * activate their full-scene producer when an overlay needs to sample it.
 */
object AppOverlayBackdropCapture {
    private var activeCount by mutableIntStateOf(0)

    val backdropCaptureNeeded: Boolean
        get() = activeCount > 0

    internal fun acquire() {
        activeCount++
    }

    internal fun release() {
        activeCount = (activeCount - 1).coerceAtLeast(0)
    }
}

@Stable
class AppOverlayState(
    val visibleState: MutableState<Boolean>,
    val enterTransition: EnterTransition,
    val exitTransition: ExitTransition,
    val zIndex: Float,
    val excludeFromBackdropCapture: Boolean,
) {
    val transitionState: MutableTransitionState<Boolean> = MutableTransitionState(false)
    var content by mutableStateOf<@Composable () -> Unit>({})
}

private var nextOverlayZIndex = 1f

val LocalAppOverlayStates = staticCompositionLocalOf<SnapshotStateList<AppOverlayState>?> { null }
val LocalRootAppOverlayStates = staticCompositionLocalOf<SnapshotStateList<AppOverlayState>?> { null }

/**
 * Sibling overlay host separating page underlay (gestures + backdrop producer) from later-drawn
 * popups/sheets/pages so overlays sample the complete page without self-sampling or recursion.
 */
@Composable
fun AppOverlayHost(
    modifier: Modifier = Modifier,
    underlayModifier: Modifier = Modifier,
    overlayHost: @Composable () -> Unit = { AppOverlayHostContent() },
    content: @Composable () -> Unit,
) {
    val localStates = remember { mutableStateListOf<AppOverlayState>() }
    val rootStates = LocalRootAppOverlayStates.current ?: localStates
    CompositionLocalProvider(
        LocalAppOverlayStates provides localStates,
        LocalRootAppOverlayStates provides rootStates,
    ) {
        Box(modifier.fillMaxSize()) {
            Box(underlayModifier.fillMaxSize()) {
                content()
            }
            overlayHost()
        }
    }
}

/**
 * Renders all overlay entries registered on the current [AppOverlayHost]. Callers providing a
 * custom `overlayHost` slot (such as `HomePopupOrchestrator`) must invoke this inside their slot.
 */
@Composable
fun AppOverlayHostContent() {
    val states = LocalAppOverlayStates.current ?: return
    states.forEach { entry ->
        key(entry) {
            val useTransition = entry.enterTransition != EnterTransition.None ||
                entry.exitTransition != ExitTransition.None
            if (!useTransition) {
                if (entry.visibleState.value) {
                    Box(Modifier.fillMaxSize().zIndex(entry.zIndex)) {
                        entry.content()
                    }
                }
            } else {
                val visible = entry.visibleState.value
                SideEffect { entry.transitionState.targetState = visible }
                LaunchedEffect(entry.transitionState.isIdle, entry.transitionState.currentState, visible) {
                    if (!visible && entry.transitionState.isIdle && !entry.transitionState.currentState) {
                        states.remove(entry)
                    }
                }
                Box(Modifier.fillMaxSize().zIndex(entry.zIndex)) {
                    AnimatedVisibility(
                        visibleState = entry.transitionState,
                        enter = entry.enterTransition,
                        exit = entry.exitTransition,
                    ) {
                        entry.content()
                    }
                }
            }
        }
    }
}

/**
 * Registers overlay content on the nearest (or root) [AppOverlayHost] so it draws as a later
 * sibling above the page underlay.
 */
@Composable
fun AppOverlayEntry(
    visible: Boolean,
    renderInRootScaffold: Boolean = false,
    excludeFromBackdropCapture: Boolean = false,
    enterTransition: EnterTransition = EnterTransition.None,
    exitTransition: ExitTransition = ExitTransition.None,
    content: @Composable () -> Unit,
) {
    val localStates = LocalAppOverlayStates.current
    val rootStates = LocalRootAppOverlayStates.current
    val targetStates = if (renderInRootScaffold) (rootStates ?: localStates) else (localStates ?: rootStates)
    if (excludeFromBackdropCapture) {
        DisposableEffect(visible) {
            if (visible) {
                AppOverlayBackdropCapture.acquire()
            }
            onDispose {
                if (visible) {
                    AppOverlayBackdropCapture.release()
                }
            }
        }
    }
    if (targetStates == null) {
        if (visible) {
            Box(Modifier.fillMaxSize()) { content() }
        }
        return
    }
    val visibleState = remember { mutableStateOf(false) }
    visibleState.value = visible
    val entry = remember(visibleState, enterTransition, exitTransition, excludeFromBackdropCapture) {
        AppOverlayState(
            visibleState = visibleState,
            enterTransition = enterTransition,
            exitTransition = exitTransition,
            zIndex = nextOverlayZIndex++,
            excludeFromBackdropCapture = excludeFromBackdropCapture,
        )
    }
    val latestContent by rememberUpdatedState(content)
    SideEffect { entry.content = latestContent }
    val useTransition = enterTransition != EnterTransition.None || exitTransition != ExitTransition.None
    LaunchedEffect(visible, targetStates) {
        if (visible && targetStates.none { it === entry }) {
            targetStates.add(entry)
        } else if (!visible && !useTransition) {
            targetStates.remove(entry)
        }
    }
    DisposableEffect(targetStates, entry) {
        if (visible && targetStates.none { it === entry }) {
            targetStates.add(entry)
        }
        onDispose {
            visibleState.value = false
            entry.transitionState.targetState = false
            targetStates.remove(entry)
        }
    }
}
