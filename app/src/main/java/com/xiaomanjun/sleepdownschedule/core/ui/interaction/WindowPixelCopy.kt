package com.xiaomanjun.sleepdownschedule.core.ui.interaction

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.graphics.createBitmap
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Copies [sourceRect] from [window] via [PixelCopy], recycling the allocated [Bitmap] cleanly
 * when the coroutine is cancelled or the copy fails.
 */
internal suspend fun copyWindowRectBitmap(window: Window, sourceRect: Rect): Bitmap? {
    if (sourceRect.width() <= 0 || sourceRect.height() <= 0) return null
    val bitmap = createBitmap(sourceRect.width(), sourceRect.height())
    return suspendCancellableCoroutine { continuation ->
        runCatching {
            PixelCopy.request(
                window,
                sourceRect,
                bitmap,
                { result ->
                    if (!continuation.isActive) {
                        bitmap.recycle()
                    } else if (result == PixelCopy.SUCCESS) {
                        continuation.resume(bitmap)
                    } else {
                        bitmap.recycle()
                        continuation.resume(null)
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }.onFailure {
            bitmap.recycle()
            if (continuation.isActive) continuation.resume(null)
        }
    }
}
