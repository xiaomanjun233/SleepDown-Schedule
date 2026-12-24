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
import com.xiaomanjun.sleepdownschedule.R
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
                routeLabel = context.getString(R.string.import_local_file_route),
                steps = listOf(context.getString(R.string.import_local_file_step)),
                attachmentTitle = fileName,
                userPrompt = context.getString(R.string.import_local_file_prompt),
                liveSummary = context.getString(R.string.import_local_file_summary, draft.courses.size),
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
            progress = if (historySaved) progress else progress.copy(
                checkpointNotice = context.getString(R.string.import_history_save_failed_read)
            ),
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
                            error = parsed.exceptionOrNull()?.message ?: context.getString(R.string.import_ics_incomplete)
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
                            error = localJson.exceptionOrNull()?.message ?: context.getString(R.string.import_json_parse_failed)
                            aiParsing = false
                            return@fileLoaded
                        }
                        // Other JSON files still use the AI text-extraction path below.
                    }
                    val localTextPreviewResult = withContext(Dispatchers.Default) {
                        runCatching { extractAiImportTextPreview(file, context) }
                    }
                    if ((file.isLocalTextDocument || file.isIcs) && localTextPreviewResult.isFailure) {
                        error = localTextPreviewResult.exceptionOrNull()?.message ?: context.getString(R.string.import_text_extract_failed)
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
                        error = previewResult.exceptionOrNull()?.message ?: context.getString(R.string.import_pdf_render_failed)
                        aiParsing = false
                        return@fileLoaded
                    }
                    val previewImages = previewResult.getOrDefault(emptyList())
                    if (previewImages.isNotEmpty() && !AiProviderPresets.supportsImageInput(settings.profile)) {
                        error = if (settings.profile.id == AiProviderPresets.deepSeek.id) {
                            context.getString(R.string.import_deepseek_no_image)
                        } else {
                            context.getString(R.string.import_model_no_image)
                        }
                        aiParsing = false
                        return@fileLoaded
                    }
                    routeMessage = when {
                        localTextPreview != null -> context.getString(R.string.import_route_text_only)
                        file.isPdf -> context.getString(R.string.import_route_pdf_local)
                        file.isImage -> context.getString(R.string.import_route_image_local)
                        else -> context.getString(R.string.import_route_file_local)
                    }
                    val confirmationId = AiEduImportProgressSession.beginConfirmation(
                        progress = AiEduImportProgress(
                            routeLabel = context.getString(R.string.import_manual_title),
                            steps = listOf(context.getString(R.string.import_step_file_ready)),
                            userPrompt = context.getString(R.string.import_history_default_prompt),
                            attachmentTitle = file.displayName,
                            pageText = fileSummary,
                            screenshotPreviews = previewImages,
                            awaitingConfirmation = true,
                            confirmActionLabel = context.getString(R.string.import_confirm_send_action),
                            cancelActionLabel = context.getString(R.string.action_cancel)
                        ),
                        onConfirm = { confirmed ->
                            aiParsing = true
                            routeMessage = context.getString(
                                R.string.import_parsing_file_with,
                                settings.profile.displayName,
                                file.displayName
                            )
                            val initial = confirmed.copy(
                                steps = listOf(
                                    context.getString(R.string.import_step_file_loaded),
                                    context.getString(R.string.import_step_confirmed)
                                ),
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
                            routeMessage = context.getString(R.string.import_cancelled_file)
                        }
                    )
                    context.openRegisteredActivity(
                        TransitionRouteId.ImportToAiProgress,
                        Intent(context, AiEduImportProgressActivity::class.java)
                            .putExtra(AiImportTaskManager.EXTRA_TASK_ID, confirmationId)
                    )
                }
                .onFailure {
                    error = it.message ?: context.getString(R.string.import_file_read_failed)
                    aiParsing = false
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
                    context.getString(R.string.import_batch_no_image)
                }
                selectedFileName = context.getString(R.string.import_batch_count, files.size)
                val initial = AiEduImportProgress(
                    routeLabel = context.getString(R.string.import_local_file_route),
                    steps = listOf(context.getString(R.string.import_batch_step_ready, files.size)),
                    userPrompt = "综合这些文件，核对并导入完整课表",
                    attachmentTitle = files.joinToString(context.getString(R.string.list_separator)) { it.displayName },
                    pageText = prepared.text,
                    screenshotPreviews = prepared.images,
                    awaitingConfirmation = true,
                    confirmActionLabel = context.getString(R.string.import_confirm_send_action),
                    cancelActionLabel = context.getString(R.string.action_cancel)
                )
                val confirmationId = AiEduImportProgressSession.beginConfirmation(
                    progress = initial,
                    onConfirm = { confirmed ->
                        AiImportTaskManager.startFilesImport(
                            context,
                            files,
                            settings,
                            config,
                            confirmed
                                .copy(steps = listOf(context.getString(R.string.import_batch_step_confirmed, files.size)))
                        )
                    },
                    onCancel = { aiParsing = false; routeMessage = context.getString(R.string.import_cancelled_file) }
                )
                context.openRegisteredActivity(
                    TransitionRouteId.ImportToAiProgress,
                    Intent(context, AiEduImportProgressActivity::class.java)
                        .putExtra(AiImportTaskManager.EXTRA_TASK_ID, confirmationId)
                )
            }.onFailure { error = it.message ?: context.getString(R.string.import_file_read_failed); aiParsing = false }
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
                routeMessage = context.getString(R.string.import_short_code_fetching)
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
                            error = parseError.message ?: context.getString(R.string.import_short_code_parse_failed)
                        }
                    }.onFailure { networkError ->
                        aiParsing = false
                        routeMessage = null
                        error = networkError.message ?: context.getString(R.string.import_short_code_fetch_failed)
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
                error = localError.message ?: context.getString(R.string.import_code_parse_failed)
            }
        }
    }

    fun repairTokenWithAi(config: ScheduleConfigEntity) {
        if (aiParsing) return
        val settings = AiImportSettingsStore.load(context)
        aiSettings = settings
        showAiTokenRepairPrompt = false
        aiParsing = true
        routeMessage = context.getString(R.string.import_token_staged)
        val token = jsonText
        val confirmationId = AiEduImportProgressSession.beginConfirmation(
            progress = AiEduImportProgress(
                routeLabel = context.getString(R.string.import_manual_title),
                steps = listOf(
                    context.getString(R.string.import_token_step_failed),
                    context.getString(R.string.import_token_step_staged)
                ),
                userPrompt = "帮我按规则整理并导入这份课表",
                attachmentTitle = context.getString(R.string.import_token_attachment),
                pageText = token.take(40_000),
                awaitingConfirmation = true,
                confirmActionLabel = context.getString(R.string.import_confirm_send_action),
                cancelActionLabel = context.getString(R.string.action_cancel)
            ),
            onConfirm = { confirmed ->
                routeMessage = context.getString(R.string.import_token_repairing, settings.profile.displayName)
                val repairInput = buildString {
                    appendLine("下面是一个格式不完整或不规范的 SleepDown 课程表口令。")
                    appendLine("请理解其中的课程信息，严格按照 SleepDown 课表导入协议整理并只返回可导入结果。")
                    appendLine()
                    append(token)
                }
                val initial = confirmed.copy(
                    steps = listOf(
                        context.getString(R.string.import_token_step_failed),
                        context.getString(R.string.import_step_confirmed)
                    ),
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
                routeMessage = context.getString(R.string.import_cancelled_token)
            }
        )
        context.openRegisteredActivity(
            TransitionRouteId.ImportToAiProgress,
            Intent(context, AiEduImportProgressActivity::class.java)
                .putExtra(AiImportTaskManager.EXTRA_TASK_ID, confirmationId)
        )
    }
}
