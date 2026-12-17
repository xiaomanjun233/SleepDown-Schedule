package com.xiaomanjun.sleepdownschedule.app.ui.home

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportRoute
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportSubmission
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomePaneNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.SharedCalendarEffect
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.openSharedCalendar
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeDialogState
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeResumeEffect
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgressSession
import com.xiaomanjun.sleepdownschedule.feature.importing.PendingImportSetupStore
import com.xiaomanjun.sleepdownschedule.app.ui.hideFromRecentsEnabled
import com.xiaomanjun.sleepdownschedule.model.AppState
import kotlinx.coroutines.delay

/** Consumes AI import returns, onboarding import launch, and shared ICS calendar URIs. */
@Composable
internal fun HomeImportRequestEffects(
    context: Context,
    state: AppState,
    visualState: AppState,
    versionWelcomeVisible: Boolean,
    externalIcsUri: Uri?,
    onExternalIcsConsumed: (Uri) -> Unit,
    openOnboardingImport: Boolean,
    onOnboardingImportConsumed: () -> Unit,
    panes: HomePaneNavigation,
    menu: HomeMenuState,
    dialogs: HomeDialogState,
    imports: HomeImportSubmission,
    importRoute: HomeImportRoute,
) {
    LaunchedEffect(versionWelcomeVisible) {
        if (versionWelcomeVisible) panes.showHome()
    }
    val aiHistorySelection by AiEduImportProgressSession.historySelection.collectAsStateWithLifecycle()
    val aiFinalImportRequest by AiEduImportProgressSession.finalImportRequest.collectAsStateWithLifecycle()
    LaunchedEffect(aiHistorySelection) {
        aiHistorySelection?.let { restored ->
            dialogs.request = HomeDialog.ConfirmImport(restored, returnToImport = true)
            AiEduImportProgressSession.consumeHistoryDraft()
        }
    }
    LaunchedEffect(aiFinalImportRequest) {
        aiFinalImportRequest?.let { imports.accept(it, visualState, state) }
    }
    LaunchedEffect(openOnboardingImport, state.loaded, versionWelcomeVisible) {
        if (!openOnboardingImport || !state.loaded || versionWelcomeVisible) return@LaunchedEffect
        onOnboardingImportConsumed()
        importRoute.open()
    }
    SharedCalendarEffect(
        incoming = externalIcsUri,
        ready = state.loaded && !versionWelcomeVisible && !panes.busy,
        panes = panes,
        onConsumed = onExternalIcsConsumed,
    ) { uri ->
        menu.pending = null
        menu.request = null
        openSharedCalendar(context, uri, state.config, { dialogs.request = it }) {
            importRoute.open(files = listOf(uri))
        }
    }
}

/** Handles startup first-frame signal, external jump-week intents, recents flag, resume and snackbar. */
@Composable
internal fun HomeLifecycleAndJumpEffects(
    context: Context,
    state: AppState,
    versionWelcomeVisible: Boolean,
    wallpaperLoadFinished: Boolean,
    requestedScheduleWeekId: Int?,
    onRequestedScheduleWeekShown: (Int) -> Unit,
    onStartupContentReady: () -> Unit,
    message: String?,
    onClearSnackbar: () -> Unit,
    onRefreshNotifications: () -> Unit,
    onRefreshNotificationsAfterSave: () -> Unit,
    onResetForWeekJump: () -> Unit,
    onPendingImportSetup: (Int) -> Unit,
) {
    val latestOnStartupContentReady = rememberUpdatedState(onStartupContentReady)
    var startupContentReported by remember { mutableStateOf(false) }
    LaunchedEffect(state.loaded, wallpaperLoadFinished) {
        if (!state.loaded || !wallpaperLoadFinished) return@LaunchedEffect
        // Release the first-draw gate only after the wallpaper and stationary home share a frame.
        withFrameNanos { }
        if (!startupContentReported) {
            startupContentReported = true
            latestOnStartupContentReady.value()
        }
    }
    LaunchedEffect(requestedScheduleWeekId, state.loaded, state.config.id, versionWelcomeVisible) {
        val id = requestedScheduleWeekId ?: return@LaunchedEffect
        if (!state.loaded || state.config.id != id || versionWelcomeVisible) return@LaunchedEffect
        onResetForWeekJump()
        onRefreshNotificationsAfterSave()
        onRequestedScheduleWeekShown(id)
    }
    LaunchedEffect(state.config.hideFromRecents) {
        hideFromRecentsEnabled = state.config.hideFromRecents
    }
    HomeResumeEffect(
        onStart = { PendingImportSetupStore.consume(context)?.let(onPendingImportSetup) },
        onReturn = onRefreshNotifications,
    )
    LaunchedEffect(message) {
        if (message != null) {
            delay(1800)
            onClearSnackbar()
        }
    }
}
