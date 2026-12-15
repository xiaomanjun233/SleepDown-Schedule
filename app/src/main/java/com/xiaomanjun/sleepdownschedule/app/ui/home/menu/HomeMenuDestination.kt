package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeDetailCapture
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.cropToAnchoredBounds
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAddMenuTargetCornerDp
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.homeAddMenuTargetRect
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.StaticTransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun HomeMenuState.activityAnchors(
    homeWindow: HomeWindowGeometry,
    density: Density,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    parallelPhoneNavigation: Boolean
): Pair<Rect, Rect>? {
    val sourceButton = addButtonBounds ?: return null
    if (homeWindow.size.width <= 0 || homeWindow.size.height <= 0) return null
    val menuBounds = menuBoundsInRoot ?: homeAddMenuTargetRect(
        source = sourceButton,
        rootSize = homeWindow.size,
        density = density.density,
        actionCount = if (parallelPhoneNavigation) 4 else 5,
        adaptiveMetrics = homeAdaptiveMetrics,
        showModeSwitch = !parallelPhoneNavigation
    )
    return menuBounds to sourceButton
}

/** Own the menu placeholder until the destination has accepted the opening and return anchors. */
@Composable
internal fun rememberHomeMenuDestination(
    menu: HomeMenuState,
    homeWindow: HomeWindowGeometry,
    detailCapture: HomeDetailCapture,
    homeMoreButtonReturnLayer: GraphicsLayer,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    parallelPhoneNavigation: Boolean,
    appScope: CoroutineScope
): State<(TransitionRouteId, Intent) -> Unit> {
    val context = LocalContext.current
    val density = LocalDensity.current
    return rememberUpdatedState<(TransitionRouteId, Intent) -> Unit> { routeId, targetIntent ->
        if (menu.launched) return@rememberUpdatedState
        val activity = context.findActivity() ?: return@rememberUpdatedState
        if (homeAdaptiveMetrics.isLargeScreen) {
            // Large screens skip the heavy home morph: first retract the three-dot menu,
            // then open with the system default cross-activity transition. Returning lands
            // on the plain home with the menu already closed.
            menu.launched = true
            menu.request = null
            appScope.launch {
                try {
                    snapshotFlow {
                        menu.motion.phase == HomeAnchoredOverlayPhase.Idle
                    }.first { it }
                    if (!activity.isFinishing) {
                        ActivityTransitionCoordinator.openImmediate(
                            activity,
                            TransitionRouteId.TabletHomeToCourseManagement,
                            targetIntent
                        )
                    }
                } finally {
                    menu.releaseSource()
                }
            }
            return@rememberUpdatedState
        }
        val (sourceBoundsInRoot, collapseBoundsInRoot) =
            menu.activityAnchors(homeWindow, density, homeAdaptiveMetrics, parallelPhoneNavigation)
            ?: return@rememberUpdatedState
        if (sourceBoundsInRoot.width <= 2f || sourceBoundsInRoot.height <= 2f) {
            return@rememberUpdatedState
        }
        menu.launched = true
        appScope.launch {
            var openingSourceHandoffOwnedBySession = false
            var openingSourcePlaceholder: BitmapDrawable? = null
            val openingSourceOverlay = activity.window.decorView.overlay
            try {
                val fullFrame = runCatching {
                    detailCapture.underlay.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
                val sourceSnapshot = fullFrame?.cropToAnchoredBounds(sourceBoundsInRoot)
                val collapseSnapshot = runCatching {
                    homeMoreButtonReturnLayer.takeIf { it.size.width > 0 && it.size.height > 0 }
                        ?.toImageBitmap()?.asAndroidBitmap()
                }.getOrNull() ?: fullFrame?.cropToAnchoredBounds(collapseBoundsInRoot)
                // Never hide the accepted glass menu unless both the complete opening source and
                // the real top-right return button have been captured successfully.
                if (sourceSnapshot == null || collapseSnapshot == null) {
                    menu.releaseSource()
                    return@launch
                }
                val sourceBoundsInWindow = Rect(
                    left = sourceBoundsInRoot.left + homeWindow.inWindow.x,
                    top = sourceBoundsInRoot.top + homeWindow.inWindow.y,
                    right = sourceBoundsInRoot.right + homeWindow.inWindow.x,
                    bottom = sourceBoundsInRoot.bottom + homeWindow.inWindow.y
                )
                val collapseBoundsInWindow = Rect(
                    left = collapseBoundsInRoot.left + homeWindow.inWindow.x,
                    top = collapseBoundsInRoot.top + homeWindow.inWindow.y,
                    right = collapseBoundsInRoot.right + homeWindow.inWindow.x,
                    bottom = collapseBoundsInRoot.bottom + homeWindow.inWindow.y
                )
                openingSourcePlaceholder = BitmapDrawable(context.resources, sourceSnapshot).apply {
                    setBounds(
                        sourceBoundsInWindow.left.roundToInt(),
                        sourceBoundsInWindow.top.roundToInt(),
                        sourceBoundsInWindow.right.roundToInt(),
                        sourceBoundsInWindow.bottom.roundToInt()
                    )
                }
                val sourceHandoffAttached = runCatching {
                    openingSourceOverlay.add(checkNotNull(openingSourcePlaceholder))
                    true
                }.getOrDefault(false)
                if (!sourceHandoffAttached) {
                    menu.releaseSource()
                    return@launch
                }
                // Preserve the exact clicked menu until either ColorOS actually starts its spring
                // or the Legacy backend synchronously installs its own placeholder. The hidden
                // Compose frame below is still what the destination backdrop records.
                menu.sourceHidden = true
                withFrameNanos { }
                withFrameNanos { }
                val cleanBackground = runCatching {
                    detailCapture.underlay.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
                if (cleanBackground == null) {
                    menu.releaseSource()
                    return@launch
                }
                val openingAnchor = TransitionAnchorFrame(
                    boundsInWindow = sourceBoundsInWindow,
                    cornerRadiusPx = with(density) { HomeAddMenuTargetCornerDp.dp.toPx() },
                    bitmap = sourceSnapshot
                )
                val returnAnchor = TransitionAnchorFrame(
                    boundsInWindow = collapseBoundsInWindow,
                    cornerRadiusPx = minOf(collapseBoundsInRoot.width, collapseBoundsInRoot.height) / 2f,
                    bitmap = collapseSnapshot
                )
                val launchResult = ActivityTransitionCoordinator.open(
                    activity = activity,
                    routeId = routeId,
                    intent = targetIntent,
                    payload = TransitionPayload(
                        openingAnchor = openingAnchor,
                        returnAnchorProvider = StaticTransitionAnchorProvider(returnAnchor),
                        backgroundBitmap = cleanBackground,
                        onOpeningSourceHandoff = {
                            activity.runOnUiThread {
                                openingSourcePlaceholder?.let(openingSourceOverlay::remove)
                                openingSourcePlaceholder = null
                            }
                        },
                        // The source placeholder intentionally remains visible across the async
                        // Activity launch. Ask the public ColorOS API to alpha the source Activity
                        // leash when its native animation starts, preventing a stationary menu
                        // from remaining below the moving system bitmap.
                        // Source onResume happens before ColorOS finishes its CLOSE spring. Let
                        // the session-scoped backend release the hidden menu/button only after the
                        // matching native end callback (or Legacy completion/watchdog).
                        onSourceReleased = {
                            activity.runOnUiThread { menu.releaseSource() }
                        }
                    )
                )
                if (launchResult is TransitionLaunchResult.Failed) {
                    menu.releaseSource()
                    return@launch
                }
                openingSourceHandoffOwnedBySession = true
                // The Activity now owns the exact Edu-import return to the real three-dot button.
                // Silently dispose the first-level menu underneath it instead of restoring that
                // menu as a false return anchor.
                menu.destinationOwnsButtonReturn = true
                menu.request = null
            } catch (_: Throwable) {
                menu.releaseSource()
            } finally {
                if (!openingSourceHandoffOwnedBySession) {
                    openingSourcePlaceholder?.let(openingSourceOverlay::remove)
                    openingSourcePlaceholder = null
                }
            }
        }
    }
}
