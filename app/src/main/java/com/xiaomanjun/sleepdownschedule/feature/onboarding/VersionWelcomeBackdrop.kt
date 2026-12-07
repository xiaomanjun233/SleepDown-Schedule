package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val WelcomeOrbitMillis = 1_380f
internal const val WelcomeWhiteFrameMillis = 1_820f
internal const val WelcomePanelStartMillis = WelcomeWhiteFrameMillis + 96f
internal const val WelcomePanelSettleMillis = WelcomePanelStartMillis + 900f
// Aligns with GuidePageAnimConstants: typewriter finishes at ~3_781ms, pauses 100ms, then slides up 600ms.
internal const val WelcomeCurtainLiftStartMillis = WelcomePanelSettleMillis + 1_070f
internal const val WelcomeCurtainLiftMillis = 600f
internal const val WelcomeCurtainLiftEndMillis = WelcomeCurtainLiftStartMillis + WelcomeCurtainLiftMillis
internal const val WelcomeLightBreathMillis = 4_200f
internal const val OnboardingBloomMillis = 1_360f
internal const val OnboardingRippleStartMillis = 110f
internal const val OnboardingRippleEndMillis = 2_120f
private val BloomEasing = CubicBezierEasing(0.33f, 0f, 0.68f, 1f)
private val FastBloomEasing = CubicBezierEasing(0.22f, 0.80f, 0.24f, 1f)
// Brisk initial launch from black, followed by an unhurried, silky decelerating tail.
private val RippleTravelEasing = CubicBezierEasing(0.16f, 0.62f, 0.16f, 1f)
internal val OnboardingPageCanvas = Color(0xFFF6F4FA)
private val OnboardingBloomBase = Color.Black

private const val OnboardingBloomWarpShaderSource = """
uniform shader content;
uniform float2 u_resolution;
uniform float2 u_origin;
uniform float u_ripple_progress;
uniform float u_ripple_travel;
uniform float u_ripple_radius;
uniform float2 u_tap_origin;
uniform float u_tap_progress;
uniform float u_tap_travel;
uniform float u_tap_radius;

// Expressive single-crest liquid water-ripple refraction with one soft trailing wake:
// strong radial lens bulge & prism split that lingers gracefully through the slower tail.
float3 shockwaveContribution(
    float2 coord,
    float2 origin,
    float progress,
    float travel,
    float radius,
    float minDim,
    float ampScale
) {
    if (progress <= 0.004 || progress >= 0.996) {
        return float3(0.0, 0.0, 0.0);
    }
    float envelope = smoothstep(0.0, 0.10, progress) * (1.0 - smoothstep(0.76, 1.0, progress));
    if (envelope <= 0.001) {
        return float3(0.0, 0.0, 0.0);
    }
    float2 delta = coord - origin;
    float dist = length(delta);
    float2 dir = dist > 0.5 ? (delta / dist) : float2(0.0, 0.0);

    // Broad, pronounced liquid lens band that expands organically as it glides outward.
    float sigma = max(minDim * mix(0.036, 0.064, clamp(travel, 0.0, 1.0)), 9.0);
    float invTwoSigmaSq = 1.0 / (2.0 * sigma * sigma);
    float wakeGap = sigma * 2.95;
    float maxDisp = minDim * 0.088 * ampScale * envelope;

    // Leading primary liquid swell + 1 delicate trailing wake
    float d1 = dist - radius;
    float g1 = exp(-(d1 * d1) * invTwoSigmaSq);
    float lens1 = -(d1 / sigma) * g1;

    float d2 = dist - (radius - wakeGap);
    float g2 = exp(-(d2 * d2) * invTwoSigmaSq * 1.15);
    float lens2 = -(d2 / sigma) * g2 * 0.48;

    float slope = lens1 + lens2;
    float disp = slope * maxDisp;

    // Directional top-left water-surface specular catchlight on the crest slope
    float lightCatch = 0.68 + 0.32 * clamp(dot(dir, float2(-0.45, -0.89)), -1.0, 1.0);
    float crestGlow = clamp(g1 * 0.88 + g2 * 0.36, 0.0, 1.0);
    float rim = crestGlow * lightCatch * envelope * 0.15 * ampScale;
    return float3(dir * disp, rim);
}

half4 main(float2 coord) {
    float minDim = max(min(u_resolution.x, u_resolution.y), 1.0);
    float3 mainWave = shockwaveContribution(
        coord, u_origin, u_ripple_progress, u_ripple_travel, u_ripple_radius, minDim, 1.0
    );
    float3 tapWave = shockwaveContribution(
        coord, u_tap_origin, u_tap_progress, u_tap_travel, u_tap_radius, minDim, 0.82
    );
    float2 warpOffset = mainWave.xy + tapWave.xy;
    float rim = mainWave.z + tapWave.z;

    float offsetMag = length(warpOffset);
    if (offsetMag < 0.18 && rim < 0.002) {
        return content.eval(coord);
    }

    float2 maxBound = max(u_resolution - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 posG = clamp(coord - warpOffset, float2(0.0, 0.0), maxBound);
    half rimAmt = clamp(half(rim), half(0.0), half(0.22));
    if (offsetMag > 1.0) {
        float2 posR = clamp(coord - warpOffset * 1.24, float2(0.0, 0.0), maxBound);
        float2 posB = clamp(coord - warpOffset * 0.76, float2(0.0, 0.0), maxBound);
        half r = content.eval(posR).r;
        half4 gSample = content.eval(posG);
        half b = content.eval(posB).b;
        half3 color = mix(half3(r, gSample.g, b), half3(0.95, 0.98, 1.0), rimAmt);
        return half4(color, gSample.a);
    } else {
        half4 base = content.eval(posG);
        half3 color = mix(base.rgb, half3(0.95, 0.98, 1.0), rimAmt);
        return half4(color, base.a);
    }
}
"""

