package com.xiaomanjun.sleepdownschedule.glass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.sleepdown.backdrop.BackdropEffectScope
import com.sleepdown.backdrop.effects.cornerRadii
import com.sleepdown.backdrop.effects.runtimeShaderEffect
import kotlin.math.abs

/**
 * Liquid glass directional rim calibration, expressed in physical pixels for SleepDown Backdrop.
 * The ordinary control lens, optical blend and rim share one sample and one shader.
 * A custom lens (e.g. dispersion) supplies an already refracted sample.
 */
internal fun BackdropEffectScope.glassOptics(
    material: GlassMaterialSpec,
    rim: GlassRimSpec?,
    dark: Boolean,
    lensHeight: Float,
    lensAmount: Float,
    contour: GlassDropletGeometry? = null,
    tier: Float = material.materialTier.shaderValue,
    tint: Color = material.tint,
    zoomX: Float = 1f,
    zoomY: Float = 1f,
) {
    // Generic COUI outlines have no CornerBasedShape radii. Keep full capsules
    // separate from the Lp curve so both the refraction and rim follow the clip.
    val capsule = contour == null && shape === CouiCapsuleShape
    val profile = contour ?: (shape as? CouiShape)?.let {
        val radius = it.radius.toPx().coerceAtMost(size.minDimension / 2f)
        GlassDropletGeometry(Rect(0f, 0f, size.width, size.height), radius, exponent = it.cornerWeight)
    }
    val corners = cornerRadii
    val circle = abs(size.width - size.height) <= 1f && if (profile != null) {
        profile.radiusX >= size.width * .5f - .5f && profile.dropRadius >= size.height * .5f - .5f && profile.exponent == 2f
    } else corners?.all { it >= size.width * .5f - .5f } == true
    val line = rim ?: GlassRimSpec.None
    val defaultControlWidth = GlassRimSpec.control(dark).width
    val width = if (circle && line.width == defaultControlWidth) {
        GlassRimSpec.control(dark, circle = true).width
    } else line.width
    val color = if (tint.isSpecified) tint else Color.Transparent
    val band = if ((corners != null || profile != null || capsule) && lensAmount > 0f) lensHeight else 0f
    val safeZoomX = zoomX.coerceAtLeast(0.01f)
    val safeZoomY = zoomY.coerceAtLeast(0.01f)
    val zoomMargin = maxOf(
        if (safeZoomX < 1f) size.width * 0.5f * (1f / safeZoomX - 1f) else 0f,
        if (safeZoomY < 1f) size.height * 0.5f * (1f / safeZoomY - 1f) else 0f,
    )
    padding = maxOf((padding - band).coerceAtLeast(0f), zoomMargin)
    val (virtualHeight, virtualTopOffset) = when (material.groupEdge) {
        1 -> maxOf(size.height * 2f, 480f) to 0f
        2 -> {
            val vh = maxOf(size.height * 3f, 720f)
            vh to (vh - size.height) * 0.5f
        }
        3 -> {
            val vh = maxOf(size.height * 2f, 480f)
            vh to (vh - size.height)
        }
        else -> size.height to 0f
    }
    runtimeShaderEffect("SleepDownGlassOptics", GlassShader, "content") {
        setFloatUniform("halfSize", size.width * .5f, virtualHeight * .5f)
        setFloatUniform("origin", padding + effectOffset.x, padding + effectOffset.y - virtualTopOffset)
        setFloatUniform("corners", corners ?: FloatArray(4))
        setFloatUniform("lens", band, lensAmount)
        setFloatUniform("zoom", safeZoomX, safeZoomY)
        setFloatUniform("dark", if (dark) 1f else 0f)
        setFloatUniform("tier", tier)
        // Negative selects the full capsule. Positive values are Lp exponents.
        setFloatUniform("contour", profile?.radiusX ?: 0f, profile?.dropRadius ?: 0f,
            if (capsule) -1f else profile?.exponent ?: 0f)
        setFloatUniform("tint", color.red, color.green, color.blue, color.alpha)
        setFloatUniform("saturation", when {
            material.role == GlassMaterialRole.Popup -> 1f + .8f * tier
            tier > 2.5f -> 1.5f
            else -> 1f
        })
        setFloatUniform("rim", line.alpha * line.opacity, width.toPx(), line.topRatio,
            line.innerGlow * line.opacity)
        setFloatUniform("circularRim", if (circle && line.circular) 1f else 0f)
    }
}

