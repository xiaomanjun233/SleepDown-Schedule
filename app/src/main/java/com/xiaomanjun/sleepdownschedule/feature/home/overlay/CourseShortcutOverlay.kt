package com.xiaomanjun.sleepdownschedule.feature.home.overlay
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.material.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialControls
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSourceHandoff
import com.xiaomanjun.sleepdownschedule.feature.course.card.WeekCourseOverlayCardContent
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.isLandscapeMenuWindow

internal data class CourseShortcutRequest(
    val course: CourseEntity,
    val week: Int,
    val bounds: Rect,
    val cornerPx: Float,
    val pivotX: Float,
    val enterEditMode: () -> Unit
)

internal val LocalCourseShortcuts = staticCompositionLocalOf<CourseShortcutController?> { null }

@Stable
internal class CourseShortcutController(private val scope: CoroutineScope) {
    var request by mutableStateOf<CourseShortcutRequest?>(null)
        private set
    var copyRequest by mutableStateOf<CourseShortcutRequest?>(null)
    var closing by mutableStateOf(false)
        private set
    val progress = Animatable(0f)
    val cardScale = Animatable(1f)
    private class EditorTransfer(val backgroundDepth: Float, val menuExit: CompletableDeferred<Unit> = CompletableDeferred())
    private var editorTransfer by mutableStateOf<EditorTransfer?>(null)
    val backgroundProgress: Float
        get() = editorTransfer?.backgroundDepth ?: if (request == null) 0f
            else ((progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val dimProgress: Float get() = maxOf(progress.value, editorTransfer?.backgroundDepth ?: 0f)
    val backgroundActive by derivedStateOf { backgroundProgress > 0f }
    private var motion: Job? = null
    // Optional native window exit barrier. Background blur keeps its existing animation.
    var dismissNativeMenu: (((() -> Unit) -> Unit))? = null

    fun open(value: CourseShortcutRequest) {
        motion?.cancel()
        releaseEditorTransfer()
        request = value
        closing = false
        motion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            progress.snapTo(0f)
            cardScale.snapTo(1f)
            launch {
                cardScale.animateTo(1.015f, keyframes {
                    durationMillis = 265
                    1f at 0 using FastOutSlowInEasing
                    0.98f at 65 using FastOutSlowInEasing
                    1.02f at 195 using FastOutSlowInEasing
                    1.015f at 265
                })
            }
            // The local menu starts on long-press. The shared depth ramps in once
            // the menu has started to expand, leaving the immediate drag handoff cheap.
            progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 380f))
        }
    }

    fun cancel(value: CourseShortcutRequest) {
        if (request === value) clearPresentation()
    }

    fun close(dispatchImmediately: Boolean = false, afterClose: (() -> Unit)? = null) {
        if (request == null || closing) return
        animateMenuExit {
            request = null
            closing = false
            if (!dispatchImmediately) afterClose?.invoke()
        }
        if (dispatchImmediately) afterClose?.invoke()
    }

    fun edit(openEditor: (CourseShortcutRequest, CourseEditorSourceHandoff?) -> Boolean) {
        val source = request ?: return
        if (closing) return
        val transfer = EditorTransfer(backgroundProgress)
        val handoff = CourseEditorSourceHandoff(
            backgroundDepth = transfer.backgroundDepth,
            awaitReady = { transfer.menuExit.await() },
            release = { if (editorTransfer === transfer) clearPresentation() }
        )
        if (!openEditor(source, handoff)) return
        // Prepare the editor as the menu leaves. Keep the lifted card and the same home depth
        // until the editor takes the source, so the page never flashes through between them.
        editorTransfer = transfer
        animateMenuExit { transfer.menuExit.complete(Unit) }
    }

    private fun animateMenuExit(onExit: () -> Unit) {
        closing = true
        motion?.cancel()
        val nativeExit = CompletableDeferred<Unit>()
        val dismiss = dismissNativeMenu
        if (dismiss == null) nativeExit.complete(Unit) else dismiss { nativeExit.complete(Unit) }
        motion = scope.launch {
            coroutineScope {
                launch { cardScale.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
                progress.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                nativeExit.await()
            }
            onExit()
        }
    }

    fun reset() {
        copyRequest = null
        clearPresentation()
    }

    private fun clearPresentation() {
        motion?.cancel()
        releaseEditorTransfer()
        request = null
        closing = false
        motion = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            progress.snapTo(0f)
            cardScale.snapTo(1f)
        }
    }

    private fun releaseEditorTransfer() {
        editorTransfer?.menuExit?.complete(Unit)
        editorTransfer = null
    }
}