/**
 * Builds a tiny sample `RenderEffect` using [OnboardingBloomWarpShaderSource] so Stage-0 critical
 * warmup compiles the opening water-ripple VkPipeline before frame 1 of the animation starts.
 */
@RequiresApi(33)
internal fun createOnboardingBloomWarpWarmupEffect(): RenderEffect? {
    if (Build.VERSION.SDK_INT < 33) return null
    return runCatching {
        val shader = RuntimeShader(OnboardingBloomWarpShaderSource).apply {
            setFloatUniform("u_resolution", 32f, 32f)
            setFloatUniform("u_origin", 16f, 16f)
            setFloatUniform("u_ripple_progress", 0.35f)
            setFloatUniform("u_ripple_travel", 0.45f)
            setFloatUniform("u_ripple_radius", 12f)
            setFloatUniform("u_tap_origin", 16f, 16f)
            setFloatUniform("u_tap_progress", 1f)
            setFloatUniform("u_tap_travel", 1f)
            setFloatUniform("u_tap_radius", 32f)
        }
        RenderEffect.createRuntimeShaderEffect(shader, "content")
    }.getOrNull()
}

/**
 * Applies ColorOS-style concentric liquid-crystal water ripple distortion originating directly from
 * the hero icon (and optional background taps) across both backdrop and revealing foreground elements.
 */
internal fun Modifier.onboardingBloomWarp(
    bloomProgress: () -> Float,
    rippleProgress: () -> Float = { 1f },
    waveOrigin: () -> Offset = { Offset.Unspecified },
    tapRippleOrigin: () -> Offset = { Offset.Unspecified },
    tapRippleProgress: () -> Float = { 1f },
    reducedMotion: Boolean,
): Modifier {
    if (reducedMotion) return this
    if (Build.VERSION.SDK_INT >= 33) {
        return onboardingBloomWarpApi33(
            bloomProgress = bloomProgress,
            rippleProgress = rippleProgress,
            waveOrigin = waveOrigin,
            tapRippleOrigin = tapRippleOrigin,
            tapRippleProgress = tapRippleProgress,
        )
    }
    return graphicsLayer {
        val b = bloomProgress().coerceIn(0f, 1f)
        val rp = rippleProgress().coerceIn(0f, 1f)
        val tp = tapRippleProgress().coerceIn(0f, 1f)
        val rippleActive = rp > 0.004f && rp < 0.996f
        val tapActive = tp > 0.004f && tp < 0.996f
        if (rippleActive || tapActive) {
            val scaleWave = if (b < 0.78f) lerp(1.028f, 1f, FastBloomEasing.transform(segment(b, 0f, 0.78f))) else 1f
            scaleX = scaleWave
            scaleY = scaleWave
        } else {
            scaleX = 1f
            scaleY = 1f
        }
    }
}

