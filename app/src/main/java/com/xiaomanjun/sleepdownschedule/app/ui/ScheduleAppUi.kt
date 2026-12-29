package com.xiaomanjun.sleepdownschedule.app.ui

import com.xiaomanjun.sleepdownschedule.R
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.effect.CouiIdleWindowShaderWarmup
import com.xiaomanjun.sleepdownschedule.glass.GlassIdleShaderWarmup
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.HomeStartMode
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeImportRequestEffects
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeLifecycleAndJumpEffects
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeMenuAndEditorsOrchestrator
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeMenuEditorsScope
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeModalOrchestrator
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomeModalScope
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomePopupOrchestrator
import com.xiaomanjun.sleepdownschedule.app.ui.home.HomePopupScope
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomeDock
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomeTopBarLayers
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.HomeWallpaperLayers
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.rememberHomeAppearance
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.rememberHomeCourseColors
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.rememberHomeWallpaperSampling
import com.xiaomanjun.sleepdownschedule.app.ui.home.appearance.rememberHomeWeekRowHeight
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditing
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.rememberHomeCourseDeletionState
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuRequests
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.rememberHomeMenuActions
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.rememberHomeMenuDestination
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.rememberHomeMenuState
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeImportSubmission
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeSecondaryPane
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeSidebarHost
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomeTabNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.homeAgentActions
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.rememberDockImportAction
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.rememberHomeDockSelection
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.rememberHomeImportRoute
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.rememberHomePaneNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeDialogState
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeNotice
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomePageScaffold
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeSceneLayers
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.rememberHomeCalendar
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.rememberHomeFrameKey
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.rememberHomeLaunchPrompts
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.rememberImportHomeReveal
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.rememberOpenScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeGlassCoordinates
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneRecorder
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.homeOverlayDepth
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.rememberHomeDetailCapture
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.rememberHomeOverlayBackdrops
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.rememberHomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.trackHomeScene
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomePickerViewport
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeQuickSettings
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeScheduleManager
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeSchedulePicker
import com.xiaomanjun.sleepdownschedule.backdrop.LocalCourseBackdropViewport
import com.xiaomanjun.sleepdownschedule.backdrop.rememberDockUnderlay
import com.xiaomanjun.sleepdownschedule.core.performance.LocalGlassQuality
import com.xiaomanjun.sleepdownschedule.core.performance.LocalStartupPhase
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.performance.animatedGlassQuality
import com.xiaomanjun.sleepdownschedule.core.performance.rememberHomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LocalEditingCourseId
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LocalEditingCourseIds
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LocalFloatingChromeBounds
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LocalPullGestureExclusions
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.PullGestureExclusions
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.observeCoursePointers
import com.xiaomanjun.sleepdownschedule.core.ui.layout.LocalHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.withSidebarInsets
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeButtonAccent
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeDockAccent
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeOverflowMenu
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeOverflowMenuBounds
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.wallpaper.LocalHomeReadability
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository
import com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences
import com.xiaomanjun.sleepdownschedule.domain.course.conflictWeeksForAddedCourses
import com.xiaomanjun.sleepdownschedule.domain.schedule.previewCourseEdits
import com.xiaomanjun.sleepdownschedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentCountdownCinematicState
import com.xiaomanjun.sleepdownschedule.feature.agent.LocalDayAgentCountdownCinematic
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentMovingCard
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusAssistantOrigin
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlCenterOverlay
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlPhase
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusPullEntryHint
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusPullState
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.campusControlCenterPull
import com.xiaomanjun.sleepdownschedule.feature.course.card.LocalAdjustedCourseEditor
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.course.editor.LocalCourseEditorFlightRegistry
import com.xiaomanjun.sleepdownschedule.feature.home.DockBackdropContinuityPatch
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockPlusAnchor
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePagerStartOverflow
import com.xiaomanjun.sleepdownschedule.feature.home.RetainedHomeValue
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomeWallpaperTextAreas
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayAssistantPager
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewPreferences
import com.xiaomanjun.sleepdownschedule.feature.home.HomeScreen
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarContentInset
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseCopy
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseOverlapPreview
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseRemoval
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseShortcuts
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.feature.home.shouldUseFrozenHomeMorphBlur
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekHeaderRowHeight
import com.xiaomanjun.sleepdownschedule.feature.home.week.LocalWeekCourseAddition
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewPreferences
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewStyle
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.BindCourseContext
import com.xiaomanjun.sleepdownschedule.feature.home.withPersonalizationConfig
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleSnapshotStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.forSchedule
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.rememberSchedulePickerState
import com.xiaomanjun.sleepdownschedule.feature.update.AutomaticAppUpdateCheck
import com.xiaomanjun.sleepdownschedule.feature.update.rememberAppUpdateSession
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassSceneState
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardPalette
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalHomeWallpaperLightStyle
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.toHomeMode
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.ui.designsystem.isLandscapeMenuWindow
import com.xiaomanjun.sleepdownschedule.ui.festive.FestiveAmbientParticlesLayer
import com.xiaomanjun.sleepdownschedule.ui.festive.LocalActiveFestiveTheme
import com.xiaomanjun.sleepdownschedule.ui.settings.DetailActivityFloatingOverlayHost
import java.time.LocalDate
import kotlinx.coroutines.launch

