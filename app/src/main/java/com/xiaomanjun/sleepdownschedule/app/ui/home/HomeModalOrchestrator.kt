package com.xiaomanjun.sleepdownschedule.app.ui.home

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportSubmission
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
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSourceHandoff
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockPlusAnchor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeBlur
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeJumpWeekDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeReturnDateButton
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.WallpaperEditorOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.day.ApplyCourseDeleteDialog
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyController
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseAddPreview
import com.xiaomanjun.sleepdownschedule.feature.importing.ImportPreviewPage
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewHost
import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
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

/** Focused read-only inputs consumed by [HomePopupOrchestrator] (no ViewModel or picker controller). */
@Stable
internal data class HomePopupScope(
    val currentSchedule: State<AppState>,
    val visualState: AppState,
    val agentVisualState: AppState,
    val homeMode: HomeMode,
    val showReturnDateButton: Boolean,
    val canSelectWeekAddSlot: Boolean,
    val weekAssistantAvailable: Boolean,
    val weekAssistantRemindersAllowed: Boolean,
    val countdownCinematicAvailable: Boolean,
    val countdownFromDayCard: Boolean,
    val scene: HomeSceneSources,
    val overlays: HomeOverlayBackdrops,
    val detailCapture: HomeDetailCapture,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val sidebarState: HomeSidebarState,
    val appScope: CoroutineScope,
    val calendar: HomeCalendar,
    val editing: HomeCourseEditing,
    val courseCopy: CourseCopyController,
    val pickerState: SchedulePickerState,
    val quickSettings: HomeQuickSettings,
    val homeAssistant: HomeAssistantState,
    val dayAgentBackgroundMotionState: DayAgentBackgroundMotionState,
    val dayAgentCountdownCinematic: DayAgentCountdownCinematicState,
)

/** Focused read-only inputs consumed by [HomeMenuAndEditorsOrchestrator] (no ViewModel or picker controller). */
@Stable
internal data class HomeMenuEditorsScope(
    val currentSchedule: State<AppState>,
    val visualState: AppState,
    val pendingPersonalizationConfig: ScheduleConfigEntity,
    val screen: Screen,
    val homeMode: HomeMode,
    val sidebarNavigationEnabled: Boolean,
    val scene: HomeSceneSources,
    val overlays: HomeOverlayBackdrops,
    val homeWindow: HomeWindowGeometry,
    val detailCapture: HomeDetailCapture,
    val homeMoreButtonReturnLayer: GraphicsLayer,
    val pageMotion: HomePageMotion,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val parallelPhoneNavigation: Boolean,
    val glowSystemMenus: Boolean,
    val overflowActions: MutableState<List<AddMenuAction>>,
    val rowHeight: HomeWeekRowHeight,
    val appScope: CoroutineScope,
    val tabs: HomeTabNavigation,
    val calendar: HomeCalendar,
    val menu: HomeMenuState,
    val menuRequests: HomeMenuRequests,
    val editing: HomeCourseEditing,
    val pickerState: SchedulePickerState,
    val personalizationSession: PersonalizationSession,
)

