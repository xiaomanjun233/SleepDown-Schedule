package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.AiEduImportProgressActivity
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.files.extractAiImportTextPreview
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.files.prepareAiImportBatch
import com.xiaomanjun.sleepdownschedule.feature.ai.files.renderAiImportPreviewImages
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.hasCredentialConfiguration
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns single-file and multi-file preparation, local ICS/JSON/short-code/share-code parsing,
 * and AI confirmation launch for [NormalizedAiManualImportScreen].
 */
@Stable
internal class AiManualImportController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var jsonText by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var routeMessage by mutableStateOf<String?>(null)
    var selectedFileName by mutableStateOf<String?>(null)
    var aiParsing by mutableStateOf(false)
    var manualToolRequest by mutableStateOf<ManualShiguangToolRequest?>(null)
    var showAiTokenRepairPrompt by mutableStateOf(false)
    var selectedMode by mutableIntStateOf(0)
    var aiSettings by mutableStateOf(AiImportSettingsStore.load(context))

    fun applyCompletedTaskProgress(completed: AiEduImportProgress) {
        aiParsing = false
        routeMessage = completed.liveSummary.ifBlank { completed.steps.lastOrNull().orEmpty() }
        error = completed.error
    }

    fun updateText(value: String) {
        jsonText = value
        error = null
        routeMessage = null
    }

    fun onManualShareCodeFailure(message: String) {
        aiParsing = false
        manualToolRequest = null
        error = message
    }

    fun onManualShareCodeParsed(draft: ImportDraft, onParsed: (ImportDraft) -> Unit) {
        manualToolRequest = null
        aiParsing = false
        error = null
        onParsed(draft)
    }

    private suspend fun showLocallyParsedFile(
        draft: ImportDraft,
        fileName: String,
        inlineMode: Boolean,
        onParsed: (ImportDraft) -> Unit,
    ) {
        if (!inlineMode) {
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

    fun prepareImportFile(
        uri: Uri,
        config: ScheduleConfigEntity,
        inlineMode: Boolean,
        onParsed: (ImportDraft) -> Unit,
    ) {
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
                        val parsed = IcsScheduleCodec.parse(file.bytes, config)
                        if (parsed.isSuccess) {
                            showLocallyParsedFile(parsed.getOrThrow(), file.displayName, inlineMode, onParsed)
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
                                else ScheduleImportParser.parseStoredDraft(text, config).getOrThrow()
                            }
                        }
                        val localDraft = localJson.getOrNull()
                        if (localDraft != null) {
                            showLocallyParsedFile(localDraft, file.displayName, inlineMode, onParsed)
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
                    AiEduImportProgressSession.beginConfirmation(
                        progress = AiEduImportProgress(
                            routeLabel = "口令/文件导入",
                            steps = listOf("已读取文件，等待确认"),
                            userPrompt = "帮我按规则导入这份课表",
                            attachmentTitle = file.displayName,
                            pageText = fileSummary,
                            screenshotPreviews = previewImages,
                            awaitingConfirmation = true,
                            confirmActionLabel = "确认发送并解析",
                            cancelActionLabel = "取消"
                        ),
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
                                scheduleConfig = config,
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

    fun prepareImportFiles(
        uris: List<Uri>,
        config: ScheduleConfigEntity,
        inlineMode: Boolean,
        onParsed: (ImportDraft) -> Unit,
    ) {
        val selected = uris.distinct()
        if (selected.isEmpty()) return
        if (selected.size == 1) {
            prepareImportFile(selected.single(), config, inlineMode, onParsed)
            return
        }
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
                val initial = AiEduImportProgress(
                    routeLabel = "文件导入",
                    steps = listOf("已读取 ${files.size} 个文件，等待确认"),
                    userPrompt = "综合这些文件，核对并导入完整课表",
                    attachmentTitle = files.joinToString("、") { it.displayName },
                    pageText = prepared.text,
                    screenshotPreviews = prepared.images,
                    awaitingConfirmation = true,
                    confirmActionLabel = "确认发送并解析",
                    cancelActionLabel = "取消"
                )
                AiEduImportProgressSession.beginConfirmation(
                    progress = initial,
                    onConfirm = {
                        AiImportTaskManager.startFilesImport(
                            context,
                            files,
                            settings,
                            config,
                            checkNotNull(AiEduImportProgressSession.progress.value)
                                .copy(steps = listOf("已确认发送 ${files.size} 个文件"))
                        )
                    },
                    onCancel = { aiParsing = false; routeMessage = "已取消，文件没有发送给 AI。" }
                )
                context.openRegisteredActivity(
                    TransitionRouteId.ImportToAiProgress,
                    Intent(context, AiEduImportProgressActivity::class.java)
                )
            }.onFailure { error = it.message ?: "文件读取失败"; aiParsing = false }
        }
    }

    fun parseDraft(
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        onParsed: (ImportDraft) -> Unit,
    ) {
        if (aiParsing) return
        val result = ScheduleImportParser.parse(jsonText, config, periods)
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
                                ScheduleImportParser.parse(payload, config, periods).getOrThrow()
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

    fun repairTokenWithAi(config: ScheduleConfigEntity) {
        if (aiParsing) return
        val settings = AiImportSettingsStore.load(context)
        aiSettings = settings
        showAiTokenRepairPrompt = false
        aiParsing = true
        routeMessage = "课表口令已暂存，确认后才会发送给 AI。"
        AiEduImportProgressSession.beginConfirmation(
            progress = AiEduImportProgress(
                routeLabel = "口令/文件导入",
                steps = listOf("本地口令校验未通过", "已暂存，等待确认"),
                userPrompt = "帮我按规则整理并导入这份课表",
                attachmentTitle = "课表口令文本",
                pageText = jsonText.take(40_000),
                awaitingConfirmation = true,
                confirmActionLabel = "确认发送并解析",
                cancelActionLabel = "取消"
            ),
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
                    scheduleConfig = config,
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
}
