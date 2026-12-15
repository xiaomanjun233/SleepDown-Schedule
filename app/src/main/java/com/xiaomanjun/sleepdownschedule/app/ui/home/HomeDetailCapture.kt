package com.xiaomanjun.sleepdownschedule.app.ui.home

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.QuickSheetSettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.app.ui.captureDetailMorphWindowSnapshot
import com.xiaomanjun.sleepdownschedule.app.ui.composeDetailMorphSnapshot
import com.xiaomanjun.sleepdownschedule.app.ui.cropToAnchoredBounds
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.ScheduleCustomizeIdExtra
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun rememberHomeDetailCapture(window: HomeWindowGeometry): HomeDetailCapture {
    val underlay = rememberGraphicsLayer()
    val popup = rememberGraphicsLayer()
    return remember(window, underlay, popup) { HomeDetailCapture(window, underlay, popup) }
}

/** The page and the Miuix popup host are siblings. Never record a popup into its own source. */
internal class HomeDetailCapture(
    private val window: HomeWindowGeometry,
    val underlay: GraphicsLayer,
    private val popup: GraphicsLayer
) {
    private var popupActive by mutableStateOf(false)
    private var requested by mutableIntStateOf(0)
    private val capturedToken = AtomicInteger(-1)

    fun stopPopupCapture() {
        popupActive = false
    }

    fun underlayRecorder(shouldRecord: () -> Boolean): Modifier = Modifier.drawWithContent {
        if (shouldRecord()) {
            underlay.record { this@drawWithContent.drawContent() }
            // Present the recorded frame without drawing all backdrop consumers again.
            drawLayer(underlay)
        } else {
            drawContent()
        }
    }

    fun popupRecorder(): Modifier = Modifier.drawWithContent {
        if (popupActive) {
            val requestedToken = requested
            if (capturedToken.get() != requestedToken) {
                popup.record {
                    this@drawWithContent.drawContent()
                }
                capturedToken.set(requestedToken)
            }
            drawLayer(popup)
        } else {
            drawContent()
        }
    }

    private suspend fun capturePopupFrame(): Bitmap? {
        popupActive = true
        val requestedToken = requested + 1
        requested = requestedToken
        var waitedFrames = 0
        while (
            capturedToken.get() != requestedToken &&
            waitedFrames < 4
        ) {
            withFrameNanos { }
            waitedFrames += 1
        }
        if (capturedToken.get() != requestedToken) return null
        return runCatching {
            popup.toImageBitmap().asAndroidBitmap()
        }.getOrNull()
    }

    fun openSettings(
        activity: Activity,
        appScope: CoroutineScope,
        density: Density,
        scheduleId: Int,
        resolveSourceBounds: () -> Rect?,
        sourceWindow: Window?,
        sourceView: View?,
        saveBeforeOpening: (() -> Unit) -> Unit
    ) {
        val detailInputNanos = System.nanoTime()
        appScope.launch {
            // Capture after the dialog has finished its IME resize. A layout-time
            // rectangle is stale when WindowManager repositions the floating window.
            val inputWindow = sourceWindow ?: activity.window
            inputWindow.currentFocus?.clearFocus()
            androidx.core.view.WindowCompat.getInsetsController(inputWindow, inputWindow.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
            kotlinx.coroutines.withTimeoutOrNull(750L) {
                while (androidx.core.view.ViewCompat.getRootWindowInsets(inputWindow.decorView)
                        ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true) withFrameNanos { }
            }
            fun returnAnchor(frame: TransitionAnchorFrame?) = TransitionAnchorProvider {
                val current = sourceView?.liveTransitionBoundsInActivity(activity, coveredWindow = true)
                    ?: resolveSourceBounds()
                if (current == null || frame == null) null else frame.copy(boundsInWindow = current)
            }
            suspend fun prepareFallback(pending: TransitionPayload): TransitionPayload {
                val anchor = pending.openingAnchor ?: return pending
                withFrameNanos { }
                val sourceBoundsInWindow = anchor.boundsInWindow
                val windowSnapshot = captureDetailMorphWindowSnapshot(
                    activity = activity,
                    rootPositionInWindow = window.inWindow,
                    rootSize = window.size,
                    overlayWindow = sourceWindow
                )
                val layeredSnapshot = if (windowSnapshot == null && sourceWindow == null) {
                    val sourceUnderlaySnapshot = runCatching {
                        underlay.toImageBitmap().asAndroidBitmap()
                    }.getOrNull()
                    val sourcePopupSnapshot = try {
                        capturePopupFrame()
                    } finally {
                        popupActive = false
                    }
                    if (sourceUnderlaySnapshot != null && sourcePopupSnapshot != null) {
                        composeDetailMorphSnapshot(sourceUnderlaySnapshot, sourcePopupSnapshot)
                    } else {
                        null
                    }
                } else {
                    null
                }
                val fullSnapshot = windowSnapshot?.bitmap ?: layeredSnapshot
                // This source is not a normal page: the home underlay and QuickSheet are two
                // sibling draw layers in the root Miuix Scaffold. Preserve their already
                // composed frame for the destination-side depth/blur renderer; cross-window
                // blur cannot reconstruct that Compose backdrop topology on ColorOS.
                val snapshotOriginInWindow = windowSnapshot?.originInWindow
                    ?: window.inWindow
                val sourceBoundsInSnapshot = sourceBoundsInWindow.translate(-snapshotOriginInWindow)
                val buttonSnapshot = fullSnapshot?.cropToAnchoredBounds(sourceBoundsInSnapshot)
                com.xiaomanjun.sleepdownschedule.glass.GlassBackendTrace.durationSince(
                    "Detail.InputThroughCapture", detailInputNanos
                )
                val captured = anchor.copy(bitmap = buttonSnapshot)
                return pending.copy(openingAnchor = captured, returnAnchorProvider = returnAnchor(captured),
                    backgroundBitmap = fullSnapshot)
            }
            // The destination must not race the draft write. Keeping the real button in
            // place while saving gives the translucent destination an unchanged live
            // underlay and ensures the first detailed-settings composition sees the
            // committed values.
            val detailSaveNanos = System.nanoTime()
            saveBeforeOpening {
                com.xiaomanjun.sleepdownschedule.glass.GlassBackendTrace.durationSince(
                    "Detail.Save", detailSaveNanos
                )
                appScope.launch {
                    com.xiaomanjun.sleepdownschedule.glass.GlassBackendTrace.durationSince(
                        "Detail.InputToOpenDispatch", detailInputNanos
                    )
                    val openingAnchor = (sourceView?.liveTransitionBoundsInActivity(activity)
                        ?: resolveSourceBounds())?.let { bounds ->
                        TransitionAnchorFrame(bounds, with(density) { 25.dp.toPx() }, bitmap = null)
                    }
                    ActivityTransitionCoordinator.open(
                        activity = activity,
                        routeId = TransitionRouteId.QuickSheetToSettingsDetail,
                        intent = Intent(activity, QuickSheetSettingsDetailActivity::class.java)
                            .putExtra(SettingsDetailPageExtra, SettingsPage.Schedule.name)
                            .putExtra(ScheduleCustomizeIdExtra, scheduleId),
                        payload = TransitionPayload(
                            openingAnchor = openingAnchor,
                            returnAnchorProvider = returnAnchor(openingAnchor),
                            openingSourceView = sourceView,
                            openingSourceWindow = sourceWindow,
                        ),
                        prepareLegacy = ::prepareFallback
                    )
                }
            }
        }
    }
}