internal data class CourseShortcutPlacement(val bounds: Rect, val pivotX: Float, val belowAnchor: Boolean) {
    val pivotY: Float get() = if (belowAnchor) 0f else 1f
}

/** Only the single middle column opens centrally; even column counts have no central column. */
internal fun courseShortcutPivot(columnIndex: Int, columnCount: Int, layoutDirection: LayoutDirection): Float {
    val pivot = when {
        columnIndex * 2 < columnCount - 1 -> 0f
        columnIndex * 2 > columnCount - 1 -> 1f
        else -> 0.5f
    }
    return if (layoutDirection == LayoutDirection.Rtl) 1f - pivot else pivot
}

internal fun courseShortcutPlacement(anchor: Rect, available: Rect, width: Float, height: Float, gap: Float, pivot: Float): CourseShortcutPlacement {
    val w = width.coerceAtMost(available.width).coerceAtLeast(1f)
    val h = height.coerceAtMost(available.height).coerceAtLeast(1f)
    val x = (anchor.left + anchor.width * pivot - w * pivot)
        .coerceIn(available.left, (available.right - w).coerceAtLeast(available.left))
    val belowAnchor = anchor.top - h - gap < available.top
    val y = (if (belowAnchor) anchor.bottom + gap else anchor.top - h - gap)
        .coerceIn(available.top, (available.bottom - h).coerceAtLeast(available.top))
    return CourseShortcutPlacement(Rect(x, y, x + w, y + h), pivot, belowAnchor)
}

internal fun copiedShortcutCourse(course: CourseEntity, singleWeek: Int?): CourseEntity = course.copy(
    id = 0,
    externalKey = null,
    weeks = singleWeek?.let(::listOf) ?: course.weeks,
    weekParity = if (singleWeek != null) WeekParity.ALL else course.weekParity
)

