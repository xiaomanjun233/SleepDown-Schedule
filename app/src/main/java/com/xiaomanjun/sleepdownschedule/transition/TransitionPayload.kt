package com.xiaomanjun.sleepdownschedule.transition

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import android.view.Window
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.ColorUtils
import com.xiaomanjun.sleepdownschedule.glass.captureGlassWindowRegion
import com.xiaomanjun.sleepdownschedule.glass.awaitGlassFrameCommit
import com.xiaomanjun.sleepdownschedule.transition.legacy.SeamlessBackdropFrame
import com.xiaomanjun.sleepdownschedule.transition.legacy.blurSeamlessBackdrop
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class TransitionAnchorFrame(
    val boundsInWindow: Rect,
    val cornerRadiusPx: Float,
    val bitmap: Bitmap?,
    /** Fill of the moving surface, independent of the source Activity's page background. */
    val surfaceColor: Int? = null
) {
    val hasBounds: Boolean
        get() = boundsInWindow.width > 1f && boundsInWindow.height > 1f

    val isValid: Boolean
        get() = hasBounds && bitmap != null && !bitmap.isRecycled
}

/**
 * Keeps the exact source pixels visible while native registration waits for an attached/layout
 * frame. Ownership is handed off exactly once by either the native OPEN callback or the Legacy backend.
 *
 */
internal fun Activity.attachOpeningSourceSnapshotHandoff(
    anchor: TransitionAnchorFrame
): (() -> Unit)? {
    if (!anchor.isValid) return null
    val bitmap = anchor.bitmap ?: return null
    val decor = window.decorView
    val overlay = decor.overlay
    val bounds = anchor.boundsInWindow
    val drawable = object : BitmapDrawable(resources, bitmap) {
        private val path = android.graphics.Path()
        private val outline = android.graphics.RectF()
        override fun draw(canvas: android.graphics.Canvas) {
            val count = canvas.save()
            val radius = anchor.cornerRadiusPx.coerceIn(0f, minOf(this.bounds.width(), this.bounds.height()) / 2f)
            path.reset()
            outline.set(this.bounds)
            path.addRoundRect(outline, radius, radius, android.graphics.Path.Direction.CW)
            canvas.clipPath(path)
            super.draw(canvas)
            canvas.restoreToCount(count)
        }
    }.apply {
        setBounds(
            bounds.left.roundToInt(),
            bounds.top.roundToInt(),
            bounds.right.roundToInt(),
            bounds.bottom.roundToInt()
        )
    }
    val released = AtomicBoolean(false)
    val release: () -> Unit = {
        if (released.compareAndSet(false, true)) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                overlay.remove(drawable)
            } else {
                decor.post { overlay.remove(drawable) }
            }
        }
    }
    return runCatching {
        overlay.add(drawable)
        release
    }.getOrNull()
}

fun interface TransitionAnchorProvider {
    fun resolve(): TransitionAnchorFrame?
}

class StaticTransitionAnchorProvider(
    private val anchor: TransitionAnchorFrame?
) : TransitionAnchorProvider {
    override fun resolve(): TransitionAnchorFrame? = anchor
}

data class TransitionPayload(
    val openingAnchor: TransitionAnchorFrame?,
    val returnAnchorProvider: TransitionAnchorProvider? =
        openingAnchor?.let(::StaticTransitionAnchorProvider),
    val backgroundBitmap: Bitmap? = null,
    /**
     * Solid underlay color of the source Activity. The moving surface has its own anchor color.
     */
    val backgroundColor: Int? = null,
    val parentSessionId: TransitionSessionId? = null,
    /**
     * Keeps a source-owned visual handoff alive until a renderer has actually taken ownership.
     * Native invokes it from the matching OPEN start callback; Legacy invokes it immediately
     * before installing its own validated placeholder. The store guarantees exactly-once release.
     */
    val onOpeningSourceHandoff: (() -> Unit)? = null,
    /**
     * Restores the real business-owned source after the session's renderer/bridge has released it.
     * It is session scoped and runs exactly once for native completion, Legacy completion or
     * cancellation, so source Activities never have to guess from an early onResume callback.
     */
    val onSourceReleased: (() -> Unit)? = null,
    val openingSourceView: View? = null,
    val openingSourceWindow: Window? = null,
    val floatingAddSource: Boolean = false,
    val legacyBlurredBackground: Bitmap? = null,
)

