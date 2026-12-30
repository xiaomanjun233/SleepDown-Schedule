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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.SettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomePersonalization
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomeWeekRowHeight
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditConfirmation
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditing
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditors
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCoursePopups
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuActions
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuLayers
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuRequests
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportSubmission
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeTabNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.Dialogs
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeCalendar
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeDialogState
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeLaunchPrompts
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeDetailCapture
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeOverlayBackdrops
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeQuickSettings
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeQuickSettingsHost
import com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentCountdownCinematicState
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
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Shared read-only environment owned by home so overlay scopes never duplicate live state or flags. */
@Stable
internal data class HomeOverlayEnvironment(
    val currentSchedule: State<AppState>,
    val visualState: AppState,
    val homeMode: HomeMode,
    val scene: HomeSceneSources,
    val overlays: HomeOverlayBackdrops,
    val adaptiveMetrics: HomeAdaptiveMetrics,
    val appScope: CoroutineScope,
    val calendar: HomeCalendar,
    val editing: HomeCourseEditing,
    val menu: HomeMenuState,
    val quickSettings: HomeQuickSettings,
) {
    val state: AppState get() = currentSchedule.value
    val chromeBackdrop: com.sleepdown.backdrop.Backdrop get() = scene.chrome
    val dialogBackdrop: com.sleepdown.backdrop.Backdrop get() = overlays.dialog
    val hasActiveCourseEditor: Boolean get() = editing.registry.active.request != null
    val hasActiveMenuRequest: Boolean get() = menu.request != null
    val hasQuickSettingsDraft: Boolean get() = quickSettings.draft != null
}

/** Focused read-only inputs consumed by [HomePopupOrchestrator] (no ViewModel or picker controller). */
@Stable
internal data class HomePopupScope(
    val env: HomeOverlayEnvironment,
    val agentVisualState: AppState,
    val showReturnDateButton: Boolean,
    val canSelectWeekAddSlot: Boolean,
    val countdownCinematicAvailable: Boolean,
    val countdownFromDayCard: Boolean,
    val detailCapture: HomeDetailCapture,
    val sidebarState: HomeSidebarState,
    val courseCopy: CourseCopyController,
    val pickerState: SchedulePickerState,
    val dayAgentCountdownCinematic: DayAgentCountdownCinematicState,
)

/** Focused read-only inputs consumed by [HomeMenuAndEditorsOrchestrator] (no ViewModel or picker controller). */
@Stable
internal data class HomeMenuEditorsScope(
    val env: HomeOverlayEnvironment,
    val pendingPersonalizationConfig: ScheduleConfigEntity,
    val screen: Screen,
    val pageMotion: HomePageMotion,
    val parallelPhoneNavigation: Boolean,
    val rowHeight: HomeWeekRowHeight,
    val tabs: HomeTabNavigation,
    val menuRequests: HomeMenuRequests,
    val personalizationSession: PersonalizationSession,
)

