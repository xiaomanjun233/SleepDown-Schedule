package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.*
import android.app.ActivityManager
import android.content.Context
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile


class AiScheduleImportService(
    private val context: Context,
    private val interaction: AiImportInteraction? = null
) {
    internal suspend fun parseScheduleFiles(
        files: List<AiImportFile>, settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit, onReasoningUpdate: (String) -> Unit = {},
        quotaActionId: String? = null
    ): Result<AiScheduleImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val prepared = prepareAiImportBatch(context, files)
            withManagedAiFailover(
                context,
                settings,
                requiresVision = prepared.images.isNotEmpty(),
                quotaKind = FreeAiQuotaKind.IMPORT,
                quotaActionId = quotaActionId,
                consumeQuota = false
            ) { candidate, attempt ->
                interaction?.checkActive()
                require(candidate.hasCredentialConfiguration()) { "请先配置 AI 账号" }
                val config = candidate.toProviderConfig().normalizedForRequest()
                require(config.supportsVision || prepared.images.isEmpty()) { "这组文件含图片，请选择支持图片输入的模型" }
                require(config.inputMode != AiInputMode.TEXT_ONLY || prepared.images.isEmpty()) { "当前仅本地文本模式无法解析图片" }
                val input = prepared.input()
                val network = input.networkContext(context, "FILES", { attempt.observe(it); onHttpPhase(it) },
                    onReasoningUpdate = { if (it.isNotBlank()) attempt.commit(); onReasoningUpdate(it) })
                AiMaterialWorkspace.fromFiles(context, files).use { materials ->
                    materials.taskWorkspace = AiTaskWorkspace(context, checkActive = { interaction?.checkActive() })
                    val request = network.copy(interaction = interaction, materials = materials)
                    val result = if (config.endpointStyle == AiEndpointStyle.RESPONSES)
                        OpenAiResponsesProvider().parseSchedule(config, input, request)
                    else OpenAiCompatibleChatProvider().parseSchedule(config, input, request)
                    AiScheduleImportResult(result.content, "已在本机整理 ${files.size} 个文件，可逐文件读取及放大核对。",
                        rawOutput = result.content, reasoningOutput = result.reasoning, managedRouteId = candidate.managedRouteId)
                }
            }
        }
    }

    suspend fun parseScheduleFile(
        file: AiImportFile,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {},
        quotaActionId: String? = null
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                withManagedAiFailover(
                    context,
                    settings,
                    requiresVision = file.isImage || (file.isPdf && extractAiImportTextPreview(file, context) == null),
                    quotaKind = FreeAiQuotaKind.IMPORT,
                    quotaActionId = quotaActionId,
                    consumeQuota = false
                ) { candidate, attempt ->
                    interaction?.checkActive()
                    val phases: (AiImportHttpPhase) -> Unit = { attempt.observe(it); onHttpPhase(it) }
                    val reasoning: (String) -> Unit = { if (it.isNotBlank()) attempt.commit(); onReasoningUpdate(it) }
                    parseScheduleFileOnce(file, candidate, phases, reasoning).getOrThrow()
                        .copy(managedRouteId = candidate.managedRouteId)
                }
            }
        }
    }

    private suspend fun parseScheduleFileOnce(
        file: AiImportFile,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {}
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                require(settings.hasCredentialConfiguration()) { "请先在设置中配置 AI API Key" }
                require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
                require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
                require(file.bytes.size <= MaxAiImportFileBytes) { "文件不能超过 20MB" }
                val config = settings.toProviderConfig().normalizedForRequest()
                val preprocess = DefaultScheduleFilePreprocessor(context).preprocess(file, config)
                val input = preprocess.toScheduleInput(file)
                val networkContext = input.networkContext(
                    context,
                    if (file.isImage) "IMAGE" else "FILE",
                    onHttpPhase,
                    onReasoningUpdate = onReasoningUpdate
                )
                val result = AiMaterialWorkspace.fromFile(context, file).use { materials ->
                    materials.taskWorkspace = AiTaskWorkspace(context, checkActive = { interaction?.checkActive() })
                    val requestContext = networkContext.copy(interaction = interaction, materials = materials)
                    when {
                        config.endpointStyle == AiEndpointStyle.RESPONSES -> OpenAiResponsesProvider().parseSchedule(config, input, requestContext)
                        else -> OpenAiCompatibleChatProvider().parseSchedule(config, input, requestContext)
                    }
                }
                AiScheduleImportResult(
                    output = result.content,
                    routeMessage = preprocess.routeMessage,
                    rawOutput = result.content,
                    reasoningOutput = result.reasoning
                )
            }
        }
    }

    suspend fun parseScheduleText(
        text: String,
        sourceName: String,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {},
        quotaActionId: String? = null
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                withManagedAiFailover(
                    context,
                    settings,
                    requiresVision = false,
                    quotaKind = FreeAiQuotaKind.IMPORT,
                    quotaActionId = quotaActionId,
                    consumeQuota = false
                ) { candidate, attempt ->
                    interaction?.checkActive()
                    val phases: (AiImportHttpPhase) -> Unit = { attempt.observe(it); onHttpPhase(it) }
                    val reasoning: (String) -> Unit = { if (it.isNotBlank()) attempt.commit(); onReasoningUpdate(it) }
                    parseScheduleTextOnce(text, sourceName, candidate, phases, reasoning).getOrThrow()
                        .copy(managedRouteId = candidate.managedRouteId)
                }
            }
        }
    }

    private suspend fun parseScheduleTextOnce(
        text: String,
        sourceName: String,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {}
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                require(settings.hasCredentialConfiguration()) { "请先在设置中配置 AI API Key" }
                require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
                require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
                val cleaned = text.trim().take(60_000)
                require(cleaned.count { !it.isWhitespace() } >= 40) { "当前页面可提取文本太少，请确认已经进入课表页面" }
                val config = settings.toProviderConfig().normalizedForRequest()
                val input = AiScheduleInput.ExtractedText(cleaned, sourceName)
                val networkContext = input.networkContext(context, "TEXT", onHttpPhase, onReasoningUpdate = onReasoningUpdate)
                    .copy(materials = AiMaterialWorkspace(sourceName, cleaned, 0))
                val result = checkNotNull(networkContext.materials).use { materials ->
                    materials.taskWorkspace = AiTaskWorkspace(context, checkActive = { interaction?.checkActive() })
                    when {
                    config.endpointStyle == AiEndpointStyle.RESPONSES -> OpenAiResponsesProvider().parseSchedule(config, input, networkContext.copy(interaction = interaction))
                    else -> OpenAiCompatibleChatProvider().parseSchedule(config, input, networkContext.copy(interaction = interaction))
                    }
                }
                AiScheduleImportResult(
                    output = result.content,
                    routeMessage = "已提取当前教务页面文本，使用 AI 解析。",
                    rawOutput = result.content,
                    reasoningOutput = result.reasoning
                )
            }
        }
    }

    internal suspend fun parseScheduleCapturedPage(
        text: String,
        screenshots: List<RenderedPageImage>,
        sourceName: String,
        warnings: List<String>,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {},
        readCurrentPage: (() -> String)? = null,
        eduWorkspace: AiEduWorkspace? = null,
        quotaActionId: String? = null
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                eduWorkspace?.bindQuotaConsumer(
                    isManagedFree = AiProviderPresets.isManagedFreeId(settings.profile.id),
                    actionId = quotaActionId
                )
                withManagedAiFailover(
                    context,
                    settings,
                    requiresVision = screenshots.isNotEmpty(),
                    quotaKind = FreeAiQuotaKind.IMPORT,
                    quotaActionId = quotaActionId,
                    consumeQuota = false
                ) { candidate, attempt ->
                    interaction?.checkActive()
                    val phases: (AiImportHttpPhase) -> Unit = { attempt.observe(it); onHttpPhase(it) }
                    val reasoning: (String) -> Unit = { if (it.isNotBlank()) attempt.commit(); onReasoningUpdate(it) }
                    parseScheduleCapturedPageOnce(text, screenshots, sourceName, warnings, candidate, phases, reasoning, readCurrentPage, eduWorkspace).getOrThrow()
                        .copy(managedRouteId = candidate.managedRouteId)
                }
            }
        }
    }

    private suspend fun parseScheduleCapturedPageOnce(
        text: String,
        screenshots: List<RenderedPageImage>,
        sourceName: String,
        warnings: List<String>,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit,
        onReasoningUpdate: (String) -> Unit = {},
        readCurrentPage: (() -> String)? = null,
        eduWorkspace: AiEduWorkspace? = null
    ): Result<AiScheduleImportResult> {
        return withContext(Dispatchers.IO) {
            runCatching {
                require(settings.hasCredentialConfiguration()) { "请先在设置中配置 AI API Key" }
                require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
                require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
                val cleaned = text.trim().take(60_000)
                val config = settings.toProviderConfig().normalizedForRequest()
                if (screenshots.isNotEmpty()) {
                    require(config.supportsVision) {
                        "当前模型无法识别截图，请换视觉模型，或手动进入可复制文本课表页后重试。"
                    }
                } else {
                    require(cleaned.count { !it.isWhitespace() } >= 40) { "当前页面可提取文本太少，请确认已经进入课表页面" }
                }
                val input = if (screenshots.isEmpty()) {
                    AiScheduleInput.ExtractedText(cleaned, sourceName)
                } else {
                    AiScheduleInput.CapturedPage(cleaned, screenshots, sourceName, warnings)
                }
                val networkContext = input.networkContext(
                    context,
                    inputType = if (eduWorkspace != null) "EDU_WORKSPACE" else "CAPTURED_PAGE",
                    onHttpPhase = onHttpPhase,
                    screenshotCount = screenshots.size,
                    onReasoningUpdate = onReasoningUpdate
                ).copy(
                    materials = AiMaterialWorkspace.fromPages(sourceName, cleaned, screenshots, readCurrentPage),
                    supplementalFileContext = context.takeIf { eduWorkspace != null }
                )
                val result = checkNotNull(networkContext.materials).use { materials ->
                    materials.taskWorkspace = AiTaskWorkspace(context, eduWorkspace, allowPageImages = config.supportsVision) { interaction?.checkActive() }
                    when {
                    config.endpointStyle == AiEndpointStyle.RESPONSES -> OpenAiResponsesProvider().parseSchedule(config, input, networkContext.copy(interaction = interaction))
                    else -> OpenAiCompatibleChatProvider().parseSchedule(config, input, networkContext.copy(interaction = interaction))
                    }
                }
                val routeMessage = if (eduWorkspace != null) {
                    "已由 AI 使用当前教务网页与工具核对导入资料。"
                } else if (screenshots.isEmpty()) {
                    "已提取当前教务页面文本，使用 AI 解析。"
                } else {
                    "已抓取页面文本并生成 ${screenshots.size} 张截图，交给视觉模型解析。"
                }
                AiScheduleImportResult(
                    output = result.content,
                    routeMessage = routeMessage,
                    rawOutput = result.content,
                    reasoningOutput = result.reasoning,
                    verifiedEduDraft = result.verifiedEduDraft
                )
            }
        }
    }

    internal suspend fun repairScheduleJson(
        output: String,
        failure: AiImportParseFailure,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit = {},
        onReasoningUpdate: (String) -> Unit = {}
    ): Result<AiScheduleImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasCredentialConfiguration()) { "请先在设置中配置 AI API Key" }
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            val config = settings.toProviderConfig().normalizedForRequest()
            val repairPrompt = AiImportRepairManager.buildRepairPrompt(output, failure)
            val input = AiScheduleInput.ExtractedText(repairPrompt, "上轮 AI JSON")
            val networkContext = input.networkContext(context, "REPAIR", onHttpPhase, onReasoningUpdate = onReasoningUpdate)
                .copy(interaction = interaction)
            val result = when {
                config.endpointStyle == AiEndpointStyle.RESPONSES ->
                    OpenAiResponsesProvider().parseSchedule(config, input, networkContext)
                else -> OpenAiCompatibleChatProvider().parseSchedule(config, input, networkContext)
            }
            AiScheduleImportResult(
                output = result.content,
                routeMessage = "已修复课程数据格式。",
                rawOutput = result.content,
                reasoningOutput = result.reasoning
            )
        }
    }

    internal suspend fun reviseSchedule(
        reviser: AiDraftReviser,
        draft: ImportDraft,
        instruction: String,
        history: AiEduImportProgress,
        settings: AiImportSettings,
        onHttpPhase: (AiImportHttpPhase) -> Unit = {},
        onReasoningUpdate: (String) -> Unit = {},
        onCheckpoint: (ImportDraft, String) -> Unit = { _, _ -> },
        quotaActionId: String? = null
    ): Result<AiScheduleImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasCredentialConfiguration()) { "请先在设置中配置 AI API Key" }
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            interaction?.onHttpPhase = onHttpPhase
            reviser.revise(
                context, draft, instruction, history, settings, interaction, onReasoningUpdate, onCheckpoint, quotaActionId)
        }
    }
}

