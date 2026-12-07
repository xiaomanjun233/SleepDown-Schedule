package com.xiaomanjun.sleepdownschedule.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.CourseScheduleApp
import com.xiaomanjun.sleepdownschedule.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.ImportDraft
import com.xiaomanjun.sleepdownschedule.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModelFactory
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidDialogChoiceCard
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.course.editor.MissingCourseScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.ConfirmScheduleScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.EduImportActivityScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.PendingImportSetupStore
import com.xiaomanjun.sleepdownschedule.feature.importing.eduAdapterFromIntentKey
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSource
import com.xiaomanjun.sleepdownschedule.feature.importing.isGeneralEduTool
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerLogin
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerLoginScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerReconnectBindingExtra
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerRefreshTargetExtra
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.fetchXiqueerTimetable
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshFrequency
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.XiqueerRefreshBinding
import com.xiaomanjun.sleepdownschedule.feature.settings.title
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalLegacyProgressiveBlur
import com.xiaomanjun.sleepdownschedule.transition.legacy.returnToScheduleHome

private data class ImportedXiqueer(
    val binding: XiqueerRefreshBinding,
    val scheduleId: Int,
    val previousBinding: String?,
    val replacing: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
open class EduImportActivityHost : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val app = application as CourseScheduleApp
            val viewModel: ScheduleViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = ScheduleViewModelFactory(app, app.repository)
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            val adapter = remember { eduAdapterFromIntentKey(intent.getStringExtra(EduAdapterExtra)) }
            val isXiqueer = adapter?.source == EduAdapterSource.XIQUEER
            val xiqueerRefreshTarget = remember {
                intent.getIntExtra(XiqueerRefreshTargetExtra, 0).takeIf { isXiqueer && it > 0 }
            }
            val previousConnection = remember(isXiqueer) { if (isXiqueer) AutoRefreshScheduleStore.load(app) else null }
            val reconnectBinding = remember {
                intent.getStringExtra(XiqueerReconnectBindingExtra)
            }
            val previousXiqueer = previousConnection?.takeIf { it.bindingId == reconnectBinding }?.xiqueer
            var xiqueerLogin by remember { mutableStateOf<XiqueerLogin?>(null) }
            var xiqueerBinding by remember { mutableStateOf<XiqueerRefreshBinding?>(null) }
            var importedXiqueer by remember { mutableStateOf<ImportedXiqueer?>(null) }
            var xiqueerFrequency by remember { mutableStateOf(0) }
            var xiqueerConnecting by remember { mutableStateOf(false) }
            var xiqueerConnectionError by remember { mutableStateOf<String?>(null) }
            val refreshRequest = remember {
                intent.getBooleanExtra(AutoRefreshWebSession.RestoreSessionExtra, false)
            }
            val retainedSession = remember(adapter) {
                if (adapter != null && refreshRequest) {
                    AutoRefreshScheduleStore.load(app)?.takeIf {
                        val binding = intent.getStringExtra(AutoRefreshWebSession.BindingExtra)
                        it.bindingId != null && it.adapterId == adapter.adapterId &&
                            (if (binding != null) it.bindingId == binding else it.schoolId == adapter.school.id)
                    }
                } else null
            }
            val browserAdapter = remember(adapter, retainedSession) {
                adapter?.copy(importUrl = retainedSession?.authenticatedUrl ?: adapter.importUrl)
            }
            var pendingDraft by remember { mutableStateOf<ImportDraft?>(null) }
            var submitting by remember { mutableStateOf(false) }
            var saveError by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()
            val eduWebContentBackdrop = rememberGlassLayerBackdrop(
                domain = GlassBackdropDomain.Content,
                providerId = "edu-import-web-content"
            )
            val webToolbarColor = remember(browserAdapter) { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }
            CourseScheduleTheme(config = state.config) {
                if (pendingDraft == null) {
                    CompositionLocalProvider(LocalLegacyProgressiveBlur provides true) {
                    DetailActivityScaffold(
                        title = adapter?.school?.name ?: "教务导入",
                        config = state.config,
                        onBack = { finish() },
                        isolateContentFromBackdrop = !isXiqueer,
                        compactTopBar = true,
                        centerCompactTitle = true,
                        compactTitleMatchesSettings = true,
                        preserveStatusBarSpace = true,
                        topBarBackdropOverride = eduWebContentBackdrop.takeUnless { isXiqueer },
                        topBarBackgroundColor = webToolbarColor.takeUnless { isXiqueer }
                    ) { backdrop ->
                        if (adapter == null || (refreshRequest && retainedSession == null)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = detailContentTopPadding())
                            ) {
                                MissingCourseScreen(onBack = { finish() })
                            }
                        } else if (isXiqueer) {
                            XiqueerLoginScreen(
                                config = state.config,
                                backdrop = backdrop,
                                login = xiqueerLogin,
                                previousSchool = previousXiqueer?.session?.school,
                                previousTerm = previousXiqueer?.term,
                                connecting = xiqueerRefreshTarget != null,
                                onLoginChange = { xiqueerLogin = it },
                                onFetch = { session, term, progress ->
                                    val targetId = xiqueerRefreshTarget
                                    check(reconnectBinding == null || previousXiqueer != null) {
                                        "教务连接已改变，请返回自动刷新设置重新打开"
                                    }
                                    val target = if (targetId == null) state else app.repository.scheduleSnapshot(targetId)
                                    val draft = fetchXiqueerTimetable(session, term, target, progress)
                                    val binding = XiqueerRefreshBinding(session, term)
                                    if (targetId == null) {
                                        xiqueerBinding = binding
                                        saveError = null
                                        pendingDraft = draft
                                    } else {
                                        val result = AutoRefreshScheduleCoordinator.connectXiqueer(
                                            app, binding, targetId, previousConnection?.bindingId
                                        )
                                        check(result.success) { result.message }
                                        setResult(RESULT_OK)
                                        finish()
                                    }
                                }
                            )
                        } else {
                            EduImportActivityScreen(
                                state = state,
                                adapter = checkNotNull(browserAdapter),
                                backdrop = backdrop,
                                webContentBackdrop = eduWebContentBackdrop,
                                webToolbarColor = webToolbarColor,
                                useDetailTopPadding = true,
                                standaloneImport = !refreshRequest,
                                browserProfileName = retainedSession?.browserProfileName,
                                initialUrl = retainedSession?.authenticatedUrl,
                                initialDesktopMode = retainedSession?.desktopMode ?: false,
                                onParsed = { draft ->
                                    if (!refreshRequest) {
                                        saveError = null
                                        pendingDraft = draft
                                    } else if (!submitting && retainedSession != null) {
                                        submitting = true
                                        scope.launch {
                                            try {
                                                val result = AutoRefreshScheduleCoordinator.reviewBrowserRefresh(app, retainedSession, draft)
                                                android.widget.Toast.makeText(app, result, android.widget.Toast.LENGTH_SHORT).show()
                                                returnToScheduleHome()
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (error: Exception) {
                                                android.widget.Toast.makeText(app, error.message ?: "课表比较失败，请重试",
                                                    android.widget.Toast.LENGTH_LONG).show()
                                            } finally {
                                                submitting = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                    }
                } else {
                    val previewDraft = checkNotNull(pendingDraft)
                    androidx.activity.compose.BackHandler {
                        if (!submitting) pendingDraft = null
                    }
                    DetailActivityScaffold(
                        title = "导入预览",
                        config = state.config,
                        onBack = { if (!submitting) pendingDraft = null },
                        isolateContentFromBackdrop = true,
                        compactTopBar = true,
                        centerCompactTitle = true,
                        compactTitleMatchesSettings = true,
                        preserveStatusBarSpace = true
                    ) { backdrop ->
                    if (adapter == null) {
                        MissingCourseScreen(onBack = { finish() })
                    } else {
                        Box(modifier = Modifier.padding(top = detailContentTopPadding())) {
                            ConfirmScheduleScreen(
                                draft = previewDraft,
                                submitting = submitting,
                                errorMessage = saveError,
                                warning = if (adapter.isGeneralEduTool() && !isXiqueer) "可能部分节次信息会有误，请自行检查修改。" else null,
                                backdrop = backdrop,
                                onCancel = { if (!submitting) pendingDraft = null },
                                onConfirm = { createNewSchedule ->
                                    if (submitting) return@ConfirmScheduleScreen
                                    submitting = true
                                    saveError = null
                                    viewModel.importDraft(previewDraft, createNewSchedule,
                                        historySource = adapter.school.name, onFailure = {
                                        submitting = false
                                        saveError = it.message ?: "保存失败，请重试"
                                    }) { scheduleId ->
                                        PendingImportSetupStore.put(this@EduImportActivityHost, scheduleId)
                                        val binding = xiqueerBinding
                                        if (binding == null) returnToScheduleHome()
                                        else {
                                            val previous = AutoRefreshScheduleStore.load(app)
                                            importedXiqueer = ImportedXiqueer(binding, scheduleId, previous?.bindingId, previous != null)
                                        }
                                    }
                                }
                            )
                        }
                    }
                    }
                }
                importedXiqueer?.let { imported ->
                    val binding = imported.binding
                    val foreground = sleepDownPanelForegroundColor(state.config)
                    LiquidAlertDialog(
                        title = "为此课表设置自动刷新",
                        message = "",
                        actions = listOf(
                            LiquidAlertAction("暂不设置", LiquidAlertActionStyle.Cancel, enabled = !xiqueerConnecting) {
                                importedXiqueer = null
                                returnToScheduleHome()
                            },
                            LiquidAlertAction(if (xiqueerConnecting) "正在连接…" else "连接",
                                LiquidAlertActionStyle.Primary, enabled = !xiqueerConnecting, dismissOnClick = false) {
                                xiqueerConnecting = true
                                xiqueerConnectionError = null
                                scope.launch {
                                    try {
                                        val result = AutoRefreshScheduleCoordinator.connectXiqueer(
                                            app, binding, imported.scheduleId, imported.previousBinding, xiqueerFrequency
                                        )
                                        if (!result.success) {
                                            xiqueerConnectionError = result.message
                                        } else if (importedXiqueer != null) {
                                            importedXiqueer = null
                                            returnToScheduleHome()
                                        }
                                    } finally {
                                        xiqueerConnecting = false
                                    }
                                }
                            }
                        ),
                        config = state.config,
                        onDismissRequest = {
                            importedXiqueer = null
                            returnToScheduleHome()
                        },
                        scrollableMessageContent = true,
                        messageContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${binding.session.school.name} · ${binding.term.name}", color = foreground)
                                if (imported.replacing) Text("连接后，现有教务绑定将切换到这张课表。", color = foreground)
                                Text("检查频率", color = foreground, style = MaterialTheme.typography.labelLarge)
                                AutoRefreshFrequency.options.forEachIndexed { index, label ->
                                    LiquidDialogChoiceCard(
                                        title = label,
                                        selected = xiqueerFrequency == index,
                                        config = state.config,
                                        onClick = { if (!xiqueerConnecting) xiqueerFrequency = index }
                                    )
                                }
                                xiqueerConnectionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    )
                }
            }
        }
    }
}
