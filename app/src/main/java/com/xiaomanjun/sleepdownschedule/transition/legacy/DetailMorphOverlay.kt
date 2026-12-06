package com.xiaomanjun.sleepdownschedule.transition.legacy

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.ui.settings.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val BackgroundOpenEasing = CubicBezierEasing(0.3f, 0.72f, 0.2f, 1.0f)
val BackgroundExitEasing = CubicBezierEasing(0.3f, 0.65f, 0.35f, 1.0f)

const val BACKGROUND_OPEN_DURATION = 520
const val BACKGROUND_EXIT_DURATION = 370
private const val DETAIL_MOTION_BLUR_MAX_DP = 8f

internal fun detailMotionBlurRadiusDp(progress: Float): Float {
    val normalized = progress.coerceIn(0f, 1f)
    if (normalized <= 0.001f || normalized >= 0.999f) return 0f
    return (sin(PI * normalized).toFloat() * DETAIL_MOTION_BLUR_MAX_DP)
        .coerceIn(0f, DETAIL_MOTION_BLUR_MAX_DP)
}

sealed interface DetailMorphState {
    data object Idle : DetailMorphState
    data object Capturing : DetailMorphState
    data object Opening : DetailMorphState
    data object Opened : DetailMorphState
    data object Closing : DetailMorphState
}

data class DetailMorphRequest(
    val scheduleId: Int,
    val sourceBounds: Rect,
    val backgroundSnapshot: Bitmap,
    val sourceCardSnapshot: Bitmap
)

data class DetailMorphValues(
    val backgroundAlpha: Float,
    val sourceSnapshotAlpha: Float,
    val contentAlpha: Float,
    val translationX: Float,
    val translationY: Float,
    val scale: Float,
    val clipBottom: Float,
    val progress: Float
)

private class DetailMorphClipShape(
    private val screenWidth: Float,
    private val screenCornerRadiusPx: Float,
    private val sourceCornerRadiusPx: Float,
    private val morphValues: State<DetailMorphValues>
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val state = morphValues.value
        val radiusPx = if (state.progress >= 1f) {
            0f
        } else {
            sourceCornerRadiusPx +
                (screenCornerRadiusPx - sourceCornerRadiusPx) * state.progress
        }
        val compensatedRadiusDp = (radiusPx / state.scale / density.density).dp
        return RoundedRectangle(compensatedRadiusDp).createOutline(
            size = Size(
                width = screenWidth,
                height = state.clipBottom.coerceAtLeast(1f)
            ),
            layoutDirection = layoutDirection,
            density = density
        )
    }
}

