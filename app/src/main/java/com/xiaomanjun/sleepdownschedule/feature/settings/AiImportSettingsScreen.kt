package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteConfigState
import com.xiaomanjun.sleepdownschedule.core.ui.controls.conicQuotaRingColor
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsFloatingActionArea
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaState
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiProviderModelCatalog
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.ManagedAiRemoteConfig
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
    val controller = rememberAiImportSettingsController(context, scope)
    val remoteConfigState by SleepDownRemoteConfig.state.collectAsStateWithLifecycle()
    val freeAiQuotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val effectiveFreeAiQuota = freeAiQuotaState ?: remember(context) { FreeAiQuotaStore.current(context) }
    val chatGptAuth by ChatGptAuthManager.state.collectAsStateWithLifecycle()

    val draft = controller.draft
    val savedPresets = remember(controller.providerListRevision) {
        controller.savedSelectablePresets()
    }
    val pickerPresets = remember(
        savedPresets,
        draft.selectedProviderId,
        draft.customProviderName,
        draft.saved.profile
    ) {
        controller.selectablePresetsWithPreview(savedPresets)
    }
    val officialModelCatalog = remember(draft.selectedProviderId, draft.baseUrl, draft.modelCatalogRevision) {
        controller.cachedOfficialCatalog()
    }
    val selection = remember(
        controller.selectedPreset, draft.model, draft.availableModelsText,
        draft.supportsVision, officialModelCatalog
    ) {
        controller.modelSelection(officialModelCatalog)
    }
    val effectiveReasoningEffort = controller.effectiveReasoningEffort(selection)
    val profile = controller.buildCurrentProfile(officialModelCatalog, selection)

    LaunchedEffect(Unit) {
        SleepDownRemoteConfig.refresh(scope, force = true)
    }
    LaunchedEffect(controller.isManagedFreeProvider) {
        if (controller.isManagedFreeProvider) {
            controller.refreshFreeQuotaSnapshot(effectiveFreeAiQuota, force = false)
        }
    }
    LaunchedEffect(
        remoteConfigState.bootstrap?.ai?.configVersion,
        remoteConfigState.bootstrap?.ai?.enabled,
        remoteConfigState.bootstrap?.ai?.keyId,
        remoteConfigState.bootstrap?.ai?.message,
        remoteConfigState.bootstrap?.aiConfigs
    ) {
        if (controller.isManagedFreeProvider) controller.reload()
    }
    val latestPersistForExit by rememberUpdatedState<() -> Unit>(controller::persistForExit)
    DisposableEffect(Unit) {
        // Saving during disposal leaves Android's Activity back dispatcher free to
        // drive the predictive-back gesture instead of waiting for a save callback.
        onDispose { latestPersistForExit() }
    }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest > 0) {
            controller.persistForExit()
            onExitCommitFinished(true)
        }
    }

    val topPadding = detailContentTopPadding()
    val pageColor = settingsPageBackground(state.config)
    val showChatGptSignOut = controller.isChatGptProvider &&
        chatGptAuth.account?.isSignedIn == true &&
        !chatGptAuth.isSigningIn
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
                            onSelected = controller::selectProvider,
                            onAddCustomProvider = controller::addCustomProvider
                        )
                        if (controller.aiDisabled) {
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
                            checked = controller.autoUploadEduAdapter,
                            backdrop = backdrop,
                            onCheckedChange = controller::setAutoUploadEduAdapterRequested
                        )
                    }
                }
            }
            if (!controller.aiDisabled) {
                when {
                    controller.isChatGptProvider -> item(key = "chatgpt-account") {
                        ChatGptSettingsPanel(
                            config = state.config,
                            backdrop = backdrop,
                            selectedModel = draft.model,
                            reasoningEffort = effectiveReasoningEffort,
                            signingOut = controller.chatGptSigningOut,
                            onReasoningChanged = { controller.onChatGptReasoningChanged(profile, it) },
                            onBeforeLogin = { controller.onChatGptBeforeLogin(profile) },
                            onModelsChanged = { models, selected ->
                                controller.onChatGptModelsChanged(profile, models, selected)
                            }
                        )
                    }
                    controller.isManagedFreeProvider -> aiManagedFreeProviderItem(
                        config = state.config,
                        backdrop = backdrop,
                        controller = controller,
                        remoteConfigState = remoteConfigState,
                        effectiveFreeAiQuota = effectiveFreeAiQuota,
                        reasoningOptions = selection.reasoningOptions,
                        effectiveReasoningEffort = effectiveReasoningEffort,
                        onRefreshAll = {
                            SleepDownRemoteConfig.refresh(scope, force = true)
                            controller.refreshFreeQuotaSnapshot(effectiveFreeAiQuota, force = true)
                        }
                    )
                    else -> aiConfigurableProviderItems(
                        config = state.config,
                        backdrop = backdrop,
                        controller = controller,
                        selection = selection,
                        effectiveReasoningEffort = effectiveReasoningEffort
                    )
                }
                if (!controller.isChatGptProvider) {
                    aiTestingAndManagementItem(
                        config = state.config,
                        backdrop = backdrop,
                        controller = controller,
                        profile = profile
                    )
                }
            }
            val currentMessage = controller.message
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
        if (showChatGptSignOut) {
            SettingsFloatingActionArea(pageColor, appUsesDarkTheme(state.config)) { modifier ->
                SettingsActionButton(
                    label = if (controller.chatGptSigningOut) "正在退出…" else "退出登录",
                    backdrop = contentBackdrop,
                    enabled = !controller.chatGptSigningOut,
                    modifier = modifier,
                    destructive = true,
                    glowing = true,
                    onClick = controller::signOutChatGpt
                )
            }
        }
    }
    AiSettingsDialogs(controller = controller, config = state.config)
}

