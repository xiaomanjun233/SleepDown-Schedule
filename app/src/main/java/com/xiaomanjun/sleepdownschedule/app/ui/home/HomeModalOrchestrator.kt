package com.xiaomanjun.sleepdownschedule.app.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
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

/** Live timetable and navigation snapshots shared across home overlay orchestrators. */
@Stable
internal data class HomeOverlayData(
    val currentSchedule: State<AppState>,
    val state: AppState,
    val visualState: AppState,
    val pendingVisualState: AppState,
    val agentVisualState: AppState,
    val scheduleProfiles: List<ScheduleProfileEntity>,
    val latestAllSchedulesState: State<AppState>,
    val screen: Screen,
    val homeMode: HomeMode,
    val canUseHomeNavigation: Boolean,
    val canSelectWeekAddSlot: Boolean,
    val versionWelcomeVisible: Boolean,
    val homeBackgroundOverlayActive: Boolean,
    val homeShowingAnotherDate: Boolean,
)

/** Scene layers, geometry, and chrome configuration shared across home overlay orchestrators. */
@Stable
internal data class HomeOverlayChrome(
    val scene: HomeSceneSources,
    val overlays: HomeOverlayBackdrops,
    val homeWindow: HomeWindowGeometry,
    val detailCapture: HomeDetailCapture,
    val homeMoreButtonReturnLayer: GraphicsLayer,
    val pageMotion: HomePageMotion,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val sidebarState: HomeSidebarState,
    val parallelPhoneNavigation: Boolean,
    val glowSystemMenus: Boolean,
    val overflowActions: MutableState<List<AddMenuAction>>,
    val rowHeight: HomeWeekRowHeight,
)

/** Stateful feature controllers assembled once by Home and shared with overlay hosts. */
@Stable
internal data class HomeOverlayControllers(
    val viewModel: ScheduleViewModel,
    val appScope: CoroutineScope,
    val panes: HomePaneNavigation,
    val tabs: HomeTabNavigation,
    val calendar: HomeCalendar,
    val menu: HomeMenuState,
    val menuRequests: HomeMenuRequests,
    val editing: HomeCourseEditing,
    val courseCopy: CourseCopyController,
    val dialogs: HomeDialogState,
    val prompts: HomeLaunchPrompts,
    val picker: HomeSchedulePicker,
    val pickerState: SchedulePickerState,
    val quickSettings: HomeQuickSettings,
    val imports: HomeImportSubmission,
    val importHandoff: HomeImportHandoffState,
    val importRoute: HomeImportRoute,
    val personalizationSession: PersonalizationSession,
    val homeAssistant: HomeAssistantState,
    val dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    val dayAgentCountdownCinematic: DayAgentCountdownCinematicState,
    val dayAssistantPager: DayAssistantPager,
    val automaticUpdates: AppUpdateSession,
)

/**
 * Coordinates the root-scaffold sibling popups above the home underlay so backdrop consumers
 * stay strictly decoupled from the producer hierarchy.
 */
