package com.xiaomanjun.sleepdownschedule.app.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.SettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomePersonalization
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomeWeekRowHeight
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditConfirmation
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditing
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditors
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCoursePopups
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuLayers
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuRequests
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.rememberHomeMenuActions
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.rememberHomeMenuDestination
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportRoute
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportSubmission
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomePaneNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeSidebarHost
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeTabNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.Dialogs
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeCalendar
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeDialogState
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeLaunchPrompts
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeDetailCapture
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeOverlayBackdrops
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeQuickSettings
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeQuickSettingsHost
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeSchedulePicker
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentCountdownCinematicState
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeAssistantHost
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeAssistantStage
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeAssistantState
import com.xiaomanjun.sleepdownschedule.feature.agent.HomeCountdownCinematicOverlay
import com.xiaomanjun.sleepdownschedule.feature.backup.webdav.WebDavRestorePrompt
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSourceHandoff
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeJumpWeekDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeReturnDateButton
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.WallpaperEditorOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.day.ApplyCourseDeleteDialog
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayAssistantPager
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyController
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseAddPreview
import com.xiaomanjun.sleepdownschedule.feature.importing.ImportPreviewPage
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewHost
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.feature.settings.about.SleepDownReleasesUrl
import com.xiaomanjun.sleepdownschedule.feature.update.AppUpdateDialogHost
import com.xiaomanjun.sleepdownschedule.feature.update.AppUpdateSession
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassMiuixSettingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Coordinates the root-scaffold sibling popups above the home underlay so backdrop consumers
 * stay strictly decoupled from the producer hierarchy.
 */
@Composable
internal fun HomePopupOrchestrator(
    screen: Screen,
    homeMode: HomeMode,
    currentSchedule: State<AppState>,
    state: AppState,
    visualState: AppState,
    agentVisualState: AppState,
    scene: HomeSceneSources,
    overlays: HomeOverlayBackdrops,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    homeSidebarState: HomeSidebarState,
    calendar: HomeCalendar,
    homeShowingAnotherDate: Boolean,
    canUseHomeNavigation: Boolean,
    canSelectWeekAddSlot: Boolean,
    versionWelcomeVisible: Boolean,
    homeBackgroundOverlayActive: Boolean,
    dockPlusBounds: () -> Rect,
    importRoute: HomeImportRoute,
    homeAssistant: HomeAssistantState,
    dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    dayAgentCountdownCinematic: DayAgentCountdownCinematicState,
    dayAssistantPager: DayAssistantPager,
    assistantSurfaceAvailable: () -> Boolean,
    handleHomeAgentAction: AgentActionHandler,
    courseCopy: CourseCopyController,
    editing: HomeCourseEditing,
    quickSettings: HomeQuickSettings,
    picker: HomeSchedulePicker,
    pickerState: SchedulePickerState,
    detailCapture: HomeDetailCapture,
    latestAllSchedulesState: State<AppState>,
    dialogs: HomeDialogState,
    menuRequests: HomeMenuRequests,
    viewModel: ScheduleViewModel,
    appScope: CoroutineScope,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val weekAssistantConversation = homeAssistant.stage == HomeAssistantStage.Conversation
    val courseEditorRequest = editing.registry.active.request
    Box(Modifier.fillMaxSize()) {
        HomeReturnDateButton(
            visible = homeShowingAnotherDate && canUseHomeNavigation && !importRoute.dockOpening,
            contentLabel = if (homeMode == HomeMode.Day) "回到今天" else "回到本周",
            plusBounds = dockPlusBounds,
            hasPhoneDock = !homeAdaptiveMetrics.isLargeScreen,
            safeBottom = homeAdaptiveMetrics.safeBottom,
            backdrop = scene.chrome,
            onReturn = if (homeMode == HomeMode.Day) calendar::returnToToday else calendar::returnToCurrentWeek
        )
        WeekCourseAddPreview(
            selection = editing.addition,
            interactive = canSelectWeekAddSlot && courseEditorRequest == null,
            config = visualState.config,
            backdrop = scene.courseWallpaper,
            onConfirm = { target ->
                if (canSelectWeekAddSlot && target === editing.addition.target &&
                    target.scheduleId == state.config.id && target.week == calendar.week &&
                    state.periods.any { it.periodIndex == target.period }
                ) {
                    editing.open(
                        homeMode = homeMode,
                        course = CourseEntity(
                            name = "",
                            teacher = null,
                            location = null,
                            weekday = target.weekday,
                            periods = listOf(target.period),
                            weeks = listOf(target.week),
                            weekParity = WeekParity.ALL,
                            note = null,
                            scheduleId = target.scheduleId
                        ),
                        targetWeek = target.week,
                        sourceBounds = target.bounds,
                        sourceHandoff = CourseEditorSourceHandoff(
                            backgroundDepth = 0f,
                            awaitReady = {},
                            release = { editing.addition.handOffToEditor(target) }
                        ),
                        creating = true
                    )
                }
            }
        )
        HomeAssistantHost(
            controller = homeAssistant,
            state = state,
            available = screen is Screen.Home && homeMode == HomeMode.Week && state.loaded,
            remindersAllowed = !versionWelcomeVisible && homeMode == HomeMode.Week && assistantSurfaceAvailable(),
            backdrop = if (weekAssistantConversation) overlays.weekAssistant else scene.centeredDialog,
            backgroundMotion = dayAgentBackgroundMotionState,
            onAgentAction = handleHomeAgentAction,
            onImportFile = { uris -> importRoute.open(files = uris) }
        )
        HomeCoursePopups(
            currentSchedule,
            visualState,
            scene,
            overlays,
            homeAdaptiveMetrics,
            homeSidebarState,
            courseCopy,
            editing,
            onEdit = { source, handoff ->
                editing.open(source.course, source.week, source.bounds, homeMode, sourceHandoff = handoff)
            },
            onSave = onRequestCourseEditScope,
            onDelete = onRequestCourseDeleteScope
        )
        HomeQuickSettingsHost(
            settings = quickSettings,
            config = state.config,
            picker = picker,
            pickerState = pickerState,
            pickerSceneBackdrop = scene.picker,
            chromeBackdrop = scene.chrome,
            capture = detailCapture,
            latestAllSchedulesState = latestAllSchedulesState,
            viewModel = viewModel,
            appScope = appScope
        )
        HomeCountdownCinematicOverlay(
            effect = dayAgentCountdownCinematic,
            state = agentVisualState,
            available = screen is Screen.Home && visualState.loaded &&
                !homeAssistant.visible && !homeBackgroundOverlayActive &&
                !courseCopy.active && dialogs.rendered == null &&
                !menuRequests.jumpWeekMounted &&
                pickerState.phase is CustomizeUiState.Home,
            fromDayCard = homeMode == HomeMode.Day &&
                calendar.date == calendar.today && dayAssistantPager.settled,
            modifier = Modifier.fillMaxSize().zIndex(300f)
        )
    }
}

