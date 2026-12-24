package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.*

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import android.graphics.Canvas
import android.graphics.Rect
import android.util.Base64
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.copyWindowRectBitmap
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage

internal const val EduPageDomHelpersJs = """
  var seen = [];
  function pushUnique(list, value) {
    value = (value || "").replace(/\s+/g, " ").trim();
    if (!value || value.length < 2) return;
    var key = value.slice(0, 500);
    if (seen.indexOf(key) >= 0) return;
    seen.push(key);
    list.push(value);
  }
  function textOf(node) {
    if (!node) return "";
    return (node.innerText || node.textContent || "").replace(/\s+/g, " ").trim();
  }
  function collectShadowText(root, depth) {
    if (!root || depth > 3) return "";
    var parts = [];
    try {
      Array.prototype.slice.call(root.querySelectorAll("*")).slice(0, 500).forEach(function (node) {
        if (node.shadowRoot) {
          pushUnique(parts, textOf(node.shadowRoot));
          var nested = collectShadowText(node.shadowRoot, depth + 1);
          if (nested) pushUnique(parts, nested);
        }
      });
    } catch (e) {
      pushUnique(parts, "Shadow DOM read failed: " + (e && e.message ? e.message : e));
    }
    return parts.join("\n");
  }
"""

/** The model chooses when to view a single viewport; no automatic scrolling or batch capture. */
internal suspend fun captureEduViewport(webView: WebView): RenderedPageImage? =
    kotlinx.coroutines.withTimeoutOrNull(5_000) {
        withContext(Dispatchers.Main.immediate) {
            awaitNextWebViewFrame(webView)
            captureVisibleWebViewBitmap(webView, 0)
        }
    }

private suspend fun awaitNextWebViewFrame(webView: WebView) {
    suspendCancellableCoroutine<Unit> { continuation ->
        webView.postOnAnimation {
            if (continuation.isActive) continuation.resume(Unit)
        }
    }
}

private suspend fun captureVisibleWebViewBitmap(webView: WebView, pageIndex: Int): RenderedPageImage? {
    val width = webView.width
    val height = webView.height
    if (width <= 0 || height <= 0) return null
    val maxSide = 2400f
    val scale = minOf(1f, maxSide / maxOf(width, height).toFloat())
    val bitmap = captureWebViewPixels(webView)
        ?: captureWebViewByDraw(webView)
        ?: return null
    return withContext(Dispatchers.Default) {
        val outputBitmap = if (scale < 1f) {
            bitmap.scale((bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1))
        } else {
            bitmap
        }
        ByteArrayOutputStream().use { output ->
            outputBitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            if (outputBitmap !== bitmap) outputBitmap.recycle()
            bitmap.recycle()
            RenderedPageImage(
                pageIndex = pageIndex,
                mimeType = "image/jpeg",
                base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            )
        }
    }
}

private suspend fun captureWebViewPixels(webView: WebView): Bitmap? {
    val visible = android.graphics.Rect()
    if (!webView.isShown || !webView.getGlobalVisibleRect(visible) ||
        visible.width() < webView.width || visible.height() < webView.height) return null
    val activity = webView.rootView.context.findActivity() ?: return null
    val window = activity.window ?: return null
    val location = IntArray(2)
    webView.getLocationInWindow(location)
    val sourceRect = Rect(
        location[0],
        location[1],
        location[0] + webView.width,
        location[1] + webView.height
    )
    return copyWindowRectBitmap(window, sourceRect)
}

private fun captureWebViewByDraw(webView: WebView): Bitmap? {
    val width = webView.width
    val height = webView.height
    if (width <= 0 || height <= 0) return null
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    webView.draw(canvas)
    return bitmap
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
