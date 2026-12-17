package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AiEduImportProgressActivity
import com.xiaomanjun.sleepdownschedule.AiImportHistoryActivity
import com.xiaomanjun.sleepdownschedule.AiImportHistoryDetailActivity
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.ImportDraft
import com.xiaomanjun.sleepdownschedule.feature.ai.files.extractAiImportTextPreview
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.files.prepareAiImportBatch
import com.xiaomanjun.sleepdownschedule.feature.ai.files.renderAiImportPreviewImages
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.hasCredentialConfiguration
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.importing.history.AiImportHistoryDetailActivityHost
import com.xiaomanjun.sleepdownschedule.glass.withRecordingDensity
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.StaticTransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.attachOpeningSourceSnapshotHandoff
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun formatAiImportFileSize(bytes: Int): String {
    return when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(Locale.US, bytes / 1024f / 1024f)
        bytes >= 1024 -> "%.1f KB".format(Locale.US, bytes / 1024f)
        else -> "$bytes B"
    }
}

/**
 * A Home graphics-layer frame is rooted at the Home content node, while history buttons report
 * bounds in window coordinates. Keep the producer origin with the bitmap so source crops are
 * always made in the same coordinate space.
 */
data class AiImportHistoryBackgroundCapture(
    val bitmap: Bitmap,
    val rootLeftInWindow: Float,
    val rootTopInWindow: Float
)

class InlineRegularImportHostState(
    val text: String,
    val onTextChange: (String) -> Unit,
    val enabled: Boolean,
    val resolving: Boolean,
    val hasPreview: Boolean,
    val message: String?,
    val hasError: Boolean,
    val selectedFileName: String?,
    val onParse: () -> Unit,
    val onUpload: () -> Unit,
    val preview: @Composable () -> Unit,
)

