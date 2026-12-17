package com.xiaomanjun.sleepdownschedule.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.SettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModelFactory
import com.xiaomanjun.sleepdownschedule.applyAppThemeSurface
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.defaultPeriods
import com.xiaomanjun.sleepdownschedule.feature.feedback.FeedbackScreen
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleSnapshotStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.settings.NativeSpecialCourseEditorActivity
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsPageDispatchActions
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsPageExitBridge
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsPageSlices
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsScheduleManagerActions
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsSchedulePageHost
import com.xiaomanjun.sleepdownschedule.feature.settings.SharedSettingsPageContent
import com.xiaomanjun.sleepdownschedule.feature.settings.SpecialCourseEditorActivity
import com.xiaomanjun.sleepdownschedule.feature.settings.TimeSlotCourseEditorScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.TimeSlotCourseOriginalExtra
import com.xiaomanjun.sleepdownschedule.feature.settings.TimeSlotCourseStateHandoff
import com.xiaomanjun.sleepdownschedule.feature.settings.TimeSlotCourseStateTokenExtra
import com.xiaomanjun.sleepdownschedule.feature.settings.about.SoftwareUpdateMenu
import com.xiaomanjun.sleepdownschedule.feature.settings.about.SoftwareUpdateToolbarButton
import com.xiaomanjun.sleepdownschedule.feature.settings.about.WideSoftwareUpdateToolbarButton
import com.xiaomanjun.sleepdownschedule.feature.settings.stableTimeSlotEditorState
import com.xiaomanjun.sleepdownschedule.feature.settings.title
import com.xiaomanjun.sleepdownschedule.feature.settings.usesPersistentCenteredSettingsTitle
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.model.toSettingsVisualConfig
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.CrossActivityTransitionHost
import com.xiaomanjun.sleepdownschedule.transition.LegacyTransitionProfile
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteCatalog
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.ScheduleCustomizeIdExtra
import com.xiaomanjun.sleepdownschedule.transition.legacy.ScheduleEntrySnapshotExtra
import com.xiaomanjun.sleepdownschedule.transition.transitionRouteIdOrNull
import com.xiaomanjun.sleepdownschedule.ui.chrome.TopGlassIconButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsToolbarButton
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsToolbarTextButton

private data class SettingsDetailLaunchSpec(
    val section: SettingsPage,
    val backupPreviewSource: Uri?,
    val customizeScheduleId: Int?,
    val isTimeSlotEditor: Boolean,
    val timeSlotOriginalJson: String,
    val creatingTimeSlotCourse: Boolean,
    val timeSlotHandoffToken: Long,
    val timeSlotInitialState: AppState?,
    val useEntrySnapshot: Boolean
)

