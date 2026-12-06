package com.xiaomanjun.sleepdownschedule.transition

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import androidx.compose.ui.geometry.Rect as ComposeRect
import com.xiaomanjun.sleepdownschedule.glass.captureGlassWindowRegion
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/** Owns only the SDK handshake. Business anchors and source pixels stay in the existing payload. */
internal class SharedViewKitBackend(
    private val api: SharedViewKitApi = PlatformSharedViewKitApi
) : TransitionBackend {
    override val name = "sharedViewKit"
    private val handler = Handler(Looper.getMainLooper())
    private val resources = mutableMapOf<TransitionSessionId, Resource>()
    private var movingSession: TransitionSessionId? = null

    private class Resource(
        val session: TransitionSession,
        val source: WeakReference<Activity>,
        val capabilities: SharedViewKitCapabilities,
        val generation: Long,
        val kitBitmap: Bitmap?,
        val sourceView: View,
        val openingViewBounds: Rect?,
        var closing: Boolean = false,
        var watchdog: Runnable? = null
    ) {
        val projection = sourceView as? SharedViewKitSourceView
        private val originalAlpha = sourceView.alpha
        private val originalVisibility = sourceView.visibility
        var kitReturnBitmap: Bitmap? = null
        var pendingReturnAnchor: TransitionAnchorFrame? = null
        var releaseReturnCover: (() -> Unit)? = null
        var returnStarted = false
        var coverAttached = false
        /**
         * The vendor path may return the same Bitmap instance from its own copy step and recycle it
         * when the request is rejected. Only this app-owned software copy is ever handed over, so a
         * failed handshake can never invalidate the payload bitmap that Legacy still needs.
         */
        fun recycleKitBitmap() {
            releaseReturnCover?.invoke()
            releaseReturnCover = null
            if (!coverAttached) pendingReturnAnchor?.bitmap?.let { if (!it.isRecycled) it.recycle() }
            pendingReturnAnchor = null
            if (projection != null) projection.release() else {
                sourceView.alpha = originalAlpha
                sourceView.visibility = originalVisibility
                (sourceView as? LiveTransitionSourceView)?.clearSoftwareFrame()
            }
            kitBitmap?.let { if (!it.isRecycled) it.recycle() }
            kitReturnBitmap?.let { if (!it.isRecycled) it.recycle() }
            kitReturnBitmap = null
        }
    }

    override suspend fun open(request: TransitionOpenRequest): TransitionBackendOpenResult {
        val payload = request.payload
        val anchor = payload?.openingAnchor
        val liveView = request.payload?.openingSourceView?.takeIf { it.isLiveTransitionSource(request.activity) }
        if (anchor == null || !anchor.hasBounds || (liveView == null && !anchor.isValid) ||
            !anchor.cornerRadiusPx.isFinite() || anchor.cornerRadiusPx < 0f)
            return rejected("invalidAnchor")
        if (request.route.requiresLiveSourceView && liveView == null)
            return rejected("liveSourceUnavailable")
        if (request.activity.isDestroyed || request.activity.isFinishing ||
            request.activity.isInMultiWindowMode || request.activity.isInPictureInPictureMode)
            return rejected("unsupportedWindow")
        if (movingSession != null) return rejected(AnimationInProgressReason)
        val capabilities = sdk("capability") {
            val protocol = api.supportedProtocol()
            if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_SHARED_VIEW_KIT_TEST)
                Log.i("SharedViewKit", "route=${request.route.id.wireName} supportedProtocol=$protocol")
            if (protocol > 0) SharedViewKitCapabilities.from(api.extras()) else null
        }
            ?: return rejected("unsupportedProtocol")
        // Pilot routes must be able to return safely when their business source was removed.
        if (!request.route.oneWay && capabilities.missingTargetBackType == null) return rejected("safeReturnUnavailable")
        val viewBounds = liveView?.liveTransitionBoundsOnScreen(request.activity)
        if (liveView != null && viewBounds == null) return rejected("liveSourceBoundsUnavailable")
        val radius = (liveView as? LiveTransitionSourceView)?.sourceRadiusPx ?: anchor.cornerRadiusPx
        // Keep the ROM's software input private. Some ROMs reclaim it after rejection or return.
        val kitBitmap = when (liveView) {
            is LiveTransitionSourceView -> {
                val screenBounds = checkNotNull(viewBounds)
                val window = payload?.openingSourceWindow ?: request.activity.window
                val beforePress = liveView.copyRestFrame(window, screenBounds)
                val existingFrame = anchor.bitmap?.takeIf {
                    it.width == liveView.width && it.height == liveView.height
                }
                val frame = beforePress ?: existingFrame?.softwareCopyForKit(radius) ?: run {
                    val rect = window.decorView.screenBoundsInWindow(screenBounds)
                    captureGlassWindowRegion(window, ComposeRect(rect.left.toFloat(), rect.top.toFloat(),
                        rect.right.toFloat(), rect.bottom.toFloat()))?.let {
                        try { it.softwareCopyForKit(radius) } finally { it.recycle() }
                    }
                }
                frame ?: return rejected("softwareFrameUnavailable")
            }
            null -> anchor.bitmap?.softwareCopyForKit(radius) ?: return rejected("softwareBitmapUnavailable")
            else -> null
        }
        if (movingSession != null) {
            kitBitmap?.recycle()
            return rejected(AnimationInProgressReason)
        }
        if (liveView is LiveTransitionSourceView &&
            (liveView.liveTransitionBoundsOnScreen(request.activity) != viewBounds ||
                !liveView.prepareSoftwareFrame(kitBitmap))) {
            kitBitmap?.recycle()
            return rejected("liveSourceChangedBeforeLaunch")
        }
        // Window sampling has already composited the material against its backdrop. Rounded
        // corners alone do not require the SDK's translucent-source crossfade.
        val liveSourceColor = if (liveView != null) {
            anchor.surfaceColor ?: kitBitmap?.let { transitionSurfaceColor(it, Color.TRANSPARENT) }
                ?.takeUnless { it == Color.TRANSPARENT }
        } else null
        val crossfade = capabilities.viewWithAlpha && liveSourceColor?.let { Color.alpha(it) < 255 } == true
        if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_SHARED_VIEW_KIT_TEST) {
            Log.i("SharedViewKit", "route=${request.route.id.wireName} source=${if (liveView != null) "live-view" else "bitmap-projection"} bounds=$viewBounds alpha=$crossfade")
        }
        val session = request.session
        val sourceView = liveView ?: SharedViewKitSourceView.attach(request.activity, anchor, checkNotNull(kitBitmap))
        if (sourceView == null) {
            kitBitmap?.recycle()
            return rejected("sourceViewUnavailable")
        }
        if (!session.moveTo(TransitionSessionState.NativeRegistered)) {
            (sourceView as? SharedViewKitSourceView)?.release()
            (sourceView as? LiveTransitionSourceView)?.clearSoftwareFrame()
            kitBitmap?.recycle()
            return rejected("invalidSessionState")
        }
        val resource = Resource(session, WeakReference(request.activity), capabilities, session.nextCallbackGeneration(),
            kitBitmap, sourceView, viewBounds)
        resource.projection?.onNativeSourceRestored = {
            dispatch { if (current(resource) && resource.closing && resource.returnStarted) showReturnCover(resource) }
        }
        resources[session.id] = resource
        if (!TransitionPayloadStore.registerCleanup(session.id) { dispatch { release(session.id) } }) {
            release(session.id)
            return rejected("sessionReleased")
        }
        val callbacks = SharedViewKitCallbacks(
            onStart = { mode -> handler.post { onStart(resource, mode) } },
            onEnd = { mode -> handler.post { onEnd(resource, mode) } },
            onCancel = { mode -> handler.post {
                if (current(resource)) {
                    if (mode == SharedViewKitContract.Back && resource.closing) complete(resource)
                    else if (mode == SharedViewKitContract.Open && !resource.closing &&
                        resource.session.currentState in setOf(TransitionSessionState.NativeRegistered, TransitionSessionState.NativeRunning))
                        fallback(resource, "openCancelled")
                }
            } }
        )
        val extras = Bundle().apply {
            putFloat(SharedViewKitContract.Radius, resource.projection?.radiusPx ?: radius)
            capabilities.fallbackType?.let { putInt(SharedViewKitContract.FallbackType, it) }
            if (liveView != null) {
                liveSourceColor?.let { putInt(SharedViewKitContract.Color, it) }
                if (crossfade) putBoolean(SharedViewKitContract.ViewWithAlpha, true)
            } else {
                val background = payload?.backgroundColor ?: Color.TRANSPARENT
                putInt(SharedViewKitContract.Color, anchor.surfaceColor
                    ?: kitBitmap?.let { transitionSurfaceColor(it, background) } ?: background)
            }
        }
        val options = sdk("options") { api.options(sourceView, extras, callbacks) }
        if (options == null) {
            session.invalidateCallbacks()
            release(session.id)
            return rejected("optionsUnavailable")
        }
        return try {
            movingSession = session.id
            request.launchActivity(request.intent, options.toBundle())
            watch(resource)
            TransitionBackendOpenResult.Started
        } catch (_: RuntimeException) {
            session.invalidateCallbacks()
            release(session.id)
            rejected("activityStartFailed")
        }
    }

    override fun requestClose(activity: Activity, session: TransitionSession): Boolean {
        val resource = resources[session.id] ?: return false
        if (session.currentState !in setOf(TransitionSessionState.NativeRunning, TransitionSessionState.Open) ||
            (movingSession != null && movingSession != session.id)) {
            fallback(resource, "closeStateUnavailable")
            return false
        }
        val source = resource.source.get()?.takeUnless { it.isDestroyed || it.isFinishing }
        val payload = TransitionPayloadStore.payload(session.id)
        val anchor = runCatching { payload?.returnAnchorProvider?.resolve() }.getOrNull()
        val liveReturnTarget = source != null && resource.openingViewBounds != null &&
            resource.sourceView.isTransitionReturnTarget(source) &&
            (payload?.returnAnchorProvider == null || anchor?.hasBounds == true)
        val liveReturnBounds = if (liveReturnTarget && source != null) {
            resource.sourceView.liveTransitionBoundsOnScreen(source, coveredWindow = true)
        } else null
        val bundle = Bundle().apply {
            // Re-arm the default shared return on the exiting Activity even for a
            // stationary source. The finish call follows after the SDK receives this.
            if (resource.capabilities.defaultReturnSupported) {
                putInt(SharedViewKitContract.BackType, SharedViewKitContract.DefaultBackType)
            }
            val original = resource.openingViewBounds
            if (original != null) {
                if (!liveReturnTarget || (liveReturnBounds != null &&
                    (liveReturnBounds.width() != original.width() || liveReturnBounds.height() != original.height()))) {
                    putInt(SharedViewKitContract.BackType, checkNotNull(resource.capabilities.missingTargetBackType))
                } else if (liveReturnBounds != null && liveReturnBounds != original && resource.capabilities.explicitBounds) {
                    putParcelable(SharedViewKitContract.Bounds, liveBoundsForKit(resource.sourceView, liveReturnBounds, resource.capabilities))
                }
                // Leave the SDK's registered View in charge when it stayed in place.
                return@apply
            }
            if (source != null && anchor?.isValid == true) {
                putParcelable(SharedViewKitContract.Bounds, boundsForKit(source.window.decorView, anchor, resource.capabilities))
                putFloat(SharedViewKitContract.Radius, anchor.cornerRadiusPx)
                if (resource.projection != null && resource.capabilities.returnBitmap) {
                    anchor.bitmap?.softwareCopyForKit(anchor.cornerRadiusPx)?.let { bitmap ->
                        // The opening menu and the return FAB are different surfaces. Updating
                        // bounds alone leaves the SDK animating the opening menu's old pixels.
                        resource.kitReturnBitmap = bitmap
                        putParcelable(SharedViewKitContract.Bitmap, bitmap)
                    }
                }
            } else putInt(SharedViewKitContract.BackType, checkNotNull(resource.capabilities.missingTargetBackType))
            val pixels = if (resource.projection != null) resource.kitReturnBitmap ?: anchor?.bitmap else null
            putInt(SharedViewKitContract.Color, anchor?.surfaceColor ?: pixels?.let {
                transitionSurfaceColor(it, android.graphics.Color.TRANSPARENT)
            } ?: android.graphics.Color.TRANSPARENT)
        }
        if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_SHARED_VIEW_KIT_TEST) {
            val backType = bundle.getInt(SharedViewKitContract.BackType, -1)
            Log.i("SharedViewKit", "route=${session.routeId.wireName} returnViewBounds=$liveReturnBounds backType=$backType")
        }
        val updated = bundle.isEmpty || sdk("return") { api.updateReturn(activity, bundle); true } == true
        if (!updated || !session.moveTo(TransitionSessionState.Closing)) {
            fallback(resource, "returnUpdateFailed")
            return false
        }
        resource.closing = true
        movingSession = session.id
        // Prepare pixels only. Do not draw a second button underneath the whole return animation.
        if (resource.projection != null && source != null && anchor?.isValid == true) {
            (resource.kitReturnBitmap ?: anchor.bitmap)?.softwareCopyForKit(anchor.cornerRadiusPx)?.let { bitmap ->
                resource.pendingReturnAnchor = anchor.copy(bitmap = bitmap)
            }
        }
        watch(resource)
        return true
    }

    private fun onStart(resource: Resource, mode: Int) {
        if (!current(resource)) return
        if (mode == SharedViewKitContract.Back && resource.closing) resource.returnStarted = true
        if (mode == SharedViewKitContract.Open && !resource.closing &&
            resource.session.moveFrom(TransitionSessionState.NativeRegistered, TransitionSessionState.NativeRunning)) {
            TransitionPayloadStore.handoffOpeningSource(resource.session.id)
            resource.projection?.visibility = View.INVISIBLE
        }
    }

    private fun onEnd(resource: Resource, mode: Int) {
        if (!current(resource)) return
        if (mode == SharedViewKitContract.Back && resource.closing) complete(resource)
        else if (mode == SharedViewKitContract.Open && !resource.closing) {
            onStart(resource, mode)
            if (resource.session.moveFrom(TransitionSessionState.NativeRunning, TransitionSessionState.Open)) {
                disarm(resource)
                if (movingSession == resource.session.id) movingSession = null
                ActivityTransitionCoordinator.finishOneWayOpen(resource.session)
            }
        }
    }

    private fun fallback(resource: Resource, reason: String) {
        if (!current(resource)) return
        Log.d("ActivityTransition", "backend=$name route=${resource.session.routeId.wireName} fallback=$reason")
        resource.session.invalidateCallbacks()
        release(resource.session.id)
        // The destination may already exist: let its existing host play Legacy, never launch twice.
        TransitionPayloadStore.handoffOpeningSource(resource.session.id)
        resource.session.moveTo(TransitionSessionState.LegacyRunning)
    }

    private fun complete(resource: Resource) {
        if (!current(resource)) return
        // ROMs without a source-alpha signal get an end-only handoff, never an early cover.
        showReturnCover(resource)
        val source = resource.source.get()?.takeUnless { it.isDestroyed || it.isFinishing }
        val releaseReturnCover = resource.releaseReturnCover
        resource.releaseReturnCover = null
        TransitionPayloadStore.releaseSource(resource.session.id)
        releaseReturnCover?.let { if (source != null) ReturnCoverHandoff(source.window.decorView, it).start() else it() }
        resource.session.invalidateCallbacks()
        if (movingSession == resource.session.id) movingSession = null
        resource.session.moveTo(TransitionSessionState.Finished)
        TransitionPayloadStore.remove(resource.session.id)
    }

    private fun showReturnCover(resource: Resource) {
        if (resource.coverAttached) return
        val source = resource.source.get()?.takeUnless { it.isDestroyed || it.isFinishing } ?: return
        val anchor = resource.pendingReturnAnchor ?: return
        source.attachOpeningSourceSnapshotHandoff(anchor)?.let {
            resource.coverAttached = true
            resource.releaseReturnCover = it
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        resources.values.toList().forEach { resource ->
            if (resource.source.get() === activity) {
                resource.session.invalidateCallbacks()
                resource.session.moveTo(TransitionSessionState.Cancelled)
                TransitionPayloadStore.remove(resource.session.id)
            } else if (activity.intent.transitionSessionIdOrNull() == resource.session.id &&
                !(activity.isFinishing && resource.closing)) {
                fallback(resource, "destinationDestroyed")
            }
        }
    }

    private fun watch(resource: Resource) {
        disarm(resource)
        resource.watchdog = Runnable {
            if (current(resource)) {
                if (resource.closing) {
                    if (movingSession == resource.session.id) sdk("timeout") { api.cancel() }
                    complete(resource)
                } else fallback(resource, "openCallbackTimeout")
            }
        }.also { handler.postDelayed(it, CallbackTimeoutMillis) }
    }

    private fun disarm(resource: Resource) {
        resource.watchdog?.let(handler::removeCallbacks)
        resource.watchdog = null
    }

    private fun current(resource: Resource) = resources[resource.session.id] === resource &&
        resource.session.isCurrentCallback(resource.generation)

    private fun release(id: TransitionSessionId) {
        val resource = resources.remove(id)
        resource?.let(::disarm)
        if (movingSession == id) {
            movingSession = null
            sdk("cancel") { api.cancel() }
        }
        resource?.recycleKitBitmap()
    }

    private fun dispatch(block: () -> Unit) {
        if (Looper.myLooper() == handler.looper) block() else handler.post(block)
    }

    private inline fun <T> sdk(operation: String, block: () -> T): T? = try { block() }
        catch (error: RuntimeException) { Log.w("SharedViewKit", "$operation: ${error.javaClass.simpleName}"); null }
        catch (error: LinkageError) { Log.w("SharedViewKit", "$operation: ${error.javaClass.simpleName}"); null }

    private fun rejected(reason: String) = TransitionBackendOpenResult.Rejected(reason)

    companion object {
        internal const val CallbackTimeoutMillis = 3_000L
        /** A native leash is already moving; starting Legacy here would stack a second page. */
        internal const val AnimationInProgressReason = "animationInProgress"
    }
}