@Composable
internal fun HomePopupOrchestrator(
    data: HomeOverlayData,
    chrome: HomeOverlayChrome,
    controllers: HomeOverlayControllers,
    dockPlusBounds: () -> Rect,
    assistantSurfaceAvailable: () -> Boolean,
    handleHomeAgentAction: AgentActionHandler,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val weekAssistantConversation = controllers.homeAssistant.stage == HomeAssistantStage.Conversation
    val courseEditorRequest = controllers.editing.registry.active.request
    Box(Modifier.fillMaxSize()) {
        HomeReturnDateButton(
            visible = data.homeShowingAnotherDate && data.canUseHomeNavigation && !controllers.importRoute.dockOpening,
            contentLabel = if (data.homeMode == HomeMode.Day) "回到今天" else "回到本周",
            plusBounds = dockPlusBounds,
            hasPhoneDock = !chrome.adaptiveMetrics.isLargeScreen,
            safeBottom = chrome.adaptiveMetrics.safeBottom,
            backdrop = chrome.scene.chrome,
            onReturn = if (data.homeMode == HomeMode.Day) controllers.calendar::returnToToday
            else controllers.calendar::returnToCurrentWeek
        )
        WeekCourseAddPreview(
            selection = controllers.editing.addition,
            interactive = data.canSelectWeekAddSlot && courseEditorRequest == null,
            config = data.visualState.config,
            backdrop = chrome.scene.courseWallpaper,
            onConfirm = { target ->
                if (data.canSelectWeekAddSlot && target === controllers.editing.addition.target &&
                    target.scheduleId == data.state.config.id && target.week == controllers.calendar.week &&
                    data.state.periods.any { it.periodIndex == target.period }
                ) {
                    controllers.editing.open(
                        homeMode = data.homeMode,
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
                            release = { controllers.editing.addition.handOffToEditor(target) }
                        ),
                        creating = true
                    )
                }
            }
        )
        HomeAssistantHost(
            controller = controllers.homeAssistant,
            state = data.state,
            available = data.screen is Screen.Home && data.homeMode == HomeMode.Week && data.state.loaded,
            remindersAllowed = !data.versionWelcomeVisible && data.homeMode == HomeMode.Week && assistantSurfaceAvailable(),
            backdrop = if (weekAssistantConversation) chrome.overlays.weekAssistant else chrome.scene.centeredDialog,
            backgroundMotion = controllers.dayAgentBackgroundMotionState,
            onAgentAction = handleHomeAgentAction,
            onImportFile = { uris -> controllers.importRoute.open(files = uris) }
        )
        HomeCoursePopups(
            data.currentSchedule,
            data.visualState,
            chrome.scene,
            chrome.overlays,
            chrome.adaptiveMetrics,
            chrome.sidebarState,
            controllers.courseCopy,
            controllers.editing,
            onEdit = { source, handoff ->
                controllers.editing.open(source.course, source.week, source.bounds, data.homeMode, sourceHandoff = handoff)
            },
            onSave = onRequestCourseEditScope,
            onDelete = onRequestCourseDeleteScope
        )
        HomeQuickSettingsHost(
            settings = controllers.quickSettings,
            config = data.state.config,
            picker = controllers.picker,
            pickerState = controllers.pickerState,
            pickerSceneBackdrop = chrome.scene.picker,
            chromeBackdrop = chrome.scene.chrome,
            capture = chrome.detailCapture,
            latestAllSchedulesState = data.latestAllSchedulesState,
            viewModel = controllers.viewModel,
            appScope = controllers.appScope
        )
        HomeCountdownCinematicOverlay(
            effect = controllers.dayAgentCountdownCinematic,
            state = data.agentVisualState,
            available = data.screen is Screen.Home && data.visualState.loaded &&
                !controllers.homeAssistant.visible && !data.homeBackgroundOverlayActive &&
                !controllers.courseCopy.active && controllers.dialogs.rendered == null &&
                !controllers.menuRequests.jumpWeekMounted &&
                controllers.pickerState.phase is CustomizeUiState.Home,
            fromDayCard = data.homeMode == HomeMode.Day &&
                controllers.calendar.date == controllers.calendar.today && controllers.dayAssistantPager.settled,
            modifier = Modifier.fillMaxSize().zIndex(300f)
        )
    }
}

/**
 * Coordinates the large-screen sidebar, anchored menus, personalization sheet, jump-week dialog,
 * and floating course editors above the recorded home scene.
 */
