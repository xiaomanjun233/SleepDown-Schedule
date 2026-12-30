package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.content.Intent
import android.webkit.WebView
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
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
        onMessage(context.getString(R.string.import_adapter_running_local, selected.displayName))
    } else {
        onMessage(context.getString(R.string.import_adapter_loading_script))
        target.inspectEduSchedulePage { issue ->
            if (isCurrent()) onMessage(context.getString(R.string.import_adapter_issue_fallback, issue))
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
        if (!local) onMessage(context.getString(R.string.import_adapter_running_shiguang))
        // The bridge checks the task generation and bound window before dispatching the callback.
        check(bridge.evaluateJavascript(isolatedShiguangScript(script, token)) { started ->
            if (started != "\"started\"") {
                bridge.finishExecution()
                onMessage(
                    if (local) context.getString(R.string.import_adapter_local_start_failed)
                    else context.getString(R.string.import_adapter_bridge_unavailable)
                )
            }
        })
    } catch (cancelled: CancellationException) {
        if (startedTask) bridge.finishExecution()
        throw cancelled
    } catch (error: Exception) {
        if (startedTask) bridge.finishExecution()
        onMessage(
            if (local) context.getString(R.string.import_adapter_local_load_failed)
            else context.getString(
                R.string.import_adapter_failed_with_reason,
                error.message ?: context.getString(R.string.import_adapter_load_failed_fallback)
            )
        )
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
    val workspace = AiEduWorkspace(context, target, bridge, state.config, state.periods,
        entryUrl = loginEntryUrl.takeIf { it.isNotBlank() }, documentVersion = currentDocumentVersion,
        networkLog = networkLog, stillCurrent = stillVisible)
    val routeLabel = context.getString(R.string.import_section_ai_edu)
    val taskId = AiImportTaskManager.startCapturedPageImport(
        context = context, text = entry, screenshots = emptyList(), sourceName = routeLabel,
        warnings = emptyList(), settings = settings, scheduleConfig = state.config,
        initialProgress = AiEduImportProgress(routeLabel = routeLabel,
            steps = listOf(context.getString(R.string.import_ai_connected_step)), pageText = entry,
            attachmentTitle = context.getString(R.string.import_ai_edu_page),
            userPrompt = "检查当前教务，优先从真实接口获取完整学期课表"),
        eduWorkspace = workspace
    )
    onMessage(context.getString(R.string.import_ai_checking_page))
    context.openRegisteredActivity(TransitionRouteId.ImportToAiProgress,
        AppComponentNames.intentFor(context, AppComponentNames.AiEduImportProgressActivity).putExtra(AiImportTaskManager.EXTRA_TASK_ID, taskId))
}