internal fun homeNeedsAllSchedulesSubscription(
    inHomePhase: Boolean,
    previewScheduleId: Int?,
    hasQuickSettingsDraft: Boolean,
    pendingSetupId: Int?,
    showScheduleEntryPill: Boolean,
): Boolean = !inHomePhase ||
    previewScheduleId != null ||
    hasQuickSettingsDraft ||
    pendingSetupId != null ||
    showScheduleEntryPill

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CourseScheduleAppUi(
    viewModel: ScheduleViewModel,
    externalIcsUri: Uri? = null,
    onExternalIcsConsumed: (Uri) -> Unit = {},
    onStartupContentReady: () -> Unit = {},
    requestedScheduleWeekId: Int? = null,
    onRequestedScheduleWeekShown: (Int) -> Unit = {},
    versionWelcomeVisible: Boolean = false,
    inlineWelcomeUsed: Boolean = false,
    openOnboardingImport: Boolean = false,
    onOnboardingImportConsumed: () -> Unit = {},
) {
    val strings = LocalContext.current.resources
    val currentSchedule = viewModel.state.collectAsStateWithLifecycle()
    val state by currentSchedule
    val scheduleProfiles by viewModel.scheduleProfiles.collectAsStateWithLifecycle()
    val pickerState = rememberSchedulePickerState()
    val pickerFrames = remember { HomePickerFrames() }
    val quickSettings = remember { HomeQuickSettings() }
    val importHandoff = remember { HomeImportHandoffState() }
    var showScheduleEntryPill by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val dialogs = remember { HomeDialogState() }
    val imports = remember(context, viewModel, importHandoff) {
        HomeImportSubmission(context, viewModel, importHandoff) { dialogs.request = it }
    }
    val multiScheduleNeeded = homeNeedsAllSchedulesSubscription(
        inHomePhase = pickerState.phase is CustomizeUiState.Home,
        previewScheduleId = pickerFrames.previewScheduleId,
        hasQuickSettingsDraft = quickSettings.draft != null,
        pendingSetupId = imports.pendingSetupId,
        showScheduleEntryPill = showScheduleEntryPill,
    )
    val schedules = if (multiScheduleNeeded) {
        viewModel.allSchedulesState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(AppState()) }
    }
    val allSchedulesState by schedules
    val message by viewModel.snackbar.collectAsStateWithLifecycle()
    val dayAgentCountdownCinematic = remember { DayAgentCountdownCinematicState() }
    val dayAssistantPager = remember { DayAssistantPager() }
    // Saving may activate a new schedule before the import window has finished retracting.
    val baseVisualState = importHandoff.sourceState ?: (pickerFrames.previewScheduleId?.let(allSchedulesState::forSchedule) ?: state)
    val personalizationSession = remember { PersonalizationSession() }
    val personalizationPreviewState = personalizationSession.preview
    val previewProgress = animateFloatAsState(
        targetValue = if (personalizationSession.sliderKey != null) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = CubicBezierEasing(0.22f, 0f, 0.2f, 1f)),
        label = "personalization-preview-transition"
    )
    val personalizationPreviewProgress by previewProgress
    LaunchedEffect(baseVisualState.config, personalizationSession.pendingCommit) {
        personalizationSession.acknowledge(baseVisualState.config)
    }
    LaunchedEffect(state.config.id) {
        personalizationSession.selectSchedule(state.config.id)
    }
    val personalizationConfig = personalizationSession.displayConfig
    val pendingPersonalizationConfig = personalizationConfig?.takeIf { it.id == baseVisualState.config.id } ?: baseVisualState.config
    val scene = rememberHomeSceneSources()
    val homeWindow = remember { HomeWindowGeometry() }
    val detailCapture = rememberHomeDetailCapture(homeWindow)
    val recorder = remember(scene.layer, pickerFrames) { HomeSceneRecorder(scene.layer, pickerFrames) }

    val panes = rememberHomePaneNavigation()
    val screen by panes::screen
    val tabs = remember(state.loaded, state.config.defaultHomeMode) {
        HomeTabNavigation(panes, state.config.defaultHomeMode.toHomeMode())
    }
    var homeMode by tabs::mode
    val rootPageMotion = rememberHomeSwitchMotion(
        screen is Screen.Config, "home-settings", animate = !versionWelcomeVisible,
    )
    val homeModeMotion = key(state.loaded) {
        rememberHomeSwitchMotion(homeMode == HomeMode.Week, "day-week",
            animate = !rootPageMotion.landscape || !rootPageMotion.moving)
    }
    val rootPageStateHolder = rememberSaveableStateHolder()
    val appScope = rememberCoroutineScope()
    val pullExclusions = remember { PullGestureExclusions() }
    val campusPull = remember(appScope) { CampusPullState(appScope) }

    val editing = remember(appScope) { HomeCourseEditing(appScope) }
    val courseEditorSessions = editing.registry.sessions
    val activeCourseEditorSession = editing.registry.active
    val courseEditorRequest = activeCourseEditorSession.request
    val courseEditorRenderedCourseId = activeCourseEditorSession.renderedCourseId
    val courseEditorMotionState = activeCourseEditorSession.motion
    val homeMoreButtonReturnLayer = rememberGraphicsLayer()
    val courseEditorOverlayPhase = courseEditorMotionState.phase
    val courseOverlapPreview = editing.overlap
    fun requestCourseEditScope(originals: List<CourseEntity>, editedCourses: List<CourseEntity>, targetWeek: Int?) {
        dialogs.edit(originals, editedCourses, targetWeek ?: effectiveCurrentWeek(state.config))
    }

    fun requestCourseDeleteScope(courses: List<CourseEntity>, targetWeek: Int?) {
        dialogs.delete(courses, targetWeek ?: effectiveCurrentWeek(state.config))
    }
    val courseDeletion = rememberHomeCourseDeletionState(
        deleteAll = viewModel::deleteCourses,
        deleteSingleWeek = viewModel::deleteCoursesSingleWeek,
    )
    fun deleteHomeCourses(courses: List<CourseEntity>, week: Int?) {
        courseDeletion.delete(courses, week) {
            dialogs.dismiss()
            editing.close()
        }
    }
    dialogs.RetainDuringExit()
    val menu = rememberHomeMenuState()
    val courseShortcuts = editing.shortcuts
    val weekCourseAddition = editing.addition
    val latestCopyState = rememberUpdatedState(state)
    val courseCopy = remember(appScope, viewModel, strings) {
        CourseCopyController(
            scope = appScope,
            validate = { candidate ->
                val latest = latestCopyState.value
                when {
                    latest.config.id != candidate.scheduleId -> strings.getString(R.string.home_switched)
                    else -> conflictWeeksForAddedCourses(latest.previewCourseEdits(listOf(candidate)), latest.courses, latest.periods)
                        .takeIf { it.isNotEmpty() }
                        ?.let { strings.getString(R.string.home_conflict) }
                }
            },
            resources = strings,
            save = { candidate, result -> viewModel.copyCourses(listOf(candidate), result); Unit }
        )
    }
    val menuRequests = remember(menu) { HomeMenuRequests(menu) }
    val landingCourse = courseEditorMotionState.closingCourseOverride
    val editingCourseIds = courseEditorSessions.mapNotNull { it.renderedCourseId }.toSet()
    val editingCourseId: Long? = if (landingCourse != null) {
        state.courses.firstOrNull {
            it.copy(id = 0, weeks = landingCourse.weeks, weekParity = landingCourse.weekParity) == landingCourse.copy(id = 0)
        }?.id
    } else courseEditorRenderedCourseId
    val activeHomeAnchoredOverlay =
        menu.request?.kind ?: menu.motion.renderedKind
    val addButtonHidden = activeHomeAnchoredOverlay == HomeAnchoredOverlayKind.Add ||
        menu.launched

    val personalizationPreviewActive by remember {
        derivedStateOf {
            personalizationSession.sliderKey != null || personalizationPreviewProgress > 0.001f
        }
    }
    val retainedHomeOverlayActive =
        menu.request != null || menu.motion.phase != HomeAnchoredOverlayPhase.Idle ||
            courseEditorRequest != null ||
            courseEditorSessions.any { it.visible } || courseShortcuts.backgroundActive ||
            courseOverlapPreview.backgroundActive ||
            campusPull.visible
    val homeBackgroundOverlayActive = retainedHomeOverlayActive || courseShortcuts.request != null || courseOverlapPreview.visible
    val preserveHomeOverlayMotion = !isLandscapeMenuWindow() ||
        activeHomeAnchoredOverlay == HomeAnchoredOverlayKind.Personalize ||
        courseShortcuts.backgroundActive || courseOverlapPreview.backgroundActive ||
        campusPull.visible || courseEditorSessions.any { it.visible }
    val homeBackgroundFreezeActive = preserveHomeOverlayMotion && !rootPageMotion.moving && !homeModeMotion.moving && shouldUseFrozenHomeMorphBlur(
        screenIsHome = screen is Screen.Home,
        previewActive = personalizationPreviewActive,
        overlayActive = retainedHomeOverlayActive
    )
    // Retain data inputs as well as the drawn scene. Foreground editing still uses the live
    // ViewModel state. A copied course must enter layout before its existing landing animation.
    val retainedHomeState = remember(baseVisualState.config.id) { RetainedHomeValue(baseVisualState) }
    val retainedVisualState = retainedHomeState.update(
        baseVisualState,
        frozen = homeBackgroundFreezeActive && landingCourse == null
    ).withPersonalizationConfig(personalizationConfig)
    val visualState = remember(retainedVisualState, courseDeletion.active) {
        courseDeletion.applyTo(retainedVisualState)
    }
    courseDeletion.Observe(
        screen = screen,
        homeMode = homeMode,
        scheduleId = state.config.id,
        liveCourses = state.courses,
        homeBackgroundFreezeActive = homeBackgroundFreezeActive,
        dialogRendered = dialogs.rendered != null,
        editingCourseId = editingCourseId,
    )
    val retainedAgentState = remember(state.config.id) { RetainedHomeValue(state) }
    val agentVisualState = retainedAgentState.update(state, frozen = homeBackgroundFreezeActive)

    val windowContainerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val homeAdaptiveMetrics = rememberHomeAdaptiveMetrics()
    val homeSidebarState = rememberHomeSidebarState(homeAdaptiveMetrics)
    val homeTabBarBounds = remember { mutableStateOf<Rect?>(null) }
    val importFloatingOverlayHost = remember(homeSidebarState) {
        DetailActivityFloatingOverlayHost { Modifier.homeSidebarContentInset(homeSidebarState) }
    }
    // Non-large-screen devices always use the 3+1 bottom dock; large screens use the sidebar/menu layout.
    val parallelPhoneNavigation = !homeAdaptiveMetrics.isLargeScreen
    val glowSystemMenus = LocalVisualEffects.current.usesCouiControls
    val sidebarContentMetrics = remember(
        homeAdaptiveMetrics, homeSidebarState.targetContentInset, homeSidebarState.endInset,
        homeSidebarState.expanded
    ) {
        homeAdaptiveMetrics.withSidebarInsets(
            homeSidebarState.targetContentInset, homeSidebarState.endInset,
            expanded = homeSidebarState.expanded && !homeSidebarState.overlaysContent
        )
    }
    val homeDeviceCornerPx = deviceScreenCornerRadiusPx()

    menu.ObserveAnchors(screen, personalizationSession)
    var homeContentUnderTopBar by remember { mutableStateOf(false) }
    val rowHeight = rememberHomeWeekRowHeight(visualState, homeAdaptiveMetrics, windowContainerSize)
    val weekCardHeight = rowHeight.height
    val dayViewMode = remember(screen, state.config.defaultHomeMode, context) {
        DayViewPreferences.mode(
            context = context,
            legacyTwoDay = state.config.defaultHomeMode == HomeStartMode.TWO_DAY
        )
    }
    var weekViewStyle by remember(screen, context) {
        mutableStateOf(WeekViewPreferences.style(context))
    }
    val importRoute = rememberHomeImportRoute(panes, homeAdaptiveMetrics.isLargeScreen, appScope)
    BackHandler(enabled = panes.interceptsBack) {
        panes.onBack { context.findActivity()?.finish() }
    }
    val automaticUpdates = rememberAppUpdateSession()
    AutomaticAppUpdateCheck(automaticUpdates, state.loaded, !versionWelcomeVisible && state.config.autoCheckUpdates)
    val wallpaperImages by rememberHomeWallpaperImages(visualState.config)
    val overflowActions = remember { mutableStateOf<List<AddMenuAction>>(emptyList()) }
    val homeWallpaperRecordKey = remember { mutableStateOf<WallpaperPixels?>(null) }
    val pageMotion = remember(rootPageMotion, homeModeMotion, homeSidebarState) {
        HomePageMotion(rootPageMotion, homeModeMotion, homeSidebarState)
    }
    val appearance = rememberHomeAppearance(
        state, visualState, wallpaperImages, homeWindow, screen, pageMotion, homeBackgroundFreezeActive,
        personalizationPreviewState, campusPull.useLightStatusIcons, versionWelcomeVisible
    )
    val wallpaperLoadFinished = appearance.wallpaperReady
    val latestVisualState = rememberUpdatedState(visualState)
    val latestWallpaperReady = rememberUpdatedState(wallpaperLoadFinished)
    val latestAllSchedulesState = rememberUpdatedState(allSchedulesState)
    val startupPhase = StartupPhase.FullQuality
    val openScheduleAdjustments = rememberOpenScheduleAdjustments { id, original, updated ->
        viewModel.saveScheduleAdjustments(id, original, updated)
    }
    val prompts = rememberHomeLaunchPrompts(
        state, versionWelcomeVisible, screen, dialogs.visible, automaticUpdates.dialog,
        courseEditorRequest, openScheduleAdjustments
    )
    val festiveSettings by remember(context) { FestiveThemePreferences.get(context).settings }
        .collectAsStateWithLifecycle()
    val activeFestiveTheme by FestiveThemeRepository.shared.activeTheme.collectAsStateWithLifecycle()
    val glassQuality = animatedGlassQuality(startupPhase)
    val startupAnimation = trackHomeScene(
        scene.state, startupPhase, screen, homeMode, activeHomeAnchoredOverlay,
        menu.motion, personalizationSession.sliderKey, courseEditorOverlayPhase, dialogs.visible
    )
    fun campusPullAvailable() = !pullExclusions.blocked && !homeBackgroundOverlayActive &&
        !courseCopy.active && dialogs.rendered == null && !menuRequests.jumpWeekMounted &&
        pickerState.phase is CustomizeUiState.Home
    val overlays = rememberHomeOverlayBackdrops(
        scene, homeWindow, courseEditorSessions, courseOverlapPreview, menu.motion,
        previewProgress, campusPull
    )
    val wallpaperLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            appScope.launch {
                val entrySnapshot = runCatching {
                    pickerFrames.captureRenderToken += 1
                    withFrameNanos { }
                    scene.layer.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
                dialogs.request = HomeDialog.EditWallpaper(uri, entrySnapshot)
            }
        }
    }
    // Previewing another home frame must not reset the user's selected date or week.
    val previewingOtherSchedule = pickerFrames.previewScheduleId != null && visualState.config.id != state.config.id
    val activeState = if (previewingOtherSchedule) state else visualState
    val activeCalendar = rememberHomeCalendar(activeState.config, activeState.loaded)
    val calendar = if (previewingOtherSchedule) {
        rememberHomeCalendar(visualState.config, visualState.loaded)
    } else activeCalendar
    LaunchedEffect(festiveSettings.isNetworkAllowed, calendar.today) {
        if (festiveSettings.isNetworkAllowed) {
            FestiveThemeRepository.shared.restoreCachedIfAllowed(context, today = calendar.today)
            FestiveThemeRepository.shared.syncIfAllowed(context, today = calendar.today)
        } else {
            FestiveThemeRepository.shared.clearActiveState()
        }
    }
    val homeShowingAnotherDate = calendar.showingAnotherDate(homeMode)
    val canUseHomeNavigation = screen is Screen.Home && state.loaded &&
        !rootPageMotion.moving && !homeModeMotion.moving && !homeBackgroundOverlayActive &&
        !courseCopy.active && dialogs.request == null && dialogs.rendered == null &&
        !menuRequests.jumpWeekMounted && quickSettings.draft == null && pickerState.phase is CustomizeUiState.Home
    val canSelectWeekAddSlot = canUseHomeNavigation && homeMode == HomeMode.Week
    editing.BindCourseContext(
        courseCopy, screen, homeMode, visualState.config.id, menu.request, pickerState.overlayVisible,
        calendar.week, homeAdaptiveMetrics.screenWidth, homeAdaptiveMetrics.screenHeight,
        state.config, state.periods, state.courses, canSelectWeekAddSlot
    )
    val courseColors = rememberHomeCourseColors(visualState.config, visualState.courses, wallpaperImages.representativeColors)
    val homeCaptureFrameKey = rememberHomeFrameKey(
        homeBackgroundFreezeActive, homeWindow, sidebarContentMetrics.contentWidth, parallelPhoneNavigation,
        pickerFrames, visualState, wallpaperImages, homeWallpaperRecordKey, courseColors.signature,
        homeMode, calendar, editingCourseId, editingCourseIds,
        activeHomeAnchoredOverlay, addButtonHidden, pageMotion, courseOverlapPreview
    ) + if (campusPull.assistantReady) "|day-card-hidden" else ""
    val depth = homeOverlayDepth(
        courseEditorSessions, courseOverlapPreview, menu.motion, activeHomeAnchoredOverlay,
        menu.request, personalizationSession, previewProgress, preserveHomeOverlayMotion
    )
    suspend fun awaitHomeBackgroundFrame() = recorder.awaitFrame(
        homeBackgroundFreezeActive, visualState.config.id, homeCaptureFrameKey, retainedHomeOverlayActive,
        homeActive = { screen is Screen.Home }, previewActive = { personalizationPreviewActive },
        sidebar = homeSidebarState
    )

    val latestActiveState = rememberUpdatedState(state)
    val effectsMode = LocalVisualEffects.current.effectiveMode
    val previewCache = remember(dayViewMode, weekViewStyle, effectsMode) {
        ScheduleSnapshotStore.PreviewCache("${dayViewMode.name}/${weekViewStyle.name}/${effectsMode.id}")
    }
    val pickerViewport = rememberUpdatedState(HomePickerViewport(
        homeAdaptiveMetrics.isTabletLandscape, windowContainerSize, density, homeSidebarState, homeMode,
        activeCalendar.showingAnotherDate(homeMode), previewCache
    ))
    val picker = remember(context, viewModel, pickerState, scene.layer) {
        HomeSchedulePicker(
            context, appScope, viewModel, pickerState, pickerFrames, scene.layer,
            latestVisualState, latestWallpaperReady, latestAllSchedulesState, latestActiveState, pickerViewport
        ) { showScheduleEntryPill = false }
    }
    val warmPreview = canUseHomeNavigation && prompts.ready && wallpaperLoadFinished &&
        !personalizationPreviewActive && !homeShowingAnotherDate && editingCourseId == null
    LaunchedEffect(picker, warmPreview, state, pickerViewport.value, activeCalendar.today) {
        if (!warmPreview) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        picker.prewarmCurrentScheduleSnapshot()
    }

    HomeImportRequestEffects(
        context = context,
        state = state,
        visualState = visualState,
        versionWelcomeVisible = versionWelcomeVisible,
        externalIcsUri = externalIcsUri,
        onExternalIcsConsumed = onExternalIcsConsumed,
        openOnboardingImport = openOnboardingImport,
        onOnboardingImportConsumed = onOnboardingImportConsumed,
        panes = panes,
        menu = menu,
        dialogs = dialogs,
        imports = imports,
        importRoute = importRoute,
    )
    HomeLifecycleAndJumpEffects(
        context = context,
        state = state,
        versionWelcomeVisible = versionWelcomeVisible,
        wallpaperLoadFinished = wallpaperLoadFinished,
        requestedScheduleWeekId = requestedScheduleWeekId,
        onRequestedScheduleWeekShown = onRequestedScheduleWeekShown,
        onStartupContentReady = onStartupContentReady,
        message = message,
        onClearSnackbar = viewModel::clearSnackbar,
        onRefreshNotifications = viewModel::refreshNotifications,
        onRefreshNotificationsAfterSave = viewModel::refreshNotificationsAfterSave,
        onResetForWeekJump = {
            dialogs.dismiss()
            menu.request = null
            quickSettings.show(null)
            detailCapture.stopPopupCapture()
            picker.reset()
            tabs.showMode(HomeMode.Week)
        },
        onPendingImportSetup = { imports.pendingSetupId = it },
    )

    val importHomeReveal = rememberImportHomeReveal(
        imports.pendingSetupId, importHandoff, dialogs, menu, latestAllSchedulesState, latestVisualState,
        returnToWeek = {
            picker.reset()
            panes.showHome()
            homeMode = HomeMode.Week
        },
        onRevealed = { scheduleId ->
            quickSettings.show(picker.quickDraftFor(scheduleId))
            imports.pendingSetupId = null
        }
    )

    val pendingNotice = prompts.experience.notice?.takeIf { !versionWelcomeVisible && prompts.experience.agreement == null }
    val noticeReady = if (inlineWelcomeUsed) {
        rememberInlineNoticeReady(
            noticeId = pendingNotice?.id,
            homeIdle = canUseHomeNavigation && startupAnimation == "Idle" &&
                !homeSidebarState.moving && !openOnboardingImport &&
                LocalWindowInfo.current.isWindowFocused,
        )
    } else true
    val visibleNotice = pendingNotice?.takeIf { prompts.ready && noticeReady }
    Box(Modifier.fillMaxSize()) {
    // Root wrapper — ensures splash covers all content including Scaffold internals
        Box(
        modifier = Modifier.fillMaxSize().then(
            if (inlineWelcomeUsed && visibleNotice != null) Modifier.clearAndSetSemantics { hideFromAccessibility() }
            else Modifier
        )
    ) {
    // Keep the warmup out of the captured backdrop and let the opaque page cover it.
    // On-demand idle warmup stays active even after inline onboarding so mode switches or
    // unfinished buckets complete quietly on idle VSyncs; warm caches are a zero-cost no-op.
    val idleShaderWarmupReady = !versionWelcomeVisible &&
        state.loaded && wallpaperLoadFinished && startupAnimation == "Idle" &&
        (screen is Screen.Home || screen is Screen.Config) &&
        !rootPageMotion.moving && !homeModeMotion.moving && !homeSidebarState.moving &&
        !homeBackgroundOverlayActive &&
        dialogs.rendered == null && !menuRequests.jumpWeekMounted &&
        automaticUpdates.dialog == null && !prompts.showAiOffer && !prompts.showFestiveOffer
    CouiIdleWindowShaderWarmup(
        ready = glowSystemMenus && idleShaderWarmupReady,
        occludedByHost = true,
        darkTheme = appearance.chromeDark,
    )
    GlassIdleShaderWarmup(
        ready = !glowSystemMenus && idleShaderWarmupReady,
        darkTheme = appearance.chromeDark,
    )
    val courseBackdropViewport = remember { com.sleepdown.backdrop.BackdropViewport() }
    val wallpaperSampling = rememberHomeWallpaperSampling(
        scene, visualState, glassQuality, homeWallpaperRecordKey, appearance.darkTheme, personalizationPreviewState
    )
    val handleHomeAgentAction = homeAgentActions(
        context, viewModel, importRoute, openScheduleAdjustments,
        openScheduleManager = {
            if (campusPull.visible) campusPull.resetImmediate()
            panes.showHome()
            picker.enterCustomizePage()
        }
    ) {
        if (campusPull.visible) campusPull.resetImmediate()
        menu.open(HomeAnchoredOverlayKind.Personalize)
    }
    // Local function references capture the current host inputs. Keep the provided callback
    // itself stable: every course card consumes it, including ordinary cards, and a tab change
    // must not invalidate that whole subtree just to keep its eventual click up to date.
    val currentAdjustedCourseEditor = rememberUpdatedState<(Long, LocalDate, Rect?) -> Unit>({ courseId, date, bounds ->
        editing.openAdjusted(state, homeMode, courseId, date, bounds, strings)
    })
    val adjustedCourseEditor = remember {
        { courseId: Long, date: LocalDate, bounds: Rect? ->
            currentAdjustedCourseEditor.value(courseId, date, bounds)
        }
    }
    val currentHomeCourseClick = rememberUpdatedState<(CourseEntity, Int, Rect?) -> Unit>({ course, week, bounds ->
        editing.open(course, week, bounds, homeMode)
    })
    val homeCourseClick = remember {
        { course: CourseEntity, week: Int, bounds: Rect? -> currentHomeCourseClick.value(course, week, bounds) }
    }
    val dockSelect = rememberHomeDockSelection(tabs)
    val dockPlusAnchor = remember { mutableStateOf(HomeDockPlusAnchor(Rect.Zero)) }
    val reportDockPlusAnchor = remember { { anchor: HomeDockPlusAnchor -> dockPlusAnchor.value = anchor } }
    val dockOpenImport = rememberDockImportAction(importRoute) {
        homeBackgroundOverlayActive || dialogs.visible || screen !is Screen.Home ||
            rootPageMotion.moving || homeModeMotion.moving
    }
    val sidebarNavigationEnabled = !pageMotion.root.moving && !pageMotion.mode.moving && !panes.busy &&
        !homeBackgroundOverlayActive && !campusPull.visible &&
        editing.shortcuts.request == null && !editing.overlap.visible &&
        !courseCopy.active && !dialogs.visible &&
        quickSettings.draft == null &&
        courseEditorRequest == null && courseEditorOverlayPhase == CourseEditorOverlayPhase.Idle &&
        (!pickerState.overlayVisible || pickerState.phase is CustomizeUiState.Picker)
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
        tabs.panes,
        menuRequests,
        latestOpenHomeActivityDestination,
        parallelPhoneNavigation,
        glowSystemMenus,
        overflowActions,
        openUnifiedImportPage = { importRoute.open() }
    )
    val popupScope = HomePopupScope(
        currentSchedule = currentSchedule,
        visualState = visualState,
        agentVisualState = agentVisualState,
        homeMode = homeMode,
        showReturnDateButton = homeShowingAnotherDate && canUseHomeNavigation && !importRoute.dockOpening,
        canSelectWeekAddSlot = canSelectWeekAddSlot,
        countdownCinematicAvailable = screen is Screen.Home && visualState.loaded &&
            !homeBackgroundOverlayActive &&
            !courseCopy.active && dialogs.rendered == null &&
            !menuRequests.jumpWeekMounted &&
            pickerState.phase is CustomizeUiState.Home,
        countdownFromDayCard = homeMode == HomeMode.Day &&
            calendar.date == calendar.today && dayAssistantPager.settled,
        scene = scene,
        overlays = overlays,
        detailCapture = detailCapture,
        adaptiveMetrics = homeAdaptiveMetrics,
        sidebarState = homeSidebarState,
        appScope = appScope,
        calendar = calendar,
        editing = editing,
        courseCopy = courseCopy,
        pickerState = pickerState,
        quickSettings = quickSettings,
        dayAgentCountdownCinematic = dayAgentCountdownCinematic,
    )
    val menuEditorsScope = HomeMenuEditorsScope(
        currentSchedule = currentSchedule,
        visualState = visualState,
        pendingPersonalizationConfig = pendingPersonalizationConfig,
        screen = screen,
        homeMode = homeMode,
        overlays = overlays,
        pageMotion = pageMotion,
        adaptiveMetrics = homeAdaptiveMetrics,
        parallelPhoneNavigation = parallelPhoneNavigation,
        rowHeight = rowHeight,
        appScope = appScope,
        tabs = tabs,
        calendar = calendar,
        menu = menu,
        menuRequests = menuRequests,
        editing = editing,
        personalizationSession = personalizationSession,
    )
    val modalScope = HomeModalScope(
        state = state,
        visualState = visualState,
        scheduleProfiles = scheduleProfiles,
        canUseHomeNavigation = canUseHomeNavigation,
        versionWelcomeVisible = versionWelcomeVisible,
        chromeBackdrop = scene.chrome,
        dialogBackdrop = overlays.dialog,
        adaptiveMetrics = homeAdaptiveMetrics,
        hasActiveCourseEditor = courseEditorRequest != null,
        hasActiveMenuRequest = menu.request != null,
        hasQuickSettingsDraft = quickSettings.draft != null,
        dialogs = dialogs,
        prompts = prompts,
        imports = imports,
        importHandoff = importHandoff,
        automaticUpdates = automaticUpdates,
        onCloseEditing = editing::close,
        onCoursePageSaved = editing::handlePageSaved,
        onSelectDisplayWeek = { calendar.week = it },
        onSavePersonalization = viewModel::savePersonalization,
        onApplyCourseEdit = viewModel::applyCourseEdit,
    )
    CompositionLocalProvider(
        LocalPullGestureExclusions provides pullExclusions,
        LocalDayAgentCountdownCinematic provides dayAgentCountdownCinematic,
        LocalAdjustedCourseEditor provides adjustedCourseEditor,
        LocalCourseShortcuts provides courseShortcuts,
        LocalCourseOverlapPreview provides courseOverlapPreview,
        LocalCourseCopy provides courseCopy,
        LocalWeekCourseAddition provides weekCourseAddition.takeIf { canSelectWeekAddSlot },
        LocalCourseRemoval provides courseDeletion.active,
        LocalCourseBackdropViewport provides courseBackdropViewport,
        LocalEditingCourseId provides editingCourseId,
        LocalEditingCourseIds provides editingCourseIds,
        LocalCourseEditorFlightRegistry provides editing.flights,
        LocalStartupPhase provides startupPhase,
        LocalGlassQuality provides glassQuality,
        LocalAdaptiveGlass provides appearance.adaptiveGlass,
        LocalHomeDockAccent provides appearance.dockAccent,
        LocalHomeButtonAccent provides appearance.buttonAccent,
        LocalHomeMaterialStyle provides
            appearance.style.takeIf { screen is Screen.Home },
        LocalHomeOverflowMenu provides
            overflowActions.takeIf { parallelPhoneNavigation || glowSystemMenus },
        LocalHomeOverflowMenuBounds provides { windowBounds ->
            menu.menuBoundsInRoot = windowBounds.translate(-homeWindow.inWindow)
        },
        LocalHomeReadability provides appearance.readability,
        LocalHomeWallpaperTextAreas provides appearance.textAreas,
        LocalHomeWallpaperLightStyle provides appearance.lightStyle,
        LocalCourseCardPalette provides courseColors.palette,
        LocalCourseCardColorAssignments provides courseColors.assignments,
        LocalGlassSceneState provides scene.state,
        LocalCenteredDialogSceneBackdrop provides scene.centeredDialog,
        LocalActiveFestiveTheme provides activeFestiveTheme
    ) {
    // Home owns an explicit AppOverlayHost, matching the secondary-page topology. Its complete
    // business stack is the underlay; every second-level popup renders in the later sibling
    // overlayHost so a dialog consumer can never be recorded by the LayerBackdrop it samples.
    com.xiaomanjun.sleepdownschedule.core.ui.overlay.AppOverlayHost(
        modifier = Modifier.fillMaxSize(),
        // Page gestures must not be ancestors of the overlay host: an Initial-pass
        // pull recognizer there can take a dialog slider's drag before it reaches the slider.
        underlayModifier = Modifier.fillMaxSize().observeCoursePointers(editing.flights.tapGate).campusControlCenterPull(
            state = campusPull,
            enabled = screen is Screen.Home && state.loaded,
            canStart = { position ->
                position.y > with(density) { homeAdaptiveMetrics.safeTop.toPx() } &&
                    pullExclusions.canStartAt(position) && !homeContentUnderTopBar &&
                    (campusPull.phase == CampusControlPhase.Collapsing || campusPullAvailable())
            }
        ).then(if (courseShortcuts.backgroundActive || courseOverlapPreview.backgroundActive || courseCopy.active) {
                Modifier.glassBackdropProducer(scene.centeredDialog)
            } else {
                Modifier.centeredDialogSceneProducer(scene.centeredDialog)
            }),
        overlayHost = {
            HomePopupOrchestrator(
                scope = popupScope,
                dockPlusAnchor = { dockPlusAnchor.value },
                readQuickSettingsDraft = picker::quickDraftFor,
                onReturnToScheduleManager = picker::enterCustomizePage,
                onSaveQuickSettings = viewModel::saveQuickSettings,
                onRequestCourseEditScope = ::requestCourseEditScope,
                onRequestCourseDeleteScope = ::requestCourseDeleteScope,
            )
        },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned(homeWindow::update)
            .then(detailCapture.underlayRecorder {
                // Moving panels contain live backdrop consumers. Only capture the settled underlay.
                val courseEditorOwnsFrame = courseEditorSessions.any { it.visible }
                prompts.ready &&
                    !rootPageMotion.moving && !homeModeMotion.moving &&
                    !courseEditorOwnsFrame &&
                    (
                        menu.motion.phase == HomeAnchoredOverlayPhase.Open ||
                            (menu.request == null &&
                                menu.motion.phase == HomeAnchoredOverlayPhase.Idle)
                        )
            })
    ) {
        val dockVisible = !homeAdaptiveMetrics.isLargeScreen && (screen is Screen.Home || screen is Screen.Config)
        val couiDockEnabled =
            LocalVisualEffects.current.usesCouiDock && dockVisible
        val dockUnderlay = if (couiDockEnabled) rememberDockUnderlay() else null
        HomeSceneLayers(
            depth,
            courseShortcuts, courseOverlapPreview, pickerState, recorder, pageMotion,
            homeBackgroundFreezeActive, homeCaptureFrameKey, visualState.config.id, prompts,
            campusPull = campusPull,
            campusPanelBackdrop = scene.campusPanel,
            hasLiveChrome = homeAdaptiveMetrics.isLargeScreen,
            campusSceneKey = "$homeCaptureFrameKey|sidebar=${homeSidebarState.expanded}",
            sidebar = {
                HomeSidebarHost(
                    tabs,
                    pageMotion,
                    homeAdaptiveMetrics,
                    scene,
                    config = if (screen is Screen.Config) {
                        com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig(state.config)
                    } else visualState.config,
                    pickerState = pickerState,
                    scope = appScope,
                    navigationEnabled = sidebarNavigationEnabled,
                    onTabBarBoundsChanged = { homeTabBarBounds.value = it },
                    onJumpWeek = menuRequests::jumpWeek,
                    onOpenCourses = menuActions.openCourses,
                    onEnterScheduleManager = picker::enterCustomizePage,
                    onExitScheduleManager = { done -> picker.exitPicker(apply = false, onFinished = done) }
                )
            },
            manager = {
                HomeScheduleManager(
                    showEntry = screen is Screen.Home && !homeAdaptiveMetrics.isLargeScreen,
                    showScheduleEntryPill = showScheduleEntryPill,
                    config = visualState.config, picker = picker, pickerState = pickerState,
                    settings = quickSettings, homeSidebarState = homeSidebarState,
                    pickerSceneBackdrop = scene.picker, chromeBackdrop = scene.chrome,
                    schedules = schedules, onRenameSchedule = viewModel::renameSchedule, appScope = appScope
                )
            }
        ) {
            CompositionLocalProvider(
                LocalHomeAdaptiveMetrics provides sidebarContentMetrics,
                LocalHomePagerStartOverflow provides homeSidebarState.targetContentInset,
                LocalFloatingChromeBounds provides homeTabBarBounds,
            ) {
                HomeGlassCoordinates(recorder, pageMotion, homeBackgroundFreezeActive, homeCaptureFrameKey) {
                    HomePageScaffold(
                        panes, pageMotion, scene, courseBackdropViewport,
                        importFloatingOverlayHost, dockUnderlay, { importHomeReveal.value },
                        picker, message = { message },
                        topBar = {
                            HomeTopBarLayers(
                                pageMotion, scene, visualState, homeMode, weekViewStyle, homeAdaptiveMetrics,
                                wallpaperImages, personalizationPreviewState, calendar.today,
                                displayWeek = { calendar.headerWeek },
                                contentUnderBar = { homeContentUnderTopBar }
                            ) {
                                AppTopBar(
                                    state = visualState,
                                    backdrop = scene.chrome,
                                    homeMode = homeMode,
                                    homeDisplayDate = calendar.date,
                                    homeDisplayWeek = calendar.headerWeek,
                                    beforeScheduleTerm = calendar.beforeTerm,
                                    afterScheduleTerm = calendar.afterTerm,
                                    homeReturnTargetWeek = calendar.returnWeek,
                                    onReturnToday = calendar::returnToToday,
                                    personalizeButtonHidden =
                                        menu.motion.renderedKind == HomeAnchoredOverlayKind.Personalize,
                                    homeOverlayReturning = menu.motion.phase == HomeAnchoredOverlayPhase.Closing,
                                    addButtonHidden = addButtonHidden,
                                    onAddButtonPositioned = { menu.addButtonBounds = it },
                                    addButtonReturnLayer = homeMoreButtonReturnLayer,
                                    onPersonalizeButtonPositioned = { menu.personalizeButtonBounds = it },
                                    onToggleAddMenu = { sourceScale ->
                                        menu.toggle(HomeAnchoredOverlayKind.Add, sourceScale)
                                    },
                                    onTogglePersonalize = { sourceScale ->
                                        menu.toggle(HomeAnchoredOverlayKind.Personalize, sourceScale)
                                    },
                                )
                            }
                        },
                        wallpaper = {
                            HomeWallpaperLayers(
                                scene, rootPageMotion, visualState, state.config, wallpaperImages, homeWallpaperRecordKey,
                                wallpaperSampling, appearance.noWallpaper, personalizationPreviewState
                            )
                        },
                        secondary = {
                            HomeSecondaryPane(
                                navigation = panes,
                                state = state,
                                viewModel = viewModel,
                                rootPageStateHolder = rootPageStateHolder,
                                backgroundBackdrop = scene.background,
                                importFloatingOverlayHost = importFloatingOverlayHost,
                                onImported = { imports.pendingSetupId = it }
                            )
                        }
                    ) {
                        rootPageStateHolder.SaveableStateProvider("home") {
                            if (visualState.loaded) HomeScreen(
                                state = visualState,
                                agentState = if (pickerFrames.previewScheduleId != null) visualState else agentVisualState,
                                personalizationPreviewState = personalizationPreviewState,
                                mode = homeMode,
                                modeMotion = homeModeMotion,
                                dayViewMode = dayViewMode,
                                weekViewStyle = weekViewStyle,
                                adaptiveMetrics = sidebarContentMetrics,
                                weekCardHeight = weekCardHeight.dp,
                                displayWeek = calendar.week,
                                returnToCurrentWeekRequest = calendar.returnRequest,
                                displayDate = calendar.date,
                                backdrop = wallpaperSampling.material,
                                dayAgentBackdrop = overlays.dayAgent,
                                // Dragged week cards must not sample scene.content/scene.chrome:
                                // they live inside scene.content, so sampling it can recursively include themselves.
                                floatingCourseBackdrop = wallpaperSampling.material,
                                weekHeaderBackdrop = scene.background,
                                onSwipeWeek = calendar::swipeWeek,
                                onWeekHeaderPreview = { calendar.previewWeek = it },
                                onWeekJumpSettled = { settledWeek ->
                                    if (settledWeek == calendar.week) pickerFrames.captureRenderToken++
                                },
                                onSwipeDay = calendar::swipeDay,
                                onContentUnderTopBarChange = { if (screen is Screen.Home) homeContentUnderTopBar = it },
                                onOpenDayAgent = { source ->
                                    campusPull.openAssistantFromDay(
                                        CampusAssistantOrigin(
                                            bounds = source.bounds,
                                            cornerRadius = source.cornerRadius,
                                            onReady = source.onReady,
                                            onReturning = source.onReturning,
                                            onClosed = source.onClosed,
                                        ) { frame, alpha ->
                                            DayAgentMovingCard(source, state.config, overlays.dayAgent, frame, alpha)
                                        }
                                    )
                                },
                                assistantPager = dayAssistantPager,
                                onCourseClick = homeCourseClick,
                                onUpdateCourseSingleWeek = viewModel::updateCourseSingleWeek,
                                onDeleteCourseSingleWeek = { course, week ->
                                    dialogs.delete(listOf(course), week)
                                },
                                weekEditInteractionEnabled = pickerState.phase is CustomizeUiState.Home,
                                onScheduleLongPress = {
                                    if (pickerState.phase is CustomizeUiState.Home) {
                                        menu.pending = null
                                        menu.request = null
                                        if (homeAdaptiveMetrics.isLargeScreen) {
                                            homeSidebarState.collapseOverlay()
                                            picker.enterCustomizePage()
                                        } else {
                                            pickerState.phase = CustomizeUiState.ShowingEntryButton
                                            showScheduleEntryPill = true
                                            picker.prewarmCurrentScheduleSnapshot()
                                        }
                                    }
                                }
                            )
                        }
                        if (!homeAdaptiveMetrics.isLargeScreen) {
                            DockBackdropContinuityPatch(
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                        var pullHintSeen by remember(context) {
                            mutableStateOf(CampusCacheStore.hasSeenPullHint(context))
                        }
                        LaunchedEffect(campusPull.phase) {
                            if (!pullHintSeen && (campusPull.phase == CampusControlPhase.Pulling ||
                                    campusPull.phase == CampusControlPhase.Expanded)
                            ) {
                                pullHintSeen = true
                                CampusCacheStore.markPullHintSeen(context)
                            }
                        }
                        val showPullHint = screen is Screen.Home &&
                            visualState.loaded &&
                            prompts.ready &&
                            !pullHintSeen &&
                            !campusPull.visible &&
                            pickerState.phase is CustomizeUiState.Home &&
                            menu.motion.phase == HomeAnchoredOverlayPhase.Idle
                        val hintTopOffset = homeAdaptiveMetrics.safeTop + 66.dp +
                            if (homeMode == HomeMode.Week && weekViewStyle == WeekViewStyle.BOUNDLESS) {
                                BoundlessWeekHeaderRowHeight + 2.dp
                            } else 4.dp
                        CampusPullEntryHint(
                            visible = showPullHint,
                            inkColor = homeForegroundColor(visualState.config),
                            expandProgress = { campusPull.clampedExpand },
                            onTap = {
                                pullHintSeen = true
                                CampusCacheStore.markPullHintSeen(context)
                                campusPull.expand()
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = hintTopOffset)
                                .zIndex(20f),
                        )
                    }
                }
            }

            HomeDock(
                screen, homeMode, if (screen is Screen.Home) visualState.config else state.config, appearance, scene.chrome,
                dockVisible, dockUnderlay, dockSelect, dockOpenImport, reportDockPlusAnchor
            )
        } // end recorded page including native Dock

        FestiveAmbientParticlesLayer(
            running = screen is Screen.Home &&
                visualState.loaded &&
                !versionWelcomeVisible &&
                pickerState.phase is CustomizeUiState.Home &&
                !homeBackgroundFreezeActive &&
                !homeBackgroundOverlayActive &&
                !campusPull.visible &&
                !dialogs.visible &&
                !prompts.showFestiveOffer &&
                !prompts.showAiOffer &&
                prompts.holiday == null &&
                menu.motion.phase == HomeAnchoredOverlayPhase.Idle,
            dark = appearance.darkTheme,
            modifier = Modifier.zIndex(105f),
        )

        CampusControlCenterOverlay(
            pull = campusPull,
            backdrop = overlays.campus,
            cardBackdrop = overlays.campusCards,
            panelBackdrop = scene.campusPanel,
            appState = state,
            aiAssistantPage = { agentCardBackdrop, agentPanelBackdrop, onAgentBack ->
                com.xiaomanjun.sleepdownschedule.feature.agent.CampusEmbeddedDayAgentPage(
                    state = state,
                    backdrop = agentCardBackdrop,
                    panelBackdrop = agentPanelBackdrop,
                    isMorphing = !campusPull.detailSettled,
                    onAgentAction = handleHomeAgentAction,
                    onImportFile = { uris -> importRoute.open(files = uris) },
                    onDismissToHome = campusPull::resetImmediate,
                    onBack = onAgentBack,
                )
            },
            onImportDraft = { draft ->
                dialogs.request = com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog.ConfirmImport(
                    draft = draft,
                    expectedScheduleId = state.config.id,
                )
            },
            modifier = Modifier.zIndex(260f)
        )

    HomeMenuAndEditorsOrchestrator(
        scope = menuEditorsScope,
        menuActions = menuActions,
        personalizationPreviewProgress = personalizationPreviewProgress,
        onHomeModeChange = { homeMode = it },
        onOpenQuickSettings = { quickSettings.show(picker.quickDraftFor(state.config.id)) },
        onOpenScheduleManager = picker::enterCustomizePage,
        onPickWallpaper = {
            wallpaperLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onSavePersonalization = viewModel::savePersonalization,
        awaitHomeBackgroundFrame = { awaitHomeBackgroundFrame() },
        onAddCourses = { courses, scheduleId, onResult -> viewModel.addCourses(courses, scheduleId, onResult) },
        onCopyCourses = { courses, onResult -> viewModel.copyCourses(courses, onResult) },
        onRequestCourseEditScope = ::requestCourseEditScope,
        onRequestCourseDeleteScope = ::requestCourseDeleteScope,
    )

    HomeModalOrchestrator(
        context = context,
        scope = modalScope,
        onDeleteHomeCourses = ::deleteHomeCourses,
    )

    }
    }
    }
    }

        HomeNotice(visibleNotice, state.config, inlineWelcomeUsed)
    }
}
