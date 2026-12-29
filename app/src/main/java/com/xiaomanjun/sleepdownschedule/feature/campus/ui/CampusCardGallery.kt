package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.sheet.CouiSheetDefaults
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
internal fun CampusToolbarButton(
    backdrop: Backdrop?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val press = rememberCouiPressMotion()
    val touch = rememberCouiTouchMotion(enabled)
    val interaction = remember { MutableInteractionSource() }
    val diameter = 34.dp
    Box(
        modifier = Modifier.size(diameter).graphicsLayer {
            translationX = touch.translationX.value
            translationY = touch.translationY.value
            scaleX = touch.scaleX.value * press.scale.value
            scaleY = touch.scaleY.value * press.scale.value
        }.couiTouchMotion(touch, enabled).couiPressMotion(press, enabled)
            .campusToolbarButtonSurface(backdrop, diameter, enabled)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun CampusLayoutActions(
    editing: Boolean,
    editor: CampusCardEditor,
    available: List<CampusServiceId>,
    backdrop: Backdrop?,
    refreshable: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val tint = CampusControlTokens.TextPrimary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (editing) {
            CampusToolbarButton(backdrop, onClick = { editor.close(false) }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.campus_action_cancel), tint = tint, modifier = Modifier.size(17.dp))
            }
            CampusCouiButton(
                text = stringResource(R.string.campus_layout_done),
                onClick = { editor.close(true) }, backdrop = backdrop, compact = true,
            )
        } else {
            if (refreshable) {
                CampusToolbarButton(backdrop, onClick = onRefresh, enabled = !refreshing) {
                    if (refreshing) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = tint)
                    else Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.campus_home_refresh_all),
                        tint = tint, modifier = Modifier.size(16.dp))
                }
            }
            CampusToolbarButton(backdrop, onClick = { editor.begin(available) }) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.campus_layout_edit), tint = tint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun CampusAddButton(editor: CampusCardEditor, backdrop: Backdrop?) {
    CampusToolbarButton(backdrop, onClick = { editor.showGallery(true) }) {
        Icon(Icons.Rounded.Add, stringResource(R.string.campus_layout_add),
            tint = CampusControlTokens.TextPrimary, modifier = Modifier.size(21.dp))
    }
}

