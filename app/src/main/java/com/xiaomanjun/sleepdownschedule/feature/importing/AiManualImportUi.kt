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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

private fun formatAiImportFileSize(bytes: Int): String {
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
    var jsonText by remember { mutableStateOf("") }
    LaunchedEffect(initialText) {
        initialText?.let {
            jsonText = it
            onInitialTextConsumed()
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var routeMessage by remember { mutableStateOf<String?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var aiParsing by remember { mutableStateOf(false) }
    var manualToolRequest by remember { mutableStateOf<ManualShiguangToolRequest?>(null) }

    var showAiTokenRepairPrompt by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableIntStateOf(0) }
    var aiSettings by remember { mutableStateOf(AiImportSettingsStore.load(context)) }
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
        aiParsing = false
        routeMessage = completed.liveSummary.ifBlank { completed.steps.lastOrNull().orEmpty() }
        error = completed.error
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
        request = manualToolRequest,
        state = state,
        backdrop = backdrop,
        onMessage = { routeMessage = it },
        onFailure = {
            aiParsing = false
            manualToolRequest = null
            error = it
        },
        onParsed = {
            manualToolRequest = null
            aiParsing = false
            error = null
            onParsed(it)
        }
    )

    suspend fun showLocallyParsedFile(draft: ImportDraft, fileName: String) {
        if (inlinePreview == null) {
            aiParsing = false
            onParsed(draft)
            return
        }
        val progress = ensureImportCheckpoint(
            AiEduImportProgress(
                routeLabel = "文件导入",
                steps = listOf("已在本机读取并校验课表"),
                attachmentTitle = fileName,
                userPrompt = "导入这份课表",
                liveSummary = "已读取 ${draft.courses.size} 门课程，可先核对或让 AI 修改。",
                requestSent = true,
                finished = true
            ),
            draft
        )
        if (progress.checkpoints.isEmpty()) {
            aiParsing = false
            onParsed(draft)
            return
        }
        val historySaved = withContext(Dispatchers.IO) {
            try {
                AiImportHistoryStore.record(context, draft, progress)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        aiParsing = false
        // A new task must explicitly carry its validated checkpoint into the session.
        AiEduImportProgressSession.beginTask(
            progress = if (historySaved) progress else progress.copy(checkpointNotice = "课表已读取，历史记录保存失败"),
            preserveCheckpointsFromTaskId = progress.taskId
        )
        context.openRegisteredActivity(
            TransitionRouteId.ImportToAiProgress,
            Intent(context, AiEduImportProgressActivity::class.java)
                .putExtra(AiImportTaskManager.EXTRA_TASK_ID, progress.taskId)
        )
    }
    fun prepareImportFile(uri: Uri) {
        val settings = AiImportSettingsStore.load(context)
        aiSettings = settings
        selectedFileName = null
        routeMessage = null
        error = null
        aiParsing = true
        scope.launch {
            loadAiImportFile(context, uri)
                .onSuccess fileLoaded@{ file ->
                    selectedFileName = file.displayName
                    if (file.isIcs) {
                        val parsed = IcsScheduleCodec.parse(file.bytes, state.config)
                        if (parsed.isSuccess) {
                            showLocallyParsedFile(parsed.getOrThrow(), file.displayName)
                            return@fileLoaded
                        }
                        if (IcsScheduleCodec.isSleepDown(file.bytes)) {
                            error = parsed.exceptionOrNull()?.message ?: "SleepDown 日历内容不完整"
                            aiParsing = false
                            return@fileLoaded
                        }
                        // Complex external calendars use the existing file confirmation flow;
                        // no model request is sent until the user confirms there.
                    }
                    if (file.isJson) {
                        val localJson = withContext(Dispatchers.Default) {
                            runCatching {
                                val text = file.bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                                if (!CanonicalScheduleJson.isCanonical(text)) null
                                else ScheduleImportParser.parseStoredDraft(text, state.config).getOrThrow()
                            }
                        }
                        val localDraft = localJson.getOrNull()
                        if (localDraft != null) {
                            showLocallyParsedFile(localDraft, file.displayName)
                            return@fileLoaded
                        }
                        if (localJson.isFailure) {
                            error = localJson.exceptionOrNull()?.message ?: "SleepDown JSON 解析失败"
                            aiParsing = false
                            return@fileLoaded
                        }
                        // Other JSON files still use the AI text-extraction path below.
                    }
                    val localTextPreviewResult = withContext(Dispatchers.Default) {
                        runCatching { extractAiImportTextPreview(file, context) }
                    }
                    if ((file.isLocalTextDocument || file.isIcs) && localTextPreviewResult.isFailure) {
                        error = localTextPreviewResult.exceptionOrNull()?.message ?: "文件文字提取失败"
                        aiParsing = false
                        return@fileLoaded
                    }
                    val localTextPreview = localTextPreviewResult.getOrNull()
                    val fileSummary = buildString {
                        appendLine("文件名：${file.displayName}")
                        appendLine("类型：${file.mimeType}")
                        appendLine("大小：${formatAiImportFileSize(file.bytes.size)}")
                        if (file.isIcs) appendLine("本地无法完整整理此日历，需核对重复规则并推导节次；请确认后交给 AI。")
                        if (localTextPreview != null) {
                            appendLine("本地读取：${localTextPreview.formatLabel}")
                            appendLine()
                            appendLine("本地提取预览：")
                            append(localTextPreview.text.take(60_000))
                        }
                    }
                    val previewResult = withContext(Dispatchers.Default) {
                        runCatching { renderAiImportPreviewImages(context, file) }
                    }
                    if (file.isPdf && localTextPreview == null && previewResult.isFailure) {
                        error = previewResult.exceptionOrNull()?.message ?: "PDF 页面读取失败"
                        aiParsing = false
                        return@fileLoaded
                    }
                    val previewImages = previewResult.getOrDefault(emptyList())
                    if (previewImages.isNotEmpty() && !AiProviderPresets.supportsImageInput(settings.profile)) {
                        error = if (settings.profile.id == AiProviderPresets.deepSeek.id) {
                            "当前 DeepSeek 模型只接收文字。请在 AI 设置中选择 V4.1 Flash，或改用带文字的 PDF/XLSX/CSV。"
                        } else {
                            "当前模型不支持图片输入，请换视觉模型，或上传可提取文字的 PDF/XLSX/CSV。"
                        }
                        aiParsing = false
                        return@fileLoaded
                    }
                    routeMessage = when {
                        localTextPreview != null -> "已在本机提取文字；确认后只发送文字，不上传原文件。"
                        file.isPdf -> "PDF 会在本机按页处理，AI 可读取页面并裁切放大细节；确认后才会发送所需内容。"
                        file.isImage -> "图片已在本机压缩暂存；确认后才会发送给视觉模型。"
                        else -> "文件已在本机暂存；确认后才会发送给 AI。"
                    }
                    AiEduImportProgressSession.clearActions()
                    AiEduImportProgressSession.update(
                        AiEduImportProgress(
                            routeLabel = "口令/文件导入",
                            steps = listOf("已读取文件，等待确认"),
                            userPrompt = "帮我按规则导入这份课表",
                            attachmentTitle = file.displayName,
                            pageText = fileSummary,
                            screenshotPreviews = previewImages,
                            awaitingConfirmation = true,
                            confirmActionLabel = "确认发送并解析",
                            cancelActionLabel = "取消"
                        )
                    )
                    AiEduImportProgressSession.setActions(
                        onConfirm = {
                            aiParsing = true
                            routeMessage = "正在使用 ${settings.profile.displayName} 解析 ${file.displayName}..."
                            val initial = checkNotNull(AiEduImportProgressSession.progress.value).copy(
                                steps = listOf("已读取文件", "已确认发送"),
                                requestPreview = "服务商：${settings.profile.displayName}\n模型：${settings.profile.defaultModel}\n文件：${file.displayName}"
                            )
                            AiImportTaskManager.startFileImport(
                                context = context,
                                file = file,
                                settings = settings,
                                scheduleConfig = state.config,
                                initialProgress = initial
                            )
                        },
                        onCancel = {
                            aiParsing = false
                            routeMessage = "已取消，文件没有发送给 AI。"
                        }
                    )
                    context.openRegisteredActivity(
                        TransitionRouteId.ImportToAiProgress,
                        Intent(context, AiEduImportProgressActivity::class.java)
                    )
                }
                .onFailure {
                    error = it.message ?: "文件读取失败"
                    aiParsing = false
                    AiEduImportProgressSession.update(
                        AiEduImportProgress(
                            routeLabel = "口令/文件导入",
                            steps = listOf("准备读取文件", "文件读取失败"),
                            requestPreview = "服务商：${settings.profile.displayName}\n模型：${settings.profile.defaultModel}",
                            error = it.message ?: "文件读取失败",
                            finished = true
                        )
                    )
                }
        }
    }
    fun prepareImportFiles(uris: List<Uri>) {
        val selected = uris.distinct()
        if (selected.isEmpty()) return
        if (selected.size == 1) { prepareImportFile(selected.single()); return }
        val settings = AiImportSettingsStore.load(context)
        aiSettings = settings
        error = null
        routeMessage = null
        aiParsing = true
        scope.launch {
            runCatching {
                val files = loadAiImportFiles(context, selected)
                val prepared = prepareAiImportBatch(context, files)
                require(prepared.images.isEmpty() || AiProviderPresets.supportsImageInput(settings.profile)) {
                    "这组文件包含图片，请先选择支持图片输入的模型"
                }
                selectedFileName = "${files.size} 个文件"
                val initial = AiEduImportProgress(routeLabel = "文件导入", steps = listOf("已读取 ${files.size} 个文件，等待确认"),
                    userPrompt = "综合这些文件，核对并导入完整课表", attachmentTitle = files.joinToString("、") { it.displayName },
                    pageText = prepared.text, screenshotPreviews = prepared.images, awaitingConfirmation = true,
                    confirmActionLabel = "确认发送并解析", cancelActionLabel = "取消")
                AiEduImportProgressSession.clearActions()
                AiEduImportProgressSession.update(initial)
                AiEduImportProgressSession.setActions(onConfirm = {
                    AiImportTaskManager.startFilesImport(context, files, settings, state.config,
                        checkNotNull(AiEduImportProgressSession.progress.value).copy(steps = listOf("已确认发送 ${files.size} 个文件")))
                }, onCancel = { aiParsing = false; routeMessage = "已取消，文件没有发送给 AI。" })
                context.openRegisteredActivity(TransitionRouteId.ImportToAiProgress, Intent(context, AiEduImportProgressActivity::class.java))
            }.onFailure { error = it.message ?: "文件读取失败"; aiParsing = false }
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        prepareImportFiles(uris)
    }
    val icsFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::prepareImportFile)
    }
    LaunchedEffect(initialFileUri, initialFileUris) {
        (listOfNotNull(initialFileUri) + initialFileUris).distinct().takeIf { it.isNotEmpty() }?.let { uris ->
            onInitialFileConsumed()
            prepareImportFiles(uris)
        }
    }
    fun parseDraft() {
        if (aiParsing) return
        val result = ScheduleImportParser.parse(jsonText, state.config, state.periods)
        result.onSuccess {
            error = null
            onParsed(it)
        }.onFailure { localError ->
            val shortCode = CloudShortCode.extractCode(jsonText)
            if (shortCode != null) {
                if (aiParsing) return@onFailure
                error = null
                routeMessage = "正在从云端获取短口令课表…"
                aiParsing = true
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) { CloudShortCode.resolve(shortCode) }
                    }.onSuccess { payload ->
                        runCatching {
                            withContext(Dispatchers.Default) {
                                ScheduleImportParser.parse(payload, state.config, state.periods).getOrThrow()
                            }
                        }.onSuccess { draft ->
                            aiParsing = false
                            routeMessage = null
                            error = null
                            onParsed(draft)
                        }.onFailure { parseError ->
                            aiParsing = false
                            routeMessage = null
                            error = parseError.message ?: "短口令课表解析失败"
                        }
                    }.onFailure { networkError ->
                        aiParsing = false
                        routeMessage = null
                        error = networkError.message ?: "短口令获取失败"
                    }
                }
                return@onFailure
            }

            val request = manualShareCodeRequest(jsonText)
            if (request != null) {
                error = null
                aiParsing = true
                manualToolRequest = request
                return@onFailure
            }

            val latestSettings = AiImportSettingsStore.load(context)
            aiSettings = latestSettings
            if (latestSettings.hasCredentialConfiguration() && jsonText.isNotBlank()) {
                error = null
                showAiTokenRepairPrompt = true
            } else {
                error = localError.message ?: "口令解析失败"
            }
        }
    }
    fun repairTokenWithAi() {
        if (aiParsing) return
        val settings = AiImportSettingsStore.load(context)
        aiSettings = settings
        showAiTokenRepairPrompt = false
        aiParsing = true
        routeMessage = "课表口令已暂存，确认后才会发送给 AI。"
        AiEduImportProgressSession.clearActions()
        AiEduImportProgressSession.update(
            AiEduImportProgress(
                routeLabel = "口令/文件导入",
                steps = listOf("本地口令校验未通过", "已暂存，等待确认"),
                userPrompt = "帮我按规则整理并导入这份课表",
                attachmentTitle = "课表口令文本",
                pageText = jsonText.take(40_000),
                awaitingConfirmation = true,
                confirmActionLabel = "确认发送并解析",
                cancelActionLabel = "取消"
            )
        )
        AiEduImportProgressSession.setActions(
            onConfirm = {
                routeMessage = "正在使用 ${settings.profile.displayName} 整理课表口令..."
                val repairInput = buildString {
                    appendLine("下面是一个格式不完整或不规范的 SleepDown 课程表口令。")
                    appendLine("请理解其中的课程信息，严格按照 SleepDown 课表导入协议整理并只返回可导入结果。")
                    appendLine()
                    append(jsonText)
                }
                val initial = checkNotNull(AiEduImportProgressSession.progress.value).copy(
                    steps = listOf("本地口令校验未通过", "已确认发送"),
                    requestPreview = "服务商：${settings.profile.displayName}\n模型：${settings.profile.defaultModel}\n输入：用户粘贴的非标准课表口令"
                )
                AiImportTaskManager.startTextImport(
                    context = context,
                    text = repairInput,
                    sourceName = "手动粘贴的非标准课表口令",
                    settings = settings,
                    scheduleConfig = state.config,
                    initialProgress = initial
                )
            },
            onCancel = {
                aiParsing = false
                routeMessage = "已取消，课表口令没有发送给 AI。"
            }
        )
        context.openRegisteredActivity(
            TransitionRouteId.ImportToAiProgress,
            Intent(context, AiEduImportProgressActivity::class.java)
        )
    }
    LaunchedEffect(inlinePreview != null, jsonText, state.loaded) {
        if (inlinePreview == null || inlineHasPreview || !state.loaded || jsonText.isBlank() || aiParsing) {
            return@LaunchedEffect
        }
        delay(300)
        val text = jsonText
        val local = withContext(Dispatchers.Default) { ScheduleImportParser.parse(text, state.config, state.periods) }
        if (aiParsing || jsonText != text) return@LaunchedEffect
        local.onSuccess {
            error = null
            onParsed(it)
        }.onFailure {
            // Plain bare codes can still be incomplete while typing. Only automatically
            // resolve an unambiguously tagged cloud or sharing code.
            if (CloudShortCode.extractCode(text) != null ||
                isLabelledShareCode(text)) {
                parseDraft()
            }
        }
    }
    if (inlineFormOverride != null && inlinePreview != null) {
        inlineFormOverride(
            InlineRegularImportHostState(
                text = jsonText,
                onTextChange = {
                    jsonText = it
                    error = null
                    routeMessage = null
                    onInlineTextChange(it)
                },
                enabled = state.loaded && !aiParsing && !inlineSubmitting,
                resolving = aiParsing,
                hasPreview = inlineHasPreview,
                message = error ?: routeMessage,
                hasError = error != null,
                selectedFileName = selectedFileName,
                onParse = ::parseDraft,
                onUpload = {
                    backgroundPermissionGate.continueWithPermissionTip { fileLauncher.launch(arrayOf("*/*")) }
                },
                preview = { inlinePreview {} },
            ),
        )
    } else if (inlinePreview != null) {
        InlineRegularImportForm(
            config = state.config,
            text = jsonText,
            onTextChange = {
                jsonText = it
                error = null
                routeMessage = null
                onInlineTextChange(it)
            },
            enabled = state.loaded && !aiParsing && !inlineSubmitting,
            resolving = aiParsing,
            hasPreview = inlineHasPreview,
            message = error ?: routeMessage,
            hasError = error != null,
            onParse = ::parseDraft,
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
        selectedMode = selectedMode,
        onModeSelected = {
            selectedMode = it
            error = null
        },
        aiSettings = aiSettings,
        onRefreshSettings = { aiSettings = AiImportSettingsStore.load(context) },
        jsonText = jsonText,
        onJsonTextChange = { jsonText = it },
        onCopyPrompt = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SleepDown 课表口令提示词", SchedulePromptBuilder.buildTokenPrompt()))
        },
        onCleanText = { jsonText = ScheduleImportParser.cleanMarkdown(jsonText) },
        selectedFileName = selectedFileName,
        routeMessage = routeMessage,
        error = error,
        aiParsing = aiParsing,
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
            when (selectedMode) {
                0 -> parseDraft()
                1 -> icsFileLauncher.launch(
                    arrayOf("text/calendar", "application/ics", "application/octet-stream")
                )
                else -> if (!aiParsing) {
                    backgroundPermissionGate.continueWithPermissionTip {
                        // Some document providers report office files as application/octet-stream;
                        // validate the real extension/MIME after selection instead of hiding them here.
                        fileLauncher.launch(arrayOf("*/*"))
                    }
                }
            }
        }
    )

    if (showAiTokenRepairPrompt) {
        LiquidAlertDialog(
            title = "口令格式不完整",
            message = "本地校验无法识别这段口令。是否使用当前配置的 ${aiSettings.profile.displayName} 整理课程信息后再次导入？",
            actions = listOf(
                LiquidAlertAction(
                    "取消",
                    LiquidAlertActionStyle.Cancel,
                    onClick = { showAiTokenRepairPrompt = false }
                ),
                LiquidAlertAction(
                    "交给 AI 整理",
                    LiquidAlertActionStyle.Primary,
                    onClick = {
                        backgroundPermissionGate.continueWithPermissionTip(::repairTokenWithAi)
                    }
                )
            ),
            config = state.config,
            onDismissRequest = { showAiTokenRepairPrompt = false }
        )
    }
    AiImportBackgroundPermissionTip(
        state = backgroundPermissionGate,
        backdrop = backdrop,
        config = state.config
    )
}
