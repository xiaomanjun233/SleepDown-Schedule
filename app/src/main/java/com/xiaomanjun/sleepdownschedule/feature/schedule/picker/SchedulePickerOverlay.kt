package com.xiaomanjun.sleepdownschedule.feature.schedule.picker
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleShareScope
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleShareType
import com.xiaomanjun.sleepdownschedule.feature.schedule.summarizeScheduleShare
import com.xiaomanjun.sleepdownschedule.feature.schedule.manager.*
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.QuickSheetLiquidAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Stable
internal class SchedulePickerRenameSession {
    var scheduleId by mutableStateOf<Int?>(null)
        private set
    var draft by mutableStateOf("")
        private set

    val active: Boolean
        get() = scheduleId != null

    fun start(profile: ScheduleProfileEntity) {
        scheduleId = profile.id
        draft = profile.name
    }

    fun updateDraft(input: String) {
        draft = input.take(30)
    }

    fun cancel() {
        scheduleId = null
        draft = ""
    }

    fun commit(onRename: (Int, String) -> Unit) {
        val id = scheduleId ?: return
        val name = draft.trim()
        if (name.isNotEmpty()) onRename(id, name)
        cancel()
    }
}

/** Unified dismissal order shared by the visible Cancel action and system Back inside the picker. */
internal fun handleSchedulePickerDismiss(
    interactionsLocked: Boolean,
    hasDeleteConfirmDialog: Boolean,
    hasShareOptionsDialog: Boolean,
    renameSession: SchedulePickerRenameSession,
    pickerState: SchedulePickerState,
    onDismissDeleteDialog: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onHideKeyboard: () -> Unit,
    onExitManager: () -> Unit,
) {
    if (interactionsLocked && !pickerState.entering) return
    when {
        hasDeleteConfirmDialog -> onDismissDeleteDialog()
        hasShareOptionsDialog -> onDismissShareDialog()
        renameSession.active -> {
            renameSession.cancel()
            onHideKeyboard()
        }
        pickerState.clearDeleteReveal() -> Unit
        else -> onExitManager()
    }
}

/** One state machine owns every gesture lock and transition in the picker chain. */

