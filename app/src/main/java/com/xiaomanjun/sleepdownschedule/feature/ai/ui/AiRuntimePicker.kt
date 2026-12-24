package com.xiaomanjun.sleepdownschedule.feature.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.settings.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiProviderModelCatalog
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidCascadingPopup
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidMenuItem
import kotlinx.coroutines.CancellationException

@Stable
internal class AiRuntimePickerState(initialSettings: AiImportSettings) {
    var settings by mutableStateOf(initialSettings)
        private set
    var expanded by mutableStateOf(false)
        private set
    internal var revision by mutableIntStateOf(0)
    internal var popupSession by mutableIntStateOf(0)
        private set
    internal var retainedAnchorLabel by mutableStateOf<String?>(null)
        private set
    internal var triggerTransferred by mutableStateOf(false)
        private set
    internal val label: String get() = retainedAnchorLabel ?: currentLabel
    private val currentLabel: String get() = settings.profile.managedModelDisplayName
        ?: settings.profile.defaultModel.ifBlank {
            if (settings.profile.id == AiProviderPresets.chatGpt.id) "ChatGPT" else settings.profile.displayName
        }

    fun open() {
        // Toggle instead of "set true": if a host ever dropped the popup without resetting the
        // state, a plain tap must still recover the picker instead of being swallowed.
        if (!expanded && retainedAnchorLabel == null) {
            retainedAnchorLabel = currentLabel
            popupSession++
        }
        expanded = !expanded
    }

    fun dismiss() {
        expanded = false
    }

    internal fun onPopupMeasured() {
        if (expanded) triggerTransferred = true
    }

    internal fun onDismissFinished() {
        if (expanded) return // A late exit callback cannot release a reopened popup's anchor.
        triggerTransferred = false
        retainedAnchorLabel = null
    }

    internal fun releaseHost() {
        expanded = false
        onDismissFinished()
    }

    internal fun commit(next: AiImportSettings) {
        settings = next
        revision++
    }
}

@Composable
internal fun AiProviderProfile.providerLabel(): String =
    if (id == AiProviderPresets.chatGpt.id) stringResource(R.string.ai_chatgpt_account) else displayName

@Composable
internal fun rememberAiRuntimePickerState(): AiRuntimePickerState {
    val context = LocalContext.current
    return remember(context) { AiRuntimePickerState(AiImportSettingsStore.load(context)) }
}

