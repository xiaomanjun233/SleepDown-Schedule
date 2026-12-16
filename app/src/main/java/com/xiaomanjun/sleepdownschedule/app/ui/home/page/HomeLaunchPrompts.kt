package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteExperienceState
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteNotice
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.domain.schedule.formatScheduleDate
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeEntry
import com.xiaomanjun.sleepdownschedule.feature.settings.HolidayReminder
import com.xiaomanjun.sleepdownschedule.feature.settings.ScheduleAdjustmentsActivity
import com.xiaomanjun.sleepdownschedule.feature.settings.UpcomingHoliday
import com.xiaomanjun.sleepdownschedule.feature.update.AppUpdateDialog
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertOverlay
import kotlinx.coroutines.delay

/** The holiday prompt and the assistant both edit the same schedule adjustments. */
@Composable
internal fun rememberOpenScheduleAdjustments(
    onSave: (Int, String, String) -> Unit
): (ScheduleConfigEntity) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        if (result.resultCode != Activity.RESULT_OK ||
            data.getBooleanExtra(ScheduleAdjustmentsActivity.SavedExtra, false)
        ) return@rememberLauncherForActivityResult
        val id = data.getIntExtra(ScheduleAdjustmentsActivity.ScheduleIdExtra, -1)
        val original = data.getStringExtra(ScheduleAdjustmentsActivity.OriginalArrangementsExtra)
        val edited = data.getStringExtra(ScheduleAdjustmentsActivity.ArrangementsExtra)
        if (id > 0 && original != null && edited != null) onSave(id, original, edited)
    }
    return { config ->
        context.openRegisteredActivity(
            TransitionRouteId.SettingsToScheduleAdjustments,
            ScheduleAdjustmentsActivity.intent(context, config, config.scheduleAdjustmentsJson),
            launchActivity = { launcher.launch(it) }
        )
    }
}

internal class HomeLaunchPrompts(
    val ready: Boolean,
    val experience: RemoteExperienceState,
    val showAiOffer: Boolean,
    val holiday: UpcomingHoliday?,
    val dismissAiOffer: () -> Unit,
    val dismissHoliday: () -> Unit,
    val editHoliday: () -> Unit
) {
    val remotePending get() = experience.agreement != null || experience.notice != null
    val allowLocalPrompts get() = ready && !remotePending
}