/** Focused inputs consumed only by [HomeModalOrchestrator] (no ViewModel or scene-recorder handle). */
@Stable
internal data class HomeModalScope(
    val env: HomeOverlayEnvironment,
    val scheduleProfiles: List<ScheduleProfileEntity>,
    val canUseHomeNavigation: Boolean,
    val versionWelcomeVisible: Boolean,
    val dialogs: HomeDialogState,
    val prompts: HomeLaunchPrompts,
    val imports: HomeImportSubmission,
    val importHandoff: HomeImportHandoffState,
    val automaticUpdates: AppUpdateSession,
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
    readQuickSettingsDraft: (Int) -> QuickScheduleDraft?,
    onReturnToScheduleManager: () -> Unit,
    onSaveQuickSettings: (QuickScheduleDraft, QuickScheduleDraft, (String?) -> Unit) -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val context = LocalContext.current
    val strings = context.resources
    val env = scope.env
    val state = env.state
    val courseEditorRequest = env.editing.registry.active.request
    Box(Modifier.fillMaxSize()) {
        HomeReturnDateButton(
            visible = scope.showReturnDateButton,
            contentLabel = if (env.homeMode == HomeMode.Day) strings.getString(R.string.home_back_today) else strings.getString(R.string.home_back_week),
            plusAnchor = dockPlusAnchor,
            hasPhoneDock = !env.adaptiveMetrics.isLargeScreen,
            safeBottom = env.adaptiveMetrics.safeBottom,
            backdrop = env.scene.chrome,
            blurRadius = homeChromeBlur(LiquidChrome.blur, env.visualState.config),
            onReturn = if (env.homeMode == HomeMode.Day) env.calendar::returnToToday
            else env.calendar::returnToCurrentWeek
        )
        WeekCourseAddPreview(
            selection = env.editing.addition,
            interactive = scope.canSelectWeekAddSlot && courseEditorRequest == null,
            config = env.visualState.config,
            backdrop = env.scene.courseWallpaper,
            onConfirm = { target ->
                if (scope.canSelectWeekAddSlot && target === env.editing.addition.target &&
                    target.scheduleId == state.config.id && target.week == env.calendar.week &&
                    target.selectedPeriods.all { p -> state.periods.any { it.periodIndex == p } }
                ) {
                    env.editing.open(
                        homeMode = env.homeMode,
                        course = CourseEntity(
                            name = "",
                            teacher = null,
                            location = null,
                            weekday = target.weekday,
                            periods = target.selectedPeriods,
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
                            release = { env.editing.addition.handOffToEditor(target) }
                        ),
                        creating = true
                    )
                }
            }
        )
        HomeCoursePopups(
            env.currentSchedule,
            env.visualState,
            env.scene,
            env.overlays,
            env.adaptiveMetrics,
            scope.sidebarState,
            scope.courseCopy,
            env.editing,
            onEdit = { source, handoff ->
                env.editing.open(source.course, source.week, source.bounds, env.homeMode, sourceHandoff = handoff)
            },
            onSave = onRequestCourseEditScope,
            onDelete = onRequestCourseDeleteScope
        )
        HomeQuickSettingsHost(
            settings = env.quickSettings,
            config = state.config,
            pickerState = scope.pickerState,
            pickerSceneBackdrop = env.scene.picker,
            chromeBackdrop = env.scene.chrome,
            capture = scope.detailCapture,
            readSavedDraft = readQuickSettingsDraft,
            onReturnToManager = onReturnToScheduleManager,
            onSaveQuickSettings = onSaveQuickSettings,
            appScope = env.appScope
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
 * Coordinates the anchored menus, personalization sheet, jump-week dialog,
 * and floating course editors above the recorded home scene.
 */
@Composable
internal fun HomeMenuAndEditorsOrchestrator(
    scope: HomeMenuEditorsScope,
    menuActions: HomeMenuActions,
    personalizationPreviewProgress: Float,
    onHomeModeChange: (HomeMode) -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenScheduleManager: () -> Unit,
    onPickWallpaper: () -> Unit,
    onSavePersonalization: (ScheduleConfigEntity) -> Unit,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    onAddCourses: (courses: List<CourseEntity>, scheduleId: Int, onResult: (Boolean) -> Unit) -> Unit,
    onCopyCourses: (courses: List<CourseEntity>, onResult: (Boolean) -> Unit) -> Unit,
    onRequestCourseEditScope: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onRequestCourseDeleteScope: (List<CourseEntity>, Int?) -> Unit,
) {
    val env = scope.env
    val activeConfig = env.state.config

    scope.menuRequests.Deliver(
        screen = { scope.screen },
        scheduleId = activeConfig.id,
        onQuickSettings = onOpenQuickSettings,
        onScheduleManager = onOpenScheduleManager
    )

    HomeMenuLayers(
        env.menu,
        scope.screen,
        activeConfig,
        env.overlays.anchored,
        menuActions.overflow,
        scope.parallelPhoneNavigation,
        env.homeMode,
        onHomeModeChange,
        env.adaptiveMetrics,
        awaitHomeBackgroundFrame,
        personalizationPreviewProgress,
        personalizeContent = { panelModifier ->
            HomePersonalization(
                panelModifier,
                scope.pendingPersonalizationConfig,
                env.visualState.config,
                env.overlays.anchored,
                env.homeMode,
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
                    initialWeek = env.calendar.week,
                    totalWeeks = env.visualState.config.totalWeeks,
                    config = env.visualState.config,
                    onDismissRequest = scope.menuRequests::dismissJumpWeek,
                    onDismissFinished = { targetWeek ->
                        scope.menuRequests.finishJumpWeek()
                        targetWeek?.let { requestedWeek ->
                            val totalWeeks = env.visualState.config.totalWeeks
                            env.appScope.launch {
                                scope.tabs.jumpToWeek(requestedWeek, totalWeeks) {
                                    env.calendar.week = it
                                }
                            }
                        }
                    }
                )
            }
        }
    )

    HomeCourseEditors(
        env.currentSchedule,
        env.editing,
        env.overlays,
        env.adaptiveMetrics,
        scope.pageMotion.sidebar,
        scope.rowHeight.height,
        env.appScope,
        displayWeek = { env.calendar.week },
        onDisplayWeekChange = { env.calendar.week = it },
        dayMode = { env.homeMode != HomeMode.Week },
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
    val env = scope.env
    val state = env.state
    val prompts = scope.prompts
    val dialogs = scope.dialogs

    WebDavRestorePrompt(
        state.config,
        canShow = prompts.allowLocalPrompts && !prompts.showAiOffer && !prompts.showFestiveOffer &&
            dialogs.request == null &&
            scope.imports.scriptPrompt == null && !env.hasActiveCourseEditor && !env.hasActiveMenuRequest
    ) {
        context.startActivity(
            Intent(context, SettingsDetailActivity::class.java)
                .putExtra(SettingsDetailPageExtra, SettingsPage.WebDav.name)
        )
    }

    prompts.Dialogs(state.config) {
        if (!scope.versionWelcomeVisible && !prompts.showAiOffer && !prompts.showFestiveOffer &&
            dialogs.request == null &&
            scope.imports.pendingSetupId == null && !env.hasQuickSettingsDraft && !prompts.remotePending
        ) {
            scope.imports.ScriptPrompt(state.config)
        }
    }

    (dialogs.rendered as? HomeDialog.EditWallpaper)?.let { dialog ->
        WallpaperEditorOverlay(
            uri = dialog.uri,
            entrySnapshot = dialog.entrySnapshot,
            config = env.visualState.config,
            backdrop = env.chromeBackdrop,
            visible = dialogs.visible,
            adaptiveMetrics = env.adaptiveMetrics,
            onCancel = { dialogs.dismiss() },
            onApply = { nextConfig ->
                scope.onSavePersonalization(nextConfig)
                dialogs.dismiss()
            },
            modifier = Modifier.zIndex(280f)
        )
    }

    SleepDownSettingsTheme(settingsVisualConfig(state.config)) {
        AutoRefreshReviewHost(
            config = state.config,
            schedules = scope.scheduleProfiles,
            enabled = scope.canUseHomeNavigation && !scope.versionWelcomeVisible && !prompts.showAiOffer &&
                !prompts.showFestiveOffer &&
                !prompts.remotePending &&
                prompts.holiday == null && scope.automaticUpdates.dialog == null
        )
    }

    when (val dialog = dialogs.rendered) {
        null, is HomeDialog.EditWallpaper -> Unit
        is HomeDialog.ConfirmImport -> {
            val expectedId = dialog.expectedScheduleId ?: state.config.id
            val targetName = scope.scheduleProfiles.firstOrNull { it.id == expectedId }?.name
                ?: context.getString(R.string.import_current_schedule_fallback)
            val capturedTarget = androidx.compose.runtime.remember(dialog.draft, expectedId) {
                com.xiaomanjun.sleepdownschedule.feature.importing.captureImportOverwriteTarget(
                    state = state,
                    scheduleName = targetName,
                    expectedScheduleId = expectedId,
                ).let { snapshot ->
                    dialog.expectedTargetVersion?.let { snapshot.copy(capturedVersion = it) } ?: snapshot
                }
            }
            val liveVersion = if (state.config.id == expectedId) {
                com.xiaomanjun.sleepdownschedule.domain.schedule.importOverwriteVersion(
                    state.config, state.periods, state.courses, state.timetableCatalog
                )
            } else null
            val overwriteTarget = capturedTarget.copy(
                currentScheduleId = state.config.id,
                currentVersion = liveVersion,
            )
            ImportPreviewPage(
                draft = dialog.draft,
                config = state.config,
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
                onConfirmOverwrite = { replaceNonCourse ->
                    scope.imports.confirm(
                        dialog = dialog,
                        createNew = false,
                        source = env.visualState,
                        state = state,
                        expectedTargetVersion = overwriteTarget.capturedVersion,
                        replaceNonCourseItems = replaceNonCourse,
                    )
                },
                onConfirm = { createNew ->
                    scope.imports.confirm(
                        dialog = dialog,
                        createNew = createNew,
                        source = env.visualState,
                        state = state,
                        expectedTargetVersion = overwriteTarget.capturedVersion,
                        replaceNonCourseItems = false,
                    )
                }
            )
        }
        is HomeDialog.ApplyCourseEdit -> {
            HomeCourseEditConfirmation(
                dialog = dialog,
                state = state,
                visible = dialogs.visible,
                onApplyCourseEdit = scope.onApplyCourseEdit,
                onCancel = dialogs::dismiss,
            ) { destination ->
                if (dialogs.request === dialog) {
                    dialogs.dismiss()
                    if (env.editing.handlePageSaved(dialog.originals)) {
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
            session = scope.automaticUpdates,
            config = state.config,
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
