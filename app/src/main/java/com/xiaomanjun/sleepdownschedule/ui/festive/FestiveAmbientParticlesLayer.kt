package com.xiaomanjun.sleepdownschedule.ui.festive

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticleDirection
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticlePreset
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticleSpec
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class ParticleItem(
    var baseX: Float = 0f,
    var x: Float = 0f,
    var y: Float = 0f,
    var sizePx: Float = 8f,
    var speedPx: Float = 24f,
    var phase: Float = 0f,
    var rotationRad: Float = 0f,
    var rotationSpeedRad: Float = 0f,
    var colorIndex: Int = 0,
    var alphaT: Float = 0.5f,
)

private fun systemAnimatorScaleZero(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0.001f
}.getOrDefault(false)

/**
 * Lightweight, touch-passthrough, pre-allocated Canvas ambient particle layer.
 * Placed OUTSIDE `HomePageScaffold` / Backdrop producers so particle frames never invalidate
 * Dock or course-card real-time blur layers. Automatically pauses off-screen, behind overlays,
 * in Super Performance mode, or when system animations are disabled.
 */
@Composable
fun FestiveAmbientParticlesLayer(
    running: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = LocalActiveFestiveTheme.current ?: return
    val spec = active.pack.particles ?: return
    if (!active.particlesEnabled || spec.count <= 0) return
    if (AppMaterialPreferences.effectiveSuperPerformance) return

    val context = LocalContext.current
    if (remember(context) { systemAnimatorScaleZero(context) }) return

    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeRunning = running && resumed
    val visibilityAlpha by animateFloatAsState(
        targetValue = if (running) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "FestiveParticlesVisibility",
    )
    if (visibilityAlpha <= 0.005f && !activeRunning) return

    val density = LocalDensity.current
    val pool = remember(spec) { Array(spec.count.coerceIn(1, 32)) { ParticleItem() } }
    val scratchPath = remember { Path() }
    val rng = remember(spec) { Random(spec.hashCode()) }
    var initializedSize by remember(spec) { mutableStateOf(Size.Zero) }
    var elapsedSeconds by remember(spec) { mutableStateOf(0f) }
    var frameTick by remember(spec) { mutableLongStateOf(0L) }

    fun spawn(item: ParticleItem, w: Float, h: Float, initial: Boolean) {
        val minSizePx = with(density) { spec.minSizeDp.dp.toPx() }
        val maxSizePx = with(density) { spec.maxSizeDp.dp.toPx() }
        val minSpeedPx = with(density) { spec.minSpeedDpPerSec.dp.toPx() }
        val maxSpeedPx = with(density) { spec.maxSpeedDpPerSec.dp.toPx() }
        val sz = minSizePx + rng.nextFloat() * (maxSizePx - minSizePx)
        item.sizePx = sz
        item.speedPx = minSpeedPx + rng.nextFloat() * (maxSpeedPx - minSpeedPx)
        item.phase = rng.nextFloat() * (2f * PI.toFloat())
        item.rotationRad = rng.nextFloat() * (2f * PI.toFloat())
        item.rotationSpeedRad = (rng.nextFloat() * 2.6f - 1.3f)
        item.colorIndex = rng.nextInt(16)
        item.alphaT = rng.nextFloat()

        var x = 8f + rng.nextFloat() * (w - 16f).coerceAtLeast(1f)
        val y = when {
            initial -> rng.nextFloat() * h
            spec.direction == FestiveParticleDirection.RISE -> h + sz * 2f
            spec.direction == FestiveParticleDirection.DRIFT -> {
                if (rng.nextBoolean()) {
                    x = -sz * 2f
                    rng.nextFloat() * (h * 0.85f)
                } else {
                    -sz * 2f
                }
            }
            else -> -sz * 2f
        }
        item.baseX = x
        item.x = x
        item.y = y
    }

    LaunchedEffect(activeRunning, spec) {
        if (!activeRunning) return@LaunchedEffect
        var lastNanos = 0L
        val swayAmpPx = with(density) { spec.swayAmplitudeDp.dp.toPx() }
        val twoPiFreq = spec.swayFrequencyHz * 2f * PI.toFloat()
        while (isActive) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nowNanos
                val w = initializedSize.width
                val h = initializedSize.height
                if (w > 1f && h > 1f) {
                    elapsedSeconds += dt
                    val t = elapsedSeconds
                    for (item in pool) {
                        when (spec.direction) {
                            FestiveParticleDirection.RISE -> {
                                item.y -= item.speedPx * dt
                                item.x = item.baseX + sin(t * twoPiFreq + item.phase) * swayAmpPx
                                if (item.y < -item.sizePx * 2f) spawn(item, w, h, initial = false)
                            }
                            FestiveParticleDirection.DRIFT -> {
                                item.baseX += item.speedPx * 0.65f * dt
                                item.y += item.speedPx * 0.35f * dt + sin(t * twoPiFreq + item.phase) * 0.25f
                                item.x = item.baseX
                                if (item.x > w + item.sizePx * 2f || item.y > h + item.sizePx * 2f) {
                                    spawn(item, w, h, initial = false)
                                }
                            }
                            FestiveParticleDirection.FALL -> {
                                item.y += item.speedPx * dt
                                item.x = item.baseX + sin(t * twoPiFreq + item.phase) * swayAmpPx
                                if (item.y > h + item.sizePx * 2f) spawn(item, w, h, initial = false)
                            }
                        }
                        item.rotationRad += item.rotationSpeedRad * dt
                    }
                    frameTick = nowNanos
                }
            }
        }
    }

    val colors = remember(spec, dark) {
        (if (dark) spec.colorsDarkArgb else spec.colorsLightArgb).map(::Color)
    }
    val minAlpha = if (dark) spec.minAlphaDark else spec.minAlphaLight
    val maxAlpha = if (dark) spec.maxAlphaDark else spec.maxAlphaLight

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = visibilityAlpha },
    ) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        if (initializedSize != size) {
            initializedSize = size
            for (item in pool) spawn(item, size.width, size.height, initial = true)
        }
        val topFadePx = 48.dp.toPx()
        val bottomFadePx = 64.dp.toPx()
        val t = elapsedSeconds

        for (i in pool.indices) {
            val item = pool[i]
            val edgeFade = min(1f, min((item.y + 10f) / topFadePx, (size.height - item.y + 10f) / bottomFadePx)).coerceIn(0f, 1f)
            val alpha = (minAlpha + (maxAlpha - minAlpha) * item.alphaT) * edgeFade
            if (alpha <= 0.01f) continue
            val color = colors[item.colorIndex % colors.size]

            withTransform({ translate(item.x, item.y) }) {
                when (spec.preset) {
                    FestiveParticlePreset.SNOWFLAKE -> drawSoftDot(item.sizePx * 0.72f, color, alpha)
                    FestiveParticlePreset.PETAL -> drawPetal(scratchPath, item.sizePx, color, alpha, item.rotationRad)
                    FestiveParticlePreset.LANTERN -> drawLantern(scratchPath, item.sizePx, color, alpha)
                    FestiveParticlePreset.LEAF -> drawLeaf(scratchPath, item.sizePx, color, alpha, item.rotationRad)
                    FestiveParticlePreset.MAPLE -> drawMaple(scratchPath, item.sizePx, color, alpha, item.rotationRad)
                    FestiveParticlePreset.OSMANTHUS -> drawOsmanthus(item.sizePx, color, alpha, item.rotationRad)
                    FestiveParticlePreset.STAR -> drawStar(scratchPath, item.sizePx, color, alpha, item.rotationRad, t)
                    FestiveParticlePreset.CONFETTI -> drawConfetti(scratchPath, item.sizePx, color, alpha, item.rotationRad, i, t)
                    FestiveParticlePreset.DOT -> drawSoftDot(item.sizePx, color, alpha)
                }
            }
        }
    }
}

