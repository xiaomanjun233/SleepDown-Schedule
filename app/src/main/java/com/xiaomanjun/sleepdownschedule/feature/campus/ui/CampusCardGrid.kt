package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.glass.ui.CardRemoveBadge
import com.xiaomanjun.sleepdownschedule.glass.ui.CardResizeCornerHandle
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragInertia
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import kotlinx.coroutines.coroutineScope
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberLauncherDragBlur
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.pow

private class CardDrag(
    val source: CampusSlot,
    val start: Rect,
    val touch: Offset,
    val resize: Boolean,
    val scrollStart: Int,
    val original: List<CampusItem>,
    val pitch: Offset,
    val pickupScale: Float,
) {
    var offset by mutableStateOf(Offset.Zero)
    var landing by mutableStateOf(false)
    val progress = Animatable(0f)
    val scale = Animatable(1f)
    val blur = Animatable(0f)
    val frame: Rect get() {
        val delta = inertia.position
        val width = start.width + if (source.item.size.wide) delta.x.coerceIn(-pitch.x, 0f) else delta.x.coerceIn(0f, pitch.x)
        val height = start.height + if (source.item.size.tall) delta.y.coerceIn(-pitch.y, 0f) else delta.y.coerceIn(0f, pitch.y)
        val left = if (source.column == 1) start.right - width else start.left
        return Rect(Offset(left, start.top), Size(width, height))
    }
    val resizeBlur: Float get() {
        val dx = kotlin.math.abs(inertia.position.x)
        val dy = kotlin.math.abs(inertia.position.y)
        return LauncherDragMotion.resizeBlur(
            minOf(dx, (pitch.x - dx).coerceAtLeast(0f)), minOf(dy, (pitch.y - dy).coerceAtLeast(0f)),
        )
    }
    var lastOrder = original
    val reorder = if (resize) null else CampusReorder(original, source, pitch)
    val inertia = LauncherDragInertia()
    val lift = Animatable(0f)
    var returning by mutableStateOf<Animatable<Offset, AnimationVector2D>?>(null)
    val pivot = TransformOrigin(
        ((touch.x - start.left) / start.width).coerceIn(0f, 1f),
        ((touch.y - start.top) / start.height).coerceIn(0f, 1f),
    )
}

// A slow swipe wholly inside a large card must not become a pickup after the timeout.
private suspend fun AwaitPointerEventScope.awaitCampusPickup(down: PointerInputChange): PointerInputChange? {
    val slop = viewConfiguration.touchSlop
    var last = down
    val aborted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val change = awaitPointerEvent().changes.singleOrNull() ?: break
            if (change.id != down.id || !change.pressed || change.isConsumed ||
                (change.position - down.position).getDistanceSquared() > slop * slop
            ) break
            last = change
            if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) break
        }
        true
    }
    return if (aborted == true) null else last
}