/**
 * Coordinates home-level modal prompts, import confirmation, course edit/delete confirmation,
 * wallpaper editor, auto-refresh review, and app update dialogs.
 */
@Composable
internal fun HomeModalOrchestrator(
    context: Context,
    state: AppState,
    visualState: AppState,
    scheduleProfiles: List<ScheduleProfileEntity>,
    scene: HomeSceneSources,
    overlays: HomeOverlayBackdrops,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    canUseHomeNavigation: Boolean,
    versionWelcomeVisible: Boolean,
    prompts: HomeLaunchPrompts,
    dialogs: HomeDialogState,
    menu: HomeMenuState,
    editing: HomeCourseEditing,
    quickSettings: HomeQuickSettings,
    imports: HomeImportSubmission,
    importHandoff: HomeImportHandoffState,
    importRoute: HomeImportRoute,
    calendar: HomeCalendar,
    automaticUpdates: AppUpdateSession,
    viewModel: ScheduleViewModel,
    onDeleteHomeCourses: (List<CourseEntity>, Int?) -> Unit,
) {
    val courseEditorRequest = editing.registry.active.request

    WebDavRestorePrompt(
        state.config,
        scene.chrome,
        canShow = prompts.allowLocalPrompts && !prompts.showAiOffer && dialogs.request == null &&
            imports.scriptPrompt == null && courseEditorRequest == null && menu.request == null
    ) {
        context.startActivity(
            Intent(context, SettingsDetailActivity::class.java)
                .putExtra(SettingsDetailPageExtra, SettingsPage.WebDav.name)
        )
    }

    prompts.Dialogs(state.config) {
        if (!versionWelcomeVisible && !prompts.showAiOffer && dialogs.request == null &&
            imports.pendingSetupId == null && quickSettings.draft == null && !prompts.remotePending
        ) {
            imports.ScriptPrompt(state.config)
        }
    }

    (dialogs.rendered as? HomeDialog.EditWallpaper)?.let { dialog ->
        WallpaperEditorOverlay(
            uri = dialog.uri,
            entrySnapshot = dialog.entrySnapshot,
            config = visualState.config,
            backdrop = scene.chrome,
            visible = dialogs.visible,
            adaptiveMetrics = homeAdaptiveMetrics,
            onCancel = { dialogs.dismiss() },
            onApply = { nextConfig ->
                viewModel.savePersonalization(nextConfig)
                dialogs.dismiss()
            },
            modifier = Modifier.zIndex(280f)
        )
    }

    GlassMiuixSettingsTheme(settingsVisualConfig(state.config)) {
        AutoRefreshReviewHost(
            config = state.config,
            schedules = scheduleProfiles,
            enabled = canUseHomeNavigation && !versionWelcomeVisible && !prompts.showAiOffer &&
                !prompts.remotePending &&
                prompts.holiday == null && automaticUpdates.dialog == null
        )
    }

    when (val dialog = dialogs.rendered) {
        null, is HomeDialog.EditWallpaper -> Unit
        is HomeDialog.ConfirmImport -> {
            ImportPreviewPage(
                draft = dialog.draft,
                config = state.config,
                visible = dialogs.visible,
                submitting = importHandoff.submitting,
                errorMessage = dialog.errorMessage,
                onContentMountedChanged = importHandoff::onPreviewMountedChanged,
                onBack = {
                    imports.dismissPreview()
                    dialogs.dismiss()
                    if (dialog.returnToImport) importRoute.open()
                },
                onDraftChanged = { dialogs.request = dialog.copy(draft = it, errorMessage = null) },
                onConfirm = { createNew -> imports.confirm(dialog, createNew, visualState, state) }
            )
        }
        is HomeDialog.ApplyCourseEdit -> {
            HomeCourseEditConfirmation(dialog, state, dialogs.visible, viewModel, dialogs::dismiss) { destination ->
                if (dialogs.request === dialog) {
                    dialogs.dismiss()
                    editing.close()
                    if (destination != null) calendar.week = destination
                }
            }
        }
        is HomeDialog.ApplyCourseDelete -> {
            ApplyCourseDeleteDialog(
                course = dialog.course,
                backdrop = overlays.dialog,
                config = state.config,
                targetWeek = dialog.targetWeek,
                onSingle = {
                    onDeleteHomeCourses(listOf(dialog.course), dialog.targetWeek)
                },
                onAll = {
                    onDeleteHomeCourses(dialog.allOccurrences, null)
                },
                onCancel = dialogs::dismiss
            )
        }
    }

    if (prompts.allowLocalPrompts) {
        AppUpdateDialogHost(
            session = automaticUpdates,
            backdrop = scene.chrome,
            config = state.config,
            onRetry = { automaticUpdates.checkForUpdate(markDailyCheck = false) },
            onOpenRelease = { release -> openExternalReleaseUrl(context, release.releaseUrl) },
            onOpenBackup = {
                automaticUpdates.dismiss()
                openExternalReleaseUrl(context, SleepDownReleasesUrl)
            }
        )
    }
}

