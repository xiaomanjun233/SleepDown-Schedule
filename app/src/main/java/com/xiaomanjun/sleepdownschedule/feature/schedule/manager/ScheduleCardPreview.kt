package com.xiaomanjun.sleepdownschedule.feature.schedule.manager

import androidx.compose.ui.platform.LocalContext
import android.graphics.Bitmap
import android.graphics.drawable.AnimatedVectorDrawable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.R
import kotlin.math.roundToInt

/** Home can occupy the UI thread while recording another timetable. Let the platform
 * animate the dot on RenderThread, independent of the recorder and pager layout. */
@Composable
private fun PreviewLoadingIndicator(modifier: Modifier) {
    val context = LocalContext.current
    val indicator = remember(context) {
        context.getDrawable(R.drawable.schedule_preview_loading) as AnimatedVectorDrawable
    }
    DisposableEffect(indicator) {
        indicator.start()
        onDispose { indicator.stop() }
    }
    Canvas(modifier.size(24.dp)) {
        indicator.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        indicator.draw(drawContext.canvas.nativeCanvas)
    }
}

@Composable
fun ScheduleCarouselCard(
    profile: ScheduleProfileEntity,
    backdrop: Backdrop?,
    snapshot: Bitmap?,
    showLoading: Boolean,
    previewUnavailable: Boolean,
    lowerLayerAmount: Float,
    isCentered: Boolean,
    deleteReveal: Float,
    interactive: Boolean,
    canDelete: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val strings = LocalContext.current.resources
    val haptic = LocalHapticFeedback.current
    val deleteVisible = deleteReveal > 0.05f
    val animatedDepthScale by animateFloatAsState(
        targetValue = if (deleteVisible) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
        label = "schedule-delete-depth"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (deleteVisible) 0.46f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "schedule-delete-overlay"
    )
    val shape = RoundedRectangle(34.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = animatedDepthScale
                scaleY = animatedDepthScale
            }
            .clip(shape)
            .background(Color(0xFF111111))
            .then(
                if (deleteVisible || !interactive) {
                    Modifier
                } else {
                    Modifier.semantics {
                        contentDescription = profile.name
                        onClick(if (isCentered) strings.getString(R.string.home_use) else strings.getString(R.string.home_view)) { onTap(); true }
                        if (isCentered && canDelete) onLongClick(strings.getString(R.string.home_show_delete)) { onLongPress(); true }
                    }.pointerInput(isCentered, canDelete, profile.id) {
                        detectTapGestures(
                            onLongPress = {
                                if (isCentered && canDelete) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPress()
                                }
                            },
                            onTap = { onTap() }
                        )
                    }
                }
            )
    ) {
        // Fade in only the newly available bitmap. Keep one card, outline and input target.
        val previewAlpha by animateFloatAsState(
            targetValue = if (snapshot == null) 0f else 1f,
            animationSpec = tween(120),
            label = "schedule-preview-ready"
        )
        if (snapshot != null) {
            Image(
                bitmap = snapshot.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = previewAlpha },
                contentScale = ContentScale.FillBounds
            )
        } else if (previewUnavailable) {
            androidx.compose.material3.Text(strings.getString(R.string.home_preview_failed), Modifier.align(Alignment.Center), color = Color.White)
        } else if (showLoading) {
            PreviewLoadingIndicator(Modifier.align(Alignment.Center))
        }
        if (overlayAlpha > 0.01f) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = overlayAlpha)))
        }
        // The stack tint and image share the same card outline.
        if (lowerLayerAmount > 0f) {
            Box(Modifier.matchParentSize().background(Color(0xFF7A7A80).copy(alpha = 0.055f * lowerLayerAmount)))
        }
        AnimatedVisibility(
            visible = deleteVisible,
            enter = fadeIn(animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f)) +
                    scaleIn(initialScale = 0.64f, animationSpec = spring(dampingRatio = 0.55f, stiffness = 560f)),
            exit = fadeOut(animationSpec = spring(dampingRatio = 0.86f, stiffness = 620f)) +
                    scaleOut(targetScale = 0.72f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 620f)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            if (backdrop != null) {
                LiquidButton(
                    onClick = onDeleteClick,
                    backdrop = backdrop,
                    modifier = Modifier.size(66.dp),
                    height = 66.dp,
                    tint = Color(0xFFFF453A),
                    surfaceColor = Color(0xFFFF453A).copy(alpha = 0.38f),
                    blurRadius = 12.dp,
                    lensHeight = 34.dp,
                    lensAmount = 46.dp,
                    chromaticAberration = false,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = strings.getString(R.string.home_delete_schedule),
                        modifier = Modifier.size(26.dp),
                        tint = Color.White
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(Capsule())
                        .background(Color(0xFFFF453A).copy(alpha = 0.88f))
                        .clickable(onClick = onDeleteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = strings.getString(R.string.home_delete_schedule),
                        modifier = Modifier.size(26.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}
