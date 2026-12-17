package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.performance.LocalStartupPhase
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LocalEditingCourseId
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LocalEditingCourseIds
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LocalSharedTransitionScope
import com.xiaomanjun.sleepdownschedule.core.ui.layout.adaptiveWeekCardCornerRadius
import com.xiaomanjun.sleepdownschedule.core.ui.layout.currentWindowSizeDp
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizationPreview
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalCourseTextMotionFrozen
import com.xiaomanjun.sleepdownschedule.courseAllowsWeekPeriodDrag
import com.xiaomanjun.sleepdownschedule.domain.schedule.occurrenceOverrideKey
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset
import com.xiaomanjun.sleepdownschedule.feature.agent.homeCountdownShockwave
import com.xiaomanjun.sleepdownschedule.feature.course.card.LocalAdjustedCourseEditor
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseAdjustmentBadgeHeight
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeContentInset
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorWeekAppearance
import com.xiaomanjun.sleepdownschedule.feature.course.editor.LocalCourseEditorFlightRegistry
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseBoundsSource
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutRequest
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseCopy
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseOverlapPreview
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.LocalCourseShortcuts
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.courseRemovalMotion
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle
import com.xiaomanjun.sleepdownschedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.scheduleWeekStartDate
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun WeekResizeCornerHandle(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    cardSize: DpSize,
    cardCorner: Dp,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val handleLight = glassUsesLightStyle(config)
    val handleColor = if (handleLight) {
        ComposeColor.Black.copy(alpha = if (selected) 0.74f else 0.58f)
    } else {
        ComposeColor.White.copy(alpha = if (selected) 0.88f else 0.72f)
    }
    val badgeSize = (cardCorner * 1.35f + 8.dp).coerceIn(16.dp, 34.dp)
        .coerceAtMost(minOf(cardSize.width, cardSize.height) / 2f + 4.dp)
    val handleShape = remember(cardSize, cardCorner, badgeSize) {
        WeekResizeCornerShape(cardSize, cardCorner, badgeSize)
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomEnd
    ) {
        GlassSurface(
            nativeMaterial = true,
            backdrop = backdrop,
            config = config,
            modifier = Modifier.size(badgeSize),
            shape = handleShape,
            tokens = GlassTokens.pill(intensity = 0.82f).copy(
                surfaceAlpha = 0.36f,
                shadowAlpha = 0.18f,
                innerShadowAlpha = 0.14f
            ),
            selected = true,
            onClick = null
        ) {
            Box(Modifier.fillMaxSize().background(handleColor.copy(alpha = if (selected) 0.28f else 0.16f), handleShape))
        }
    }
}