@Composable
internal fun CampusCardGallery(
    editor: CampusCardEditor,
    items: List<CampusItem>,
    cards: Map<CampusServiceId, CampusCardSnapshot>,
    backdrop: Backdrop?,
    preblurred: Boolean,
    bottomInset: Dp,
    maxSheetHeight: Dp,
    observeSampleMotion: () -> Unit,
) {
    val visible = editor.galleryVisible.value
    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    var displayedItems by remember { mutableStateOf(items) }
    if (visible) displayedItems = items
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offscreenPx = sheetHeight.toFloat().coerceAtLeast(1f)
    val dismissDistancePx = minOf(sheetHeight * 0.28f, with(density) { 110.dp.toPx() })
        .coerceAtLeast(with(density) { 64.dp.toPx() })
    val dismissVelocityPx = with(density) { 600.dp.toPx() }
    val scrollState = rememberScrollState()

    val measured = sheetHeight > 0
    LaunchedEffect(visible, measured) {
        if (visible) {
            mounted = true
            if (measured) {
                dragOffsetY.snapTo(0f)
                progress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 420f))
            }
        } else if (mounted) {
            progress.animateTo(0f, spring(dampingRatio = 0.96f, stiffness = 480f))
            dragOffsetY.snapTo(0f)
            sheetHeight = 0
            mounted = false
        }
    }
    if (!visible && !mounted) return

    val textColor = CampusControlTokens.TextPrimary
    val columns = if (density.fontScale > 1.15f) 3 else 4
    val dismissDescription = stringResource(R.string.campus_layout_dismiss)
    val scrimInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }

    val handleDragDelta: (Float) -> Float = { delta ->
        val next = (dragOffsetY.value + delta).coerceAtLeast(0f)
        val consumed = next - dragOffsetY.value
        scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(next) }
        consumed
    }
    val handleDragEnd: (Float) -> Unit = { velocityY ->
        if (visible && (dragOffsetY.value >= dismissDistancePx || velocityY >= dismissVelocityPx)) {
            val remaining = (1f - (dragOffsetY.value / offscreenPx)).coerceIn(0f, 1f)
            scope.launch {
                progress.snapTo(progress.value * remaining)
                dragOffsetY.snapTo(0f)
                editor.showGallery(false)
            }
        } else {
            scope.launch {
                dragOffsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 420f))
            }
        }
    }
    val nestedScroll = remember(visible, offscreenPx, dismissDistancePx, dismissVelocityPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (visible && source == NestedScrollSource.UserInput && available.y < 0f && dragOffsetY.value > 0f) {
                    Offset(0f, handleDragDelta(available.y))
                } else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (visible && source == NestedScrollSource.UserInput && available.y > 0f && !scrollState.canScrollBackward) {
                    Offset(0f, handleDragDelta(available.y))
                } else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) handleDragEnd(available.y)
                return Velocity.Zero
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFraction = (dragOffsetY.value / offscreenPx).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = (progress.value * (1f - dragFraction)).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = 0.56f))
                .then(
                    if (visible) Modifier.clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClickLabel = dismissDescription,
                        onClick = { editor.showGallery(false) },
                    ).semantics { contentDescription = dismissDescription } else Modifier,
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = CouiSheetDefaults.maxWidth)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onSizeChanged { sheetHeight = it.height }
                .graphicsLayer {
                    if (sheetHeight == 0) {
                        alpha = 0f
                    } else {
                        alpha = 1f
                        val hideOffset = (1f - progress.value) * sheetHeight.toFloat()
                        translationY = (hideOffset + dragOffsetY.value).coerceAtLeast(0f)
                    }
                }
                .nestedScroll(nestedScroll)
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = visible,
                    state = rememberDraggableState { delta -> handleDragDelta(delta) },
                    onDragStopped = { velocity -> handleDragEnd(velocity) },
                )
                .clickable(interactionSource = sheetInteraction, indication = null, onClick = {})
                .semantics {
                    if (visible) dismiss {
                        editor.showGallery(false)
                        true
                    }
                },
        ) {
            CampusControlCardSurface(
                backdrop = backdrop,
                preblurred = preblurred,
                controlOutline = true,
                dark = true,
                cornerRadius = CouiSheetDefaults.cornerRadius,
                cornerWeight = CampusControlTokens.CardCornerWeight,
                groupPosition = CampusRowGroupPosition.First,
                groupIndex = 0,
                groupCount = 2,
                interactiveSpotlight = false,
                observeSampleMotion = {
                    observeSampleMotion()
                    progress.value
                    dragOffsetY.value
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState, enabled = visible)
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = bottomInset + 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Color(0x4DFFFFFF)),
                    )
                    Text(
                        stringResource(R.string.campus_layout_add),
                        color = textColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    for (row in displayedItems.filter { it.id != CampusServiceId.Login }.chunked(columns)) {
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { item ->
                                val card = cards.getValue(item.id)
                                val name = stringResource(R.string.campus_layout_restore, card.title)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(if (item.hidden) 1f else 0.38f)
                                        .semantics { contentDescription = name }
                                        .clickable(enabled = visible && item.hidden, role = Role.Button) {
                                            editor.update(item.id, hidden = false)
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        Modifier.size(56.dp).background(textColor.copy(alpha = 0.105f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(card.icon, null, tint = card.accent, modifier = Modifier.size(27.dp))
                                    }
                                    Text(
                                        card.title,
                                        color = textColor,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Text(
                        stringResource(R.string.campus_layout_reset),
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(textColor.copy(alpha = 0.10f))
                            .clickable(enabled = visible, role = Role.Button) {
                                editor.reset(displayedItems.map { it.id })
                            }
                            .padding(horizontal = 20.dp, vertical = 11.dp),
                        color = textColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
