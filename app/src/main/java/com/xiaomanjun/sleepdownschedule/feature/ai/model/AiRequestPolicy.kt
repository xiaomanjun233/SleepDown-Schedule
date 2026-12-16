package com.xiaomanjun.sleepdownschedule.feature.ai.model

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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

internal object AiEndpointDiagnostics {
    @Volatile
    var forcedEndpointStyle: AiEndpointStyle? = null
}

internal fun AiProviderConfig.normalizedForRequest(): AiProviderConfig {
    if (providerId == AiProviderPresets.chatGpt.id) return copy(
        apiKey = "",
        baseUrl = "https://api.openai.com/v1",
        authType = AiAuthType.ChatGptOAuth,
        endpointStyle = AiEndpointStyle.RESPONSES,
        responsesPath = "/responses",
        supportsResponses = true,
        // Raw documents use inline input_file; OAuth never calls the Files upload endpoint.
        supportsFileUpload = true,
        supportsPdfDirect = false,
        inputMode = AiInputMode.AUTO
    )
    val useResponses = (AiEndpointDiagnostics.forcedEndpointStyle ?: endpointStyle) ==
        AiEndpointStyle.RESPONSES && supportsResponses
    val configuredPath = if (useResponses) responsesPath else chatCompletionsPath
    val normalizedBaseUrl = if (configuredPath.isBlank()) {
        // An empty path means baseUrl is already the complete endpoint supplied by the backend.
        baseUrl.trim().trimEnd('/')
    } else {
        normalizeAiBaseUrlForProvider(providerId, baseUrl)
    }
    val isMimo = usesMimoProtocol()
    val outputMode = if (providerId == AiProviderPresets.deepSeek.id || isMimo) {
        StructuredOutputMode.PROMPT_ONLY
    } else {
        structuredOutputMode
    }
    return copy(
        baseUrl = normalizedBaseUrl,
        model = if (isMimo && providerId != AiProviderPresets.dailyFree.id && model.equals("mimo-v2.5-omni", ignoreCase = true)) {
            "mimo-v2.5"
        } else {
            model
        },
        endpointStyle = if (useResponses) AiEndpointStyle.RESPONSES else AiEndpointStyle.CHAT_COMPLETIONS,
        structuredOutputMode = outputMode,
        supportsPdfDirect = (useResponses || isOfficialOpenAIBaseUrl(normalizedBaseUrl)) && supportsPdfDirect,
        // Compatible chat endpoints cannot consume a raw PDF, but the import
        // pipeline still uses this capability flag to render the PDF into page
        // images before creating the multi-modal request.
        supportsFileUpload = supportsFileUpload,
        authType = when {
            providerId == AiProviderPresets.dailyFree.id -> managedAiAuthType(normalizedBaseUrl)
            isMimo -> AiAuthType.CustomHeader
            else -> authType
        }
    )
}

internal fun isOfficialOpenAIBaseUrl(value: String): Boolean {
    val url = value.trim().trimEnd('/')
    return url.equals("https://api.openai.com/v1", ignoreCase = true)
}


internal fun JsonObjectBuilder.putChatSamplingAndReasoning(config: AiProviderConfig) {
    if (config.providerId == AiProviderPresets.dailyFree.id && config.managedReasoningControlled) {
        put("reasoning_effort", JsonPrimitive(config.reasoningEffort.apiValue))
        return
    }
    if (config.providerId != AiProviderPresets.deepSeek.id) {
        put("temperature", JsonPrimitive(0.1))
        return
    }
    val thinkingEnabled = config.reasoningEffort != AiReasoningEffort.NONE
    put("thinking", buildJsonObject {
        put("type", JsonPrimitive(if (thinkingEnabled) "enabled" else "disabled"))
    })
    if (thinkingEnabled) {
        val effort = when (config.reasoningEffort) {
            AiReasoningEffort.XHIGH, AiReasoningEffort.MAX -> "max"
            else -> "high"
        }
        // DeepSeek Chat Completions defines reasoning_effort as a top-level field.
        put("reasoning_effort", JsonPrimitive(effort))
    }
}

