package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidPanel
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.softBlurEnter
import com.xiaomanjun.sleepdownschedule.core.ui.layout.floatingInputPadding
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.text.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentInputCapsules
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMarkdownText
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.conversation.followConversationBottom
import com.xiaomanjun.sleepdownschedule.feature.conversation.scrollToConversationEnd
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgress
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportPhase
import com.xiaomanjun.sleepdownschedule.feature.importing.phase
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgressSession
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduScriptUploader
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportHistoryEntry
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportHistoryStore
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportTaskManager
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSaveProposals
import com.xiaomanjun.sleepdownschedule.feature.importing.EduScriptSaveDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.EduVerifiedScripts
import com.xiaomanjun.sleepdownschedule.feature.importing.draftToPayload
import com.xiaomanjun.sleepdownschedule.feature.importing.ensureImportCheckpoint
import com.xiaomanjun.sleepdownschedule.feature.importing.parseCheckpointDraft
import com.xiaomanjun.sleepdownschedule.feature.importing.history.*
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.captureGlassWindowRegion
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.attachOpeningSourceSnapshotHandoff
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import com.xiaomanjun.sleepdownschedule.ui.chrome.TopGlassIconButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.MiuixPopupHost
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportBatchBytes
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.rememberAiRuntimePickerState

open class AiEduImportProgressActivityHost : ComponentActivity() {
    private var displayedTaskId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        val app = application.scheduleData
        displayedTaskId = intent.getStringExtra(AiImportTaskManager.EXTRA_TASK_ID)
        AiImportForegroundService.clearCompletion(this, displayedTaskId)
        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle(AppState())
            val activeProgress by AiEduImportProgressSession.progress.collectAsStateWithLifecycle()
            val recoveredEntry by produceState<AiImportHistoryEntry?>(null, displayedTaskId, activeProgress?.taskId) {
                value = if (!displayedTaskId.isNullOrBlank() && activeProgress?.taskId != displayedTaskId) {
                    withContext(Dispatchers.IO) {
                        AiImportHistoryStore.load(this@AiEduImportProgressActivityHost)
                            .firstOrNull { it.context?.taskId == displayedTaskId }
                            ?.let { AiImportHistoryStore.loadEntry(this@AiEduImportProgressActivityHost, it.id) }
                    }
                } else null
            }
            val recoveredDraft = remember(recoveredEntry, state.config) {
                recoveredEntry?.let { AiImportHistoryStore.restore(it, state.config).getOrNull() }
            }
            CourseScheduleTheme(config = state.config) {
                androidx.compose.runtime.key(displayedTaskId) {
                AiEduImportProgressPage(
                    config = state.config,
                    taskId = displayedTaskId,
                    historicalProgress = recoveredDraft?.let { historyConversationProgress(checkNotNull(recoveredEntry), it) },
                    historicalDraft = recoveredDraft,
                    historicalEntryId = recoveredEntry?.id,
                    onImportSubmitted = { returnToScheduleHome() },
                    onScreenModeRequested = {
                        finish()
                        AiEduImportProgressSession.useScreenMode()
                    },
                    onClose = {
                        if (AiEduImportProgressSession.progress.value?.let {
                                it.awaitingConfirmation && (displayedTaskId.isNullOrBlank() || it.taskId == displayedTaskId)
                            } == true) {
                            AiEduImportProgressSession.cancel()
                        }
                        finish()
                    }
                )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        displayedTaskId = intent.getStringExtra(AiImportTaskManager.EXTRA_TASK_ID)
        AiImportForegroundService.clearCompletion(
            this,
            intent.getStringExtra(AiImportTaskManager.EXTRA_TASK_ID)
        )
    }
}

@Composable
internal fun AiEduImportConversationPane(
    config: ScheduleConfigEntity,
    onClose: () -> Unit,
    taskId: String? = null,
    onImportSubmitted: () -> Unit = onClose,
    onScreenModeRequested: () -> Unit = AiEduImportProgressSession::useScreenMode,
    historicalProgress: AiEduImportProgress? = null,
    historicalDraft: ImportDraft? = null,
    historicalEntryId: String? = null,
    showHistoryAction: Boolean = true,
    onImportRequested: ((ImportDraft, Boolean) -> Unit)? = null,
    embedded: Boolean = false,
) {
    AiImportConversationTheme(config) {
    val context = LocalContext.current
    val sessionState by AiEduImportProgressSession.sessionState.collectAsStateWithLifecycle()
    val observedSessionProgress = sessionState.progress
    val historicalMode = historicalProgress != null && historicalDraft != null
    var localProgress by remember(historicalProgress, historicalDraft) {
        mutableStateOf(if (historicalProgress != null && historicalDraft != null)
            ensureImportCheckpoint(historicalProgress, historicalDraft) else historicalProgress)
    }
    var localPreviewDraft by remember(historicalDraft) { mutableStateOf(historicalDraft) }
    var ownedRevisionTaskId by androidx.compose.runtime.saveable.rememberSaveable(taskId, historicalEntryId) {
        mutableStateOf<String?>(null)
    }
    val sessionProgress = observedSessionProgress?.takeIf {
        taskId.isNullOrBlank() || it.taskId == taskId
    }
    val ownedRevisionProgress = observedSessionProgress?.takeIf {
        ownedRevisionTaskId != null && it.taskId == ownedRevisionTaskId
    }
    val current = ownedRevisionProgress ?: if (historicalMode) {
        checkNotNull(localProgress ?: historicalProgress)
    } else {
        sessionProgress ?: AiEduImportProgress(
            finished = true,
            liveSummary = "此任务已不在当前会话中。可从导入历史恢复已校验阶段，或重新选择材料开始。",
            steps = listOf("等待选择导入任务")
        )
    }
    val ownsLiveTask = ownedRevisionProgress != null || (!historicalMode && sessionProgress != null)
    val saveProposal by EduAdapterSaveProposals.current.collectAsStateWithLifecycle()
    val verifiedScript by EduVerifiedScripts.current.collectAsStateWithLifecycle()
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val settingsChanges by AiImportSettingsStore.changes.collectAsStateWithLifecycle()
    val usingManagedFreeAi = remember(settingsChanges, current.taskId) {
        val active = AiImportSettingsStore.loadForRuntime(context) ?: AiImportSettingsStore.load(context)
        AiProviderPresets.isManagedFreeId(active.profile.id)
    }
    val autoUploadEduAdapter = remember(settingsChanges) {
        AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context)
    }
    val scriptForCurrentPreview = verifiedScript?.takeIf {
        ownsLiveTask && it.proposal.taskId == current.taskId && current.phase == AiImportPhase.COMPLETED
    }
    val scriptSaveState = scriptForCurrentPreview?.submission?.state?.collectAsStateWithLifecycle()?.value
    val showLiveStatus = ownsLiveTask && current.phase == AiImportPhase.RUNNING && current.taskId.isNotBlank()
    val reportGroups = remember(current.activityReports) { groupAiImportReports(current.activityReports) }
    val selectedWorkspaceDraft = remember(current.checkpoints, current.selectedCheckpointId, current.taskId, config) {
        current.checkpoints.firstOrNull { it.id == current.selectedCheckpointId && it.taskId == current.taskId }
            ?.restore(config)?.getOrNull()
    }
    val previewDraft = if (ownedRevisionProgress != null) {
        selectedWorkspaceDraft
    } else if (historicalMode) {
        localPreviewDraft
    } else {
        selectedWorkspaceDraft.takeIf { sessionProgress != null }
    }
    // Keep each immutable result at its first appearance in the conversation. A revision
    // inherits the selected draft as input; that must not append the old preview again.
    val archivedPreviews = remember(current.conversationTurns) {
        val seen = HashSet<String>()
        current.conversationTurns.map { turn ->
            turn.artifactPayload.takeIf { it.isNotBlank() && seen.add(it) }
        }
    }
    // Continue from the latest validated result; older previews remain fixed to their own turns.
    val latestDraft = remember(current.checkpoints, historicalDraft, config) {
        current.checkpoints.lastOrNull()?.restore(config)?.getOrNull() ?: historicalDraft
    }
    val previewPayload = remember(latestDraft) { latestDraft?.let { draftToPayload(it).toString() } }
    val currentPreview = latestDraft?.takeIf { !current.awaitingConfirmation && previewPayload !in archivedPreviews }
    fun updateProgress(next: AiEduImportProgress) {
        if (historicalMode) localProgress = next else AiEduImportProgressSession.update(next)
    }
    val conversationScope = rememberCoroutineScope()
    val controller = remember(context, conversationScope) {
        AiEduImportProgressController(context, conversationScope)
    }
    controller.bindTask(current.taskId, current.finished)
    fun requestImport(draft: ImportDraft, createNewSchedule: Boolean) {
        controller.requestImport(
            draft = draft,
            createNewSchedule = createNewSchedule,
            current = current,
            historicalMode = historicalMode,
            ownsLiveTask = ownsLiveTask,
            hasActiveSession = ownedRevisionProgress != null || sessionProgress != null,
            scheduleId = config.id,
            onImportRequested = onImportRequested,
            onImportSubmitted = onImportSubmitted,
        )
    }
    val listState = rememberLazyListState()
    val inputInsets = rememberFloatingInputInsets()
    val textColor = LocalAiImportTextColors.current.primary
    val pageTitle = current.routeLabel.takeIf { it.isNotBlank() } ?: "AI 教务导入"
    var previewAttachment by remember { mutableStateOf<AiEduAttachmentPreviewRequest?>(null) }
    var previewSourceHidden by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var rootPositionOnScreen by remember { mutableStateOf(Offset.Zero) }
    var rootPositionInWindow by remember { mutableStateOf(Offset.Zero) }
    val previewBackgroundZoom = remember { Animatable(1f) }
    val previewSceneBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.ActivityBackground,
        providerId = "ai-import-preview-scene"
    ) { drawContent() }
    val conversationPageColor = settingsPageBackground(settingsVisualConfig(config))
    val conversationContentBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "ai-import-conversation-content"
    ) {
        drawRect(conversationPageColor)
        drawContent()
    }
    val historySnapshotLayer = rememberGraphicsLayer()
    val historySnapshotRequested = remember { AtomicBoolean(false) }
    var historySnapshotRequestVersion by remember { mutableStateOf(0) }
    val previewBackdrop = rememberScreenScaledBackdrop(
        backdrop = previewSceneBackdrop,
        scale = { previewBackgroundZoom.value },
        rootPositionOnScreen = { rootPositionOnScreen },
        rootSize = { rootSize }
    )
    val composerFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val canAttach = controller.canAttach(ownsLiveTask, current, selectedWorkspaceDraft != null)
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        controller.addAttachments(uris, canAttach)
    }
    val queuedInputs by remember(current.taskId) { controller.observeInputs(current.taskId) }.collectAsStateWithLifecycle()
    val canRestartInitial = controller.canRestartInitial(current, historicalMode)
    var composerHeightPx by remember { mutableStateOf(0) }
    fun handleRecallTurn(targetTurnIndex: Int) {
        controller.handleRecallTurn(
            current = current,
            targetTurnIndex = targetTurnIndex,
            config = config,
            historicalMode = historicalMode,
            historicalEntryId = historicalEntryId,
            onHistoricalRecalled = { nextProgress, restoredDraft ->
                localProgress = nextProgress
                localPreviewDraft = restoredDraft
                ownedRevisionTaskId = null
            },
            onFocusComposer = {
                conversationScope.launch {
                    withFrameNanos { }
                    composerFocusRequester.requestFocus()
                    keyboard?.show()
                }
            }
        )
    }
    val runtimePickerState = rememberAiRuntimePickerState()
    var historySourceHidden by remember { mutableStateOf(false) }
    var historyButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var historyOpening by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    LaunchedEffect(
        historicalMode,
        ownedRevisionTaskId,
        ownedRevisionProgress?.finished,
        selectedWorkspaceDraft
    ) {
        val completed = ownedRevisionProgress
        if (historicalMode && completed?.finished == true) {
            localProgress = completed
            selectedWorkspaceDraft?.let { localPreviewDraft = it }
            ownedRevisionTaskId = null
        }
    }
    BackHandler(enabled = current.awaitingConfirmation) {
        AiEduImportProgressSession.cancel()
        onClose()
    }
    LaunchedEffect(current.returnToBrowser) {
        if (!historicalMode && current.returnToBrowser) onClose()
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(inputInsets.viewportModifier)
            .onGloballyPositioned {
                rootSize = it.size
                rootPositionOnScreen = it.positionOnScreen()
                rootPositionInWindow = it.boundsInWindow().topLeft
            }
    ) {
        Box(
            Modifier
                    .fillMaxSize()
                    .drawWithContent {
                    if (historySnapshotRequestVersion >= 0 && historySnapshotRequested.compareAndSet(true, false)) {
                        historySnapshotLayer.record { this@drawWithContent.drawContent() }
                    }
                    drawContent()
                }
                .graphicsLayer {
                    val zoom = previewBackgroundZoom.value
                    scaleX = zoom
                    scaleY = zoom
                }
        ) {
            Box(Modifier.fillMaxSize().glassBackdropProducer(previewSceneBackdrop)) {
        DetailActivityScaffold(
            title = pageTitle,
            config = config,
            onBack = onClose,
            compactTopBar = true,
            centerCompactTitle = true,
            avoidIme = false,
            avoidHomeTabBar = embedded,
            topBarActions = { topBarBackdrop ->
                if (showHistoryAction) {
                    AiEduHistoryButton(
                        config = config,
                        backdrop = topBarBackdrop,
                        show = !historySourceHidden,
                        onBoundsChanged = { historyButtonBounds = it },
                        onClick = { sourceBounds, sourceView ->
                            if (!historyOpening) {
                                historyOpening = true
                                conversationScope.launch {
                                    launchAiImportHistoryTransition(
                                        context = context,
                                        sourceBounds = sourceBounds,
                                        sourceView = sourceView,
                                        historyButtonBounds = { historyButtonBounds },
                                        conversationPageColor = conversationPageColor,
                                        historySnapshotLayer = historySnapshotLayer,
                                        historySnapshotRequested = historySnapshotRequested,
                                        onRequestSnapshot = { historySnapshotRequestVersion += 1 },
                                        onSourceHiddenChange = { historySourceHidden = it },
                                        onOpeningChange = { historyOpening = it },
                                    )
                                }
                            }
                        }
                    )
                }
            }
        ) { backdrop ->
            AiEduImportMessageList(
                listState = listState,
                current = current,
                config = config,
                backdrop = backdrop,
                contentBackdrop = conversationContentBackdrop,
                textColor = textColor,
                composerHeightPx = composerHeightPx,
                archivedPreviews = archivedPreviews,
                reportGroups = reportGroups,
                showLiveStatus = showLiveStatus,
                previewSourceHidden = previewSourceHidden,
                canRestartInitial = canRestartInitial,
                canRestartLiveInitial = controller.canRestartInitial(current, historicalMode = false),
                usingManagedFreeAi = usingManagedFreeAi,
                freeAiQuotaState = freeAiQuotaState,
                latestDraft = latestDraft,
                currentPreview = currentPreview,
                scriptForCurrentPreview = scriptForCurrentPreview,
                scriptSaveState = scriptSaveState,
                autoUploadEduAdapter = autoUploadEduAdapter,
                onPreviewAttachment = { previewAttachment = it },
                onRecallTurn = ::handleRecallTurn,
                onRequestImport = ::requestImport,
                onScreenModeRequested = onScreenModeRequested,
                onScrollToLatest = { conversationScope.launch { listState.scrollToConversationEnd() } },
            )
        }
        // A full-page sibling of the scaffold, like the school search dock. Keep it within the
        // page recorder so history and attachment transitions still include the input.
                AiEduImportComposerDock(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 840.dp)
                        .onSizeChanged { composerHeightPx = it.height }
                        .floatingInputPadding(inputInsets),
                    current = current,
                    controller = controller,
                    config = config,
                    backdrop = conversationContentBackdrop,
                    textColor = textColor,
                    showLiveStatus = showLiveStatus,
                    ownsLiveTask = ownsLiveTask,
                    canAttach = canAttach,
                    queuedInputs = queuedInputs,
                    runtimePickerState = runtimePickerState,
                    composerFocusRequester = composerFocusRequester,
                    onAddAttachment = { attachmentPicker.launch(arrayOf("*/*")) },
                    onRevisionStarted = { ownedRevisionTaskId = it },
                    onSend = {
                        controller.send(
                            current = current,
                            ownsLiveTask = ownsLiveTask,
                            historicalMode = historicalMode,
                            latestDraft = latestDraft,
                            previewDraft = previewDraft,
                            historicalEntryId = historicalEntryId,
                            updateProgress = ::updateProgress,
                            onRevisionStarted = { ownedRevisionTaskId = it },
                        )
                    },
                )
                // The composer is a full-page sibling of the scaffold, so its cascading menus fall
                // back to the process-wide popup registry. Without a root host in this Activity the
                // model picker toggles `expanded` but nothing ever renders the popup.
                MiuixPopupHost()
            }
        }
        AiEduImportHostOverlays(
            context = context,
            currentTaskId = current.taskId.takeIf { ownsLiveTask },
            config = config,
            conversationContentBackdrop = conversationContentBackdrop,
            composerHeightPx = composerHeightPx,
            scriptForCurrentPreview = scriptForCurrentPreview,
            saveProposal = saveProposal,
            latestDraft = latestDraft,
            scriptSaveState = scriptSaveState,
            previewAttachment = previewAttachment,
            rootSize = rootSize,
            textColor = textColor,
            previewBackdrop = previewBackdrop,
            previewBackgroundZoom = previewBackgroundZoom,
            onPreviewSourceHandoff = { previewSourceHidden = true },
            onPreviewClosed = {
                previewAttachment = null
                previewSourceHidden = false
            },
        )
    }
}
}