/** Root popup sibling of the complete Home underlay; neither card nor menu samples itself. */
@Composable
internal fun CourseShortcutOverlay(
    controller: CourseShortcutController,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop?,
    onEdit: (CourseShortcutRequest, CourseEditorSourceHandoff?) -> Boolean,
    onCopy: (CourseShortcutRequest, CourseEntity) -> Unit,
    onRemove: (CourseEntity, Int) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) controller.reset()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.reset()
        }
    }
    val request = controller.request
    val immediateActions = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val centeredEditor = isLandscapeMenuWindow()
    val acceptsInput = request != null && !(immediateActions && controller.closing)
    BackHandler(enabled = acceptsInput) { controller.close() }
    // Resolve the host before a long-press hides its source. Creating this host only after
    // open left one frame with neither the real card nor its lifted replacement drawn.
    var hostBounds by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { hostBounds = it.boundsInRoot() }
            .then(if (acceptsInput) Modifier.pointerInput(controller) {
                detectTapGestures { controller.close() }
            } else Modifier)
    ) {
        if (request != null) {
            val density = LocalDensity.current
            val haptic = LocalHapticFeedback.current
            val safe = WindowInsets.safeDrawing
            val host = hostBounds ?: return@BoxWithConstraints
            val available = with(density) {
                Rect(
                    safe.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr).toFloat() + 8.dp.toPx(),
                    safe.getTop(density).toFloat() + 8.dp.toPx(),
                    maxWidth.toPx() - safe.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr) - 8.dp.toPx(),
                    maxHeight.toPx() - safe.getBottom(density) - 8.dp.toPx()
                )
            }
            val source = request.bounds.translate(-host.topLeft)
            val anchorFraction = if (request.pivotX == 0.5f) {
                if (source.center.x <= available.center.x) 0f else 1f
            } else request.pivotX
            val rowHeight = 40.dp * density.fontScale.coerceAtLeast(1f)
            val placement = with(density) {
                val readableWidth = (120.dp + 64.dp * density.fontScale.coerceAtLeast(1f)).toPx()
                courseShortcutPlacement(source, available, maxOf(source.width + 40.dp.toPx(), readableWidth),
                    (rowHeight * 4f + CourseShortcutContentPaddingDp.dp * 2f).toPx(), 10.dp.toPx(), anchorFraction)
            }
            Box(
                Modifier.offset { IntOffset(source.left.roundToInt(), source.top.roundToInt()) }
                    .size(with(density) { source.width.toDp() }, with(density) { source.height.toDp() })
                    .graphicsLayer {
                        scaleX = controller.cardScale.value
                        scaleY = controller.cardScale.value
                        translationY = (1f - controller.cardScale.value) * with(density) { 100.dp.toPx() }
                    }
            ) {
                CourseGlassCard(
                    backdrop = cardBackdrop,
                    config = remember(config) { config.copy(courseCardOutlineLightEnabled = false) },
                    course = request.course,
                    followTouch = false,
                    nativeEdgeEffects = false,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedRectangle(with(density) { request.cornerPx.toDp() }), onClick = null
                ) { WeekCourseOverlayCardContent(request.course, config) }
            }
            val resources = LocalContext.current.resources
            val actions = remember(request, controller, onEdit, onRemove, immediateActions, centeredEditor, resources) {
                listOf(
                    AddMenuAction(R.drawable.ic_edit, resources.getString(R.string.home_shortcut_quick_edit)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.close(immediateActions, request.enterEditMode)
                    },
                    AddMenuAction(R.drawable.ic_edit, resources.getString(R.string.home_shortcut_edit_single)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (centeredEditor) controller.close(immediateActions) { onEdit(request, null) }
                        else controller.edit(onEdit)
                    },
                    AddMenuAction(R.drawable.ic_copy, resources.getString(R.string.home_shortcut_copy)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.close(immediateActions) { controller.copyRequest = request }
                    },
                    AddMenuAction(
                        R.drawable.ic_trash, resources.getString(R.string.home_shortcut_remove),
                        iconTint = Color(0xFFFF453A), textTint = Color(0xFFFF453A)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.close(immediateActions) { onRemove(request.course, request.week) }
                    }
                )
            }
            val target = placement.bounds
            val nativeMenu = LocalHomeMaterialControls.current.ShortcutMenu(
                session = request, bounds = source, dark = appUsesDarkTheme(config), actions = actions,
                closing = controller.closing,
                onDismiss = { controller.close() }, bindDismiss = { controller.dismissNativeMenu = it },
                anchorFraction = anchorFraction)
            if (!nativeMenu) HomeAddMenuMorphPanel(
                backdrop = if (controller.backgroundActive) backdrop else cardBackdrop,
                config = config, actions = actions,
                homeMode = HomeMode.Week, onHomeModeChange = {},
                targetSizeProvider = { IntSize(target.width.roundToInt(), target.height.roundToInt()) },
                surfaceAlphaProvider = { controller.progress.value.coerceIn(0f, 1f) },
                contentAlphaProvider = { controller.progress.value.coerceIn(0f, 1f) },
                interactive = !controller.closing,
                // The selection has a 1dp vertical inset; keep its radius concentric with the shell.
                shape = RoundedRectangle(rowHeight / 2 + CourseShortcutContentPaddingDp.dp),
                showModeSwitch = false, actionItemHeight = rowHeight, compactActions = true,
                shadowEnabled = false,
                modifier = Modifier
                    .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                    .size(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
                    .graphicsLayer {
                        val progress = controller.progress.value
                        transformOrigin = TransformOrigin(placement.pivotX, placement.pivotY)
                        scaleX = 0.18f + 0.82f * progress
                        scaleY = 0.18f + 0.82f * progress
                        translationX = (source.left + source.width * placement.pivotX -
                            target.left - target.width * placement.pivotX) * (1f - progress)
                        val originY = if (placement.belowAnchor) source.bottom else source.top
                        val targetY = if (placement.belowAnchor) target.top else target.bottom
                        translationY = (originY - targetY) * (1f - progress)
                        rotationZ = (placement.pivotX - 0.5f) * 6f * (1f - progress) *
                            (if (placement.belowAnchor) -1f else 1f)
                    }
            )
        }
    }
    controller.copyRequest?.let { copy ->
        LiquidAlertDialog(
            title = stringResource(R.string.home_shortcut_copy),
            message = stringResource(R.string.home_copy_dialog_message, copy.course.name, copy.week),
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.home_copy_all_weeks), LiquidAlertActionStyle.Primary) {
                    controller.copyRequest = null
                    onCopy(copy, copiedShortcutCourse(copy.course, null))
                },
                LiquidAlertAction(stringResource(R.string.home_copy_only_week, copy.week), LiquidAlertActionStyle.Secondary) {
                    controller.copyRequest = null
                    onCopy(copy, copiedShortcutCourse(copy.course, copy.week))
                },
                LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel) { controller.copyRequest = null }
            ),
            onDismissRequest = { controller.copyRequest = null }, config = config
        )
    }
}