@Composable
internal fun HomeMenuAndEditorsOrchestrator(
    data: HomeOverlayData,
    chrome: HomeOverlayChrome,
    controllers: HomeOverlayControllers,
    personalizationPreviewProgress: Float,
    onHomeModeChange: (HomeMode) -> Unit,
    onTabBarBoundsChanged: (Rect?) -> Unit,
    onShowScheduleEntryPill: () -> Unit,
    onPickWallpaper: () -> Unit,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val activeCourseEditorSession = controllers.editing.registry.active
    val courseEditorRequest = activeCourseEditorSession.request
    val courseEditorOverlayPhase = activeCourseEditorSession.motion.phase

    val latestOpenHomeActivityDestination = rememberHomeMenuDestination(
        controllers.menu,
        chrome.homeWindow,
        chrome.detailCapture,
        chrome.homeMoreButtonReturnLayer,
        chrome.adaptiveMetrics,
        chrome.parallelPhoneNavigation,
        controllers.appScope
    )
    val menuActions = rememberHomeMenuActions(
        data.currentSchedule,
        chrome.adaptiveMetrics,
        controllers.panes,
        controllers.menuRequests,
        latestOpenHomeActivityDestination,
        chrome.parallelPhoneNavigation,
        chrome.glowSystemMenus,
        chrome.overflowActions,
        openUnifiedImportPage = { controllers.importRoute.open() }
    )

    HomeSidebarHost(
        controllers.tabs,
        chrome.pageMotion,
        chrome.adaptiveMetrics,
        chrome.scene,
        config = if (data.screen is Screen.Config) settingsVisualConfig(data.state.config) else data.visualState.config,
        pickerState = controllers.pickerState,
        picker = controllers.picker,
        scope = controllers.appScope,
        navigationEnabled = !chrome.pageMotion.root.moving && !chrome.pageMotion.mode.moving && !controllers.panes.busy &&
            !data.homeBackgroundOverlayActive && !controllers.homeAssistant.visible &&
            controllers.editing.shortcuts.request == null && !controllers.editing.overlap.visible &&
            !controllers.courseCopy.active && !controllers.dialogs.visible &&
            controllers.quickSettings.draft == null &&
            courseEditorRequest == null && courseEditorOverlayPhase == CourseEditorOverlayPhase.Idle &&
            (!controllers.pickerState.overlayVisible || controllers.pickerState.phase is CustomizeUiState.Picker) &&
            controllers.dayAgentBackgroundMotionState.progress.value < 0.001f,
        onTabBarBoundsChanged = onTabBarBoundsChanged,
        onJumpWeek = controllers.menuRequests::jumpWeek,
        onOpenCourses = menuActions.openCourses
    )

    controllers.menuRequests.Deliver(
        screen = { data.screen },
        scheduleId = data.state.config.id,
        onQuickSettings = { controllers.quickSettings.show(controllers.picker.quickDraftFor(data.state.config.id)) },
        onScheduleManager = {
            if (controllers.pickerState.phase is CustomizeUiState.Home) {
                controllers.pickerState.phase = CustomizeUiState.ShowingEntryButton
                onShowScheduleEntryPill()
                controllers.picker.prewarmCurrentScheduleSnapshot()
                controllers.picker.enterCustomizePage()
            }
        }
    )

    HomeMenuLayers(
        controllers.menu,
        data.screen,
        data.state.config,
        chrome.overlays.anchored,
        menuActions.overflow,
        chrome.parallelPhoneNavigation,
        data.homeMode,
        onHomeModeChange,
        chrome.adaptiveMetrics,
        awaitHomeBackgroundFrame,
        personalizationPreviewProgress,
        personalizeContent = { panelModifier ->
            HomePersonalization(
                panelModifier,
                controllers.menu.motion.phase,
                data.pendingVisualState,
                data.visualState.config,
                chrome.overlays.anchored,
                data.homeMode,
                chrome.rowHeight,
                controllers.personalizationSession,
                personalizationPreviewProgress,
                onPickWallpaper = onPickWallpaper,
                onSave = { controllers.viewModel.savePersonalization(it) }
            )
        },
        jumpWeek = {
            if (controllers.menuRequests.jumpWeekMounted) {
                HomeJumpWeekDialog(
                    show = controllers.menuRequests.jumpWeekVisible,
                    initialWeek = controllers.calendar.week,
                    totalWeeks = data.visualState.config.totalWeeks,
                    backdrop = chrome.overlays.dialog,
                    config = data.visualState.config,
                    onDismissRequest = controllers.menuRequests::dismissJumpWeek,
                    onDismissFinished = { targetWeek ->
                        controllers.menuRequests.finishJumpWeek()
                        targetWeek?.let { requestedWeek ->
                            val totalWeeks = data.visualState.config.totalWeeks
                            controllers.appScope.launch {
                                controllers.tabs.jumpToWeek(requestedWeek, totalWeeks) {
                                    controllers.calendar.week = it
                                }
                            }
                        }
                    }
                )
            }
        }
    )

    HomeCourseEditors(
        data.currentSchedule,
        controllers.editing,
        chrome.overlays,
        chrome.adaptiveMetrics,
        chrome.sidebarState,
        chrome.rowHeight.height,
        controllers.viewModel,
        controllers.appScope,
        displayWeek = { controllers.calendar.week },
        onDisplayWeekChange = { controllers.calendar.week = it },
        dayMode = { data.homeMode != HomeMode.Week },
        awaitHomeBackgroundFrame = awaitHomeBackgroundFrame,
        onSave = onRequestCourseEditScope,
        onDelete = onRequestCourseDeleteScope
    )
}

/**
 * Coordinates home-level modal prompts, import confirmation, course edit/delete confirmation,
 * wallpaper editor, auto-refresh review, and app update dialogs.
 */