@Composable
private fun AiEduImportMessageList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    current: AiEduImportProgress,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    contentBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop,
    textColor: Color,
    composerHeightPx: Int,
    archivedPreviews: List<String?>,
    reportGroups: List<Pair<Int, List<com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport>>>,
    showLiveStatus: Boolean,
    previewSourceHidden: Boolean,
    canRestartInitial: Boolean,
    canRestartLiveInitial: Boolean,
    usingManagedFreeAi: Boolean,
    freeAiQuotaState: com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaState?,
    latestDraft: ImportDraft?,
    currentPreview: ImportDraft?,
    scriptForCurrentPreview: com.xiaomanjun.sleepdownschedule.feature.importing.EduVerifiedScript?,
    scriptSaveState: com.xiaomanjun.sleepdownschedule.feature.importing.EduScriptSaveState?,
    autoUploadEduAdapter: Boolean,
    onPreviewAttachment: (AiEduAttachmentPreviewRequest) -> Unit,
    onRecallTurn: (Int) -> Unit,
    onRequestImport: (ImportDraft, Boolean) -> Unit,
    onScreenModeRequested: () -> Unit,
    onScrollToLatest: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .glassBackdropProducer(contentBackdrop)
        ) {
            SleepDownLazyColumn(
                state = listState,
                modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxSize()
                    .followConversationBottom(listState),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = detailContentTopPadding() + 10.dp,
                    bottom = with(density) { composerHeightPx.toDp() } + 18.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                current.conversationTurns.forEachIndexed { index, turn ->
                    item(key = "conversation-turn-$index") {
                        val recallTurn = if (index > 0 || (canRestartInitial && canRestartLiveInitial)) {
                            { onRecallTurn(index) }
                        } else null
                        AiEduUserMessage(
                            progress = current.copy(userPrompt = turn.userPrompt),
                            textColor = textColor, config = config, backdrop = backdrop,
                            includeAttachment = index == 0,
                            showAttachment = !previewSourceHidden,
                            onPreview = onPreviewAttachment,
                            onRecall = recallTurn
                        )
                    }
                    itemsIndexed(groupAiImportReports(turn.activityReports), key = { _, group -> "turn-$index-report-${group.first}" }) { _, group ->
                        if (group.second.first().kind == AiImportReportKind.EXECUTION) AiImportToolGroup(group.second)
                        else AiImportTranscriptEntry(group.second.first())
                    }
                    item(key = "conversation-turn-$index-reply") {
                        AiEduConversationTurnReply(turn, textColor)
                    }
                    archivedPreviews[index]?.let { payload ->
                        item(key = "conversation-turn-$index-preview") {
                            val restored = remember(payload, config) { parseCheckpointDraft(payload, config) }
                            restored.fold(onSuccess = { draft ->
                                AiEduInlineImportPreview(draft, textColor, config, backdrop,
                                    modifier = Modifier.semantics { contentDescription = "第${index + 1}轮导入预览" },
                                    onCreateNew = { onRequestImport(draft, true) },
                                    onOverwrite = { onRequestImport(draft, false) })
                            }, onFailure = {
                                Text("此轮课表无法恢复：${it.message.orEmpty()}", color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium)
                            })
                        }
                    }
                }
                item(key = "current-user-message") {
                    val currentTurnIndex = current.conversationTurns.size
                    val recallCurrent = if (!current.awaitingConfirmation &&
                        (currentTurnIndex > 0 || canRestartLiveInitial)
                    ) {
                        { onRecallTurn(currentTurnIndex) }
                    } else null
                    AiEduUserMessage(
                        progress = current,
                        textColor = textColor,
                        config = config,
                        backdrop = backdrop,
                        showAttachment = !previewSourceHidden,
                        includeAttachment = current.conversationTurns.isEmpty(),
                        onPreview = onPreviewAttachment,
                        onRecall = recallCurrent
                    )
                }
                itemsIndexed(reportGroups, key = { _, group -> "current-${current.taskId}-report-${group.first}" }) { _, group ->
                    if (group.second.first().kind == AiImportReportKind.EXECUTION) AiImportToolGroup(group.second, live = showLiveStatus)
                    else AiImportTranscriptEntry(group.second.first(), showReportHeading = showLiveStatus)
                }
                if (!current.awaitingConfirmation) item(key = "process-details") {
                    androidx.compose.runtime.key(current.taskId) {
                        AiImportLegacyProgress(current.activityReports, current.reasoningOutput, current.steps)
                    }
                }
                current.error?.let { message ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectionContainer {
                                Text(
                                    message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            val showKeyShortcut = usingManagedFreeAi && (
                                message.contains("免费") || message.contains("额度") ||
                                    message.contains("上限") || message.contains("API Key") ||
                                    freeAiQuotaState?.isExhausted(FreeAiQuotaKind.IMPORT) == true
                                )
                            if (showKeyShortcut) {
                                DialogLiquidButton(
                                    backdrop = backdrop,
                                    label = "配置 API Key",
                                    onClick = {
                                        context.startActivity(
                                            Intent(context, SettingsDetailActivity::class.java)
                                                .putExtra(SettingsDetailPageExtra, SettingsPage.AiImport.name)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                if (current.awaitingConfirmation) {
                    item {
                        AiEduCaptureConfirmation(
                            progress = current,
                            config = config,
                            backdrop = backdrop,
                            textColor = textColor,
                            onScreenModeRequested = onScreenModeRequested
                        )
                    }
                }
                if (showLiveStatus) {
                    item(key = "live-model-reasoning") {
                        AiImportReasoningPanel(taskId = current.taskId, reports = current.activityReports)
                    }
                }
                if (current.awaitingUserInput) item(key = "model-questions") {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            current.clarificationQuestions.forEachIndexed { index, question ->
                                Text("${index + 1}. $question", color = textColor, style = AiImportTextStyles.Body)
                            }
                        }
                    }
                }
                if (current.assistantMessage.isNotBlank()) item(key = "assistant-reply") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AgentMarkdownText(current.assistantMessage, textColor, AiImportTextStyles.Body)
                        if (current.finished) {
                            AgentMessageActionBar(
                                copyText = current.assistantMessage,
                                tint = textColor,
                                alignEnd = false
                            )
                        }
                    }
                }
                if (current.phase == AiImportPhase.COMPLETED && latestDraft == null &&
                    current.assistantMessage.isBlank() && current.liveSummary.isNotBlank()) item(key = "recovery-notice") {
                    Text(current.liveSummary, color = LocalAiImportTextColors.current.secondary, style = AiImportTextStyles.Progress)
                }
                current.checkpointNotice?.let { notice ->
                    item(key = "checkpoint-notice") {
                        Text(notice, color = MaterialTheme.colorScheme.error, style = AiImportTextStyles.Secondary)
                    }
                }
                currentPreview?.let { draft ->
                    item(key = "current-preview") {
                        AiEduInlineImportPreview(
                            draft = draft,
                            textColor = textColor,
                            config = config,
                            backdrop = backdrop,
                            modifier = Modifier.semantics { contentDescription = "第${current.conversationTurns.size + 1}轮导入预览" },
                            onCreateNew = { onRequestImport(draft, true) },
                            onOverwrite = { onRequestImport(draft, false) },
                            scriptSaveLabel = scriptSaveState?.let {
                                when {
                                    it.uploaded -> "已保存并上传"
                                    it.saving -> "正在保存并上传"
                                    it.savedName != null -> "重试上传"
                                    else -> "保存并上传"
                                }
                            },
                            autoUploadEduAdapter = autoUploadEduAdapter,
                            scriptUsesManagedFreeAi = scriptForCurrentPreview?.usedManagedFreeAi ?: usingManagedFreeAi,
                            onSaveScript = scriptForCurrentPreview?.takeIf {
                                scriptSaveState?.let { state -> !state.uploaded && !state.saving } == true
                            }?.let { script ->
                                { EduAdapterSaveProposals.offer(script.proposal) }
                            }
                        )
                    }
                }
            }
        }

        if (listState.canScrollForward) {
            DialogLiquidButton(
                backdrop = backdrop,
                label = "回到最新",
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = with(density) { composerHeightPx.toDp() } + 12.dp).size(44.dp).softBlurEnter(),
                height = 44.dp,
                horizontalPadding = 0.dp,
                monochromeNeutral = true,
                onClick = onScrollToLatest
            ) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "回到最新",
                    tint = textColor,
                    modifier = Modifier.size(22.dp).rotate(-90f)
                )
            }
        }
    }
}

