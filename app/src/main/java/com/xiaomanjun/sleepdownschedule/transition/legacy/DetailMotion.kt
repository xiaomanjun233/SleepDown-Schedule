package com.xiaomanjun.sleepdownschedule.transition.legacy

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.PI
import kotlin.math.sin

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