@RequiresApi(33)
private fun Modifier.onboardingBloomWarpApi33(
    bloomProgress: () -> Float,
    rippleProgress: () -> Float,
    waveOrigin: () -> Offset,
    tapRippleOrigin: () -> Offset,
    tapRippleProgress: () -> Float,
): Modifier = composed {
    val warpShader = remember {
        runCatching { RuntimeShader(OnboardingBloomWarpShaderSource) }.getOrNull()
    }
    graphicsLayer {
        val b = bloomProgress().coerceIn(0f, 1f)
        val rp = rippleProgress().coerceIn(0f, 1f)
        val tp = tapRippleProgress().coerceIn(0f, 1f)
        val rippleActive = rp > 0.004f && rp < 0.996f
        val tapActive = tp > 0.004f && tp < 0.996f

        if (rippleActive || tapActive) {
            val scaleWave = if (b < 0.78f) lerp(1.028f, 1f, FastBloomEasing.transform(segment(b, 0f, 0.78f))) else 1f
            scaleX = scaleWave
            scaleY = scaleWave
            if (warpShader != null && size.width > 0f && size.height > 0f) {
                val customOrigin = waveOrigin()
                val originX = if (customOrigin != Offset.Unspecified) customOrigin.x else size.width * 0.5f
                val originY = if (customOrigin != Offset.Unspecified) customOrigin.y else size.height * 0.35f
                val fillRadius = maxOf(
                    hypot(originX, originY),
                    hypot(size.width - originX, originY),
                    hypot(originX, size.height - originY),
                    hypot(size.width - originX, size.height - originY),
                ) * 1.12f
                val rippleTravel = RippleTravelEasing.transform(rp)
                val rippleRadius = lerp(size.minDimension * 0.035f, fillRadius, rippleTravel)

                val rawTap = tapRippleOrigin()
                val tapX = if (rawTap != Offset.Unspecified) rawTap.x else originX
                val tapY = if (rawTap != Offset.Unspecified) rawTap.y else originY
                val tapMaxRadius = maxOf(
                    hypot(tapX, tapY),
                    hypot(size.width - tapX, tapY),
                    hypot(tapX, size.height - tapY),
                    hypot(size.width - tapX, size.height - tapY),
                ) * 1.10f
                val tapTravel = RippleTravelEasing.transform(tp)
                val tapRadius = lerp(size.minDimension * 0.03f, tapMaxRadius, tapTravel)

                warpShader.setFloatUniform("u_resolution", size.width, size.height)
                warpShader.setFloatUniform("u_origin", originX, originY)
                warpShader.setFloatUniform("u_ripple_progress", rp)
                warpShader.setFloatUniform("u_ripple_travel", rippleTravel)
                warpShader.setFloatUniform("u_ripple_radius", rippleRadius)
                warpShader.setFloatUniform("u_tap_origin", tapX, tapY)
                warpShader.setFloatUniform("u_tap_progress", tp)
                warpShader.setFloatUniform("u_tap_travel", tapTravel)
                warpShader.setFloatUniform("u_tap_radius", tapRadius)
                renderEffect = RenderEffect.createRuntimeShaderEffect(warpShader, "content").asComposeRenderEffect()
            } else {
                renderEffect = null
            }
        } else {
            scaleX = 1f
            scaleY = 1f
            renderEffect = null
        }
    }
}

/**
 * Icon-driven shared onboarding backdrop (`Opening` -> `GuidedSteps` -> `Ready`):
 * Instead of expanding an empty circle before showing the hero, the bright energy wave launches directly
 * from the app icon center so the expanding shockwave opens the colorful halo backdrop together with the icon & text.
 */
