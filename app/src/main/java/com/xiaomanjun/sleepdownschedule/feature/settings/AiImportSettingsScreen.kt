package com.xiaomanjun.sleepdownschedule.feature.settings

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.ui.controls.conicQuotaRingColor
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsFloatingActionArea
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaGate
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.chatGptReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiProviderModelCatalog
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.ManagedAiRemoteConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.customProviderDraftHasContent
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.testAiProviderConnection
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsConicQuotaRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.ui.settings.settingsPreferencePadding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun AiImportSettingsScreen(
    state: AppState,
    backdrop: Backdrop?,
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {}
) {
    AiImportSettingsSection(
        state = state,
        backdrop = backdrop,
        exitCommitRequest = exitCommitRequest,
        onExitCommitFinished = onExitCommitFinished
    )
}

@Composable
fun AiImportSettingsSection(
    state: AppState,
    backdrop: Backdrop?,
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val remoteConfigState by SleepDownRemoteConfig.state.collectAsStateWithLifecycle()
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val effectiveFreeAiQuota = freeAiQuotaState ?: remember(context) { FreeAiQuotaStore.current(context) }
    var freeQuotaRefreshing by remember { mutableStateOf(false) }
    var freeQuotaError by remember { mutableStateOf<String?>(null) }
    val chatGptAuth by ChatGptAuthManager.state.collectAsStateWithLifecycle()
    var chatGptSigningOut by remember { mutableStateOf(false) }
    var selectedDraft by remember { mutableStateOf(AiProviderDraft(AiImportSettingsStore.load(context))) }
    val draft = selectedDraft
    var message by remember { mutableStateOf<String?>(null) }
    var showDeleteProviderConfirm by remember { mutableStateOf(false) }
    var autoUploadEduAdapter by remember {
        mutableStateOf(AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context))
    }
    var showDisableAutoUploadDialog by remember { mutableStateOf(false) }
    var showFreeAiRequiresUploadDialog by remember { mutableStateOf(false) }
    var providerListRevision by remember { mutableIntStateOf(0) }
    val presets = remember(providerListRevision) { AiImportSettingsStore.selectableProfiles(context) }
    val selectedPreset = draft.saved.profile
    val isCustomProvider = AiProviderPresets.isCustomId(draft.selectedProviderId)
    val isManagedFreeProvider = AiProviderPresets.isManagedFreeId(draft.selectedProviderId)
    val isChatGptProvider = AiProviderPresets.isChatGptId(draft.selectedProviderId)
    val effectiveCustomProviderName = draft.customProviderName.trim().ifBlank { selectedPreset.displayName }
    val customProviderDisplayName = effectiveCustomProviderName.ifBlank { "未命名自定义接口" }
    val pickerPresets = if (isCustomProvider) {
        val updatedPresets = presets.map { preset ->
            if (preset.id == draft.selectedProviderId) preset.copy(displayName = customProviderDisplayName) else preset
        }
        if (updatedPresets.any { it.id == draft.selectedProviderId }) {
            updatedPresets
        } else {
            updatedPresets + selectedPreset.copy(displayName = customProviderDisplayName)
        }
    } else {
        presets
    }
    val aiDisabled = draft.selectedProviderId == AiProviderPresets.none.id
    val officialModelCatalog = remember(draft.selectedProviderId, draft.baseUrl, draft.modelCatalogRevision) {
        AiProviderModelCatalog.cached(context, selectedPreset.copy(baseUrl = draft.baseUrl))
    }
    val selection = remember(selectedPreset, draft.model, draft.availableModelsText, draft.supportsVision, officialModelCatalog) {
        aiSettingsModelSelection(selectedPreset, draft.model, draft.availableModelsText, draft.supportsVision, officialModelCatalog)
    }
    val modelProfile = selection.profile
    val configuredModelIds = modelProfile.availableModels
    val modelOptions = selection.options
    val modelEditable = !isManagedFreeProvider && !isChatGptProvider && (modelOptions.isEmpty() || draft.modelUsesCustomInput)
    val selectedModelOptionIndex = selection.index
    val onModelOptionSelected: (Int) -> Unit = { index ->
        if (index >= modelOptions.size) {
            draft.modelUsesCustomInput = true
            draft.model = draft.customModelInput
        } else {
            val selectedOption = modelOptions[index.coerceIn(modelOptions.indices)]
            val nextModel = selectedOption.model
            draft.modelUsesCustomInput = false
            draft.model = nextModel
            draft.supportsVision = selectedOption.supportsImageInput
        }
    }
    val normalizedBaseUrl = normalizeAiBaseUrlForProvider(draft.selectedProviderId, draft.baseUrl)
    fun refreshOfficialModels() {
        if (draft.refreshingModels) return
        val requestProfile = modelProfile.copy(baseUrl = normalizedBaseUrl)
        if (AiProviderModelCatalog.endpoint(requestProfile) == null) return
        val requestSettings = AiImportSettings(requestProfile, draft.effectiveKey)
        if (requestSettings.apiKey.isBlank()) {
            draft.modelCatalogMessage = "填写 API Key 后可从官方刷新模型"
            return
        }
        draft.refreshingModels = true
        scope.launch {
            try {
                val catalog = AiProviderModelCatalog.refresh(context, requestSettings)
                if (normalizeAiBaseUrlForProvider(draft.selectedProviderId, draft.baseUrl) == requestProfile.baseUrl) {
                    val presetDefaultIds = AiProviderPresets.modelOptions(requestProfile.id).mapTo(mutableSetOf()) { it.model.lowercase() }
                    val customIds = configuredModelIds.filterNot { it.lowercase() in presetDefaultIds }
                    draft.availableModelsText = (catalog.map { it.model } + customIds)
                        .distinctBy(String::lowercase)
                        .joinToString("\n")
                    draft.modelCatalogRevision++
                    catalog.firstOrNull { it.model == draft.model.trim() }?.let { draft.supportsVision = it.supportsImageInput }
                    draft.modelCatalogMessage = "已从官方获取 ${catalog.size} 个模型"
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                draft.modelCatalogMessage = error.message ?: "模型列表刷新失败，已保留原列表"
            } finally {
                draft.refreshingModels = false
            }
        }
    }
    val usesOpenAICompatibleSite = draft.selectedProviderId == AiProviderPresets.openAI.id &&
        !normalizedBaseUrl.equals("https://api.openai.com/v1", ignoreCase = true)
    val modelSupportsResponses = selection.supportsResponses
    val reasoningOptions = selection.reasoningOptions
    val effectiveReasoningEffort = draft.reasoningEffort.takeIf { it in reasoningOptions }
        ?: AiReasoningEffort.MEDIUM.takeIf { isChatGptProvider }
        ?: reasoningOptions.firstOrNull()
        ?: selectedPreset.reasoningEffort
    val endpointStyle = if (draft.responsesEnabled && modelSupportsResponses) {
        AiEndpointStyle.RESPONSES
    } else AiEndpointStyle.CHAT_COMPLETIONS
    val selectedModelSupportsVision = selection.supportsVision
    val editableProfile = selectedPreset.copy(
        modelCatalog = officialModelCatalog,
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
        availableModels = configuredModelIds,
        reasoningEffort = effectiveReasoningEffort
    )
    val profile = when {
        isManagedFreeProvider -> selectedPreset.copy(reasoningEffort = effectiveReasoningEffort)
        isChatGptProvider -> AiProviderPresets.normalizeChatGptProfile(editableProfile)
        else -> editableProfile
    }
    fun hasCustomProviderDraft(apiKey: String): Boolean = customProviderDraftHasContent(
        name = draft.customProviderName,
        baseUrl = draft.baseUrl,
        model = draft.model.takeUnless {
            draft.customProviderName.isBlank() && draft.baseUrl.isBlank() && apiKey.isBlank() &&
                configuredModelIds == AiProviderPresets.codexCompatibleModelIds
        }.orEmpty(),
        apiKey = apiKey
    )
    fun applyProvider(settings: AiImportSettings, newCustomProvider: Boolean = false) {
        selectedDraft = AiProviderDraft(settings, newCustomProvider)
    }

    fun reload() {
        message = null
        autoUploadEduAdapter = AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context)
        applyProvider(AiImportSettingsStore.load(context))
    }
	LaunchedEffect(Unit) {
		SleepDownRemoteConfig.refresh(scope, force = true)
	}
    fun refreshFreeQuotaSnapshot(force: Boolean = false) {
        if (!isManagedFreeProvider || freeQuotaRefreshing) return
        if (!force && effectiveFreeAiQuota?.syncedFromServer == true) return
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
    LaunchedEffect(isManagedFreeProvider) {
        if (isManagedFreeProvider) refreshFreeQuotaSnapshot(force = false)
    }
    LaunchedEffect(
        remoteConfigState.bootstrap?.ai?.configVersion,
        remoteConfigState.bootstrap?.ai?.enabled,
        remoteConfigState.bootstrap?.ai?.keyId,
        remoteConfigState.bootstrap?.ai?.message,
        remoteConfigState.bootstrap?.aiConfigs
    ) {
        if (isManagedFreeProvider) reload()
    }
    fun saveOutgoingDraft() {
        val outgoingKey = draft.effectiveKey
        if (!isCustomProvider || hasCustomProviderDraft(outgoingKey)) {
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
    fun save(showMessage: Boolean = true): Boolean {
        val nextKey = draft.effectiveKey
        if (!aiDisabled && !isChatGptProvider && (profile.baseUrl.isBlank() || profile.defaultModel.isBlank())) {
            message = "请先填写接口地址和模型名称"
            return false
        }
        AiImportSettingsStore.save(context, AiImportSettings(profile, nextKey.takeUnless { aiDisabled }.orEmpty()))
        reload()
        if (showMessage) {
            message = if (aiDisabled) "AI 功能已关闭" else "AI 设置已保存"
        }
        return true
    }
    fun persistForExit() {
        val nextKey = draft.effectiveKey
        if (
            isCustomProvider &&
            !hasCustomProviderDraft(nextKey)
        ) {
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
    val latestPersistForExit by rememberUpdatedState<(Unit) -> Unit>({ persistForExit() })
    DisposableEffect(Unit) {
        // Saving during disposal leaves Android's Activity back dispatcher free to
        // drive the predictive-back gesture instead of waiting for a save callback.
        onDispose { latestPersistForExit(Unit) }
    }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest > 0) {
            persistForExit()
            onExitCommitFinished(true)
        }
    }

    val topPadding = detailContentTopPadding()
    val pageColor = settingsPageBackground(state.config)
    val showChatGptSignOut = isChatGptProvider && chatGptAuth.account?.isSignedIn == true && !chatGptAuth.isSigningIn
    val contentBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "ai-settings-body") {
        drawRect(pageColor)
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding() + (if (showChatGptSignOut) 60.dp else 0.dp),
        modifier = Modifier.fillMaxSize().glassBackdropProducer(contentBackdrop)
    ) {
        item(key = "ai-provider") {
            GlassPreferenceSection("服务商") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
        AiProviderPickerRow(
            presets = pickerPresets,
            selectedProviderId = draft.selectedProviderId,
            backdrop = backdrop,
            config = state.config,
            onSelected = { selectProvider(it) },
            onAddCustomProvider = { addCustomProvider() }
        )
        if (aiDisabled) {
            SettingsDivider()
            SettingsInfoRow(
                "AI 功能已停用",
                "停用后只使用本地课表，AI 不会联网；已填写的 API Key 仍会保留"
            )
        }
                }
            }
        }
        item(key = "ai-edu-auto-upload") {
            GlassPreferenceSection("共享学校适配") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = "自动共享学校导课适配",
                        subtitle = "AI 导课成功后自动分享给同校同学，只含导课规则，不含个人课表和账号；使用免费 AI 时需保持开启",
                        checked = autoUploadEduAdapter,
                        backdrop = backdrop,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
                                autoUploadEduAdapter = true
                                message = "已开启「自动共享学校导课适配」"
                            } else {
                                showDisableAutoUploadDialog = true
                            }
                        }
                    )
                }
            }
        }
        if (!aiDisabled) {
        if (isChatGptProvider) {
            item(key = "chatgpt-account") {
                ChatGptSettingsPanel(
                    config = state.config,
                    backdrop = backdrop,
                    selectedModel = draft.model,
                    reasoningEffort = effectiveReasoningEffort,
                    signingOut = chatGptSigningOut,
                    onReasoningChanged = { selected ->
                        draft.reasoningEffort = selected
                        AiImportSettingsStore.save(context, AiImportSettings(profile.copy(reasoningEffort = selected), ""))
                    },
                    onBeforeLogin = {
                        AiImportSettingsStore.save(context, AiImportSettings(profile, ""))
                    },
                    onModelsChanged = { models, selected ->
                        draft.availableModelsText = models.joinToString("\n") { it.slug }
                        draft.model = selected.slug
                        draft.supportsVision = selected.supportsImages != false
                        draft.reasoningEffort = chatGptReasoningEffort(selected.slug, draft.reasoningEffort)
                        draft.modelUsesCustomInput = false
                        // Other AI entry points must see the selected model immediately.
                        AiImportSettingsStore.save(context, AiImportSettings(
                            AiProviderPresets.normalizeChatGptProfile(profile.copy(
                                defaultModel = selected.slug,
                                availableModels = models.map { it.slug },
                                supportsVision = selected.supportsImages != false
                            )), ""
                        ))
                    }
                )
            }
        } else if (isManagedFreeProvider) {
            item(key = "ai-model-reasoning") {
                GlassPreferenceSection("模型与推理") {
                    SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
            SettingsInfoRow(
                "每日免费 AI",
                ManagedAiRemoteConfig.managedFreeStatusMessage(context)
            )
            val darkSurface = appUsesDarkTheme(state.config)
            val chatBucket = effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.CHAT)
            val chatProgress = chatBucket?.remainingFraction() ?: if (freeQuotaRefreshing) 1f else 0f
            SettingsDivider()
            SettingsConicQuotaRow(
                title = "今日免费对话额度",
                centerLabel = quotaRingCenterLabel(chatBucket, freeQuotaRefreshing),
                progress = chatProgress,
                accent = conicQuotaRingColor(
                    progress = chatProgress,
                    isExhausted = chatBucket?.isExhausted == true,
                    isUnlimited = chatBucket?.isUnlimited == true,
                    darkSurface = darkSurface
                ),
                darkSurface = darkSurface,
                subtitle = quotaRingSubtitle(chatBucket, freeQuotaRefreshing),
                glowEnabled = chatBucket != null && !chatBucket.isExhausted
            )
            val importBucket = effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.IMPORT)
            val importProgress = importBucket?.remainingFraction() ?: if (freeQuotaRefreshing) 1f else 0f
            SettingsDivider()
            SettingsConicQuotaRow(
                title = "今日免费导入额度",
                centerLabel = quotaRingCenterLabel(importBucket, freeQuotaRefreshing),
                progress = importProgress,
                accent = conicQuotaRingColor(
                    progress = importProgress,
                    isExhausted = importBucket?.isExhausted == true,
                    isUnlimited = importBucket?.isUnlimited == true,
                    darkSurface = darkSurface
                ),
                darkSurface = darkSurface,
                subtitle = quotaRingSubtitle(importBucket, freeQuotaRefreshing, freeQuotaError),
                glowEnabled = importBucket != null && !importBucket.isExhausted
            )
            SettingsDivider()
            SettingsActionRow(
                title = "远程配置与额度",
                subtitle = remoteConfigState.lastError?.let { "刷新失败：$it" }
                    ?: if (remoteConfigState.isRefreshing || freeQuotaRefreshing) "正在获取最新配置与额度…" else "打开页面时自动同步，也可手动立即刷新",
                buttonText = "刷新", iconRes = R.drawable.ic_refresh, backdrop = backdrop,
                enabled = !remoteConfigState.isRefreshing && !freeQuotaRefreshing,
                onClick = {
                    SleepDownRemoteConfig.refresh(scope, force = true)
                    refreshFreeQuotaSnapshot(force = true)
                },
            )
			if (reasoningOptions.isNotEmpty()) {
                SettingsDivider()
            SleepDownLiquidDropdownPreference(
                items = reasoningOptions.map(AiReasoningEffort::label),
                selectedIndex = reasoningOptions.indexOf(effectiveReasoningEffort).coerceAtLeast(0),
                title = "思考强度",
                backdrop = backdrop,
                config = state.config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = settingsPreferencePadding(),
                maxHeight = 300.dp,
                onExpandedChange = {},
                onSelectedIndexChange = { index ->
                    draft.reasoningEffort = reasoningOptions[index.coerceIn(reasoningOptions.indices)]
                }
            )
            }
                }
            }
        }
        } else {
        item(key = "ai-connection") {
            GlassPreferenceSection("连接与模型") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
        if (isCustomProvider) {
            SettingsTextFieldRow(
                title = "接口名称",
                value = draft.customProviderName,
                onValueChange = { draft.customProviderName = it },
                placeholder = "自定义接口"
            )
            SettingsDivider()
            AiCompatibleModelsEditor(
                config = state.config,
                value = draft.availableModelsText,
                onValueChange = { next ->
                    draft.availableModelsText = next
                    val ids = parseAiModelIdList(next, "")
                    if (ids.isNotEmpty() && ids.none { it.equals(draft.model, ignoreCase = true) }) {
                        draft.model = ids.first()
                        draft.modelUsesCustomInput = false
                    }
                }
            )
            SettingsDivider()
        }
        SettingsTextFieldRow("接口地址", draft.baseUrl, { draft.baseUrl = it }, KeyboardType.Uri)
        SettingsDivider()
        SettingsTextFieldRow(
            "模型",
            draft.model,
            {
                if (modelEditable) {
                    draft.model = it
                    draft.customModelInput = it
                    draft.modelUsesCustomInput = true
                }
            },
            enabled = modelEditable
        )
        SettingsDivider()
        if (modelOptions.isNotEmpty()) {
            val modelLabels = modelOptions.map { it.label } + "自定义"
            SleepDownLiquidDropdownPreference(
                items = modelLabels,
                selectedIndex = selectedModelOptionIndex,
                title = "常用模型",
                backdrop = backdrop,
                config = state.config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = settingsPreferencePadding(),
                maxHeight = 318.dp,
                onExpandedChange = { if (it) refreshOfficialModels() },
                onSelectedIndexChange = onModelOptionSelected
            )
            SettingsDivider()
        }
        if (AiProviderModelCatalog.endpoint(modelProfile.copy(baseUrl = normalizedBaseUrl)) != null) {
            SettingsActionRow(
                title = "官方模型列表",
                subtitle = if (draft.refreshingModels) "正在获取…" else draft.modelCatalogMessage,
                buttonText = "刷新", iconRes = R.drawable.ic_refresh, backdrop = backdrop,
                enabled = !draft.refreshingModels,
                onClick = ::refreshOfficialModels,
            )
            SettingsDivider()
        }
        SettingsTextFieldRow(
            title = if (draft.saved.apiKey.isBlank()) "API Key" else "API Key（已保存）",
            value = draft.apiKeyInput,
            onValueChange = { draft.apiKeyInput = it },
            // Password mode can trigger an OEM secure keyboard and block paste/password-manager
            // affordances. Keep the key local and encrypted, but use the normal ASCII editor.
            keyboardType = KeyboardType.Ascii,
            moveCursorToEndOnFocus = true
        )
                }
            }
        }
        item(key = "ai-capability") {
            GlassPreferenceSection("接口能力") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
        SettingsToggleRow(
            title = "Responses API",
            subtitle = if (modelSupportsResponses) {
                "开启后统一通过 Responses 接口发送请求"
            } else {
                "当前模型不支持 Responses 接口，将使用常规对话接口"
            },
            checked = draft.responsesEnabled && modelSupportsResponses,
            backdrop = backdrop,
            enabled = modelSupportsResponses,
            onCheckedChange = { draft.responsesEnabled = it }
        )
        if (draft.responsesEnabled && modelSupportsResponses) {
            SettingsDivider()
            SleepDownLiquidDropdownPreference(
                items = reasoningOptions.map(AiReasoningEffort::label),
                selectedIndex = reasoningOptions.indexOf(effectiveReasoningEffort).coerceAtLeast(0),
                title = "思考强度",
                backdrop = backdrop,
                config = state.config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = settingsPreferencePadding(),
                maxHeight = 300.dp,
                onExpandedChange = {},
                onSelectedIndexChange = { index ->
                    draft.reasoningEffort = reasoningOptions[index.coerceIn(reasoningOptions.indices)]
                }
            )
        }
        if (isCustomProvider) {
            SettingsDivider()
            SettingsToggleRow(
                title = "文件上传",
                subtitle = "允许在对话与导入时向该接口发送图片",
                checked = draft.supportsFileUpload,
                backdrop = backdrop,
                onCheckedChange = {
                    draft.supportsFileUpload = it
                    draft.supportsVision = it
                }
            )
        }
        SettingsDivider()
        val outputModes = listOf(
            StructuredOutputMode.JSON_SCHEMA,
            StructuredOutputMode.JSON_OBJECT,
            StructuredOutputMode.PROMPT_ONLY
        )
        SleepDownLiquidDropdownPreference(
            items = listOf("Schema", "JSON", "Prompt"),
            selectedIndex = outputModes.indexOf(draft.structuredOutputMode).coerceAtLeast(0),
            title = "结构化输出",
            backdrop = backdrop,
            config = state.config,
            modifier = Modifier.fillMaxWidth(),
            insideMargin = settingsPreferencePadding(),
            maxHeight = 260.dp,
            onExpandedChange = {},
            onSelectedIndexChange = { index ->
                draft.structuredOutputMode = outputModes[index.coerceIn(outputModes.indices)]
            }
        )
                }
            }
        }
        }
        if (!isChatGptProvider) {
        item(key = "ai-testing") {
            GlassPreferenceSection("测试与管理") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
        SettingsActionRow(
            title = "连接测试",
            subtitle = draft.testResult,
            buttonText = "测试", iconRes = R.drawable.ic_check, backdrop = backdrop,
            enabled = !draft.testing,
            onClick = {
                val nextKey = draft.effectiveKey
                draft.testing = true
                draft.testResult = "正在测试连接…"
                scope.launch {
                    try {
                        testAiProviderConnection(AiImportSettings(profile, nextKey))
                            .onSuccess { draft.testResult = it }
                            .onFailure { draft.testResult = it.message ?: "连接测试失败" }
                    } finally { draft.testing = false }
                }
            },
        )
        if (!isManagedFreeProvider) {
            SettingsDivider()
            SettingsActionRow(
                title = "清除 API Key", subtitle = null, buttonText = "清除",
                iconRes = R.drawable.ic_delete_history, backdrop = backdrop, destructive = true,
                onClick = {
                    AiImportSettingsStore.clearApiKey(context, draft.selectedProviderId)
                    draft.saved = AiImportSettings(profile, "")
                    draft.apiKeyInput = ""
                    message = "API Key 已清除"
                },
            )
            if (isCustomProvider) {
                SettingsDivider()
                SettingsActionRow(
                    title = "删除接口", subtitle = null, buttonText = "删除",
                    iconRes = R.drawable.ic_delete_history, backdrop = backdrop, destructive = true,
                    onClick = { showDeleteProviderConfirm = true },
                )
            }
        }
                }
            }
        }
        }
        }
        val currentMessage = message
        if (currentMessage != null) {
            item(key = "ai-message") {
                Text(
                    currentMessage,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (currentMessage.contains("请先")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (showChatGptSignOut) SettingsFloatingActionArea(pageColor, appUsesDarkTheme(state.config)) { modifier ->
        SettingsActionButton(
            label = if (chatGptSigningOut) "正在退出…" else "退出登录",
            backdrop = contentBackdrop,
            enabled = !chatGptSigningOut,
            modifier = modifier,
            destructive = true,
            glowing = true,
            onClick = {
                if (!chatGptSigningOut) {
                    chatGptSigningOut = true
                    scope.launch {
                        try { message = ChatGptAuthManager.signOut(context).message }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { message = "退出未完成，请重试。" }
                        finally { chatGptSigningOut = false }
                    }
                }
            }
        )
    }
    }
    if (showDeleteProviderConfirm) {
        LiquidAlertDialog(
            title = "删除自定义接口？",
            message = "将删除此接口的名称、地址、模型和本机保存的 API Key，不会影响其他接口。",
            actions = listOf(
                LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) {
                    showDeleteProviderConfirm = false
                },
                LiquidAlertAction("删除", LiquidAlertActionStyle.Destructive) {
                    val deletedName = effectiveCustomProviderName
                    AiImportSettingsStore.deleteCustomProvider(context, draft.selectedProviderId)
                    providerListRevision++
                    showDeleteProviderConfirm = false
                    reload()
                    message = "已删除 $deletedName"
                }
            ),
            config = state.config,
            onDismissRequest = { showDeleteProviderConfirm = false }
        )
    }
    if (showDisableAutoUploadDialog) {
        LiquidAlertDialog(
            title = "关闭后无法使用免费 AI",
            message = "免费 AI 由开发者承担费用，大家共享的学校导课规则也能帮到更多同校同学。\n\n" +
                "关闭后将无法使用每日免费 AI（自己的 API Key 或 ChatGPT 账号不受影响）。共享内容只含学校导课规则，绝不会上传你的课表、账号或密码。",
            actions = listOf(
                LiquidAlertAction("保持开启", LiquidAlertActionStyle.Cancel) {
                    showDisableAutoUploadDialog = false
                },
                LiquidAlertAction("确认关闭", LiquidAlertActionStyle.Destructive) {
                    showDisableAutoUploadDialog = false
                    AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, false)
                    autoUploadEduAdapter = false
                    if (AiProviderPresets.isManagedFreeId(draft.selectedProviderId)) {
                        reload()
                    }
                    message = "已关闭自动共享学校导课适配，当前无法使用每日免费 AI"
                }
            ),
            config = state.config,
            onDismissRequest = { showDisableAutoUploadDialog = false }
        )
    }
    if (showFreeAiRequiresUploadDialog) {
        LiquidAlertDialog(
            title = "需要先开启共享学校适配",
            message = "你已关闭「自动共享学校导课适配」，暂时无法使用每日免费 AI。\n\n" +
                "免费 AI 由开发者承担费用，需要大家一起完善各校导课支持。开启后即可继续使用，也可以改用自己的 API Key 或 ChatGPT 账号。",
            actions = listOf(
                LiquidAlertAction("暂不开启", LiquidAlertActionStyle.Cancel) {
                    showFreeAiRequiresUploadDialog = false
                },
                LiquidAlertAction("开启并启用免费 AI", LiquidAlertActionStyle.Primary) {
                    showFreeAiRequiresUploadDialog = false
                    AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
                    autoUploadEduAdapter = true
                    selectProvider(AiProviderPresets.dailyFree.id)
                    AiImportSettingsStore.enableManagedFreeAi(context)
                    reload()
                    message = "已开启自动共享学校导课适配并切换为每日免费 AI"
                }
            ),
            config = state.config,
            onDismissRequest = { showFreeAiRequiresUploadDialog = false }
        )
    }
}