private const val GlassShader = """
uniform shader content;
uniform float2 halfSize;
uniform float2 origin;
uniform float2 lens;
uniform float2 zoom;
uniform float4 corners;
uniform float4 tint;
uniform float4 rim;
uniform float circularRim;
uniform float3 contour;
uniform float dark;
uniform float tier;
uniform float saturation;

float3 luminanceShift(float3 c, float target, float strength) {
    float delta = target - dot(c, float3(.3, .59, .11));
    return mix(c, clamp(c + delta, 0., 1.), strength);
}

float3 materialColor(float3 c) {
    if (tier <= .0) return c;
    bool container = tier > 1.5 && tier < 2.5;
    bool dock = tier > 2.5;
    if (container) c = luminanceShift(c, dark > .5 ? .26 : .94, dark > .5 ? .30 : .54);
    if (dark > .5) {
        float k = container ? .16 : .8;
        float3 w = container ? smoothstep(float3(.45), float3(.55), c) : step(float3(.5), c);
        float3 overlay = mix(k * c, 1. - (2. - k) * (1. - c), w);
        c = mix(c, clamp(overlay, 0., 1.), (dock || container) ? .34 : .30);
        return container ? c : luminanceShift(c, .15, dock ? .45 : .42);
    }
    float divisor = container ? .60 : (dock ? .54 : .58);
    c = mix(c, min(c / divisor, float3(1.)), container ? .24 : (dock ? .42 : .36));
    if (container) return mix(c, float3(.985), .20);
    return mix(luminanceShift(c, .95, dock ? .58 : .52), float3(.98), dock ? .18 : .14);
}

float lineProfile(float depth, float width) {
    return pow(1. - smoothstep(.2 * width, width, depth), 3.6);
}

float3 illuminate(float3 base, float3 raw, float2 p, float depth) {
    float luma = dot(raw, float3(.2126, .7152, .0722));
    float band = clamp(min(halfSize.x, halfSize.y) * .25, 16., 96.);
    float gate = 1. - clamp((luma - .55) * 1.6, 0., 1.);
    float bias = mix(.28, 1., smoothstep(-.6 * halfSize.y, .5 * halfSize.y, -p.y));
    float glow = pow(clamp(1. - depth / band, 0., 1.), 3.) * bias * rim.w * gate * gate;
    base = min(base + glow, float3(1.));
    if (depth > rim.y || rim.x < .001) return base;

    // Project onto the reference box perimeter. Distances are measured from top centre.
    float2 edge = abs(p) / max(max(abs(p.x) / halfSize.x, abs(p.y) / halfSize.y), .00001);
    float side = halfSize.x + halfSize.y;
    float distanceFromTop = edge.x + halfSize.y - edge.y;
    if (p.y > 0.) distanceFromTop = 2. * side - distanceFromTop;
    // The two travel directions each span half the perimeter. The fade uses the full perimeter.
    float x = 2. * (distanceFromTop - halfSize.x);
    float y = 2. * (2. * side - distanceFromTop - halfSize.x);
    float top = (1. - smoothstep(-250., 100., x)) * rim.z * lineProfile(depth, rim.y * .85);
    float bottom = .70 * (1. - smoothstep(-200., 150., y)) * lineProfile(depth, rim.y);
    float boost = pow(1. - min(luma * 1.2, 1.), 4.) * .10;
    float3 lit = 2. * min(raw + boost, float3(1.));
    if (dark > .5) lit = min(lit, float3(1.));
    else lit /= max(1., max(lit.r, max(lit.g, lit.b)));
    lit = mix(lit, float3(1.), dark > .5 ? .22 : .30);
    return mix(base, lit, min(1., (top + bottom) * rim.x));
}

half4 main(float2 coord) {
    float2 p = coord - origin - halfSize;
    float r = p.y < 0. ? (p.x < 0. ? corners.x : corners.y) : (p.x < 0. ? corners.w : corners.z);
    float2 radii = contour.z > 0. ? min(halfSize, contour.xy) : float2(r);
    float2 q = abs(p) - halfSize + radii;
    float2 outer = max(q, float2(0.));
    float depth = max(0., r - length(outer) - min(max(q.x, q.y), 0.));
    if (contour.z < 0.) {
        // CouiCapsuleShape's softened straight-to-arc junction, in sample pixels.
        bool vertical = halfSize.x < halfSize.y;
        float2 axis = vertical ? p.yx : p;
        float2 dist = sqrt(axis * axis + float2(1.));
        r = max(.001, min(halfSize.x, halfSize.y));
        float s = dist.x - abs(halfSize.x - halfSize.y);
        float k = r * (26.6 / 80.);
        float soft = .5 * (s + sqrt(s * s + k * k));
        float junction = (1. - smoothstep(0., r * .875, abs(s))) * smoothstep(r * .25, r, dist.y);
        float2 endCap = float2(mix(max(0., s), soft, junction), dist.y);
        depth = max(0., r - length(endCap));
        outer = vertical ? endCap.yx : endCap;
    } else if (contour.z > 0.) {
        float2 unit = outer / max(radii, float2(.001));
        float2 power = pow(unit, float2(contour.z));
        float norm = pow(power.x + power.y, 1. / contour.z);
        if (min(q.x, q.y) <= 0.) depth = max(0., min(halfSize.x - abs(p.x), halfSize.y - abs(p.y)));
        else depth = max(0., (1. - norm) * min(radii.x, radii.y));
        outer = pow(unit, float2(contour.z - 1.)) / max(radii, float2(.001));
    }
    float2 sampleAt = coord;
    if (depth < lens.x) {
        float2 normal = length(outer) > .0001 ? normalize(outer)
            : (q.x > q.y ? float2(1., 0.) : float2(0., 1.));
        float2 outward = sign(p) * normal;
        if (tier > 2.5) {
            // Longitudinal crown profile on capsule straight faces.
            float straightHalf = max(0., halfSize.x - r);
            if (straightHalf > 0.) {
                float longitudinal = clamp(p.x / max(r, straightHalf), -1., 1.);
                float2 crowned = outward + float2(
                    .28 * longitudinal * (1. - abs(outward.x)) * smoothstep(0., max(r, .001), straightHalf), 0.);
                outward = crowned / max(length(crowned), .0001);
            }
        }
        float t = 1. - depth / lens.x;
        sampleAt -= outward * (1. - sqrt(max(0., 1. - t * t))) * lens.y;
    }
    if (zoom.x != 1. || zoom.y != 1.) {
        float2 center = origin + halfSize;
        sampleAt = center + (sampleAt - center) / max(zoom, float2(.01));
    }
    half4 pixel = content.eval(sampleAt);
    float3 raw = clamp(pixel.rgb / max(pixel.a, .0001), 0., 1.);
    if (saturation != 1.) {
        float gray = dot(raw, float3(.2126, .7152, .0722));
        raw = clamp(mix(float3(gray), raw, saturation), 0., 1.);
    }
    float factor = tier > 1.5 && tier < 2.5 ? (dark > .5 ? .58 : .62) : 1.;
    float opacity = tint.a * factor;
    float alpha = mix(pixel.a, 1., opacity);
    float3 c = mix(raw, materialColor(raw), min(tier, 1.));
    c = mix(c, tint.rgb, opacity / max(.0001, alpha));
    if (rim.x > .001) {
        // Fixed-pixel fades can overlap on small circles. Keep the side arcs clear
        // at every density, matching the directional fallback's vertical gradient.
        float coverage = circularRim > .5 ? smoothstep(.32, .68, abs(p.y) / halfSize.y) : 1.;
        c = mix(c, illuminate(c, raw, p, depth), coverage);
    }
    float dither = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - .5) * (1.2 / 255.);
    c = clamp(c + dither, 0., 1.);
    return half4(c * alpha, alpha);
}
"""