@Composable
internal fun CampusCardGrid(
    editor: CampusCardEditor,
    items: List<CampusItem>,
    grid: CampusGridMetrics,
    scroll: ScrollState,
    cards: Map<CampusServiceId, CampusCardSnapshot>,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    content: @Composable (CampusSlot, Modifier, Modifier) -> Unit,
) {
    val slots = remember(items) { campusSlots(items) }
    val currentItems by rememberUpdatedState(items)
    val currentSlots by rememberUpdatedState(slots)
    val density = LocalDensity.current
    val large = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val editing = editor.editing
    var active by remember(editor, grid) { mutableStateOf<CardDrag?>(null) }
    val handles by animateFloatAsState(if (editing) 1f else 0f, tween(if (editing) 135 else 100), label = "campusEditHandles")
    val breath = remember(editor) { Animatable(1f) }
    var previousEdit by remember(editor) { mutableStateOf(editing) }
    LaunchedEffect(editing) {
        if (previousEdit == editing) return@LaunchedEffect
        previousEdit = editing
        if (!editing) active = null
        breath.animateTo(if (editing) 0.955f else 0.97f, tween(100, easing = CampusMoveEasing))
        breath.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 410f, visibilityThreshold = 0.001f))
    }
    val gap = grid.gap
    val step = grid.rowHeight + gap
    val stepX = with(density) { (grid.tileSide + gap).toPx() }
    val stepY = with(density) { step.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val edge = with(density) { 54.dp.toPx() }
    val handle = with(density) { 44.dp.toPx() }
    var viewport by remember { mutableStateOf(Rect.Zero) }

    fun CampusSlot.bounds(): Rect = Rect(
        Offset(column * stepX, row * stepY),
        Size(stepX * (if (item.size.wide) 2 else 1) - gapPx, stepY * (endRow - row) - gapPx),
    )

    fun update(drag: CardDrag, velocity: Velocity = Velocity.Zero) {
        val id = drag.source.item.id
        val delta = drag.offset + Offset(0f, (scroll.value - drag.scrollStart).toFloat())
        val next = if (drag.resize) {
            val base = drag.source.item.size
            val right = drag.source.column == 1
            val preview = drag.lastOrder.first { it.id == id }.size
            val size = base.resized(delta, drag.pitch, right, velocity, preview)
            val travel = base.resizeDisplacement(delta, drag.pitch, right)
            drag.inertia.resize(
                scope, Offset(LauncherDragMotion.resizeTravel(travel.x, stepX),
                    LauncherDragMotion.resizeTravel(travel.y, stepY)),
            )
            if (preview == size) return
            drag.original.map { if (it.id == id) it.copy(size = size) else it }
        } else {
            checkNotNull(drag.reorder).at(delta)
        }
        if (drag.lastOrder != next) {
            drag.lastOrder = next
            editor.arrange(next)
            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }

    LaunchedEffect(active, active?.landing) {
        val drag = active ?: return@LaunchedEffect
        if (drag.landing || drag.resize || scroll.maxValue == 0) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (!drag.landing) {
            val now = withFrameNanos { it }
            val y = drag.touch.y + drag.offset.y + scroll.value - drag.scrollStart
            val pressure = when {
                y < viewport.top + edge -> (y - viewport.top - edge) / edge
                y > viewport.bottom - edge -> (y - viewport.bottom + edge) / edge
                else -> 0f
            }
            if (pressure != 0f && drag.offset != Offset.Zero) {
                val dt = ((now - previous) / 1e9f).coerceAtMost(0.04f)
                val dy = scroll.scrollBy(pressure.coerceIn(-1f, 1f) * edge * 10 * dt)
                if (dy != 0f) update(drag)
            }
            previous = now
        }
    }

    // Keep the original hit path alive when a long press switches the board into edit mode.
    val pointer = Modifier.pointerInput(editor, grid, stepX, stepY) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slot = currentSlots.firstOrNull { it.bounds().contains(down.position) } ?: return@awaitEachGesture
            val bounds = slot.bounds()
            val local = down.position - bounds.topLeft
            val wasEditing = editor.editing
            val radius = if (slot.item.size.tall) grid.tileRadius else grid.rowRadius
            val hideEnd = radius.toPx() * slot.item.size.diagonalInset + handle / 2f
            if (wasEditing && local.x < hideEnd && local.y < hideEnd && slot.item.id != CampusServiceId.Login) {
                return@awaitEachGesture
            }
            val resizing = wasEditing && local.x >= bounds.width - handle && local.y >= bounds.height - handle
            // The handle alone accepts a direct resize. A stroke on the body scrolls
            // the grid until a stationary long press has picked up the card.
            var initialDelta = Offset.Zero
            val first = if (resizing) {
                awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                    initialDelta = overSlop
                    change.consume()
                }
            } else {
                awaitCampusPickup(down)
            } ?: return@awaitEachGesture
            if (first.id != down.id || currentEvent.changes.size != 1) return@awaitEachGesture
            if (!wasEditing) editor.begin(currentItems.map { it.id })
            if (!editor.editing) return@awaitEachGesture
            val held = CardDrag(slot, bounds, down.position, resizing, scroll.value, currentItems, Offset(stepX, stepY),
                LauncherDragMotion.pickupScale(bounds.width / density.density))
            val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            active = held
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val lift = scope.launch {
                if (!resizing) {
                    launch { held.lift.animateTo(1f, LauncherDragMotion.pickup) }
                    held.scale.animateTo(held.pickupScale, LauncherDragMotion.pickup)
                }
            }
            var dropped = false
            try {
                fun move(delta: Offset, time: Long) {
                    held.offset += delta
                    tracker.addPosition(time, down.position + held.offset)
                    if (!resizing) held.inertia.move(scope, held.offset, LauncherDragMotion.followLimit.toPx())
                    update(held)
                }
                move(initialDelta, first.uptimeMillis)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull { it.id == down.id } ?: break
                    if (!editor.editing || event.changes.any { it.id != down.id && it.pressed } || change.isConsumed) break
                    if (!change.pressed) {
                        dropped = change.changedToUpIgnoreConsumed()
                        tracker.addPosition(change.uptimeMillis, down.position + held.offset)
                        change.consume()
                        break
                    }
                    move(change.positionChange(), change.uptimeMillis)
                    change.consume()
                }
            } finally {
                lift.cancel()
                val speed = if (dropped) tracker.calculateVelocity() else Velocity.Zero
                if (!dropped) editor.arrange(held.original)
                else if (resizing) update(held, speed)
                val finalOrder = if (dropped) held.lastOrder else held.original
                val dest = campusSlots(finalOrder).first { it.item.id == slot.item.id }.bounds()
                val rendered = held.inertia.freeze() + Offset(0f, (scroll.value - held.scrollStart).toFloat())
                held.landing = true
                val returnPosition = Animatable(held.start.topLeft + rendered, Offset.VectorConverter)
                if (!resizing) held.returning = returnPosition
                scope.launch {
                    coroutineScope {
                        if (resizing) {
                            launch {
                                held.blur.snapTo(held.resizeBlur)
                                held.blur.animateTo(0f, LauncherDragMotion.clearBlur)
                            }
                            val distance = Offset(dest.width - held.frame.width, dest.height - held.frame.height)
                            val velocity = if (distance.getDistanceSquared() < 1f) 0f else
                                ((speed.x * distance.x + speed.y * distance.y) / distance.getDistanceSquared()).coerceIn(0f, 8f)
                            held.progress.animateTo(1f, if (dropped) LauncherDragMotion.snap else LauncherDragMotion.settle, velocity)
                        } else {
                            launch {
                                val motion = if (dropped) LauncherDragMotion.position else LauncherDragMotion.reversePosition
                                returnPosition.animateTo(dest.topLeft, spring(dampingRatio = motion.dampingRatio,
                                    stiffness = motion.stiffness, visibilityThreshold = Offset(0.25f, 0.25f)),
                                    initialVelocity = Offset(LauncherDragMotion.releaseVelocity(speed.x, stepX),
                                        LauncherDragMotion.releaseVelocity(speed.y, stepY)))
                            }
                            launch { held.lift.animateTo(0f, LauncherDragMotion.settle) }
                            if (dropped) {
                                launch { LauncherDragMotion.blurOnDrop(held.blur) }
                                LauncherDragMotion.land(held.scale, large)
                            } else held.scale.animateTo(1f, LauncherDragMotion.settle)
                        }
                    }
                    if (active === held) active = null
                }
            }
        }
    }
    val effect = rememberLauncherDragBlur(active != null)
    val rows = slots.maxOf { it.endRow }
    // Never let a temporary reflow clamp the scroll position underneath a stationary finger.
    val heldRows = remember(active) { active?.let { campusSlots(it.original).maxOf { slot -> slot.endRow } } ?: 0 }
    val height = step * maxOf(rows, heldRows) - gap
    val animatedHeight by animateDpAsState(height, tween(220), label = "campusGridHeight")
    Box(
        Modifier.fillMaxWidth().height(animatedHeight).onGloballyPositioned { coordinates ->
            viewport = coordinates.boundsInWindow().translate(-coordinates.positionInWindow())
        }.then(pointer),
    ) {
        for (slot in slots) key(slot.item.id) {
            val item = slot.item
            val dest = slot.bounds().topLeft.round()
            val position by animateIntOffsetAsState(dest, spring(
                dampingRatio = LauncherDragMotion.position.dampingRatio, stiffness = LauncherDragMotion.position.stiffness,
            ), label = "campusReorder")
            val width by animateDpAsState(if (item.size.wide) grid.width else grid.tileSide,
                tween(215, easing = CampusMoveEasing), label = "campusCardWidth")
            val cardHeight by animateDpAsState(if (item.size.tall) grid.tileSide else grid.rowHeight,
                tween(215, easing = CampusMoveEasing), label = "campusCardHeight")
            val held = active?.takeIf { it.source.item.id == item.id }
            val corner = if (item.size.tall) grid.tileRadius else grid.rowRadius
            val outline = remember(corner, item.size) { campusControlShape(corner, item.size.cornerWeight) }
            if (held != null && !held.landing) {
                Box(Modifier.absoluteOffset { dest }.size(width, cardHeight)
                    .background(Color.White.copy(alpha = 0.13f), outline))
            }
            Box(
                Modifier.zIndex(if (held == null) 0f else 1f)
                    .absoluteOffset {
                        if (held == null) position
                        else if (held.resize) androidx.compose.ui.geometry.lerp(
                            held.frame.topLeft, slot.bounds().topLeft, held.progress.value,
                        ).round()
                        else {
                            val dy = if (held.landing) 0f else (scroll.value - held.scrollStart).toFloat()
                            val start = held.start.topLeft + held.inertia.position + Offset(0f, dy)
                            (held.returning?.value ?: start).round()
                        }
                    }
                    .layout { measurable, _ ->
                        val frame = if (held?.resize == true) androidx.compose.ui.geometry.lerp(
                            held.frame, slot.bounds(), held.progress.value,
                        ) else null
                        val w = frame?.width?.roundToInt() ?: width.roundToPx()
                        val h = frame?.height?.roundToInt() ?: cardHeight.roundToPx()
                        val child = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                        layout(child.width, child.height) { child.place(0, 0) }
                    }
                    .graphicsLayer {
                        transformOrigin = held?.pivot ?: TransformOrigin.Center
                        scaleX = held?.scale?.value ?: breath.value
                        scaleY = scaleX
                        if (held != null && !held.resize) {
                            val lift = held.lift.value.coerceIn(0f, 1f)
                            translationY = -LauncherDragMotion.liftDistance.toPx() * lift
                            shadowElevation = 16.dp.toPx() * lift
                            shape = outline
                        }
                    },
            ) {
                val layer = if (held == null || effect == null) Modifier else Modifier.graphicsLayer {
                    val amount = when {
                        held.landing -> held.blur.value
                        held.resize -> held.resizeBlur
                        else -> LauncherDragMotion.pickupBlur(held.scale.value, held.pickupScale, size.width)
                    }
                    renderEffect = effect(amount)
                }
                // A changing size must not insert one RuntimeShader per pixel into
                // the scene's cache. The surface owns a single mutable contour here.
                val programs = if (held?.resize == true) null else LocalCampusContourCache.current
                CompositionLocalProvider(LocalCampusContourCache provides programs) {
                    content(slot, Modifier.fillMaxSize(), layer)
                }
                if (editing || handles > 0f) BoxWithConstraints(Modifier.matchParentSize().graphicsLayer {
                    compositingStrategy = if (handles < 0.999f) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
                    alpha = handles
                    scaleX = 0.94f + 0.06f * handles
                    scaleY = scaleX
                }) {
                    CampusEditHandles(
                        item, cards.getValue(item.id).title, editor, items,
                        corner = if (item.size.tall) corner else minOf(maxWidth, maxHeight) / 2f,
                        cardSize = DpSize(maxWidth, maxHeight),
                        config = config, backdrop = backdrop, resizing = held?.resize == true,
                    )
                }
            }
        }
    }
}