private fun DrawScope.drawSnowflake(r: Float, color: Color, alpha: Float) {
    if (r < 6.4.dp.toPx()) {
        drawSoftDot(r * 1.05f, color, alpha)
        return
    }
    val strokeW = (r * 0.14f).coerceAtLeast(1.dp.toPx())
    val arm = r * 0.58f
    val branchLen = arm * 0.28f
    for (i in 0 until 6) {
        val a = (i * PI / 3.0).toFloat()
        val ca = cos(a)
        val sa = sin(a)
        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset.Zero,
            end = Offset(ca * arm, sa * arm),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
        val bx = ca * arm * 0.58f
        val by = sa * arm * 0.58f
        val bStart = Offset(bx, by)
        drawLine(
            color = color.copy(alpha = alpha),
            start = bStart,
            end = Offset(bx + cos(a + 0.65f) * branchLen, by + sin(a + 0.65f) * branchLen),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color.copy(alpha = alpha),
            start = bStart,
            end = Offset(bx + cos(a - 0.65f) * branchLen, by + sin(a - 0.65f) * branchLen),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawPetal(path: Path, r: Float, color: Color, alpha: Float, rotRad: Float) {
    val deg = (rotRad * 180f / PI.toFloat())
    val scaleY = 0.72f + 0.28f * sin(rotRad * 1.7f)
    path.reset()
    path.moveTo(0f, r * 0.55f)
    path.quadraticTo(-r * 0.52f, r * 0.10f, -r * 0.18f, -r * 0.52f)
    path.lineTo(0f, -r * 0.34f)
    path.lineTo(r * 0.18f, -r * 0.52f)
    path.quadraticTo(r * 0.52f, r * 0.10f, 0f, r * 0.55f)
    path.close()
    withTransform({
        rotate(deg, pivot = Offset.Zero)
        scale(1f, scaleY, pivot = Offset.Zero)
    }) {
        drawPath(path, color = color, alpha = alpha)
    }
}

private fun DrawScope.drawLantern(path: Path, r: Float, color: Color, alpha: Float) {
    val haloR = r * 1.45f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha * 0.38f), Color.Transparent),
            center = Offset.Zero,
            radius = haloR,
        ),
        radius = haloR,
        center = Offset.Zero,
    )
    path.reset()
    path.moveTo(-r * 0.42f, -r * 0.38f)
    path.quadraticTo(0f, -r * 0.72f, r * 0.42f, -r * 0.38f)
    path.lineTo(r * 0.30f, r * 0.44f)
    path.lineTo(-r * 0.30f, r * 0.44f)
    path.close()
    drawPath(path, color = color, alpha = alpha)
    drawCircle(color = Color(0xFFFFFCE6), radius = r * 0.16f, center = Offset(0f, r * 0.22f), alpha = alpha)
}