/** Only copy the moving button. The live source window supplies the clean underlay. */
internal suspend fun TransitionPayload.captureLegacyFloatingAdd(activity: Activity): TransitionPayload {
    val anchor = openingAnchor ?: return this
    val bitmap = captureGlassWindowRegion(activity.window, anchor.boundsInWindow)
    val provider = returnAnchorProvider
    return copy(
        openingAnchor = anchor.copy(bitmap = bitmap),
        returnAnchorProvider = provider?.let {
            TransitionAnchorProvider { it.resolve()?.copy(bitmap = bitmap) }
        },
    )
}

internal suspend fun TransitionPayload.captureCleanFloatingBackdrop(): SeamlessBackdropFrame? {
    val source = openingSourceView as? LiveTransitionSourceView ?: return null
    if (!source.hiddenForLegacyMorph) return null
    val activity = source.context as? Activity ?: return null
    return withTimeoutOrNull(180L) {
        val decor = activity.window.decorView
        if (!decor.awaitGlassFrameCommit()) return@withTimeoutOrNull null
        val bounds = Rect(0f, 0f, decor.width.toFloat(), decor.height.toFloat())
        val clear = captureGlassWindowRegion(activity.window, bounds) ?: return@withTimeoutOrNull null
        withContext(Dispatchers.Default) { SeamlessBackdropFrame(clear, blurSeamlessBackdrop(clear)) }
    }
}

internal suspend fun TransitionPayload.prepareSeamlessBackdrop(activity: Activity): TransitionPayload {
    val anchor = openingAnchor?.takeIf { it.hasBounds } ?: return this
    val decor = activity.window.decorView
    val window = Rect(0f, 0f, decor.width.toFloat(), decor.height.toFloat())
    val captured = if (backgroundBitmap == null && !window.isEmpty) withTimeoutOrNull(180L) {
        captureGlassWindowRegion(activity.window, window, maxSidePx = 900)
    } else null
    val clear = backgroundBitmap ?: captured ?: return this
    val padding = 8f * decor.resources.displayMetrics.density
    return withContext(Dispatchers.Default) {
        if (captured != null) {
            // Remove the original button from the stationary snapshot so only its shell moves.
            val scaleX = clear.width / window.width
            val scaleY = clear.height / window.height
            val source = anchor.boundsInWindow.inflate(padding)
            val left = (source.left * scaleX).roundToInt().coerceIn(0, clear.width - 1)
            val right = (source.right * scaleX).roundToInt().coerceIn(left + 1, clear.width)
            val top = (source.top * scaleY).roundToInt().coerceIn(0, clear.height - 1)
            val bottom = (source.bottom * scaleY).roundToInt().coerceIn(top + 1, clear.height)
            val width = right - left
            val above = IntArray(width)
            val below = IntArray(width)
            val row = IntArray(width)
            clear.getPixels(above, 0, width, left, (top - 1).coerceAtLeast(0), width, 1)
            clear.getPixels(below, 0, width, left, bottom.coerceAtMost(clear.height - 1), width, 1)
            for (y in top until bottom) {
                val blend = (y - top + 1f) / (bottom - top + 1f)
                for (x in row.indices) row[x] = ColorUtils.blendARGB(above[x], below[x], blend)
                clear.setPixels(row, 0, width, left, y, width, 1)
            }
        }
        copy(backgroundBitmap = clear, legacyBlurredBackground = blurSeamlessBackdrop(clear))
    }
}

private class CleanupHandle(private val cleanup: () -> Unit) {
    private val executed = AtomicBoolean(false)

