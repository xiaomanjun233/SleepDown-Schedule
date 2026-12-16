package com.xiaomanjun.sleepdownschedule.feature.importing

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalDetailActivityFloatingOverlayHost
import com.xiaomanjun.sleepdownschedule.core.web.enableSleepDownDownloads
import com.xiaomanjun.sleepdownschedule.core.web.releaseSleepDownWebView
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetLogStore
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetNativeBridge
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetRecorderJs
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebCompatDelegate
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebTopEdgeSampler
import com.xiaomanjun.sleepdownschedule.feature.importing.web.commitSystemCredentialAutofill
import com.xiaomanjun.sleepdownschedule.feature.importing.web.configureEduImportSecurity
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduBrowserActionFailureMessage
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduImportCookieManager
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduOrigin
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebHasOneTimeToken
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebLogUrl
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduWebOrigin
import com.xiaomanjun.sleepdownschedule.feature.importing.web.enableSystemCredentialAutofill
import com.xiaomanjun.sleepdownschedule.feature.importing.web.normalizeEduUrl
import com.xiaomanjun.sleepdownschedule.feature.importing.web.webHeader
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.*
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.detailMotionBlurRadiusDp
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogChoiceCard
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore

/** A caller-owned action using the same browser, dock and page guide as education import. */
internal data class EduBrowserPrimaryAction(
    val label: String,
    val guide: String,
    val onInvoke: suspend (WebView, ShiguangBridgeHost, Boolean) -> String,
    val enabled: Boolean = true,
    val progressMessage: String = "正在读取登录态并验证凭证…",
    val onPageStarted: (WebView, String?) -> Unit = { _, _ -> },
    val onPageFinished: (WebView, String?) -> Unit = { _, _ -> }
)