private fun liveBoundsForKit(view: View, screenBounds: Rect, capabilities: SharedViewKitCapabilities): Rect =
    if (capabilities.windowCoordinates) view.screenBoundsInWindow(screenBounds) else screenBounds

/** Read a few interior edge pixels once, never a GPU readback or a per-frame bitmap scan. */
internal fun transitionSurfaceColor(bitmap: Bitmap, fallback: Int): Int {
    if (bitmap.isRecycled || bitmap.config == Bitmap.Config.HARDWARE) return fallback
    val pixels = buildList {
        for (y in listOf(0.12f, 0.88f)) for (x in listOf(0.25f, 0.5f, 0.75f)) {
            val pixel = bitmap.getPixel((x * (bitmap.width - 1)).roundToInt(), (y * (bitmap.height - 1)).roundToInt())
            if (android.graphics.Color.alpha(pixel) >= 192) add(pixel)
        }
    }
    if (pixels.isEmpty()) return fallback
    fun median(component: (Int) -> Int) = pixels.map(component).sorted()[pixels.size / 2]
    return android.graphics.Color.rgb(median(android.graphics.Color::red), median(android.graphics.Color::green),
        median(android.graphics.Color::blue))
}

/** Compose anchors are always in window coordinates; only the SDK metadata chooses the output. */
internal fun boundsForKit(root: View, anchor: TransitionAnchorFrame, capabilities: SharedViewKitCapabilities): Rect {
    val offset = IntArray(2)
    if (!capabilities.windowCoordinates) {
        val inWindow = IntArray(2)
        root.getLocationOnScreen(offset)
        root.getLocationInWindow(inWindow)
        offset[0] -= inWindow[0]
        offset[1] -= inWindow[1]
    }
    val bounds = anchor.boundsInWindow
    return Rect(bounds.left.roundToInt() + offset[0], bounds.top.roundToInt() + offset[1],
        bounds.right.roundToInt() + offset[0], bounds.bottom.roundToInt() + offset[1])
}

/**
 * Compose GraphicsLayer snapshots are Config#HARDWARE, which the vendor handshake rejects while
 * reading the return mask color. Always hand the Kit an independent ARGB_8888 copy: the payload
 * bitmap then stays valid for Legacy fallback even if the vendor recycles its own input.
 */
internal fun Bitmap.softwareCopyForKit(radiusPx: Float): Bitmap? = runCatching {
    if (isRecycled) return@runCatching null
    val software = copy(Bitmap.Config.ARGB_8888, false) ?: return@runCatching null
    val radius = radiusPx.coerceIn(0f, minOf(width, height) / 2f)
    if (radius == 0f) return@runCatching software
    try {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { rounded ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.BitmapShader(software, android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP)
            }
            android.graphics.Canvas(rounded).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        }
    } finally { software.recycle() }
}.getOrNull()