private fun LazyListScope.aiManagedFreeProviderItem(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    controller: AiImportSettingsController,
    remoteConfigState: RemoteConfigState,
    effectiveFreeAiQuota: FreeAiQuotaState?,
    reasoningOptions: List<AiReasoningEffort>,
    effectiveReasoningEffort: AiReasoningEffort,
    onRefreshAll: () -> Unit
) {
    item(key = "ai-model-reasoning") {
        val context = LocalContext.current
        GlassPreferenceSection("模型与推理") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow("每日免费 AI", ManagedAiRemoteConfig.managedFreeStatusMessage(context))
                val darkSurface = appUsesDarkTheme(config)
                val chatBucket = effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.CHAT)
                val chatProgress = chatBucket?.remainingFraction() ?: if (controller.freeQuotaRefreshing) 1f else 0f
                SettingsDivider()
                SettingsConicQuotaRow(
                    title = "今日免费对话额度",
                    centerLabel = quotaRingCenterLabel(chatBucket, controller.freeQuotaRefreshing),
                    progress = chatProgress,
                    accent = conicQuotaRingColor(
                        progress = chatProgress,
                        isExhausted = chatBucket?.isExhausted == true,
                        isUnlimited = chatBucket?.isUnlimited == true,
                        darkSurface = darkSurface
                    ),
                    darkSurface = darkSurface,
                    subtitle = quotaRingSubtitle(chatBucket, controller.freeQuotaRefreshing),
                    glowEnabled = chatBucket != null && !chatBucket.isExhausted
                )
                val importBucket = effectiveFreeAiQuota?.bucket(FreeAiQuotaKind.IMPORT)
                val importProgress = importBucket?.remainingFraction() ?: if (controller.freeQuotaRefreshing) 1f else 0f
                SettingsDivider()
                SettingsConicQuotaRow(
                    title = "今日免费导入额度",
                    centerLabel = quotaRingCenterLabel(importBucket, controller.freeQuotaRefreshing),
                    progress = importProgress,
                    accent = conicQuotaRingColor(
                        progress = importProgress,
                        isExhausted = importBucket?.isExhausted == true,
                        isUnlimited = importBucket?.isUnlimited == true,
                        darkSurface = darkSurface
                    ),
                    darkSurface = darkSurface,
                    subtitle = quotaRingSubtitle(importBucket, controller.freeQuotaRefreshing, controller.freeQuotaError),
                    glowEnabled = importBucket != null && !importBucket.isExhausted
                )
                SettingsDivider()
                SettingsActionRow(
                    title = "远程配置与额度",
                    subtitle = remoteConfigState.lastError?.let { "刷新失败：$it" }
                        ?: if (remoteConfigState.isRefreshing || controller.freeQuotaRefreshing) "正在获取最新配置与额度…"
                        else "打开页面时自动同步，也可手动立即刷新",
                    buttonText = "刷新",
                    iconRes = R.drawable.ic_refresh,
                    backdrop = backdrop,
                    enabled = !remoteConfigState.isRefreshing && !controller.freeQuotaRefreshing,
                    onClick = onRefreshAll
                )
                if (reasoningOptions.isNotEmpty()) {
                    SettingsDivider()
                    SleepDownLiquidDropdownPreference(
                        items = reasoningOptions.map(AiReasoningEffort::label),
                        selectedIndex = reasoningOptions.indexOf(effectiveReasoningEffort).coerceAtLeast(0),
                        title = "思考强度",
                        backdrop = backdrop,
                        config = config,
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = settingsPreferencePadding(),
                        maxHeight = 300.dp,
                        onExpandedChange = {},
                        onSelectedIndexChange = { index ->
                            controller.draft.reasoningEffort = reasoningOptions[index.coerceIn(reasoningOptions.indices)]
                        }
                    )
                }
            }
        }
    }
}

