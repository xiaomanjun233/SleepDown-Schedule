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
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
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

/** Focused inputs consumed only by [HomePopupOrchestrator]. */
@Stable
internal class HomePopupScope(
    val currentSchedule: State<AppState>,
    val state: AppState,
    val visualState: AppState,
    val agentVisualState: AppState,
    val latestAllSchedulesState: State<AppState>,
    val screen: Screen,
    val homeMode: HomeMode,
    val canUseHomeNavigation: Boolean,
    val canSelectWeekAddSlot: Boolean,
    val versionWelcomeVisible: Boolean,
    val homeBackgroundOverlayActive: Boolean,
    val homeShowingAnotherDate: Boolean,
    val scene: HomeSceneSources,
    val overlays: HomeOverlayBackdrops,
    val detailCapture: HomeDetailCapture,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val sidebarState: HomeSidebarState,
    val viewModel: ScheduleViewModel,
    val appScope: CoroutineScope,
    val calendar: HomeCalendar,
    val editing: HomeCourseEditing,
    val courseCopy: CourseCopyController,
    val dialogs: HomeDialogState,
    val menuRequests: HomeMenuRequests,
    val picker: HomeSchedulePicker,
    val pickerState: SchedulePickerState,
    val quickSettings: HomeQuickSettings,
    val importRoute: HomeImportRoute,
    val homeAssistant: HomeAssistantState,
    val dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    val dayAgentCountdownCinematic: DayAgentCountdownCinematicState,
    val dayAssistantPager: DayAssistantPager,
)

/** Focused inputs consumed only by [HomeMenuAndEditorsOrchestrator]. */
@Stable
internal class HomeMenuEditorsScope(
    val currentSchedule: State<AppState>,
    val state: AppState,
    val visualState: AppState,
    val pendingVisualState: AppState,
    val screen: Screen,
    val homeMode: HomeMode,
    val homeBackgroundOverlayActive: Boolean,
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
    val picker: HomeSchedulePicker,
    val pickerState: SchedulePickerState,
    val quickSettings: HomeQuickSettings,
    val importRoute: HomeImportRoute,
    val personalizationSession: PersonalizationSession,
    val homeAssistant: HomeAssistantState,
    val dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
)

/** Focused inputs consumed only by [HomeModalOrchestrator] (no ViewModel or scene-recorder handle). */
@Stable
internal class HomeModalScope(
    val state: AppState,
    val visualState: AppState,
    val scheduleProfiles: List<ScheduleProfileEntity>,
    val canUseHomeNavigation: Boolean,
    val versionWelcomeVisible: Boolean,
    val chromeBackdrop: com.kyant.backdrop.Backdrop,
    val dialogBackdrop: com.kyant.backdrop.Backdrop,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val hasActiveCourseEditor: Boolean,
    val hasActiveMenuRequest: Boolean,
    val hasQuickSettingsDraft: Boolean,
    val dialogs: HomeDialogState,
    val prompts: HomeLaunchPrompts,
    val imports: HomeImportSubmission,
    val importHandoff: HomeImportHandoffState,
    val automaticUpdates: AppUpdateSession,
    val onOpenImport: () -> Unit,
    val onCloseEditing: () -> Unit,
    val onSelectDisplayWeek: (Int) -> Unit,
    val onSavePersonalization: (ScheduleConfigEntity) -> Unit,
    val onApplyCourseEdit: (
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int?,
        destinationWeek: Int?,
        onFinished: (Boolean) -> Unit,
    ) -> Unit,
)

/**
 * Coordinates the root-scaffold sibling popups above the home underlay so backdrop consumers
 * stay strictly decoupled from the producer hierarchy.
 */