internal fun Modifier.onboardingSharedBackdrop(
    bloomProgress: () -> Float,
    rippleProgress: () -> Float = { 1f },
    waveOrigin: () -> Offset = { Offset.Unspecified },
    tapRippleOrigin: () -> Offset = { Offset.Unspecified },
    tapRippleProgress: () -> Float = { 1f },
    haloStrength: () -> Float,
    lightPhase: () -> Float,
    coverPreparation: Boolean = false,
) = drawWithCache {
    val defaultOrigin = Offset(size.width * 0.5f, size.height * 0.35f)
    val orbBase = size.minDimension * 0.045f
    val warmOrb = ambientLight(Color(0xFFFFD4AE))
    val coolOrb = ambientLight(Color(0xFFA9D0FF))
    val topSky = ambientLight(Color(0xFFCCE3FD))
    val topApricot = ambientLight(Color(0xFFFDE4D0))
    val topPink = ambientLight(Color(0xFFEFD6F7))
    val bottomViolet = ambientLight(Color(0xFFD6A4EB))
    val bottomApricot = ambientLight(Color(0xFFFACDA8))
    val bottomBlue = ambientLight(Color(0xFF94C5FD))
    val auroraCyan = ambientLight(Color(0xFF8EC5FC))
    val auroraOrchid = ambientLight(Color(0xFFE0C3FC))
    val auroraPeach = ambientLight(Color(0xFFFFD6BA))
    val revealClip = Path()
    onDrawBehind {
        val bloom = bloomProgress().coerceIn(0f, 1f)
        val ripple = rippleProgress().coerceIn(0f, 1f)
        val tapProgress = tapRippleProgress().coerceIn(0f, 1f)
        val halo = haloStrength().coerceIn(0f, 1f)
        val canvasColor = lerpColor(OnboardingTokens.PageBackground, OnboardingPageCanvas, halo)
        val origin = waveOrigin().takeIf { it != Offset.Unspecified } ?: defaultOrigin
        val fillRadius = maxOf(
            hypot(origin.x, origin.y),
            hypot(size.width - origin.x, origin.y),
            hypot(origin.x, size.height - origin.y),
            hypot(size.width - origin.x, size.height - origin.y),
        ) * 1.12f

        if (bloom < 1f) {
            drawRect(OnboardingBloomBase)
            // Start from pure solid black at t=0, ignite the pearl core smoothly over ~25..100ms,
            // then break the light backdrop concentrically outward from radius=0 with the ripple.
            val ignite = smoothSegment(bloom, 0.02f, 0.075f)
            val expand = RippleTravelEasing.transform(segment(bloom, 0.08f, 1f))
            val radius = lerp(0f, fillRadius, expand)
            val auraSpread = maxOf(radius * 1.25f, orbBase * 4.5f * ignite)
            val auraAlpha = ignite * (1f - smoothSegment(bloom, 0.56f, 1f)) * 0.90f
            if (auraAlpha > 0.01f && auraSpread > 1f) {
                drawOrbLight(warmOrb, origin + Offset(orbBase * 0.8f, -orbBase * 0.5f), auraSpread, auraAlpha)
                drawOrbLight(coolOrb, origin + Offset(-orbBase * 0.8f, orbBase * 0.5f), auraSpread, auraAlpha)
            }
            val coreAlpha = ignite * (1f - smoothSegment(bloom, 0.20f, 0.46f))
            if (coreAlpha > 0.01f) {
                drawCircle(
                    color = Color.White,
                    radius = lerp(orbBase * 2.0f * ignite, radius, expand),
                    center = origin,
                    alpha = coreAlpha,
                )
            }
            // The expanding wave directly brings the pastel rainbow backdrop & mid aurora out of pure black.
            if (radius > 0.5f) {
                revealClip.rewind()
                revealClip.addOval(Rect(origin.x - radius, origin.y - radius, origin.x + radius, origin.y + radius))
                withTransform({}) {
                    drawContext.canvas.save()
                    drawContext.canvas.clipPath(revealClip)
                    drawRect(canvasColor)
                    val haloReveal = smoothSegment(bloom, 0.08f, 0.45f) * halo
                    if (haloReveal > 0.01f) {
                        drawSharedHalos(
                            topSky, topApricot, topPink,
                            bottomViolet, bottomApricot, bottomBlue,
                            lightPhase(), haloReveal,
                        )
                    }
                    val auroraEnvelope = smoothSegment(bloom, 0.08f, 0.34f) * (1f - smoothSegment(ripple, 0.72f, 1f))
                    if (auroraEnvelope > 0.01f) {
                        drawOpeningAuroraMist(auroraCyan, auroraOrchid, auroraPeach, ripple, auroraEnvelope)
                    }
                    drawContext.canvas.restore()
                }
            }
        } else {
            if (coverPreparation && size.height > 1f) {
                // Two opaque fills cover the rehearsal without letting Skia replace the frame
                // with a fullscreen clear that discards the draws already recorded behind it.
                val split = (size.height * 0.5f).toInt().toFloat()
                drawRect(canvasColor, size = Size(size.width, split))
                drawRect(canvasColor, topLeft = Offset(0f, split), size = Size(size.width, size.height - split))
            } else {
                drawRect(canvasColor)
            }
            if (halo > 0.01f) {
                drawSharedHalos(
                    topSky, topApricot, topPink,
                    bottomViolet, bottomApricot, bottomBlue,
                    lightPhase(), halo,
                )
            }
            val auroraTail = (1f - smoothSegment(ripple, 0.68f, 1f)) * smoothSegment(ripple, 0.02f, 0.20f)
            if (auroraTail > 0.01f && halo > 0.2f) {
                drawOpeningAuroraMist(auroraCyan, auroraOrchid, auroraPeach, ripple, auroraTail * halo)
            }
        }

        if (ripple > 0.004f && ripple < 0.996f) {
            drawWaterRippleRings(origin, fillRadius, ripple)
        }
        if (tapProgress > 0.004f && tapProgress < 0.996f) {
            val tapCenter = tapRippleOrigin().takeIf { it != Offset.Unspecified } ?: origin
            val tapMax = maxOf(
                hypot(tapCenter.x, tapCenter.y),
                hypot(size.width - tapCenter.x, tapCenter.y),
                hypot(tapCenter.x, size.height - tapCenter.y),
                hypot(size.width - tapCenter.x, size.height - tapCenter.y),
            ) * 1.10f
            drawWaterRippleRings(tapCenter, tapMax, tapProgress)
        }
    }
}