/**
 * Coordinates the large-screen sidebar, anchored menus, personalization sheet, jump-week dialog,
 * and floating course editors above the recorded home scene.
 */
@Composable
internal fun HomeMenuAndEditorsOrchestrator(
    currentSchedule: State<AppState>,
    state: AppState,
    visualState: AppState,
    pendingVisualState: AppState,
    screen: Screen,
    panes: HomePaneNavigation,
    tabs: HomeTabNavigation,
    homeMode: HomeMode,
    onHomeModeChange: (HomeMode) -> Unit,
    pageMotion: HomePageMotion,
    scene: HomeSceneSources,
    overlays: HomeOverlayBackdrops,
    homeWindow: HomeWindowGeometry,
    detailCapture: HomeDetailCapture,
    homeMoreButtonReturnLayer: GraphicsLayer,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    homeSidebarState: HomeSidebarState,
    parallelPhoneNavigation: Boolean,
    glowSystemMenus: Boolean,
    overflowActions: MutableState<List<AddMenuAction>>,
    homeBackgroundOverlayActive: Boolean,
    homeAssistantVisible: Boolean,
    courseCopyActive: Boolean,
    dialogsVisible: Boolean,
    dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    menu: HomeMenuState,
    menuRequests: HomeMenuRequests,
    editing: HomeCourseEditing,
    picker: HomeSchedulePicker,
    pickerState: SchedulePickerState,
    quickSettings: HomeQuickSettings,
    importRoute: HomeImportRoute,
    calendar: HomeCalendar,
    rowHeight: HomeWeekRowHeight,
    personalizationSession: PersonalizationSession,
    personalizationPreviewProgress: Float,
    viewModel: ScheduleViewModel,
    appScope: CoroutineScope,
    onTabBarBoundsChanged: (Rect?) -> Unit,
    onShowScheduleEntryPill: () -> Unit,
    onPickWallpaper: () -> Unit,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val activeCourseEditorSession = editing.registry.active
    val courseEditorRequest = activeCourseEditorSession.request
    val courseEditorOverlayPhase = activeCourseEditorSession.motion.phase

    val latestOpenHomeActivityDestination = rememberHomeMenuDestination(
        menu,
        homeWindow,
        detailCapture,
        homeMoreButtonReturnLayer,
        homeAdaptiveMetrics,
        parallelPhoneNavigation,
        appScope
    )
    val menuActions = rememberHomeMenuActions(
        currentSchedule,
        homeAdaptiveMetrics,
        panes,
        menuRequests,
        latestOpenHomeActivityDestination,
        parallelPhoneNavigation,
        glowSystemMenus,
        overflowActions,
        openUnifiedImportPage = { importRoute.open() }
    )

    HomeSidebarHost(
        tabs,
        pageMotion,
        homeAdaptiveMetrics,
        scene,
        config = if (screen is Screen.Config) settingsVisualConfig(state.config) else visualState.config,
        pickerState = pickerState,
        picker = picker,
        scope = appScope,
        navigationEnabled = !pageMotion.root.moving && !pageMotion.mode.moving && !panes.busy &&
            !homeBackgroundOverlayActive && !homeAssistantVisible &&
            editing.shortcuts.request == null && !editing.overlap.visible && !courseCopyActive && !dialogsVisible &&
            quickSettings.draft == null &&
            courseEditorRequest == null && courseEditorOverlayPhase == CourseEditorOverlayPhase.Idle &&
            (!pickerState.overlayVisible || pickerState.phase is CustomizeUiState.Picker) &&
            dayAgentBackgroundMotionState.progress.value < 0.001f,
        onTabBarBoundsChanged = onTabBarBoundsChanged,
        onJumpWeek = menuRequests::jumpWeek,
        onOpenCourses = menuActions.openCourses
    )

    menuRequests.Deliver(
        screen = { screen },
        scheduleId = state.config.id,
        onQuickSettings = { quickSettings.show(picker.quickDraftFor(state.config.id)) },
        onScheduleManager = {
            if (pickerState.phase is CustomizeUiState.Home) {
                pickerState.phase = CustomizeUiState.ShowingEntryButton
                onShowScheduleEntryPill()
                picker.prewarmCurrentScheduleSnapshot()
                picker.enterCustomizePage()
            }
        }
    )

    HomeMenuLayers(
        menu,
        screen,
        state.config,
        overlays.anchored,
        menuActions.overflow,
        parallelPhoneNavigation,
        homeMode,
        onHomeModeChange,
        homeAdaptiveMetrics,
        awaitHomeBackgroundFrame,
        personalizationPreviewProgress,
        personalizeContent = { panelModifier ->
            HomePersonalization(
                panelModifier,
                menu.motion.phase,
                pendingVisualState,
                visualState.config,
                overlays.anchored,
                homeMode,
                rowHeight,
                personalizationSession,
                personalizationPreviewProgress,
                onPickWallpaper = onPickWallpaper,
                onSave = { viewModel.savePersonalization(it) }
            )
        },
        jumpWeek = {
            if (menuRequests.jumpWeekMounted) {
                HomeJumpWeekDialog(
                    show = menuRequests.jumpWeekVisible,
                    initialWeek = calendar.week,
                    totalWeeks = visualState.config.totalWeeks,
                    backdrop = overlays.dialog,
                    config = visualState.config,
                    onDismissRequest = menuRequests::dismissJumpWeek,
                    onDismissFinished = { targetWeek ->
                        menuRequests.finishJumpWeek()
                        targetWeek?.let { requestedWeek ->
                            val totalWeeks = visualState.config.totalWeeks
                            appScope.launch {
                                tabs.jumpToWeek(requestedWeek, totalWeeks) { calendar.week = it }
                            }
                        }
                    }
                )
            }
        }
    )

    HomeCourseEditors(
        currentSchedule,
        editing,
        overlays,
        homeAdaptiveMetrics,
        homeSidebarState,
        rowHeight.height,
        viewModel,
        appScope,
        displayWeek = { calendar.week },
        onDisplayWeekChange = { calendar.week = it },
        dayMode = { homeMode != HomeMode.Week },
        awaitHomeBackgroundFrame = awaitHomeBackgroundFrame,
        onSave = onRequestCourseEditScope,
        onDelete = onRequestCourseDeleteScope
    )
}

private fun openExternalReleaseUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "未找到可打开此链接的浏览器", Toast.LENGTH_SHORT).show()
    }
}
