package com.xiaomanjun.sleepdownschedule.feature.importing

import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.web.releaseSleepDownWebView
import com.xiaomanjun.sleepdownschedule.domain.importing.EduBridgeInteractionRequest
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.injectShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.installShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.uninstallShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.web.configureEduImportSecurity
import com.xiaomanjun.sleepdownschedule.feature.importing.web.enableSystemCredentialAutofill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val WakeUpLabelledKey = Regex(
    "分享口令(?:为)?\\s*[「“\\\"]?\\s*([A-Za-z0-9_-]{8,200})\\s*[」”\\\"]?",
    setOf(RegexOption.IGNORE_CASE)
)
private val WakeUpBareKey = Regex("^[A-Za-z0-9_-]{8,200}$")
private val StarLinkStructuredCode = Regex(
    "(?:星链|StarLink|输入[:：])[^A-Za-z0-9-]*([A-Za-z0-9-]{5,20})",
    setOf(RegexOption.IGNORE_CASE)
)
private val StarLinkBareCode = Regex("^[A-Za-z0-9-]{5,20}$")

internal data class ManualShiguangToolRequest(
    val adapterId: String,
    val label: String,
    val input: String
)

private fun extractWakeUpShareKey(value: String): String? {
    val text = value.trim()
    if (text.isBlank()) return null
    WakeUpLabelledKey.find(text)?.groupValues?.getOrNull(1)?.let { return it }
    if (text.contains("wakeup", ignoreCase = true)) {
        Regex("[A-Za-z0-9_-]{8,200}").findAll(text).lastOrNull()?.value?.let { return it }
    }
    return text.takeIf(WakeUpBareKey::matches)
}

private fun extractStarLinkShareCode(value: String): String? {
    val text = value.trim()
    if (text.isBlank()) return null
    return StarLinkStructuredCode.find(text)?.groupValues?.getOrNull(1)
        ?: text.takeIf(StarLinkBareCode::matches)
}

internal fun isLabelledShareCode(text: String): Boolean =
    WakeUpLabelledKey.containsMatchIn(text) || StarLinkStructuredCode.containsMatchIn(text)

/** Keep the original text for the adapter. A bare code can match both formats. */
internal fun manualShareCodeRequest(text: String): ManualShiguangToolRequest? = when {
    extractStarLinkShareCode(text) != null -> ManualShiguangToolRequest("StarLink", "星链", text)
    extractWakeUpShareKey(text) != null -> ManualShiguangToolRequest("WakeUp", "WakeUp", text)
    else -> null
}

@Composable
internal fun ManualShareCodeImport(
    request: ManualShiguangToolRequest?,
    state: AppState,
    onMessage: (String) -> Unit,
    onFailure: (String) -> Unit,
    onParsed: (ImportDraft) -> Unit
) {
    if (request == null) return
    val context = LocalContext.current
    val currentMessage by rememberUpdatedState(onMessage)
    val currentFailure by rememberUpdatedState(onFailure)
    val currentParsed by rememberUpdatedState(onParsed)
    var manualToolWebView by remember { mutableStateOf<WebView?>(null) }
    var manualToolBridge by remember { mutableStateOf<ShiguangBridgeHost?>(null) }
    var manualBridgeInteraction by remember { mutableStateOf<EduBridgeInteractionRequest?>(null) }
    fun releaseManualToolWebView() {
        val bridge = manualToolBridge
        val target = manualToolWebView
        manualToolWebView = null
        manualToolBridge = null
        manualBridgeInteraction = null
        bridge?.close()
        target?.uninstallShiguangRuntime()
        target?.releaseSleepDownWebView(clearResourceCache = false)
    }
    DisposableEffect(request) {
        onDispose { releaseManualToolWebView() }
    }
    LaunchedEffect(request) {
        val displayLabel = if (request.adapterId.equals("StarLink", ignoreCase = true)) {
            context.getString(R.string.import_brand_starlink)
        } else {
            request.label
        }
        val script = try {
            withContext(Dispatchers.IO) {
                fun findTool() = ShiguangWarehouse.loadAdapters(context).firstOrNull {
                    it.school.id == "GLOBAL_TOOLS" && it.adapterId.equals(request.adapterId, ignoreCase = true)
                }
                val adapter = findTool() ?: run {
                    if (!ShiguangWarehouseUpdater.hasValidRemoteIndex(context)) {
                        ShiguangWarehouseUpdater.refresh(context)
                    }
                    findTool()
                } ?: return@withContext null
                adapter.importUrl to ShiguangWarehouse.resolveScript(context, adapter)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            currentFailure(
                context.getString(
                    R.string.import_share_script_read_failed,
                    displayLabel,
                    failure.message ?: context.getString(R.string.download_unknown_error)
                )
            )
            return@LaunchedEffect
        }
        if (script == null) {
            currentFailure(context.getString(R.string.import_share_adapter_missing, displayLabel))
            return@LaunchedEffect
        }
        val (importUrl, source) = script
        val target = WebView(context)
        manualToolWebView = target
        val bridge = ShiguangBridgeHost(
            onDraft = { draft ->
                if (manualToolWebView === target) {
                    releaseManualToolWebView()
                    currentMessage(context.getString(R.string.import_share_code_parsed, displayLabel))
                    currentParsed(draft)
                }
            },
            onMessage = { message ->
                if (manualToolWebView === target) {
                    currentMessage(message)
                    if (message.contains("失败") || message.contains("无效") ||
                        message.contains("failed", ignoreCase = true) || message.contains("invalid", ignoreCase = true)
                    ) {
                        releaseManualToolWebView()
                        currentFailure(message)
                    }
                }
            },
            onInteractionRequest = { if (manualToolWebView === target) manualBridgeInteraction = it }
        )
        manualToolBridge = bridge
        bridge.beginTask(
            state.config,
            state.periods,
            initialPromptAnswer = request.input,
            mergeOverlappingTimeSlots = request.adapterId.equals("WakeUp", ignoreCase = true)
        )
        var scriptStarted = false
        target.apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            configureEduImportSecurity()
            enableSystemCredentialAutofill()
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            installShiguangRuntime(bridge)
            bridge.bindWebView(this)
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (manualToolWebView !== view) return
                    view.injectShiguangRuntime(desktopMode = false)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    if (manualToolWebView !== view) return
                    view.injectShiguangRuntime(desktopMode = false)
                    if (!scriptStarted) {
                        scriptStarted = true
                        view.evaluateJavascript(source, null)
                    }
                }
            }
        }
        currentMessage(context.getString(R.string.import_share_code_reading, displayLabel))
        target.loadUrl(importUrl.ifBlank { "about:blank" })
    }
    manualToolBridge?.let { bridge ->
        EduBridgeInteractionDialog(
            request = manualBridgeInteraction,
            bridge = bridge,
            state = state,
            onFinished = {
                val completed = manualBridgeInteraction
                manualBridgeInteraction = null
                if (completed is EduBridgeInteractionRequest.Alert &&
                    (completed.title.contains("失败") || completed.title.contains("failed", ignoreCase = true))) {
                    releaseManualToolWebView()
                    currentFailure(completed.message)
                }
            }
        )
    }
}