private fun DrawScope.drawLeaf(path: Path, r: Float, color: Color, alpha: Float, rotRad: Float) {
    path.reset()
    path.moveTo(-r * 0.65f, 0f)
    path.quadraticTo(0f, -r * 0.30f, r * 0.65f, 0f)
    path.quadraticTo(0f, r * 0.30f, -r * 0.65f, 0f)
    path.close()
    withTransform({ rotate(rotRad * 180f / PI.toFloat(), pivot = Offset.Zero) }) {
        drawPath(path, color = color, alpha = alpha)
    }
}

private fun DrawScope.drawMaple(path: Path, r: Float, color: Color, alpha: Float, rotRad: Float) {
    path.reset()
    path.moveTo(0f, -0.62f * r)
    path.lineTo(0.14f * r, -0.22f * r)
    path.lineTo(0.55f * r, -0.34f * r)
    path.lineTo(0.28f * r, 0.02f * r)
    path.lineTo(0.46f * r, 0.32f * r)
    path.lineTo(0.10f * r, 0.22f * r)
    path.lineTo(0f, 0.56f * r)
    path.lineTo(-0.10f * r, 0.22f * r)
    path.lineTo(-0.46f * r, 0.32f * r)
    path.lineTo(-0.28f * r, 0.02f * r)
    path.lineTo(-0.55f * r, -0.34f * r)
    path.lineTo(-0.14f * r, -0.22f * r)
    path.close()
    withTransform({ rotate(rotRad * 180f / PI.toFloat(), pivot = Offset.Zero) }) {
        drawPath(path, color = color, alpha = alpha)
    }
}

private fun DrawScope.drawOsmanthus(r: Float, color: Color, alpha: Float, rotRad: Float) {
    withTransform({ rotate(rotRad * 180f / PI.toFloat(), pivot = Offset.Zero) }) {
        for (i in 0 until 4) {
            val a = (i * PI / 2.0).toFloat()
            drawCircle(
                color = color,
                radius = r * 0.22f,
                center = Offset(cos(a) * r * 0.26f, sin(a) * r * 0.26f),
                alpha = alpha,
            )
        }
    }
}

private fun DrawScope.drawStar(path: Path, r: Float, color: Color, alpha: Float, rotRad: Float, t: Float) {
    val twinkle = (0.65f + 0.35f * sin(t * 2.4f + rotRad * 3f)).coerceIn(0.2f, 1f)
    val o = r * 0.56f
    val inner = r * 0.16f
    path.reset()
    path.moveTo(0f, -o)
    path.quadraticTo(inner, -inner, o, 0f)
    path.quadraticTo(inner, inner, 0f, o)
    path.quadraticTo(-inner, inner, -o, 0f)
    path.quadraticTo(-inner, -inner, 0f, -o)
    path.close()
    withTransform({ rotate(rotRad * 54f / PI.toFloat(), pivot = Offset.Zero) }) {
        drawPath(path, color = color, alpha = alpha * twinkle)
    }
}

private fun DrawScope.drawConfetti(path: Path, r: Float, color: Color, alpha: Float, rotRad: Float, index: Int, t: Float) {
    if (index % 3 == 0) {
        drawStar(path, r * 1.15f, color, alpha, rotRad, t)
        return
    }
    withTransform({ rotate(rotRad * 180f / PI.toFloat(), pivot = Offset.Zero) }) {
        drawRect(
            color = color,
            topLeft = Offset(-r * 0.45f, -r * 0.16f),
            size = Size(r * 0.90f, r * 0.32f),
            alpha = alpha,
        )
    }
}

private fun DrawScope.drawSoftDot(r: Float, color: Color, alpha: Float) {
    val rad = (r * 0.65f).coerceAtLeast(1.5f)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.55f to color.copy(alpha = alpha * 0.85f),
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = rad,
        ),
        radius = rad,
        center = Offset.Zero,
    )
}
