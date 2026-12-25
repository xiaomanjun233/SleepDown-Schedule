package com.xiaomanjun.sleepdownschedule.ui.festive

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveCornerOrnamentSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockRimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockTrimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestivePlusTrimSpec

/**
 * Top-left corner ornament perched outside the clipped body of `TodayAgentCard`.
 * Fades out smoothly before the card morphs into the full-screen conversation.
 */
@Composable
fun FestiveAssistantCornerOrnament(
    visible: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = LocalActiveFestiveTheme.current ?: return
    val spec = active.pack.assistantCorner ?: return
    val bitmap = when (spec) {
        is FestiveCornerOrnamentSpec.Image -> rememberFestiveImageBitmap(active.assetFiles[spec.asset])
        is FestiveCornerOrnamentSpec.Vector -> null
    }
    if (spec is FestiveCornerOrnamentSpec.Image && bitmap == null) return

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "FestiveAssistantCornerAlpha",
    )
    if (alpha <= 0.005f) return

    Box(
        modifier = modifier
            .offset(x = spec.offsetXDp.dp, y = spec.offsetYDp.dp)
            .size(width = spec.widthDp.dp, height = spec.heightDp.dp)
            .graphicsLayer {
                clip = false
                this.alpha = alpha
                rotationZ = spec.rotationDeg
                val scale = 0.88f + 0.12f * alpha
                scaleX = scale
                scaleY = scale
            },
    ) {
        when (spec) {
            is FestiveCornerOrnamentSpec.Image -> {
                Image(
                    bitmap = requireNotNull(bitmap),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is FestiveCornerOrnamentSpec.Vector -> {
                FestiveVectorCanvas(
                    graphic = spec.graphic,
                    dark = dark,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Composed Dock capsule top trim: full-span contour-hugging rim + anchored shoulder WebP accents.
 * Must be placed inside a container that shares the Dock capsule's live translation & deformation
 * `graphicsLayer` so the ornament never detaches during drags, presses, or tab switching.
 */
@Composable
fun FestiveDockCapsuleTrim(
    dockWidth: Dp,
    dark: Boolean,
    modifier: Modifier = Modifier,
    showAccents: Boolean = true,
) {
    val active = LocalActiveFestiveTheme.current ?: return
    val trim = active.pack.dockTopTrim ?: return
    val widthScale = (dockWidth.value / 232f).coerceIn(0.80f, 1.08f)

    val rim: FestiveDockRimSpec = when (trim) {
        is FestiveDockTrimSpec.Composed -> trim.rim
        is FestiveDockTrimSpec.VectorOnly -> trim.rim
    }
    val accents = if (showAccents) (trim as? FestiveDockTrimSpec.Composed)?.accents.orEmpty() else emptyList()

    Box(modifier = modifier.graphicsLayer { clip = false }) {
        val inset = (rim.insetHorizontalDp * widthScale).dp
        val rimWidth = (dockWidth - inset * 2).coerceAtLeast(80.dp)
        val rimHeight = (rim.heightDp * widthScale).dp
        val rimTop = -(rim.overhangTopDp * widthScale).dp
        FestiveVectorCanvas(
            graphic = rim.graphic,
            dark = dark,
            modifier = Modifier
                .offset(x = inset, y = rimTop)
                .size(width = rimWidth, height = rimHeight),
        )

        for (accent in accents) {
            val bitmap = rememberFestiveImageBitmap(active.assetFiles[accent.asset]) ?: continue
            val w = (accent.widthDp * widthScale).dp
            val h = (accent.heightDp * widthScale).dp
            val x = dockWidth * accent.anchorXRatio - w / 2
            val y = (accent.offsetYDp * widthScale).dp
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .offset(x = x, y = y)
                    .size(width = w, height = h)
                    .graphicsLayer {
                        clip = false
                        rotationZ = accent.rotationDeg
                        if (accent.flipX) scaleX = -1f
                    },
            )
        }
    }
}

/**
 * Miniature top accent for the circular Dock `+` button (e.g., snow puff, golden cloud, sakura petal).
 * Shares the `+` button's live press/motion/reveal transform so it fades out cleanly before merging.
 */
@Composable
fun FestiveDockPlusTrim(
    buttonSize: Dp,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val active = LocalActiveFestiveTheme.current ?: return
    val spec = active.pack.dockPlusTrim ?: return
    val scale = (buttonSize.value / 56f).coerceIn(0.75f, 1.25f)

    Box(modifier = modifier.graphicsLayer { clip = false }) {
        when (spec) {
            is FestivePlusTrimSpec.Vector -> {
                val inset = (spec.insetHorizontalDp * scale).dp
                val w = (buttonSize - inset * 2).coerceAtLeast(24.dp)
                val h = (spec.heightDp * scale).dp
                val top = -(spec.overhangTopDp * scale).dp
                FestiveVectorCanvas(
                    graphic = spec.graphic,
                    dark = dark,
                    modifier = Modifier
                        .offset(x = inset + (spec.offsetXDp * scale).dp, y = top)
                        .size(width = w, height = h)
                        .graphicsLayer {
                            clip = false
                            rotationZ = spec.rotationDeg
                        },
                )
            }
            is FestivePlusTrimSpec.Image -> {
                val bitmap = rememberFestiveImageBitmap(active.assetFiles[spec.asset]) ?: return@Box
                val w = (spec.widthDp * scale).dp
                val h = (spec.heightDp * scale).dp
                val x = (buttonSize - w) / 2 + (spec.offsetXDp * scale).dp
                val y = -(spec.overhangTopDp * scale).dp
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .offset(x = x, y = y)
                        .size(width = w, height = h)
                        .graphicsLayer {
                            clip = false
                            rotationZ = spec.rotationDeg
                        },
                )
            }
        }
    }
}
