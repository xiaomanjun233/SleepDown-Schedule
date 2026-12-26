package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets

/** One selection owns its input and pending requests. Late results cannot write into another draft. */
internal class AiProviderDraft(settings: AiImportSettings, newCustomProvider: Boolean = false) {
    var saved by mutableStateOf(settings)
    private val provider = settings.profile
    val selectedProviderId = provider.id
    private val options = AiProviderPresets.modelOptions(provider.id)
    var customProviderName by mutableStateOf(if (newCustomProvider) "" else provider.displayName)
    var baseUrl by mutableStateOf(if (newCustomProvider) "" else provider.baseUrl)
    var model by mutableStateOf(provider.defaultModel)
    var availableModelsText by mutableStateOf(
        provider.availableModels.ifEmpty { if (newCustomProvider) emptyList() else options.map(AiModelOption::model) }
            .joinToString("\n")
    )
    var responsesEnabled by mutableStateOf(!newCustomProvider && provider.endpointStyle == AiEndpointStyle.RESPONSES)
    var reasoningEffort by mutableStateOf(provider.reasoningEffort)
    var apiKeyInput by mutableStateOf("")
    val effectiveKey get() = apiKeyInput.ifBlank { saved.apiKey }
    var structuredOutputMode by mutableStateOf(provider.structuredOutputMode)
    val inputMode = provider.inputMode
    var supportsVision by mutableStateOf(provider.supportsVision)
    var supportsFileUpload by mutableStateOf(provider.supportsFileUpload)
    var supportsPdfDirect by mutableStateOf(provider.supportsPdfDirect || provider.capabilities.supportsPdfFileInput)
    var modelUsesCustomInput by mutableStateOf(newCustomProvider || options.none { it.model == provider.defaultModel })
    var customModelInput by mutableStateOf(if (modelUsesCustomInput) provider.defaultModel else "")
    var modelCatalogRevision by mutableIntStateOf(0)
    var refreshingModels by mutableStateOf(false)
    var modelCatalogMessage by mutableStateOf<String?>(null)
    var activeTestToken by mutableStateOf<Int?>(null)
    var activeTestFingerprint by mutableStateOf<AiConnectionTestFingerprint?>(null)
    var testResult by mutableStateOf<String?>(null)
    var testResultFingerprint by mutableStateOf<AiConnectionTestFingerprint?>(null)
}
