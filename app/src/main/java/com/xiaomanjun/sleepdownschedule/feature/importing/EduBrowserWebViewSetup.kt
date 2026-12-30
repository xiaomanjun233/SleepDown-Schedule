package com.xiaomanjun.sleepdownschedule.feature.importing

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.xiaomanjun.sleepdownschedule.core.web.enableSleepDownDownloads
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.installShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebCompatDelegate
import com.xiaomanjun.sleepdownschedule.feature.importing.web.configureEduImportSecurity
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduImportCookieManager
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebLogUrl
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebOrigin
import com.xiaomanjun.sleepdownschedule.feature.importing.web.enableSystemCredentialAutofill
import com.xiaomanjun.sleepdownschedule.feature.importing.web.normalizeEduUrl
import com.xiaomanjun.sleepdownschedule.feature.importing.web.webHeader
import java.util.Locale
import kotlin.math.abs

/**
 * Callbacks bridging the imperative [WebView] client/chrome lifecycle back into
 * [EduImportBrowserScreen] while preserving window-version checks and popup cleanup.
 */
internal class EduWebViewHost(
    val context: Context,
    val adapter: EduAdapter,
    val standaloneImport: Boolean,
    val browserProfileName: String?,
    val getDesktopMode: () -> Boolean,
    val getAiParsing: () -> Boolean,
    val hasPrimaryAction: Boolean,
    val getCurrentPrimaryAction: () -> EduBrowserPrimaryAction?,
    val getDisplayedUrl: () -> String,
    val getLoginEntryUrl: () -> String,
    val windows: EduBrowserWindows,
    val bridge: ShiguangBridgeHost,
    val onDismissTransientOverlays: () -> Unit,
    val scheduleWebTopEdgeSample: () -> Unit,
    val handleExternalNavigation: (Uri) -> Boolean,
    val onAddressChanged: (String) -> Unit,
    val onClearAddress: () -> Unit,
    val onMessage: (String) -> Unit,
    val updateNavigationState: (WebView?) -> Unit,
    val onShowImportGuideIfHidden: () -> Unit,
    val onRememberLoginHistory: (String, String?) -> Unit,
    val onReceivedSslError: (url: String?, fallbackUrl: String?, primaryError: Int, handler: SslErrorHandler) -> Unit,
    val closePopupWebView: () -> Unit,
) {
    val desktopMode: Boolean get() = getDesktopMode()
    val aiParsing: Boolean get() = getAiParsing()
    val currentPrimaryAction: EduBrowserPrimaryAction? get() = getCurrentPrimaryAction()
    val displayedUrl: String get() = getDisplayedUrl()
    val loginEntryUrl: String get() = getLoginEntryUrl()
}

