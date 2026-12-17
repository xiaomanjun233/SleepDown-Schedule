package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaGate
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaState
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptModel
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.chatGptReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiProviderModelCatalog
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.customProviderDraftHasContent
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.testAiProviderConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Owns AI provider switching, draft persistence, exit commit, model-catalog refresh,
 * connection testing, quota sync and auto-upload policy so [AiImportSettingsSection] remains
 * a thin UI surface with zero direct [AiImportSettingsStore] writes.
 */
@Stable
internal class AiImportSettingsController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    var draft by mutableStateOf(AiProviderDraft(AiImportSettingsStore.load(context)))
        private set
    var message by mutableStateOf<String?>(null)
    var autoUploadEduAdapter by mutableStateOf(AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context))
        private set
    var showDeleteProviderConfirm by mutableStateOf(false)
    var showDisableAutoUploadDialog by mutableStateOf(false)
    var showFreeAiRequiresUploadDialog by mutableStateOf(false)
    var providerListRevision by mutableIntStateOf(0)
        private set
    var freeQuotaRefreshing by mutableStateOf(false)
        private set
    var freeQuotaError by mutableStateOf<String?>(null)
        private set
    var chatGptSigningOut by mutableStateOf(false)
        private set
    private var connectionTestToken = 0

    val selectedPreset: AiProviderProfile get() = draft.saved.profile
    val isCustomProvider: Boolean get() = AiProviderPresets.isCustomId(draft.selectedProviderId)
    val isManagedFreeProvider: Boolean get() = AiProviderPresets.isManagedFreeId(draft.selectedProviderId)
    val isChatGptProvider: Boolean get() = AiProviderPresets.isChatGptId(draft.selectedProviderId)
    val aiDisabled: Boolean get() = draft.selectedProviderId == AiProviderPresets.none.id
    val effectiveCustomProviderName: String get() = draft.customProviderName.trim().ifBlank { selectedPreset.displayName }
    val normalizedBaseUrl: String get() = normalizeAiBaseUrlForProvider(draft.selectedProviderId, draft.baseUrl)
    val usesOpenAICompatibleSite: Boolean
        get() = draft.selectedProviderId == AiProviderPresets.openAI.id &&
            !normalizedBaseUrl.equals("https://api.openai.com/v1", ignoreCase = true)

    fun savedSelectablePresets(): List<AiProviderProfile> =
        AiImportSettingsStore.selectableProfiles(context)

    fun selectablePresetsWithPreview(savedPresets: List<AiProviderProfile>): List<AiProviderProfile> =
        applyCustomProviderNamePreview(
            savedPresets = savedPresets,
            selectedProviderId = draft.selectedProviderId,
            selectedPreset = selectedPreset,
            customDisplayName = effectiveCustomProviderName
        )

    private fun connectionTestFingerprint(targetDraft: AiProviderDraft): AiConnectionTestFingerprint =
        AiConnectionTestFingerprint(
            providerId = targetDraft.selectedProviderId,
            baseUrl = normalizeAiBaseUrlForProvider(targetDraft.selectedProviderId, targetDraft.baseUrl),
            model = targetDraft.model.trim(),
            apiKey = targetDraft.effectiveKey,
        )

    fun cachedOfficialCatalog(): List<AiModelOption> =
        AiProviderModelCatalog.cached(context, selectedPreset.copy(baseUrl = draft.baseUrl))

    fun modelSelection(officialCatalog: List<AiModelOption>): AiSettingsModelSelection =
        aiSettingsModelSelection(selectedPreset, draft.model, draft.availableModelsText, draft.supportsVision, officialCatalog)

    fun effectiveReasoningEffort(selection: AiSettingsModelSelection): AiReasoningEffort {
        val options = selection.reasoningOptions
        return draft.reasoningEffort.takeIf { it in options }
            ?: AiReasoningEffort.MEDIUM.takeIf { isChatGptProvider }
            ?: options.firstOrNull()
            ?: selectedPreset.reasoningEffort
    }

    fun buildCurrentProfile(
        officialCatalog: List<AiModelOption> = cachedOfficialCatalog(),
        selection: AiSettingsModelSelection = modelSelection(officialCatalog)
    ): AiProviderProfile {
        val reasoning = effectiveReasoningEffort(selection)
        val endpointStyle = if (draft.responsesEnabled && selection.supportsResponses) {
            AiEndpointStyle.RESPONSES
        } else {
            AiEndpointStyle.CHAT_COMPLETIONS
        }
        val selectedModelSupportsVision = selection.supportsVision
        val editableProfile = selectedPreset.copy(
            modelCatalog = officialCatalog,
            displayName = if (isCustomProvider) effectiveCustomProviderName else selectedPreset.displayName,
            baseUrl = normalizedBaseUrl,
            defaultModel = draft.model.trim(),
            providerType = selectedPreset.providerType,
            capabilities = selectedPreset.capabilities.copy(
                supportsImageInput = selectedModelSupportsVision,
                supportsPdfFileInput = draft.supportsPdfDirect && !usesOpenAICompatibleSite,
                supportsFileUpload = draft.supportsFileUpload,
                supportsJsonSchema = draft.structuredOutputMode == StructuredOutputMode.JSON_SCHEMA,
                supportsJsonMode = draft.structuredOutputMode != StructuredOutputMode.PROMPT_ONLY,
                supportsResponses = selectedPreset.capabilities.supportsResponses
            ),
            endpointStyle = endpointStyle,
            structuredOutputMode = draft.structuredOutputMode,
            inputMode = draft.inputMode,
            supportsVision = selectedModelSupportsVision,
            supportsFileUpload = draft.supportsFileUpload,
            supportsPdfDirect = draft.supportsPdfDirect && !usesOpenAICompatibleSite,
            availableModels = selection.profile.availableModels,
            reasoningEffort = reasoning
        )
        return when {
            isManagedFreeProvider -> selectedPreset.copy(reasoningEffort = reasoning)
            isChatGptProvider -> AiProviderPresets.normalizeChatGptProfile(editableProfile)
            else -> editableProfile
        }
    }

    private fun hasCustomProviderDraft(apiKey: String, configuredModelIds: List<String>): Boolean =
        customProviderDraftHasContent(
            name = draft.customProviderName,
            baseUrl = draft.baseUrl,
            model = draft.model.takeUnless {
                draft.customProviderName.isBlank() && draft.baseUrl.isBlank() && apiKey.isBlank() &&
                    configuredModelIds == AiProviderPresets.codexCompatibleModelIds
            }.orEmpty(),
            apiKey = apiKey
        )

    private fun applyProvider(settings: AiImportSettings, newCustomProvider: Boolean = false) {
        draft = AiProviderDraft(settings, newCustomProvider)
    }

    fun reload() {
        message = null
        autoUploadEduAdapter = AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context)
        applyProvider(AiImportSettingsStore.load(context))
    }

    private fun saveOutgoingDraft() {
        val officialCatalog = cachedOfficialCatalog()
        val selection = modelSelection(officialCatalog)
        val profile = buildCurrentProfile(officialCatalog, selection)
        val outgoingKey = draft.effectiveKey
        if (!isCustomProvider || hasCustomProviderDraft(outgoingKey, selection.profile.availableModels)) {
            AiImportSettingsStore.saveProvider(context, AiImportSettings(profile, outgoingKey))
        }
    }

    fun selectProvider(providerId: String) {
        if (AiProviderPresets.isManagedFreeId(providerId) && !autoUploadEduAdapter) {
            showFreeAiRequiresUploadDialog = true
            return
        }
        message = null
        saveOutgoingDraft()
        providerListRevision++
        applyProvider(AiImportSettingsStore.loadProvider(context, providerId))
    }

    fun addCustomProvider() {
        saveOutgoingDraft()
        applyProvider(AiImportSettings(AiImportSettingsStore.createCustomProvider(), ""), newCustomProvider = true)
        providerListRevision++
        message = "填写接口名称或连接信息后才会加入列表"
    }

    fun persistForExit() {
        val officialCatalog = cachedOfficialCatalog()
        val selection = modelSelection(officialCatalog)
        val profile = buildCurrentProfile(officialCatalog, selection)
        val nextKey = draft.effectiveKey
        if (isCustomProvider && !hasCustomProviderDraft(nextKey, selection.profile.availableModels)) {
            return
        }
        val nextSettings = AiImportSettings(
            profile,
            nextKey.takeUnless { aiDisabled }.orEmpty()
        )
        if (aiDisabled || isChatGptProvider || (profile.baseUrl.isNotBlank() && profile.defaultModel.isNotBlank())) {
            AiImportSettingsStore.save(context, nextSettings)
        } else {
            // Preserve incomplete input as a provider-scoped draft without making
            // the invalid profile the active service.
            AiImportSettingsStore.saveProvider(context, nextSettings)
        }
    }

    fun onModelOptionSelected(index: Int, modelOptions: List<AiModelOption>) {
        if (index >= modelOptions.size) {
            draft.modelUsesCustomInput = true
            draft.model = draft.customModelInput
        } else {
            val selectedOption = modelOptions[index.coerceIn(modelOptions.indices)]
            draft.modelUsesCustomInput = false
            draft.model = selectedOption.model
            draft.supportsVision = selectedOption.supportsImageInput
        }
    }

    fun onCustomModelsTextChanged(next: String) {
        draft.availableModelsText = next
        val ids = parseAiModelIdList(next, "")
        if (ids.isNotEmpty() && ids.none { it.equals(draft.model, ignoreCase = true) }) {
            draft.model = ids.first()
            draft.modelUsesCustomInput = false
        }
    }

    fun onModelTextChanged(next: String, modelEditable: Boolean) {
        if (modelEditable) {
            draft.model = next
            draft.customModelInput = next
            draft.modelUsesCustomInput = true
        }
    }

    fun refreshOfficialModels(modelProfile: AiProviderProfile) {
        val targetDraft = draft
        if (targetDraft.refreshingModels) return
        val requestProfile = modelProfile.copy(baseUrl = normalizedBaseUrl)
        if (AiProviderModelCatalog.endpoint(requestProfile) == null) return
        val requestSettings = AiImportSettings(requestProfile, targetDraft.effectiveKey)
        if (requestSettings.apiKey.isBlank()) {
            targetDraft.modelCatalogMessage = "填写 API Key 后可从官方刷新模型"
            return
        }
        val configuredModelIds = modelProfile.availableModels
        targetDraft.refreshingModels = true
        scope.launch {
            try {
                val catalog = AiProviderModelCatalog.refresh(context, requestSettings)
                if (draft === targetDraft &&
                    normalizeAiBaseUrlForProvider(targetDraft.selectedProviderId, targetDraft.baseUrl) == requestProfile.baseUrl
                ) {
                    val presetDefaultIds = AiProviderPresets.modelOptions(requestProfile.id)
                        .mapTo(mutableSetOf()) { it.model.lowercase() }
                    val customIds = configuredModelIds.filterNot { it.lowercase() in presetDefaultIds }
                    targetDraft.availableModelsText = (catalog.map { it.model } + customIds)
                        .distinctBy(String::lowercase)
                        .joinToString("\n")
                    targetDraft.modelCatalogRevision++
                    catalog.firstOrNull { it.model == targetDraft.model.trim() }?.let {
                        targetDraft.supportsVision = it.supportsImageInput
                    }
                    targetDraft.modelCatalogMessage = "已从官方获取 ${catalog.size} 个模型"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                targetDraft.modelCatalogMessage = error.message ?: "模型列表刷新失败，已保留原列表"
            } finally {
                targetDraft.refreshingModels = false
            }
        }
    }

    fun refreshFreeQuotaSnapshot(effectiveQuota: FreeAiQuotaState?, force: Boolean = false) {
        if (!isManagedFreeProvider || freeQuotaRefreshing) return
        if (!force && effectiveQuota?.syncedFromServer == true) return
        freeQuotaRefreshing = true
        freeQuotaError = null
        scope.launch {
            try {
                FreeAiQuotaGate.refreshSnapshotOnDemand(context)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                freeQuotaError = error.message
            } finally {
                freeQuotaRefreshing = false
            }
        }
    }

    fun testConnection(profile: AiProviderProfile) {
        val targetDraft = draft
        val nextKey = targetDraft.effectiveKey
        val requestToken = ++connectionTestToken
        val requestFingerprint = connectionTestFingerprint(targetDraft)
        targetDraft.testing = true
        targetDraft.testResult = "正在测试连接…"
        scope.launch {
            try {
                val result = testAiProviderConnection(AiImportSettings(profile, nextKey))
                if (draft === targetDraft &&
                    connectionTestToken == requestToken &&
                    connectionTestFingerprint(targetDraft) == requestFingerprint
                ) {
                    result
                        .onSuccess { targetDraft.testResult = it }
                        .onFailure { targetDraft.testResult = it.message ?: "连接测试失败" }
                }
            } finally {
                if (connectionTestToken == requestToken) {
                    targetDraft.testing = false
                }
            }
        }
    }

    fun clearApiKey(profile: AiProviderProfile) {
        AiImportSettingsStore.clearApiKey(context, draft.selectedProviderId)
        draft.saved = AiImportSettings(profile, "")
        draft.apiKeyInput = ""
        message = "API Key 已清除"
    }

    fun confirmDeleteCustomProvider() {
        val deletedName = effectiveCustomProviderName
        AiImportSettingsStore.deleteCustomProvider(context, draft.selectedProviderId)
        providerListRevision++
        showDeleteProviderConfirm = false
        reload()
        message = "已删除 $deletedName"
    }

    fun setAutoUploadEduAdapterRequested(enabled: Boolean) {
        if (enabled) {
            AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
            autoUploadEduAdapter = true
            message = "已开启「自动共享学校导课适配」"
        } else {
            showDisableAutoUploadDialog = true
        }
    }

    fun confirmDisableAutoUploadEduAdapter() {
        showDisableAutoUploadDialog = false
        AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, false)
        autoUploadEduAdapter = false
        if (AiProviderPresets.isManagedFreeId(draft.selectedProviderId)) {
            reload()
        }
        message = "已关闭自动共享学校导课适配，当前无法使用每日免费 AI"
    }

    fun confirmEnableFreeAiWithAutoUpload() {
        showFreeAiRequiresUploadDialog = false
        AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
        autoUploadEduAdapter = true
        selectProvider(AiProviderPresets.dailyFree.id)
        AiImportSettingsStore.enableManagedFreeAi(context)
        reload()
        message = "已开启自动共享学校导课适配并切换为每日免费 AI"
    }

    fun onChatGptReasoningChanged(profile: AiProviderProfile, selected: AiReasoningEffort) {
        draft.reasoningEffort = selected
        AiImportSettingsStore.save(context, AiImportSettings(profile.copy(reasoningEffort = selected), ""))
    }

    fun onChatGptBeforeLogin(profile: AiProviderProfile) {
        AiImportSettingsStore.save(context, AiImportSettings(profile, ""))
    }

    fun onChatGptModelsChanged(
        profile: AiProviderProfile,
        models: List<ChatGptModel>,
        selected: ChatGptModel
    ) {
        draft.availableModelsText = models.joinToString("\n") { it.slug }
        draft.model = selected.slug
        draft.supportsVision = selected.supportsImages != false
        draft.reasoningEffort = chatGptReasoningEffort(selected.slug, draft.reasoningEffort)
        draft.modelUsesCustomInput = false
        // Other AI entry points must see the selected model immediately.
        AiImportSettingsStore.save(
            context,
            AiImportSettings(
                AiProviderPresets.normalizeChatGptProfile(
                    profile.copy(
                        defaultModel = selected.slug,
                        availableModels = models.map { it.slug },
                        supportsVision = selected.supportsImages != false
                    )
                ),
                ""
            )
        )
    }

    fun signOutChatGpt() {
        if (chatGptSigningOut) return
        chatGptSigningOut = true
        scope.launch {
            try {
                message = ChatGptAuthManager.signOut(context).message
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "退出未完成，请重试。"
            } finally {
                chatGptSigningOut = false
            }
        }
    }
}

internal data class AiConnectionTestFingerprint(
    val providerId: String,
    val baseUrl: String,
    val model: String,
    val apiKey: String,
)

internal fun applyCustomProviderNamePreview(
    savedPresets: List<AiProviderProfile>,
    selectedProviderId: String,
    selectedPreset: AiProviderProfile,
    customDisplayName: String,
): List<AiProviderProfile> {
    if (!AiProviderPresets.isCustomId(selectedProviderId)) return savedPresets
    val resolvedName = customDisplayName.trim().ifBlank { "未命名自定义接口" }
    val updatedPresets = savedPresets.map { preset ->
        if (preset.id == selectedProviderId) preset.copy(displayName = resolvedName) else preset
    }
    return if (updatedPresets.any { it.id == selectedProviderId }) {
        updatedPresets
    } else {
        updatedPresets + selectedPreset.copy(displayName = resolvedName)
    }
}

@Composable
internal fun rememberAiImportSettingsController(
    context: Context,
    scope: CoroutineScope
): AiImportSettingsController = remember(context, scope) {
    AiImportSettingsController(context, scope)
}