private fun DrawScope.drawOpeningAuroraMist(
    cyan: Brush,
    orchid: Brush,
    peach: Brush,
    rippleProgress: Float,
    strength: Float,
) {
    val sway = sin(rippleProgress * PI).toFloat()
    drawLight(
        cyan,
        Offset(size.width * (0.28f + 0.14f * rippleProgress), size.height * (0.36f - 0.04f * sway)),
        size.width * 0.56f,
        size.height * 0.22f,
        0.52f * strength,
    )
    drawLight(
        orchid,
        Offset(size.width * (0.72f - 0.12f * rippleProgress), size.height * (0.48f + 0.04f * sway)),
        size.width * 0.58f,
        size.height * 0.24f,
        0.48f * strength,
    )
    drawLight(
        peach,
        Offset(size.width * (0.46f + 0.08f * sway), size.height * (0.60f - 0.05f * rippleProgress)),
        size.width * 0.52f,
        size.height * 0.20f,
        0.44f * strength,
    )
}

private fun DrawScope.drawWaterRippleRings(
    center: Offset,
    maxRadius: Float,
    progress: Float,
) {
    val envelope = smoothSegment(progress, 0.01f, 0.12f) * (1f - smoothSegment(progress, 0.72f, 1f))
    if (envelope <= 0.01f) return
    val travel = RippleTravelEasing.transform(progress)
    val sigma = size.minDimension * lerp(0.036f, 0.064f, travel)
    val wakeGap = sigma * 2.95f
    val r1 = lerp(size.minDimension * 0.035f, maxRadius, travel)
    val r2 = (r1 - wakeGap).coerceAtLeast(0f)
    val prismBrush = Brush.sweepGradient(
        listOf(
            Color(0xFF93C5FD),
            Color.White,
            Color(0xFFD8B4FE),
            Color(0xFFBFDBFE),
            Color(0xFFFEF3C7),
            Color(0xFF93C5FD),
        ),
        center = center,
    )
    drawCircle(
        brush = prismBrush,
        radius = r1,
        center = center,
        alpha = 0.14f * envelope,
        style = Stroke(width = lerp(2.dp.toPx(), 4.5.dp.toPx(), travel)),
    )
    if (r2 > 2f) {
        drawCircle(
            brush = prismBrush,
            radius = r2,
            center = center,
            alpha = 0.06f * envelope,
            style = Stroke(width = lerp(1.2.dp.toPx(), 2.6.dp.toPx(), travel)),
        )
    }
}