@Composable
fun WeekCourseBlock(
    course: CourseEntity,
    periods: List<PeriodEntity>,
    geometry: WeekCourseCardGeometry,
    cardColor: ComposeColor,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    editActivation: State<Float>,
    motion: WeekLayerMotion = WeekLayerMotion(),
    overlap: WeekCourseOverlapInfo = WeekCourseOverlapInfo(),
    editState: WeekGridEditState = WeekGridEditState(),
    editActions: WeekGridEditActions = WeekGridEditActions(),
    editingAllowed: Boolean = true,
    /** A cancelled occurrence uses neutral light; clicking still edits its original course. */
    muted: Boolean = false,
    onDragStateChanged: (dayIndex: Int?, courseId: Long?) -> Unit = { _, _ -> }
) {
    val editWeek = editState.editWeek
    val editMode = editState.editMode
    val activeOverlayCourseId = editState.activeOverlayCourseId
    val activeOverlayTargetKey = editState.activeOverlayTargetKey
    val activeOverlayTargetWeek = editState.activeOverlayTargetWeek
    val dayIndex = geometry.dayIndex
    val periodIndex = geometry.periodIndex
    val displayedHeight = geometry.height

    val personalizationPreview = LocalPersonalizationPreview.current
    val density = LocalDensity.current
    val startupPhase = LocalStartupPhase.current
    val editControlOrder = ((periodIndex - 1).coerceAtLeast(0) * 7 + (dayIndex - 1).coerceAtLeast(0)) * 2 + geometry.stackIndex
    // Keep mutable layout coordinates outside Snapshot state. Ordinary scrolling resolves
    // the anchor once after settling or on interaction; edit animations keep reporting it.
    // Only a real width change updates the measured-width state below.
    val ownBoundsRef = remember(course.id, dayIndex, periodIndex, editWeek) { arrayOfNulls<Rect>(1) }
    val ownCoordinatesRef = remember(course.id, dayIndex, periodIndex, editWeek) { arrayOfNulls<LayoutCoordinates>(1) }
    val cardMotionFrozen = LocalCourseTextMotionFrozen.current
    var measuredCardWidth by remember(course.id, dayIndex, periodIndex, editWeek) { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val weekEditMotionState = LocalWeekEditMotionState.current
    val copyMotion = LocalCourseCopy.current
    SideEffect {
        // An existing occurrence can absorb the copied weeks without changing its layout.
        if (ownBoundsRef[0] != null) copyMotion?.reportTarget(course, editWeek)
        if (ownBoundsRef[0] != null) {
            weekEditMotionState?.reportCourseBounds(editWeek, course.id, ownBoundsRef[0])
        }
    }
    val targetHandoff = if (activeOverlayTargetKey != null) weekEditMotionState?.handoff else null
    val isOverlayTarget = activeOverlayTargetKey != null &&
        activeOverlayTargetWeek == editWeek &&
        activeOverlayTargetWeek in course.weeks &&
        course.occurrenceOverrideKey() == activeOverlayTargetKey
    val periodIndexes = remember(periods) { periods.map { it.periodIndex } }
    val timeGrid = LocalWeekTimeSlotGrid.current
    val rowTopsPx = remember(timeGrid, density.density) {
        timeGrid?.rowTops.orEmpty().map { with(density) { it.dp.toPx() } }
    }
    val customTimeLocked = !courseAllowsWeekPeriodDrag(course)
    val currentSpan = remember(course.periods, periodIndex, periodIndexes) {
        continuousSpanFrom(course, periodIndex, periodIndexes)
            .takeIf { it > 0 }
            ?: course.periods.size.coerceAtLeast(1)
    }
    var bodyDragging by remember(course.id, editWeek) { mutableStateOf(false) }
    var handleDragging by remember(course.id, editWeek) { mutableStateOf(false) }
    val windowSize = currentWindowSizeDp()
    val screenHeightPx = with(density) { windowSize.height.toPx() }
    val screenWidthPx = with(density) { windowSize.width.toPx() }
    val measuredCardWidthPx = measuredCardWidth.takeIf { it > 1f } ?: with(density) { 48.dp.toPx() }
    val gridColumnWidthPx = with(density) { geometry.gridColumnWidth.toPx() }.takeIf { it > 1f } ?: measuredCardWidthPx
    val periodRowHeightPx = with(density) { geometry.periodRowHeight.toPx() }.coerceAtLeast(1f)
    /*
     * WeekCourseBlock always lives inside the stationary course recorder. Sampling the
     * lifted backdrop here would make the source card read the recorder that is currently
     * drawing the source card, creating a recursive backdrop loop on long-press. The real
     * lifted card is rendered by WeekEditOverlayHost outside that recorder.
     */
    val activeCardBackdrop = backdrop
    val pressScale by animateFloatAsState(
        targetValue = if (bodyDragging || handleDragging) WeekEditLiftedScale else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 470f),
        label = "week-edit-press-scale-${course.id}"
    )
    val cardWidthForCorner = geometry.gridColumnWidth.takeIf { it > 0.dp } ?: (windowSize.width / 8f)
    val cardCorner = adaptiveWeekCardCornerRadius(
        cardWidth = (cardWidthForCorner - 4.dp).coerceAtLeast(1.dp),
        cardHeight = displayedHeight,
        windowWidth = windowSize.width,
        windowHeight = windowSize.height,
        progress = personalizationPreview?.weekCardCornerProgress ?: config.weekCardCornerProgress
    )
    val cardShape = remember(cardCorner) { RoundedRectangle(cardCorner) }
    val resizeStartIndex = periodIndexes.indexOf(periodIndex).coerceAtLeast(0)
    val resizeMaxSpan = (periodIndexes.size - resizeStartIndex).coerceAtLeast(1)
    val baseHeightPx = with(density) { displayedHeight.toPx() }

    fun refreshOwnBounds(): Rect? {
        val coordinates = ownCoordinatesRef[0]?.takeIf { it.isAttached } ?: return ownBoundsRef[0]
        val bounds = coordinates.boundsInRoot()
        ownBoundsRef[0] = bounds
        weekEditMotionState?.reportCourseBounds(editWeek, course.id, bounds)
        if (periodIndex == course.periods.minOrNull() || course.hasCustomTime()) {
            copyMotion?.reportSource(course, editWeek, bounds)
        }
        copyMotion?.reportTarget(course, editWeek)
        if (isOverlayTarget && targetHandoff != null && targetHandoff.key == activeOverlayTargetKey && targetHandoff.week == editWeek) {
            weekEditMotionState?.onRealCardPositioned(targetHandoff, bounds.center)
        }
        return bounds
    }
    val refreshSettledBounds by rememberUpdatedState(::refreshOwnBounds)
    LaunchedEffect(cardMotionFrozen) {
        // Coordinate bookkeeping is not layout state. Keep the large card/gesture subtree
        // out of the freeze/resume invalidation set; refresh only after motion settles.
        snapshotFlow { cardMotionFrozen.value }.collectLatest { frozen ->
            if (!frozen) {
                withFrameNanos { }
                refreshSettledBounds()
            }
        }
    }
    fun buildWeekEditOverlayRequest(mode: WeekEditOverlayMode, pointerInSource: Offset): WeekEditOverlayRequest? {
        if (!editingAllowed) return null
        val bounds = refreshOwnBounds() ?: return null
        return WeekEditOverlayRequest(
            mode = mode,
            course = course,
            sourceBounds = bounds,
            dayIndex = dayIndex,
            periodIndex = periodIndex,
            currentSpan = currentSpan,
            maxSpan = resizeMaxSpan,
            gridColumnWidthPx = gridColumnWidthPx,
            periodRowHeightPx = periodRowHeightPx,
            periodIndexes = periodIndexes,
            weekCourses = editState.allWeekCourses,
            editWeek = editWeek,
            weekdayCount = geometry.weekdayCount,
            initialPointerPosition = bounds.topLeft + pointerInSource,
            rowTopsPx = rowTopsPx,
            weekdays = timeGrid?.weekdays.orEmpty()
        )
    }

    val liftedVisualActive = bodyDragging || handleDragging
    val resizeHandleInputEnabled = editMode && !customTimeLocked && !bodyDragging &&
        (activeOverlayCourseId == null || (handleDragging && activeOverlayCourseId == course.id))
    LaunchedEffect(liftedVisualActive) {
        if (liftedVisualActive) onDragStateChanged(dayIndex, course.id) else onDragStateChanged(null, null)
    }

    val shortcuts = LocalCourseShortcuts.current
    val overlapPreview = LocalCourseOverlapPreview.current
    val currentOverlapEntries by rememberUpdatedState(overlap.entries)
    val currentOverlapEntryKey by rememberUpdatedState(overlap.entryKey)
    val currentEditMode by rememberUpdatedState(editMode)
    val adjustedEditor = LocalAdjustedCourseEditor.current
    val adjustedOccurrenceDate = if (editingAllowed) null else
        scheduleWeekStartDate(config, editWeek).plusDays(scheduleWeekdayOffset(config, dayIndex))
    val openShortcut by rememberUpdatedState<() -> CourseShortcutRequest?> {
        if (!editingAllowed || shortcuts == null) null else refreshOwnBounds()?.let { bounds ->
            CourseShortcutRequest(
                course, editWeek, bounds, with(density) { cardCorner.toPx() },
                geometry.shortcutPivotX, editActions.onEnterEditMode
            ).also(shortcuts::open)
        }
    }
    val startBodyDrag by rememberUpdatedState<(Offset, CourseShortcutRequest?) -> Boolean> { position, shortcut ->
        val request = buildWeekEditOverlayRequest(WeekEditOverlayMode.Move, position)
        if (request != null && !customTimeLocked) {
            if (shortcut != null) shortcuts?.cancel(shortcut)
            if (!currentEditMode) editActions.onEnterEditMode()
            bodyDragging = true
            editActions.onStartWeekEditOverlay(request)
            true
        } else false
    }
    val dragBody by rememberUpdatedState(editActions.onDragWeekEditOverlay)
    val finishBodyDrag by rememberUpdatedState(editActions.onFinishMoveOverlay)
    val cancelBodyDrag by rememberUpdatedState(editActions.onCancelWeekEditOverlay)
    val editorTapRegistry = LocalCourseEditorFlightRegistry.current
    val clickBody by rememberUpdatedState<() -> Unit> {
        if (copyMotion?.active != true) {
            val bounds = refreshOwnBounds()
            if (!currentEditMode && overlapPreview != null && currentOverlapEntries.size > 1 && bounds != null) {
                overlapPreview.open(
                    entries = currentOverlapEntries,
                    anchorKey = currentOverlapEntryKey,
                    sourceRect = bounds,
                    sourceCornerPx = with(density) { cardCorner.toPx() }
                )
            } else {
                val coordinates = ownCoordinatesRef[0]
                if (bounds != null && coordinates?.isAttached == true && editorTapRegistry != null) {
                    val fullBounds = Rect(
                        coordinates.localToRoot(Offset.Zero),
                        coordinates.localToRoot(Offset(coordinates.size.width.toFloat(), coordinates.size.height.toFloat()))
                    )
                    val label = if (editingAllowed) null else if (muted) "停" else "补"
                    val inset = if (label == null) 0.dp else courseBadgeContentInset(
                        with(density) { courseAdjustmentBadgeHeight() }, cardCorner
                    )
                    editorTapRegistry.captureSource(
                        fullBounds, bounds,
                        CourseEditorWeekAppearance(
                            course, cardCorner, geometry.cardLayoutWidth, geometry.gridColumnWidth,
                            (displayedHeight - inset).coerceAtLeast(0.dp), activeCardBackdrop, muted, label
                        )
                    )
                }
                if (editingAllowed) editActions.onCourseClick(course, bounds)
                else adjustedOccurrenceDate?.let { adjustedEditor?.invoke(course.id, it, bounds) }
            }
        }
    }
    val editorTapOwner = remember(course.id, editWeek, periodIndex) { Any() }
    DisposableEffect(editorTapRegistry, editorTapOwner) {
        editorTapRegistry?.registerTarget(
            editorTapOwner, editWeek, day = false,
            bounds = { ownCoordinatesRef[0]?.takeIf { it.isAttached }?.boundsInRoot() },
            open = { clickBody() }
        )
        onDispose { editorTapRegistry?.removeTarget(editorTapOwner) }
    }

    val bodyGestureModifier = Modifier.weekCourseBodyGesture(
        enabled = copyMotion?.active != true,
        customTimeLocked = customTimeLocked,
        courseId = course.id,
        editWeek = editWeek,
        currentSpan = currentSpan,
        haptic = haptic,
        shortcuts = shortcuts,
        weekEditMotionState = weekEditMotionState,
        isEditMode = { currentEditMode },
        onBodyDraggingChanged = { bodyDragging = it },
        onClickBody = { clickBody() },
        onOpenShortcut = { openShortcut() },
        onStartBodyDrag = { pos, shortcut -> startBodyDrag(pos, shortcut) },
        onDragBody = { dragBody(it) },
        onFinishBodyDrag = { finishBodyDrag(it) },
        onCancelBodyDrag = { cancelBodyDrag() }
    )

    val editingId = LocalEditingCourseId.current
    val sharedScope = if (startupPhase == StartupPhase.FullQuality && course.id > 0L) LocalSharedTransitionScope.current else null
    val landingRipple = weekEditMotionState?.landingRipple?.takeIf { it.week == editWeek }
    val tailTransformActive = motion.layerOffset?.isRunning == true || (motion.layerOffset?.value ?: 0f) != 0f ||
        landingRipple != null || copyMotion?.active == true || copyMotion?.rippleCenter != null || copyMotion?.landed == true
    val tailModifier = Modifier.weekCourseTailTransform(
        active = tailTransformActive,
        course = course,
        geometry = geometry,
        motion = motion,
        editWeek = editWeek,
        activeOverlayCourseId = activeOverlayCourseId,
        isOverlayTarget = isOverlayTarget,
        ownBoundsRef = ownBoundsRef,
        density = density,
        screenWidthPx = screenWidthPx,
        screenHeightPx = screenHeightPx,
        weekEditMotionState = weekEditMotionState,
        copyMotion = copyMotion
    ).onGloballyPositioned { coordinates ->
        ownCoordinatesRef[0] = coordinates
        val layoutWidth = coordinates.size.width.toFloat()
        if (measuredCardWidth != layoutWidth) measuredCardWidth = layoutWidth
        // Ordinary scrolling only needs coordinates for a later tap/long-press. Keep
        // the initial anchor and edit/copy/landing animations live; glass sampling has
        // its own position node and continues to follow the wallpaper every frame.
        if (!cardMotionFrozen.value || ownBoundsRef[0] == null || editMode ||
            tailTransformActive || isOverlayTarget || activeOverlayCourseId != null ||
            shortcuts?.request != null) {
            refreshOwnBounds()
        }
    }
    val hiddenByShortcut by remember(shortcuts, course.id, editWeek, ownBoundsRef) {
        derivedStateOf {
            shortcuts?.request?.let {
                it.course.id == course.id && it.week == editWeek && it.bounds == ownBoundsRef[0]
            } == true
        }
    }
    val hiddenByOverlap = overlapPreview?.hides(course, dayIndex, editWeek) == true
    val hiddenByOverlay = hiddenByShortcut || hiddenByOverlap || copyMotion?.hides(course, editWeek) == true
    val visibilityModifier = if (hiddenByOverlay) Modifier.graphicsLayer { alpha = 0f } else Modifier

    CourseBoundsSource(
        courseId = course.id,
        visible = editingId != course.id && course.id !in LocalEditingCourseIds.current,
        sharedScope = sharedScope,
        modifier = Modifier.fillMaxWidth().height(displayedHeight),
        shape = cardShape
    ) { sharedModifier ->
        Box(
            modifier = sharedModifier
                .then(tailModifier)
                .courseRemovalMotion(course, editWeek, courseCardBaseColor(config, course))
                .then(bodyGestureModifier)
                .semantics {
                    if (copyMotion?.active != true) {
                        onClick(if (editingAllowed) "查看课程" else "查看调休课程") { clickBody(); true }
                        if (editingAllowed) onLongClick("课程快捷操作") { openShortcut() != null }
                    }
                }
                .then(visibilityModifier)
                .homeCountdownShockwave()
                .zIndex(if (liftedVisualActive) 3f else 0f)
        ) {
            val hiddenByTuckHost = weekEditMotionState?.hidesTuckedHost(course.id, editWeek) == true
            // The page owns the entry spring. Cards observe its value only in their layer.
            val cardTransformActive by remember(
                bodyDragging, handleDragging, isOverlayTarget, activeOverlayCourseId,
                course.id, editActivation, editingAllowed, hiddenByTuckHost
            ) {
                derivedStateOf {
                    bodyDragging || handleDragging || pressScale != 1f ||
                        (editingAllowed && editActivation.value != 0f) ||
                        isOverlayTarget || activeOverlayCourseId == course.id || hiddenByTuckHost
                }
            }
            val floatingCardOwnsVisual = (isOverlayTarget || activeOverlayCourseId == course.id) &&
                weekEditMotionState?.realCardVisible != true
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(displayedHeight)
                    .weekCourseCardTransform(
                        active = cardTransformActive,
                        courseId = course.id,
                        editingAllowed = editingAllowed,
                        bodyDragging = bodyDragging,
                        handleDragging = handleDragging,
                        pressScale = pressScale,
                        editActivation = editActivation,
                        hiddenByTuckHost = hiddenByTuckHost,
                        isOverlayTarget = isOverlayTarget,
                        activeOverlayCourseId = activeOverlayCourseId,
                        weekEditMotionState = weekEditMotionState
                    )
            ) {
                WeekCourseCardSurface(
                    course = course,
                    config = config,
                    backdrop = activeCardBackdrop,
                    geometry = geometry,
                    cardCorner = cardCorner,
                    cardShape = cardShape,
                    overlap = overlap,
                    viewportMaterialVisible = !hiddenByOverlay && !hiddenByTuckHost &&
                        ((activeOverlayCourseId != course.id && !isOverlayTarget) ||
                            weekEditMotionState?.realCardVisible == true),
                    editingAllowed = editingAllowed,
                    muted = muted,
                    editMode = editMode,
                    copyActive = copyMotion?.active == true
                )
                WeekCourseEditOverlays(
                    showEditControls = editMode && !floatingCardOwnsVisual,
                    customTimeLocked = customTimeLocked,
                    resizeHandleInputEnabled = resizeHandleInputEnabled,
                    editControlOrder = editControlOrder,
                    geometry = geometry,
                    cardCorner = cardCorner,
                    config = config,
                    backdrop = activeCardBackdrop,
                    haptic = haptic,
                    onDeleteCourse = { editActions.onDeleteSingleWeekCourse(course) },
                    resizeHitModifier = Modifier.weekCourseResizeHandleGesture(
                        courseId = course.id,
                        editWeek = editWeek,
                        currentSpan = currentSpan,
                        haptic = haptic,
                        isHandleDragging = { handleDragging },
                        onHandleDraggingChanged = { handleDragging = it },
                        buildResizeRequest = {
                            buildWeekEditOverlayRequest(WeekEditOverlayMode.Resize, Offset(measuredCardWidthPx, baseHeightPx))
                        },
                        onStartOverlay = editActions.onStartWeekEditOverlay,
                        onDragOverlay = editActions.onDragWeekEditOverlay,
                        onFinishResizeOverlay = editActions.onFinishResizeOverlay,
                        onCancelOverlay = editActions.onCancelWeekEditOverlay
                    )
                )
            }
        }
    }
}