@Composable
internal fun HomeModalOrchestrator(
    context: Context,
    data: HomeOverlayData,
    chrome: HomeOverlayChrome,
    controllers: HomeOverlayControllers,
    onDeleteHomeCourses: (List<CourseEntity>, Int?) -> Unit,
) {
    val courseEditorRequest = controllers.editing.registry.active.request
    val prompts = controllers.prompts
    val dialogs = controllers.dialogs

    WebDavRestorePrompt(
        data.state.config,
        chrome.scene.chrome,
        canShow = prompts.allowLocalPrompts && !prompts.showAiOffer && dialogs.request == null &&
            controllers.imports.scriptPrompt == null && courseEditorRequest == null && controllers.menu.request == null
    ) {
        context.startActivity(
            Intent(context, SettingsDetailActivity::class.java)
                .putExtra(SettingsDetailPageExtra, SettingsPage.WebDav.name)
        )
    }

    prompts.Dialogs(data.state.config) {
        if (!data.versionWelcomeVisible && !prompts.showAiOffer && dialogs.request == null &&
            controllers.imports.pendingSetupId == null && controllers.quickSettings.draft == null && !prompts.remotePending
        ) {
            controllers.imports.ScriptPrompt(data.state.config)
        }
    }

    (dialogs.rendered as? HomeDialog.EditWallpaper)?.let { dialog ->
        WallpaperEditorOverlay(
            uri = dialog.uri,
            entrySnapshot = dialog.entrySnapshot,
            config = data.visualState.config,
            backdrop = chrome.scene.chrome,
            visible = dialogs.visible,
            adaptiveMetrics = chrome.adaptiveMetrics,
            onCancel = { dialogs.dismiss() },
            onApply = { nextConfig ->
                controllers.viewModel.savePersonalization(nextConfig)
                dialogs.dismiss()
            },
            modifier = Modifier.zIndex(280f)
        )
    }

    GlassMiuixSettingsTheme(settingsVisualConfig(data.state.config)) {
        AutoRefreshReviewHost(
            config = data.state.config,
            schedules = data.scheduleProfiles,
            enabled = data.canUseHomeNavigation && !data.versionWelcomeVisible && !prompts.showAiOffer &&
                !prompts.remotePending &&
                prompts.holiday == null && controllers.automaticUpdates.dialog == null
        )
    }

    when (val dialog = dialogs.rendered) {
        null, is HomeDialog.EditWallpaper -> Unit
        is HomeDialog.ConfirmImport -> {
            ImportPreviewPage(
                draft = dialog.draft,
                config = data.state.config,
                visible = dialogs.visible,
                submitting = controllers.importHandoff.submitting,
                errorMessage = dialog.errorMessage,
                onContentMountedChanged = controllers.importHandoff::onPreviewMountedChanged,
                onBack = {
                    controllers.imports.dismissPreview()
                    dialogs.dismiss()
                    if (dialog.returnToImport) controllers.importRoute.open()
                },
                onDraftChanged = { dialogs.request = dialog.copy(draft = it, errorMessage = null) },
                onConfirm = { createNew -> controllers.imports.confirm(dialog, createNew, data.visualState, data.state) }
            )
        }
        is HomeDialog.ApplyCourseEdit -> {
            HomeCourseEditConfirmation(dialog, data.state, dialogs.visible, controllers.viewModel, dialogs::dismiss) { destination ->
                if (dialogs.request === dialog) {
                    dialogs.dismiss()
                    controllers.editing.close()
                    if (destination != null) controllers.calendar.week = destination
                }
            }
        }
        is HomeDialog.ApplyCourseDelete -> {
            ApplyCourseDeleteDialog(
                course = dialog.course,
                backdrop = chrome.overlays.dialog,
                config = data.state.config,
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
            session = controllers.automaticUpdates,
            backdrop = chrome.scene.chrome,
            config = data.state.config,
            onRetry = { controllers.automaticUpdates.checkForUpdate(markDailyCheck = false) },
            onOpenRelease = { release -> openExternalReleaseUrl(context, release.releaseUrl) },
            onOpenBackup = {
                controllers.automaticUpdates.dismiss()
                openExternalReleaseUrl(context, SleepDownReleasesUrl)
            }
        )
    }
}

private fun openExternalReleaseUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "未找到可打开此链接的浏览器", Toast.LENGTH_SHORT).show()
    }
}
