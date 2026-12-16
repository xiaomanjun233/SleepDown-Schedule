package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.aiModelSelectionIndex

internal class AiSettingsModelSelection(
    val profile: AiProviderProfile,
    val options: List<AiModelOption>,
    val index: Int
) {
    private val selected = options.getOrNull(index)
    val supportsVision = selected?.supportsImageInput ?: profile.supportsVision
    val supportsResponses = selected?.supportsResponses ?: profile.capabilities.supportsResponses
    val reasoningOptions = AiProviderPresets.reasoningEfforts(profile, supportsResponses)
}

internal fun aiSettingsModelSelection(
    preset: AiProviderProfile,
    model: String,
    availableModelsText: String,
    supportsVision: Boolean,
    officialCatalog: List<AiModelOption>
): AiSettingsModelSelection {
    val profile = preset.copy(
        defaultModel = model.trim(),
        capabilities = preset.capabilities.copy(supportsImageInput = supportsVision),
        supportsVision = supportsVision,
        availableModels = parseAiModelIdList(availableModelsText, model),
        modelCatalog = officialCatalog
    )
    val options = AiProviderPresets.modelOptions(profile)
    return AiSettingsModelSelection(profile, options, aiModelSelectionIndex(options, model))
}

internal fun parseAiModelIdList(value: String, defaultModel: String): List<String> =
    (value.split(Regex("[\\r\\n,，;；]+")) + defaultModel)
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinctBy(String::lowercase)
