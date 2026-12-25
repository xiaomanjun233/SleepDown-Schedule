package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import android.content.SharedPreferences
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The selected profile and saved per-provider copies differ only in their preference key scope. */
internal object AiProfilePreferences {
    private const val KeyBaseUrl = "base_url"
    private const val KeyModel = "model"
    private const val KeyProviderType = "provider_type"
    private const val KeyImage = "supports_image"
    private const val KeyPdf = "supports_pdf"
    private const val KeyJsonSchema = "supports_json_schema"
    private const val KeyJsonMode = "supports_json_mode"
    private const val KeyFileUpload = "supports_file_upload"
    private const val KeyResponses = "supports_responses"
    private const val KeyEndpointStyle = "endpoint_style"
    private const val KeyStructuredOutputMode = "structured_output_mode"
    private const val KeyInputMode = "input_mode"
    private const val KeyVision = "supports_vision"
    private const val KeyPdfDirect = "supports_pdf_direct"
    private const val KeyAvailableModels = "available_models_v1"
    private const val KeyReasoningEffort = "reasoning_effort"

    private val settingsJson = Json { ignoreUnknownKeys = true }
    private fun providerKey(key: String, providerId: String): String = "${key}_${providerId}"

    fun contains(prefs: SharedPreferences, id: String) = prefs.contains(providerKey(KeyBaseUrl, id))

    fun managedReasoning(prefs: SharedPreferences, preset: AiProviderProfile): AiReasoningEffort = runCatching {
        val key = providerKey(KeyReasoningEffort, preset.id)
        AiReasoningEffort.valueOf(prefs.getString(key, preset.reasoningEffort.name).orEmpty())
    }.getOrDefault(preset.reasoningEffort)

    fun writeManagedReasoning(editor: SharedPreferences.Editor, effort: AiReasoningEffort) {
        editor.putString(providerKey(KeyReasoningEffort, AiProviderPresets.dailyFree.id), effort.name)
    }

    fun read(
        prefs: SharedPreferences,
        preset: AiProviderProfile,
        useGlobalKeys: Boolean,
        trimModel: Boolean = false
    ): AiProviderProfile {
        if (AiProviderPresets.isManagedFreeId(preset.id)) {
            return preset.copy(reasoningEffort = managedReasoning(prefs, preset))
        }
        if (!useGlobalKeys && !contains(prefs, preset.id)) return preset
        fun key(name: String): String = if (useGlobalKeys) name else providerKey(name, preset.id)
        val providerType = runCatching {
            AiProviderType.valueOf(prefs.getString(key(KeyProviderType), preset.providerType.name).orEmpty())
        }.getOrDefault(preset.providerType)
        val endpointStyle = runCatching {
            AiEndpointStyle.valueOf(prefs.getString(key(KeyEndpointStyle), preset.endpointStyle.name).orEmpty())
        }.getOrDefault(preset.endpointStyle)
        val structuredOutputMode = runCatching {
            StructuredOutputMode.valueOf(
                prefs.getString(key(KeyStructuredOutputMode), preset.structuredOutputMode.name).orEmpty()
            )
        }.getOrDefault(preset.structuredOutputMode)
        val inputMode = runCatching {
            AiInputMode.valueOf(prefs.getString(key(KeyInputMode), preset.inputMode.name).orEmpty())
        }.getOrDefault(preset.inputMode)
        val capabilities = preset.capabilities.copy(
            supportsImageInput = prefs.getBoolean(key(KeyImage), preset.capabilities.supportsImageInput),
            supportsPdfFileInput = prefs.getBoolean(key(KeyPdf), preset.capabilities.supportsPdfFileInput),
            supportsJsonSchema = prefs.getBoolean(key(KeyJsonSchema), preset.capabilities.supportsJsonSchema),
            supportsJsonMode = prefs.getBoolean(key(KeyJsonMode), preset.capabilities.supportsJsonMode),
            supportsFileUpload = prefs.getBoolean(key(KeyFileUpload), preset.capabilities.supportsFileUpload),
            supportsResponses = prefs.getBoolean(key(KeyResponses), preset.capabilities.supportsResponses)
        )
        val savedModel = prefs.getString(key(KeyModel), preset.defaultModel).orEmpty()
        val defaultModel = if (trimModel) savedModel.trim() else savedModel
        val profile = preset.copy(
            providerType = providerType,
            baseUrl = normalizeAiBaseUrlForProvider(
                preset.id,
                prefs.getString(key(KeyBaseUrl), preset.baseUrl).orEmpty()
            ),
            defaultModel = defaultModel,
            capabilities = capabilities,
            endpointStyle = endpointStyle,
            structuredOutputMode = structuredOutputMode,
            inputMode = inputMode,
            supportsVision = prefs.getBoolean(
                key(KeyVision),
                preset.supportsVision || capabilities.supportsImageInput
            ),
            supportsFileUpload = prefs.getBoolean(
                key(KeyFileUpload),
                preset.supportsFileUpload || capabilities.supportsFileUpload
            ),
            supportsPdfDirect = prefs.getBoolean(
                key(KeyPdfDirect),
                preset.supportsPdfDirect || capabilities.supportsPdfFileInput
            ),
            availableModels = readModelIds(
                prefs.getString(key(KeyAvailableModels), null),
                preset.availableModels,
                defaultModel
            ),
            reasoningEffort = runCatching {
                AiReasoningEffort.valueOf(
                    prefs.getString(key(KeyReasoningEffort), preset.reasoningEffort.name).orEmpty()
                )
            }.getOrDefault(preset.reasoningEffort)
        )
        return if (AiProviderPresets.isChatGptId(profile.id)) {
            AiProviderPresets.normalizeChatGptProfile(profile)
        } else AiProviderPresets.normalizeDeepSeekProfile(profile)
    }

