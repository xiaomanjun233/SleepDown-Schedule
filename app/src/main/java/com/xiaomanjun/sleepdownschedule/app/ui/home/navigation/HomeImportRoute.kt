package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.app.ui.unifiedImportIntent
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.material.DockImportSource
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** File shares, the assistant and the Dock must enter the same import form on large screens. */
internal class HomeImportRoute(
    private val context: Context,
    private val panes: HomePaneNavigation,
    private val largeScreen: State<Boolean>,
    private val appScope: CoroutineScope
) {
    var dockOpening by mutableStateOf(false)
        private set

    fun open(text: String? = null, files: List<Uri> = emptyList()): Boolean {
        if (largeScreen.value) {
            if (panes.importForm.submitting) return false
            panes.requestExit {
                if (text != null || files.isNotEmpty()) panes.importForm.openWith(text, files)
                panes.showPane(HomeSidebarDestination.EduImport)
            }
            return true
        }
        val activity = context.findActivity()?.takeUnless { it.isFinishing } ?: return false
        return ActivityTransitionCoordinator.openImmediate(
            activity, TransitionRouteId.HomeToUnifiedImport, unifiedImportIntent(context, text, files)
        ) !is TransitionLaunchResult.Failed
    }

    fun openFromDock(source: DockImportSource, blocked: () -> Boolean) {
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || dockOpening || blocked()) {
            source.release()
            return
        }
        if (largeScreen.value) {
            source.release()
            open()
            return
        }
        dockOpening = true
        appScope.launch {
            var sessionOwnsSource = false
            var released = false
            fun releaseSource() {
                if (released) return
                released = true
                source.release()
                dockOpening = false
            }
            try {
                val viewBounds = source.view?.liveTransitionBoundsInActivity(activity)
                val originalView = source.view?.takeIf { viewBounds != null }
                val anchor = viewBounds?.let {
                    TransitionAnchorFrame(it, minOf(it.width, it.height) / 2f, bitmap = null)
                }
                val returnAnchor = TransitionAnchorProvider {
                    originalView?.liveTransitionBoundsInActivity(activity, coveredWindow = true)?.let {
                        anchor?.copy(boundsInWindow = it, cornerRadiusPx = minOf(it.width, it.height) / 2f)
                    }
                }
                val result = ActivityTransitionCoordinator.open(
                    activity, TransitionRouteId.HomeDockToImport,
                    unifiedImportIntent(context),
                    TransitionPayload(
                        openingAnchor = anchor,
                        returnAnchorProvider = returnAnchor,
                        onSourceReleased = ::releaseSource,
                        openingSourceView = originalView,
                        floatingAddSource = true,
                    ),
                )
                sessionOwnsSource = result !is TransitionLaunchResult.Failed
            } finally {
                if (!sessionOwnsSource) releaseSource()
            }
        }
    }
}

@Composable
internal fun rememberHomeImportRoute(
    panes: HomePaneNavigation,
    isLargeScreen: Boolean,
    scope: CoroutineScope
): HomeImportRoute {
    val context = LocalContext.current
    val largeScreen = rememberUpdatedState(isLargeScreen)
    return remember(context, panes, scope) { HomeImportRoute(context, panes, largeScreen, scope) }
}

@Composable
internal fun rememberDockImportAction(
    route: HomeImportRoute,
    blocked: () -> Boolean
): (DockImportSource) -> Unit {
    val latest = rememberUpdatedState<(DockImportSource) -> Unit> { route.openFromDock(it, blocked) }
    return remember { { source: DockImportSource -> latest.value(source) } }
}
