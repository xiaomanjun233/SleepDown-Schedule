package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.icons.CouiIcons
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.blockPaneInputWhile
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.landscapePageBlur
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.settings.about.SoftwareUpdateMenu
import com.xiaomanjun.sleepdownschedule.feature.settings.about.WideSoftwareUpdateToolbarButton
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.model.toAutoUpdateSlice
import com.xiaomanjun.sleepdownschedule.model.toGeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import com.xiaomanjun.sleepdownschedule.model.toVisualEffectsSlice
import com.xiaomanjun.sleepdownschedule.ui.chrome.TopGlassIconButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTabletDetailPaneScaffold
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassMiuixSettingsTheme

@Composable
internal fun SettingsScreen(
    active: Boolean,
    onExitStateChange: (TabletSettingsExitState?) -> Unit,
    state: AppState,
    backdrop: Backdrop?,
    onPageChange: (SettingsPage) -> Unit,
    onSave: (ScheduleConfigEntity, List<PeriodEntity>) -> Unit,
    onSaveAdjustments: suspend (Int, String, String) -> Unit,
    onUpdateConfig: (ScheduleConfigEntity) -> Unit,
    onUpdateGeneralConfig: (ScheduleConfigEntity) -> Unit = onUpdateConfig,
    onUpdateHomeChromeBlurScale: (Float) -> Unit,
    onPreviewLiveUpdate: (ScheduleConfigEntity) -> Unit,
    onCreateSchedule: (String) -> Unit = {},
    onActivateSchedule: (Int, (() -> Unit)?) -> Unit = { _, _ -> },
    onRenameSchedule: (Int, String) -> Unit = { _, _ -> },
    onDeleteSchedule: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val pageConfig = settingsVisualConfig(state.config)
    val pageState = state.copy(config = pageConfig)
    val adaptiveMetrics = rememberHomeAdaptiveMetrics()
    var backupPreviewUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var showingUpdateNotes by rememberSaveable { mutableStateOf(false) }
    var autoRefreshWarehouseRequest by remember { mutableIntStateOf(0) }
    val autoRefreshProfile = AutoRefreshScheduleStore.observe(context).collectAsStateWithLifecycle().value
    val latestConfig by rememberUpdatedState(state.config)
    val latestPageConfig by rememberUpdatedState(pageState.config)
    val onUpdateGeneralSlice = remember(onUpdateGeneralConfig) {
        { slice: GeneralSettingsSlice -> onUpdateGeneralConfig(latestConfig.applying(slice)) }
    }
    val onUpdateAutoCheck = remember(onUpdateGeneralConfig) {
        { enabled: Boolean -> onUpdateGeneralConfig(latestPageConfig.copy(autoCheckUpdates = enabled)) }
    }
    GlassMiuixSettingsTheme(pageConfig) {
        if (adaptiveMetrics.isLargeScreen) {
            var tabletNavigation by rememberSaveable(
                stateSaver = TabletSettingsNavigationStateSaver
            ) {
                mutableStateOf(TabletSettingsNavigationState())
            }
            var periodSchemeReturnRequest by remember { mutableIntStateOf(0) }
            var tabletWidgetEditorVisible by remember { mutableStateOf(false) }
            var adjustmentCalendar by remember(state.config.id) { mutableStateOf<ScheduleConfigEntity?>(null) }
            val selectedPage = tabletNavigation.rootPage
            val displayedPage = tabletNavigation.displayedPage
            val scheduleDraft = remember(state.config.id, selectedPage) {
                if (selectedPage == SettingsPage.Schedule) ScheduleSettingsDraft(state.config) else null
            }
            val currentScheduleDraft by rememberUpdatedState(scheduleDraft)
            val portrait = adaptiveMetrics.screenHeight > adaptiveMetrics.screenWidth
            val navigationWidth = if (portrait) {
                (adaptiveMetrics.contentWidth * 0.38f).coerceIn(280.dp, 328.dp)
            } else {
                (adaptiveMetrics.contentWidth * 0.31f).coerceIn(336.dp, 408.dp)
            }.coerceAtMost(adaptiveMetrics.contentWidth * 0.48f)
            LaunchedEffect(displayedPage) {
                if (displayedPage != SettingsPage.Widgets) tabletWidgetEditorVisible = false
            }
            fun applyTabletRootPage(nextPage: SettingsPage) {
                tabletNavigation = tabletNavigation.selectRoot(nextPage)
                showingUpdateNotes = false
                backupPreviewUriString = null
            }
            val exit = remember {
                TabletSettingsExitState(
                    currentPage = { tabletNavigation.displayedPage },
                    scheduleDirty = { currentScheduleDraft?.dirty == true },
                    showSchedule = { applyTabletRootPage(SettingsPage.Schedule) }
                )
            }
            val latestExitStateChange by rememberUpdatedState(onExitStateChange)
            DisposableEffect(exit, state.config.id) {
                latestExitStateChange(exit)
                onDispose {
                    exit.cancel()
                    latestExitStateChange(null)
                }
            }
            fun requestTabletRootPage(nextPage: SettingsPage) {
                val navigation = tabletNavigation
                if (navigation.rootPage == nextPage && navigation.detailPages.isEmpty() &&
                    nextPage != SettingsPage.Feedback
                ) return
                exit.request(checkScheduleDraft = nextPage != navigation.rootPage) {
                    if (nextPage == SettingsPage.Feedback) onPageChange(nextPage)
                    else applyTabletRootPage(nextPage)
                }
            }
            fun pushTabletDetailPage(nextPage: SettingsPage) {
                if (exit.awaitingDecision) return
                val nextNavigation = tabletNavigation.pushDetail(nextPage)
                if (nextNavigation == tabletNavigation) return
                tabletNavigation = nextNavigation
            }
            fun popTabletDetailPage() {
                val leavingPage = tabletNavigation.displayedPage
                if (leavingPage == SettingsPage.SoftwareUpdate && showingUpdateNotes) {
                    showingUpdateNotes = false
                    return
                }
                exit.request(checkScheduleDraft = false) {
                    if (leavingPage == SettingsPage.PeriodSchemes) periodSchemeReturnRequest++
                    tabletNavigation = tabletNavigation.popDetail()
                }
            }
            BackHandler(
                enabled = active && (tabletNavigation.detailPages.isNotEmpty() ||
                    (displayedPage == SettingsPage.SoftwareUpdate && showingUpdateNotes))
            ) {
                popTabletDetailPage()
            }
            Row(Modifier.fillMaxSize().background(settingsPageBackground(pageConfig))) {
                Box(Modifier.width(navigationWidth).fillMaxHeight()) {
                    SettingsRootScreen(
                        state = pageState,
                        backdrop = backdrop,
                        selectedPage = selectedPage,
                        onPageChange = { requestTabletRootPage(it) }
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                ) {
                    val detailTransition = updateTransition(tabletNavigation, label = "TabletSettingsDetailNavigation")
                    val moving = detailTransition.isRunning || detailTransition.currentState != detailTransition.targetState
                    val switchingCategory = detailTransition.segment.run { initialState.rootPage != targetState.rootPage }
                    detailTransition.AnimatedContent(
                        modifier = Modifier.fillMaxSize().blockPaneInputWhile(moving),
                        contentKey = { it.displayedPage },
                        transitionSpec = { settingsDetailTransition() }
                    ) { navigation ->
                        val targetPage = navigation.displayedPage
                        if (targetPage == SettingsPage.ScheduleAdjustments) {
                            val calendar = adjustmentCalendar ?: state.config
                            val entries = remember(state.config.scheduleAdjustmentsJson) {
                                decodeScheduleAdjustments(state.config.scheduleAdjustmentsJson)
                            }
                            ScheduleAdjustmentsScreen(
                                state = state.copy(
                                    config = state.config.copy(
                                        totalWeeks = calendar.totalWeeks,
                                        currentWeek = calendar.currentWeek,
                                        autoCurrentWeek = calendar.autoCurrentWeek,
                                        termStartDate = calendar.termStartDate
                                    )
                                ),
                                entries = entries,
                                saving = exit.adjustmentsSaving,
                                onDismiss = ::popTabletDetailPage,
                                onSave = { previous, updated ->
                                    check(!exit.adjustmentsSaving) { "正在保存调休安排" }
                                    exit.adjustmentsSaving = true
                                    try {
                                        onSaveAdjustments(
                                            state.config.id,
                                            encodeScheduleAdjustments(previous),
                                            encodeScheduleAdjustments(updated)
                                        )
                                    } finally {
                                        exit.adjustmentsSaving = false
                                    }
                                },
                                embedded = true
                            )
                            return@AnimatedContent
                        }
                        CouiSettingsTabletDetailPaneScaffold(
                            title = if (targetPage == SettingsPage.SoftwareUpdate && showingUpdateNotes) "更新说明" else targetPage.title(),
                            config = pageConfig,
                            topBarVisible = targetPage != SettingsPage.Feedback &&
                                !(targetPage == SettingsPage.Widgets && tabletWidgetEditorVisible),
                            showBackButton = navigation.detailPages.isNotEmpty() ||
                                (targetPage == SettingsPage.SoftwareUpdate && showingUpdateNotes),
                            onBack = ::popTabletDetailPage,
                            topBarNavigation = if (targetPage == SettingsPage.SoftwareUpdate &&
                                (navigation.detailPages.isNotEmpty() || showingUpdateNotes)
                            ) {
                                { WideSoftwareUpdateToolbarButton(CouiIcons.Back, "返回", onClick = ::popTabletDetailPage) }
                            } else null,
                            topBarActions = { topBackdrop ->
                                if (targetPage == SettingsPage.AutoRefreshSchedule && autoRefreshProfile == null) {
                                    TopGlassIconButton(
                                        backdrop = topBackdrop,
                                        config = pageConfig,
                                        iconRes = R.drawable.ic_refresh,
                                        contentDescription = "更新自动刷新适配列表",
                                        onClick = { autoRefreshWarehouseRequest++ },
                                        modifier = Modifier.size(SleepDownDesignTokens.SecondaryPage.BackButtonSize),
                                        buttonHeight = 42.dp
                                    )
                                } else if (targetPage == SettingsPage.SoftwareUpdate) {
                                    SoftwareUpdateMenu(topBackdrop, onOpenPage = ::pushTabletDetailPage)
                                }
                            },
                            modifier = Modifier.fillMaxSize().then(landscapePageBlur(switchingCategory))
                        ) { paneBackdrop ->
                            val exitRequest = exit.requestFor(targetPage)
                            SharedSettingsPageContent(
                                page = targetPage,
                                state = state,
                                pageState = pageState,
                                backdrop = paneBackdrop,
                                slices = SettingsPageSlices(
                                    generalSlice = { state.config.toGeneralSettingsSlice() },
                                    onUpdateGeneralSlice = onUpdateGeneralSlice,
                                    visualEffectsSlice = { state.config.toVisualEffectsSlice() },
                                    onUpdateBlurScale = onUpdateHomeChromeBlurScale,
                                    themeSlice = { state.config.toThemeSlice() },
                                    autoUpdateSlice = { pageState.config.toAutoUpdateSlice() },
                                    onUpdateAutoCheck = onUpdateAutoCheck
                                ),
                                exitBridge = SettingsPageExitBridge(
                                    exitCommitRequest = exitRequest?.id ?: 0,
                                    onExitCommitFinished = { exitRequest?.finish(it) },
                                    onExitInterceptionChange = { exit.setInterception(targetPage, it) }
                                ),
                                scheduleHost = SettingsSchedulePageHost(
                                    scheduleEditState = state,
                                    scheduleEditReady = true,
                                    retainedScheduleDraft = scheduleDraft,
                                    periodSchemeReturnRequest = periodSchemeReturnRequest,
                                    onSaveSchedule = onSave,
                                    onOpenAdjustments = { config ->
                                        adjustmentCalendar = config
                                        pushTabletDetailPage(SettingsPage.ScheduleAdjustments)
                                    }
                                ),
                                scheduleManagerActions = SettingsScheduleManagerActions(
                                    onCreateSchedule = onCreateSchedule,
                                    onActivateSchedule = onActivateSchedule,
                                    onRenameSchedule = onRenameSchedule,
                                    onDeleteSchedule = onDeleteSchedule
                                ),
                                actions = SettingsPageDispatchActions(
                                    onOpenPage = ::pushTabletDetailPage,
                                    onUpdateNotifications = onUpdateConfig,
                                    onPreviewLiveUpdate = onPreviewLiveUpdate,
                                    onWidgetEditorVisibilityChange = { tabletWidgetEditorVisible = it },
                                    backupPreviewUri = backupPreviewUriString?.toUri(),
                                    onOpenBackupPreview = { source ->
                                        backupPreviewUriString = source.toString()
                                        pushTabletDetailPage(SettingsPage.BackupPreview)
                                    },
                                    showUpdateNotes = showingUpdateNotes,
                                    onOpenUpdateNotes = { showingUpdateNotes = true },
                                    autoRefreshWarehouseRequest = autoRefreshWarehouseRequest,
                                    renderFeedbackInHost = true,
                                    onFeedbackBack = if (navigation.detailPages.isNotEmpty()) ::popTabletDetailPage else null
                                )
                            )
                        }
                    }
                }
            }
        } else {
            SettingsRootScreen(pageState, backdrop, onPageChange = onPageChange)
        }
    }
}
