package com.xiaomanjun.sleepdownschedule.ui.controls

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.wallpaper.FocusCroppedBitmap
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperCropState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.updateCropStateForGesture
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun WallpaperHeaderButton(
    text: String,
    backdrop: Backdrop?,
    surface: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    if (backdrop != null) {
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = Modifier.width(86.dp),
            isInteractive = enabled,
            height = 40.dp,
            surfaceColor = surface,
            blurRadius = 10.dp,
            lensHeight = 26.dp,
            lensAmount = 34.dp,
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) { Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge) }
    } else {
        Surface(modifier = Modifier.size(86.dp, 40.dp), shape = Capsule(), color = surface, enabled = enabled, onClick = onClick) {
            Box(contentAlignment = Alignment.Center) { Text(text, color = Color.White) }
        }
    }
}

@Composable
internal fun WallpaperGestureCanvas(
    bitmap: Bitmap,
    cropState: WallpaperCropState,
    enabled: Boolean,
    onCropChange: (WallpaperCropState) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val latestCrop by rememberUpdatedState(cropState)
    val latestChange by rememberUpdatedState(onCropChange)
    val elasticScale = remember { Animatable(1f) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .onSizeChanged { containerSize = it }
            .pointerInput(bitmap, containerSize, enabled) {
                if (!enabled) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    if (containerSize.width <= 0 || containerSize.height <= 0) return@detectTransformGestures
                    val proposedScale = latestCrop.scale * zoom
                    latestChange(
                        updateCropStateForGesture(
                            latestCrop,
                            pan,
                            zoom,
                            bitmap.width,
                            bitmap.height,
                            containerSize.width,
                            containerSize.height
                        )
                    )
                    if (proposedScale < 1f || proposedScale > 6f) {
                        val elastic = if (proposedScale < 1f) {
                            (1f - (1f - proposedScale) * 0.16f).coerceAtLeast(0.90f)
                        } else {
                            (1f + (proposedScale / 6f - 1f) * 0.10f).coerceAtMost(1.10f)
                        }
                        scope.launch { elasticScale.snapTo(elastic) }
                        reboundJob?.cancel()
                        reboundJob = scope.launch {
                            delay(75)
                            elasticScale.animateTo(1f, spring(dampingRatio = 0.60f, stiffness = 420f))
                        }
                    }
                }
            }
    ) {
        FocusCroppedBitmap(
            bitmap = bitmap,
            cropState = cropState,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = elasticScale.value
                scaleY = elasticScale.value
            }
        )
    }
}