private fun AiScheduleInput.networkContext(
    context: Context,
    inputType: String,
    onHttpPhase: (AiImportHttpPhase) -> Unit,
    screenshotCount: Int = 0,
    onReasoningUpdate: (String) -> Unit = {}
): AiImportNetworkContext = AiImportNetworkContext(
    inputType = inputType,
    imageCount = when (this) {
        is AiScheduleInput.ImageBase64 -> 1
        is AiScheduleInput.Images -> images.size
        is AiScheduleInput.CapturedPage -> images.size
        else -> 0
    },
    screenshotCount = screenshotCount,
    onPhase = onHttpPhase,
    onReasoningUpdate = onReasoningUpdate,
    assistantMemory = if (inputType != "REPAIR" && com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences.isMemoryEnabled(context))
        com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences.memory(context) else "",
    processImportanceProvider = { currentAiProcessImportance(context) }
)

private fun currentAiProcessImportance(context: Context): Int? = runCatching {
    context.getSystemService(ActivityManager::class.java)
        ?.runningAppProcesses
        ?.firstOrNull { it.pid == Process.myPid() }
        ?.importance
}.getOrNull()

suspend fun testAiProviderConnection(settings: AiImportSettings): Result<String> {
    return withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasCredentialConfiguration()) { "请先配置 AI API Key" }
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            val config = settings.toProviderConfig().normalizedForRequest()
            val response = if (config.endpointStyle == AiEndpointStyle.RESPONSES) {
                val body = buildJsonObject {
                    put("model", JsonPrimitive(config.model))
                    put("store", JsonPrimitive(false))
                    put("input", JsonPrimitive("请只回复 OK"))
                    putResponsesReasoning(config)
                    put("max_output_tokens", JsonPrimitive(32))
                }
                postJson(config.resolveRequestEndpoint(), config.apiKey, body.toString(), config.authType, config.providerId)
            } else {
                val body = buildJsonObject {
                    put("model", JsonPrimitive(config.model))
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", JsonPrimitive("user"))
                            put("content", JsonPrimitive("请只回复 OK"))
                        })
                    })
                    putChatSamplingAndReasoning(config)
                    if (config.usesMimoProtocol()) {
                        put("max_completion_tokens", JsonPrimitive(32))
                    } else {
                        put("max_tokens", JsonPrimitive(32))
                    }
                }
                postJson(config.resolveRequestEndpoint(), config.apiKey, body.toString(), config.authType, config.providerId)
            }
            "连接测试成功\n" + response.compactForSettingsResult()
        }
    }
}

