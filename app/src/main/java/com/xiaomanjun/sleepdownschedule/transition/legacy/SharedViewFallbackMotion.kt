package com.xiaomanjun.sleepdownschedule.transition.legacy

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import com.xiaomanjun.sleepdownschedule.transition.AnchoredLegacyProfileId
import kotlin.math.abs

internal enum class PageMorphStyle { Card, Button, FloatingAdd, Menu, Welcome }

internal fun pageMorphStyle(
    profile: AnchoredLegacyProfileId?, bounds: Rect?, radius: Float, floatingAddSource: Boolean,
): PageMorphStyle =
    when {
        floatingAddSource -> PageMorphStyle.FloatingAdd
        profile == AnchoredLegacyProfileId.Welcome -> PageMorphStyle.Welcome
        bounds != null && abs(bounds.width - bounds.height) <= 2f &&
            radius >= minOf(bounds.width, bounds.height) * 0.40f -> PageMorphStyle.Button
        profile == AnchoredLegacyProfileId.HomeMenuDestination -> PageMorphStyle.Menu
        else -> PageMorphStyle.Card
    }

internal object SharedViewFallbackMotion {
    // Curves follow CampusMeow OpenContainer.seamless (674248b3) with a shorter flight.
    private val backdropEasing = CubicBezierEasing(0.30f, 0f, 0.20f, 1f)
    private val openEasing = CubicBezierEasing(0.30f, 0f, 0.10f, 1f)
    private val closeEasing = CubicBezierEasing(0.28f, 0.08f, 0.20f, 1f)
    val open = tween<Float>(400, easing = openEasing)
    val close = tween<Float>(333, easing = closeEasing)
    val backgroundOpen = tween<Float>(open.durationMillis, easing = Easing { t ->
        backdropEasing.transform(((t - 0.04f) / 0.96f).coerceIn(0f, 1f))
    })
    val backgroundClose = tween<Float>(close.durationMillis, easing = Easing { t ->
        backdropEasing.transform(((t - 0.08f) / 0.92f).coerceIn(0f, 1f))
    })

}

private val seamlessHandoffEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val seamlessSurfaceEasing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

internal fun seamlessDestinationAlpha(progress: Float): Float =
    seamlessHandoffEasing.transform(((progress - 0.04f) / 0.20f).coerceIn(0f, 1f))

internal fun seamlessSurfaceMix(progress: Float): Float =
    seamlessSurfaceEasing.transform((progress / 0.24f).coerceIn(0f, 1f))

internal fun floatingAddPageAlpha(expansion: Float): Float =
    seamlessHandoffEasing.transform(((expansion - 0.16f) / 0.26f).coerceIn(0f, 1f))

internal fun floatingAddArtworkAlpha(expansion: Float): Float =
    1f - seamlessHandoffEasing.transform((expansion / 0.08f).coerceIn(0f, 1f))

internal val UnanchoredPageMotion = tween<Float>(240, easing = FastOutSlowInEasing)

internal fun unanchoredPageStart(full: Rect): Rect = Rect(
    full.left + full.width * 0.04f, full.top + full.height * 0.04f,
    full.right - full.width * 0.04f, full.bottom - full.height * 0.04f,
)

/** Edge sources begin moving toward the page center as the shell expands. */
internal fun seamlessPageTravel(source: Rect, target: Rect, progress: Float): Float {
    val position = progress.coerceIn(0f, 1f)
    val distance = abs(source.center.y - target.center.y) / (target.height / 2f).coerceAtLeast(1f)
    val edgeStrength = ((distance - 0.35f) / 0.65f).coerceIn(0f, 1f)
    return position + 0.60f * edgeStrength * position * (1f - position)
}

internal fun sharedViewRect(source: Rect, target: Rect, progress: Float, verticalProgress: Float): Rect {
    if (progress == 0f && verticalProgress == 0f) return source
    if (progress == 1f && verticalProgress == 1f) return target
    val amount = progress.coerceIn(0f, 1f)
    val width = lerp(source.width, target.width, amount)
    val height = lerp(source.height, target.height, amount)
    val x = lerp(source.center.x, target.center.x, amount)
    val y = lerp(source.center.y, target.center.y, verticalProgress.coerceIn(0f, 1f))
    return Rect(x - width / 2f, y - height / 2f, x + width / 2f, y + height / 2f)
}

internal fun floatingAddReturnGeometry(
    source: Rect,
    sourceRadiusPx: Float,
    from: HomeAnchoredMorphGeometry,
    progress: Float,
    verticalProgress: Float,
): HomeAnchoredMorphGeometry {
    if (progress == 1f && verticalProgress == 1f) return from
    val landingProgress = progress.coerceIn(0f, 1f)
    val expansion = from.expansionProgress * landingProgress
    return from.copy(
        rect = sharedViewRect(source, from.rect, progress, verticalProgress),
        cornerRadiusPx = lerp(sourceRadiusPx, from.cornerRadiusPx, landingProgress),
        sourceAlpha = if (expansion < 0.25f) 1f else 0f,
        contentAlpha = seamlessDestinationAlpha(expansion),
        pathProgress = verticalProgress,
        expansionProgress = expansion,
    )
}

internal fun sharedViewGeometry(
    source: Rect,
    target: Rect,
    sourceRadiusPx: Float,
    targetRadiusPx: Float,
    progress: Float,
    verticalProgress: Float,
): HomeAnchoredMorphGeometry {
    val amount = progress.coerceIn(0f, 1f)
    return HomeAnchoredMorphGeometry(
        rect = sharedViewRect(source, target, progress, verticalProgress),
        cornerRadiusPx = lerp(sourceRadiusPx, targetRadiusPx, amount),
        sourceScale = 1f,
        sourceAlpha = if (progress < 0.25f) 1f else 0f,
        surfaceAlpha = 1f,
        contentAlpha = seamlessDestinationAlpha(progress),
        pathProgress = verticalProgress,
        expansionProgress = amount,
    )
}
