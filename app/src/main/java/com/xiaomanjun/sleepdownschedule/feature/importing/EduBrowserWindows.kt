package com.xiaomanjun.sleepdownschedule.feature.importing

import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebHasOneTimeToken
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduOrigin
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

    var primary by mutableStateOf<WebView?>(null)
        private set
    var popup by mutableStateOf<WebView?>(null)
        private set
    val visible get() = popup ?: primary
    var documentVersion by mutableIntStateOf(0)
        private set
    var generation by mutableIntStateOf(0)
        private set
    var restoreUrl: String? = null
        private set

    fun currentPage(): EduImportPage? {
        val target = visible ?: return null
        return EduImportPage(target, active.getValue(target), documentVersion, target.url.orEmpty())
    }

    fun isVisible(view: WebView?, window: Window): Boolean =
        view != null && view === visible && active[view] === window

    fun pageStarted(view: WebView?, window: Window): Boolean {
        if (!isVisible(view, window)) return false
        documentVersion++
        return true
    }

    /** A dead renderer must not be queried for its URL or allowed to replace a newer host. */
    fun rendererGone(view: WebView?, window: Window, vararg urls: String): Boolean {
        if (view == null || active[view] !== window || (view !== popup && view !== primary)) return false
        restoreUrl = urls.firstOrNull { eduOrigin(it) != null && !eduWebHasOneTimeToken(it) }.orEmpty()
        documentVersion++
        popup?.let { release(it, rendererGone = true) }
        primary?.let { release(it, rendererGone = true) }
        generation++
        return true
    }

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
        return Window(browser, compat, isPopup).also {
            active[browser] = it
            if (isPopup) popup = browser else primary = browser
        }
    }

    operator fun get(browser: WebView?): Window? = browser?.let(active::get)

    fun setDesktopMode(enabled: Boolean) {
        active.values.toList().forEach { it.compat.setDesktopMode(enabled) }
    }

    // Popup close, renderer loss and AndroidView.onRelease can all refer to the same view.
    fun release(browser: WebView, rendererGone: Boolean = false) {
        val window = active.remove(browser) ?: return
        if (popup === browser) popup = null
        if (primary === browser) primary = null
        window.dispose(rendererGone)
    }

    fun close() {
        active.keys.toList().forEach { release(it) }
    }
}
