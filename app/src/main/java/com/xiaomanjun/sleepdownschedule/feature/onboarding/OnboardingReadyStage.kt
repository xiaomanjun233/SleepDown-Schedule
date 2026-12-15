package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.os.Build
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.button.rememberCouiCapsuleMaterial
import com.itos.coui.shape.CouiShape
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.glass.couiIlluminatedCapsuleMaterial
import com.xiaomanjun.sleepdownschedule.backdrop.retainBackdropSources
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ReadyDurationMillis = 4_400f
private const val ReadyDriftCycleMillis = 7_200f

@Composable
internal fun OnboardingReadyStage(
    opening: Boolean,
    reducedMotion: Boolean,
    sharedBackdrop: LayerBackdrop?,
    rehearsalPreview: Boolean = false,
    onEntranceFinished: (() -> Unit)? = null,
    onReveal: ((Rect?) -> Unit)? = null,
    onContinue: (View?) -> Unit,
) {
    var revealTriggered by remember { mutableStateOf(false) }
    if (revealTriggered) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val readyClock = remember(rehearsalPreview) {
        Animatable(
            when {
                rehearsalPreview -> 500f
                reducedMotion -> ReadyDurationMillis
                else -> 0f
            },
        )
    }
    var driftPhase by remember { mutableFloatStateOf(0f) }
    val reportEntranceFinished by rememberUpdatedState(onEntranceFinished)
    val animateIdleDrift = onReveal == null && !rehearsalPreview

    LaunchedEffect(lifecycle, reducedMotion, opening, rehearsalPreview) {
        if (opening) return@LaunchedEffect
        if (rehearsalPreview) {
            readyClock.snapTo(500f)
            reportEntranceFinished?.invoke()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (reducedMotion) {
                readyClock.snapTo(ReadyDurationMillis)
            } else {
                val remaining = (ReadyDurationMillis - readyClock.value).roundToInt()
                if (remaining > 0) {
                    readyClock.animateTo(ReadyDurationMillis, tween(remaining, easing = LinearEasing))
                }
            }
            reportEntranceFinished?.invoke()
        }
    }

    LaunchedEffect(lifecycle, reducedMotion, opening, animateIdleDrift) {
        if (reducedMotion || opening || !animateIdleDrift) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = withFrameNanos { it }
            while (true) {
                withFrameNanos { time ->
                    val delta = (time - previous).coerceAtLeast(0L)
                    driftPhase = (driftPhase + delta / (ReadyDriftCycleMillis * 1_000_000f)) % 1f
                    previous = time
                }
            }
        }
    }

    val readyLabel = "一切准备就绪"
    val visibleChars by remember(readyClock, reducedMotion) {
        derivedStateOf {
            val progress = if (reducedMotion) 1f else smoothSegment(readyClock.value, 180f, 820f)
            (readyLabel.length * progress).roundToInt().coerceIn(0, readyLabel.length)
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Multi-depth optical light-particle bursts + floating bokeh motes over the shared rainbow backdrop
        LightParticleCelebrationCanvas(
            elapsedMillis = { readyClock.value },
            driftPhase = { if (animateIdleDrift) driftPhase else readyClock.value / ReadyDriftCycleMillis },
            reducedMotion = reducedMotion,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.32f))

            Column(
                modifier = Modifier.graphicsLayer {
                    val logoAlpha = if (reducedMotion) 1f else OnboardingTokens.TransitionEasing.transform(
                        segment(readyClock.value, 120f, 640f),
                    )
                    val logoScale = lerp(0.90f, 1f, logoAlpha)
                    alpha = logoAlpha
                    scaleX = logoScale
                    scaleY = logoScale
                    translationY = lerp(16.dp.toPx(), 0f, logoAlpha)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val context = LocalContext.current
                val chosenIconRes = remember(context) { currentIconResId(context, darkTheme = false) }
                Image(
                    painter = painterResource(chosenIconRes),
                    contentDescription = null,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CouiShape(17.dp, 2f)),
                )
                BasicText(
                    text = "SleepDown课程表",
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        color = OnboardingTokens.PrimaryText,
                        fontSize = 31.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = (-0.5).sp,
                    ),
                )
            }

            Spacer(Modifier.weight(0.46f))

            Box(
                modifier = Modifier.height(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (visibleChars > 0) {
                    BasicText(
                        text = readyLabel.substring(0, visibleChars),
                        style = TextStyle(
                            color = OnboardingTokens.PrimaryText,
                            fontSize = 24.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.SansSerif,
                        ),
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            val lightMaterial = if (sharedBackdrop != null && Build.VERSION.SDK_INT >= 31) {
                retainBackdropSources(sharedBackdrop)
                couiIlluminatedCapsuleMaterial(sharedBackdrop, CouiButtonDefaults.shape)
            } else Modifier
            val interactionSource = remember { MutableInteractionSource() }
            val capsuleSurface = rememberCouiCapsuleMaterial(
                dark = false,
                enabled = !opening,
                style = CouiButtonStyle.Secondary,
                colors = CouiButtonDefaults.secondaryColors(dark = false, material = true).copy(
                    surface = Color.White.copy(alpha = 0.80f),
                    content = OnboardingTokens.PrimaryText,
                ),
                shape = CouiButtonDefaults.shape,
                backgroundModifier = lightMaterial,
                source = interactionSource,
            )

            val buttonEntrance = Modifier
                .padding(bottom = 52.dp)
                .graphicsLayer {
                    val buttonReveal = if (reducedMotion) 1f else OnboardingTokens.TransitionEasing.transform(
                        segment(readyClock.value, 280f, 780f),
                    )
                    alpha = buttonReveal
                    translationY = lerp(22.dp.toPx(), 0f, buttonReveal)
                    val s = lerp(0.92f, 1f, buttonReveal)
                    scaleX = s
                    scaleY = s
                }
            val readyCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
            val button: @Composable (View?) -> Unit = { source ->
                Box(
                    modifier = Modifier
                        .size(width = 156.dp, height = 74.dp)
                        .then(if (onReveal == null) Modifier else Modifier.onGloballyPositioned {
                            readyCoordinates[0] = it
                        })
                        .shadow(10.dp, CouiButtonDefaults.shape, clip = false, ambientColor = Color(0x18000000), spotColor = Color(0x18000000))
                        .then(capsuleSurface)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            enabled = !opening,
                            onClick = {
                                if (onReveal == null) {
                                    onContinue(source.takeUnless { reducedMotion })
                                } else {
                                    val bounds = readyCoordinates[0]
                                        ?.takeIf { !reducedMotion && it.isAttached }
                                        ?.boundsInWindow()
                                    revealTriggered = true
                                    onReveal(bounds)
                                }
                            },
                        )
                        .semantics { contentDescription = "进入课表" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = OnboardingTokens.PrimaryText,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            if (onReveal == null) {
                LiveTransitionButton(modifier = buttonEntrance, content = button)
            } else {
                Box(buttonEntrance) { button(null) }
            }
        }
    }
}

private enum class ParticleKind {
    BokehOrb,
    LuminousBead,
    StarGlint,
}

private data class BurstParticle(
    val angle: Float,
    val speedScale: Float,
    val lifeEnd: Float,
    val sizeDp: Float,
    val colorIndex: Int,
    val kind: ParticleKind,
    val shimmerPhase: Float,
    val shimmerFreq: Float,
    val driftBiasX: Float,
    val gravityScale: Float,
)

private data class LightBurstCluster(
    val centerX: Float,
    val centerY: Float,
    val startMs: Float,
    val durationMs: Float,
    val radiusScale: Float,
    val paletteIndices: IntArray,
    val particles: List<BurstParticle>,
)

private data class AmbientLightMote(
    val baseX: Float,
    val baseY: Float,
    val sizeDp: Float,
    val colorIndex: Int,
    val kind: ParticleKind,
    val phaseOffset: Float,
    val swayX: Float,
    val riseY: Float,
    val peakAlpha: Float,
)

private val LightParticlePalette = listOf(
    Color(0xFF38BDF8), // 0: Crystal Sky
    Color(0xFF818CF8), // 1: Iris Periwinkle
    Color(0xFFA855F7), // 2: Soft Orchid
    Color(0xFFF472B6), // 3: Rose Quartz
    Color(0xFFFB923C), // 4: Warm Apricot
    Color(0xFFFBBF24), // 5: Champagne Gold
    Color(0xFF34D399), // 6: Mint Pearl
    Color(0xFFFFFFFF), // 7: Pure Pearl Core
)

private fun seededUnit(seed: Int, index: Int, salt: Int): Float {
    val raw = sin((seed * 12.9898 + index * 78.233 + salt * 37.719)) * 43758.5453
    return (raw - floor(raw)).toFloat()
}

private fun buildBurstCluster(
    centerX: Float,
    centerY: Float,
    startMs: Float,
    durationMs: Float,
    radiusScale: Float,
    paletteIndices: IntArray,
    count: Int,
    seed: Int,
): LightBurstCluster {
    val particles = List(count) { i ->
        val layerRoll = seededUnit(seed, i, 6)
        val kind = when {
            layerRoll < 0.22f -> ParticleKind.BokehOrb
            layerRoll < 0.72f -> ParticleKind.LuminousBead
            else -> ParticleKind.StarGlint
        }
        val angleJitter = (seededUnit(seed, i, 1) - 0.5f) * 0.42f
        val angle = (2.0 * PI * i / count).toFloat() + angleJitter
        val speedScale = when (kind) {
            ParticleKind.BokehOrb -> 0.35f + 0.55f * seededUnit(seed, i, 2)
            ParticleKind.LuminousBead -> 0.55f + 0.65f * seededUnit(seed, i, 2)
            ParticleKind.StarGlint -> 0.48f + 0.72f * seededUnit(seed, i, 2)
        }
        val sizeDp = when (kind) {
            ParticleKind.BokehOrb -> 8.5f + 10.5f * seededUnit(seed, i, 5)
            ParticleKind.LuminousBead -> 3.0f + 3.4f * seededUnit(seed, i, 5)
            ParticleKind.StarGlint -> 4.2f + 4.4f * seededUnit(seed, i, 5)
        }
        val colorPick = paletteIndices[(i + (seededUnit(seed, i, 7) * paletteIndices.size).toInt()) % paletteIndices.size]
        BurstParticle(
            angle = angle,
            speedScale = speedScale,
            lifeEnd = 0.66f + 0.34f * seededUnit(seed, i, 3),
            sizeDp = sizeDp,
            colorIndex = colorPick,
            kind = kind,
            shimmerPhase = seededUnit(seed, i, 4) * (2f * PI.toFloat()),
            shimmerFreq = 10f + 12f * seededUnit(seed, i, 8),
            driftBiasX = (seededUnit(seed, i, 9) - 0.5f) * 18f,
            gravityScale = when (kind) {
                ParticleKind.BokehOrb -> -0.18f // Background bokeh floats gently upward
                ParticleKind.LuminousBead -> 0.48f
                ParticleKind.StarGlint -> 0.26f
            },
        )
    }
    return LightBurstCluster(
        centerX = centerX,
        centerY = centerY,
        startMs = startMs,
        durationMs = durationMs,
        radiusScale = radiusScale,
        paletteIndices = paletteIndices,
        particles = particles,
    )
}

private val ReadyLightBursts: List<LightBurstCluster> = listOf(
    // Primary luminous burst radiating softly behind the hero emblem
    buildBurstCluster(
        centerX = 0.50f, centerY = 0.34f,
        startMs = 110f, durationMs = 2_450f, radiusScale = 0.36f,
        paletteIndices = intArrayOf(0, 1, 2, 5, 7),
        count = 54, seed = 19,
    ),
    // Upper-right warm gold & rose prism bloom
    buildBurstCluster(
        centerX = 0.77f, centerY = 0.22f,
        startMs = 420f, durationMs = 2_250f, radiusScale = 0.25f,
        paletteIndices = intArrayOf(3, 4, 5, 7),
        count = 36, seed = 47,
    ),
    // Upper-left sky & orchid starlight bloom
    buildBurstCluster(
        centerX = 0.22f, centerY = 0.27f,
        startMs = 760f, durationMs = 2_250f, radiusScale = 0.24f,
        paletteIndices = intArrayOf(0, 2, 6, 7),
        count = 36, seed = 83,
    ),
    // Mid-right mint & azure whisper burst
    buildBurstCluster(
        centerX = 0.79f, centerY = 0.45f,
        startMs = 1_260f, durationMs = 2_150f, radiusScale = 0.21f,
        paletteIndices = intArrayOf(0, 1, 6, 7),
        count = 30, seed = 137,
    ),
    // Mid-left violet & champagne echo burst
    buildBurstCluster(
        centerX = 0.20f, centerY = 0.48f,
        startMs = 1_680f, durationMs = 2_150f, radiusScale = 0.21f,
        paletteIndices = intArrayOf(2, 3, 5, 7),
        count = 30, seed = 193,
    ),
)

private val AmbientLightMotes: List<AmbientLightMote> = List(26) { i ->
    val isBokeh = i % 3 == 0
    val isStar = i % 3 == 1
    // Frame the hero area without cluttering the center text
    val sideX = if (i % 2 == 0) {
        0.08f + 0.30f * seededUnit(311, i, 1)
    } else {
        0.62f + 0.30f * seededUnit(311, i, 1)
    }
    val baseY = 0.14f + 0.56f * seededUnit(311, i, 2)
    AmbientLightMote(
        baseX = sideX,
        baseY = baseY,
        sizeDp = when {
            isBokeh -> 10f + 12f * seededUnit(311, i, 3)
            isStar -> 4.2f + 3.6f * seededUnit(311, i, 3)
            else -> 2.4f + 2.2f * seededUnit(311, i, 3)
        },
        colorIndex = i % (LightParticlePalette.size - 1),
        kind = when {
            isBokeh -> ParticleKind.BokehOrb
            isStar -> ParticleKind.StarGlint
            else -> ParticleKind.LuminousBead
        },
        phaseOffset = seededUnit(311, i, 4) * (2f * PI.toFloat()),
        swayX = (8f + 14f * seededUnit(311, i, 5)) * if (i % 2 == 0) 1f else -1f,
        riseY = 10f + 16f * seededUnit(311, i, 6),
        peakAlpha = when {
            isBokeh -> 0.22f
            isStar -> 0.58f
            else -> 0.44f
        },
    )
}

/**
 * Multi-layered optical light-particle celebration:
 * - Soft luminous core bloom + translucent prism halo on each burst
 * - Depth-of-field bokeh orbs, glowing radial beads with ghostly trailing beads, and 4-point starlight glints
 * - Continuous gently drifting ambient light motes so the ready stage breathes with refined radiance
 * All brushes and paths are pre-allocated once for zero per-frame GC churn.
 */
@Composable
private fun LightParticleCelebrationCanvas(
    elapsedMillis: () -> Float,
    driftPhase: () -> Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    // Pre-build unit-radius optical radial brushes once (scaled via canvas transform per particle).
    val beadBrushes = remember {
        LightParticlePalette.map { color ->
            val core = lerpColor(color, Color.White, 0.72f)
            Brush.radialGradient(
                0.00f to Color.White,
                0.24f to core.copy(alpha = 0.94f),
                0.52f to color.copy(alpha = 0.54f),
                0.78f to color.copy(alpha = 0.14f),
                1.00f to Color.Transparent,
                center = Offset.Zero,
                radius = 1f,
            )
        }
    }
    val bokehBrushes = remember {
        LightParticlePalette.map { color ->
            Brush.radialGradient(
                0.00f to Color.White.copy(alpha = 0.55f),
                0.35f to color.copy(alpha = 0.36f),
                0.72f to color.copy(alpha = 0.14f),
                1.00f to Color.Transparent,
                center = Offset.Zero,
                radius = 1f,
            )
        }
    }
    val unitStarPath = remember {
        Path().apply {
            val inner = 0.19f
            moveTo(0f, -1f)
            quadraticTo(inner * 0.38f, -inner * 0.38f, 1f, 0f)
            quadraticTo(inner * 0.38f, inner * 0.38f, 0f, 1f)
            quadraticTo(-inner * 0.38f, inner * 0.38f, -1f, 0f)
            quadraticTo(-inner * 0.38f, -inner * 0.38f, 0f, -1f)
            close()
        }
    }

    Canvas(modifier = modifier) {
        if (reducedMotion) return@Canvas
        val t = elapsedMillis()
        val drift = driftPhase()

        ReadyLightBursts.forEach { cluster ->
            drawLightParticleBurst(
                cluster = cluster,
                elapsedMs = t,
                beadBrushes = beadBrushes,
                bokehBrushes = bokehBrushes,
                unitStarPath = unitStarPath,
            )
        }

        val ambientReveal = smoothSegment(t, 420f, 1_350f)
        if (ambientReveal > 0.01f) {
            val angle = drift * 2f * PI.toFloat()
            AmbientLightMotes.forEach { mote ->
                val pulse = 0.32f + 0.68f * (0.5f + 0.5f * sin(angle + mote.phaseOffset))
                val alpha = mote.peakAlpha * pulse * ambientReveal
                if (alpha <= 0.01f) return@forEach
                val cx = size.width * mote.baseX + sin(angle + mote.phaseOffset) * mote.swayX.dp.toPx()
                val cy = size.height * mote.baseY + cos(angle * 0.5f + mote.phaseOffset) * mote.riseY.dp.toPx()
                val r = mote.sizeDp.dp.toPx() * (0.78f + 0.28f * pulse)
                when (mote.kind) {
                    ParticleKind.BokehOrb -> drawScaledGlow(bokehBrushes[mote.colorIndex], Offset(cx, cy), r, alpha)
                    ParticleKind.LuminousBead -> drawScaledGlow(beadBrushes[mote.colorIndex], Offset(cx, cy), r, alpha)
                    ParticleKind.StarGlint -> drawStarlightGlint(
                        center = Offset(cx, cy),
                        radius = r,
                        color = LightParticlePalette[mote.colorIndex],
                        glowBrush = bokehBrushes[mote.colorIndex],
                        unitStarPath = unitStarPath,
                        alpha = alpha,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLightParticleBurst(
    cluster: LightBurstCluster,
    elapsedMs: Float,
    beadBrushes: List<Brush>,
    bokehBrushes: List<Brush>,
    unitStarPath: Path,
) {
    val localMs = elapsedMs - cluster.startMs
    if (localMs <= 0f || localMs >= cluster.durationMs) return

    val u = (localMs / cluster.durationMs).coerceIn(0f, 1f)
    val origin = Offset(size.width * cluster.centerX, size.height * cluster.centerY)
    val maxRadius = size.minDimension * cluster.radiusScale
    val drag = 2.65f
    val gravityPx = 34.dp.toPx()
    val timeSec = u * 1.65f

    // Ethereal luminous ignition bloom + whisper-thin expanding crystal halo
    val bloomAlpha = smoothSegment(u, 0f, 0.06f) * (1f - smoothSegment(u, 0.08f, 0.36f))
    if (bloomAlpha > 0.01f) {
        val bloomR = maxRadius * lerp(0.16f, 0.72f, smoothSegment(u, 0f, 0.36f))
        drawScaledGlow(bokehBrushes[cluster.paletteIndices[0]], origin, bloomR, bloomAlpha * 0.58f)
        drawScaledGlow(bokehBrushes[7], origin, bloomR * 0.45f, bloomAlpha * 0.72f)
    }
    val ringAlpha = smoothSegment(u, 0.01f, 0.08f) * (1f - smoothSegment(u, 0.14f, 0.48f)) * 0.22f
    if (ringAlpha > 0.008f) {
        val ringR = maxRadius * lerp(0.06f, 0.88f, 1f - (1f - u) * (1f - u))
        drawCircle(
            color = LightParticlePalette[cluster.paletteIndices[0]].copy(alpha = ringAlpha),
            radius = ringR,
            center = origin,
            style = Stroke(width = lerp(2.2.dp.toPx(), 0.7.dp.toPx(), u)),
        )
    }

    fun posAt(p: BurstParticle, sec: Float): Offset {
        val tSafe = sec.coerceAtLeast(0f)
        val factor = (1f - exp(-drag * tSafe)) / drag
        val speed = maxRadius * drag * p.speedScale
        val vx = cos(p.angle) * speed
        val vy = sin(p.angle) * speed - maxRadius * 0.10f
        val gentleSway = sin(tSafe * 4.2f + p.shimmerPhase) * p.driftBiasX.dp.toPx() * (tSafe * 0.35f)
        return Offset(
            origin.x + vx * factor + gentleSway,
            origin.y + vy * factor + 0.5f * gravityPx * p.gravityScale * tSafe * tSafe,
        )
    }

    cluster.particles.forEach { p ->
        if (u >= p.lifeEnd) return@forEach
        val life = (u / p.lifeEnd).coerceIn(0f, 1f)
        val fadeIn = smoothSegment(life, 0f, 0.09f)
        val fadeOut = 1f - smoothSegment(life, 0.44f, 1f)
        val shimmer = 0.62f + 0.38f * sin(p.shimmerPhase + timeSec * p.shimmerFreq)
        val baseAlpha = fadeIn * fadeOut * shimmer
        if (baseAlpha <= 0.012f) return@forEach

        val pos = posAt(p, timeSec)
        val baseRadius = p.sizeDp.dp.toPx() * lerp(0.68f, 1.08f, fadeIn) * (1f - 0.32f * life)

        when (p.kind) {
            ParticleKind.BokehOrb -> {
                // Soft translucent depth-of-field light orb
                drawScaledGlow(bokehBrushes[p.colorIndex], pos, baseRadius, baseAlpha * 0.42f)
            }
            ParticleKind.LuminousBead -> {
                // 2 ghostly trailing light beads instead of hard strokes -> silky optical trail
                if (life < 0.72f) {
                    val trail1 = posAt(p, timeSec - 0.048f)
                    val trail2 = posAt(p, timeSec - 0.096f)
                    drawScaledGlow(beadBrushes[p.colorIndex], trail2, baseRadius * 0.56f, baseAlpha * 0.24f)
                    drawScaledGlow(beadBrushes[p.colorIndex], trail1, baseRadius * 0.78f, baseAlpha * 0.46f)
                }
                // Soft colored aura + crisp luminous optical bead
                drawScaledGlow(bokehBrushes[p.colorIndex], pos, baseRadius * 2.15f, baseAlpha * 0.38f)
                drawScaledGlow(beadBrushes[p.colorIndex], pos, baseRadius, baseAlpha * 0.94f)
            }
            ParticleKind.StarGlint -> {
                drawStarlightGlint(
                    center = pos,
                    radius = baseRadius,
                    color = LightParticlePalette[p.colorIndex],
                    glowBrush = bokehBrushes[p.colorIndex],
                    unitStarPath = unitStarPath,
                    alpha = baseAlpha * 0.92f,
                )
            }
        }
    }
}

private fun DrawScope.drawScaledGlow(
    brush: Brush,
    center: Offset,
    radius: Float,
    alpha: Float,
) {
    if (radius <= 0.5f || alpha <= 0.005f) return
    withTransform({
        translate(center.x, center.y)
        scale(radius, radius, Offset.Zero)
    }) {
        drawCircle(brush = brush, radius = 1f, center = Offset.Zero, alpha = alpha.coerceIn(0f, 1f))
    }
}

private fun DrawScope.drawStarlightGlint(
    center: Offset,
    radius: Float,
    color: Color,
    glowBrush: Brush,
    unitStarPath: Path,
    alpha: Float,
) {
    if (radius <= 0.5f || alpha <= 0.005f) return
    // Soft luminous halo behind the 4-point star
    drawScaledGlow(glowBrush, center, radius * 1.9f, alpha * 0.52f)
    // Crisp diamond starlight silhouette + white-hot pinpoint center
    withTransform({
        translate(center.x, center.y)
        scale(radius, radius, Offset.Zero)
    }) {
        drawPath(unitStarPath, color = color.copy(alpha = (alpha * 0.86f).coerceIn(0f, 1f)))
    }
    withTransform({
        translate(center.x, center.y)
        scale(radius * 0.58f, radius * 0.58f, Offset.Zero)
    }) {
        drawPath(unitStarPath, color = Color.White.copy(alpha = (alpha * 0.95f).coerceIn(0f, 1f)))
    }
}