private fun DrawScope.drawSharedHalos(
    topSky: Brush,
    topApricot: Brush,
    topPink: Brush,
    bottomViolet: Brush,
    bottomApricot: Brush,
    bottomBlue: Brush,
    phase: Float,
    haloStrength: Float,
) {
    val angle = phase * 2.0 * PI
    val breath = (0.5 - 0.5 * cos(angle)).toFloat()
    val breathCounter = (0.5 - 0.5 * cos(angle + 1.15)).toFloat()
    val drift = sin(angle).toFloat() * size.width * 0.062f
    val verticalDrift = cos(angle).toFloat() * size.height * 0.018f * haloStrength

    // Top rainbow mist breathes softly in alpha, reach, and gentle drift
    val topAlphaScale = lerp(1f, lerp(0.70f, 1.08f, breath), haloStrength)
    val topAlpha = (lerp(0.18f, 0.88f, haloStrength) * topAlphaScale).coerceAtMost(1f)
    val topReachScale = lerp(1f, lerp(0.92f, 1.14f, breath), haloStrength)
    drawLight(
        topSky,
        Offset(size.width * 0.17f + drift, size.height * 0.055f + verticalDrift),
        size.width * 0.68f * topReachScale,
        size.height * 0.26f * topReachScale,
        topAlpha,
    )
    drawLight(
        topApricot,
        Offset(size.width * 0.52f - drift * 0.65f, size.height * 0.085f - verticalDrift * 0.7f),
        size.width * 0.62f * lerp(1f, lerp(0.94f, 1.12f, breathCounter), haloStrength),
        size.height * 0.23f * lerp(1f, lerp(0.94f, 1.12f, breathCounter), haloStrength),
        topAlpha * 0.90f,
    )
    drawLight(
        topPink,
        Offset(size.width * 0.86f + drift * 0.55f, size.height * 0.065f + verticalDrift * 0.5f),
        size.width * 0.58f * topReachScale,
        size.height * 0.24f * topReachScale,
        topAlpha * 0.88f,
    )

    // Bottom iridescent glow swells softly in height, intensity, and horizontal drift (Welcome & Ready)
    val bottomFactor = smoothSegment(haloStrength, 0.20f, 1f)
    if (bottomFactor > 0.01f) {
        val bottomY = size.height * 0.99f
        val bottomH = size.height * lerp(0.19f, 0.34f, breathCounter)
        val bottomSpread = lerp(0.94f, 1.12f, breathCounter)
        val bottomStrength = lerp(0.32f, 0.68f, breathCounter) * bottomFactor
        drawLight(bottomViolet, Offset(size.width * 0.08f + drift, bottomY), size.width * 0.60f * bottomSpread, bottomH, bottomStrength)
        drawLight(bottomApricot, Offset(size.width * 0.50f - drift * 0.55f, bottomY), size.width * 0.66f * bottomSpread, bottomH * 1.04f, bottomStrength * 0.92f)
        drawLight(bottomBlue, Offset(size.width * 0.94f + drift, bottomY), size.width * 0.56f * bottomSpread, bottomH, bottomStrength * 0.95f)
    }
}

