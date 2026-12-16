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
    val observedSessionProgress by AiEduImportProgressSession.progress.collectAsStateWithLifecycle()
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
        ownsLiveTask && it.proposal.taskId == current.taskId && current.finished && !current.awaitingUserInput && current.error == null
    }
    val scriptSaveState = scriptForCurrentPreview?.submission?.state?.collectAsStateWithLifecycle()?.value
    val showLiveStatus = ownsLiveTask && !current.finished && current.error == null && !current.awaitingConfirmation && !current.awaitingUserInput && current.taskId.isNotBlank()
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
    var importSubmitting by remember(current.taskId) { mutableStateOf(false) }
    fun requestImport(draft: ImportDraft, createNewSchedule: Boolean) {
        // Stop the same attempt before handing the immutable selection to existing confirmation.
        // A notification for an old task must never import another task's preview.
        if (!historicalMode && ownedRevisionProgress == null && sessionProgress == null) return
        if (importSubmitting) return
        importSubmitting = true
        if (AiEduImportProgressSession.progress.value?.let { it.taskId == current.taskId && !it.finished } == true) {
            AiImportTaskManager.pauseImport(context, current.taskId)
        }
        onImportRequested?.invoke(draft, createNewSchedule)
            ?: AiEduImportProgressSession.requestFinalImport(
                draft, createNewSchedule, config.id, current.taskId.takeIf { ownsLiveTask && !historicalMode }
            )
        onImportSubmitted()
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
    val conversationScope = rememberCoroutineScope()
    val composerFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var conversationInput by remember { mutableStateOf("") }
    var pendingInitialRestart by remember(current.taskId) { mutableStateOf(false) }
    var supplementalFiles by remember { mutableStateOf<List<AiImportFile>>(emptyList()) }
    var attachmentReading by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    val canAttach = ownsLiveTask && AiImportTaskManager.canSupplementFiles(current.taskId) &&
        !current.awaitingConfirmation && (!current.finished || selectedWorkspaceDraft == null)
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty() || !canAttach || attachmentReading) return@rememberLauncherForActivityResult
        attachmentReading = true
        attachmentError = null
        conversationScope.launch {
            try {
                val selected = loadAiImportFiles(context, uris)
                val combined = (supplementalFiles + selected).distinctBy(AiImportFile::uri)
                require(combined.size <= MaxAiImportFiles && combined.sumOf { it.sizeBytes.toLong() } <= MaxAiImportBatchBytes) {
                    "这组附件最多 20 个、合计 40 MB，请移除部分文件再选择"
                }
                supplementalFiles = combined
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                attachmentError = error.message ?: "读取附件失败，请重新选择"
            } finally {
                attachmentReading = false
            }
        }
    }
    val queuedInputs by remember(current.taskId) { AiImportTaskManager.observeInputs(current.taskId) }.collectAsStateWithLifecycle()
    var editingInputId by remember(current.taskId) { mutableStateOf<String?>(null) }
    fun clearComposer() {
        conversationInput = ""
        supplementalFiles = emptyList()
        attachmentError = null
        editingInputId = null
    }
    fun submitPending(
        mode: com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Mode,
        prompt: String = conversationInput.trim()
    ) {
        if (prompt.isBlank() && supplementalFiles.isEmpty()) return
        val input = AgentTaskInput(prompt, files = supplementalFiles)
        val accepted = editingInputId?.let { AiImportTaskManager.replaceInput(current.taskId, it, input) }
            ?: if (supplementalFiles.isEmpty()) AiImportTaskManager.submitInput(current.taskId, input, mode)
            else AiImportTaskManager.submitSupplementalFiles(current.taskId, input)
        if (accepted) clearComposer()
        else {
            val message = if (editingInputId != null) "该候选已开始处理，修改保留在输入框中"
                else if (AiImportTaskManager.observeInputs(current.taskId).value.size >= 16) "最多保留 16 条候选，请先处理或删除，输入内容已保留"
                else "任务状态已变化，输入内容已保留，请重新发送"
            editingInputId = null
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val canRestartInitial = !current.awaitingConfirmation && (
        historicalMode || AiImportTaskManager.canRestartInitial(current.taskId, current.checkpointLineageId)
    )
    var conversationSending by remember { mutableStateOf(false) }
    var composerHeightPx by remember { mutableStateOf(0) }
    fun handleRecallTurn(targetTurnIndex: Int) {
        val result = AiImportTaskManager.recallToTurn(
            context = context,
            current = current,
            targetTurnIndex = targetTurnIndex,
            config = config,
            historicalEntryId = historicalEntryId.takeIf { historicalMode }
        ) ?: return
        if (historicalMode) {
            localProgress = result.progress
            localPreviewDraft = result.restoredDraft
            ownedRevisionTaskId = null
        }
        pendingInitialRestart = targetTurnIndex == 0 && !current.awaitingConfirmation
        editingInputId = null
        conversationSending = false
        conversationInput = result.recalledPrompt
        conversationScope.launch {
            withFrameNanos { }
            composerFocusRequester.requestFocus()
            keyboard?.show()
        }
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
    LaunchedEffect(current.taskId, current.finished) {
        if (current.finished) {
            conversationSending = false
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
                                    var releaseCover: (() -> Unit)? = null
                                    var sessionOwnsSource = false
                                    try {
                                        val activity = context as? ComponentActivity ?: return@launch
                                        val bounds = sourceView?.liveTransitionBoundsInActivity(activity)
                                            ?: historyButtonBounds.takeUnless { it.isEmpty } ?: sourceBounds
                                        val anchor = TransitionAnchorFrame(bounds, minOf(bounds.width, bounds.height) / 2f, bitmap = null)
                                        fun returnAnchor(frame: TransitionAnchorFrame) = TransitionAnchorProvider {
                                            val current = sourceView?.liveTransitionBoundsInActivity(activity, coveredWindow = true)
                                                ?: historyButtonBounds
                                            frame.copy(boundsInWindow = current).takeIf { it.hasBounds }
                                        }
                                        val result = ActivityTransitionCoordinator.open(
                                            activity, TransitionRouteId.AiProgressToHistory,
                                            Intent(context, AiImportHistoryActivity::class.java),
                                            TransitionPayload(
                                                openingAnchor = anchor,
                                                returnAnchorProvider = returnAnchor(anchor),
                                                backgroundColor = conversationPageColor.toArgb(),
                                                onOpeningSourceHandoff = { releaseCover?.invoke() },
                                                onSourceReleased = { historySourceHidden = false; historyOpening = false },
                                                openingSourceView = sourceView
                                            ),
                                            prepareLegacy = { pending ->
                                                withFrameNanos { }
                                                val captured = anchor.copy(bitmap = captureGlassWindowRegion(activity.window, bounds))
                                                releaseCover = activity.attachOpeningSourceSnapshotHandoff(captured)
                                                val background = if (releaseCover != null) {
                                                    historySourceHidden = true
                                                    historySnapshotRequested.set(true)
                                                    historySnapshotRequestVersion += 1
                                                    withFrameNanos { }
                                                    withFrameNanos { }
                                                    runCatching { historySnapshotLayer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                                                } else null
                                                pending.copy(openingAnchor = captured, returnAnchorProvider = returnAnchor(captured),
                                                    backgroundBitmap = background)
                                            }
                                        )
                                        sessionOwnsSource = result !is TransitionLaunchResult.Failed
                                    } finally {
                                        if (!sessionOwnsSource) {
                                            releaseCover?.invoke()
                                            historySourceHidden = false
                                            historyOpening = false
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }
        ) { backdrop ->
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .glassBackdropProducer(conversationContentBackdrop)
                ) {
                    SleepDownLazyColumn(
                        state = listState,
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxSize()
                            .followConversationBottom(listState),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = detailContentTopPadding() + 10.dp,
                            bottom = with(LocalDensity.current) { composerHeightPx.toDp() } + 18.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                current.conversationTurns.forEachIndexed { index, turn ->
                    item(key = "conversation-turn-$index") {
                        val recallTurn = if (index > 0 || (canRestartInitial && AiImportTaskManager.canRestartInitial(current.taskId, current.checkpointLineageId))) {
                            { handleRecallTurn(index) }
                        } else null
                        AiEduUserMessage(
                            progress = current.copy(userPrompt = turn.userPrompt),
                            textColor = textColor, config = config, backdrop = backdrop,
                            includeAttachment = index == 0,
                            showAttachment = !previewSourceHidden,
                            onPreview = { previewAttachment = it },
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
                                    onCreateNew = { requestImport(draft, true) },
                                    onOverwrite = { requestImport(draft, false) })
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
                        (currentTurnIndex > 0 || AiImportTaskManager.canRestartInitial(current.taskId, current.checkpointLineageId))
                    ) {
                        { handleRecallTurn(currentTurnIndex) }
                    } else null
                    AiEduUserMessage(
                        progress = current,
                        textColor = textColor,
                        config = config,
                        backdrop = backdrop,
                        showAttachment = !previewSourceHidden,
                        includeAttachment = current.conversationTurns.isEmpty(),
                        onPreview = { previewAttachment = it },
                        onRecall = recallCurrent
                    )
                }
                val reportGroups = groupAiImportReports(current.activityReports)
                itemsIndexed(reportGroups, key = { _, group -> "current-${current.taskId}-report-${group.first}" }) { _, group ->
                    if (group.second.first().kind == AiImportReportKind.EXECUTION) AiImportToolGroup(group.second)
                    else AiImportTranscriptEntry(group.second.first())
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
                if (ownsLiveTask && !current.finished && current.error == null && !current.awaitingConfirmation && current.taskId.isNotBlank()) {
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
                if (current.finished && !current.awaitingUserInput && current.error == null && latestDraft == null &&
                    current.assistantMessage.isBlank() && current.liveSummary.isNotBlank()) item(key = "recovery-notice") {
                    Text(current.liveSummary, color = LocalAiImportTextColors.current.secondary, style = AiImportTextStyles.Progress)
                }
                current.checkpointNotice?.let { notice -> item(key = "checkpoint-notice") {
                    Text(notice, color = MaterialTheme.colorScheme.error, style = AiImportTextStyles.Secondary)
                } }
                currentPreview?.let { draft ->
                    item(key = "current-preview") {
                        AiEduInlineImportPreview(
                            draft = draft,
                            textColor = textColor,
                            config = config,
                            backdrop = backdrop,
                            modifier = Modifier.semantics { contentDescription = "第${current.conversationTurns.size + 1}轮导入预览" },
                            onCreateNew = {
                                requestImport(draft, true)
                            },
                            onOverwrite = {
                                requestImport(draft, false)
                            },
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
                        backdrop = backdrop, label = "回到最新",
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = with(density) { composerHeightPx.toDp() } + 12.dp).size(44.dp).softBlurEnter(),
                        height = 44.dp, horizontalPadding = 0.dp, monochromeNeutral = true,
                        onClick = {
                            conversationScope.launch { listState.scrollToConversationEnd() }
                        }) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "回到最新",
                            tint = textColor, modifier = Modifier.size(22.dp).rotate(-90f))
                    }
                }
            }
        }
        // A full-page sibling of the scaffold, like the school search dock. Keep it within the
        // page recorder so history and attachment transitions still include the input.
                Column(Modifier.align(Alignment.BottomCenter)
                    .widthIn(max = 840.dp)
                    .onSizeChanged { composerHeightPx = it.height }.floatingInputPadding(inputInsets)) {
                AnimatedVisibility(showLiveStatus, modifier = Modifier.align(Alignment.CenterHorizontally),
                    enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f), expandFrom = Alignment.Bottom, clip = false),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f), shrinkTowards = Alignment.Bottom, clip = false) + fadeOut(tween(160))) {
                    AiImportStatusCapsule(current.taskId, config, conversationContentBackdrop,
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                attachmentError?.let { message ->
                    Text(message, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                AgentInputCapsules(
                    inputs = queuedInputs,
                    attachment = when {
                        attachmentReading -> "正在读取附件…"
                        supplementalFiles.isNotEmpty() -> supplementalFiles.joinToString("、") { it.displayName }
                        !current.requestSent && (current.pageText.isNotBlank() || current.screenshotPreviews.isNotEmpty()) -> "已附加课表资料"
                        else -> null
                    },
                    config = config, backdrop = conversationContentBackdrop, foreground = textColor,
                    onRemoveAttachment = if (supplementalFiles.isNotEmpty() && !attachmentReading)
                        ({ supplementalFiles = emptyList(); attachmentError = null }) else null,
                    onEdit = { editingInputId = it.id; conversationInput = it.value.text; supplementalFiles = it.value.files },
                    onRemove = { AiImportTaskManager.removeInput(current.taskId, it); if (editingInputId == it) editingInputId = null },
                    onGuide = { next ->
                        if (!current.finished) AiImportTaskManager.steerInput(current.taskId, next.id)
                        else {
                            val hasFiles = next.value.files.isNotEmpty()
                            if (hasFiles && !AiImportTaskManager.steerInput(current.taskId, next.id)) return@AgentInputCapsules
                            val resumed = AiImportTaskManager.continueImport(context, current.taskId,
                                next.value.text.ifBlank { "核对补充的材料" })
                            if (resumed != null) {
                                if (!hasFiles) AiImportTaskManager.removeInput(current.taskId, next.id)
                                ownedRevisionTaskId = resumed
                            }
                        }
                    })
                AiEduConversationComposer(
                    value = conversationInput,
                    sending = conversationSending || (!current.finished && !current.awaitingConfirmation),
                    canInterrupt = ownsLiveTask && AiImportTaskManager.canInterrupt(current.taskId),
                    awaitingUserInput = current.awaitingUserInput,
                    onStop = { AiImportTaskManager.pauseImport(context, current.taskId) },
                    config = config,
                    backdrop = conversationContentBackdrop,
                    runtimePickerState = runtimePickerState,
                    textColor = textColor,
                    attachmentVisible = !current.requestSent &&
                        (current.pageText.isNotBlank() || current.screenshotPreviews.isNotEmpty()),
                    hasSupplementalFiles = supplementalFiles.isNotEmpty(),
                    onAddAttachment = if (canAttach && !attachmentReading)
                        ({ attachmentPicker.launch(arrayOf("*/*")) }) else null,
                    focusRequester = composerFocusRequester,
                    modifier = Modifier,
                    onValueChange = { conversationInput = it.take(6_000) },
                    onSend = send@{
                        if (attachmentReading) return@send
                        val prompt = conversationInput.trim().ifBlank {
                            when {
                                supplementalFiles.isNotEmpty() -> "请核对补充的材料。"
                                current.awaitingConfirmation -> current.userPrompt
                                else -> return@send
                            }
                        }
                        if (editingInputId != null) {
                            submitPending(com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Mode.QUEUE, prompt)
                            return@send
                        }
                        if (pendingInitialRestart) {
                            val restarted = AiImportTaskManager.restartInitialImport(context, current, prompt)
                            if (restarted != null) {
                                ownedRevisionTaskId = restarted
                                pendingInitialRestart = false
                                clearComposer()
                                return@send
                            }
                        }
                        if (current.awaitingConfirmation) {
                            conversationInput = ""
                            updateProgress(current.copy(userPrompt = prompt))
                            AiEduImportProgressSession.confirm()
                        } else if (ownsLiveTask && !current.finished) {
                            submitPending(com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox.Mode.QUEUE, prompt)
                        } else if (ownsLiveTask && AiImportTaskManager.canInterrupt(current.taskId)) {
                            ownedRevisionTaskId = AiImportTaskManager.continueImport(context, current.taskId, prompt, supplementalFiles)
                            if (ownedRevisionTaskId != null) clearComposer()
                            else if (supplementalFiles.isNotEmpty()) attachmentError = "当前无法继续解析，已保留所选附件"
                        } else {
                            if (supplementalFiles.isNotEmpty()) {
                                attachmentError = "原教务任务已结束，请重新打开教务页面导入"
                                return@send
                            }
                            if (conversationSending || !current.finished) return@send
                            val baseDraft = latestDraft ?: previewDraft ?: return@send
                            conversationInput = ""
                            conversationSending = true
                            val settings = AiImportSettingsStore.loadForRuntime(context)
                                ?: AiImportSettingsStore.load(context)
                            ownedRevisionTaskId = AiImportTaskManager.startRevision(
                                context = context,
                                baseDraft = baseDraft,
                                instruction = prompt,
                                baseProgress = if (latestDraft != null) current.copy(
                                    selectedCheckpointId = current.checkpoints.lastOrNull()?.id,
                                    checkpointSelectionLocked = false) else current,
                                settings = settings,
                                historicalEntryId = historicalEntryId
                            )
                        }
                    }
                )
                }
                // The composer is a full-page sibling of the scaffold, so its cascading menus fall
                // back to the process-wide popup registry. Without a root host in this Activity the
                // model picker toggles `expanded` but nothing ever renders the popup.
                MiuixPopupHost()
            }
        }
        AiEduBrowserWindow(current.taskId.takeIf { ownsLiveTask }, config, conversationContentBackdrop,
            Modifier.fillMaxSize().padding(top = detailContentTopPadding() + 4.dp,
                bottom = with(density) { composerHeightPx.toDp() } + 8.dp))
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
                onSourceHandoff = { previewSourceHidden = true },
                onClosed = {
                    previewAttachment = null
                    previewSourceHidden = false
                }
            )
        }
    }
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