@Composable
fun DetailScheduleMorphOverlay(
    request: DetailMorphRequest,
    onMorphStateChange: (DetailMorphState) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (exitCommitRequest: Int, requestToolbarBack: () -> Unit, onExitCommitFinished: (Boolean) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val morphProgress = remember(request) { Animatable(0f) }
    val backgroundScale = remember(request) { Animatable(1f) }
    var blurredBackground by remember(request) { mutableStateOf<Bitmap?>(null) }
    val closing = remember(request) { mutableStateOf(false) }
    var exitCommitRequest by remember(request) { mutableIntStateOf(0) }
    val motion = SharedViewFallbackMotion

    fun close() {
        if (closing.value) return
        closing.value = true
        onMorphStateChange(DetailMorphState.Closing)
        scope.launch {
            coroutineScope {
                launch {
                    backgroundScale.animateTo(
                        targetValue = 1f,
                        animationSpec = motion.backgroundClose
                    )
                }
                launch {
                    morphProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = motion.close
                    )
                }
            }
            onFinished()
        }
    }

    BackHandler(enabled = !closing.value) {
        exitCommitRequest++
    }

    LaunchedEffect(request) {
        onMorphStateChange(DetailMorphState.Opening)
        // Compose, measure and record the real settings page while it is still alpha 0.
        // Creating the backdrop-heavy page after p > 0.1 caused a large mid-animation frame.
        withFrameNanos { }
        withFrameNanos { }
        blurredBackground = withContext(Dispatchers.Default) { blurSeamlessBackdrop(request.backgroundSnapshot) }
        if (closing.value) return@LaunchedEffect
        coroutineScope {
            launch {
                backgroundScale.animateTo(
                    targetValue = 1.08f,
                    animationSpec = motion.backgroundOpen
                )
            }
            launch {
                morphProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = motion.open
                )
            }
        }
        onMorphStateChange(DetailMorphState.Opened)
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screenWidth = with(density) { maxWidth.toPx() }
        val screenHeight = with(density) { maxHeight.toPx() }
        val source = request.sourceBounds
        val pageColor = MaterialTheme.colorScheme.background
        val sourceColor = remember(request.sourceCardSnapshot, pageColor) {
            Color(transitionBottomSurfaceColor(request.sourceCardSnapshot, pageColor.toArgb()))
        }
        val sourcePixels = remember(request.sourceCardSnapshot, source, density.density) {
            SeamlessSourcePixels(request.sourceCardSnapshot, source, source.height / 2f, density.density)
        }
        val morphValues = remember(request, screenWidth, screenHeight) {
            val viewport = Rect(0f, 0f, screenWidth, screenHeight)
            derivedStateOf {
                val progress = morphProgress.value
                val p = progress.coerceIn(0f, 1f)
                val backgroundAlpha = (p * 0.5f).coerceIn(0f, 0.5f)
                val sourceSnapshotAlpha = if (p < 0.25f) 1f else 0f
                val contentAlpha = seamlessDestinationAlpha(p)
                val rect = sharedViewRect(source, viewport, progress, seamlessPageTravel(source, viewport, p))
                val scale = (rect.width / screenWidth).coerceAtLeast(0.001f)
                DetailMorphValues(
                    backgroundAlpha = backgroundAlpha,
                    sourceSnapshotAlpha = sourceSnapshotAlpha,
                    contentAlpha = contentAlpha,
                    translationX = rect.center.x - viewport.center.x,
                    translationY = rect.top,
                    scale = scale,
                    clipBottom = rect.height / scale,
                    progress = p
                )
            }
        }
        val values by morphValues
        // Threshold booleans are derived so composition only invalidates when they flip,
        // instead of on every animation frame that merely changes the float values.
        val showSourceSnapshot by remember(morphValues) {
            derivedStateOf { morphValues.value.sourceSnapshotAlpha > 0f }
        }
        val morphStillAnimating by remember(morphValues, morphProgress) {
            derivedStateOf { morphProgress.isRunning || morphValues.value.progress < 0.999f }
        }
        val animatedClipShape = remember(request, screenWidth, morphValues) {
            DetailMorphClipShape(
                screenWidth = screenWidth,
                screenCornerRadiusPx = with(density) { 32.dp.toPx() },
                sourceCornerRadiusPx = source.height / 2f,
                morphValues = morphValues
            )
        }

        SeamlessPageBackdrop(request.backgroundSnapshot, blurredBackground, { backgroundScale.value }, Modifier.fillMaxSize())

        Box(
            Modifier
                .fillMaxSize()
                // drawBehind defers the scrim alpha read to the draw phase, so the fade
                // no longer recomposes this subtree every frame. Rendering is identical.
                .drawBehind {
                    drawRect(Color.Black.copy(alpha = morphValues.value.backgroundAlpha))
                }
                .pointerInput(request) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = values.scale
                    scaleY = values.scale
                    translationX = values.translationX
                    translationY = values.translationY
                    shape = animatedClipShape
                    clip = values.progress < 1f
                    renderEffect = platformBlurRenderEffect(
                        detailMotionBlurRadiusDp(values.progress) * density.density
                    )
                }.drawBehind {
                    drawRect(lerp(sourceColor, pageColor, seamlessSurfaceMix(values.progress)))
                    if (showSourceSnapshot) {
                        drawIntoCanvas { sourcePixels.draw(it.nativeCanvas, Rect(Offset.Zero, Size(size.width, values.clipBottom))) }
                    }
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = values.contentAlpha }
            ) {
                content(
                    exitCommitRequest,
                    { exitCommitRequest++ },
                    { saved -> if (saved) close() }
                )
            }
        }
        if (morphStillAnimating || closing.value) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(request, closing.value) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}