private val CampusMoveEasing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

// Full capsules follow the circular end at 45 degrees. Weight 1 selects a
// smoothed junction, so it must not be used as the diagonal's Lp exponent.
private val CampusCardSize.diagonalInset get() = 1f - 0.5f.pow(1f / cornerWeight.coerceAtLeast(2f))

@Composable
private fun CampusEditHandles(
    item: CampusItem,
    title: String,
    editor: CampusCardEditor,
    items: List<CampusItem>,
    corner: Dp,
    cardSize: DpSize,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    resizing: Boolean,
) {
    val visible = items.filterNot { it.hidden }
    val index = visible.indexOf(item)
    val previous = stringResource(R.string.campus_layout_previous)
    val next = stringResource(R.string.campus_layout_next)
    val dimensions = stringResource(R.string.campus_layout_size, if (item.size.wide) 4 else 2, if (item.size.tall) 2 else 1)
    val actions = listOf(-1, 1).mapNotNull { delta ->
        val target = visible.getOrNull(index + delta) ?: return@mapNotNull null
        CustomAccessibilityAction(if (delta == -1) previous else next) {
            editor.arrange(items.moveCard(item.id, target.id))
            true
        }
    }
    val haptic = LocalHapticFeedback.current
    val baked = if (LocalVisualEffects.current.usesGlowMaterials) LocalCampusBakedBackdrop.current else null
    val handleSurface: (@Composable (Modifier, Shape, (() -> Unit)?, @Composable () -> Unit) -> Unit)? =
        baked?.let { source ->
            { surfaceModifier, surfaceShape, onClick, body ->
                CampusGlowEditHandleSurface(source, surfaceModifier, surfaceShape, onClick, body)
            }
        }
    Box(Modifier.fillMaxSize().semantics { stateDescription = dimensions; customActions = actions }) {
        if (item.id != CampusServiceId.Login) {
            val hide = stringResource(R.string.campus_layout_hide, title)
            val anchor = corner * item.size.diagonalInset - 11.dp
            CardRemoveBadge(
                config, backdrop, Modifier.align(Alignment.TopStart).absoluteOffset(anchor, anchor).size(22.dp)
                    .semantics { contentDescription = hide },
                surfaceOverride = handleSurface,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                editor.update(item.id, hidden = true)
            }
        }
        val resize = stringResource(R.string.campus_layout_resize, title)
        // The capsule depends on the full bounds, including during a resize.
        // A tall tile's Lp corner is local and can keep a stable mask.
        CardResizeCornerHandle(
            config, backdrop, if (item.size.tall) DpSize(corner * 2, corner * 2) else cardSize,
            corner, selected = resizing, cardOutline = campusControlShape(corner, item.size.cornerWeight),
            surfaceOverride = handleSurface,
            modifier = Modifier.align(Alignment.BottomEnd).absoluteOffset(4.dp, 4.dp).size(44.dp)
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = resize) {
                    val sizes = CampusCardSize.entries
                    editor.update(item.id, size = sizes[(item.size.ordinal + 1) % sizes.size])
                }.semantics { contentDescription = resize },
        )
    }
}
