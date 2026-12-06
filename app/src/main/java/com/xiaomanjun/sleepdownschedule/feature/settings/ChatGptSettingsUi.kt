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
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.core.ui.settings.settingsPreferencePadding
import com.xiaomanjun.sleepdownschedule.feature.importing.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.importing.ChatGptUsageStatus
import com.xiaomanjun.sleepdownschedule.feature.importing.chatGptReasoningEfforts
import com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt.ChatGptAuthException
import com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt.ChatGptBrowser
import com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt.ChatGptModel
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
            if (refreshed.isEmpty()) actionMessage = "账号尚未提供可用模型，请检查 ChatGPT 中的授权。"
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ChatGptAuthException) {
            actionMessage = error.message
        } catch (_: Exception) {
            actionMessage = "模型读取失败，请检查网络后重试。"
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
        GlassPreferenceSection("ChatGPT 账号") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    title = if (signedIn) account.email ?: account.displayName ?: "ChatGPT" else "连接 ChatGPT 账号",
                    body = when {
                        auth.isSigningIn -> auth.loginStage.label
                        planEnabled -> "已授权用于 AI 对话、AI 助理和课表识别。"
                        signedIn -> "账号已登录，请完成授权以启用服务。"
                        else -> "登录后直接使用账号订阅额度，无需配置 API Key。"
                    },
                    badgeText = when {
                        auth.isSigningIn -> "登录中"
                        planEnabled -> "已连接"
                        signedIn -> "待授权"
                        else -> null
                    }
                )
                if (auth.isSigningIn || !planEnabled) {
                    Column(Modifier.fillMaxWidth().padding(settingsPreferencePadding()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsActionButton(
                            label = when {
                                auth.isSigningIn -> "取消登录"
                                signedIn -> "授权访问"
                                else -> "登录 ChatGPT"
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
                        if (!auth.isSigningIn) Text("将跳转系统浏览器完成授权，登录凭据仅加密保存在本地。",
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
                    SettingsNavigationRow(title = "使用其他账号", enabled = !signingOut) {
                        actionMessage = null
                        onBeforeLogin()
                        ChatGptAuthManager.startLogin(context, addAccount = true, requestConsent = true)
                    }
                }
            }
        }
        if (planEnabled) {
            GlassPreferenceSection("模型与思考") {
                SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                    if (models.isNotEmpty()) {
                        SleepDownLiquidDropdownPreference(
                            items = models.map { it.displayName },
                            selectedIndex = models.indexOfFirst { it.slug == selectedModel }.coerceAtLeast(0),
                            title = "当前模型", backdrop = backdrop, config = config,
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
                                title = "思考强度", backdrop = backdrop, config = config,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !signingOut,
                                onSelectedIndexChange = { index -> efforts.getOrNull(index)?.let(onReasoningChanged) }
                            )
                        } else {
                            SettingsInfoRow("思考强度", "当前模型暂不支持调整思考强度，将按默认档位运行。")
                        }
                        SettingsDivider()
                    }
                    SettingsActionRow(
                        title = "模型列表",
                        subtitle = when {
                            auth.isLoadingModels -> "正在刷新…"
                            models.isEmpty() -> "暂未获取到模型，请刷新后重试。"
                            else -> null
                        },
                        buttonText = "刷新", iconRes = R.drawable.ic_refresh, backdrop = backdrop,
                        enabled = !auth.isLoadingModels && !auth.isSigningIn && !signingOut,
                        onClick = { scope.launch { refreshModels() } },
                    )
                }
            }
        }
        GlassPreferenceSection("套餐用量") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    title = if (planEnabled) usage.status else "用量由 ChatGPT 管理",
                    body = buildString {
                        if (planEnabled) {
                            usage.checkedAtMillis?.let {
                                append(DateFormat.getTimeFormat(context).format(Date(it))).append(" · ")
                            }
                            usage.diagnostic?.let { append(it).append("\n") }
                        }
                        append("此处仅显示最近一次调用的状态；剩余额度请前往 ChatGPT 官网查看。")
                    },
                    badgeText = if (planEnabled && usage.limitReached) "用量受限" else null
                )
                SettingsDivider()
                SettingsNavigationRow(
                    title = "管理用量", subtitle = "前往 ChatGPT 官网查看账户用量",
                    onClick = {
                        try { ChatGptBrowser.open(context, "https://chatgpt.com/settings/usage") }
                        catch (error: ChatGptAuthException) { actionMessage = error.message }
                    },
                )
            }
        }
    }
}
