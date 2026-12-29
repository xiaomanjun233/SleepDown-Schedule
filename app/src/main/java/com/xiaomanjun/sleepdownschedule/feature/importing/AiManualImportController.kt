package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialPlanner
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.hasCredentialConfiguration
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.CanonicalScheduleJson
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

/** Only the general file picker may offer AI confirmation for an external calendar. */
internal fun parseCalendarLocally(
    bytes: ByteArray,
    config: ScheduleConfigEntity,
    localCalendarOnly: Boolean,
    aiConfigured: Boolean,
): Result<ImportDraft>? {
    if (!localCalendarOnly && aiConfigured && !IcsScheduleCodec.isSleepDown(bytes)) return null
    return IcsScheduleCodec.parse(bytes, config)
}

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
            AppComponentNames.intentFor(context, AppComponentNames.AiEduImportProgressActivity)
                .putExtra(AiImportTaskManager.EXTRA_TASK_ID, progress.taskId)
        )
    }

    fun prepareImportFile(
        uri: Uri,
        config: ScheduleConfigEntity,
        inlineMode: Boolean,
        onParsed: (ImportDraft) -> Unit,
        localCalendarOnly: Boolean = false,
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
                    if (localCalendarOnly || file.isIcs) {
                        val parsed = withContext(Dispatchers.Default) {
                            parseCalendarLocally(file.bytes, config, localCalendarOnly, settings.hasCredentialConfiguration())
                        }
                        if (parsed != null) {
                            if (parsed.isSuccess) {
                                showLocallyParsedFile(parsed.getOrThrow(), file.displayName, inlineMode, onParsed)
                            } else {
                                error = parsed.exceptionOrNull()?.message ?: context.getString(R.string.import_ics_incomplete)
                                aiParsing = false
                            }
                            return@fileLoaded
                        }
                        // External calendars without SleepDown period metadata go through AI confirmation
                        // when AI is configured so the model can infer period + break timeSlots from slot proportions.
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
                    val provider = settings.toProviderConfig().normalizedForRequest()
                    val plannedResult = withContext(Dispatchers.Default) {
                        runCatching { AiMaterialPlanner.plan(context, listOf(file), provider) }
                    }
                    if (plannedResult.isFailure) {
                        val failure = plannedResult.exceptionOrNull()
                        error = when {
                            file.isImage && (!provider.supportsVision || provider.inputMode == AiInputMode.TEXT_ONLY) ->
                                if (settings.profile.id == AiProviderPresets.deepSeek.id) {
                                    context.getString(R.string.import_deepseek_no_image)
                                } else {
                                    context.getString(R.string.import_model_no_image)
                                }
                            file.isPdf && (!provider.supportsVision || provider.inputMode == AiInputMode.TEXT_ONLY) ->
                                context.getString(R.string.import_pdf_unsupported)
                            else -> failure?.message ?: context.getString(
                                if (file.isPdf) R.string.import_pdf_render_failed else R.string.import_file_read_failed
                            )
                        }
                        aiParsing = false
                        return@fileLoaded
                    }
                    val planned = plannedResult.getOrThrow()
                    routeMessage = planned.routeMessage
                    val confirmationId = AiEduImportProgressSession.beginConfirmation(
                        progress = AiEduImportProgress(
                            routeLabel = context.getString(R.string.import_manual_title),
                            steps = listOf(context.getString(R.string.import_step_file_ready)),
                            userPrompt = context.getString(R.string.import_history_default_prompt),
                            attachmentTitle = file.displayName,
                            pageText = planned.previewText,
                            screenshotPreviews = planned.previewImages,
                            confirmationMessage = planned.confirmationMessage,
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
                        AppComponentNames.intentFor(context, AppComponentNames.AiEduImportProgressActivity)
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
                val provider = settings.toProviderConfig().normalizedForRequest()
                val planned = withContext(Dispatchers.Default) {
                    AiMaterialPlanner.plan(context, files, provider)
                }
                selectedFileName = context.getString(R.string.import_batch_count, files.size)
                val initial = AiEduImportProgress(
                    routeLabel = context.getString(R.string.import_local_file_route),
                    steps = listOf(context.getString(R.string.import_batch_step_ready, files.size)),
                    userPrompt = "综合这些文件，核对并导入完整课表",
                    attachmentTitle = files.joinToString(context.getString(R.string.list_separator)) { it.displayName },
                    pageText = planned.previewText,
                    screenshotPreviews = planned.previewImages,
                    confirmationMessage = planned.confirmationMessage,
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
                    AppComponentNames.intentFor(context, AppComponentNames.AiEduImportProgressActivity)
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
            AppComponentNames.intentFor(context, AppComponentNames.AiEduImportProgressActivity)
                .putExtra(AiImportTaskManager.EXTRA_TASK_ID, confirmationId)
        )
    }
}
