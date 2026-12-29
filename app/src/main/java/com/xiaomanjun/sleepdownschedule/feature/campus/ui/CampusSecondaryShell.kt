package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewHost
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft

// Use the shared opening/closing clock in both directions. The real page is laid out once
// at the viewport size. Only the short-lived source material needs changing constraints.
@Composable
internal fun CampusCardMorphContainer(
    service: CampusServiceId,
    snapshot: CampusCardSnapshot,
    sourceBounds: Rect?,
    grid: CampusGridMetrics,
    pull: CampusPullState,
    records: CampusRecordsSnapshot?,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    appState: AppState?,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)?,
    onDataChanged: () -> Unit,
    onOpenService: (CampusServiceId) -> Unit,
    onReviewStaged: () -> Unit,
    onImportDraft: ((ImportDraft) -> Unit)?,
    onBack: () -> Unit,
) {
    CampusPageMorph(
        sourceBounds = sourceBounds,
        cardSize = snapshot.size,
        progress = { pull.morphFraction },
        settled = pull.detailSettled,
        surface = { frame ->
            CampusMovingCard(
                snapshot = snapshot,
                grid = grid,
                frame = frame,
                backdrop = cardBackdrop ?: backdrop,
                preblurred = cardBackdrop != null,
            )
        },
    ) {
        CampusSecondaryShell(
            service = service,
            records = records,
            backdrop = backdrop,
            cardBackdrop = cardBackdrop,
            panelBackdrop = panelBackdrop,
            appState = appState,
            onDataChanged = onDataChanged,
            onOpenService = onOpenService,
            onReviewStaged = onReviewStaged,
            onImportDraft = onImportDraft,
            aiAssistantPage = aiAssistantPage,
            onBack = onBack,
        )
    }
}

/** Public-facing Settings entry reusing the exact same Campus Life account & directory layout. */
@Composable
internal fun CampusLifeSettingsContent(
    navigation: CampusSettingsNavigation?,
    state: AppState,
    backdrop: Backdrop?,
    warehouseRefreshRequest: Int = 0,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val schedulesFlow = remember(context) { context.scheduleDataOrNull?.repository?.scheduleProfiles }
    val schedules by (schedulesFlow ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var reviewOpenRequest by remember { mutableIntStateOf(0) }
    CampusSchoolAccountPage(
        backdrop = backdrop,
        panelBackdrop = backdrop,
        appState = state,
        scheduleId = state.config.id,
        onDataChanged = {},
        onReviewStaged = { reviewOpenRequest++ },
        embeddedInSettings = true,
        settingsDark = appUsesDarkTheme(state.config),
        warehouseRefreshRequest = warehouseRefreshRequest,
        settingsNavigation = navigation,
        onBack = {},
    )
    // Preserve the exact AutoRefreshReviewHost confirmation flow inside Settings too.
    AutoRefreshReviewHost(
        config = state.config,
        schedules = schedules,
        openRequest = reviewOpenRequest,
    )
}

/** Routes each Control Center card to its standard-layout page over the shared home background. */
@Composable
internal fun CampusSecondaryShell(
    service: CampusServiceId,
    records: CampusRecordsSnapshot?,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop? = null,
    panelBackdrop: Backdrop? = null,
    appState: AppState? = null,
    onDataChanged: () -> Unit = {},
    onOpenService: (CampusServiceId) -> Unit = {},
    onReviewStaged: () -> Unit = {},
    onImportDraft: ((ImportDraft) -> Unit)? = null,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val resolvedCardBackdrop = cardBackdrop ?: backdrop
    CompositionLocalProvider(LocalCampusCardPreblurred provides (cardBackdrop != null)) {
        when (service) {
            CampusServiceId.Login -> CampusSchoolAccountPage(
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                scheduleId = appState?.config?.id ?: 1,
                onDataChanged = onDataChanged,
                onOpenUpdate = { onOpenService(CampusServiceId.Update) },
                onReviewStaged = onReviewStaged,
                onBack = onBack,
            )
            CampusServiceId.Exams -> CampusExamsPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Grades -> CampusGradesPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Credits -> CampusCreditsPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Update -> CampusTimetableUpdatePage(
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onReviewStaged = onReviewStaged,
                onImportDraft = onImportDraft,
                onBack = onBack,
            )
            CampusServiceId.Classrooms, CampusServiceId.Utilities -> androidx.compose.runtime.key(records, service) {
                if (records != null) CampusExtensionPage(
                    section = service,
                    records = records,
                    backdrop = resolvedCardBackdrop,
                    panelBackdrop = panelBackdrop,
                    onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                    onBack = onBack,
                )
            }
            CampusServiceId.Assistant -> aiAssistantPage?.invoke(resolvedCardBackdrop, panelBackdrop, onBack)
        }
    }
}