/** Focused inputs consumed only by [HomeModalOrchestrator] (no ViewModel or scene-recorder handle). */
@Stable
internal data class HomeModalScope(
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
    val onCloseEditing: () -> Unit,
    val onCoursePageSaved: (List<CourseEntity>) -> Boolean = { onCloseEditing(); false },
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
    dockPlusAnchor: () -> HomeDockPlusAnchor,
    handleHomeAgentAction: AgentActionHandler,
    readQuickSettingsDraft: (Int) -> QuickScheduleDraft?,
    onReturnToScheduleManager: () -> Unit,
    onSaveQuickSettings: (QuickScheduleDraft, QuickScheduleDraft, (String?) -> Unit) -> Unit,
    onImportFiles: (List<Uri>) -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val context = LocalContext.current
    val strings = context.resources
    val state = scope.currentSchedule.value
    val weekAssistantConversation = scope.homeAssistant.stage == HomeAssistantStage.Conversation
    val courseEditorRequest = scope.editing.registry.active.request
    Box(Modifier.fillMaxSize()) {
        HomeReturnDateButton(
            visible = scope.showReturnDateButton,
            contentLabel = if (scope.homeMode == HomeMode.Day) strings.getString(R.string.home_back_today) else strings.getString(R.string.home_back_week),
            plusAnchor = dockPlusAnchor,
            hasPhoneDock = !scope.adaptiveMetrics.isLargeScreen,
            safeBottom = scope.adaptiveMetrics.safeBottom,
            backdrop = scope.scene.chrome,
            blurRadius = homeChromeBlur(LiquidChrome.blur, scope.visualState.config),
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
                    target.scheduleId == state.config.id && target.week == scope.calendar.week &&
                    state.periods.any { it.periodIndex == target.period }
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
            state = state,
            available = scope.weekAssistantAvailable,
            remindersAllowed = scope.weekAssistantRemindersAllowed,
            backdrop = if (weekAssistantConversation) scope.overlays.weekAssistant else scope.scene.centeredDialog,
            backgroundMotion = scope.dayAgentBackgroundMotionState,
            onAgentAction = handleHomeAgentAction,
            onImportFile = onImportFiles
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
            config = state.config,
            pickerState = scope.pickerState,
            pickerSceneBackdrop = scope.scene.picker,
            chromeBackdrop = scope.scene.chrome,
            capture = scope.detailCapture,
            readSavedDraft = readQuickSettingsDraft,
            onReturnToManager = onReturnToScheduleManager,
            onSaveQuickSettings = onSaveQuickSettings,
            appScope = scope.appScope
        )
        HomeCountdownCinematicOverlay(
            effect = scope.dayAgentCountdownCinematic,
            state = scope.agentVisualState,
            available = scope.countdownCinematicAvailable,
            fromDayCard = scope.countdownFromDayCard,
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
    onOpenImport: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenScheduleManager: () -> Unit,
    onEnterScheduleManager: () -> Unit,
    onExitScheduleManager: (onFinished: () -> Unit) -> Unit,
    onPickWallpaper: () -> Unit,
    onSavePersonalization: (ScheduleConfigEntity) -> Unit,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onAddCourses: (courses: List<CourseEntity>, scheduleId: Int, onResult: (Boolean) -> Unit) -> Unit,
    onCopyCourses: (courses: List<CourseEntity>, onResult: (Boolean) -> Unit) -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val activeConfig = scope.currentSchedule.value.config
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
        scope.tabs.panes,
        scope.menuRequests,
        latestOpenHomeActivityDestination,
        scope.parallelPhoneNavigation,
        scope.glowSystemMenus,
        scope.overflowActions,
        openUnifiedImportPage = onOpenImport
    )

    HomeSidebarHost(
        scope.tabs,
        scope.pageMotion,
        scope.adaptiveMetrics,
        scope.scene,
        config = if (scope.screen is Screen.Config) settingsVisualConfig(activeConfig) else scope.visualState.config,
        pickerState = scope.pickerState,
        scope = scope.appScope,
        navigationEnabled = scope.sidebarNavigationEnabled,
        onTabBarBoundsChanged = onTabBarBoundsChanged,
        onJumpWeek = scope.menuRequests::jumpWeek,
        onOpenCourses = menuActions.openCourses,
        onEnterScheduleManager = onEnterScheduleManager,
        onExitScheduleManager = onExitScheduleManager
    )

    scope.menuRequests.Deliver(
        screen = { scope.screen },
        scheduleId = activeConfig.id,
        onQuickSettings = onOpenQuickSettings,
        onScheduleManager = onOpenScheduleManager
    )

    HomeMenuLayers(
        scope.menu,
        scope.screen,
        activeConfig,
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
                scope.pendingPersonalizationConfig,
                scope.visualState.config,
                scope.overlays.anchored,
                scope.homeMode,
                scope.rowHeight,
                scope.personalizationSession,
                personalizationPreviewProgress,
                onPickWallpaper = onPickWallpaper,
                onSave = onSavePersonalization
            )
        },
        jumpWeek = {
            if (scope.menuRequests.jumpWeekMounted) {
                HomeJumpWeekDialog(
                    show = scope.menuRequests.jumpWeekVisible,
                    initialWeek = scope.calendar.week,
                    totalWeeks = scope.visualState.config.totalWeeks,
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
        scope.pageMotion.sidebar,
        scope.rowHeight.height,
        scope.appScope,
        displayWeek = { scope.calendar.week },
        onDisplayWeekChange = { scope.calendar.week = it },
        dayMode = { scope.homeMode != HomeMode.Week },
        awaitHomeBackgroundFrame = awaitHomeBackgroundFrame,
        onAddCourses = onAddCourses,
        onCopyCourses = onCopyCourses,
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
            val expectedId = dialog.expectedScheduleId ?: scope.state.config.id
            val targetName = scope.scheduleProfiles.firstOrNull { it.id == expectedId }?.name
                ?: context.getString(R.string.import_current_schedule_fallback)
            val overwriteTarget = com.xiaomanjun.sleepdownschedule.feature.importing.ImportOverwriteTarget(
                scheduleId = expectedId,
                scheduleName = targetName,
                existingCourseCount = if (expectedId == scope.state.config.id) scope.state.courses.size else 0,
                existingPeriodCount = if (expectedId == scope.state.config.id) scope.state.periods.size else 0,
                hasCustomTimetable = expectedId == scope.state.config.id && scope.state.config.activeTimetableComboId != null,
                currentScheduleId = scope.state.config.id,
            )
            ImportPreviewPage(
                draft = dialog.draft,
                config = scope.state.config,
                visible = dialogs.visible,
                submitting = scope.importHandoff.submitting,
                errorMessage = dialog.errorMessage,
                overwriteTarget = overwriteTarget,
                willAutoUploadScript = dialog.willAutoUploadScript,
                onContentMountedChanged = scope.importHandoff::onPreviewMountedChanged,
                onBack = {
                    scope.imports.dismissPreview()
                    dialogs.dismiss()
                },
                sourceProgress = dialog.sourceProgress,
                onDraftChanged = { revised, progress ->
                    dialogs.request = dialog.copy(draft = revised, errorMessage = null, sourceProgress = progress)
                },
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
                    if (scope.onCoursePageSaved(dialog.originals)) {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.course_page_saved_keep_editing),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                    if (destination != null) scope.onSelectDisplayWeek(destination)
                }
            }
        }
        is HomeDialog.ApplyCourseDelete -> {
            ApplyCourseDeleteDialog(
                course = dialog.course,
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
        Toast.makeText(context, context.getString(R.string.home_no_browser), Toast.LENGTH_SHORT).show()
    }
}
