package com.xiaomanjun.sleepdownschedule.feature.ai.model

import kotlinx.serialization.Serializable

enum class AiEndpointStyle {
    CHAT_COMPLETIONS,
    RESPONSES,
    KIMI_FILE_EXTRACT
}

enum class StructuredOutputMode {
    JSON_SCHEMA,
    JSON_OBJECT,
    PROMPT_ONLY
}

enum class AiInputMode {
    AUTO,
    TEXT_ONLY,
    IMAGE_URL_BASE64,
    FILE_UPLOAD_EXTRACT,
    RESPONSES_FILE
}

enum class AiProviderType {
    OpenAIResponses,
    OpenAIChatCompatible
}

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.importing.AiReasoningEffort")
enum class AiReasoningEffort(val apiValue: String, val label: String) {
    NONE("none", "关闭"),
    MINIMAL("minimal", "极低"),
    LOW("low", "低"),
    MEDIUM("medium", "中"),
    HIGH("high", "高"),
    XHIGH("xhigh", "极高"),
    MAX("max", "最高")
}

enum class AiAuthType {
    ApiKeyBearer,
    OpenAIProjectKey,
    CustomHeader,
    ChatGptOAuth
}

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.importing.AiProviderCapabilities")
data class AiProviderCapabilities(
    val supportsPdfFileInput: Boolean = false,
    val supportsImageInput: Boolean = false,
    val supportsTextInput: Boolean = true,
    val supportsJsonSchema: Boolean = false,
    val supportsJsonMode: Boolean = true,
    val supportsFileUpload: Boolean = false,
    val supportsStreaming: Boolean = false,
    val supportsResponses: Boolean = false
)

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.importing.AiProviderProfile")
data class AiProviderProfile(
    val id: String,
    val displayName: String,
    val providerType: AiProviderType,
    val baseUrl: String,
    val chatCompletionsPath: String = "/chat/completions",
    val responsesPath: String = "/responses",
    val filesPath: String = "/files",
    val defaultModel: String,
    val authType: AiAuthType = AiAuthType.ApiKeyBearer,
    val capabilities: AiProviderCapabilities = AiProviderCapabilities(),
    val endpointStyle: AiEndpointStyle = when (providerType) {
        AiProviderType.OpenAIResponses -> AiEndpointStyle.RESPONSES
        AiProviderType.OpenAIChatCompatible -> AiEndpointStyle.CHAT_COMPLETIONS
    },
    val structuredOutputMode: StructuredOutputMode = when {
        capabilities.supportsJsonSchema -> StructuredOutputMode.JSON_SCHEMA
        capabilities.supportsJsonMode -> StructuredOutputMode.JSON_OBJECT
        else -> StructuredOutputMode.PROMPT_ONLY
    },
    val inputMode: AiInputMode = AiInputMode.AUTO,
    val supportsVision: Boolean = capabilities.supportsImageInput,
    val supportsFileUpload: Boolean = capabilities.supportsFileUpload,
    val supportsPdfDirect: Boolean = capabilities.supportsPdfFileInput,
    val availableModels: List<String> = emptyList(),
    val reasoningEffort: AiReasoningEffort = AiReasoningEffort.MEDIUM,
    val managedReasoningOptions: List<AiReasoningEffort>? = null,
    val managedReasoningLocked: Boolean = false,
    val managedModelDisplayName: String? = null,
    @kotlinx.serialization.Transient val modelCatalog: List<AiModelOption> = emptyList(),
    val contextWindowTokens: Int = com.xiaomanjun.sleepdownschedule.core.ai.DefaultAgentContextTokens
)

internal const val AiProviderNoneId = "none"
internal const val AiProviderChatGptId = "chatgpt"

internal val EmptyAiProviderProfile = AiProviderProfile(
    id = AiProviderNoneId,
    displayName = "无",
    providerType = AiProviderType.OpenAIChatCompatible,
    baseUrl = "",
    defaultModel = "",
    capabilities = AiProviderCapabilities(
        supportsTextInput = false
    ),
    endpointStyle = AiEndpointStyle.CHAT_COMPLETIONS,
    structuredOutputMode = StructuredOutputMode.PROMPT_ONLY
)

data class AiImportSettings(
    val profile: AiProviderProfile = EmptyAiProviderProfile,
    val apiKey: String = "",
    val managedRouteId: String? = null
)

/** OAuth credentials are resolved only at the HTTP boundary, never kept in provider settings. */
internal fun AiImportSettings.hasCredentialConfiguration(): Boolean =
    profile.id == AiProviderChatGptId || apiKey.isNotBlank()

data class AiProviderConfig(
    val providerId: String,
    val displayName: String,
    val apiKey: String,
    val baseUrl: String,
    val model: String,
    val endpointStyle: AiEndpointStyle,
    val structuredOutputMode: StructuredOutputMode,
    val supportsVision: Boolean,
    val supportsFileUpload: Boolean,
    val supportsPdfDirect: Boolean,
    val supportsResponses: Boolean,
    val inputMode: AiInputMode,
    val reasoningEffort: AiReasoningEffort,
    val authType: AiAuthType = AiAuthType.ApiKeyBearer,
    val responsesPath: String = "/responses",
    val chatCompletionsPath: String = "/chat/completions",
    val managedReasoningControlled: Boolean = false,
    val contextWindowTokens: Int = com.xiaomanjun.sleepdownschedule.core.ai.DefaultAgentContextTokens
) {
    /**
     * 解析实际请求端点。仅当显式配置了非空路径时才追加；路径为空时直接使用 baseUrl，
     * 以便后端下发的完整地址按原样使用，而不是被强制补上 /responses 等后缀。
     */
    fun resolveRequestEndpoint(): String {
        val base = baseUrl.trim().trimEnd('/')
        val path = (if (endpointStyle == AiEndpointStyle.RESPONSES) responsesPath else chatCompletionsPath).trim('/')
        return if (path.isEmpty()) base else "$base/$path"
    }
}

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.importing.AiModelOption")
data class AiModelOption(
    val label: String,
    val model: String,
    val supportsImageInput: Boolean = false,
    val supportsResponses: Boolean = false
)