@Composable
fun NormalizedAiManualImportScreen(
    state: AppState,
    backdrop: Backdrop?,
    onCancel: () -> Unit,
    captureHistoryBackground: suspend () -> AiImportHistoryBackgroundCapture? = { null },
    initialFileUri: Uri? = null,
    initialFileUris: List<Uri> = emptyList(),
    onInitialFileConsumed: () -> Unit = {},
    initialText: String? = null,
    onInitialTextConsumed: () -> Unit = {},
    transitionActive: Boolean = false,
    inlineHeader: @Composable () -> Unit = {},
    inlinePreview: (@Composable (header: @Composable () -> Unit) -> Unit)? = null,
    inlineHasPreview: Boolean = false,
    inlineSubmitting: Boolean = false,
    onInlineTextChange: (String) -> Unit = {},
    inlineFormOverride: (@Composable (InlineRegularImportHostState) -> Unit)? = null,
    onParsed: (ImportDraft) -> Unit
) {
    val context = LocalContext.current
    val transitionDensity = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val backgroundPermissionGate = rememberAiImportBackgroundPermissionGate()
    val controller = remember(context, scope) { AiManualImportController(context, scope) }
    val inlineMode = inlinePreview != null
    LaunchedEffect(initialText) {
        initialText?.let {
            controller.jsonText = it
            onInitialTextConsumed()
        }
    }
    var historySourceHidden by remember { mutableStateOf(false) }
    var historyButtonBounds by remember { mutableStateOf(Rect.Zero) }
    // The dialog is a sibling of the home content layer, so cropping the page frame at the
    // button bounds only returns the wallpaper behind the sheet. Record the real footer button
    // itself, like the home add button's return layer, and hand that surface to the system.
    val historyButtonLayer = rememberGraphicsLayer()
    val historyButtonCaptureRequested = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var cleanHistoryButtonBitmap by remember { mutableStateOf<Bitmap?>(null) }
    // Capture the page while the footer button is idle. Taking the frame from onClick would
    // include the native button's pressed/deformation state and hand the system a warped source.
    var cleanHistoryCapture by remember { mutableStateOf<AiImportHistoryBackgroundCapture?>(null) }
    LaunchedEffect(historyButtonBounds, historySourceHidden, transitionActive) {
        if (!transitionActive && !historySourceHidden &&
            historyButtonBounds.width > 1f && historyButtonBounds.height > 1f
        ) {
            historyButtonCaptureRequested.set(true)
            cleanHistoryCapture = captureHistoryBackground()
            cleanHistoryButtonBitmap = runCatching {
                historyButtonLayer.toImageBitmap().asAndroidBitmap()
            }.getOrNull()?.takeIf { it.width > 1 && it.height > 1 }
        }
    }
    DisposableEffect(Unit) {
        onDispose { historyButtonBounds = Rect.Zero }
    }
    // Records the footer button on request instead of re-recording a live liquid surface every
    // frame. The alpha used to hide the source stays outside this draw node, so the recorded
    // pixels are always the opaque button.
    val historyButtonRecordModifier = Modifier.drawWithContent {
        if (historyButtonCaptureRequested.compareAndSet(true, false)) {
            historyButtonLayer.record {
                withRecordingDensity(transitionDensity) { this@drawWithContent.drawContent() }
            }
        }
        drawContent()
    }
    var historyEntries by remember { mutableStateOf(emptyList<AiImportHistoryEntry>()) }
    LaunchedEffect(context, inlinePreview != null) {
        if (inlinePreview == null) historyEntries = withContext(Dispatchers.IO) { AiImportHistoryStore.load(context) }
    }
    val taskProgress by AiEduImportProgressSession.progress.collectAsStateWithLifecycle()
    LaunchedEffect(taskProgress?.taskId, taskProgress?.finished) {
        val completed = taskProgress?.takeIf { it.taskId.isNotBlank() && it.finished } ?: return@LaunchedEffect
        controller.applyCompletedTaskProgress(completed)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && inlinePreview == null) {
                scope.launch {
                    historyEntries = withContext(Dispatchers.IO) { AiImportHistoryStore.load(context) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ManualShareCodeImport(
        request = controller.manualToolRequest,
        state = state,
        backdrop = backdrop,
        onMessage = { controller.routeMessage = it },
        onFailure = controller::onManualShareCodeFailure,
        onParsed = { controller.onManualShareCodeParsed(it, onParsed) }
    )

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        controller.prepareImportFiles(uris, state.config, inlineMode, onParsed)
    }
    val icsFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { controller.prepareImportFile(it, state.config, inlineMode, onParsed) }
    }
    LaunchedEffect(initialFileUri, initialFileUris) {
        (listOfNotNull(initialFileUri) + initialFileUris).distinct().takeIf { it.isNotEmpty() }?.let { uris ->
            onInitialFileConsumed()
            controller.prepareImportFiles(uris, state.config, inlineMode, onParsed)
        }
    }
    LaunchedEffect(inlineMode, controller.jsonText, state.loaded) {
        if (!inlineMode || inlineHasPreview || !state.loaded || controller.jsonText.isBlank() || controller.aiParsing) {
            return@LaunchedEffect
        }
        delay(300)
        val text = controller.jsonText
        val local = withContext(Dispatchers.Default) { ScheduleImportParser.parse(text, state.config, state.periods) }
        if (controller.aiParsing || controller.jsonText != text) return@LaunchedEffect
        local.onSuccess {
            controller.error = null
            onParsed(it)
        }.onFailure {
            // Plain bare codes can still be incomplete while typing. Only automatically
            // resolve an unambiguously tagged cloud or sharing code.
            if (CloudShortCode.extractCode(text) != null ||
                isLabelledShareCode(text)) {
                controller.parseDraft(state.config, state.periods, onParsed)
            }
        }
    }
    if (inlineFormOverride != null && inlinePreview != null) {
        inlineFormOverride(
            InlineRegularImportHostState(
                text = controller.jsonText,
                onTextChange = {
                    controller.updateText(it)
                    onInlineTextChange(it)
                },
                enabled = state.loaded && !controller.aiParsing && !inlineSubmitting,
                resolving = controller.aiParsing,
                hasPreview = inlineHasPreview,
                message = controller.error ?: controller.routeMessage,
                hasError = controller.error != null,
                selectedFileName = controller.selectedFileName,
                onParse = { controller.parseDraft(state.config, state.periods, onParsed) },
                onUpload = {
                    backgroundPermissionGate.continueWithPermissionTip { fileLauncher.launch(arrayOf("*/*")) }
                },
                preview = { inlinePreview {} },
            ),
        )
    } else if (inlinePreview != null) {
        InlineRegularImportForm(
            config = state.config,
            text = controller.jsonText,
            onTextChange = {
                controller.updateText(it)
                onInlineTextChange(it)
            },
            enabled = state.loaded && !controller.aiParsing && !inlineSubmitting,
            resolving = controller.aiParsing,
            hasPreview = inlineHasPreview,
            message = controller.error ?: controller.routeMessage,
            hasError = controller.error != null,
            onParse = { controller.parseDraft(state.config, state.periods, onParsed) },
            onUpload = {
                backgroundPermissionGate.continueWithPermissionTip { fileLauncher.launch(arrayOf("*/*")) }
            },
            header = inlineHeader,
            preview = inlinePreview
        )
    } else AiManualImportDialogContent(
        state = state,
        backdrop = backdrop,
        onCancel = onCancel,
        selectedMode = controller.selectedMode,
        onModeSelected = {
            controller.selectedMode = it
            controller.error = null
        },
        aiSettings = controller.aiSettings,
        onRefreshSettings = { controller.aiSettings = AiImportSettingsStore.load(context) },
        jsonText = controller.jsonText,
        onJsonTextChange = { controller.jsonText = it },
        onCopyPrompt = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SleepDown 课表口令提示词", SchedulePromptBuilder.buildTokenPrompt()))
        },
        onCleanText = { controller.jsonText = ScheduleImportParser.cleanMarkdown(controller.jsonText) },
        selectedFileName = controller.selectedFileName,
        routeMessage = controller.routeMessage,
        error = controller.error,
        aiParsing = controller.aiParsing,
        historyEntries = historyEntries,
        historySourceHidden = historySourceHidden,
        historyButtonModifier = historyButtonRecordModifier,
        onHistoryButtonBoundsChanged = { historyButtonBounds = it },
        onOpenHistory = { sourceBounds, sourceView ->
            scope.launch {
                val activity = context as? ComponentActivity ?: return@launch
                val bounds = sourceView?.liveTransitionBoundsInActivity(activity) ?: sourceBounds
                val anchor = TransitionAnchorFrame(
                    boundsInWindow = bounds,
                    cornerRadiusPx = with(transitionDensity) { 21.dp.toPx() },
                    bitmap = null
                )
                fun returnAnchor(frame: TransitionAnchorFrame) = TransitionAnchorProvider {
                    val current = sourceView?.liveTransitionBoundsInActivity(activity, coveredWindow = true)
                        ?: historyButtonBounds
                    frame.copy(boundsInWindow = current).takeIf { it.hasBounds }
                }
                var releaseOpeningSource: (() -> Unit)? = null
                val intent = Intent(context, AiImportHistoryActivity::class.java)
                val launchResult = ActivityTransitionCoordinator.open(
                    activity = activity,
                    routeId = TransitionRouteId.ManualImportToHistory,
                    intent = intent,
                    payload = TransitionPayload(
                        openingAnchor = anchor,
                        returnAnchorProvider = returnAnchor(anchor),
                        onOpeningSourceHandoff = { releaseOpeningSource?.invoke() },
                        onSourceReleased = { historySourceHidden = false },
                        openingSourceView = sourceView
                    ),
                    prepareLegacy = { pending ->
                        val snapshot = cleanHistoryButtonBitmap
                            ?: runCatching { historyButtonLayer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                                ?.takeIf { it.width > 1 && it.height > 1 }
                            ?: (cleanHistoryCapture ?: captureHistoryBackground())?.cropToAiHistorySource(bounds)
                        val captured = anchor.copy(bitmap = snapshot)
                        releaseOpeningSource = activity.attachOpeningSourceSnapshotHandoff(captured)
                        if (releaseOpeningSource != null) {
                            historySourceHidden = true
                            withFrameNanos { }
                            withFrameNanos { }
                        }
                        val background = captureHistoryBackground()?.bitmap
                        if (background == null) {
                            releaseOpeningSource?.invoke()
                            historySourceHidden = false
                            pending.copy(openingAnchor = null, returnAnchorProvider = null)
                        } else pending.copy(openingAnchor = captured, returnAnchorProvider = returnAnchor(captured),
                            backgroundBitmap = background)
                    }
                )
                if (launchResult is TransitionLaunchResult.Failed) {
                    releaseOpeningSource?.invoke()
                    historySourceHidden = false
                    return@launch
                }
            }
        },
        onOpenHistoryEntry = { entry, sourceBounds ->
            scope.launch {
                // Both history entry points use the same Activity destination. Release focus
                // before recording so the IME is not baked into the transition underlay.
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                withFrameNanos { }
                val captured = captureHistoryBackground() ?: return@launch
                val sourceSnapshot = captured.cropToAiHistorySource(sourceBounds) ?: return@launch
                val activity = context as? ComponentActivity ?: return@launch
                val anchor = TransitionAnchorFrame(
                    boundsInWindow = sourceBounds,
                    cornerRadiusPx = with(transitionDensity) { 18.dp.toPx() },
                    bitmap = sourceSnapshot
                )
                ActivityTransitionCoordinator.open(
                    activity = activity,
                    routeId = TransitionRouteId.AiHistoryToDetail,
                    intent = Intent(context, AiImportHistoryDetailActivity::class.java)
                        .putExtra(AiImportHistoryDetailActivityHost.EntryIdExtra, entry.id),
                    payload = TransitionPayload(
                        openingAnchor = anchor,
                        returnAnchorProvider = StaticTransitionAnchorProvider(anchor),
                        backgroundBitmap = captured.bitmap
                    )
                )
            }
        },
        onPrimaryAction = {
            when (controller.selectedMode) {
                0 -> controller.parseDraft(state.config, state.periods, onParsed)
                1 -> icsFileLauncher.launch(
                    arrayOf("text/calendar", "application/ics", "application/octet-stream")
                )
                else -> if (!controller.aiParsing) {
                    backgroundPermissionGate.continueWithPermissionTip {
                        // Some document providers report office files as application/octet-stream;
                        // validate the real extension/MIME after selection instead of hiding them here.
                        fileLauncher.launch(arrayOf("*/*"))
                    }
                }
            }
        }
    )

    if (controller.showAiTokenRepairPrompt) {
        LiquidAlertDialog(
            title = "口令格式不完整",
            message = "本地校验无法识别这段口令。是否使用当前配置的 ${controller.aiSettings.profile.displayName} 整理课程信息后再次导入？",
            actions = listOf(
                LiquidAlertAction(
                    "取消",
                    LiquidAlertActionStyle.Cancel,
                    onClick = { controller.showAiTokenRepairPrompt = false }
                ),
                LiquidAlertAction(
                    "交给 AI 整理",
                    LiquidAlertActionStyle.Primary,
                    onClick = {
                        backgroundPermissionGate.continueWithPermissionTip {
                            controller.repairTokenWithAi(state.config)
                        }
                    }
                )
            ),
            config = state.config,
            onDismissRequest = { controller.showAiTokenRepairPrompt = false }
        )
    }
    AiImportBackgroundPermissionTip(
        state = backgroundPermissionGate,
        backdrop = backdrop,
        config = state.config
    )
}
