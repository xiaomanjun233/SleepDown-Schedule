package com.xiaomanjun.sleepdownschedule.feature.importing

import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.xiaomanjun.sleepdownschedule.core.web.releaseSleepDownWebView
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWebRequestInterceptor
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.installShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.uninstallShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetLogStore
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetNativeBridge
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetRecorderJs
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebCompatDelegate

/** All lifecycle calls run on the UI thread. WebView request callbacks only read their own interceptor. */
internal class EduBrowserWindows {
    private val active = mutableMapOf<WebView, Window>()

    class Window internal constructor(
        private val browser: WebView,
        val compat: WebCompatDelegate,
        private val isPopup: Boolean
    ) {
        private var recorder: ScriptHandler? = null
        private var log: EduNetLogStore? = null
        @Volatile private var interceptor: ShiguangWebRequestInterceptor? = null

        fun installRecorder(): EduNetLogStore {
            val store = log ?: EduNetLogStore().also {
                browser.addJavascriptInterface(EduNetNativeBridge(it), "_sleepdownNetBridge")
                log = it
            }
            if (recorder == null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                recorder = runCatching {
                    WebViewCompat.addDocumentStartJavaScript(browser, EduNetRecorderJs, setOf("*"))
                }.getOrNull()
            }
            return store
        }

        fun clearLog() { log?.clear() }

        fun recordPageStart() {
            if (recorder == null) browser.evaluateJavascript(EduNetRecorderJs, null)
        }

        fun prepareAdapter(bridge: ShiguangBridgeHost) {
            if (interceptor != null) return
            val forwarder = ShiguangWebRequestInterceptor(compat.cookies)
            browser.installShiguangRuntime(bridge, forwarder)
            interceptor = forwarder
        }

        fun intercept(request: WebResourceRequest) = interceptor?.intercept(request) ?: compat.intercept(request)

        internal fun dispose(rendererGone: Boolean) {
            AiEduBrowserSessions.release(browser)
            if (!rendererGone) runCatching { recorder?.remove() }
            recorder = null
            log?.clear()
            log = null
            // uninstallShiguangRuntime owns and closes the POST interceptor.
            interceptor = null
            runCatching { browser.uninstallShiguangRuntime(rendererGone) }
            if (!rendererGone) runCatching { browser.removeJavascriptInterface("_sleepdownNetBridge") }
            compat.dispose(rendererGone)
            (browser.parent as? ViewGroup)?.removeView(browser)
            if (rendererGone) browser.destroy()
            else browser.releaseSleepDownWebView(clearResourceCache = !isPopup)
        }
    }

    fun register(browser: WebView, compat: WebCompatDelegate, isPopup: Boolean): Window {
        check(browser !in active)
        return Window(browser, compat, isPopup).also { active[browser] = it }
    }

    operator fun get(browser: WebView?): Window? = browser?.let(active::get)

    fun setDesktopMode(enabled: Boolean) {
        active.values.toList().forEach { it.compat.setDesktopMode(enabled) }
    }

    // Popup close, renderer loss and AndroidView.onRelease can all refer to the same view.
    fun release(browser: WebView, rendererGone: Boolean = false) {
        active.remove(browser)?.dispose(rendererGone)
    }

    fun close() {
        active.keys.toList().forEach { release(it) }
    }
}