@Composable
internal fun HomePopupOrchestrator(
    scope: HomePopupScope,
    dockPlusBounds: () -> Rect,
    assistantSurfaceAvailable: () -> Boolean,
    handleHomeAgentAction: AgentActionHandler,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val weekAssistantConversation = scope.homeAssistant.stage == HomeAssistantStage.Conversation
    val courseEditorRequest = scope.editing.registry.active.request
    Box(Modifier.fillMaxSize()) {
        HomeReturnDateButton(
            visible = scope.homeShowingAnotherDate && scope.canUseHomeNavigation && !scope.importRoute.dockOpening,
            contentLabel = if (scope.homeMode == HomeMode.Day) "回到今天" else "回到本周",
            plusBounds = dockPlusBounds,
            hasPhoneDock = !scope.adaptiveMetrics.isLargeScreen,
            safeBottom = scope.adaptiveMetrics.safeBottom,
            backdrop = scope.scene.chrome,
            onReturn = if (scope.homeMode == HomeMode.Day) scope.calendar::returnToToday
            else scope.calendar::returnToCurrentWeek
        )
        WeekCourseAddPreview(
            selection = scope.editing.addition,
            interactive = scope.canSelectWeekAddSlot && courseEditorRequest == null,
            config = scope.visualState.config,
            backdrop = scope.scene.courseWallpaper,
            onConfirm = { target ->
                if (scope.canSelectWeekAddSlot && target === scope.editing.addition.target &&
                    target.scheduleId == scope.state.config.id && target.week == scope.calendar.week &&
                    scope.state.periods.any { it.periodIndex == target.period }
                ) {
                    scope.editing.open(
                        homeMode = scope.homeMode,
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
                            release = { scope.editing.addition.handOffToEditor(target) }
                        ),
                        creating = true
                    )
                }
            }
        )
        HomeAssistantHost(
            controller = scope.homeAssistant,
            state = scope.state,
            available = scope.screen is Screen.Home && scope.homeMode == HomeMode.Week && scope.state.loaded,
            remindersAllowed = !scope.versionWelcomeVisible && scope.homeMode == HomeMode.Week && assistantSurfaceAvailable(),
            backdrop = if (weekAssistantConversation) scope.overlays.weekAssistant else scope.scene.centeredDialog,
            backgroundMotion = scope.dayAgentBackgroundMotionState,
            onAgentAction = handleHomeAgentAction,
            onImportFile = { uris -> scope.importRoute.open(files = uris) }
        )
        HomeCoursePopups(
            scope.currentSchedule,
            scope.visualState,
            scope.scene,
            scope.overlays,
            scope.adaptiveMetrics,
            scope.sidebarState,
            scope.courseCopy,
            scope.editing,
            onEdit = { source, handoff ->
                scope.editing.open(source.course, source.week, source.bounds, scope.homeMode, sourceHandoff = handoff)
            },
            onSave = onRequestCourseEditScope,
            onDelete = onRequestCourseDeleteScope
        )
        HomeQuickSettingsHost(
            settings = scope.quickSettings,
            config = scope.state.config,
            picker = scope.picker,
            pickerState = scope.pickerState,
            pickerSceneBackdrop = scope.scene.picker,
            chromeBackdrop = scope.scene.chrome,
            capture = scope.detailCapture,
            latestAllSchedulesState = scope.latestAllSchedulesState,
            viewModel = scope.viewModel,
            appScope = scope.appScope
        )
        HomeCountdownCinematicOverlay(
            effect = scope.dayAgentCountdownCinematic,
            state = scope.agentVisualState,
            available = scope.screen is Screen.Home && scope.visualState.loaded &&
                !scope.homeAssistant.visible && !scope.homeBackgroundOverlayActive &&
                !scope.courseCopy.active && scope.dialogs.rendered == null &&
                !scope.menuRequests.jumpWeekMounted &&
                scope.pickerState.phase is CustomizeUiState.Home,
            fromDayCard = scope.homeMode == HomeMode.Day &&
                scope.calendar.date == scope.calendar.today && scope.dayAssistantPager.settled,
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
    scope: HomeMenuEditorsScope,
    personalizationPreviewProgress: Float,
    onHomeModeChange: (HomeMode) -> Unit,
    onTabBarBoundsChanged: (Rect?) -> Unit,
    onShowScheduleEntryPill: () -> Unit,
    onPickWallpaper: () -> Unit,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val activeCourseEditorSession = scope.editing.registry.active
    val courseEditorRequest = activeCourseEditorSession.request
    val courseEditorOverlayPhase = activeCourseEditorSession.motion.phase

    val latestOpenHomeActivityDestination = rememberHomeMenuDestination(
        scope.menu,
        scope.homeWindow,
        scope.detailCapture,
        scope.homeMoreButtonReturnLayer,
        scope.adaptiveMetrics,
        scope.parallelPhoneNavigation,
        scope.appScope
    )
    val menuActions = rememberHomeMenuActions(
        scope.currentSchedule,
        scope.adaptiveMetrics,
        scope.panes,
        scope.menuRequests,
        latestOpenHomeActivityDestination,
        scope.parallelPhoneNavigation,
        scope.glowSystemMenus,
        scope.overflowActions,
        openUnifiedImportPage = { scope.importRoute.open() }
    )

    HomeSidebarHost(
        scope.tabs,
        scope.pageMotion,
        scope.adaptiveMetrics,
        scope.scene,
        config = if (scope.screen is Screen.Config) settingsVisualConfig(scope.state.config) else scope.visualState.config,
        pickerState = scope.pickerState,
        picker = scope.picker,
        scope = scope.appScope,
        navigationEnabled = !scope.pageMotion.root.moving && !scope.pageMotion.mode.moving && !scope.panes.busy &&
            !scope.homeBackgroundOverlayActive && !scope.homeAssistant.visible &&
            scope.editing.shortcuts.request == null && !scope.editing.overlap.visible &&
            !scope.courseCopy.active && !scope.dialogs.visible &&
            scope.quickSettings.draft == null &&
            courseEditorRequest == null && courseEditorOverlayPhase == CourseEditorOverlayPhase.Idle &&
            (!scope.pickerState.overlayVisible || scope.pickerState.phase is CustomizeUiState.Picker) &&
            scope.dayAgentBackgroundMotionState.progress.value < 0.001f,
        onTabBarBoundsChanged = onTabBarBoundsChanged,
        onJumpWeek = scope.menuRequests::jumpWeek,
        onOpenCourses = menuActions.openCourses
    )

    scope.menuRequests.Deliver(
        screen = { scope.screen },
        scheduleId = scope.state.config.id,
        onQuickSettings = { scope.quickSettings.show(scope.picker.quickDraftFor(scope.state.config.id)) },
        onScheduleManager = {
            if (scope.pickerState.phase is CustomizeUiState.Home) {
                scope.pickerState.phase = CustomizeUiState.ShowingEntryButton
                onShowScheduleEntryPill()
                scope.picker.prewarmCurrentScheduleSnapshot()
                scope.picker.enterCustomizePage()
            }
        }
    )

    HomeMenuLayers(
        scope.menu,
        scope.screen,
        scope.state.config,
        scope.overlays.anchored,
        menuActions.overflow,
        scope.parallelPhoneNavigation,
        scope.homeMode,
        onHomeModeChange,
        scope.adaptiveMetrics,
        awaitHomeBackgroundFrame,
        personalizationPreviewProgress,
        personalizeContent = { panelModifier ->
            HomePersonalization(
                panelModifier,
                scope.menu.motion.phase,
                scope.pendingVisualState,
                scope.visualState.config,
                scope.overlays.anchored,
                scope.homeMode,
                scope.rowHeight,
                scope.personalizationSession,
                personalizationPreviewProgress,
                onPickWallpaper = onPickWallpaper,
                onSave = { scope.viewModel.savePersonalization(it) }
            )
        },
        jumpWeek = {
            if (scope.menuRequests.jumpWeekMounted) {
                HomeJumpWeekDialog(
                    show = scope.menuRequests.jumpWeekVisible,
                    initialWeek = scope.calendar.week,
                    totalWeeks = scope.visualState.config.totalWeeks,
                    backdrop = scope.overlays.dialog,
                    config = scope.visualState.config,
                    onDismissRequest = scope.menuRequests::dismissJumpWeek,
                    onDismissFinished = { targetWeek ->
                        scope.menuRequests.finishJumpWeek()
                        targetWeek?.let { requestedWeek ->
                            val totalWeeks = scope.visualState.config.totalWeeks
                            scope.appScope.launch {
                                scope.tabs.jumpToWeek(requestedWeek, totalWeeks) {
                                    scope.calendar.week = it
                                }
                            }
                        }
                    }
                )
            }
        }
    )

    HomeCourseEditors(
        scope.currentSchedule,
        scope.editing,
        scope.overlays,
        scope.adaptiveMetrics,
        scope.sidebarState,
        scope.rowHeight.height,
        scope.viewModel,
        scope.appScope,
        displayWeek = { scope.calendar.week },
        onDisplayWeekChange = { scope.calendar.week = it },
        dayMode = { scope.homeMode != HomeMode.Week },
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
    scope: HomeModalScope,
    onDeleteHomeCourses: (List<CourseEntity>, Int?) -> Unit,
) {
    val prompts = scope.prompts
    val dialogs = scope.dialogs

    WebDavRestorePrompt(
        scope.state.config,
        scope.chromeBackdrop,
        canShow = prompts.allowLocalPrompts && !prompts.showAiOffer && dialogs.request == null &&
            scope.imports.scriptPrompt == null && !scope.hasActiveCourseEditor && !scope.hasActiveMenuRequest
    ) {
        context.startActivity(
            Intent(context, SettingsDetailActivity::class.java)
                .putExtra(SettingsDetailPageExtra, SettingsPage.WebDav.name)
        )
    }

    prompts.Dialogs(scope.state.config) {
        if (!scope.versionWelcomeVisible && !prompts.showAiOffer && dialogs.request == null &&
            scope.imports.pendingSetupId == null && !scope.hasQuickSettingsDraft && !prompts.remotePending
        ) {
            scope.imports.ScriptPrompt(scope.state.config)
        }
    }

    (dialogs.rendered as? HomeDialog.EditWallpaper)?.let { dialog ->
        WallpaperEditorOverlay(
            uri = dialog.uri,
            entrySnapshot = dialog.entrySnapshot,
            config = scope.visualState.config,
            backdrop = scope.chromeBackdrop,
            visible = dialogs.visible,
            adaptiveMetrics = scope.adaptiveMetrics,
            onCancel = { dialogs.dismiss() },
            onApply = { nextConfig ->
                scope.onSavePersonalization(nextConfig)
                dialogs.dismiss()
            },
            modifier = Modifier.zIndex(280f)
        )
    }

    GlassMiuixSettingsTheme(settingsVisualConfig(scope.state.config)) {
        AutoRefreshReviewHost(
            config = scope.state.config,
            schedules = scope.scheduleProfiles,
            enabled = scope.canUseHomeNavigation && !scope.versionWelcomeVisible && !prompts.showAiOffer &&
                !prompts.remotePending &&
                prompts.holiday == null && scope.automaticUpdates.dialog == null
        )
    }

    when (val dialog = dialogs.rendered) {
        null, is HomeDialog.EditWallpaper -> Unit
        is HomeDialog.ConfirmImport -> {
            ImportPreviewPage(
                draft = dialog.draft,
                config = scope.state.config,
                visible = dialogs.visible,
                submitting = scope.importHandoff.submitting,
                errorMessage = dialog.errorMessage,
                onContentMountedChanged = scope.importHandoff::onPreviewMountedChanged,
                onBack = {
                    scope.imports.dismissPreview()
                    dialogs.dismiss()
                    if (dialog.returnToImport) scope.onOpenImport()
                },
                onDraftChanged = { dialogs.request = dialog.copy(draft = it, errorMessage = null) },
                onConfirm = { createNew -> scope.imports.confirm(dialog, createNew, scope.visualState, scope.state) }
            )
        }
        is HomeDialog.ApplyCourseEdit -> {
            HomeCourseEditConfirmation(
                dialog = dialog,
                state = scope.state,
                visible = dialogs.visible,
                onApplyCourseEdit = scope.onApplyCourseEdit,
                onCancel = dialogs::dismiss,
            ) { destination ->
                if (dialogs.request === dialog) {
                    dialogs.dismiss()
                    scope.onCloseEditing()
                    if (destination != null) scope.onSelectDisplayWeek(destination)
                }
            }
        }
        is HomeDialog.ApplyCourseDelete -> {
            ApplyCourseDeleteDialog(
                course = dialog.course,
                backdrop = scope.dialogBackdrop,
                config = scope.state.config,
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
            session = scope.automaticUpdates,
            backdrop = scope.chromeBackdrop,
            config = scope.state.config,
            onRetry = { scope.automaticUpdates.checkForUpdate(markDailyCheck = false) },
            onOpenRelease = { release -> openExternalReleaseUrl(context, release.releaseUrl) },
            onOpenBackup = {
                scope.automaticUpdates.dismiss()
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