@Composable
fun SchedulePickerOverlay(
    pickerState: SchedulePickerState,
    allState: AppState,
    backdrop: Backdrop?,
    onPageSelected: (Int) -> Unit,
    onApply: (Int) -> Unit,
    onClose: () -> Unit,
    onBack: (Int) -> Unit,
    onCreate: () -> Unit,
    onShare: (Int, ScheduleShareType, ScheduleShareScope) -> Unit,
    onCustomize: (Int) -> Unit,
    onRename: (Int, String) -> Unit,
    onDeleteRequest: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dialogBackdrop: Backdrop? = backdrop,
    contentStartInset: Dp = 0.dp,
    contentEndInset: Dp = 0.dp,
    contentTopInset: Dp = 0.dp,
    preparePreviews: suspend (List<Int>) -> Unit = {},
    preloadDiskPreviews: suspend (List<Int>) -> Unit = {}
) {
    val strings = LocalContext.current.resources
    if (!pickerState.overlayVisible) return

    val orderedProfiles = pickerState.orderIds.mapNotNull { id -> allState.schedules.firstOrNull { it.id == id } }
    val selectedId = pickerState.selectedScheduleId ?: orderedProfiles.firstOrNull()?.id
    val renameSession = remember { SchedulePickerRenameSession() }
    var deleteConfirmTarget by remember { mutableStateOf<ScheduleProfileEntity?>(null) }
    var shareTarget by remember { mutableStateOf<Int?>(null) }
    val showShareOptions = shareTarget != null
    val softwareKeyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(pickerState.phase) {
        if (pickerState.phase !is CustomizeUiState.Picker && renameSession.active) {
            renameSession.cancel()
            softwareKeyboardController?.hide()
        }
    }

    val dismissAction: (() -> Unit) -> Unit = { onExitManager ->
        handleSchedulePickerDismiss(
            interactionsLocked = pickerState.interactionsLocked,
            hasDeleteConfirmDialog = deleteConfirmTarget != null,
            hasShareOptionsDialog = showShareOptions,
            renameSession = renameSession,
            pickerState = pickerState,
            onDismissDeleteDialog = { deleteConfirmTarget = null },
            onDismissShareDialog = { shareTarget = null },
            onHideKeyboard = { softwareKeyboardController?.hide() },
            onExitManager = onExitManager,
        )
    }
    val latestSystemBackAction by rememberUpdatedState(newValue = {
        val currentId = selectedId
        dismissAction {
            if (currentId != null) onBack(currentId) else onClose()
        }
    })
    // Register before the unpopulated-selection early return and before action dialogs so
    // CapturingSnapshots intercepts system Back, an open dialog still wins first, and Cancel
    // shares the exact same priority order.
    BackHandler(enabled = pickerState.overlayVisible) {
        latestSystemBackAction()
    }

    if (selectedId == null) return
    val initialPage = orderedProfiles.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { orderedProfiles.size }
    val visualProfile = orderedProfiles.getOrNull(pagerState.currentPage)
        ?: orderedProfiles.firstOrNull { it.id == selectedId }
    val managerBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.PickerScene,
        providerId = "schedule-picker-manager"
    )
    val scope = rememberCoroutineScope()
    var targetCardBounds by remember { mutableStateOf<Rect?>(null) }
    // 凝光 only: the centred card lights the button row below it, mirroring the ColorOS
    // personalisation page. The visible light is the card's own snapshot bitmap.
    val cardGlowEnabled = rememberScheduleManagerGlowEnabled()
    var pickerOrigin by remember { mutableStateOf(Offset.Zero) }
    var lightReceiverBounds by remember { mutableStateOf(Rect.Zero) }
    // The light switches on after a card settles and drops out before the next one arrives, which
    // is also what keeps it from lingering while the stack is swiped.
    val renameFocusRequester = remember { FocusRequester() }
    val renameEditing = renameSession.active
    val phaseInputEnabled = !pickerState.interactionsLocked
    val pagerInputEnabled = phaseInputEnabled && pickerState.deletingScheduleId == null && !renameEditing
    val selectedSchedule = remember(allState, selectedId) { allState.forSchedule(selectedId) }
    val actionsEnabled = pagerInputEnabled && selectedSchedule != null && !pagerState.isScrollInProgress &&
        pickerState.snapshots[selectedId] != null &&
        orderedProfiles.getOrNull(pagerState.settledPage)?.id == selectedId &&
        visualProfile?.id == selectedId
    val glowSettled = cardGlowEnabled && actionsEnabled
    val glowAnimation = rememberCardLightAnimation(glowSettled, selectedId)
    LaunchedEffect(renameSession.scheduleId) {
        if (renameSession.active) {
            withFrameNanos { }
            withFrameNanos { }
            renameFocusRequester.requestFocus()
            softwareKeyboardController?.show()
        }
    }

    SchedulePickerPagerSync(
        pagerState = pagerState,
        orderedProfiles = orderedProfiles,
        selectedId = selectedId,
        pagerInputEnabled = pagerInputEnabled,
        onPageSelected = onPageSelected,
    )

    // Warm disk hits immediately on enter and during scrolling (pure IO, never touches Home),
    // and capture uncached off-center cards in distance order whenever the pager settles.
    val profileIds = orderedProfiles.map { it.id }
    val latestPreparePreviews by rememberUpdatedState(preparePreviews)
    val latestPreloadDiskPreviews by rememberUpdatedState(preloadDiskPreviews)
    val preloadEnabled = pickerState.entering || pickerState.phase is CustomizeUiState.Picker
    LaunchedEffect(pagerState, preloadEnabled, profileIds, allState.loaded) {
        if (profileIds.isEmpty() || !preloadEnabled || !allState.loaded) return@LaunchedEffect
        snapshotFlow {
            val center = pagerState.currentPage.coerceIn(0, (profileIds.lastIndex).coerceAtLeast(0))
            prioritizedPreviewIds(
                profileIds = profileIds,
                centerIndex = center,
                visibleIndices = pagerState.layoutInfo.visiblePagesInfo.map { it.index }
            )
        }.collectLatest { ids -> if (ids.isNotEmpty()) latestPreloadDiskPreviews(ids) }
    }
    LaunchedEffect(pagerState, pickerState.phase, selectedId, profileIds) {
        if (profileIds.isEmpty() || pickerState.phase !is CustomizeUiState.Picker) return@LaunchedEffect
        snapshotFlow {
            val center = pagerState.settledPage
            if (pagerState.isScrollInProgress || profileIds.getOrNull(center) != selectedId) emptyList()
            else prioritizedPreviewIds(
                profileIds = profileIds,
                centerIndex = center,
                visibleIndices = pagerState.layoutInfo.visiblePagesInfo.map { it.index }
            )
        }.collectLatest { ids -> if (ids.isNotEmpty()) latestPreparePreviews(ids) }
    }

    // Keep the picker in the Activity's root composition. A platform Popup is a separate window:
    // the quick sheet was consequently inserted below it, became invisible, and still consumed
    // every touch. Keeping both overlays in one root also makes the sheet backdrop sample the
    // complete picker without crossing a window boundary.
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { pickerOrigin = it.localToRoot(Offset.Zero) }
            .zIndex(100f)
    ) {
        val density = LocalDensity.current
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val landscape = screenWidth > screenHeight
        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
        val rightPanelWidth = (screenWidth - contentStartInset - contentEndInset - 24.dp).coerceAtLeast(1.dp)
        val pagerWidth = if (landscape) rightPanelWidth else screenWidth
        val availableCardHeight = if (landscape) {
            (screenHeight - contentTopInset - safeInsets.calculateTopPadding() - safeInsets.calculateBottomPadding() - 176.dp)
                .coerceAtLeast(1.dp)
        } else (screenHeight - 256.dp).coerceAtLeast(320.dp)
        // Landscape snapshots include both current viewport captures and persisted portrait
        // previews. Card geometry belongs to this viewport, never to the selected bitmap.
        val snapshotAspect = if (landscape) {
            (screenWidth - contentStartInset - contentEndInset).value /
                (screenHeight - contentTopInset).value.coerceAtLeast(1f)
        } else pickerState.currentSnapshot
            ?.takeIf { it.width > 0 && it.height > 0 }
            ?.let { it.width.toFloat() / it.height.toFloat() }
            ?: (screenWidth.value / screenHeight.value)
        val cardWidth = if (landscape) minOf(pagerWidth * 0.72f, availableCardHeight * snapshotAspect)
            else minOf(screenWidth * 0.72f, availableCardHeight * snapshotAspect).coerceAtLeast(220.dp)
        val cardHeight = cardWidth / snapshotAspect
        val cardWidthFraction = cardWidth.value / pagerWidth.value
        val progress = pickerState.enterProgress.value.coerceIn(0f, 1f)
        val chrome = pickerState.chromeProgress.value.coerceIn(0f, 1f)
        val pageSpacing = if (landscape) -cardWidth * 0.64f
            else (-140 + 130 * pickerState.pageSpacingProgress.value).dp

        val isExiting = pickerState.phase is CustomizeUiState.Applying ||
            pickerState.phase is CustomizeUiState.ExitingPicker
        val backdropAlpha = if (isExiting) {
            // Keep the real home completely covered until the Morph nearly fills the window.
            (progress * 4f).coerceIn(0f, 1f)
        } else {
            progress
        }
        Box(
            Modifier
                .fillMaxSize()
                .glassBackdropProducer(managerBackdrop)
                .background(Color.Black.copy(alpha = backdropAlpha))
                .pointerInput(phaseInputEnabled, pickerState.deletingScheduleId) {
                    detectTapGestures(onTap = {
                        if (pickerState.phase is CustomizeUiState.Picker) {
                            pickerState.clearDeleteReveal()
                        }
                    })
                }
        ) {
            // 黑底和投光组成同一个下层源，按钮与卡片留在源外，避免空源及自采样。
            // Use the whole viewport so the native light can reach the controls below the pager.
            if (cardGlowEnabled) {
                ScheduleCardGlow(
                    bitmap = pickerState.currentSnapshot,
                    cardBounds = {
                        (targetCardBounds ?: Rect.Zero).translate(-pickerOrigin.x, -pickerOrigin.y)
                    },
                    strength = { glowAnimation.opacity.value * pickerState.chromeProgress.value },
                    revealProgress = { glowAnimation.reveal.value },
                    receiverBounds = { lightReceiverBounds.translate(-pickerOrigin.x, -pickerOrigin.y) },
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(top = if (landscape) contentTopInset else 0.dp)
                .then(if (landscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                    else Modifier.statusBarsPadding().navigationBarsPadding())
                .graphicsLayer {
                    alpha = chrome
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier
                    .then(if (landscape) Modifier.align(Alignment.End)
                        .padding(end = contentEndInset + 12.dp).width(rightPanelWidth) else Modifier)
                    .padding(horizontal = 18.dp).height(if (landscape) 52.dp else 92.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PickerHeaderButton(strings.getString(R.string.action_cancel), phaseInputEnabled || pickerState.entering, managerBackdrop) {
                    dismissAction(onClose)
                }
                if (renameEditing) {
                    BasicTextField(
                        value = renameSession.draft,
                        onValueChange = renameSession::updateDraft,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { renameSession.commit(onRename) }),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(renameFocusRequester)
                    )
                } else {
                    Text(
                        text = visualProfile?.name.orEmpty(),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).clickable(enabled = actionsEnabled) {
                            visualProfile?.let(renameSession::start)
                        }
                    )
                }
                PickerHeaderButton(
                    label = if (renameEditing) strings.getString(R.string.action_done) else strings.getString(R.string.home_apply),
                    enabled = if (renameEditing) phaseInputEnabled else actionsEnabled,
                    backdrop = managerBackdrop,
                    primary = true
                ) { if (renameEditing) renameSession.commit(onRename) else onApply(selectedId) }
            }

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) pager@{
                // Prepare the controls and disk previews while Home is being captured.
                // The pager only needs layout for the first frame of the morph.
                if (pickerState.phase is CustomizeUiState.CapturingSnapshots) return@pager
                // The centered card stays in the right pane, while the pager's viewport spans
                // the whole window so preceding cards can pass behind the floating sidebar.
                val endPadding = if (landscape) (rightPanelWidth - cardWidth) / 2 + contentEndInset + 12.dp
                    else (maxWidth - cardWidth) / 2
                val startPadding = (maxWidth - cardWidth - endPadding).coerceAtLeast(0.dp)
                val behindSidebarPages = if (landscape) {
                    ceil(startPadding.value / (cardWidth + pageSpacing).value.coerceAtLeast(1f)).toInt()
                        .coerceAtMost(orderedProfiles.lastIndex.coerceAtLeast(0))
                } else 1
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    pageSize = PageSize.Fixed(cardWidth),
                    pageSpacing = pageSpacing,
                    contentPadding = PaddingValues(start = startPadding, end = endPadding),
                    beyondViewportPageCount = behindSidebarPages,
                    userScrollEnabled = pagerInputEnabled,
                    // The Room list and our in-memory order can publish on adjacent frames
                    // while a newly-created profile is inserted. Never index the captured list
                    // blindly from Pager's key lookup during that one-frame size transition.
                    key = { page -> orderedProfiles.getOrNull(page)?.id ?: (Int.MIN_VALUE + page) }
                ) { page ->
                    val relativePosition = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                    val pageOffset = abs(relativePosition).coerceAtMost(1.6f)
                    val targetScale = if (landscape) (1f - pageOffset * 0.12f).coerceAtLeast(0.78f)
                        else (1f - pageOffset * 0.35f).coerceAtLeast(0.45f)
                    val stackDepth = (1f - pageOffset).coerceIn(0f, 1f)
                    val lowerLayerAmount = pageOffset.coerceIn(0f, 1f)
                    val pivotX = if (landscape) 0.5f
                        else (0.5f - relativePosition / cardWidthFraction).coerceIn(-0.8f, 1.8f)
                    val profile = orderedProfiles.getOrNull(page)
                    val deleting = profile?.id == pickerState.deletingScheduleId
                    Box(
                        Modifier
                            .width(cardWidth)
                            .height(cardHeight)
                            .then(
                                if (profile?.id == selectedId) {
                                    Modifier.onGloballyPositioned { targetCardBounds = it.boundsInRoot() }
                                } else {
                                    Modifier
                                }
                            )
                            .zIndex(10f - pageOffset)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(pivotX, 0.5f)
                                val deletionScale = if (deleting) pickerState.deleteScale else 1f
                                scaleX = targetScale * deletionScale
                                scaleY = targetScale * deletionScale
                                alpha = (if (deleting) pickerState.deleteAlpha else 1f) *
                                    (1f - 0.06f * lowerLayerAmount)
                                shape = RoundedRectangle(34.dp)
                                clip = false
                                shadowElevation = with(density) { (6.dp + 18.dp * stackDepth).toPx() }
                                ambientShadowColor = Color.Black.copy(alpha = 0.18f + 0.10f * stackDepth)
                                spotShadowColor = Color.Black.copy(alpha = 0.24f + 0.12f * stackDepth)
                            }
                    ) {
                        val cardState = if (profile?.id == selectedId) selectedSchedule else {
                            remember(allState, profile?.id) { profile?.let { allState.forSchedule(it.id) } }
                        }
                        if (profile != null && cardState != null) {
                            val snapshot = pickerState.snapshots[profile.id]
                            // Keep the card node stable while a newly captured bitmap replaces
                            // its fallback. Crossfading the whole card duplicated the expensive
                            // glass/card tree for several frames and produced a visible flash.
                            ScheduleCarouselCard(
                                profile = profile,
                                backdrop = managerBackdrop,
                                snapshot = snapshot,
                                // Only the selected card owns a loader. Stacked neighbours
                                // otherwise expose a second moving ring along the card edge.
                                showLoading = snapshot == null &&
                                    (profile.id == selectedId || page == pagerState.currentPage),
                                previewUnavailable = profile.id in pickerState.unavailablePreviews,
                                lowerLayerAmount = lowerLayerAmount,
                                isCentered = page == pagerState.currentPage && actionsEnabled,
                                canDelete = orderedProfiles.size > 1,
                                interactive = actionsEnabled,
                                deleteReveal = if (profile.id == pickerState.deletingScheduleId) pickerState.deleteReveal else 0f,
                                modifier = Modifier.fillMaxSize(),
                                onTap = {
                                    if (actionsEnabled) {
                                        if (page == pagerState.currentPage && profile.id == selectedId) {
                                            onApply(profile.id)
                                        } else {
                                            scope.launch {
                                                pagerState.animateScrollToPage(
                                                    page,
                                                    animationSpec = tween(
                                                        durationMillis = 520,
                                                        easing = CubicBezierEasing(0.2f, 0.72f, 0.2f, 1f)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                },
                                onLongPress = {
                                    if (actionsEnabled && orderedProfiles.size > 1) {
                                        pickerState.startDeleteReveal(profile.id)
                                    }
                                },
                                onDeleteClick = { deleteConfirmTarget = profile }
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = profile.id == selectedId && snapshot != null && pickerState.preparingExit,
                                enter = androidx.compose.animation.fadeIn(tween(120)),
                                exit = androidx.compose.animation.fadeOut(tween(100)),
                                modifier = Modifier.align(Alignment.Center).zIndex(30f)
                            ) {
                                Box(
                                    Modifier
                                        .size(54.dp)
                                        .clip(Capsule())
                                        .background(Color.Black.copy(alpha = 0.38f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                    )
                                }
                            }
                        } else if (profile != null) {
                            Text(strings.getString(R.string.home_data_not_ready), color = Color.White, modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }

            }

            Column(
                Modifier
                    .then(if (landscape) Modifier.align(Alignment.End)
                        .padding(end = contentEndInset + 12.dp).width(rightPanelWidth) else Modifier)
                    .fillMaxWidth().height(if (landscape) 108.dp else 138.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(38.dp).offset(y = 7.dp), contentAlignment = Alignment.Center) {
                    SleepDownPagerIndicator(pagerState, orderedProfiles.size, enabled = pagerInputEnabled,
                        backdrop = managerBackdrop)
                }
                val actionInset = if (pagerWidth < 360.dp) 12.dp else 24.dp
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = actionInset)
                    .onGloballyPositioned { lightReceiverBounds = it.boundsInRoot() }, contentAlignment = Alignment.Center) {
                    val compact = maxWidth < 360.dp
                    val customizeWidth = if (compact) 160.dp else 176.dp
                    val buttonSize = if (compact) 48.dp else 52.dp
                    // Keep the original centers when they fit. On narrower windows compress
                    // the two gaps first, then let only the middle label give up width.
                    val preferredGap = if (compact) 28.dp else 32.dp
                    val gap = ((maxWidth - customizeWidth) / 2 - buttonSize).coerceIn(8.dp, preferredGap)
                    Row(
                        Modifier.width(customizeWidth + (buttonSize + gap) * 2),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PickerIconLiquidButton(
                            icon = R.drawable.ic_share_schedule,
                            description = strings.getString(R.string.home_share),
                            enabled = actionsEnabled,
                            backdrop = managerBackdrop,
                            tint = Color(0xFF34C759),
                            modifier = Modifier.size(buttonSize)
                        ) { shareTarget = selectedId }
                        PickerTextButton(
                            strings.getString(R.string.settings_schedule),
                            actionsEnabled,
                            managerBackdrop,
                            modifier = Modifier.weight(1f)
                        ) {
                            onCustomize(selectedId)
                        }
                        PickerIconLiquidButton(
                            icon = R.drawable.ic_add_course,
                            description = strings.getString(R.string.home_new),
                            enabled = actionsEnabled,
                            backdrop = managerBackdrop,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(buttonSize)
                        ) { onCreate() }
                    }
                }
            }
        }

        // The morph and the pager share the measured destination rectangle. The pager card
        // stays at its final geometry underneath; only this bitmap owns enter/exit geometry.
        val morphVisible = pickerState.phase is CustomizeUiState.EnteringPicker ||
            (!pickerState.preparingExit && (
                pickerState.phase is CustomizeUiState.Applying ||
                    pickerState.phase is CustomizeUiState.ExitingPicker
                ))
        if (morphVisible) {
            pickerState.currentSnapshot?.let { bitmap ->
                val bounds = targetCardBounds
                val targetWidth = bounds?.let { with(density) { it.width.toDp() } } ?: cardWidth
                val targetHeight = bounds?.let { with(density) { it.height.toDp() } } ?: cardHeight
                val targetOffsetX = bounds?.let {
                    with(density) { (it.center.x - constraints.maxWidth / 2f).toDp() }
                } ?: 0.dp
                val targetOffsetY = bounds?.let {
                    with(density) { (it.center.y - constraints.maxHeight / 2f).toDp() }
                } ?: (-13).dp
                val sourceWidth = if (landscape) screenWidth - contentStartInset - contentEndInset else screenWidth
                val sourceHeight = if (landscape) screenHeight - contentTopInset else screenHeight
                val sourceOffsetX = if (landscape) (contentStartInset - contentEndInset) / 2 else 0.dp
                val sourceOffsetY = if (landscape) contentTopInset / 2 else 0.dp
                val animatedWidth = sourceWidth + (targetWidth - sourceWidth) * progress
                val animatedHeight = sourceHeight + (targetHeight - sourceHeight) * progress
                val morphModifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = sourceOffsetX + (targetOffsetX - sourceOffsetX) * progress,
                        y = sourceOffsetY + (targetOffsetY - sourceOffsetY) * progress)
                    .width(animatedWidth)
                    .height(animatedHeight)
                    .graphicsLayer {
                        shape = RoundedRectangle(34.dp * pickerState.cornerProgress.value)
                        clip = true
                    }
                    .zIndex(50f)
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = morphModifier.graphicsLayer {
                        val targetBlend = if (pickerState.transitionFromSnapshot != null && isExiting) {
                            ((0.82f - progress) / 0.52f).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        alpha = (1f - targetBlend) * (1f - pickerState.realHomeRevealProgress.value)
                    }
                )
                pickerState.transitionFromSnapshot?.let { targetBitmap ->
                    val targetBlend = if (isExiting) {
                        ((0.82f - progress) / 0.52f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    if (targetBlend > 0f) {
                        Image(
                            bitmap = targetBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = morphModifier.graphicsLayer {
                                alpha = targetBlend * (1f - pickerState.realHomeRevealProgress.value)
                            }
                        )
                    }
                }
            }
        }

    }

    SchedulePickerActionDialogs(
        deleteConfirmTarget = deleteConfirmTarget,
        showShareOptions = showShareOptions,
        selectedId = shareTarget ?: selectedId,
        allConfigs = allState.allConfigs,
        allCourses = allState.allCourses,
        dialogBackdrop = dialogBackdrop,
        onDismissDelete = { deleteConfirmTarget = null },
        onConfirmDelete = { profileId ->
            deleteConfirmTarget = null
            onDeleteRequest(profileId)
        },
        onDismissShare = { shareTarget = null },
        onSelectShare = { shareType, scope ->
            val target = shareTarget
            shareTarget = null
            if (target != null) onShare(target, shareType, scope)
        },
    )
}

private fun prioritizedPreviewIds(
    profileIds: List<Int>,
    centerIndex: Int,
    visibleIndices: List<Int>
): List<Int> {
    if (profileIds.isEmpty() || centerIndex !in profileIds.indices) return emptyList()
    return buildList(profileIds.size) {
        add(profileIds[centerIndex])
        for (distance in 1..profileIds.lastIndex) {
            profileIds.getOrNull(centerIndex + distance)?.let(::add)
            profileIds.getOrNull(centerIndex - distance)?.let(::add)
        }
        visibleIndices.forEach { index ->
            profileIds.getOrNull(index)?.let(::add)
        }
    }.distinct()
}

@Composable
private fun SchedulePickerPagerSync(
    pagerState: androidx.compose.foundation.pager.PagerState,
    orderedProfiles: List<ScheduleProfileEntity>,
    selectedId: Int,
    pagerInputEnabled: Boolean,
    onPageSelected: (Int) -> Unit,
) {
    val ids = orderedProfiles.map { it.id }
    val latestSelection by rememberUpdatedState(onPageSelected)
    LaunchedEffect(pagerState, selectedId, ids, pagerInputEnabled) {
        // Programmatic selection (creation or deletion) wins over the previous page index.
        val target = ids.indexOf(selectedId)
        if (target < 0) return@LaunchedEffect
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        if (!pagerInputEnabled) return@LaunchedEffect
        // Both gestures and side-card taps publish the page that actually settled, even
        // when a user interrupts the animation and returns to the starting card.
        snapshotFlow { if (pagerState.isScrollInProgress) null else pagerState.settledPage }
            .collect { page ->
                val id = page?.let(ids::getOrNull)
                if (id != null && id != selectedId) latestSelection(id)
            }
    }
}

@Composable
private fun SchedulePickerActionDialogs(
    deleteConfirmTarget: ScheduleProfileEntity?,
    showShareOptions: Boolean,
    selectedId: Int,
    allConfigs: List<ScheduleConfigEntity>,
    allCourses: List<CourseEntity>,
    dialogBackdrop: Backdrop?,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (Int) -> Unit,
    onDismissShare: () -> Unit,
    onSelectShare: (ScheduleShareType, ScheduleShareScope) -> Unit,
) {
    val strings = LocalContext.current.resources
    deleteConfirmTarget?.let { profile ->
        LiquidAlertDialog(
            title = strings.getString(R.string.home_delete_schedule),
            message = strings.getString(R.string.home_confirm_delete, profile.name),
            actions = listOf(
                LiquidAlertAction(strings.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel, onClick = onDismissDelete),
                LiquidAlertAction(strings.getString(R.string.home_delete), LiquidAlertActionStyle.Destructive) {
                    onConfirmDelete(profile.id)
                }
            ),
            config = allConfigs.firstOrNull { it.id == profile.id } ?: defaultConfig(profile.id),
            onDismissRequest = onDismissDelete
        )
    }
    val shareConfig = allConfigs.firstOrNull { it.id == selectedId } ?: defaultConfig(selectedId)
    val shareSummary = remember(allCourses, selectedId) {
        summarizeScheduleShare(allCourses.filter { it.scheduleId == selectedId })
    }
    var shareScope by remember(selectedId, showShareOptions) { mutableStateOf(ScheduleShareScope()) }
    val includedItems = shareSummary.includedItemCount(shareScope)
    val canShare = includedItems > 0 || (shareSummary.examCount == 0 && shareSummary.todoCount == 0)
    val availableNotes = shareSummary.includedNoteCount(shareScope)
    val noteTextColor = glassForegroundColor(shareConfig).copy(alpha = 0.72f)
    SleepDownPickerDialog(
        show = showShareOptions,
        title = strings.getString(R.string.home_share),
        onDismissRequest = onDismissShare,
        config = shareConfig,
        contentPadding = com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding,
        scrollableContent = true,
        contentSpacing = 12.dp
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = strings.getString(
                    R.string.home_share_scope_summary,
                    shareSummary.courseCount,
                    shareSummary.examCount,
                    shareSummary.todoCount,
                ),
                color = noteTextColor,
                style = MaterialTheme.typography.bodySmall,
            )
            if (shareSummary.examCount > 0) {
                SettingsToggleRow(
                    title = strings.getString(R.string.home_share_include_exams, shareSummary.examCount),
                    subtitle = if (shareSummary.examNoteCount > 0) {
                        strings.getString(R.string.home_share_items_with_notes, shareSummary.examNoteCount)
                    } else "",
                    checked = shareScope.includeExams,
                    backdrop = dialogBackdrop,
                    onCheckedChange = { shareScope = shareScope.copy(includeExams = it) },
                )
            }
            if (shareSummary.todoCount > 0) {
                SettingsToggleRow(
                    title = strings.getString(R.string.home_share_include_todos, shareSummary.todoCount),
                    subtitle = if (shareSummary.todoNoteCount > 0) {
                        strings.getString(R.string.home_share_items_with_notes, shareSummary.todoNoteCount)
                    } else "",
                    checked = shareScope.includeTodos,
                    backdrop = dialogBackdrop,
                    onCheckedChange = { shareScope = shareScope.copy(includeTodos = it) },
                )
            }
            if (availableNotes > 0) {
                SettingsToggleRow(
                    title = strings.getString(R.string.home_share_include_notes, availableNotes),
                    subtitle = strings.getString(R.string.home_share_include_notes_summary),
                    checked = shareScope.includeNotes,
                    backdrop = dialogBackdrop,
                    onCheckedChange = { shareScope = shareScope.copy(includeNotes = it) },
                )
            }
            Text(
                text = strings.getString(R.string.home_share_code_upload_notice),
                color = noteTextColor,
                style = MaterialTheme.typography.labelSmall,
            )
            QuickSheetLiquidAction(
                label = strings.getString(R.string.home_share_code),
                enabled = canShare,
                backdrop = dialogBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                primary = true,
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                onSelectShare(ScheduleShareType.SHORT_CODE, shareScope)
            }
            QuickSheetLiquidAction(
                label = strings.getString(R.string.home_share_json),
                enabled = canShare,
                backdrop = dialogBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                onSelectShare(ScheduleShareType.JSON, shareScope)
            }
            QuickSheetLiquidAction(
                label = strings.getString(R.string.home_share_ics),
                enabled = canShare,
                backdrop = dialogBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight
            ) {
                onSelectShare(ScheduleShareType.ICS, shareScope)
            }
            QuickSheetLiquidAction(
                label = strings.getString(R.string.action_cancel),
                enabled = true,
                backdrop = dialogBackdrop,
                config = shareConfig,
                modifier = Modifier.fillMaxWidth(),
                height = SleepDownDesignTokens.CenteredDialog.ActionHeight,
                onClick = onDismissShare
            )
        }
    }
}

@Composable
private fun PickerHeaderButton(
    label: String,
    enabled: Boolean,
    backdrop: Backdrop?,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnClick by rememberUpdatedState(onClick)
    if (backdrop != null) {
        LiquidButton(
            onClick = { if (latestEnabled) latestOnClick() },
            enabled = enabled,
            preserveMaterialWhenDisabled = true,
            backdrop = backdrop,
            modifier = Modifier.width(86.dp),
            height = 40.dp,
            nativeDarkOverride = true,
            blurRadius = 10.dp,
            lensHeight = 26.dp,
            lensAmount = 34.dp,
            tint = if (primary) MaterialTheme.colorScheme.primary else Color.Unspecified,
            surfaceColor = if (primary) MaterialTheme.colorScheme.primary.copy(alpha = 0.46f) else Color.Black.copy(alpha = 0.30f),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Text(label, color = Color.White, modifier = Modifier.width(86.dp).clip(Capsule()).background(if (primary) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 11.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun PickerIconLiquidButton(
    icon: Int,
    description: String,
    enabled: Boolean,
    backdrop: Backdrop?,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnClick by rememberUpdatedState(onClick)
    if (backdrop != null) {
        LiquidButton(
            onClick = { if (latestEnabled) latestOnClick() },
            enabled = enabled,
            preserveMaterialWhenDisabled = true,
            backdrop = backdrop,
            modifier = modifier,
            height = 52.dp,
            nativeDarkOverride = true,
            tint = tint,
            nativeTranslucentAccent = true,
            surfaceColor = tint.copy(alpha = 0.22f),
            blurRadius = 10.dp,
            lensHeight = 30.dp,
            lensAmount = 44.dp,
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(com.xiaomanjun.sleepdownschedule.glow.homeActionIconPainter(icon), description, tint = Color.White, modifier = Modifier.size(23.dp))
        }
    } else {
        Box(modifier.clip(Capsule()).background(tint.copy(alpha = 0.5f)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(com.xiaomanjun.sleepdownschedule.glow.homeActionIconPainter(icon), description, tint = Color.White, modifier = Modifier.size(23.dp))
        }
    }
}

@Composable
private fun PickerTextButton(
    label: String,
    enabled: Boolean,
    backdrop: Backdrop?,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnClick by rememberUpdatedState(onClick)
    if (backdrop != null) {
        LiquidButton(
            onClick = { if (latestEnabled) latestOnClick() },
            enabled = enabled,
            preserveMaterialWhenDisabled = true,
            backdrop = backdrop,
            modifier = modifier,
            height = 52.dp,
            // This overlay deliberately uses white text in both application themes.
            nativeDarkOverride = true,
            blurRadius = 10.dp,
            lensHeight = 26.dp,
            lensAmount = 34.dp,
            chromaticAberration = false,
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    } else {
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.42f), fontWeight = FontWeight.Medium, modifier = modifier.clip(Capsule()).background(Color.White.copy(alpha = 0.12f)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 11.dp))
    }
}