    private fun readModelIds(encoded: String?, fallback: List<String>, defaultModel: String): List<String> {
        val decoded = encoded?.let { value ->
            runCatching { settingsJson.decodeFromString<List<String>>(value) }.getOrNull()
        }.orEmpty()
        return (decoded.ifEmpty { fallback } + defaultModel)
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinctBy(String::lowercase)
    }

    fun write(
        editor: SharedPreferences.Editor,
        value: AiProviderProfile,
        useGlobalKeys: Boolean
    ) {
        val profile = if (AiProviderPresets.isChatGptId(value.id)) {
            AiProviderPresets.normalizeChatGptProfile(value)
        } else value
        fun key(name: String): String = if (useGlobalKeys) name else providerKey(name, profile.id)
        editor
            .putString(key(KeyBaseUrl), normalizeAiBaseUrlForProvider(profile.id, profile.baseUrl))
            .putString(key(KeyModel), profile.defaultModel)
            .putString(key(KeyProviderType), profile.providerType.name)
            .putString(key(KeyEndpointStyle), profile.endpointStyle.name)
            .putString(key(KeyStructuredOutputMode), profile.structuredOutputMode.name)
            .putString(key(KeyInputMode), profile.inputMode.name)
            .putBoolean(key(KeyImage), profile.capabilities.supportsImageInput)
            .putBoolean(key(KeyPdf), profile.capabilities.supportsPdfFileInput)
            .putBoolean(key(KeyJsonSchema), profile.capabilities.supportsJsonSchema)
            .putBoolean(key(KeyJsonMode), profile.capabilities.supportsJsonMode)
            .putBoolean(key(KeyFileUpload), profile.capabilities.supportsFileUpload)
            .putBoolean(key(KeyResponses), profile.capabilities.supportsResponses)
            .putBoolean(key(KeyVision), profile.supportsVision)
            .putBoolean(key(KeyPdfDirect), profile.supportsPdfDirect)
            .putString(key(KeyAvailableModels), settingsJson.encodeToString(profile.availableModels))
            .putString(key(KeyReasoningEffort), profile.reasoningEffort.name)
    }

    fun remove(editor: SharedPreferences.Editor, providerId: String) {
        listOf(
            KeyBaseUrl, KeyModel, KeyProviderType, KeyImage,
            KeyPdf, KeyJsonSchema, KeyJsonMode, KeyFileUpload,
            KeyResponses, KeyEndpointStyle, KeyStructuredOutputMode, KeyInputMode,
            KeyVision, KeyPdfDirect, KeyAvailableModels, KeyReasoningEffort
        ).forEach { key -> editor.remove(providerKey(key, providerId)) }
    }
}