suspend fun diagnoseAiProviderNetwork(settings: AiImportSettings): Result<String> {
    return withContext(Dispatchers.IO) {
        runCatching {
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            val config = settings.toProviderConfig().normalizedForRequest()
            val endpoint = config.resolveRequestEndpoint()
            val endpointUrl = URL(endpoint)
            val port = if (endpointUrl.port > 0) endpointUrl.port else endpointUrl.defaultPort.takeIf { it > 0 } ?: 443
            val result = StringBuilder()
            result.appendLine("接口：${redactAiUrl(endpoint)}")
            result.appendLine("模型：${config.model}")

            val addresses = runCatching { InetAddress.getAllByName(endpointUrl.host).toList() }
                .getOrElse {
                    result.appendLine("DNS：失败，${it.message.orEmpty()}")
                    return@runCatching result.toString().trim()
                }
            result.appendLine("DNS：${addresses.joinToString { it.hostAddress.orEmpty() }}")

            val tcpAddress = addresses.firstOrNull() ?: error("DNS 没有返回可用地址")
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(tcpAddress, port), 6_000)
                }
            }.onSuccess {
                result.appendLine("TCP $port：已连通 ${tcpAddress.hostAddress}")
            }.onFailure {
                result.appendLine("TCP $port：失败，${it.message.orEmpty()}")
                return@runCatching result.toString().trim()
            }

            runCatching {
                val rootUrl = URL("${endpointUrl.protocol}://${endpointUrl.host}${if (endpointUrl.port > 0) ":${endpointUrl.port}" else ""}")
                val connection = (rootUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("Accept", "application/json,text/plain,*/*")
                }
                try {
                    val status = connection.responseCode
                    result.appendLine("HTTPS：握手成功，根路径 HTTP $status")
                } finally {
                    connection.disconnect()
                }
            }.onFailure {
                result.appendLine("HTTPS：失败，${it.message.orEmpty()}")
            }

            if (!settings.hasCredentialConfiguration()) {
                result.appendLine("请求测试：跳过，未配置 API Key")
            } else {
                testAiProviderConnection(settings)
                    .onSuccess { result.appendLine("请求测试：成功") }
                    .onFailure { result.appendLine("请求测试：失败，${it.message.orEmpty()}") }
            }
            result.toString().trim()
        }
    }
}

