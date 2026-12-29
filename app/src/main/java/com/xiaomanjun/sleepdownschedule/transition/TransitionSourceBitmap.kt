package com.xiaomanjun.sleepdownschedule.transition

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.view.Window

/**
 * Abstraction for a live transition source view that can supply and release a software-rasterized
 * snapshot for SharedViewKit without coupling the backend to a concrete view implementation.
 */
internal interface SoftwareFrameTransitionSource {
    val sourceRadiusPx: Float
    suspend fun copyRestFrame(window: Window, bounds: Rect): Bitmap?
    fun prepareSoftwareFrame(bitmap: Bitmap?): Boolean
    fun clearSoftwareFrame()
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
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(software, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            Canvas(rounded).drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        }
    } finally {
        software.recycle()
    }
}.getOrNull()