@Composable
internal fun rememberHomeLaunchPrompts(
    state: AppState,
    versionWelcomeVisible: Boolean,
    screen: Screen,
    homeDialogVisible: Boolean,
    updateDialog: AppUpdateDialog?,
    courseEditorRequest: CourseEditorOverlayRequest?,
    openAdjustments: (ScheduleConfigEntity) -> Unit
): HomeLaunchPrompts {
    val context = LocalContext.current
    val remoteExperience by SleepDownRemoteConfig.experience.collectAsStateWithLifecycle()
    val remoteConfigState by SleepDownRemoteConfig.state.collectAsStateWithLifecycle()
    var launchPromptsReady by remember { mutableStateOf(!versionWelcomeVisible) }
    LaunchedEffect(versionWelcomeVisible) {
        if (versionWelcomeVisible) launchPromptsReady = false
        else if (!launchPromptsReady) {
            // Let Home and window insets settle before opening a separate window.
            withFrameNanos { }
            delay(260)
            launchPromptsReady = true
        }
    }
    val canShowLaunchPrompts = !versionWelcomeVisible && launchPromptsReady
    val remotePromptPending = remoteExperience.agreement != null || remoteExperience.notice != null
    var showManagedFreeAiOffer by remember(context) { mutableStateOf(false) }
    LaunchedEffect(remoteExperience) {
        if (remotePromptPending) {
            showManagedFreeAiOffer = false
        }
    }
    // Daily "a holiday is coming" prompt. It asks at most once a day, stays quiet for holidays the
    // user already planned, and never competes with the agreement/notice surfaces.
    var upcomingHoliday by remember { mutableStateOf<UpcomingHoliday?>(null) }
    val latestHomeConfig by rememberUpdatedState(state.config)
    LaunchedEffect(canShowLaunchPrompts, remotePromptPending, state.loaded, state.config.id, state.config.scheduleAdjustmentsJson) {
        if (!canShowLaunchPrompts || !state.loaded || remotePromptPending) return@LaunchedEffect
        val holiday = HolidayReminder.upcomingHoliday(context, state.config) ?: return@LaunchedEffect
        if (HolidayReminder.claimDailyPrompt(context)) upcomingHoliday = holiday
    }
    LaunchedEffect(
        canShowLaunchPrompts,
        remotePromptPending,
        state.loaded,
        screen,
        homeDialogVisible,
        updateDialog,
        courseEditorRequest,
        remoteConfigState.bootstrap?.ai?.configVersion,
        remoteConfigState.bootstrap?.ai?.enabled,
        remoteConfigState.bootstrap?.aiConfigs
    ) {
        if (
            canShowLaunchPrompts &&
            state.loaded &&
            screen is Screen.Home &&
            !homeDialogVisible &&
            updateDialog == null &&
            courseEditorRequest == null &&
            !remotePromptPending &&
            !VersionWelcomeEntry.hasSeen(context) &&
            AiImportSettingsStore.shouldOfferManagedFreeAi(context)
        ) {
            delay(240)
            showManagedFreeAiOffer = true
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(canShowLaunchPrompts, remotePromptPending) {
        if (canShowLaunchPrompts && !remotePromptPending && !notificationPermissionRequested &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            withFrameNanos { }
            notificationPermissionRequested = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    return HomeLaunchPrompts(
        ready = canShowLaunchPrompts,
        experience = remoteExperience,
        showAiOffer = showManagedFreeAiOffer,
        holiday = upcomingHoliday,
        dismissAiOffer = { showManagedFreeAiOffer = false },
        dismissHoliday = { upcomingHoliday = null },
        editHoliday = {
            upcomingHoliday = null
            openAdjustments(latestHomeConfig)
        }
    )
}

@Composable
internal fun HomeLaunchPrompts.Dialogs(
    config: ScheduleConfigEntity,
    scriptDialog: @Composable () -> Unit
) {
    val context = LocalContext.current
    if (allowLocalPrompts && showAiOffer) {
        LiquidAlertDialog(
            title = "启用每日免费 AI？",
            message = "SleepDown 为尚未配置自有接口的用户提供每日免费 AI 额度，可用于 AI 助理、AI 对话与 AI 教务导入，可随时在 AI 设置中切换或关闭。",
            actions = listOf(
                LiquidAlertAction("暂不启用", LiquidAlertActionStyle.Cancel) {
                    AiImportSettingsStore.declineManagedFreeAi(context)
                    dismissAiOffer()
                },
                LiquidAlertAction("启用", LiquidAlertActionStyle.Primary) {
                    AiImportSettingsStore.enableManagedFreeAi(context)
                    dismissAiOffer()
                }
            ),
            config = config,
            onDismissRequest = {
                AiImportSettingsStore.declineManagedFreeAi(context)
                dismissAiOffer()
            }
        )
    }

    scriptDialog()

    experience.agreement?.takeIf { ready }?.let { agreement ->
        LiquidAlertDialog(
            title = agreement.title,
            message = if (agreement.forceReaccept) {
                "《${agreement.title}》已更新，请查看并同意后继续使用。"
            } else {
                "首次使用前，请先阅读并同意《${agreement.title}》。"
            },
            actions = listOf(
                LiquidAlertAction("查看正文", LiquidAlertActionStyle.Secondary) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, agreement.url.toUri()))
                    }
                },
                LiquidAlertAction("同意", LiquidAlertActionStyle.Primary) {
                    SleepDownRemoteConfig.acceptAgreement(context, agreement)
                }
            ),
            config = config,
            onDismissRequest = {}
        )
    }

    if (allowLocalPrompts) {
        holiday?.let { holiday ->
            LiquidAlertDialog(
                title = "临近${holiday.name}",
                message = buildString {
                    append("${holiday.name}假期为 ")
                    append(formatScheduleDate(holiday.start))
                    if (holiday.end != holiday.start) append(" – ${formatScheduleDate(holiday.end)}")
                    append("，是否现在设置调休课表？\n\n")
                    append("停课当日课程会保留为灰色卡片，补课日将按对应原日期排课。")
                },
                actions = listOf(
                    LiquidAlertAction("稍后再说", LiquidAlertActionStyle.Cancel) {
                        dismissHoliday()
                    },
                    LiquidAlertAction("去设置", LiquidAlertActionStyle.Primary, onClick = editHoliday)
                ),
                config = config,
                onDismissRequest = { dismissHoliday() }
            )
        }
    }
}

@Composable
internal fun HomeNotice(
    notice: RemoteNotice?,
    config: ScheduleConfigEntity,
    inlineWelcomeUsed: Boolean
) {
    val context = LocalContext.current
    notice ?: return
    key(notice.id) {
        val dismissNotice = { SleepDownRemoteConfig.markNoticeShown(context, notice) }
        val action = LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary, onClick = dismissNotice)
        if (inlineWelcomeUsed) {
            LiquidAlertOverlay(notice.title, notice.content, action, config, dismissNotice)
        } else {
            LiquidAlertDialog(
                title = notice.title,
                message = notice.content,
                actions = listOf(action),
                config = config,
                useWindowBackdrop = false,
                onDismissRequest = dismissNotice,
            )
        }
    }
}