private fun LazyListScope.aiConfigurableProviderItems(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    controller: AiImportSettingsController,
    selection: AiSettingsModelSelection,
    effectiveReasoningEffort: AiReasoningEffort
) {
    val draft = controller.draft
    val modelProfile = selection.profile
    val modelOptions = selection.options
    val modelEditable = !controller.isManagedFreeProvider && !controller.isChatGptProvider &&
        (modelOptions.isEmpty() || draft.modelUsesCustomInput)
    val modelSupportsResponses = selection.supportsResponses
    val reasoningOptions = selection.reasoningOptions

    item(key = "ai-connection") {
        GlassPreferenceSection("连接与模型") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                if (controller.isCustomProvider) {
                    SettingsTextFieldRow(
                        title = "接口名称",
                        value = draft.customProviderName,
                        onValueChange = { draft.customProviderName = it },
                        placeholder = "自定义接口"
                    )
                    SettingsDivider()
                    AiCompatibleModelsEditor(
                        config = config,
                        value = draft.availableModelsText,
                        onValueChange = controller::onCustomModelsTextChanged
                    )
                    SettingsDivider()
                }
                SettingsTextFieldRow("接口地址", draft.baseUrl, { draft.baseUrl = it }, KeyboardType.Uri)
                SettingsDivider()
                SettingsTextFieldRow(
                    "模型",
                    draft.model,
                    { controller.onModelTextChanged(it, modelEditable) },
                    enabled = modelEditable
                )
                SettingsDivider()
                if (modelOptions.isNotEmpty()) {
                    SleepDownLiquidDropdownPreference(
                        items = modelOptions.map { it.label } + "自定义",
                        selectedIndex = selection.index,
                        title = "常用模型",
                        backdrop = backdrop,
                        config = config,
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = settingsPreferencePadding(),
                        maxHeight = 318.dp,
                        onExpandedChange = { if (it) controller.refreshOfficialModels(modelProfile) },
                        onSelectedIndexChange = { controller.onModelOptionSelected(it, modelOptions) }
                    )
                    SettingsDivider()
                }
                if (AiProviderModelCatalog.endpoint(modelProfile.copy(baseUrl = controller.normalizedBaseUrl)) != null) {
                    SettingsActionRow(
                        title = "官方模型列表",
                        subtitle = if (draft.refreshingModels) "正在获取…" else draft.modelCatalogMessage,
                        buttonText = "刷新",
                        iconRes = R.drawable.ic_refresh,
                        backdrop = backdrop,
                        enabled = !draft.refreshingModels,
                        onClick = { controller.refreshOfficialModels(modelProfile) }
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
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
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
                        config = config,
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = settingsPreferencePadding(),
                        maxHeight = 300.dp,
                        onExpandedChange = {},
                        onSelectedIndexChange = { index ->
                            draft.reasoningEffort = reasoningOptions[index.coerceIn(reasoningOptions.indices)]
                        }
                    )
                }
                if (controller.isCustomProvider) {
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
                    config = config,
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

private fun LazyListScope.aiTestingAndManagementItem(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    controller: AiImportSettingsController,
    profile: AiProviderProfile
) {
    val draft = controller.draft
    item(key = "ai-testing") {
        GlassPreferenceSection("测试与管理") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsActionRow(
                    title = "连接测试",
                    subtitle = draft.testResult,
                    buttonText = "测试",
                    iconRes = R.drawable.ic_check,
                    backdrop = backdrop,
                    enabled = !draft.testing,
                    onClick = { controller.testConnection(profile) }
                )
                if (!controller.isManagedFreeProvider) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = "清除 API Key",
                        subtitle = null,
                        buttonText = "清除",
                        iconRes = R.drawable.ic_delete_history,
                        backdrop = backdrop,
                        destructive = true,
                        onClick = { controller.clearApiKey(profile) }
                    )
                    if (controller.isCustomProvider) {
                        SettingsDivider()
                        SettingsActionRow(
                            title = "删除接口",
                            subtitle = null,
                            buttonText = "删除",
                            iconRes = R.drawable.ic_delete_history,
                            backdrop = backdrop,
                            destructive = true,
                            onClick = { controller.showDeleteProviderConfirm = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSettingsDialogs(
    controller: AiImportSettingsController,
    config: ScheduleConfigEntity
) {
    if (controller.showDeleteProviderConfirm) {
        LiquidAlertDialog(
            title = "删除自定义接口？",
            message = "将删除此接口的名称、地址、模型和本机保存的 API Key，不会影响其他接口。",
            actions = listOf(
                LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) {
                    controller.showDeleteProviderConfirm = false
                },
                LiquidAlertAction("删除", LiquidAlertActionStyle.Destructive, onClick = controller::confirmDeleteCustomProvider)
            ),
            config = config,
            onDismissRequest = { controller.showDeleteProviderConfirm = false }
        )
    }
    if (controller.showDisableAutoUploadDialog) {
        LiquidAlertDialog(
            title = "关闭后无法使用免费 AI",
            message = "免费 AI 由开发者承担费用，大家共享的学校导课规则也能帮到更多同校同学。\n\n" +
                "关闭后将无法使用每日免费 AI（自己的 API Key 或 ChatGPT 账号不受影响）。共享内容只含学校导课规则，绝不会上传你的课表、账号或密码。",
            actions = listOf(
                LiquidAlertAction("保持开启", LiquidAlertActionStyle.Cancel) {
                    controller.showDisableAutoUploadDialog = false
                },
                LiquidAlertAction("确认关闭", LiquidAlertActionStyle.Destructive, onClick = controller::confirmDisableAutoUploadEduAdapter)
            ),
            config = config,
            onDismissRequest = { controller.showDisableAutoUploadDialog = false }
        )
    }
    if (controller.showFreeAiRequiresUploadDialog) {
        LiquidAlertDialog(
            title = "需要先开启共享学校适配",
            message = "你已关闭「自动共享学校导课适配」，暂时无法使用每日免费 AI。\n\n" +
                "免费 AI 由开发者承担费用，需要大家一起完善各校导课支持。开启后即可继续使用，也可以改用自己的 API Key 或 ChatGPT 账号。",
            actions = listOf(
                LiquidAlertAction("暂不开启", LiquidAlertActionStyle.Cancel) {
                    controller.showFreeAiRequiresUploadDialog = false
                },
                LiquidAlertAction("开启并启用免费 AI", LiquidAlertActionStyle.Primary, onClick = controller::confirmEnableFreeAiWithAutoUpload)
            ),
            config = config,
            onDismissRequest = { controller.showFreeAiRequiresUploadDialog = false }
        )
    }
}