internal fun Modifier.versionWelcomeBackdrop(
    panelDrop: Dp,
    elapsedMillis: () -> Float,
    lightPhase: () -> Float,
    curtainLiftFraction: () -> Float = { 0f },
) = drawWithCache {
    val paper = Path()
    val drop = panelDrop.toPx()
    val rebound = (drop - 10.dp.toPx()).coerceAtLeast(0f)
    val maxCorner = minOf(32.dp.toPx(), size.width / 2f)
    val orb = size.minDimension * 0.032f
    val origin = Offset(size.width / 2f, size.height / 2f)
    val fillRadius = hypot(origin.x, origin.y) + 1f
    fun light(color: Color) = Brush.radialGradient(
        0f to color, 0.32f to color.copy(alpha = 0.45f),
        0.68f to color.copy(alpha = 0.09f), 1f to color.copy(alpha = 0f),
        center = Offset.Zero, radius = 1f,
    )
    val warmLight = light(Color(0xFFFFD1A8))
    val coolLight = light(Color(0xFFB6D6FF))
    val violet = ambientLight(Color(0xFFD8A8EA))
    val apricot = ambientLight(Color(0xFFFAD0AE))
    val blue = ambientLight(Color(0xFF9AC8FC))
    val topSky = ambientLight(Color(0xFFD2E5FB))
    val topApricot = ambientLight(Color(0xFFFDE6D5))
    val topPink = ambientLight(Color(0xFFF0DAF6))
    onDrawBehind {
        val millis = elapsedMillis()
        drawRect(Color.Black)
        if (millis < WelcomeWhiteFrameMillis) {
            // ColorOS 17 `guide_page_first_startup.mp4`: single white dot -> twin converging dots -> bright bloom
            val orbit = segment(millis, 0f, WelcomeOrbitMillis)
            val angle = 3.2 * PI * orbit - PI / 2.0
            val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            val splitWindow = smoothSegment(orbit, 0.28f, 0.56f) * (1f - smoothSegment(orbit, 0.56f, 0.88f))
            val separation = size.minDimension * 0.08f * splitWindow
            val primaryReach = size.minDimension * 0.14f * (1f - smoothSegment(orbit, 0.35f, 0.95f))
            val center = origin + Offset(direction.x * primaryReach, direction.y * primaryReach * 0.72f)
            val breath = (0.5f + 0.5f * sin(angle - PI / 3).toFloat()) * (1f - smoothSegment(orbit, 0.86f, 1f))
            val charge = smoothSegment(millis, 960f, 1_550f)
            val expansion = BloomEasing.transform(segment(millis, 1_350f, WelcomeWhiteFrameMillis))
            val radius = lerp(orb * (0.82f + breath * 0.34f + charge * 0.28f), fillRadius, expansion)
            val visible = smoothSegment(millis, 0f, 160f)
            val lightStrength = visible * (0.42f + 0.24f * breath + 0.30f * charge)
            val spread = maxOf(radius * 1.35f, orb * (2.5f + 1.1f * breath + 2.9f * charge))
            drawOrbLight(warmLight, center + direction * radius * 0.5f, spread, lightStrength)
            drawOrbLight(coolLight, center - direction * radius * 0.6f, spread, lightStrength)
            if (separation > 1f) {
                val twinRadius = orb * (0.86f - 0.14f * splitWindow)
                drawCircle(Color.White, twinRadius, center - Offset(separation, 0f), alpha = visible)
                drawCircle(Color.White, twinRadius, center + Offset(separation, 0f), alpha = visible)
            } else {
                drawCircle(Color.White, radius, center, alpha = visible)
            }
        } else if (millis < WelcomePanelStartMillis) {
            drawRect(Color.White)
        } else {
            val time = millis - WelcomePanelStartMillis
            val settledTop = when {
                time < 540f -> drop * curtainSegment(time, 0f, 540f)
                time < 720f -> lerp(drop, rebound, curtainSegment(time, 540f, 720f))
                else -> lerp(rebound, drop, curtainSegment(time, 720f, 900f))
            }
            val lift = curtainLiftFraction().coerceIn(0f, 1f)
            val liftEase = platformAnimatorFraction(lift)
            val top = lerp(settledTop, 0f, liftEase)
            val corner = CornerRadius(maxCorner * curtainSegment(time, 0f, 300f) * (1f - liftEase))
            paper.rewind()
            paper.addRoundRect(RoundRect(Rect(0f, top, size.width, size.height), topLeft = corner, topRight = corner))
            drawPath(paper, lerpColor(Color.White, OnboardingPageCanvas, liftEase))

            if (liftEase > 0f) {
                val angle = lightPhase() * 2.0 * PI
                val drift = sin(angle).toFloat() * size.width * 0.04f
                val topAlpha = liftEase * 0.88f
                drawLight(topSky, Offset(size.width * 0.18f + drift, size.height * 0.06f), size.width * 0.68f, size.height * 0.25f, topAlpha)
                drawLight(topApricot, Offset(size.width * 0.52f - drift * 0.6f, size.height * 0.09f), size.width * 0.60f, size.height * 0.22f, topAlpha * 0.90f)
                drawLight(topPink, Offset(size.width * 0.86f + drift * 0.5f, size.height * 0.07f), size.width * 0.56f, size.height * 0.23f, topAlpha * 0.88f)
            }

            val bloom = smoothSegment(time, 520f, 1_650f)
            if (bloom > 0f) {
                val angle = lightPhase() * 2.0 * PI
                val breath = (0.5 - 0.5 * cos(angle)).toFloat()
                val drift = sin(angle).toFloat() * size.width * 0.045f * bloom
                val panelHeight = size.height - top
                val bottom = size.height + panelHeight * lerp(0.13f, -0.01f, bloom)
                val height = panelHeight * lerp(0.24f, 0.30f, breath) * lerp(1f, 0.80f, liftEase)
                val strength = bloom * lerp(0.58f, 0.83f, breath) * lerp(1f, 0.56f, liftEase)
                drawLight(violet, Offset(size.width * 0.06f + drift, bottom), size.width * 0.62f, height, strength)
                drawLight(apricot, Offset(size.width * 0.50f + drift, bottom), size.width * 0.68f, height, strength * 0.92f)
                drawLight(blue, Offset(size.width * 0.96f + drift, bottom), size.width * 0.56f, height, strength * 0.95f)
            }
        }
    }
}