open class SettingsDetailActivityHost : ComponentActivity() {
    private var timeSlotHandoffToken = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        // The coordinator selects a translucent destination for snapshot-free anchored routes
        // before super.onCreate. The QuickSheet route also declares this policy in the manifest so
        // its captured underlay can be installed without an opaque preview frame.
        ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val launchSpec = buildLaunchSpec()
        if (intent.getStringExtra(SettingsDetailPageExtra) == SettingsPage.AutoRefreshSchedule.name) {
            // Match the education picker before the first window layout, not after composition.
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        setContent {
            val dataOwner = application.scheduleData
            val viewModel: ScheduleViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = ScheduleViewModelFactory(application, dataOwner.repository)
            )
            SettingsDetailHostContent(
                activity = this,
                viewModel = viewModel,
                spec = launchSpec,
                onOpenSettingsPage = ::openSettingsPage,
                onOpenBackupPreview = ::openBackupPreview
            )
        }
    }

    override fun onDestroy() {
        if (isFinishing) TimeSlotCourseStateHandoff.remove(timeSlotHandoffToken)
        super.onDestroy()
    }

    private fun buildLaunchSpec(): SettingsDetailLaunchSpec {
        val externalBackupPreviewSource = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }
        val customizeScheduleId = intent.getIntExtra(ScheduleCustomizeIdExtra, -1).takeIf { it > 0 }
        val isTimeSlotEditor = this is SpecialCourseEditorActivity || this is NativeSpecialCourseEditorActivity
        val timeSlotOriginalJson = intent.getStringExtra(TimeSlotCourseOriginalExtra).orEmpty()
        if (isTimeSlotEditor) timeSlotHandoffToken = intent.getLongExtra(TimeSlotCourseStateTokenExtra, 0L)
        val section = if (externalBackupPreviewSource != null) {
            SettingsPage.BackupPreview
        } else {
            SettingsPage.valueOf(
                intent.getStringExtra(SettingsDetailPageExtra) ?: SettingsPage.General.name
            ).let { if (it == SettingsPage.ScheduleAdjustments) SettingsPage.Schedule else it }
        }
        return SettingsDetailLaunchSpec(
            section = section,
            backupPreviewSource = externalBackupPreviewSource ?: intent.getStringExtra(BackupPreviewUriExtra)?.toUri(),
            customizeScheduleId = customizeScheduleId,
            isTimeSlotEditor = isTimeSlotEditor,
            timeSlotOriginalJson = timeSlotOriginalJson,
            creatingTimeSlotCourse = isTimeSlotEditor && timeSlotOriginalJson.isEmpty(),
            timeSlotHandoffToken = timeSlotHandoffToken,
            timeSlotInitialState = TimeSlotCourseStateHandoff.get(timeSlotHandoffToken)?.state,
            useEntrySnapshot = intent.getBooleanExtra(ScheduleEntrySnapshotExtra, false)
        )
    }

    private fun openSettingsPage(page: SettingsPage) {
        ActivityTransitionCoordinator.openImmediate(
            this,
            if (page == SettingsPage.Feedback) TransitionRouteId.SettingsToFeedback
            else TransitionRouteId.SettingsToSettingsDetail,
            Intent(this, SettingsDetailActivity::class.java)
                .putExtra(SettingsDetailPageExtra, page.name)
        )
    }

    private fun openBackupPreview(source: Uri) {
        ActivityTransitionCoordinator.openImmediate(
            this,
            TransitionRouteId.SettingsToSettingsDetail,
            Intent(this, SettingsDetailActivity::class.java)
                .setData(source)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(SettingsDetailPageExtra, SettingsPage.BackupPreview.name)
                .putExtra(BackupPreviewUriExtra, source.toString())
        )
    }
}

