package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.interaction.LandscapePageTransition
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusAccountStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.SwuUnifiedAuthActivity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import kotlinx.coroutines.flow.distinctUntilChanged

/** The settings host owns the only toolbar, also while editing a school account. */
internal class CampusSettingsNavigation {
    var title by mutableStateOf<String?>(null)
    var onBack by mutableStateOf<(() -> Unit)?>(null)
}

@Composable
internal fun CampusSchoolAccountPage(
    backdrop: Backdrop?,
    panelBackdrop: Backdrop? = null,
    appState: AppState? = null,
    scheduleId: Int = 1,
    onDataChanged: () -> Unit,
    onOpenUpdate: () -> Unit = {},
    onReviewStaged: () -> Unit = {},
    embeddedInSettings: Boolean = false,
    settingsDark: Boolean = false,
    warehouseRefreshRequest: Int = 0,
    settingsNavigation: CampusSettingsNavigation? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val currentOnDataChanged by rememberUpdatedState(onDataChanged)
    val state = remember(context, scope) {
        CampusAccountState(CampusAccountStore(context), context.resources, scope) { currentOnDataChanged() }
    }
    LaunchedEffect(state) { state.start(warehouseRefreshRequest) }
    LaunchedEffect(state, warehouseRefreshRequest, state.directory != null) {
        state.refreshRequested(warehouseRefreshRequest)
    }
    val otherSchoolAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> state.otherSchoolResult(result.resultCode == Activity.RESULT_OK) }

    val account = state.account
    if (account == null) {
        CampusRawPageScaffold(
            title = stringResource(R.string.campus_service_school),
            onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop,
            embeddedInSettings = embeddedInSettings, settingsDark = settingsDark,
        ) { padding, _ ->
            Box(Modifier.fillMaxWidth().padding(padding)) {
                val message = state.notice
                if (message == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else CampusCouiEmptyGroup(
                    message = message.text,
                    backdrop = backdrop,
                    actionText = stringResource(R.string.campus_action_retry),
                    onAction = { state.start(warehouseRefreshRequest) },
                )
            }
        }
        return
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val adaptedListState = rememberLazyListState()
    val otherListState = rememberLazyListState()

    LaunchedEffect(adaptedListState, otherListState) {
        snapshotFlow { adaptedListState.isScrollInProgress || otherListState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }
            }
    }

    val route = state.route
    val cache = state.directory
    LaunchedEffect(state, route, cache) {
        if (route == CampusAccountRoute.Directory && cache != null) state.indexDirectory(cache)
    }
    val canGoBack = state.canGoBack
    val goBack by rememberUpdatedState<() -> Unit> {
        if (state.route is CampusAccountRoute.PackSetup) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
        if (state.canGoBack) state.back() else onBack()
    }
    BackHandler(enabled = canGoBack) { goBack() }
    if (settingsNavigation != null) {
        val nestedTitle = when (route) {
            is CampusAccountRoute.PackSetup ->
                route.fields?.pack?.name?.resolve() ?: route.summary?.name?.resolve()
                    ?: account.pack?.takeIf { it.id == route.packId }?.name?.resolve() ?: route.packId
            is CampusAccountRoute.Records -> route.spec.title.resolve()
            CampusAccountRoute.TimetableUpdate -> stringResource(R.string.campus_service_update)
            else -> null
        }
        DisposableEffect(settingsNavigation, nestedTitle, canGoBack) {
            settingsNavigation.title = nestedTitle
            settingsNavigation.onBack = if (canGoBack) ({ goBack() }) else null
            onDispose {
                settingsNavigation.title = null
                settingsNavigation.onBack = null
            }
        }
    }

    LandscapePageTransition(target = route, modifier = Modifier.fillMaxSize()) { currentRoute ->
        when (currentRoute) {
            is CampusAccountRoute.Records -> CampusExtraRecordsPage(
                currentRoute.pack, currentRoute.spec, backdrop, panelBackdrop,
                embeddedInSettings, settingsDark, goBack,
            )
            CampusAccountRoute.TimetableUpdate -> {
                CampusTimetableUpdatePage(
                    backdrop = backdrop,
                    panelBackdrop = panelBackdrop,
                    appState = appState,
                    onDataChanged = state::reload,
                    onOpenSchoolAccount = state::back,
                    onReviewStaged = onReviewStaged,
                    onImportDraft = null,
                    embeddedInSettings = embeddedInSettings,
                    settingsDark = settingsDark,
                    onBack = state::back,
                )
            }
            is CampusAccountRoute.PackSetup -> CampusPackSetupPage(
                setup = currentRoute,
                backdrop = backdrop, panelBackdrop = panelBackdrop,
                embeddedInSettings = embeddedInSettings, settingsDark = settingsDark,
                onRetryDownload = state::retrySetup,
                onSubmit = { draft, test -> state.submit(currentRoute, draft, test) },
                onBack = goBack,
            )
            CampusAccountRoute.Dashboard -> {
                val sharedPackAvailable = remember(account, cache) { state.matchingPacks().isNotEmpty() }
                CampusRawPageScaffold(
                    title = stringResource(R.string.campus_service_school),
                    onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop,
                    embeddedInSettings = embeddedInSettings, settingsDark = settingsDark,
                ) { padding, _ ->
                    CampusAccountDashboard(
                        account = account,
                        avatarBitmap = state.avatar,
                        sharedPackAvailable = sharedPackAvailable,
                        dialogConfig = appState?.config ?: defaultConfig(),
                        backdrop = backdrop,
                        notice = state.notice,
                        signingOut = state.signingOut,
                        topPadding = padding.calculateTopPadding() + 4.dp,
                        bottomPadding = padding.calculateBottomPadding() + 24.dp,
                        onNicknameChange = state::nickname,
                        onAvatarChange = state::avatar,
                        onFrequencyChange = state::frequency,
                        onEditCredentials = state::editCredentials,
                        onSwitchSchool = state::showDirectory,
                        onOpenTimetableUpdate = { if (embeddedInSettings) state.showTimetable() else onOpenUpdate() },
                        onOpenRecords = state::showRecords,
                        onConfirmSignOut = state::signOut,
                    )
                }
            }
            CampusAccountRoute.Directory -> CampusSchoolDirectory(
                state = state,
                pagerState = pagerState, adaptedListState = adaptedListState, otherListState = otherListState,
                config = appState?.config,
                backdrop = backdrop, panelBackdrop = panelBackdrop,
                embeddedInSettings = embeddedInSettings, settingsDark = settingsDark,
                onOtherSchool = { adapter ->
                    otherSchoolAuthLauncher.launch(SwuUnifiedAuthActivity.intent(context, adapter, scheduleId))
                },
                onBack = goBack,
            )
        }
    }

    val dialogConfig = appState?.config ?: defaultConfig()
    if (state.showRefreshingDialog) {
        LiquidAlertDialog(
            title = stringResource(R.string.settings_detail_updating_adapter),
            message = stringResource(R.string.settings_detail_fetch_adapter_list),
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.settings_detail_continue_background),
                    style = LiquidAlertActionStyle.Secondary,
                ) {
                    state.hideProgress()
                }
            ),
            config = dialogConfig,
            onDismissRequest = { state.hideProgress() },
        )
    }
    state.refreshResult?.let { result ->
        LiquidAlertDialog(
            title = stringResource(R.string.settings_detail_adapter_refresh_result),
            message = result,
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.settings_detail_got_it),
                    style = LiquidAlertActionStyle.Primary,
                ) {
                    state.dismissResult()
                }
            ),
            config = dialogConfig,
            onDismissRequest = { state.dismissResult() },
        )
    }
}