internal fun Modifier.colorOsRainbowHaloBackdrop(
    lightPhase: () -> Float,
) = drawWithCache {
    val topSky = ambientLight(Color(0xFFD2E5FB))
    val topApricot = ambientLight(Color(0xFFFDE6D5))
    val topPink = ambientLight(Color(0xFFF0DAF6))
    val bottomViolet = ambientLight(Color(0xFFD8A8EA))
    val bottomApricot = ambientLight(Color(0xFFFAD0AE))
    val bottomBlue = ambientLight(Color(0xFF9AC8FC))
    onDrawBehind {
        drawRect(OnboardingPageCanvas)
        val angle = lightPhase() * 2.0 * PI
        val breath = (0.5 - 0.5 * cos(angle)).toFloat()
        val drift = sin(angle).toFloat() * size.width * 0.04f
        drawLight(topSky, Offset(size.width * 0.18f + drift, size.height * 0.06f), size.width * 0.68f, size.height * 0.25f, 0.88f)
        drawLight(topApricot, Offset(size.width * 0.52f - drift * 0.6f, size.height * 0.09f), size.width * 0.60f, size.height * 0.22f, 0.80f)
        drawLight(topPink, Offset(size.width * 0.86f + drift * 0.5f, size.height * 0.07f), size.width * 0.56f, size.height * 0.23f, 0.78f)

        val bottomY = size.height * 0.99f
        val bottomH = size.height * lerp(0.20f, 0.25f, breath)
        val bottomStrength = lerp(0.36f, 0.50f, breath)
        drawLight(bottomViolet, Offset(size.width * 0.08f + drift, bottomY), size.width * 0.58f, bottomH, bottomStrength)
        drawLight(bottomApricot, Offset(size.width * 0.50f + drift, bottomY), size.width * 0.64f, bottomH, bottomStrength * 0.92f)
        drawLight(bottomBlue, Offset(size.width * 0.94f + drift, bottomY), size.width * 0.54f, bottomH, bottomStrength * 0.95f)
    }
}

private fun ambientLight(color: Color) = Brush.radialGradient(
    0f to color, 0.42f to color.copy(alpha = 0.70f), 0.73f to color.copy(alpha = 0.22f),
    1f to color.copy(alpha = 0f), center = Offset.Zero, radius = 1f,
)

private fun DrawScope.drawOrbLight(brush: Brush, center: Offset, spread: Float, strength: Float) =
    drawLight(brush, center, spread, spread, strength, BlendMode.Plus)

private fun DrawScope.drawLight(
    brush: Brush,
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    strength: Float,
    blendMode: BlendMode = BlendMode.SrcOver,
) {
    withTransform({
        translate(center.x, center.y)
        scale(radiusX, radiusY, Offset.Zero)
    }) {
        drawCircle(brush, radius = 1f, center = Offset.Zero, alpha = strength, blendMode = blendMode)
    }
}

private fun curtainSegment(millis: Float, start: Float, end: Float): Float =
    platformAnimatorFraction(segment(millis, start, end))

internal fun platformAnimatorFraction(progress: Float): Float =
    (0.5 - 0.5 * cos(PI * progress)).toFloat()

internal fun segment(millis: Float, start: Float, end: Float): Float =
    ((millis - start) / (end - start)).coerceIn(0f, 1f)

internal fun smoothSegment(millis: Float, start: Float, end: Float): Float {
    val progress = segment(millis, start, end)
    return progress * progress * (3f - 2f * progress)
}
