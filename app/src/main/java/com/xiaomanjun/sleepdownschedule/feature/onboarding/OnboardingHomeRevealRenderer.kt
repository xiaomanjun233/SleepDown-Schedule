package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.util.lerp

/** Shared pastel aurora backdrop for the inline capsule-to-Home reveal (zero Offscreen FBO). */
internal fun inlineHomeRevealAuroraBrush(size: Size): Brush = Brush.linearGradient(
    colors = listOf(
        Color(0xFFE7F0FD),
        OnboardingPageCanvas,
        Color(0xFFF6ECF8),
    ),
    start = Offset.Zero,
    end = Offset(size.width, size.height),
)

/** Approximate Ready CTA capsule bounds used for off-screen warmup and rehearsal. */
internal fun defaultInlineHomeRevealSource(size: Size, density: Float): Rect {
    val width = 156f * density
    val height = 74f * density
    val bottom = (size.height - 96f * density).coerceAtLeast(height)
    return Rect(
        left = (size.width - width) * 0.5f,
        top = (bottom - height).coerceAtLeast(0f),
        right = (size.width + width) * 0.5f,
        bottom = bottom,
    )
}

/**
 * Shared hardware-rounded capsule-to-fullscreen card morph used by both [FirstLaunchPreparation]
 * (cold-data GPU/JIT prewarm) and `InlineVersionWelcome` (live reveal).
 */
internal fun DrawScope.drawInlineHomeRevealCard(
    viewport: Rect,
    source: Rect,
    progress: Float,
    screenCornerPx: Float,
    auroraBrush: Brush,
    borderStroke: Stroke,
    homeLayer: GraphicsLayer,
) {
    if (progress >= 1f) {
        homeLayer.clip = false
        homeLayer.setRectOutline()
        drawLayer(homeLayer)
        return
    }

    // 1) Back layer: lightweight pastel aurora canvas gently dimming behind the expanding card.
    drawRect(brush = auroraBrush)
    val scrimAlpha = 0.08f *
        (1f - ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f)) *
        (progress / 0.22f).coerceIn(0f, 1f)
    if (scrimAlpha > 0.002f) {
        drawRect(Color.Black.copy(alpha = scrimAlpha))
    }

    // 2) Front layer: hardware-RRect-clipped Home GraphicsLayer (zero MSAA stencil buffer).
    val opening = Rect(
        lerp(source.left, viewport.left, progress).coerceIn(0f, size.width),
        lerp(source.top, viewport.top, progress).coerceIn(0f, size.height),
        lerp(source.right, viewport.right, progress).coerceIn(0f, size.width),
        lerp(source.bottom, viewport.bottom, progress).coerceIn(0f, size.height),
    )
    val startRadius = minOf(source.width, source.height) * 0.5f
    val radius = lerp(startRadius, screenCornerPx, progress)
        .coerceIn(0f, minOf(opening.width, opening.height) * 0.5f)
    val corner = CornerRadius(radius, radius)

    val edgeFade = ((1f - progress) / 0.14f).coerceIn(0f, 1f)
    if (edgeFade > 0.01f) {
        val haloPad = 4f * density * edgeFade
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.07f * edgeFade),
            topLeft = Offset(opening.left - haloPad, opening.top - haloPad * 0.4f),
            size = Size(opening.width + haloPad * 2f, opening.height + haloPad * 2f),
            cornerRadius = CornerRadius(radius + haloPad, radius + haloPad),
        )
    }

    homeLayer.clip = true
    homeLayer.setRoundRectOutline(
        topLeft = opening.topLeft,
        size = opening.size,
        cornerRadius = radius,
    )
    drawLayer(homeLayer)

    // Seamless capsule shell crossfade matching the frosted white button at t = 0.
    val veilT = (1f - progress / 0.26f).coerceIn(0f, 1f)
    val veilAlpha = veilT * veilT
    if (veilAlpha > 0.004f) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f * veilAlpha),
            topLeft = opening.topLeft,
            size = opening.size,
            cornerRadius = corner,
        )
    }
    if (edgeFade > 0.01f) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.45f * edgeFade),
            topLeft = opening.topLeft,
            size = opening.size,
            cornerRadius = corner,
            style = borderStroke,
        )
    }
}
