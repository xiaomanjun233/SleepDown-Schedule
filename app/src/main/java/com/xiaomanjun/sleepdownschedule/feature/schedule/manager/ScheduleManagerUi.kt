package com.xiaomanjun.sleepdownschedule.feature.schedule.manager

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.feature.home.day.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleScreenViewModel
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleShareSource
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleShareType
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsDetailPageExtra
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlNameDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.QuickSheetLiquidAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import kotlin.math.abs
import kotlinx.coroutines.launch

open class ScheduleManagerActivityHost : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installScheduleDepthTransitions()
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val app = application
            val viewModel: ScheduleScreenViewModel = viewModel(
                factory = ScheduleScreenViewModel.Factory(app, app.scheduleData.repository, (app as ApplicationScopeOwner).applicationScope)
            )
            val state by viewModel.allSchedulesState.collectAsStateWithLifecycle()
            CourseScheduleTheme(config = state.config) {
                ScheduleManagerScreen(
                    state = state,
                    onSelect = { id ->
                        viewModel.actions.activateSchedule(id) { finish() }
                    },
                    onCustomize = { id ->
                        val intent = Intent(this, SettingsDetailActivity::class.java)
                            .putExtra(SettingsDetailPageExtra, SettingsPage.Schedule.name)
                            .putScheduleCustomizeId(id)
                            .putExtra(ScheduleEntrySnapshotExtra, true)
                        ActivityTransitionCoordinator.openImmediate(
                            this,
                            TransitionRouteId.ScheduleManagerToSettingsDetail,
                            intent
                        )
                    },
                    onCreate = { viewModel.actions.createSchedule() },
                    onRename = { id, name -> viewModel.actions.renameSchedule(id, name) },
                    onDelete = { id -> viewModel.actions.deleteSchedule(id) },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        applyLegacyScheduleDepthCloseTransition()
    }
}