@Composable
private fun AiEduImportComposerDock(
    modifier: Modifier,
    current: AiEduImportProgress,
    controller: AiEduImportProgressController,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    textColor: Color,
    showLiveStatus: Boolean,
    ownsLiveTask: Boolean,
    canAttach: Boolean,
    queuedInputs: List<com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Input<com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput>>,
    runtimePickerState: com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState,
    composerFocusRequester: FocusRequester,
    onAddAttachment: () -> Unit,
    onRevisionStarted: (String) -> Unit,
    onSend: () -> Unit,
) {
    Column(modifier = modifier) {
        AnimatedVisibility(
            showLiveStatus,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f), expandFrom = Alignment.Bottom, clip = false),
            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f), shrinkTowards = Alignment.Bottom, clip = false) + fadeOut(tween(160))
        ) {
            AiImportStatusCapsule(
                current.taskId, config, backdrop,
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        controller.attachmentError?.let { message ->
            Text(
                message,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        AgentInputCapsules(
            inputs = queuedInputs,
            attachment = when {
                controller.attachmentReading -> "正在读取附件…"
                controller.supplementalFiles.isNotEmpty() -> controller.supplementalFiles.joinToString("、") { it.displayName }
                !current.requestSent && (current.pageText.isNotBlank() || current.screenshotPreviews.isNotEmpty()) -> "已附加课表资料"
                else -> null
            },
            config = config,
            backdrop = backdrop,
            foreground = textColor,
            onRemoveAttachment = if (controller.supplementalFiles.isNotEmpty() && !controller.attachmentReading)
                controller::clearAttachments else null,
            onEdit = controller::startEditingQueuedInput,
            onRemove = { controller.removeQueuedInput(current.taskId, it) },
            onGuide = { next ->
                controller.guideQueuedInput(current, next.id, onRevisionStarted)
            }
        )
        AiEduConversationComposer(
            value = controller.conversationInput,
            sending = controller.conversationSending || current.phase == AiImportPhase.RUNNING,
            canInterrupt = controller.canInterrupt(ownsLiveTask, current.taskId),
            awaitingUserInput = current.awaitingUserInput,
            onStop = { controller.pause(current.taskId) },
            config = config,
            backdrop = backdrop,
            runtimePickerState = runtimePickerState,
            textColor = textColor,
            attachmentVisible = !current.requestSent &&
                (current.pageText.isNotBlank() || current.screenshotPreviews.isNotEmpty()),
            hasSupplementalFiles = controller.supplementalFiles.isNotEmpty(),
            onAddAttachment = if (canAttach && !controller.attachmentReading) onAddAttachment else null,
            focusRequester = composerFocusRequester,
            modifier = Modifier,
            onValueChange = { controller.conversationInput = it.take(6_000) },
            onSend = onSend
        )
    }
}

@Composable
private fun AiEduImportHostOverlays(
    context: android.content.Context,
    currentTaskId: String?,
    config: ScheduleConfigEntity,
    conversationContentBackdrop: Backdrop?,
    composerHeightPx: Int,
    scriptForCurrentPreview: com.xiaomanjun.sleepdownschedule.feature.importing.EduVerifiedScript?,
    saveProposal: com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSaveProposal?,
    latestDraft: ImportDraft?,
    scriptSaveState: com.xiaomanjun.sleepdownschedule.feature.importing.EduScriptSaveState?,
    previewAttachment: AiEduAttachmentPreviewRequest?,
    rootSize: IntSize,
    textColor: Color,
    previewBackdrop: Backdrop?,
    previewBackgroundZoom: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    onPreviewSourceHandoff: () -> Unit,
    onPreviewClosed: () -> Unit,
) {
    val density = LocalDensity.current
    AiEduBrowserWindow(
        currentTaskId,
        config,
        conversationContentBackdrop,
        Modifier.fillMaxSize().padding(
            top = detailContentTopPadding() + 4.dp,
            bottom = with(density) { composerHeightPx.toDp() } + 8.dp
        )
    )
    val verified = scriptForCurrentPreview
    saveProposal?.takeIf { verified?.proposal?.id == it.id && latestDraft != null }?.let { proposal ->
        if (verified != null && scriptSaveState != null && !scriptSaveState.saving && !scriptSaveState.uploaded) {
            androidx.compose.runtime.key(proposal.id) {
                EduScriptSaveDialog(
                    initialName = scriptSaveState.savedName ?: proposal.name,
                    config = config,
                    onDismiss = { EduAdapterSaveProposals.clear(proposal.id) },
                    onConfirm = { school ->
                        EduAdapterSaveProposals.clear(proposal.id)
                        AiEduScriptUploader.saveAndUploadInBackground(context, verified, school)
                    }
                )
            }
        }
    }
    previewAttachment?.let { request ->
        AiEduAttachmentMorphOverlay(
            request = request,
            rootSize = rootSize,
            textColor = textColor,
            config = config,
            backdrop = previewBackdrop,
            backgroundZoom = previewBackgroundZoom,
            onSourceHandoff = onPreviewSourceHandoff,
            onClosed = onPreviewClosed
        )
    }
}

@Composable
private fun AiEduHistoryButton(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    show: Boolean,
    onClick: (Rect, View?) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    LiveTransitionButton(
        modifier = Modifier.size(42.dp).onGloballyPositioned {
            bounds = it.boundsInWindow()
            onBoundsChanged(bounds)
        },
        show = show,
    ) { sourceView ->
        TopGlassIconButton(
            backdrop = backdrop,
            config = config,
            iconRes = R.drawable.ic_history,
            contentDescription = "历史记录",
            onClick = { if (show && !bounds.isEmpty) onClick(bounds, sourceView) },
            modifier = Modifier.fillMaxSize(),
            darkOverride = appUsesDarkTheme(config),
            foregroundOverride = LocalAiImportTextColors.current.primary
        )
    }
}

@Composable
internal fun AiEduLiquidPanel(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    accent: Color,
    shape: Shape = RoundedRectangle(28.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val lightStyle = glassUsesLightStyle(config)
    val surfaceColor = if (lightStyle) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    if (backdrop != null) {
        LiquidPanel(
            backdrop = backdrop,
            modifier = modifier,
            shape = shape,
            surfaceColor = surfaceColor,
            blurRadius = 18.dp,
            content = content
        )
    } else {
        Box(
            modifier = Modifier
                .then(modifier)
                .clip(shape)
                .background(
                    if (appUsesDarkTheme(config)) Color(0xFF202124) else Color(0xFFF7F7F8)
                ),
            content = content
        )
    }
}
