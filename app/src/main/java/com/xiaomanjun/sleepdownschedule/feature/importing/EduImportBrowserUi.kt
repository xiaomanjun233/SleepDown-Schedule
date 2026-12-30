package com.xiaomanjun.sleepdownschedule.feature.importing

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduBridgeInteractionRequest
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduSslErrorCoordinator
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebTopEdgeSampler
import com.xiaomanjun.sleepdownschedule.feature.importing.web.commitSystemCredentialAutofill
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduBrowserActionFailureMessage
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduOrigin
import com.xiaomanjun.sleepdownschedule.feature.importing.web.normalizeEduUrl
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalDetailActivityFloatingOverlayHost
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A caller-owned action using the same browser, dock and page guide as education import. */
internal data class EduBrowserPrimaryAction(
    val label: String,
    val guide: String,
    val onInvoke: suspend (WebView, ShiguangBridgeHost, Boolean) -> String,
    val enabled: Boolean = true,
    val progressMessage: String? = null,
    val onPageStarted: (WebView, String?) -> Unit = { _, _ -> },
    val onPageFinished: (WebView, String?) -> Unit = { _, _ -> }
)

@Composable
internal fun EduImportActivityScreen(
    state: AppState,
    adapter: EduAdapter,
    webContentBackdrop: LayerBackdrop,
    webToolbarColor: androidx.compose.runtime.MutableState<ComposeColor?>? = null,
    useDetailTopPadding: Boolean = true,
    primaryAction: EduBrowserPrimaryAction? = null,
    standaloneImport: Boolean = primaryAction == null,
    browserProfileName: String? = null,
    initialUrl: String? = null,
    initialDesktopMode: Boolean = false,
    onParsed: (ImportDraft) -> Unit
) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    val windows = remember(adapter) { EduBrowserWindows() }
    var bridgeInteraction by remember(adapter) { mutableStateOf<EduBridgeInteractionRequest?>(null) }
    var currentUrl by remember(adapter, initialUrl) {
        mutableStateOf(
            initialUrl ?: if (adapter.requiresManualEduUrl()) "" else adapter.importUrl.ifBlank { "about:blank" }
        )
    }
    val currentOnParsed by rememberUpdatedState(onParsed)
    val bridge = remember(adapter) {
        ShiguangBridgeHost(
            onDraft = { draft ->
                windows.primary?.commitSystemCredentialAutofill()
                currentOnParsed(draft)
            },
            onMessage = { message = it },
            onInteractionRequest = { bridgeInteraction = it }
        )
    }
    DisposableEffect(bridge) {
        onDispose { bridge.close() }
    }
    EduBridgeInteractionDialog(
        request = bridgeInteraction,
        bridge = bridge,
        config = state.config,
        onFinished = { bridgeInteraction = null }
    )
    EduImportBrowserScreen(
        state = state,
        adapter = adapter,
        webContentBackdrop = webContentBackdrop,
        webToolbarColor = webToolbarColor,
        message = message,
        windows = windows,
        currentUrl = currentUrl,
        onUrlChange = { currentUrl = it },
        bridge = bridge,
        useDetailTopPadding = useDetailTopPadding,
        primaryAction = primaryAction,
        standaloneImport = standaloneImport,
        browserProfileName = browserProfileName,
        initialDesktopMode = initialDesktopMode,
        onMessage = { message = it }
    )
}