internal fun JsonObjectBuilder.putResponsesReasoning(config: AiProviderConfig) {
    put("reasoning", buildJsonObject {
        val effort = if (config.providerId == AiProviderPresets.deepSeek.id) {
            when (config.reasoningEffort) {
                AiReasoningEffort.NONE -> "none"
                AiReasoningEffort.MINIMAL, AiReasoningEffort.LOW -> "low"
                AiReasoningEffort.MEDIUM, AiReasoningEffort.HIGH -> "high"
                AiReasoningEffort.XHIGH, AiReasoningEffort.MAX -> "max"
            }
        } else if (config.usesMimoProtocol()) {
            mimoResponsesEffort(config.reasoningEffort)
        } else {
            config.reasoningEffort.apiValue
        }
        put("effort", JsonPrimitive(effort))
        if (config.requestsResponsesReasoningSummary()) {
            put("summary", JsonPrimitive("auto"))
        }
    })
}

internal fun AiProviderConfig.requestsResponsesReasoningSummary(): Boolean {
    if (reasoningEffort == AiReasoningEffort.NONE || usesMimoProtocol() ||
        providerId == AiProviderPresets.deepSeek.id) return false
    // Model families keep their summary protocol when served by a managed/custom gateway.
    val name = model.lowercase()
    return (providerId == AiProviderPresets.openAI.id && isOfficialOpenAIBaseUrl(baseUrl)) ||
        Regex("^(gpt-[56](?:[.-]|$)|o[134](?:-|$))").containsMatchIn(name)
}

fun normalizeAiBaseUrlForProvider(providerId: String, value: String): String {
    if (AiProviderPresets.isChatGptId(providerId)) return AiProviderPresets.chatGpt.baseUrl
    if (value.isBlank()) return ""
    var url = value.trim().trimEnd('/')
    listOf("/chat/completions", "/responses", "/files").forEach { suffix ->
        if (url.endsWith(suffix, ignoreCase = true)) {
            url = url.dropLast(suffix.length).trimEnd('/')
        }
    }
    return when (providerId) {
        AiProviderPresets.openAI.id ->
            if (url.equals("https://api.openai.com", ignoreCase = true)) "$url/v1" else url
        AiProviderPresets.deepSeek.id ->
            if (url.equals("https://api.deepseek.com/v1", ignoreCase = true)) {
                "https://api.deepseek.com"
            } else {
                url
            }
        AiProviderPresets.kimi.id ->
            if (url.equals("https://api.moonshot.cn", ignoreCase = true)) "$url/v1" else url
        AiProviderPresets.dashScope.id ->
            if (url.equals("https://dashscope.aliyuncs.com", ignoreCase = true)) "$url/compatible-mode/v1" else url
        AiProviderPresets.zhipu.id ->
            if (url.equals("https://open.bigmodel.cn", ignoreCase = true)) "$url/api/paas/v4" else url
        AiProviderPresets.qianfan.id ->
            if (url.equals("https://qianfan.baidubce.com", ignoreCase = true)) "$url/v2" else url
        AiProviderPresets.doubao.id ->
            if (url.equals("https://ark.cn-beijing.volces.com", ignoreCase = true)) "$url/api/v3" else url
        AiProviderPresets.siliconFlow.id ->
            if (url.equals("https://api.siliconflow.cn", ignoreCase = true)) "$url/v1" else url
        AiProviderPresets.miniMax.id ->
            if (url.equals("https://api.minimax.chat", ignoreCase = true)) "$url/v1" else url
        AiProviderPresets.mimo.id ->
            if (url.equals("https://api.xiaomimimo.com", ignoreCase = true)) "$url/v1" else url
        AiProviderPresets.mimoTokenPlan.id ->
            if (url.equals("https://token-plan-cn.xiaomimimo.com", ignoreCase = true)) "$url/v1" else url
        else -> url
    }
}