    fun runOnce() {
        if (executed.compareAndSet(false, true)) runCatching(cleanup)
    }
}

private class StoredTransitionPayload(
    val session: TransitionSession,
    @Volatile var payload: TransitionPayload?
) {
    private val closed = AtomicBoolean(false)
    private val cleanup = CopyOnWriteArrayList<CleanupHandle>()
    private val openingSourceHandoff = payload?.onOpeningSourceHandoff?.let(::CleanupHandle)
    private val sourceRelease = payload?.onSourceReleased?.let(::CleanupHandle)

    fun register(action: () -> Unit): Boolean {
        val handle = CleanupHandle(action)
        if (closed.get()) {
            handle.runOnce()
            return false
        }
        cleanup += handle
        if (closed.get()) {
            cleanup.remove(handle)
            handle.runOnce()
            return false
        }
        return true
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        openingSourceHandoff?.runOnce()
        sourceRelease?.runOnce()
        cleanup.forEach(CleanupHandle::runOnce)
        cleanup.clear()
    }

    fun handoffOpeningSource() {
        openingSourceHandoff?.runOnce()
    }

    fun releaseSource() {
        sourceRelease?.runOnce()
    }
}

/** Process-local ownership for transient bitmaps, anchors and backend resources. */
object TransitionPayloadStore {
    private const val MaximumRetainedSessions = 24
    private val entries = ConcurrentHashMap<TransitionSessionId, StoredTransitionPayload>()

    fun create(
        routeId: TransitionRouteId,
        payload: TransitionPayload?,
        parentSessionId: TransitionSessionId? = payload?.parentSessionId
    ): TransitionSession {
        val session = TransitionSession(TransitionSessionId.create(), routeId, parentSessionId)
        val stored = StoredTransitionPayload(session, payload)
        entries[session.id] = stored
        trimTerminalEntries()
        return session
    }

    fun session(id: TransitionSessionId?): TransitionSession? = id?.let { entries[it]?.session }

    fun payload(id: TransitionSessionId?): TransitionPayload? = id?.let { entries[it]?.payload }

    /** Legacy captures are prepared after a rejected native launch and before the Activity starts. */
    internal fun replaceOpeningVisuals(id: TransitionSessionId, payload: TransitionPayload) {
        entries[id]?.payload = payload
    }

    fun registerCleanup(id: TransitionSessionId, cleanup: () -> Unit): Boolean {
        val entry = entries[id]
        if (entry == null) {
            runCatching(cleanup)
            return false
        }
        return entry.register(cleanup)
    }

    fun handoffOpeningSource(id: TransitionSessionId) {
        entries[id]?.handoffOpeningSource()
    }

    /** Restores business-owned source content without disposing the native frame-sync bridge. */
    fun releaseSource(id: TransitionSessionId) {
        entries[id]?.releaseSource()
    }

    internal fun hideLegacyMorphSource(id: TransitionSessionId) {
        val payload = payload(id) ?: return
        val anchor = payload.openingAnchor?.takeIf(TransitionAnchorFrame::hasBounds) ?: return
        val hasWelcomeSnapshot = session(id)?.routeId == TransitionRouteId.WelcomeToHome && anchor.bitmap != null
        if (!payload.floatingAddSource && !hasWelcomeSnapshot) return
        val source = payload.openingSourceView as? LiveTransitionSourceView ?: return
        source.hideForLegacyMorph()?.let { registerCleanup(id, it) }
    }

    fun remove(id: TransitionSessionId?) {
        val entry = id?.let(entries::remove) ?: return
        entry.close()
    }

    internal fun clearForTests() {
        entries.keys.toList().forEach(::remove)
    }

    private fun trimTerminalEntries() {
        if (entries.size <= MaximumRetainedSessions) return
        entries.values
            .filter { it.session.currentState.terminal }
            .take(entries.size - MaximumRetainedSessions)
            .forEach { remove(it.session.id) }
    }
}