private fun eduImportIslandStatus(rawStatus: String?, resources: Resources): String? {
    val status = rawStatus?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val lowercase = status.lowercase(Locale.ROOT)
    val isTechnicalFailure = listOf(
        "失败", "错误", "异常", "无效", "无法", "不能", "未找到", "抓不到",
        "不支持", "超时", "error", "exception", "invalid", "failed", "failure",
        "json", "schema", "bridge", "javascript", "network", "socket", "connection",
        "unexpected", "expected", "token", "null", "http ", "couldn't", "couldn’t", "cannot", "timed out"
    ).any { signal -> lowercase.contains(signal) }
    return when {
        isTechnicalFailure -> resources.getString(R.string.import_browser_island_error)
        status.contains("取消") || lowercase.contains("cancel") -> resources.getString(R.string.import_browser_island_cancelled)
        status.contains("成功") || status.contains("完成") || lowercase.contains("success") || lowercase.contains("complete") -> resources.getString(R.string.import_browser_island_done)
        status.contains("确认") || status.contains("预览") || lowercase.contains("confirm") || lowercase.contains("preview") -> resources.getString(R.string.import_browser_island_confirm)
        status.contains("截取") || status.contains("截图") || lowercase.contains("captur") || lowercase.contains("screenshot") -> resources.getString(R.string.import_browser_island_capturing)
        status.contains("识屏") || lowercase.contains("ocr") -> resources.getString(R.string.import_browser_island_ocr)
        status.contains("解析") || status.contains("整理") || lowercase.contains("pars") -> resources.getString(R.string.import_browser_island_parsing)
        status.contains("加载") || lowercase.contains("load") -> resources.getString(R.string.import_browser_island_loading)
        status.contains("登录") || status.contains("认证") || lowercase.contains("login") || lowercase.contains("sign in") -> resources.getString(R.string.import_browser_island_login)
        status.contains("保存") || lowercase.contains("sav") -> resources.getString(R.string.import_browser_island_saving)
        status.contains("读取") || status.contains("获取") || status.contains("抓取") || lowercase.contains("read") || lowercase.contains("fetch") ->
            resources.getString(R.string.import_browser_island_reading)
        else -> resources.getString(R.string.import_browser_island_processing)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EduImportBrowserScreen(
    state: AppState,
    adapter: EduAdapter,
    webContentBackdrop: LayerBackdrop,
    webToolbarColor: androidx.compose.runtime.MutableState<ComposeColor?>?,
    message: String?,
    windows: EduBrowserWindows,
    currentUrl: String,
    onUrlChange: (String) -> Unit,
    bridge: ShiguangBridgeHost,
    useDetailTopPadding: Boolean = true,
    primaryAction: EduBrowserPrimaryAction? = null,
    standaloneImport: Boolean = primaryAction == null,
    browserProfileName: String? = null,
    initialDesktopMode: Boolean = false,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentPrimaryAction by rememberUpdatedState(primaryAction)
    var primaryActionRunning by remember(adapter) { mutableStateOf(false) }
    val buttonBackdrop = webContentBackdrop
    val backgroundPermissionGate = rememberAiImportBackgroundPermissionGate()
    val displayedUrl by rememberUpdatedState(currentUrl)
    var addressText by remember(currentUrl) { mutableStateOf(currentUrl) }
    var loginEntryUrl by remember(adapter) { mutableStateOf(currentUrl.takeIf { eduOrigin(it) != null }.orEmpty()) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember(adapter) { mutableStateOf(initialDesktopMode) }
    var aiParsing by remember(adapter) { mutableStateOf(false) }
    var checkingAdapters by remember(adapter) { mutableStateOf(false) }
    var originalScriptLoading by remember(adapter) { mutableStateOf(false) }
    val originalScriptRunning by bridge.running.collectAsState()
    var localAdapterChoices by remember(adapter) { mutableStateOf<EduAdapterChoices?>(null) }
    val sslCoordinator = remember(adapter) { EduSslErrorCoordinator() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(sslCoordinator) {
        onDispose { sslCoordinator.cancelAll() }
    }
    var webTopEdgeColor by remember(adapter) { mutableStateOf<ComposeColor?>(null) }
    val webTopThemeColor = animateColorAsState(
        targetValue = webTopEdgeColor ?: MaterialTheme.colorScheme.background,
        animationSpec = tween(160),
        label = "web-header-theme"
    )
    var importGuideVisible by remember(adapter) { mutableStateOf(false) }
    var importGuideExpanded by remember(adapter) { mutableStateOf(false) }
    var loginHistory by remember(adapter) { mutableStateOf(EduLoginHistoryStore.load(context)) }
    val unifiedDockHistoryEnabled = adapter.isGeneralEduTool() || adapter.isAiEduImportTool()
    var dockHistoryExpanded by remember(adapter) { mutableStateOf(unifiedDockHistoryEnabled) }
    val dockHistoryEntries = remember(loginHistory, adapter) {
        if (unifiedDockHistoryEnabled) {
            loginHistory.take(3)
        } else {
            emptyList()
        }
    }
    val visibleWebView = rememberUpdatedState(windows.visible)
    val sampleHeightPx = with(LocalDensity.current) { 48.dp.roundToPx() }
    val topEdgeSampler = remember(adapter, sampleHeightPx) {
        WebTopEdgeSampler(sampleHeightPx, { visibleWebView.value }) {
            webTopEdgeColor = ComposeColor(it)
        }
    }
    val toolbarColor = webTopThemeColor.value
    androidx.compose.runtime.SideEffect { webToolbarColor?.value = toolbarColor }
    DisposableEffect(topEdgeSampler) {
        onDispose { topEdgeSampler.dispose() }
    }
    val currentTopEdgeSampler = rememberUpdatedState(topEdgeSampler)
    val taskProgress by AiEduImportProgressSession.progress.collectAsStateWithLifecycle()
    LaunchedEffect(taskProgress?.taskId, taskProgress?.finished) {
        val aiEduRoute = context.getString(R.string.import_section_ai_edu)
        val completed = taskProgress?.takeIf {
            it.taskId.isNotBlank() && (it.routeLabel == aiEduRoute || it.routeLabel == "AI教务导入") && it.finished
        } ?: return@LaunchedEffect
        aiParsing = false
        onMessage(completed.error ?: completed.liveSummary.ifBlank { completed.steps.lastOrNull().orEmpty() })
    }
    val topPadding = if (useDetailTopPadding) detailContentTopPadding() else 0.dp
    val normalizedUrl = remember(addressText) {
        normalizeEduUrl(addressText)
    }

    fun scheduleWebTopEdgeSample() {
        currentTopEdgeSampler.value.schedule()
    }

    fun loadAddress() {
        if (normalizedUrl.isBlank()) {
            onMessage(context.getString(R.string.import_browser_enter_url))
            return
        }
        val target = windows.visible
        windows[target]?.clearLog()
        onUrlChange(normalizedUrl)
        loginEntryUrl = normalizedUrl
        windows[target]?.compat?.loadInitialUrl(normalizedUrl) ?: target?.loadUrl(normalizedUrl)
    }

    fun currentImportPage() = windows.currentPage()

    fun pageStillCurrent(page: EduImportPage): Boolean {
        if (page == currentImportPage()) return true
        onMessage(context.getString(R.string.import_browser_page_changed))
        return false
    }

    fun importBusy() = aiParsing || checkingAdapters || originalScriptLoading || bridge.running.value ||
        localAdapterChoices != null

    fun runAdapter(selected: EduAdapter, localPage: EduImportPage? = null) {
        if (importBusy()) return
        val page = localPage ?: currentImportPage()
        if (page == null) {
            onMessage(context.getString(R.string.import_browser_not_loaded))
            return
        }
        if (localPage != null && !pageStillCurrent(page)) return
        originalScriptLoading = true
        scope.launch {
            try {
                page.runAdapterScript(context, selected, localPage != null, state, bridge, desktopMode,
                    isCurrent = { pageStillCurrent(page) }, onMessage = onMessage)
            } finally {
                originalScriptLoading = false
            }
        }
    }

    fun startAiImport(page: EduImportPage) {
        if (!pageStillCurrent(page) || bridge.running.value || aiParsing) return
        aiParsing = true
        page.startAiImport(context, state, bridge, loginEntryUrl, { windows.documentVersion },
            stillVisible = { windows.isVisible(page.target, page.window) },
            onMessage = onMessage)
    }

    fun runAiEduImport() {
        if (importBusy()) return
        val page = currentImportPage()
        if (page == null) {
            onMessage(context.getString(R.string.import_browser_not_loaded))
            return
        }
        if (eduOrigin(page.url) == null) {
            onMessage(context.getString(R.string.import_browser_open_schedule_first))
            return
        }
        checkingAdapters = true
        scope.launch {
            try {
                val matches = try {
                    findPageAdapters(page.url, { ShiguangWarehouse.loadVisibleAdapters(context) },
                        isCurrent = { pageStillCurrent(page) })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    onMessage(context.getString(R.string.import_browser_local_adapters_failed))
                    return@launch
                } ?: return@launch
                if (matches.isEmpty()) startAiImport(page)
                else localAdapterChoices = EduAdapterChoices(page, matches)
            } finally {
                checkingAdapters = false
            }
        }
    }

    fun updateNavigationState(target: WebView?) {
        canGoBack = target?.canGoBack() == true
        canGoForward = target?.canGoForward() == true
    }

    fun closePopupWebView() {
        windows.popup?.let { windows.release(it) }
        windows.primary?.let { primary ->
            bridge.bindWebView(primary)
            addressText = primary.url.orEmpty().ifBlank { currentUrl }
            onUrlChange(addressText)
            updateNavigationState(primary)
            if (primary.progress == 100) currentPrimaryAction?.onPageFinished?.invoke(primary, primary.url)
            scheduleWebTopEdgeSample()
        }
    }

    fun handleExternalNavigation(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme.isBlank() || scheme in setOf("http", "https", "about", "javascript", "data", "blob")) {
            return false
        }
        val intent = try {
            if (scheme == "intent") Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            else Intent(Intent.ACTION_VIEW, uri)
        } catch (_: java.net.URISyntaxException) {
            onMessage(context.getString(R.string.import_browser_external_link_invalid))
            return true
        }
        val safeIntent = intent.apply {
            component = null
            selector = null
        }
        if (safeIntent.resolveActivity(context.packageManager) == null) {
            onMessage(
                context.getString(
                    R.string.import_browser_no_app_for_scheme,
                    scheme.ifBlank { context.getString(R.string.import_browser_this_link) }
                )
            )
            return true
        }
        context.startActivity(safeIntent)
        return true
    }

    val webViewHost = EduWebViewHost(
        context = context,
        adapter = adapter,
        standaloneImport = standaloneImport,
        browserProfileName = browserProfileName,
        getDesktopMode = { desktopMode },
        getAiParsing = { aiParsing },
        hasPrimaryAction = primaryAction != null,
        getCurrentPrimaryAction = { currentPrimaryAction },
        getDisplayedUrl = { displayedUrl },
        getLoginEntryUrl = { loginEntryUrl },
        windows = windows,
        bridge = bridge,
        onDismissTransientOverlays = {
            importGuideExpanded = false
            dockHistoryExpanded = false
        },
        scheduleWebTopEdgeSample = ::scheduleWebTopEdgeSample,
        handleExternalNavigation = ::handleExternalNavigation,
        onAddressChanged = { url ->
            addressText = url
            onUrlChange(url)
        },
        onClearAddress = { addressText = "" },
        onMessage = onMessage,
        updateNavigationState = ::updateNavigationState,
        onShowImportGuideIfHidden = {
            if (!importGuideVisible) {
                importGuideVisible = true
                importGuideExpanded = true
            }
        },
        onRememberLoginHistory = { url, title ->
            EduLoginHistoryStore.remember(context, adapter, url, title)
            loginHistory = EduLoginHistoryStore.load(context)
        },
        onReceivedSslError = { url, fallbackUrl, primaryError, handler ->
            val dispatch = {
                sslCoordinator.onReceivedSslError(
                    url = url,
                    fallbackUrl = fallbackUrl,
                    primaryError = primaryError,
                    proceed = handler::proceed,
                    cancel = handler::cancel,
                )
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                dispatch()
            } else {
                mainHandler.post(dispatch)
            }
        },
        closePopupWebView = ::closePopupWebView,
    )

    fun createEduWebView(context: Context): WebView {
        return WebView(context).apply {
            configureEduWebView(this, isPopup = false, host = webViewHost)
            bridge.bindWebView(this)
            updateNavigationState(this)
            val initialUrl = windows.restoreUrl ?: normalizedUrl
            if (initialUrl.isNotBlank()) windows[this]?.compat?.loadInitialUrl(initialUrl)
        }
    }

    BackHandler(enabled = windows.popup != null) {
        closePopupWebView()
    }
    DisposableEffect(windows) {
        onDispose { windows.close() }
    }

    val guideStatusText = if (primaryAction != null) message else eduImportIslandStatus(message, context.resources)
    LaunchedEffect(importGuideVisible, guideStatusText) {
        if (importGuideVisible && !guideStatusText.isNullOrBlank()) {
            importGuideExpanded = true
        }
    }
    val floatingOverlayHost = LocalDetailActivityFloatingOverlayHost.current
    val currentGuideVisible = rememberUpdatedState(importGuideVisible)
    val currentGuideExpanded = rememberUpdatedState(importGuideExpanded)
    val currentGuideStatus = rememberUpdatedState(guideStatusText)
    val defaultGuideText = stringResource(R.string.import_browser_default_guide)
    val currentGuideText = rememberUpdatedState(primaryAction?.guide ?: defaultGuideText)
    val currentGuideActionLabel = rememberUpdatedState(primaryAction?.label)
    val currentGuideExpandAction = rememberUpdatedState<() -> Unit>({ importGuideExpanded = true })
    val currentGuideCollapseAction = rememberUpdatedState<() -> Unit>({ importGuideExpanded = false })
    val floatingImportGuide: (@Composable () -> Unit)? = if (floatingOverlayHost != null) {
        remember(floatingOverlayHost, adapter, buttonBackdrop) {
            @Composable {
                EduImportGuideMorphOverlay(
                    adapter = adapter,
                    config = state.config,
                    backdrop = buttonBackdrop,
                    visible = currentGuideVisible.value,
                    expanded = currentGuideExpanded.value,
                    statusText = currentGuideStatus.value,
                    onExpand = currentGuideExpandAction.value,
                    onCollapse = currentGuideCollapseAction.value,
                    guideText = currentGuideText.value,
                    primaryActionLabel = currentGuideActionLabel.value
                )
            }
        }
    } else {
        null
    }
    DisposableEffect(floatingOverlayHost, floatingImportGuide) {
        val host = floatingOverlayHost
        if (host != null && floatingImportGuide != null) {
            host.content = floatingImportGuide
        }
        onDispose {
            if (host != null && host.content === floatingImportGuide) {
                host.content = null
            }
        }
    }
    val importGuideMountedAtRoot = floatingOverlayHost != null &&
        floatingOverlayHost.content === floatingImportGuide

    // Keep WebView at its natural position. The multi-row theme fills the toolbar and feathers
    // into the page, so its color never ends at a hard horizontal boundary. The existing separate
    // toolbar blur consumer samples this producer; no extra WebView capture or blur pass is added.
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropProducer(webContentBackdrop)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                Modifier.fillMaxWidth().height(topPadding).drawBehind {
                    drawRect(webTopThemeColor.value)
                }
            )
            key(windows, windows.generation) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadding)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        },
                    factory = { EduBrowserWebViewHost(it, createEduWebView(it)) },
                    // Navigation remains event-driven; observed page URLs never feed back into
                    // loadUrl from recomposition.
                    update = {},
                    onRelease = { host ->
                        val released = host.browser
                        val wasPrimary = released === windows.primary
                        windows.release(released)
                        if (wasPrimary) bridge.bindWebView(null)
                    }
                )
            }
            windows.popup?.let { popup ->
                key(popup) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topPadding)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            },
                        factory = { EduBrowserWebViewHost(it, popup) },
                        update = {},
                        onRelease = { host ->
                            val released = host.browser
                            windows.release(released)
                        }
                    )
                }
            }
            if (topPadding > 0.dp) {
                Box(
                    Modifier.fillMaxWidth().padding(top = topPadding).height(28.dp).drawBehind {
                        val theme = webTopThemeColor.value
                        drawRect(
                            Brush.verticalGradient(
                                0f to theme,
                                0.2f to theme.copy(alpha = theme.alpha * 0.90f),
                                0.5f to theme.copy(alpha = theme.alpha * 0.50f),
                                0.8f to theme.copy(alpha = theme.alpha * 0.10f),
                                1f to theme.copy(alpha = 0f)
                            )
                        )
                    }
                )
            }
        }

            EduBrowserDock(
                config = state.config,
                backdrop = buttonBackdrop,
                address = addressText,
                onAddressChange = { addressText = it },
                onGo = { loadAddress() },
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                onBack = {
                    val target = windows.visible
                    target?.goBack()
                    updateNavigationState(target)
                },
                onForward = {
                    val target = windows.visible
                    target?.goForward()
                    updateNavigationState(target)
                },
                originalImportAvailable = !adapter.isAiEduImportTool(),
                primaryActionLabel = if (primaryActionRunning) stringResource(R.string.import_browser_reading) else primaryAction?.label,
                primaryActionEnabled = !primaryActionRunning && primaryAction?.enabled != false,
                onPrimaryAction = primaryAction?.let { action ->
                    {
                        val target = windows.visible
                        if (target != null && !primaryActionRunning && action.enabled) {
                            primaryActionRunning = true
                            onMessage(action.progressMessage ?: context.getString(R.string.import_browser_verifying_login))
                            scope.launch {
                                try {
                                    onMessage(action.onInvoke(target, bridge, desktopMode))
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    // Raw exception messages may contain session URLs or cookies.
                                    Log.w("EduSession", "Browser action failed: ${error.javaClass.simpleName}")
                                    onMessage(eduBrowserActionFailureMessage(error))
                                } finally {
                                    primaryActionRunning = false
                                }
                            }
                        }
                    }
                },
                aiImportRunning = aiParsing || checkingAdapters,
                originalImportRunning = originalScriptLoading || originalScriptRunning,
                onOriginalImport = { runAdapter(adapter) },
                onAiImport = {
                    backgroundPermissionGate.continueWithPermissionTip {
                        runAiEduImport()
                    }
                },
                desktopMode = desktopMode,
                onRefresh = {
                    (windows.visible)?.reload()
                    onMessage(context.getString(R.string.import_browser_page_refreshed))
                },
                onToggleDesktopMode = {
                    desktopMode = !desktopMode
                    windows.setDesktopMode(desktopMode)
                },
                historyEntries = dockHistoryEntries,
                historyExpanded = dockHistoryExpanded,
                onHistoryExpandedChange = { dockHistoryExpanded = it },
                onHistorySelected = { entry ->
                    val target = windows.visible
                    windows[target]?.clearLog()
                    loginEntryUrl = entry.url
                    addressText = entry.url
                    onUrlChange(entry.url)
                    dockHistoryExpanded = false
                    windows[target]?.compat?.loadInitialUrl(entry.url) ?: target?.loadUrl(entry.url)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 18.dp)
            )
        if (!importGuideMountedAtRoot) {
            EduImportGuideMorphOverlay(
                adapter = adapter,
                config = state.config,
                backdrop = buttonBackdrop,
                visible = importGuideVisible,
                expanded = importGuideExpanded,
                statusText = guideStatusText,
                onExpand = { importGuideExpanded = true },
                onCollapse = { importGuideExpanded = false },
                guideText = currentGuideText.value,
                primaryActionLabel = currentGuideActionLabel.value
            )
        }
    }
    AiImportBackgroundPermissionTip(
        state = backgroundPermissionGate,
        config = state.config
    )

    localAdapterChoices?.let { choices ->
        EduAdapterChoiceDialog(choices.adapters, state.config,
            onDismiss = { localAdapterChoices = null },
            onUseAi = { startAiImport(choices.page) },
            onSelect = { runAdapter(it, choices.page) })
    }
    sslCoordinator.activePrompt?.let { prompt ->
        val hostDisplay = prompt.displayHost.ifBlank { stringResource(R.string.import_ssl_unknown_host) }
        val reasonText = stringResource(EduSslErrorCoordinator.reasonStringRes(prompt.primaryError))
        val cancelSsl: () -> Unit = {
            sslCoordinator.cancelActive()
            onMessage(context.getString(R.string.import_ssl_cancelled_message))
        }
        LiquidAlertDialog(
            title = stringResource(R.string.import_ssl_warning_title),
            message = stringResource(R.string.import_ssl_warning_message, hostDisplay, reasonText),
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.import_ssl_cancel),
                    style = LiquidAlertActionStyle.Cancel,
                    onClick = cancelSsl,
                ),
                LiquidAlertAction(
                    label = stringResource(R.string.import_ssl_proceed_once),
                    style = LiquidAlertActionStyle.Destructive,
                    onClick = { sslCoordinator.proceedActive() },
                ),
            ),
            config = state.config,
            onDismissRequest = cancelSsl,
        )
    }
}

internal fun eduWebCookieNamesSummary(cookies: CookieManager, url: String?): String {
    val target = url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        ?: return ""
    val raw = runCatching { cookies.getCookie(target) }.getOrNull().orEmpty()
    if (raw.isBlank()) return "none"
    return raw.split(';')
        .mapNotNull { part -> part.trim().substringBefore('=').trim().takeIf { it.isNotEmpty() } }
        .groupingBy { it }
        .eachCount()
        .entries
        .joinToString(",") { (name, count) -> if (count > 1) "$name*$count" else name }
}
