package com.xiaomanjun.sleepdownschedule.transition.legacy

import kotlin.math.abs

/** The host supplies editor depth; Home does not read another feature's motion parameters. */
internal fun homeOverlayDepthProgress(zoom: Float, editorBackgroundScale: Float): Float {
    val depthRange = maxOf(
        abs(editorBackgroundScale - 1f),
        abs(HomeMenuDestinationEduBackgroundScale - 1f)
    ).coerceAtLeast(0.001f)
    return (abs(zoom - 1f) / depthRange).coerceIn(0f, 1f)
}
