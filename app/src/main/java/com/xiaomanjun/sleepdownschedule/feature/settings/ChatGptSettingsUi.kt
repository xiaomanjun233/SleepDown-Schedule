package com.xiaomanjun.sleepdownschedule.feature.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.ui.settings.settingsPreferencePadding
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptUsageStatus
import com.xiaomanjun.sleepdownschedule.feature.ai.model.chatGptReasoningEfforts
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthException
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptBrowser
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptModel
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ChatGptSettingsPanel(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    selectedModel: String,
    reasoningEffort: AiReasoningEffort,
    signingOut: Boolean,
    onReasoningChanged: (AiReasoningEffort) -> Unit,
    onBeforeLogin: () -> Unit,
    onModelsChanged: (List<ChatGptModel>, ChatGptModel) -> Unit
) {
    val context = LocalContext.current
    val strings = context.resources
    val scope = rememberCoroutineScope()
    val auth by ChatGptAuthManager.state.collectAsStateWithLifecycle()
    val usage by ChatGptUsageStatus.state.collectAsStateWithLifecycle()
    val account = auth.account
    val models = auth.models
    val signedIn = account?.isSignedIn == true
    val planEnabled = signedIn && account?.planUsageEnabled == true
    var actionMessage by remember(account?.id) { mutableStateOf<String?>(null) }
    val latestSelectedModel by rememberUpdatedState(selectedModel)
    val latestModelsChanged by rememberUpdatedState(onModelsChanged)

    suspend fun refreshModels() {
        actionMessage = null
        try {
            val refreshed = ChatGptAuthManager.models(context)
            if (refreshed.isEmpty()) actionMessage = strings.getString(R.string.settings_detail_chatgpt_models_missing)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ChatGptAuthException) {
            actionMessage = error.message
        } catch (_: Exception) {
            actionMessage = strings.getString(R.string.settings_detail_models_read_failed)
        }
    }

    LaunchedEffect(Unit) { ChatGptAuthManager.initialize(context) }
    LaunchedEffect(account?.id, signedIn, planEnabled, auth.isSigningIn) {
        if (planEnabled && !auth.isSigningIn) refreshModels()
    }
    LaunchedEffect(account?.id, models, selectedModel) {
        if (models.isNotEmpty()) {
            val selected = models.firstOrNull { it.slug == latestSelectedModel } ?: models.first()
            latestModelsChanged(models, selected)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        GlassPreferenceSection(strings.getString(R.string.settings_detail_chatgpt_account)) {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    title = if (signedIn) account.email ?: account.displayName ?: "ChatGPT" else strings.getString(R.string.settings_detail_connect_chatgpt),
                    body = when {
                        auth.isSigningIn -> auth.loginStage.label
                        planEnabled -> strings.getString(R.string.settings_detail_chatgpt_authorized)
                        signedIn -> strings.getString(R.string.settings_detail_chatgpt_authorization_pending)
                        else -> strings.getString(R.string.settings_detail_chatgpt_login_summary)
                    },
                    badgeText = when {
                        auth.isSigningIn -> strings.getString(R.string.settings_detail_login_in_progress)
                        planEnabled -> strings.getString(R.string.settings_detail_connected)
                        signedIn -> strings.getString(R.string.settings_detail_authorization_pending)
                        else -> null
                    }
                )
                if (auth.isSigningIn || !planEnabled) {
                    Column(Modifier.fillMaxWidth().padding(settingsPreferencePadding()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsActionButton(
                            label = when {
                                auth.isSigningIn -> strings.getString(R.string.settings_detail_cancel_login)
                                signedIn -> strings.getString(R.string.settings_detail_authorize_access)
                                else -> strings.getString(R.string.settings_detail_login_chatgpt)
                            },
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(), enabled = !signingOut,
                            monochrome = auth.isSigningIn,
                            onClick = {
                                if (auth.isSigningIn) {
                                    ChatGptAuthManager.cancelLogin()
                                } else {
                                    actionMessage = null
                                    onBeforeLogin()
                                    ChatGptAuthManager.startLogin(context, requestConsent = signedIn)
                                }
                            }
                        )
                        if (!auth.isSigningIn) Text(strings.getString(R.string.settings_detail_browser_authorization),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                (actionMessage ?: auth.errorMessage)?.let {
                    Text(it, modifier = Modifier.padding(settingsPreferencePadding()),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (account != null && !auth.isSigningIn) {
                    SettingsDivider()
                    SettingsNavigationRow(title = strings.getString(R.string.settings_detail_other_account), enabled = !signingOut) {
                        actionMessage = null
                        onBeforeLogin()
                        ChatGptAuthManager.startLogin(context, addAccount = true, requestConsent = true)
                    }
                }
            }
        }
        if (planEnabled) {
            GlassPreferenceSection(strings.getString(R.string.settings_detail_model_thinking)) {
                SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                    if (models.isNotEmpty()) {
                        SleepDownLiquidDropdownPreference(
                            items = models.map { it.displayName },
                            selectedIndex = models.indexOfFirst { it.slug == selectedModel }.coerceAtLeast(0),
                            title = strings.getString(R.string.settings_detail_current_model), backdrop = backdrop, config = config,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !signingOut,
                            onSelectedIndexChange = { index -> models.getOrNull(index)?.let { onModelsChanged(models, it) } }
                        )
                        SettingsDivider()
                        val efforts = chatGptReasoningEfforts(selectedModel)
                        if (efforts.isNotEmpty()) {
                            SleepDownLiquidDropdownPreference(
                                items = efforts.map { it.label },
                                selectedIndex = efforts.indexOf(reasoningEffort).coerceAtLeast(0),
                                title = strings.getString(R.string.ai_reasoning_effort), backdrop = backdrop, config = config,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !signingOut,
                                onSelectedIndexChange = { index -> efforts.getOrNull(index)?.let(onReasoningChanged) }
                            )
                        } else {
                            SettingsInfoRow(strings.getString(R.string.ai_reasoning_effort), strings.getString(R.string.settings_detail_model_no_reasoning))
                        }
                        SettingsDivider()
                    }
                    SettingsActionRow(
                        title = strings.getString(R.string.settings_detail_model_list),
                        subtitle = when {
                            auth.isLoadingModels -> strings.getString(R.string.settings_detail_fetching)
                            models.isEmpty() -> strings.getString(R.string.settings_detail_models_unavailable)
                            else -> null
                        },
                        buttonText = strings.getString(R.string.settings_detail_refresh), iconRes = R.drawable.ic_refresh, backdrop = backdrop,
                        enabled = !auth.isLoadingModels && !auth.isSigningIn && !signingOut,
                        onClick = { scope.launch { refreshModels() } },
                    )
                }
            }
        }
        GlassPreferenceSection(strings.getString(R.string.settings_detail_usage)) {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    title = if (planEnabled) usage.status else strings.getString(R.string.settings_detail_usage_managed),
                    body = buildString {
                        if (planEnabled) {
                            usage.checkedAtMillis?.let {
                                append(DateFormat.getTimeFormat(context).format(Date(it))).append(" · ")
                            }
                            usage.diagnostic?.let { append(it).append("\n") }
                        }
                        append(strings.getString(R.string.settings_detail_usage_recent))
                    },
                    badgeText = if (planEnabled && usage.limitReached) strings.getString(R.string.settings_detail_usage_limited) else null
                )
                SettingsDivider()
                SettingsNavigationRow(
                    title = strings.getString(R.string.settings_detail_manage_usage), subtitle = strings.getString(R.string.settings_detail_manage_usage_summary),
                    onClick = {
                        try { ChatGptBrowser.open(context, "https://chatgpt.com/settings/usage") }
                        catch (error: ChatGptAuthException) { actionMessage = error.message }
                    },
                )
            }
        }
    }
}