@Composable
fun ScheduleManagerScreen(
    state: AppState,
    activeSnapshot: Bitmap? = null,
    onSelect: (Int) -> Unit,
    onCustomize: (Int) -> Unit,
    onCreate: () -> Unit,
    onRename: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onBack: () -> Unit
) {
    val profiles = state.schedules.ifEmpty {
        listOf(ScheduleProfileEntity(id = 1, name = "默认课表", isActive = true))
    }
    val activeIndex = profiles.indexOfFirst { it.isActive }.takeIf { it >= 0 } ?: 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val backgroundBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Background,
        providerId = "schedule-manager-background"
    )
    val sceneBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.PickerScene,
        providerId = "schedule-manager-scene"
    )
    val chromeBackdrop = backgroundBackdrop
    var deleteCandidate by remember { mutableStateOf<ScheduleProfileEntity?>(null) }
    var renameCandidate by remember { mutableStateOf<ScheduleProfileEntity?>(null) }
    var showShareOptions by remember { mutableStateOf(false) }
    var deleteReveal by remember { mutableFloatStateOf(0f) }
    var selectedProfileId by remember { mutableIntStateOf(profiles[activeIndex].id) }
    var pendingActivationId by remember { mutableStateOf<Int?>(null) }
    var initialActiveCentered by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activeProfileId = profiles.getOrNull(activeIndex)?.id ?: profiles.first().id
    var lastCenteredActiveProfileId by remember { mutableIntStateOf(activeProfileId) }
    val configsBySchedule = remember(state.allConfigs) {
        state.allConfigs.associateBy { it.id }
    }
    val coursesBySchedule = remember(state.allCourses) {
        state.allCourses.groupBy { it.scheduleId }
    }
    val periodsBySchedule = remember(state.allPeriods) {
        state.allPeriods.groupBy { it.scheduleId }
    }

    val currentPageIndex by remember(profiles.size, activeIndex) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
            layout.visibleItemsInfo.minByOrNull { item ->
                abs(item.offset + item.size / 2f - center)
            }?.index?.coerceIn(0, profiles.lastIndex)
                ?: activeIndex.coerceIn(0, profiles.lastIndex)
        }
    }
    val selectedIndex = profiles.indexOfFirst { it.id == selectedProfileId }
        .takeIf { it >= 0 }
        ?: activeIndex
    val centeredProfile = profiles.getOrNull(selectedIndex) ?: profiles.first()
    val centeredConfig = configsBySchedule[centeredProfile.id]
        ?: if (centeredProfile.isActive) state.config else defaultConfig(centeredProfile.id)
    val centeredCourses = coursesBySchedule[centeredProfile.id].orEmpty()
    val centeredPeriods = periodsBySchedule[centeredProfile.id].orEmpty().ifEmpty {
        if (centeredProfile.isActive) state.periods else defaultPeriods(centeredProfile.id)
    }

    LaunchedEffect(profiles.size, activeProfileId) {
        val pendingId = pendingActivationId
        if (pendingId != null && pendingId != activeProfileId) {
            return@LaunchedEffect
        }
        if (pendingId == activeProfileId) {
            pendingActivationId = null
        }
        val shouldCenterActive = !initialActiveCentered ||
            pendingId == activeProfileId ||
            (selectedProfileId == lastCenteredActiveProfileId && activeProfileId != lastCenteredActiveProfileId)
        if (shouldCenterActive || profiles.none { it.id == selectedProfileId }) {
            selectedProfileId = activeProfileId
        }
        if (shouldCenterActive || (!listState.isScrollInProgress && selectedProfileId == activeProfileId)) {
            listState.animateScrollToItem(activeIndex)
        }
        if (shouldCenterActive) {
            lastCenteredActiveProfileId = activeProfileId
        }
        initialActiveCentered = true
    }
    LaunchedEffect(listState.isScrollInProgress, currentPageIndex, profiles.size) {
        if (!listState.isScrollInProgress) {
            profiles.getOrNull(currentPageIndex)?.let { profile ->
                if (profile.id != selectedProfileId) {
                    selectedProfileId = profile.id
                }
            }
        }
    }
    LaunchedEffect(centeredProfile.id) {
        deleteReveal = 0f
    }
    BackHandler(enabled = deleteReveal > 0f) {
        deleteReveal = 0f
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .glassBackdropProducer(sceneBackdrop)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .glassBackdropProducer(backgroundBackdrop)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(92.dp)
                .align(Alignment.TopCenter),
            contentAlignment = Alignment.Center
        ) {
            LiquidButton(
                onClick = onBack,
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .width(86.dp),
                height = 40.dp,
                blurRadius = 10.dp,
                lensHeight = 26.dp,
                lensAmount = 34.dp,
                surfaceColor = Color.Black.copy(alpha = 0.30f),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text("取消", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(
                centeredProfile.name,
                modifier = Modifier
                    .padding(horizontal = 112.dp)
                    .clip(RoundedRectangle(18.dp))
                    .clickable { renameCandidate = centeredProfile },
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            LiquidButton(
                onClick = {
                    pendingActivationId = centeredProfile.id
                    onSelect(centeredProfile.id)
                },
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp)
                    .width(86.dp),
                height = 40.dp,
                blurRadius = 10.dp,
                lensHeight = 26.dp,
                lensAmount = 34.dp,
                surfaceColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                tint = MaterialTheme.colorScheme.primary,
                nativePrimaryColor = MaterialTheme.colorScheme.primary,
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text("设为", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 118.dp, bottom = 138.dp)
        ) {
            val availableHeight = maxHeight.coerceAtLeast(320.dp)
            val targetWidth = maxWidth * 0.72f
            val ratioLimitedWidth = availableHeight * (9f / 19.6f)
            val cardWidth = minOf(targetWidth, ratioLimitedWidth).coerceAtLeast(220.dp)
            val cardHeight = cardWidth * (19.6f / 9f)
            val sidePadding = ((maxWidth - cardWidth) / 2).coerceAtLeast(24.dp)
            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = sidePadding),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                itemsIndexed(
                    items = profiles,
                    key = { _, profile -> profile.id },
                    contentType = { _, _ -> "schedule-card" }
                ) { index, profile ->
                    val isCentered = profile.id == selectedProfileId
                    val config = configsBySchedule[profile.id]
                        ?: if (profile.isActive) state.config else defaultConfig(profile.id)
                    val courses = coursesBySchedule[profile.id].orEmpty()
                    val periods = periodsBySchedule[profile.id].orEmpty().ifEmpty {
                        if (profile.isActive) state.periods else defaultPeriods(profile.id)
                    }
                    ScheduleCarouselCard(
                        profile = profile,
                        config = config,
                        courses = courses,
                        periods = periods,
                        backdrop = backgroundBackdrop,
                        snapshot = if (profile.isActive) activeSnapshot else null,
                        selected = profile.isActive,
                        isCentered = isCentered,
                        deleteReveal = if (isCentered) deleteReveal else 0f,
                        modifier = Modifier
                            .width(cardWidth)
                            .height(cardHeight)
                            .zIndex(if (isCentered) 1f else 0f)
                            .graphicsLayer {
                                scaleX = 1f
                                scaleY = 1f
                                this.alpha = 1f
                            },
                        onTap = {
                            if (isCentered) {
                                pendingActivationId = profile.id
                                onSelect(profile.id)
                            } else {
                                selectedProfileId = profile.id
                                scope.launch { listState.animateScrollToItem(index) }
                            }
                        },
                        onLongPress = {
                            if (isCentered) deleteReveal = 1f
                        },
                        onDeleteReveal = { reveal ->
                            if (isCentered) deleteReveal = reveal
                        },
                        onDeleteClick = { deleteCandidate = centeredProfile }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 108.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SleepDownPageIndicator(
                pageCount = profiles.size,
                backdrop = chromeBackdrop,
                position = {
                    val info = listState.layoutInfo
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val item = info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - center) }
                    item?.let { it.index + (center - it.offset - it.size / 2f) / it.size.coerceAtLeast(1) } ?: 0f
                },
                selectedPage = { profiles.indexOfFirst { it.id == selectedProfileId }.coerceAtLeast(0) },
                onSelect = { index ->
                    selectedProfileId = profiles[index].id
                    scope.launch { listState.animateScrollToItem(index) }
                }
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 26.dp)
        ) {
            val compact = maxWidth < 360.dp
            val customizeWidth = if (compact) 160.dp else 176.dp
            val buttonSize = if (compact) 48.dp else 52.dp
            val plusOffset = customizeWidth / 2 + if (compact) 52.dp else 58.dp
            LiquidButton(
                onClick = { showShareOptions = true },
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = -plusOffset)
                    .size(buttonSize),
                height = buttonSize,
                tint = Color(0xFF34C759),
                surfaceColor = Color(0xFF34C759).copy(alpha = 0.22f),
                blurRadius = 10.dp,
                lensHeight = 30.dp,
                lensAmount = 44.dp,
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share_schedule),
                    contentDescription = "分享课表",
                    modifier = Modifier.size(22.dp),
                    tint = Color.White
                )
            }
            LiquidButton(
                onClick = { onCustomize(centeredProfile.id) },
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(customizeWidth)
                    .height(if (compact) 50.dp else 54.dp),
                height = if (compact) 50.dp else 54.dp,
                blurRadius = 10.dp,
                lensHeight = 28.dp,
                lensAmount = 40.dp,
                surfaceColor = Color.Black.copy(alpha = 0.30f),
                contentPadding = PaddingValues(horizontal = 24.dp)
            ) {
                Text("课表设置", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            LiquidButton(
                onClick = onCreate,
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = plusOffset)
                    .size(buttonSize),
                height = buttonSize,
                tint = MaterialTheme.colorScheme.primary,
                nativePrimaryColor = MaterialTheme.colorScheme.primary,
                surfaceColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                blurRadius = 10.dp,
                lensHeight = 30.dp,
                lensAmount = 44.dp,
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add_course),
                    contentDescription = "新建课表",
                    modifier = Modifier.size(24.dp),
                    tint = Color.White
                )
            }
        }
    }

    deleteCandidate?.let { profile ->
        LiquidAlertDialog(
            title = "删除课表",
            message = "确定要删除「${profile.name}」吗？该课表内的课程会一起删除。",
            actions = listOf(
                LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) { deleteCandidate = null },
                LiquidAlertAction("删除", LiquidAlertActionStyle.Destructive) {
                    onDelete(profile.id)
                    deleteCandidate = null
                    deleteReveal = 0f
                }
            ),
            config = settingsVisualConfig(state.config),
            onDismissRequest = { deleteCandidate = null }
        )
    }

    renameCandidate?.let { profile ->
        ScheduleRenameDialog(
            profile = profile,
            backdrop = sceneBackdrop,
            config = settingsVisualConfig(state.config),
            onCancel = { renameCandidate = null },
            onSave = { name ->
                onRename(profile.id, name)
                renameCandidate = null
            }
        )
    }

    val shareConfig = settingsVisualConfig(state.config)
    fun share(type: ScheduleShareType) {
        showShareOptions = false
        val source = ScheduleShareSource(centeredProfile.name, centeredConfig, centeredPeriods,
            centeredCourses, state.timetableCatalog)
        scope.launch { source.share(context, type) }
    }
    SleepDownPickerDialog(
        show = showShareOptions,
        title = "分享课表",
        onDismissRequest = { showShareOptions = false },
        config = shareConfig,
        contentPadding = com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding,
        scrollableContent = true,
        contentSpacing = 12.dp) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickSheetLiquidAction(
                label = "分享短口令",
                enabled = true,
                backdrop = sceneBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                primary = true,
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                share(ScheduleShareType.SHORT_CODE)
            }
            QuickSheetLiquidAction(
                label = "分享 JSON 文件",
                enabled = true,
                backdrop = sceneBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                share(ScheduleShareType.JSON)
            }
            QuickSheetLiquidAction(
                label = "分享 ICS 文件",
                enabled = true,
                backdrop = sceneBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                share(ScheduleShareType.ICS)
            }
            QuickSheetLiquidAction(
                label = "取消",
                enabled = true,
                backdrop = sceneBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                showShareOptions = false
            }
        }
    }
}

@Composable
fun ScheduleRenameDialog(
    profile: ScheduleProfileEntity,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onCancel: () -> Unit,
    onSave: (String) -> Unit
) {
    com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlNameDialog(
        "重命名课表", profile.name, appUsesDarkTheme(config), 24, onCancel,
        { onSave(it.ifBlank { "未命名课表" }) }, {}
    )
}