@Composable
private fun SettingsDetailHostContent(
    activity: SettingsDetailActivityHost,
    viewModel: ScheduleViewModel,
    spec: SettingsDetailLaunchSpec,
    onOpenSettingsPage: (SettingsPage) -> Unit,
    onOpenBackupPreview: (Uri) -> Unit
) {
    val section = spec.section
    val customizeScheduleId = spec.customizeScheduleId
    val isSliceOnlySection = customizeScheduleId == null && (
        section == SettingsPage.General ||
            section == SettingsPage.LiquidGlass ||
            section == SettingsPage.GlowMaterials ||
            section == SettingsPage.AutoUpdate
        )
    val state = if (isSliceOnlySection) {
        AppState()
    } else {
        val stateFlow = if (customizeScheduleId != null || section == SettingsPage.ScheduleManager) {
            viewModel.allSchedulesState
        } else {
            viewModel.state
        }
        val liveState by stateFlow.collectAsStateWithLifecycle()
        if (spec.isTimeSlotEditor && customizeScheduleId != null) {
            stableTimeSlotEditorState(liveState, spec.timeSlotInitialState, customizeScheduleId)
        } else {
            liveState
        }
    }
    val sliceTheme = if (isSliceOnlySection) {
        viewModel.themeSlice.collectAsStateWithLifecycle().value
    } else null
    val visualEffectsSlice = if (isSliceOnlySection && section == SettingsPage.LiquidGlass) {
        viewModel.visualEffectsSlice.collectAsStateWithLifecycle().value
    } else null

    val isTimeSlotEditorTransition = remember {
        activity.intent.transitionRouteIdOrNull() == TransitionRouteId.SpecialCourseToEditor
    }
    val isAnchoredSettingsEntry = remember {
        activity.intent.transitionRouteIdOrNull()
            ?.let(TransitionRouteCatalog::get)
            ?.legacyProfile is LegacyTransitionProfile.Anchored
    }
    val isQuickSheetSettingsEntry = remember {
        activity.intent.transitionRouteIdOrNull() == TransitionRouteId.QuickSheetToSettingsDetail
    }
    val immersiveUpdate = section == SettingsPage.SoftwareUpdate && LocalConfiguration.current.screenWidthDp < 600
    var showingUpdateNotes by rememberSaveable(section) { mutableStateOf(false) }
    val pageConfig = when {
        visualEffectsSlice != null -> visualEffectsSlice.toPreviewConfig()
        sliceTheme != null -> sliceTheme.toSettingsVisualConfig()
        immersiveUpdate -> state.config.copy(darkMode = true, followSystemDarkMode = false)
        else -> state.config
    }
    val pageTheme = sliceTheme ?: pageConfig.toThemeSlice()

    CourseScheduleTheme(theme = pageTheme) {
        val darkWindowBackground = appUsesDarkTheme(pageTheme)
        LaunchedEffect(darkWindowBackground, isAnchoredSettingsEntry) {
            // Keep the Activity surface consistent with the Compose page while leaving screen.
            if (!isAnchoredSettingsEntry) activity.window.applyAppThemeSurface(darkWindowBackground)
        }
        val scheduleEditState = remember(state, customizeScheduleId) {
            if (customizeScheduleId != null) scheduleConfigStateForEdit(state, customizeScheduleId) else state
        }
        val scheduleEditReady = customizeScheduleId == null ||
            (state.allConfigs.any { it.id == customizeScheduleId } &&
                state.allPeriods.any { it.scheduleId == customizeScheduleId })
        val editEntrySnapshot = remember(customizeScheduleId, spec.useEntrySnapshot) {
            customizeScheduleId
                ?.takeIf { spec.useEntrySnapshot }
                ?.let { BitmapFactory.decodeFile(ScheduleSnapshotStore.file(activity, it).absolutePath) }
        }
        var editEntrySnapshotVisible by remember(editEntrySnapshot) { mutableStateOf(editEntrySnapshot != null) }
        LaunchedEffect(editEntrySnapshot) {
            if (editEntrySnapshot != null) {
                withFrameNanos { }
                withFrameNanos { }
                editEntrySnapshotVisible = false
            }
        }

        var scheduleExitRequest by remember { mutableIntStateOf(0) }
        var timeSlotDeleteRequest by remember { mutableIntStateOf(0) }
        var timeSlotSaveRequest by remember { mutableIntStateOf(0) }
        var timeSlotCanSave by remember { mutableStateOf(false) }
        var autoRefreshWarehouseRequest by remember { mutableIntStateOf(0) }
        val autoRefreshProfile = if (section == SettingsPage.AutoRefreshSchedule) {
            AutoRefreshScheduleStore.observe(activity).collectAsStateWithLifecycle().value
        } else null
        var widgetEditorVisible by remember { mutableStateOf(false) }
        var interceptSystemBack by remember(section) { mutableStateOf(false) }
        var transitionRequestClose by remember { mutableStateOf<(() -> Unit)?>(null) }
        val closeSettings: () -> Unit = { (transitionRequestClose ?: { activity.finish() })() }
        val requestExit: () -> Unit = {
            if (showingUpdateNotes) showingUpdateNotes = false
            else when (section) {
                SettingsPage.Schedule, SettingsPage.PeriodSchemes, SettingsPage.SpecialCourses -> scheduleExitRequest++
                else -> closeSettings()
            }
        }
        // Anchored schedule pages need the Activity host to route Back through the page
        // before asking the Morph to close. Ordinary clean pages keep the platform Back
        // path unregistered so predictive Back remains available.
        val anchoredScheduleBackRequired = section == SettingsPage.Schedule && isAnchoredSettingsEntry
        BackHandler(
            enabled = interceptSystemBack || anchoredScheduleBackRequired || showingUpdateNotes,
            onBack = requestExit
        )

        Box(Modifier.fillMaxSize()) {
            val settingsDetailContent: @Composable () -> Unit = content@{
                if (section == SettingsPage.Feedback) {
                    FeedbackScreen(pageConfig, onBack = requestExit)
                    return@content
                }
                DetailActivityScaffold(
                    title = if (spec.isTimeSlotEditor) {
                        if (spec.creatingTimeSlotCourse) "添加特殊课程" else "编辑特殊课程"
                    } else if (showingUpdateNotes) "更新说明" else section.title(),
                    config = pageConfig,
                    compactTopBar = section.usesPersistentCenteredSettingsTitle(),
                    centerCompactTitle = section.usesPersistentCenteredSettingsTitle(),
                    compactTitleMatchesSettings = section.usesPersistentCenteredSettingsTitle(),
                    centerTopBarTitle = spec.creatingTimeSlotCourse,
                    topBarVisible = !widgetEditorVisible,
                    avoidIme = !spec.isTimeSlotEditor,
                    onBack = requestExit,
                    topBarNavigation = settingsDetailTopBarNavigation(
                        creatingTimeSlotCourse = spec.creatingTimeSlotCourse,
                        immersiveUpdate = immersiveUpdate,
                        section = section,
                        onBack = requestExit
                    ),
                    topBarActions = { topBackdrop ->
                        SettingsDetailTopBarActions(
                            topBackdrop = topBackdrop,
                            section = section,
                            config = state.config,
                            isTimeSlotEditor = spec.isTimeSlotEditor,
                            creatingTimeSlotCourse = spec.creatingTimeSlotCourse,
                            scheduleEditReady = scheduleEditReady,
                            timeSlotCanSave = timeSlotCanSave,
                            autoRefreshProfileMissing = autoRefreshProfile == null,
                            onSaveTimeSlot = { timeSlotSaveRequest++ },
                            onDeleteTimeSlot = { timeSlotDeleteRequest++ },
                            onRefreshAutoRefreshWarehouse = { autoRefreshWarehouseRequest++ },
                            onOpenSettingsPage = onOpenSettingsPage
                        )
                    }
                ) { backdrop ->
                    val exitBridge = SettingsPageExitBridge(
                        exitCommitRequest = scheduleExitRequest,
                        onExitCommitFinished = { saved -> if (saved) closeSettings() },
                        onExitInterceptionChange = { interceptSystemBack = it }
                    )
                    SharedSettingsPageContent(
                        page = section,
                        state = state,
                        pageState = state,
                        backdrop = backdrop,
                        slices = SettingsPageSlices(
                            generalSlice = { viewModel.generalSettingsSlice.collectAsStateWithLifecycle().value },
                            onUpdateGeneralSlice = viewModel::saveGeneralSettings,
                            visualEffectsSlice = { requireNotNull(visualEffectsSlice) },
                            onUpdateBlurScale = viewModel::saveHomeChromeBlurScale,
                            themeSlice = { pageTheme },
                            autoUpdateSlice = { viewModel.autoUpdateSlice.collectAsStateWithLifecycle().value },
                            onUpdateAutoCheck = viewModel::saveAutoCheckUpdates
                        ),
                        exitBridge = exitBridge,
                        scheduleHost = SettingsSchedulePageHost(
                            scheduleEditState = scheduleEditState,
                            scheduleEditReady = scheduleEditReady,
                            onSaveSchedule = { _, _ -> viewModel.refreshNotificationsAfterSave() },
                            specialCourseEditor = if (spec.isTimeSlotEditor) {
                                {
                                    TimeSlotCourseEditorScreen(
                                        state = scheduleEditState,
                                        backdrop = backdrop,
                                        originalJson = spec.timeSlotOriginalJson,
                                        handoffToken = spec.timeSlotHandoffToken,
                                        exitCommitRequest = scheduleExitRequest,
                                        deleteRequest = timeSlotDeleteRequest,
                                        saveRequest = timeSlotSaveRequest,
                                        onSaveEnabledChange = { timeSlotCanSave = it },
                                        onExitCommitFinished = { saved -> if (saved) closeSettings() },
                                        onExitInterceptionChange = { interceptSystemBack = it }
                                    )
                                }
                            } else null
                        ),
                        scheduleManagerActions = SettingsScheduleManagerActions(
                            onCreateSchedule = { viewModel.createSchedule(it) },
                            onActivateSchedule = { id, finish -> viewModel.activateSchedule(id, finish) },
                            onRenameSchedule = { id, name -> viewModel.renameSchedule(id, name) },
                            onDeleteSchedule = { viewModel.deleteSchedule(it) }
                        ),
                        actions = SettingsPageDispatchActions(
                            onOpenPage = onOpenSettingsPage,
                            onOpenRootPage = {},
                            onUpdateNotifications = viewModel::saveNotificationSettings,
                            onPreviewLiveUpdate = viewModel::previewLiveUpdate,
                            onWidgetEditorVisibilityChange = { widgetEditorVisible = it },
                            backupPreviewUri = spec.backupPreviewSource,
                            onOpenBackupPreview = onOpenBackupPreview,
                            showUpdateNotes = showingUpdateNotes,
                            onOpenUpdateNotes = { showingUpdateNotes = true },
                            autoRefreshWarehouseRequest = autoRefreshWarehouseRequest,
                            renderFeedbackInHost = false
                        )
                    )
                }
            }
            if (isAnchoredSettingsEntry || isTimeSlotEditorTransition) {
                CrossActivityTransitionHost(
                    activity = activity,
                    openingReady = if (isTimeSlotEditorTransition) spec.timeSlotInitialState != null || state.loaded
                        else !isQuickSheetSettingsEntry || scheduleEditReady,
                    handleSystemBack = section != SettingsPage.Schedule && !spec.isTimeSlotEditor,
                    sourceContent = {
                        if (!isQuickSheetSettingsEntry && !isTimeSlotEditorTransition) {
                            SettingsDetailAnchoredFallbackCard(appUsesDarkTheme(state.config))
                        }
                    }
                ) { requestClose ->
                    if (transitionRequestClose == null) transitionRequestClose = requestClose
                    settingsDetailContent()
                }
            } else {
                settingsDetailContent()
            }
            AnimatedVisibility(
                visible = editEntrySnapshotVisible,
                enter = EnterTransition.None,
                exit = fadeOut(animationSpec = tween(220)),
                modifier = Modifier.fillMaxSize().zIndex(200f)
            ) {
                editEntrySnapshot?.let { snapshot ->
                    Image(
                        bitmap = snapshot.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

private fun settingsDetailTopBarNavigation(
    creatingTimeSlotCourse: Boolean,
    immersiveUpdate: Boolean,
    section: SettingsPage,
    onBack: () -> Unit
): (@Composable () -> Unit)? = when {
    creatingTimeSlotCourse -> { { CouiSettingsToolbarTextButton("取消", onClick = onBack) } }
    immersiveUpdate -> { { SoftwareUpdateToolbarButton(CouiIcons.Back, "返回", onBack) } }
    section == SettingsPage.SoftwareUpdate -> { { WideSoftwareUpdateToolbarButton(CouiIcons.Back, "返回", onClick = onBack) } }
    else -> null
}

@Composable
private fun SettingsDetailTopBarActions(
    topBackdrop: Backdrop?,
    section: SettingsPage,
    config: com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity,
    isTimeSlotEditor: Boolean,
    creatingTimeSlotCourse: Boolean,
    scheduleEditReady: Boolean,
    timeSlotCanSave: Boolean,
    autoRefreshProfileMissing: Boolean,
    onSaveTimeSlot: () -> Unit,
    onDeleteTimeSlot: () -> Unit,
    onRefreshAutoRefreshWarehouse: () -> Unit,
    onOpenSettingsPage: (SettingsPage) -> Unit
) {
    if (creatingTimeSlotCourse) {
        CouiSettingsToolbarTextButton("完成", enabled = scheduleEditReady && timeSlotCanSave, onClick = onSaveTimeSlot)
    } else if (isTimeSlotEditor && scheduleEditReady) {
        CouiSettingsToolbarButton(topBackdrop, onClick = onDeleteTimeSlot) {
            Icon(CouiIcons.Delete, "删除特殊课程", Modifier.size(20.dp), tint = CouiTheme.colorScheme.onSurface)
        }
    } else if (section == SettingsPage.AutoRefreshSchedule && autoRefreshProfileMissing) {
        TopGlassIconButton(
            backdrop = topBackdrop,
            config = settingsVisualConfig(config),
            iconRes = R.drawable.ic_refresh,
            contentDescription = "更新自动刷新适配列表",
            onClick = onRefreshAutoRefreshWarehouse,
            modifier = Modifier.size(SleepDownDesignTokens.SecondaryPage.BackButtonSize),
            buttonHeight = 42.dp
        )
    } else if (section == SettingsPage.SoftwareUpdate) {
        SoftwareUpdateMenu(topBackdrop, onOpenPage = onOpenSettingsPage)
    }
}

@Composable
private fun SettingsDetailAnchoredFallbackCard(sourceDark: Boolean) {
    Box(
        Modifier
            .fillMaxSize()
            .background(if (sourceDark) ComposeColor(0xFF25272D) else ComposeColor(0xFFE9ECF2)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "详细设置",
            color = if (sourceDark) ComposeColor.White else ComposeColor(0xFF111111),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun scheduleConfigStateForEdit(state: AppState, scheduleId: Int): AppState {
    val targetConfig = state.allConfigs.firstOrNull { it.id == scheduleId }
        ?: state.config.takeIf { it.id == scheduleId }
        ?: defaultConfig(scheduleId)
    val targetPeriods = state.allPeriods.filter { it.scheduleId == scheduleId }
        .ifEmpty { state.periods.takeIf { targetConfig.id == state.config.id } ?: defaultPeriods(scheduleId) }
    return state.copy(
        config = targetConfig.copy(id = scheduleId), periods = targetPeriods,
        courses = state.allCourses.filter { it.scheduleId == scheduleId }
    )
}
