package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiAuthType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.model.backup.BackupAiProvider

internal fun AiProviderProfile.toBackupProvider(): BackupAiProvider = BackupAiProvider(
    id = id,
    displayName = displayName,
    providerType = providerType.name,
    baseUrl = baseUrl,
    model = defaultModel,
    authType = authType.name,
    supportsImageInput = capabilities.supportsImageInput,
    supportsPdfFileInput = capabilities.supportsPdfFileInput,
    supportsJsonSchema = capabilities.supportsJsonSchema,
    supportsJsonMode = capabilities.supportsJsonMode,
    supportsFileUpload = capabilities.supportsFileUpload,
    supportsResponses = capabilities.supportsResponses,
    supportsVision = supportsVision,
    supportsPdfDirect = supportsPdfDirect,
    endpointStyle = endpointStyle.name,
    structuredOutputMode = structuredOutputMode.name,
    inputMode = inputMode.name,
    availableModels = availableModels,
    reasoningEffort = reasoningEffort.name
)

internal fun BackupAiProvider.fromBackupProvider(presets: List<AiProviderProfile>): AiProviderProfile {
    val preset = presets.firstOrNull { it.id == id }
        ?: AiProviderPresets.customProfile(id, displayName)
    val providerType = runCatching { AiProviderType.valueOf(this.providerType) }
        .getOrElse { throw IllegalArgumentException("未知 AI providerType: ${this.providerType}") }
    val authType = runCatching { AiAuthType.valueOf(this.authType) }
        .getOrElse { throw IllegalArgumentException("未知 AI authType: ${this.authType}") }
    AiProviderPresets.validateRestoredProviderIdentity(id, authType)
    val endpointStyle = runCatching { AiEndpointStyle.valueOf(this.endpointStyle) }
        .getOrElse { throw IllegalArgumentException("未知 AI endpointStyle: ${this.endpointStyle}") }
    val structuredOutputMode = runCatching { StructuredOutputMode.valueOf(this.structuredOutputMode) }
        .getOrElse { throw IllegalArgumentException("未知 AI structuredOutputMode: ${this.structuredOutputMode}") }
    val inputMode = runCatching { AiInputMode.valueOf(this.inputMode) }
        .getOrElse { throw IllegalArgumentException("未知 AI inputMode: ${this.inputMode}") }
    val reasoningEffort = runCatching { AiReasoningEffort.valueOf(this.reasoningEffort) }
        .getOrElse { throw IllegalArgumentException("未知 AI reasoningEffort: ${this.reasoningEffort}") }
    val capabilities = preset.capabilities.copy(
        supportsImageInput = supportsImageInput,
        supportsPdfFileInput = supportsPdfFileInput,
        supportsJsonSchema = supportsJsonSchema,
        supportsJsonMode = supportsJsonMode,
        supportsFileUpload = supportsFileUpload,
        supportsResponses = supportsResponses
    )
    val profile = preset.copy(
        id = id,
        displayName = displayName,
        providerType = providerType,
        baseUrl = normalizeAiBaseUrlForProvider(id, baseUrl),
        defaultModel = model,
        authType = authType,
        capabilities = capabilities,
        endpointStyle = endpointStyle,
        structuredOutputMode = structuredOutputMode,
        inputMode = inputMode,
        supportsVision = supportsVision,
        supportsFileUpload = supportsFileUpload,
        supportsPdfDirect = supportsPdfDirect,
        availableModels = (availableModels + model).filter(String::isNotBlank).distinct(),
        reasoningEffort = reasoningEffort
    )
    return if (AiProviderPresets.isChatGptId(id)) {
        AiProviderPresets.normalizeChatGptProfile(profile).copy(availableModels = emptyList())
    } else if (id == AiProviderPresets.openAI.id) {
        profile.copy(displayName = AiProviderPresets.openAI.displayName)
    } else AiProviderPresets.normalizeDeepSeekProfile(profile)
}