private fun String.compactForSettingsResult(maxLength: Int = 360): String {
    val compact = replace(Regex("\\s+"), " ").trim()
    return if (compact.length <= maxLength) compact else compact.take(maxLength) + "..."
}

internal fun AiImportSettings.toProviderConfig(): AiProviderConfig {
    return AiProviderConfig(
        providerId = profile.id,
        displayName = profile.displayName,
        apiKey = apiKey,
        baseUrl = profile.baseUrl,
        model = profile.defaultModel,
        endpointStyle = profile.endpointStyle,
        structuredOutputMode = profile.structuredOutputMode,
        supportsVision = AiProviderPresets.supportsImageInput(profile),
        supportsFileUpload = profile.supportsFileUpload || profile.capabilities.supportsFileUpload,
        supportsPdfDirect = profile.supportsPdfDirect || profile.capabilities.supportsPdfFileInput,
        supportsResponses = AiProviderPresets.supportsResponses(profile),
        inputMode = profile.inputMode,
        reasoningEffort = profile.reasoningEffort,
        authType = profile.authType,
        responsesPath = profile.responsesPath,
        chatCompletionsPath = profile.chatCompletionsPath,
        contextWindowTokens = profile.contextWindowTokens,
        managedReasoningControlled = AiProviderPresets.isManagedFreeId(profile.id) &&
            profile.managedReasoningOptions != null
    )
}