/**
 * Configures a primary or popup [WebView] with SleepDown's security/autofill settings,
 * Shiguang bridge, request recorder, navigation/error/SSL/render-process callbacks, and
 * popup window handling.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
internal fun configureEduWebView(
    target: WebView,
    isPopup: Boolean,
    host: EduWebViewHost,
) {
    val cookies = target.eduImportCookieManager(host.standaloneImport, host.browserProfileName)
    target.apply webView@{
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // Keep the normal window WebView renderer. The Compose sampling boundary isolates
        // Chromium from repeated backdrop replay without forcing a second WebView layer.
        setLayerType(View.LAYER_TYPE_NONE, null)
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var watchSwipe = false
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    host.windows[this]?.compat?.onUserInteraction()
                    downX = event.x
                    downY = event.y
                    watchSwipe = true
                }
                MotionEvent.ACTION_MOVE -> if (watchSwipe) {
                    val dy = abs(event.y - downY)
                    if (dy > touchSlop && dy > abs(event.x - downX)) {
                        host.onDismissTransientOverlays()
                        watchSwipe = false
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> watchSwipe = false
            }
            false
        }
        setOnScrollChangeListener { _, _, _, _, _ -> host.scheduleWebTopEdgeSample() }
        addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                host.scheduleWebTopEdgeSample()
            }
        }
        settings.databaseEnabled = true
        val nativeRequestedWithStripped = configureEduImportSecurity()
        enableSystemCredentialAutofill()
        settings.javaScriptCanOpenWindowsAutomatically = true
        // Keep target="_blank" and window.open inside the active WebView so
        // multi-hop CAS / OAuth portals never lose context or block nested popups.
        settings.setSupportMultipleWindows(false)
        // Match Shiguang: legacy HTTPS teaching pages may load their JS loader over HTTP.
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        isHorizontalScrollBarEnabled = true
        isVerticalScrollBarEnabled = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        val compatDelegate = WebCompatDelegate(
            webView = this,
            cookies = cookies,
            desktop = host.desktopMode,
            onMessage = host.onMessage,
            nativeRequestedWithStripped = nativeRequestedWithStripped
        )
        Log.i(
            "EduNav",
            "config isPopup=$isPopup desktop=${host.desktopMode} nativeStripped=$nativeRequestedWithStripped ai=${host.adapter.isAiEduImportTool()}"
        )
        val window = host.windows.register(this, compatDelegate, isPopup)
        cookies.apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(this@webView, true)
        }
        if (!host.hasPrimaryAction) {
            window.installRecorder()
            // WebView exposes native interfaces on the next document. Only an active
            // adapter run installs the JS facade and has a valid execution token.
            installShiguangRuntime(host.bridge)
        }
        webViewClient = object : WebViewClient() {
            private var mainFrameFailed: Boolean = false

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                val uri = url?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    ?: return false
                return host.handleExternalNavigation(uri)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                val reqUrl = request.url.toString()
                Log.i(
                    "EduNav",
                    "override ${eduWebLogUrl(reqUrl)} redirect=${request.isRedirect} gesture=${request.hasGesture()} main=${request.isForMainFrame} cookies=[${eduWebCookieNamesSummary(cookies, reqUrl)}]"
                )
                return host.handleExternalNavigation(request.url)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (host.windows[view] !== window) return
                mainFrameFailed = false
                Log.i("EduNav", "start ${eduWebLogUrl(url)}")
                compatDelegate.onPageStarted()
                if (view != null && host.aiParsing) window.recordPageStart()
                val visiblePage = host.windows.pageStarted(view, window)
                if (visiblePage) {
                    if (!url.isNullOrBlank() && normalizeEduUrl(url).isNotBlank()) {
                        host.onAddressChanged(url)
                    }
                    if (host.bridge.running.value) {
                        host.bridge.finishExecution()
                        host.onMessage("页面已跳转，请加载完成后重新导入")
                    } else {
                        host.onMessage("")
                    }
                }
                if (visiblePage) host.updateNavigationState(view)
                if (visiblePage && view != null) host.currentPrimaryAction?.onPageStarted?.invoke(view, url)
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (host.windows[view] !== window) return
                val authErrTitle = !EduLoginHistoryStore.shouldRememberPage(url.orEmpty(), view?.title)
                Log.i(
                    "EduNav",
                    "finish ${eduWebLogUrl(url)} authErrTitle=$authErrTitle cookies=[${eduWebCookieNamesSummary(cookies, url)}]"
                )
                compatDelegate.onPageFinished(url)
                host.scheduleWebTopEdgeSample()
                val visiblePage = host.windows.isVisible(view, window)
                if (visiblePage) host.updateNavigationState(view)
                val pageUri = runCatching { Uri.parse(url) }.getOrNull()
                if (
                    visiblePage &&
                    pageUri?.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
                    !pageUri?.host.isNullOrBlank()
                ) {
                    host.onShowImportGuideIfHidden()
                }
                if (visiblePage && !url.isNullOrBlank()) {
                    host.onAddressChanged(url)
                    if (!mainFrameFailed) {
                        host.onRememberLoginHistory(url, view?.title)
                    }
                    cookies.flush()
                }
                if (visiblePage && view != null) host.currentPrimaryAction?.onPageFinished?.invoke(view, url)
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                if (host.windows.isVisible(view, window)) host.scheduleWebTopEdgeSample()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val visiblePage = host.windows.isVisible(view, window)
                // Token-based portals can leave their login route without reloading the document.
                if (visiblePage && view?.progress == 100) {
                    host.currentPrimaryAction?.onPageFinished?.invoke(view, url)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                // Record POST too, including requests consumed by the Shiguang bridge.
                request?.let(compatDelegate::recordRequest)
                if (request?.isForMainFrame == true) {
                    val reqUrl = request.url.toString()
                    val hasXrw = request.requestHeaders.keys.any { it.equals("X-Requested-With", ignoreCase = true) }
                    val ua = request.requestHeaders.webHeader("User-Agent").orEmpty()
                    val referer = request.requestHeaders.webHeader("Referer")
                    Log.i(
                        "EduNav",
                        "main ${request.method} ${eduWebLogUrl(reqUrl)} redirect=${request.isRedirect} hasXrw=$hasXrw " +
                            "dest=${request.requestHeaders.webHeader("Sec-Fetch-Dest")} " +
                            "site=${request.requestHeaders.webHeader("Sec-Fetch-Site")} " +
                            "uaWv=${ua.contains(" wv")} ref=${eduWebLogUrl(referer)} " +
                            "cookies=[${eduWebCookieNamesSummary(cookies, reqUrl)}]"
                    )
                } else if (request != null) {
                    val hasXrw = request.requestHeaders.keys.any { it.equals("X-Requested-With", ignoreCase = true) }
                    if (hasXrw) {
                        Log.w(
                            "EduNav",
                            "xrw ${request.method} ${eduWebLogUrl(request.url.toString())} " +
                                "dest=${request.requestHeaders.webHeader("Sec-Fetch-Dest")} " +
                                "site=${request.requestHeaders.webHeader("Sec-Fetch-Site")}"
                        )
                    }
                }
                return request?.let(window::intercept)
                    ?: super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (!host.windows.isVisible(view, window)) return
                if (request?.isForMainFrame == true) {
                    mainFrameFailed = true
                    host.onMessage("页面加载失败：${error?.description ?: "网络连接异常"}")
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (host.windows[view] !== window) return
                if (request != null && errorResponse != null) {
                    compatDelegate.onHttpError(request, errorResponse.statusCode)
                }
                if (
                    request?.isForMainFrame == false &&
                    request.url.path?.endsWith(".js", ignoreCase = true) == true
                ) {
                    Log.w(
                        "EduWebView",
                        "JS resource HTTP ${errorResponse?.statusCode ?: "unknown"}: host=${request.url.host}"
                    )
                }
                if (request?.isForMainFrame == true) {
                    val code = errorResponse?.statusCode
                    Log.i(
                        "EduNav",
                        "http status=${code ?: "unknown"} ${eduWebLogUrl(request.url?.toString())} " +
                            "mime=${errorResponse?.mimeType} enc=${errorResponse?.encoding} " +
                            "headers=${errorResponse?.responseHeaders?.keys} " +
                            "location=${eduWebLogUrl(errorResponse?.responseHeaders?.webHeader("Location"))}"
                    )
                    if ((code ?: 0) >= 400) mainFrameFailed = true
                    // Ruishu WAF challenges intentionally respond 412 before JS redirects.
                    if (code != 412) {
                        Log.w(
                            "EduWebView",
                            "Main frame HTTP ${code ?: "unknown"}: host=${eduWebOrigin(request.url?.toString())}"
                        )
                        host.onMessage("页面返回 HTTP ${code ?: "错误"}")
                    }
                }
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                if (handler == null) return
                if (host.windows[view] !== window) {
                    handler.cancel()
                    return
                }
                Log.w(
                    "EduWebView",
                    "SSL certificate warning error=${error?.primaryError} host=${eduWebOrigin(error?.url ?: view?.url)}"
                )
                host.onReceivedSslError(
                    error?.url,
                    view?.url,
                    error?.primaryError ?: SslError.SSL_INVALID,
                    handler
                )
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                if (!host.windows.rendererGone(view, window, host.displayedUrl, host.loginEntryUrl)) return true
                host.bridge.finishExecution()
                host.bridge.bindWebView(null)
                host.updateNavigationState(null)
                if (host.windows.restoreUrl.isNullOrBlank()) host.onClearAddress()
                host.onMessage(
                    if (detail?.didCrash() == true) "网页渲染器异常，已恢复当前页面"
                    else "网页渲染器已被系统回收，正在恢复"
                )
                return true
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                consoleMessage?.let { message ->
                    compatDelegate.onConsoleMessage(message)
                    Log.d(
                        "EduWebView",
                        "console=${message.messageLevel()} host=${eduWebOrigin(message.sourceId())} line=${message.lineNumber()}"
                    )
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (isPopup || host.windows[view] !== window) return false
                val message = resultMsg ?: return false
                val transport = message.obj as? WebView.WebViewTransport ?: return false
                host.closePopupWebView()
                val child = WebView(context)
                configureEduWebView(child, isPopup = true, host = host)
                transport.webView = child
                message.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                if (window != null && window === host.windows.popup) host.closePopupWebView()
            }
        }
        enableSleepDownDownloads(cookies)
    }
}