@Composable
internal fun EduImportActivityScreen(
    state: AppState,
    adapter: EduAdapter,
    backdrop: Backdrop?,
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
    var webView by remember { mutableStateOf<WebView?>(null) }
    var bridgeInteraction by remember { mutableStateOf<EduBridgeInteractionRequest?>(null) }
    var currentUrl by remember(adapter, initialUrl) {
        mutableStateOf(
            initialUrl ?: if (adapter.requiresManualEduUrl()) "" else adapter.importUrl.ifBlank { "about:blank" }
        )
    }
    val currentOnParsed by rememberUpdatedState(onParsed)
    val bridge = remember(adapter) {
        ShiguangBridgeHost(
            onDraft = { draft ->
                webView?.commitSystemCredentialAutofill()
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
        backdrop = backdrop,
        onFinished = { bridgeInteraction = null }
    )
    EduImportBrowserScreen(
        state = state,
        adapter = adapter,
        webContentBackdrop = webContentBackdrop,
        webToolbarColor = webToolbarColor,
        message = message,
        webView = webView,
        onWebView = { webView = it },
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

private val AiEduPageExtractScript = """
(function () {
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
  function tableText(table, index) {
    var rows = Array.prototype.slice.call(table.querySelectorAll("tr")).slice(0, 160);
    var body = rows.map(function (row) {
      return Array.prototype.slice.call(row.querySelectorAll("th,td"))
        .map(textOf)
        .filter(Boolean)
        .join(" | ");
    }).filter(Boolean).join("\n");
    return body ? ("表格 " + (index + 1) + "\n" + body) : "";
  }
  var tables = Array.prototype.slice.call(document.querySelectorAll("table"))
    .slice(0, 48)
    .map(tableText)
    .filter(Boolean)
    .join("\n\n");
  var containerSelectors = [
    "[class*='kb']", "[id*='kb']", "[class*='course']", "[id*='course']",
    "[class*='schedule']", "[id*='schedule']", "[class*='timetable']", "[id*='timetable']",
    "[class*='lesson']", "[id*='lesson']", "[class*='calendar']", "[id*='calendar']",
    ".el-table", ".ant-table", ".layui-table", ".ivu-table", "[role='grid']"
  ];
  var containers = [];
  containerSelectors.forEach(function (selector) {
    try {
      Array.prototype.slice.call(document.querySelectorAll(selector)).slice(0, 20).forEach(function (node) {
        pushUnique(containers, selector + "\n" + textOf(node).slice(0, 8000));
      });
    } catch (e) {}
  });
  var formState = [];
  Array.prototype.slice.call(document.querySelectorAll("select,input,textarea,button,[role='button']")).slice(0, 120).forEach(function (node, index) {
    var label = node.getAttribute("aria-label") || node.getAttribute("placeholder") || node.name || node.id || node.className || node.tagName;
    var value = "";
    if (node.tagName === "SELECT") {
      value = Array.prototype.slice.call(node.selectedOptions || []).map(function (option) { return option.text || option.value || ""; }).join(",");
    } else {
      value = node.value || textOf(node);
    }
    pushUnique(formState, (index + 1) + ". " + label + " = " + value);
  });
  var iframeText = [];
  Array.prototype.slice.call(document.querySelectorAll("iframe,frame")).slice(0, 12).forEach(function (frame, index) {
    try {
      var doc = frame.contentDocument || (frame.contentWindow && frame.contentWindow.document);
      if (doc && doc.body) {
        pushUnique(iframeText, "Frame " + (index + 1) + "\n" + textOf(doc.body).slice(0, 12000));
      } else {
        pushUnique(iframeText, "Frame " + (index + 1) + ": empty or inaccessible");
      }
    } catch (e) {
      pushUnique(iframeText, "Frame " + (index + 1) + ": inaccessible (" + (e && e.message ? e.message : e) + ")");
    }
  });
  var shadowText = collectShadowText(document, 0);
  var bodyText = textOf(document.body).slice(0, 70000);
  return JSON.stringify({
    title: document.title || "",
    url: location.href || "",
    tables: tables,
    containers: containers.join("\n\n"),
    formState: formState.join("\n"),
    iframeText: iframeText.join("\n\n"),
    shadowText: shadowText,
    text: bodyText
  });
})()
""".trimIndent()

private fun decodeAiEduPageSnapshot(encoded: String?): String {
    val decoded = JSONArray("[$encoded]").getString(0)
    val snapshot = JSONObject(decoded)
    val title = snapshot.optString("title")
    val url = snapshot.optString("url")
    val tables = snapshot.optString("tables")
    val containers = snapshot.optString("containers")
    val formState = snapshot.optString("formState")
    val iframeText = snapshot.optString("iframeText")
    val shadowText = snapshot.optString("shadowText")
    val text = snapshot.optString("text")
    return buildString {
        if (title.isNotBlank()) appendLine("页面标题：$title")
        if (url.isNotBlank()) appendLine("页面地址：$url")
        if (tables.isNotBlank()) {
            appendLine("页面表格：")
            appendLine(tables)
        }
        if (containers.isNotBlank()) {
            appendLine("Page schedule-like containers:")
            appendLine(containers)
        }
        if (formState.isNotBlank()) {
            appendLine("Page form state:")
            appendLine(formState)
        }
        if (iframeText.isNotBlank()) {
            appendLine("Page frames:")
            appendLine(iframeText)
        }
        if (shadowText.isNotBlank()) {
            appendLine("Page shadow DOM:")
            appendLine(shadowText)
        }
        if (text.isNotBlank()) {
            appendLine("页面正文：")
            appendLine(text)
        }
    }.trim()
}

private data class EduPageCaptureIssue(
    val step: String,
    val message: String
)

private fun inspectEduPageCapture(pageText: String): EduPageCaptureIssue? {
    val compact = pageText.replace(Regex("\\s+"), "")
    if (compact.length < 80) {
        return EduPageCaptureIssue(
            step = "抓不到课表页：页面文本过少",
            message = "抓不到课表页：当前页面可提取文本太少。请先在内置页面登录并进入具体课表查询结果页。"
        )
    }

    val lower = pageText.lowercase()
    val loginSignals = listOf(
        "登录", "登陆", "密码", "验证码", "统一身份认证", "账号", "学号",
        "login", "password", "captcha", "cas"
    ).count { lower.contains(it.lowercase()) }
    val scheduleSignals = listOf(
        "课表", "课程", "节次", "星期", "周一", "周二", "周三", "周四", "周五", "周六", "周日",
        "教师", "教室", "上课", "校区", "学年", "学期", "教学班", "周数", "周次"
    ).count { pageText.contains(it) }
    val timeSignals = Regex("""\b\d{1,2}:\d{2}\b""").findAll(pageText).take(3).count()

    if (loginSignals >= 2 && scheduleSignals == 0) {
        return EduPageCaptureIssue(
            step = "抓不到课表页：仍在登录或认证页",
            message = "抓不到课表页：当前页面像登录/认证页。请先完成登录，再进入课表页面后重试。"
        )
    }

    if (scheduleSignals < 2 && timeSignals < 2) {
        return EduPageCaptureIssue(
            step = "未在当前页面检测到课表",
            message = "当前页面未检测到明显的课程或时间表信息。请先进入具体的「课表查询」结果页；若当前适配器无法抓取，也可改用 AI 解析页面。"
        )
    }

    return null
}

private fun aiEduRequestPreview(settings: AiImportSettings, pageTextLength: Int): String {
    val useResponses = AiProviderPresets.shouldUseResponses(settings.profile)
    val path = (if (useResponses) settings.profile.responsesPath else settings.profile.chatCompletionsPath).trim('/')
    val baseUrl = if (path.isEmpty()) {
        settings.profile.baseUrl.trim().trimEnd('/')
    } else {
        normalizeAiBaseUrlForProvider(settings.profile.id, settings.profile.baseUrl).trimEnd('/')
    }
    val endpoint = if (path.isEmpty()) baseUrl.trimEnd('/') else baseUrl.trimEnd('/') + "/" + path
    val outputMode = if (settings.profile.id == AiProviderPresets.deepSeek.id) {
        StructuredOutputMode.PROMPT_ONLY
    } else {
        settings.profile.structuredOutputMode
    }
    return buildString {
        appendLine("服务商：${settings.profile.displayName}")
        appendLine("接口：$endpoint")
        appendLine("模型：${settings.profile.defaultModel}")
        appendLine("请求协议：${if (useResponses) "Responses" else "Chat Completions"}")
        if (useResponses) appendLine("思考强度：${settings.profile.reasoningEffort.label}")
        appendLine("结构化输出：${outputMode.name}")
        if (settings.profile.id == AiProviderPresets.deepSeek.id && !useResponses) {
            appendLine("DeepSeek thinking：enabled / high（保留推理能力，正文与思考分开展示）")
            appendLine("DeepSeek max_tokens：393216；MiMo max_completion_tokens：131072（避免思考过程或长 JSON 耗尽输出额度）")
        }
        appendLine("输入文本：$pageTextLength 字符")
        appendLine("提示词：已附加完整 SleepDown JSON 解析协议与字段示例")
        append("密钥：已从本机安全存储读取，未显示")
    }
}

private fun eduImportIslandStatus(rawStatus: String?): String? {
    val status = rawStatus?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val lowercase = status.lowercase(Locale.ROOT)
    val isTechnicalFailure = listOf(
        "失败", "错误", "异常", "无效", "无法", "不能", "未找到", "抓不到",
        "不支持", "超时", "error", "exception", "invalid", "failed", "failure",
        "json", "schema", "bridge", "javascript", "network", "socket", "connection",
        "unexpected", "expected", "token", "null", "http "
    ).any { signal -> lowercase.contains(signal) }
    return when {
        isTechnicalFailure -> "导入遇到问题"
        status.contains("取消") -> "已取消导入"
        status.contains("成功") || status.contains("完成") -> "导入处理完成"
        status.contains("确认") || status.contains("预览") -> "等待确认预览"
        status.contains("截取") || status.contains("截图") -> "正在截取页面"
        status.contains("识屏") -> "正在处理识屏"
        status.contains("解析") || status.contains("整理") -> "正在解析课程"
        status.contains("加载") -> "正在加载页面"
        status.contains("登录") || status.contains("认证") -> "等待完成登录"
        status.contains("保存") -> "正在保存课程"
        status.contains("读取") || status.contains("获取") || status.contains("抓取") ->
            "正在读取课程"
        else -> "正在处理导入"
    }
}

@Composable
private fun EduImportGuideMorphOverlay(
    adapter: EduAdapter,
    config: ScheduleConfigEntity,
    backdrop: Backdrop,
    visible: Boolean,
    expanded: Boolean,
    statusText: String?,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    guideText: String = "登录后进入课程表页面，点击底部导入并核对预览。",
    primaryActionLabel: String? = null
) {
    val isLargeScreen = rememberHomeAdaptiveMetrics().isLargeScreen
    val density = LocalDensity.current
    val view = LocalView.current
    com.xiaomanjun.sleepdownschedule.core.ui.interaction.TopAssistantSystemBars(hidden = visible)
    val islandMotion = rememberTopAssistantMotion()
    val openMorphEasing = remember { CubicBezierEasing(0.20f, 0.48f, 0.18f, 1f) }
    val closeMorphEasing = remember { CubicBezierEasing(0.32f, 0f, 0.22f, 1f) }
    var handleDragY by remember(adapter) { mutableFloatStateOf(0f) }
    val visibleAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) 300 else 200,
            easing = if (visible) openMorphEasing else closeMorphEasing
        ),
        label = "edu-import-guide-visible"
    )
    val islandPress = remember { MutableInteractionSource() }
    val islandPressed by islandPress.collectIsPressedAsState()
    val pressProgress = animateFloatAsState(if (islandPressed) 1f else 0f,
        animationSpec = tween(if (islandPressed) 85 else 145), label = "edu-guide-press")
    val collapse by rememberUpdatedState(onCollapse)
    LaunchedEffect(visible, expanded) {
        islandMotion.animateTo(if (visible && expanded) 1f else 0f)
    }
    val activeStatus = statusText?.trim()?.takeIf { it.isNotEmpty() }
    val collapsedStatus = activeStatus?.take(7)
        ?: if (primaryActionLabel != null) "登录后读取" else "导入中"
    val collapsedStatusStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.SemiBold
    )
    val textMeasurer = rememberTextMeasurer()
    val collapsedStatusWidth = with(density) {
        textMeasurer.measure(
            text = collapsedStatus,
            style = collapsedStatusStyle,
            maxLines = 1
        ).size.width.toDp()
    }
    LaunchedEffect(visible, expanded, activeStatus) {
        if (visible && expanded) {
            delay(5_000)
            onCollapse()
        }
    }
    val geometryProgress = islandMotion.drop.value.coerceIn(-0.04f, 1.04f)
    val widthProgress = islandMotion.spread.value.coerceIn(-0.04f, 1.04f)
    val synchronizedProgress = geometryProgress.coerceIn(0f, 1f)
    val foreground = ComposeColor.White
    val contentMotionBlurPx =
        detailMotionBlurRadiusDp(synchronizedProgress) * 0.75f * density.density

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { clip = false }
            .zIndex(10_000f)
    ) {
        val rootInsets = ViewCompat.getRootWindowInsets(view)
        val statusBarHeightPx = rootInsets
            ?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
            ?.top
            ?.takeIf { it > 0 }
            ?: WindowInsets.statusBars.getTop(density)
        val statusBarHeight = with(density) { statusBarHeightPx.toDp() }
        val topCutoutRects = rootInsets?.displayCutout?.boundingRects.orEmpty()
            .filter { it.top <= statusBarHeightPx }
        val cutoutBounds = if (topCutoutRects.isEmpty()) {
            null
        } else {
            android.graphics.Rect(
                topCutoutRects.minOf { it.left },
                topCutoutRects.minOf { it.top },
                topCutoutRects.maxOf { it.right },
                topCutoutRects.maxOf { it.bottom }
            )
        }
        val cutoutWidth = with(density) { (cutoutBounds?.width() ?: 0).toDp() }
        val cutoutHeight = with(density) { (cutoutBounds?.height() ?: 0).toDp() }
        val cameraContentGap = maxOf(cutoutWidth + 18.dp, 42.dp)
        val collapsedSideWidth = maxOf(34.dp, collapsedStatusWidth + 13.dp)
        val targetCollapsedWidth = maxOf(
            150.dp,
            cameraContentGap + collapsedSideWidth * 2f
        )
            .coerceAtMost((maxWidth - 12.dp).coerceAtLeast(0.dp))
        val collapsedWidth by animateDpAsState(
            targetValue = targetCollapsedWidth,
            animationSpec = tween(durationMillis = 240, easing = openMorphEasing),
            label = "edu-import-guide-collapsed-width"
        )
        val collapsedHeight = maxOf(32.dp, cutoutHeight + 2.dp).coerceAtMost(38.dp)
        val cameraCenterX = cutoutBounds?.let { bounds ->
            with(density) { bounds.centerX().toDp() }
        } ?: maxWidth / 2f
        val cameraCenterY = cutoutBounds?.let { bounds ->
            with(density) { bounds.centerY().toDp() }
        } ?: statusBarHeight / 2f
        val collapsedLeft = (cameraCenterX - collapsedWidth / 2f).coerceIn(
            6.dp,
            (maxWidth - collapsedWidth - 6.dp).coerceAtLeast(6.dp)
        )
        val collapsedTop = (cameraCenterY - collapsedHeight / 2f).coerceAtLeast(3.dp)
        val expandedSafeInset = 8.dp
        val guideHeaderHeight = maxOf(statusBarHeight, 38.dp)
        val guideContentTopPadding = (guideHeaderHeight - 6.dp).coerceAtLeast(32.dp)
        val expandedWidth = if (isLargeScreen) {
            (maxWidth * 0.5f).coerceAtLeast(collapsedWidth)
        } else {
            (maxWidth - expandedSafeInset * 2f).coerceAtLeast(collapsedWidth)
        }
        val expandedHeight = (guideHeaderHeight + 126.dp)
            .coerceAtMost((maxHeight - expandedSafeInset * 2f).coerceAtLeast(collapsedHeight))
        val cardWidth = collapsedWidth + (expandedWidth - collapsedWidth) * widthProgress
        val cardHeight = collapsedHeight + (expandedHeight - collapsedHeight) * geometryProgress
        val expandedLeft = (maxWidth - expandedWidth) / 2f
        val cardLeft = collapsedLeft + (expandedLeft - collapsedLeft) * widthProgress
        val cardTop = collapsedTop + (expandedSafeInset - collapsedTop) * geometryProgress

        fun roundedCornerRadius(position: Int): Dp? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            return view.rootWindowInsets
                ?.getRoundedCorner(position)
                ?.radius
                ?.takeIf { it > 0 }
                ?.let { with(density) { it.toDp() } }
        }

        val fallbackBodyCorner = 30.dp
        val expandedBodyCorner = listOfNotNull(
            roundedCornerRadius(android.view.RoundedCorner.POSITION_TOP_LEFT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_TOP_RIGHT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_BOTTOM_LEFT),
            roundedCornerRadius(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)
        ).maxOrNull() ?: fallbackBodyCorner
        val collapsedCorner = collapsedHeight / 2f
        val cardCorner = collapsedCorner +
            (expandedBodyCorner - collapsedCorner) * synchronizedProgress
        val cardShape = RoundedRectangle(cardCorner)
        val expandedContentAlpha = synchronizedProgress
        val collapsedContentAlpha = 1f - synchronizedProgress
        val handleCollapseThreshold = with(density) { 18.dp.toPx() }

        // A morphing panel must own its corners instead of inheriting a COUIButton capsule rim.
        Box(
            modifier = Modifier.align(Alignment.TopStart)
                .offset(x = cardLeft, y = cardTop).width(cardWidth).height(cardHeight)
                .graphicsLayer {
                    alpha = visibleAlpha
                    scaleX = 1f - pressProgress.value * 0.045f
                    scaleY = 1f - pressProgress.value * 0.045f
                    clip = false
                }
                .clickable(
                    interactionSource = islandPress,
                    indication = null, enabled = visible && !expanded, onClick = onExpand
                )
                .pointerInput(visible, expanded, handleCollapseThreshold) {
                    if (visible && expanded) detectVerticalDragGestures(
                        onDragStart = { handleDragY = 0f },
                        onDragCancel = { handleDragY = 0f },
                        onDragEnd = {
                            if (handleDragY <= -handleCollapseThreshold) collapse()
                            handleDragY = 0f
                        },
                    ) { _, dragAmount -> handleDragY += dragAmount }
                }
        ) {
            TopAssistantSurface(backdrop, config, cardShape, solidShade = geometryProgress < 0.04f, modifier = Modifier.fillMaxSize(),
                glow = expanded && geometryProgress >= 0.04f) {
            Box(Modifier.fillMaxSize().clip(cardShape).drawBehind {
                if (pressProgress.value > 0f) drawRect(ComposeColor.White.copy(alpha = 0.16f * pressProgress.value))
            }) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fixedAssistantContentSize(collapsedWidth, collapsedHeight)
                        .padding(horizontal = 13.dp)
                        .graphicsLayer {
                            alpha = collapsedContentAlpha
                            scaleX = 1f - 0.04f * synchronizedProgress
                            scaleY = 1f - 0.04f * synchronizedProgress
                            compositingStrategy = if (contentMotionBlurPx > 0.01f) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                            renderEffect = platformMotionBlurRenderEffect(contentMotionBlurPx)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_school_import),
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = collapsedStatus,
                        color = foreground,
                        style = collapsedStatusStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier
                        .fixedAssistantContentSize(expandedWidth, expandedHeight)
                        .graphicsLayer {
                            alpha = expandedContentAlpha
                            translationY = (1f - expandedContentAlpha) * 6.dp.toPx()
                        }
                        .padding(
                            start = 18.dp,
                            top = guideContentTopPadding,
                            end = 18.dp,
                            bottom = 6.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedRectangle(12.dp))
                                .background(foreground.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_school_import),
                                contentDescription = null,
                                tint = foreground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = primaryActionLabel ?: adapter.school.name,
                                color = foreground,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (primaryActionLabel != null) adapter.school.name
                                    else "适配作者 · ${adapter.maintainer.ifBlank { "拾光社区" }}",
                                color = foreground.copy(alpha = 0.66f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (primaryActionLabel == null && adapter.description.isNotBlank()) {
                        Text(
                            text = adapter.description,
                            modifier = Modifier.fillMaxWidth(),
                            color = foreground.copy(alpha = 0.56f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(foreground.copy(alpha = 0.14f))
                    )
                    Text(
                        text = activeStatus
                            ?: guideText,
                        color = foreground.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    translationY = handleDragY.coerceIn(-10f, 8f) * 0.25f
                                }
                                .width(38.dp)
                                .height(4.dp)
                                .clip(Capsule())
                                .background(foreground.copy(alpha = 0.34f))
                        )
                    }
                }
            }
            }
        }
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
    webView: WebView?,
    onWebView: (WebView?) -> Unit,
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
    var addressText by remember(currentUrl) { mutableStateOf(currentUrl) }
    var loginEntryUrl by remember(adapter) { mutableStateOf(currentUrl.takeIf { eduOrigin(it) != null }.orEmpty()) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember(adapter) { mutableStateOf(initialDesktopMode) }
    var aiParsing by remember { mutableStateOf(false) }
    var originalScriptLoading by remember { mutableStateOf(false) }
    var originalDocumentVersion by remember { mutableIntStateOf(0) }
    val originalScriptRunning by bridge.running.collectAsState()
    var localAdapterChoices by remember(adapter) { mutableStateOf<List<EduAdapter>?>(null) }
    var popupWebView by remember(adapter) { mutableStateOf<WebView?>(null) }
    val webCompatDelegates = remember(adapter) { mutableMapOf<WebView, WebCompatDelegate>() }
    val netRecorderHandlers = remember(adapter) { mutableMapOf<WebView, ScriptHandler>() }
    val netLogs = remember(adapter) { mutableMapOf<WebView, EduNetLogStore>() }
    // 拾光脚本桥只在点导入时挂载。网络记录器和请求转发器按窗口隔离。
    val webRequestInterceptors = remember(adapter) { mutableMapOf<WebView, ShiguangWebRequestInterceptor>() }
    var webViewGeneration by remember(adapter) { mutableIntStateOf(0) }
    var rendererRestoreUrl by remember(adapter) { mutableStateOf<String?>(null) }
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
    val visibleWebView = rememberUpdatedState(popupWebView ?: webView)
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
        val completed = taskProgress?.takeIf {
            it.taskId.isNotBlank() && it.routeLabel == "AI教务导入" && it.finished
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
            onMessage("请输入教务系统网址")
            return
        }
        val target = popupWebView ?: webView
        netLogs[target]?.clear()
        onUrlChange(normalizedUrl)
        loginEntryUrl = normalizedUrl
        webCompatDelegates[target]?.loadInitialUrl(normalizedUrl) ?: target?.loadUrl(normalizedUrl)
    }

    fun installNetRecorder(target: WebView) {
        netLogs.getOrPut(target) {
            EduNetLogStore().also { target.addJavascriptInterface(EduNetNativeBridge(it), "_sleepdownNetBridge") }
        }
        if (netRecorderHandlers[target] == null &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        ) {
            runCatching {
                netRecorderHandlers[target] = WebViewCompat.addDocumentStartJavaScript(
                    target,
                    EduNetRecorderJs,
                    setOf("*")
                )
            }
        }
    }

    /**
     * 正式适配开始时准备 POST 转发能力。默认继续使用浏览器原生请求。
     */
    fun prepareOfficialAdapter(target: WebView) {
        if (webRequestInterceptors[target] != null) return
        val interceptor = ShiguangWebRequestInterceptor(webCompatDelegates.getValue(target).cookies)
        webRequestInterceptors[target] = interceptor
        target.installShiguangRuntime(bridge, interceptor)
    }

    fun runLocalAdapter(selected: EduAdapter) {
        if (originalScriptLoading || originalScriptRunning) return
        val target = popupWebView ?: webView ?: return
        val documentVersion = originalDocumentVersion
        originalScriptLoading = true
        onMessage("已找到本机适配「${selected.displayName}」，直接抓取，不消耗 AI 额度")
        scope.launch {
            try {
                val script = ShiguangWarehouse.resolveScript(context, selected)
                if (documentVersion != originalDocumentVersion || target !== (popupWebView ?: webView)) {
                    onMessage("页面已变化，请加载完成后重新导入")
                    return@launch
                }
                val token = java.util.UUID.randomUUID().toString()
                bridge.bindWebView(target)
                bridge.beginTask(state.config, state.periods, allowImportedBellTimes = true, executionToken = token)
                prepareOfficialAdapter(target)
                target.injectShiguangRuntime(desktopMode)
                target.evaluateJavascript(isolatedShiguangScript(script, token)) { started ->
                    if (started != "\"started\"") {
                        bridge.finishExecution()
                        onMessage("本机适配未能启动，请刷新教务页面后重试")
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                bridge.finishExecution()
                onMessage("本机适配加载失败，请更新适配资源或检查网络后重试")
            } finally { originalScriptLoading = false }
        }
    }

    fun runAiEduImport(bypassLocalMatch: Boolean = false) {
        val target = popupWebView ?: webView
        if (target == null) {
            onMessage("网页还没有加载完成")
            return
        }
        if (aiParsing || originalScriptLoading || originalScriptRunning) return
        val pageUrl = target.url.orEmpty()
        val pageOrigin = eduOrigin(pageUrl)
        if (pageOrigin == null) {
            onMessage("请打开教务课表页面后再开始分析")
            return
        }
        // This check precedes settings, capture, routing and every model request. Reload the
        // catalogue on each invocation so downloaded updates and newly saved scripts count.
        if (!bypassLocalMatch) {
            val localMatches = matchingLocalEduAdapters(pageUrl, ShiguangWarehouse.loadVisibleAdapters(context))
            if (localMatches.isNotEmpty()) {
                localAdapterChoices = localMatches
                return
            }
        }
        val settings = AiImportSettingsStore.loadForRuntime(context) ?: AiImportSettingsStore.load(context)
        aiParsing = true
        // 旧 WebView 不支持 document-start 时，在当前文档启动记录器。
        installNetRecorder(target)
        val networkLog = netLogs.getValue(target)
        val entry = eduWorkspaceEntryText(pageUrl, target.title.orEmpty(),
            networkLog.snapshot(pageOrigin).count { it.kind != "document" })
        target.evaluateJavascript(EduNetRecorderJs, null)
        AiEduImportProgressSession.clearActions()
        AiEduImportProgressSession.setPreviewDraft(null)
        val workspace = AiEduWorkspace(context, target, bridge, state.config, state.periods,
            entryUrl = loginEntryUrl.takeIf { it.isNotBlank() }, documentVersion = { originalDocumentVersion },
            networkLog = networkLog) {
            target === (popupWebView ?: webView)
        }
        val taskId = AiImportTaskManager.startCapturedPageImport(
            context = context, text = entry, screenshots = emptyList(), sourceName = "AI教务导入",
            warnings = emptyList(), settings = settings, scheduleConfig = state.config,
            initialProgress = AiEduImportProgress(routeLabel = "AI教务导入",
                steps = listOf("已连接当前教务网页"), pageText = entry, attachmentTitle = "教务网页",
                userPrompt = "检查当前教务，优先从真实接口获取完整学期课表"),
            eduWorkspace = workspace
        )
        onMessage("AI 正在检查当前网页与取课接口…")
        context.openRegisteredActivity(TransitionRouteId.ImportToAiProgress,
            Intent(context, AiEduImportProgressActivity::class.java).putExtra(AiImportTaskManager.EXTRA_TASK_ID, taskId))
    }

    fun runOriginalImportScript() {
        if (originalScriptLoading || originalScriptRunning) return
        val target = popupWebView ?: webView
        if (target == null) {
            onMessage("网页还没有加载完成")
            return
        }
        originalScriptLoading = true
        val documentVersion = originalDocumentVersion
        onMessage("正在加载教务导入脚本…")
        target.evaluateJavascript(AiEduPageExtractScript) { encoded ->
            runCatching { inspectEduPageCapture(decodeAiEduPageSnapshot(encoded)) }
                .getOrNull()
                ?.let { onMessage("${it.message}；仍将尝试执行原有拾光导入脚本。") }
        }
        scope.launch {
            try { runCatching { ShiguangWarehouse.resolveScript(context, adapter) }
                .onSuccess { script ->
                    if (documentVersion != originalDocumentVersion || target !== (popupWebView ?: webView)) {
                        onMessage("页面已变化，请加载完成后重新点击导入")
                        return@onSuccess
                    }
                    val token = java.util.UUID.randomUUID().toString()
                    bridge.bindWebView(target)
                    bridge.beginTask(
                        state.config,
                        state.periods,
                        mergeOverlappingTimeSlots = adapter.school.id == "GLOBAL_TOOLS" &&
                            adapter.adapterId.equals("WakeUp", ignoreCase = true),
                        allowImportedBellTimes = adapter.school.id != "GLOBAL_TOOLS",
                        executionToken = token
                    )
                    prepareOfficialAdapter(target)
                    target.injectShiguangRuntime(desktopMode)
                    onMessage("正在执行拾光官方适配器")
                    target.evaluateJavascript(isolatedShiguangScript(script, token)) { started ->
                        if (started != "\"started\"") {
                            bridge.finishExecution()
                            onMessage("网页与 App 的连接不可用，请刷新页面后重新导入")
                        }
                    }
                }
                .onFailure {
                    bridge.finishExecution()
                    onMessage("教务导入失败：${it.message ?: "无法加载或执行该学校的导入脚本"}")
                }
            } finally { originalScriptLoading = false }
        }
    }

    fun updateNavigationState(target: WebView?) {
        canGoBack = target?.canGoBack() == true
        canGoForward = target?.canGoForward() == true
    }

    fun releaseWebCompat(target: WebView, rendererGone: Boolean = false) {
        AiEduBrowserSessions.release(target)
        netRecorderHandlers.remove(target)?.let { handler ->
            runCatching { handler.remove() }
        }
        netLogs.remove(target)?.clear()
        webRequestInterceptors.remove(target)?.close()
        runCatching { target.uninstallShiguangRuntime() }
        runCatching { target.removeJavascriptInterface("_sleepdownNetBridge") }
        webCompatDelegates.remove(target)?.dispose(rendererGone)
    }

    fun closePopupWebView() {
        popupWebView?.let { popup ->
            releaseWebCompat(popup)
            popup.uninstallShiguangRuntime()
            (popup.parent as? ViewGroup)?.removeView(popup)
            popup.releaseSleepDownWebView(clearResourceCache = false)
        }
        popupWebView = null
        webView?.let { primary ->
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
            onMessage("无法识别此页面请求的外部链接")
            return true
        }
        val safeIntent = intent.apply {
            component = null
            selector = null
        }
        if (safeIntent.resolveActivity(context.packageManager) == null) {
            onMessage("未找到可处理 ${scheme.ifBlank { "此" }} 链接的应用")
            return true
        }
        context.startActivity(safeIntent)
        return true
    }

    fun configureEduWebView(target: WebView, isPopup: Boolean) {
        val cookies = target.eduImportCookieManager(standaloneImport, browserProfileName)
        target.apply webView@ {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            // Keep Nexio's normal window renderer. The Compose sampling boundary below isolates
            // Chromium from repeated backdrop replay without forcing a second WebView layer.
            setLayerType(android.view.View.LAYER_TYPE_NONE, null)
            val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
            var downX = 0f
            var downY = 0f
            var watchSwipe = false
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        webCompatDelegates[this]?.onUserInteraction()
                        downX = event.x
                        downY = event.y
                        watchSwipe = true
                    }
                    MotionEvent.ACTION_MOVE -> if (watchSwipe) {
                        val dy = kotlin.math.abs(event.y - downY)
                        if (dy > touchSlop && dy > kotlin.math.abs(event.x - downX)) {
                            importGuideExpanded = false
                            dockHistoryExpanded = false
                            watchSwipe = false
                        }
                    }
                    MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> watchSwipe = false
                }
                false
            }
            setOnScrollChangeListener { _, _, _, _, _ -> scheduleWebTopEdgeSample() }
            addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                    scheduleWebTopEdgeSample()
                }
            }
            settings.databaseEnabled = true
            val nativeRequestedWithStripped = configureEduImportSecurity()
            enableSystemCredentialAutofill()
            settings.javaScriptCanOpenWindowsAutomatically = true
            // Keep target="_blank" and window.open inside the active WebView (matching Nexio) so
            // multi-hop CAS / OAuth portals never lose context or block nested popups.
            settings.setSupportMultipleWindows(false)
            // Match Shiguang: legacy HTTPS teaching pages may load their JS loader over HTTP.
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            isHorizontalScrollBarEnabled = true
            isVerticalScrollBarEnabled = true
            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS
            val compatDelegate = WebCompatDelegate(
                webView = this,
                cookies = cookies,
                desktop = desktopMode,
                onMessage = onMessage,
                nativeRequestedWithStripped = nativeRequestedWithStripped
            )
            Log.i(
                "EduNav",
                "config isPopup=$isPopup desktop=$desktopMode nativeStripped=$nativeRequestedWithStripped ai=${adapter.isAiEduImportTool()}"
            )
            webCompatDelegates[this] = compatDelegate
            cookies.apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(this@webView, true)
            }
            if (primaryAction == null) {
                installNetRecorder(this)
                // WebView exposes native interfaces on the next document. Only an active
                // adapter run installs the JS facade and has a valid execution token.
                installShiguangRuntime(bridge)
            }
            webViewClient = object : WebViewClient() {
                private var mainFrameFailed: Boolean = false

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    val uri = url?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: return false
                    return handleExternalNavigation(uri)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                    val reqUrl = request.url.toString()
                    Log.i(
                        "EduNav",
                        "override ${eduWebLogUrl(reqUrl)} redirect=${request.isRedirect} gesture=${request.hasGesture()} main=${request.isForMainFrame} cookies=[${eduWebCookieNamesSummary(cookies, reqUrl)}]"
                    )
                    return handleExternalNavigation(request.url)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    mainFrameFailed = false
                    Log.i("EduNav", "start ${eduWebLogUrl(url)}")
                    compatDelegate.onPageStarted()
                    if (view != null && aiParsing && netRecorderHandlers[view] == null) {
                        view.evaluateJavascript(EduNetRecorderJs, null)
                    }
                    val visiblePage = if (isPopup) popupWebView === view else popupWebView == null
                    if (visiblePage) {
                        originalDocumentVersion += 1
                        if (!url.isNullOrBlank() && normalizeEduUrl(url).isNotBlank()) {
                            addressText = url
                            onUrlChange(url)
                        }
                        if (bridge.running.value) {
                            bridge.finishExecution()
                            onMessage("页面已跳转，请加载完成后重新导入")
                        } else {
                            onMessage("")
                        }
                    }
                    if (visiblePage) updateNavigationState(view)
                    if (visiblePage && view != null) currentPrimaryAction?.onPageStarted?.invoke(view, url)
                    super.onPageStarted(view, url, favicon)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val authErrTitle = !EduLoginHistoryStore.shouldRememberPage(url.orEmpty(), view?.title)
                    Log.i(
                        "EduNav",
                        "finish ${eduWebLogUrl(url)} authErrTitle=$authErrTitle cookies=[${eduWebCookieNamesSummary(cookies, url)}]"
                    )
                    compatDelegate.onPageFinished(url)
                    scheduleWebTopEdgeSample()
                    val visiblePage = if (isPopup) popupWebView === view else popupWebView == null
                    if (visiblePage) updateNavigationState(view)
                    val pageUri = runCatching { Uri.parse(url) }.getOrNull()
                    if (
                        visiblePage &&
                        !importGuideVisible &&
                        pageUri?.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
                        !pageUri?.host.isNullOrBlank()
                    ) {
                        importGuideVisible = true
                        importGuideExpanded = true
                    }
                    if (visiblePage && !url.isNullOrBlank()) {
                        addressText = url
                        onUrlChange(url)
                        if (!mainFrameFailed) {
                            EduLoginHistoryStore.remember(
                                context,
                                adapter,
                                url,
                                view?.title
                            )
                            loginHistory = EduLoginHistoryStore.load(context)
                        }
                        cookies.flush()
                    }
                    if (visiblePage && view != null) currentPrimaryAction?.onPageFinished?.invoke(view, url)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    scheduleWebTopEdgeSample()
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    val visiblePage = if (isPopup) popupWebView === view else popupWebView == null
                    // Token-based portals can leave their login route without reloading the document.
                    if (visiblePage && view?.progress == 100) {
                        currentPrimaryAction?.onPageFinished?.invoke(view, url)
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
                    return request?.let { webRequestInterceptors[view]?.intercept(it) }
                        ?: request?.let(compatDelegate::intercept)
                        ?: super.shouldInterceptRequest(view, request)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        mainFrameFailed = true
                        onMessage("页面加载失败：${error?.description ?: "网络连接异常"}")
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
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
                            onMessage("页面返回 HTTP ${code ?: "错误"}")
                        }
                    }
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    // University intranets/portals often lack complete intermediate CA chains.
                    Log.w(
                        "EduWebView",
                        "Proceeding past SSL error=${error?.primaryError} host=${eduWebOrigin(error?.url)}"
                    )
                    handler?.proceed()
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    originalDocumentVersion += 1
                    bridge.finishExecution()
                    val currentWebUrl = view?.url?.takeIf { it.isNotBlank() }
                    val restoreUrl = if (currentWebUrl != null && !eduWebHasOneTimeToken(currentWebUrl)) {
                        currentWebUrl
                    } else {
                        loginEntryUrl.takeIf { it.isNotBlank() && !eduWebHasOneTimeToken(it) }
                            ?: addressText.takeIf { it.isNotBlank() && !eduWebHasOneTimeToken(it) }
                            ?: currentUrl
                    }
                    view?.let { releaseWebCompat(it, rendererGone = true) }
                    view?.uninstallShiguangRuntime()
                    (view?.parent as? ViewGroup)?.removeView(view)
                    view?.destroy()
                    popupWebView?.takeIf { it !== view }?.let { popup ->
                        releaseWebCompat(popup)
                        popup.uninstallShiguangRuntime()
                        (popup.parent as? ViewGroup)?.removeView(popup)
                        popup.destroy()
                    }
                    popupWebView = null
                    if (isPopup) {
                        webView?.let { primary ->
                            releaseWebCompat(primary)
                            primary.uninstallShiguangRuntime()
                            (primary.parent as? ViewGroup)?.removeView(primary)
                            primary.destroy()
                        }
                    }
                    onWebView(null)
                    bridge.bindWebView(null)
                    rendererRestoreUrl = restoreUrl
                    webViewGeneration += 1
                    onMessage(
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
                    if (isPopup) return false
                    val message = resultMsg ?: return false
                    val transport = message.obj as? WebView.WebViewTransport ?: return false
                    closePopupWebView()
                    val child = WebView(context)
                    configureEduWebView(child, isPopup = true)
                    popupWebView = child
                    transport.webView = child
                    message.sendToTarget()
                    return true
                }

                override fun onCloseWindow(window: WebView?) {
                    if (window === popupWebView) closePopupWebView()
                }
            }
            enableSleepDownDownloads(cookies)
        }
    }

    fun createEduWebView(context: Context): WebView {
        return WebView(context).apply {
            configureEduWebView(this, isPopup = false)
            onWebView(this)
            bridge.bindWebView(this)
            updateNavigationState(this)
            val initialUrl = rendererRestoreUrl ?: normalizedUrl
            if (initialUrl.isNotBlank()) webCompatDelegates[this]?.loadInitialUrl(initialUrl)
        }
    }

    BackHandler(enabled = popupWebView != null) {
        closePopupWebView()
    }
    DisposableEffect(Unit) {
        onDispose {
            webCompatDelegates.values.forEach { it.dispose() }
            webCompatDelegates.clear()
            popupWebView?.let { popup ->
                AiEduBrowserSessions.release(popup)
                popup.uninstallShiguangRuntime()
                (popup.parent as? ViewGroup)?.removeView(popup)
                popup.releaseSleepDownWebView(clearResourceCache = false)
            }
            popupWebView = null
        }
    }

    val guideStatusText = if (primaryAction != null) message else eduImportIslandStatus(message)
    LaunchedEffect(importGuideVisible, guideStatusText) {
        if (importGuideVisible && !guideStatusText.isNullOrBlank()) {
            importGuideExpanded = true
        }
    }
    val floatingOverlayHost = LocalDetailActivityFloatingOverlayHost.current
    val currentGuideVisible = rememberUpdatedState(importGuideVisible)
    val currentGuideExpanded = rememberUpdatedState(importGuideExpanded)
    val currentGuideStatus = rememberUpdatedState(guideStatusText)
    val currentGuideText = rememberUpdatedState(primaryAction?.guide ?: "登录后进入课程表页面，点击底部导入并核对预览。")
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
            key(webViewGeneration) {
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
                        releaseWebCompat(released)
                        if (released === webView) {
                            onWebView(null)
                            bridge.bindWebView(null)
                        }
                        released.uninstallShiguangRuntime()
                        released.releaseSleepDownWebView()
                    }
                )
            }
            popupWebView?.let { popup ->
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
                            releaseWebCompat(released)
                            if (released === popupWebView) {
                                popupWebView = null
                                released.uninstallShiguangRuntime()
                                released.releaseSleepDownWebView(clearResourceCache = false)
                            }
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
                    val target = popupWebView ?: webView
                    target?.goBack()
                    updateNavigationState(target)
                },
                onForward = {
                    val target = popupWebView ?: webView
                    target?.goForward()
                    updateNavigationState(target)
                },
                originalImportAvailable = !adapter.isAiEduImportTool(),
                primaryActionLabel = if (primaryActionRunning) "正在读取…" else primaryAction?.label,
                primaryActionEnabled = !primaryActionRunning && primaryAction?.enabled != false,
                onPrimaryAction = primaryAction?.let { action ->
                    {
                        val target = popupWebView ?: webView
                        if (target != null && !primaryActionRunning && action.enabled) {
                            primaryActionRunning = true
                            onMessage(action.progressMessage)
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
                aiImportRunning = aiParsing,
                originalImportRunning = originalScriptLoading || originalScriptRunning,
                onOriginalImport = { runOriginalImportScript() },
                onAiImport = {
                    backgroundPermissionGate.continueWithPermissionTip {
                        runAiEduImport()
                    }
                },
                desktopMode = desktopMode,
                onRefresh = {
                    (popupWebView ?: webView)?.reload()
                    onMessage("已刷新页面")
                },
                onToggleDesktopMode = {
                    desktopMode = !desktopMode
                    webCompatDelegates.values.toList().forEach { it.setDesktopMode(desktopMode) }
                },
                historyEntries = dockHistoryEntries,
                historyExpanded = dockHistoryExpanded,
                onHistoryExpandedChange = { dockHistoryExpanded = it },
                onHistorySelected = { entry ->
                    val target = popupWebView ?: webView
                    netLogs[target]?.clear()
                    loginEntryUrl = entry.url
                    addressText = entry.url
                    onUrlChange(entry.url)
                    dockHistoryExpanded = false
                    webCompatDelegates[target]?.loadInitialUrl(entry.url) ?: target?.loadUrl(entry.url)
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
        backdrop = buttonBackdrop,
        config = state.config
    )
    localAdapterChoices?.let { choices ->
        LiquidAlertDialog(
            title = "发现可用教务适配",
            message = "本机已有 ${choices.size} 个匹配当前教务的适配，可直接抓取且不消耗 AI 额度。",
            actions = listOf(
                LiquidAlertAction(label = "取消", style = LiquidAlertActionStyle.Cancel,
                    onClick = { localAdapterChoices = null }),
                LiquidAlertAction(label = "改用 AI 导入", style = LiquidAlertActionStyle.Secondary,
                    onClick = {
                        localAdapterChoices = null
                        runAiEduImport(bypassLocalMatch = true)
                    })
            ),
            config = state.config,
            onDismissRequest = { localAdapterChoices = null },
            messageContent = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    choices.forEach { selected ->
                        val sourceLabel = when {
                            selected.isSelfUseAdapter() -> "本地 · 我的适配"
                            selected.isAiDockAdapter() -> "AI 生成适配" +
                                selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                            else -> "拾光适配资源" +
                                selected.maintainer.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
                        }
                        LiquidDialogChoiceCard(
                            title = selected.displayName,
                            selected = false,
                            config = state.config,
                            badgeText = if (selected.isAiDockAdapter()) "AI 生成" else null,
                            description = sourceLabel,
                            onClick = { localAdapterChoices = null; runLocalAdapter(selected) }
                        )
                    }
                }
            },
            scrollableMessageContent = true
        )
    }
}

private fun eduWebCookieNamesSummary(cookies: CookieManager, url: String?): String {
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