@Composable
internal fun AiRuntimePicker(
    state: AiRuntimePickerState,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    labelMaxWidth: Dp = 104.dp,
    embedded: Boolean = false,
    foregroundOverride: Color? = null,
    onSettingsChanged: (AiImportSettings) -> Unit = {}
) {
    val context = LocalContext.current
    // Settings pages expose their complete root underlay through LocalSettingsPopupBackdrop. The
    // home Agent has no settings scaffold, so use the same complete dialog-scene producer that its
    // root Miuix host keeps outside the popup tree before falling back to the trigger's local glass.
    val popupBackdrop = LocalSettingsPopupBackdrop.current
        ?: LocalCenteredDialogSceneBackdrop.current
        ?: backdrop
    val foreground = foregroundOverride ?: if (embedded) {
        glassForegroundColor(config)
    } else {
        sleepDownPanelForegroundColor(config)
    }
    // The cascading surface owns the final popup tint. Resolve its rows against that actual
    // light/dark glass surface instead of inheriting a possibly different composer foreground.
    val popupForeground = if (appUsesDarkTheme(config)) {
        Color.White
    } else {
        Color(0xFF111111)
    }
    val lightGlass = glassUsesLightStyle(config)
    val auth by ChatGptAuthManager.state.collectAsStateWithLifecycle()
    val settingsChanges by AiImportSettingsStore.changes.collectAsStateWithLifecycle()
    LaunchedEffect(auth.account, auth.models, settingsChanges, state.settings.profile.id) {
        val refreshed = AiImportSettingsStore.loadProvider(context, state.settings.profile.id)
        if (refreshed != state.settings) {
            state.commit(refreshed)
            onSettingsChanged(refreshed)
        }
    }
    LaunchedEffect(state.expanded, state.settings.profile.id) {
        if (!state.expanded) return@LaunchedEffect
        val selected = state.settings
        if (AiProviderModelCatalog.endpoint(selected.profile) == null || selected.apiKey.isBlank()) return@LaunchedEffect
        try {
            AiProviderModelCatalog.refresh(context, selected)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed discovery keeps the last usable list; it must not block model selection.
        }
    }
    val profiles = remember(state.revision, settingsChanges, auth.account) {
        AiImportSettingsStore.selectableProfiles(context)
            .filter { it.id != AiProviderPresets.none.id }
            .filter { profile ->
                if (profile.id == AiProviderPresets.chatGpt.id) {
                    com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager.hasSession(context)
                } else if (AiProviderPresets.isManagedFreeId(profile.id)) {
                    AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context) &&
                        AiImportSettingsStore.loadProvider(context, profile.id).apiKey.isNotBlank()
                } else AiImportSettingsStore.loadProvider(context, profile.id).apiKey.isNotBlank()
            }
    }
    val modelOptions = remember(state.settings.profile, state.revision, settingsChanges) {
        AiProviderPresets.modelOptions(state.settings.profile)
    }
    val efforts = remember(state.settings.profile, state.revision) {
        AiProviderPresets.reasoningEfforts(state.settings.profile)
    }
    val responsesEnabled = AiProviderPresets.shouldUseResponses(state.settings.profile)
    val reasoningAvailable = responsesEnabled || (
        AiProviderPresets.isManagedFreeId(state.settings.profile.id) &&
            state.settings.profile.managedReasoningOptions != null
        )

    fun commit(next: AiImportSettings) {
        AiImportSettingsStore.save(context, next)
        val refreshed = AiImportSettingsStore.loadProvider(context, next.profile.id)
        state.commit(refreshed)
        onSettingsChanged(refreshed)
    }

    val menuItems = listOf(
        SleepDownLiquidMenuItem(
            key = "provider",
            text = stringResource(R.string.ai_provider),
            enabled = profiles.isNotEmpty(),
            children = profiles.map { profile ->
                SleepDownLiquidMenuItem(
                    key = "provider-${profile.id}",
                    text = profile.providerLabel(),
                    selected = profile.id == state.settings.profile.id,
                    onClick = {
                        commit(AiImportSettingsStore.loadProvider(context, profile.id))
                    }
                )
            }
        ),
        SleepDownLiquidMenuItem(
            key = "model",
            text = stringResource(R.string.ai_model),
            enabled = modelOptions.isNotEmpty(),
            children = modelOptions.mapIndexed { index, option ->
                SleepDownLiquidMenuItem(
                    key = "model-$index-${option.model}",
                    text = if (AiProviderPresets.isManagedFreeId(state.settings.profile.id)) option.label else option.model,
                    selected = option.model.equals(
                        state.settings.profile.defaultModel,
                        ignoreCase = true
                    ),
                    onClick = {
                        val currentProfile = state.settings.profile
                        val preservedModels = (currentProfile.availableModels + option.model)
                            .map(String::trim)
                            .filter(String::isNotBlank)
                            .distinctBy(String::lowercase)
                        val candidate = currentProfile.copy(
                            defaultModel = option.model,
                            availableModels = preservedModels
                        )
                        val supportedEfforts = AiProviderPresets.reasoningEfforts(candidate)
                        val nextProfile = candidate.copy(
                            reasoningEffort = candidate.reasoningEffort.takeIf { it in supportedEfforts }
                                ?: AiReasoningEffort.MEDIUM.takeIf { AiProviderPresets.isChatGptId(candidate.id) }
                                ?: supportedEfforts.firstOrNull()
                                ?: candidate.reasoningEffort
                        )
                        commit(state.settings.copy(profile = nextProfile))
                    }
                )
            }
        ),
        SleepDownLiquidMenuItem(
            key = "reasoning",
            text = stringResource(R.string.ai_reasoning_effort),
            enabled = reasoningAvailable && efforts.isNotEmpty(),
            summary = if (reasoningAvailable) null else stringResource(R.string.ai_responses_required),
            children = if (reasoningAvailable) {
                efforts.map { effort ->
                    SleepDownLiquidMenuItem(
                        key = "reasoning-${effort.name}",
                        text = effort.label,
                        selected = effort == state.settings.profile.reasoningEffort,
                        onClick = {
                            commit(
                                state.settings.copy(
                                    profile = state.settings.profile.copy(reasoningEffort = effort)
                                )
                            )
                        }
                    )
                }
            } else {
                emptyList()
            }
        )
    )
    val visibleMenuItems = menuItems.filterNot {
        it.key == "reasoning" && state.settings.profile.managedReasoningLocked
    }
    // A popup cannot survive its host Activity being paused; reset the state so the trigger is
    // usable again when the page resumes.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) state.releaseHost()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); state.releaseHost() }
    }
    Box(
        modifier = Modifier
            .wrapContentSize()
    ) {
        val shape = Capsule()
        val labelContent: @Composable () -> Unit = {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.label,
                    color = foreground.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = labelMaxWidth)
                )
            }
        }
        if (embedded) {
            Box(
                modifier = modifier
                    .graphicsLayer { alpha = if (state.triggerTransferred) 0f else 1f }
                    .heightIn(min = 32.dp)
                    .clip(shape)
                    .background(foreground.copy(alpha = 0.045f))
                    .border(
                        width = 0.75.dp,
                        color = foreground.copy(alpha = 0.14f),
                        shape = shape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = state::open
                    )
            ) {
                labelContent()
            }
        } else {
            GlassSurface(
                backdrop = backdrop,
                config = config,
                modifier = modifier.heightIn(min = 32.dp)
                    .graphicsLayer { alpha = if (state.triggerTransferred) 0f else 1f },
                shape = shape,
                tokens = GlassTokens.pill(intensity = 0.72f).copy(
                    blur = 8.dp,
                    surfaceAlpha = if (lightGlass) 0.14f else 0.10f,
                    shadowAlpha = 0.06f
                ),
                baseSurfaceColorOverride = if (lightGlass) {
                    Color.White
                } else {
                    Color(0xFF111318)
                },
                onClick = state::open
            ) {
                labelContent()
            }
        }
        // Miuix retains measured parent/host bounds while closed. A complete new opening
        // must measure the current anchor (especially after IME movement); a reversal keeps
        // the same session so its in-flight spring and source geometry remain continuous.
        key(state.popupSession) {
        SleepDownLiquidCascadingPopup(
            show = state.expanded,
            items = visibleMenuItems,
            onDismissRequest = state::dismiss,
            backdrop = popupBackdrop,
            config = config,
            contentColor = popupForeground,
            itemTextStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
            morphFromAnchor = true,
            collapseContent = {
                // The source remains visible while the root popup obtains its first geometry.
                Box(Modifier.onGloballyPositioned { state.onPopupMeasured() }) { labelContent() }
            },
            onDismissFinished = state::onDismissFinished
        )
        }
    }
}
