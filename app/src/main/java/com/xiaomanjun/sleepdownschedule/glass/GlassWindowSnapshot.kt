package com.xiaomanjun.sleepdownschedule.glass

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.compose.ui.geometry.Rect
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

internal suspend fun View.awaitGlassFrameCommit(): Boolean {
    val observer = viewTreeObserver
    if (Build.VERSION.SDK_INT < 29 || !isAttachedToWindow || !isHardwareAccelerated || !observer.isAlive) return false
    return suspendCancellableCoroutine { continuation ->
        val committed = Runnable { continuation.resume(true) }
        observer.registerFrameCommitCallback(committed)
        continuation.invokeOnCancellation {
            if (observer.isAlive) observer.unregisterFrameCommitCallback(committed)
        }
        postInvalidateOnAnimation()
    }
}

/** One bounded copy of actual composited View pixels, including native material RenderEffects. */
internal suspend fun captureGlassWindowRegion(window: Window, bounds: Rect, maxSidePx: Int? = null): Bitmap? =
    suspendCancellableCoroutine { continuation ->
        requestGlassWindowRegion(window, bounds, maxSidePx) { bitmap ->
            if (continuation.isActive) continuation.resume(bitmap) else bitmap?.recycle()
        }
    }

internal fun requestGlassWindowRegion(
    window: Window,
    bounds: Rect,
    maxSidePx: Int? = null,
    onCaptured: (Bitmap?) -> Unit,
) {
    val decor = window.decorView
    // Never stretch the visible part of a partially offscreen card to its full source size.
    if (decor.width <= 0 || decor.height <= 0 || bounds.width <= 0f || bounds.height <= 0f ||
        bounds.left < 0f || bounds.top < 0f || bounds.right > decor.width || bounds.bottom > decor.height) {
        onCaptured(null)
        return
    }
    val left = bounds.left.roundToInt().coerceIn(0, decor.width - 1)
    val top = bounds.top.roundToInt().coerceIn(0, decor.height - 1)
    val right = bounds.right.roundToInt().coerceIn(left + 1, decor.width)
    val bottom = bounds.bottom.roundToInt().coerceIn(top + 1, decor.height)
    val width = right - left
    val height = bottom - top
    val scale = maxSidePx?.let { (it.toFloat() / maxOf(width, height)).coerceIn(0f, 1f) } ?: 1f
    val bitmap = Bitmap.createBitmap(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    try {
        PixelCopy.request(window, android.graphics.Rect(left, top, right, bottom), bitmap, { result ->
            if (result == PixelCopy.SUCCESS) onCaptured(bitmap)
            else {
                bitmap.recycle()
                Log.w("GlassWindowSnapshot", "PixelCopy failed: $result")
                onCaptured(null)
            }
        }, Handler(Looper.getMainLooper()))
    } catch (error: IllegalArgumentException) {
        bitmap.recycle()
        Log.w("GlassWindowSnapshot", "Window region unavailable", error)
        onCaptured(null)
    }
}
