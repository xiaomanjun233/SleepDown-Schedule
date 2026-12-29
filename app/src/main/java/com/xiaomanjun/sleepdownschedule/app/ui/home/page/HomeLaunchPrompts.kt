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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteExperienceState
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteNotice
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository
import com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences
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
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveConsentState
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val showFestiveOffer: Boolean,
    val holiday: UpcomingHoliday?,
    val dismissAiOffer: () -> Unit,
    val dismissFestiveOffer: () -> Unit,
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
    val festiveSettings by remember(context) { FestiveThemePreferences.get(context).settings }
        .collectAsStateWithLifecycle()
    var showFestiveConsentOffer by remember(context) { mutableStateOf(false) }
    LaunchedEffect(remoteExperience) {
        if (remotePromptPending) {
            showManagedFreeAiOffer = false
            showFestiveConsentOffer = false
        }
    }
    LaunchedEffect(festiveSettings.consentState) {
        if (festiveSettings.consentState != FestiveConsentState.UNDECIDED) {
            showFestiveConsentOffer = false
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
    LaunchedEffect(
        canShowLaunchPrompts,
        remotePromptPending,
        state.loaded,
        screen,
        homeDialogVisible,
        updateDialog,
        courseEditorRequest,
        showManagedFreeAiOffer,
        upcomingHoliday,
        festiveSettings.consentState,
    ) {
        if (
            canShowLaunchPrompts &&
            state.loaded &&
            screen is Screen.Home &&
            !homeDialogVisible &&
            updateDialog == null &&
            courseEditorRequest == null &&
            !remotePromptPending &&
            !showManagedFreeAiOffer &&
            upcomingHoliday == null &&
            festiveSettings.consentState == FestiveConsentState.UNDECIDED
        ) {
            delay(320)
            if (FestiveThemePreferences.get(context).current.consentState == FestiveConsentState.UNDECIDED) {
                showFestiveConsentOffer = true
            }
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
        showFestiveOffer = showFestiveConsentOffer,
        holiday = upcomingHoliday,
        dismissAiOffer = { showManagedFreeAiOffer = false },
        dismissFestiveOffer = { showFestiveConsentOffer = false },
        dismissHoliday = {
            upcomingHoliday?.let { HolidayReminder.dismissHoliday(context, it) }
            upcomingHoliday = null
        },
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
    val fallbackScope = rememberCoroutineScope()
    val festiveScope = remember(context, fallbackScope) {
        (context.applicationContext as? ApplicationScopeOwner)?.applicationScope ?: fallbackScope
    }
    if (allowLocalPrompts && showAiOffer) {
        LiquidAlertDialog(
            title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_enable_daily_ai_title),
            message = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_enable_daily_ai_message),
            actions = listOf(
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_not_now), LiquidAlertActionStyle.Cancel) {
                    AiImportSettingsStore.declineManagedFreeAi(context)
                    dismissAiOffer()
                },
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_enable), LiquidAlertActionStyle.Primary) {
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

    if (allowLocalPrompts && !showAiOffer && holiday == null && showFestiveOffer) {
        LiquidAlertDialog(
            title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.festive_consent_title),
            message = stringResource(com.xiaomanjun.sleepdownschedule.R.string.festive_consent_message),
            actions = listOf(
                LiquidAlertAction(
                    stringResource(com.xiaomanjun.sleepdownschedule.R.string.festive_consent_decline),
                    LiquidAlertActionStyle.Cancel,
                ) {
                    FestiveThemePreferences.get(context).decline()
                    FestiveThemeRepository.shared.clearActiveState()
                    dismissFestiveOffer()
                },
                LiquidAlertAction(
                    stringResource(com.xiaomanjun.sleepdownschedule.R.string.festive_consent_accept),
                    LiquidAlertActionStyle.Primary,
                ) {
                    FestiveThemePreferences.get(context).acceptAndEnable()
                    dismissFestiveOffer()
                    festiveScope.launch {
                        FestiveThemeRepository.shared.syncIfAllowed(context, force = true)
                    }
                },
            ),
            config = config,
            onDismissRequest = {
                FestiveThemePreferences.get(context).decline()
                FestiveThemeRepository.shared.clearActiveState()
                dismissFestiveOffer()
            },
        )
    }

    scriptDialog()

    experience.agreement?.takeIf { ready }?.let { agreement ->
        LiquidAlertDialog(
            title = agreement.title,
            message = if (agreement.forceReaccept) {
                stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_agreement_updated, agreement.title)
            } else {
                stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_agreement_first_use, agreement.title)
            },
            actions = listOf(
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_view_text), LiquidAlertActionStyle.Secondary) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, agreement.url.toUri()))
                    }
                },
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_agree), LiquidAlertActionStyle.Primary) {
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
                title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_holiday_near, holiday.name),
                message = stringResource(
                    com.xiaomanjun.sleepdownschedule.R.string.ui_holiday_prompt,
                    holiday.name,
                    formatScheduleDate(holiday.start),
                    if (holiday.end != holiday.start) " – ${formatScheduleDate(holiday.end)}" else ""
                ),
                actions = listOf(
                    LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_later), LiquidAlertActionStyle.Cancel) {
                        dismissHoliday()
                    },
                    LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_go_to_settings), LiquidAlertActionStyle.Primary, onClick = editHoliday)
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
        val action = LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_got_it), LiquidAlertActionStyle.Primary, onClick = dismissNotice)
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
