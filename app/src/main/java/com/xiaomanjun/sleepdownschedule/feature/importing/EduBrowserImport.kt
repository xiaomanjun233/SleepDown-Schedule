package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.content.Intent
import android.webkit.WebView
import com.xiaomanjun.sleepdownschedule.AiEduImportProgressActivity
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.injectShiguangRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.isolatedShiguangScript
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduNetRecorderJs
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduOrigin
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Capture on the UI thread. A reload can change the document without changing its URL. */
internal data class EduImportPage(
    val target: WebView,
    val window: EduBrowserWindows.Window,
    val documentVersion: Int,
    val url: String
)

internal class EduAdapterChoices(val page: EduImportPage, val adapters: List<EduAdapter>)

/** A stale lookup is distinct from an empty catalogue, which would start a model request. */
internal suspend fun findPageAdapters(
    url: String,
    load: () -> List<EduAdapter>,
    isCurrent: () -> Boolean
): List<EduAdapter>? {
    val matches = withContext(Dispatchers.IO) { matchingLocalEduAdapters(url, load()) }
    return matches.takeIf { isCurrent() }
}

internal suspend fun EduImportPage.runAdapterScript(
    context: Context,
    selected: EduAdapter,
    local: Boolean,
    state: AppState,
    bridge: ShiguangBridgeHost,
    desktopMode: Boolean,
    isCurrent: () -> Boolean,
    onMessage: (String) -> Unit
) {
    if (local) {
        onMessage("已找到本机适配「${selected.displayName}」，直接抓取，不消耗 AI 额度")
    } else {
        onMessage("正在加载教务导入脚本…")
        target.inspectEduSchedulePage { issue ->
            if (isCurrent()) onMessage("$issue；仍将尝试执行原有拾光导入脚本。")
        }
    }
    var startedTask = false
    try {
        val script = ShiguangWarehouse.resolveScript(context, selected)
        if (!isCurrent() || bridge.running.value) return
        val token = java.util.UUID.randomUUID().toString()
        val globalTool = !local && selected.school.id == "GLOBAL_TOOLS"
        bridge.bindWebView(target)
        bridge.beginTask(
            state.config, state.periods,
            mergeOverlappingTimeSlots = globalTool && selected.adapterId.equals("WakeUp", ignoreCase = true),
            allowImportedBellTimes = !globalTool,
            executionToken = token
        )
        startedTask = true
        window.prepareAdapter(bridge)
        target.injectShiguangRuntime(desktopMode)
        if (!local) onMessage("正在执行拾光官方适配器")
        // The bridge checks the task generation and bound window before dispatching the callback.
        check(bridge.evaluateJavascript(isolatedShiguangScript(script, token)) { started ->
            if (started != "\"started\"") {
                bridge.finishExecution()
                onMessage(if (local) "本机适配未能启动，请刷新教务页面后重试"
                    else "网页与 App 的连接不可用，请刷新页面后重新导入")
            }
        })
    } catch (cancelled: CancellationException) {
        if (startedTask) bridge.finishExecution()
        throw cancelled
    } catch (error: Exception) {
        if (startedTask) bridge.finishExecution()
        onMessage(if (local) "本机适配加载失败，请更新适配资源或检查网络后重试"
            else "教务导入失败：${error.message ?: "无法加载或执行该学校的导入脚本"}")
    }
}

internal fun EduImportPage.startAiImport(
    context: Context,
    state: AppState,
    bridge: ShiguangBridgeHost,
    loginEntryUrl: String,
    currentDocumentVersion: () -> Int,
    stillVisible: () -> Boolean,
    onMessage: (String) -> Unit
) {
    val pageOrigin = requireNotNull(eduOrigin(url))
    val settings = AiImportSettingsStore.loadForRuntime(context) ?: AiImportSettingsStore.load(context)
    // 旧 WebView 不支持 document-start 时，在当前文档启动记录器。
    val networkLog = window.installRecorder()
    val entry = eduWorkspaceEntryText(url, target.title.orEmpty(),
        networkLog.snapshot(pageOrigin).count { it.kind != "document" })
    target.evaluateJavascript(EduNetRecorderJs, null)
    AiEduImportProgressSession.clearActions()
    AiEduImportProgressSession.setPreviewDraft(null)
    val workspace = AiEduWorkspace(context, target, bridge, state.config, state.periods,
        entryUrl = loginEntryUrl.takeIf { it.isNotBlank() }, documentVersion = currentDocumentVersion,
        networkLog = networkLog, stillCurrent = stillVisible)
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
