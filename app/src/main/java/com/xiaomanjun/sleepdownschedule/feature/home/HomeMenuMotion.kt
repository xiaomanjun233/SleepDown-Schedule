package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import com.xiaomanjun.sleepdownschedule.glass.GlassDropletGeometry
import kotlin.math.exp
import kotlin.math.pow

/** Each renderer keeps its own timing. A reversal uses the clock of the original menu. */
internal enum class HomeMenuMotion(val openMillis: Int, val closeMillis: Int) {
    Glow(HomeDropletOpenDurationMillis, HomeDropletCloseDurationMillis),
    Liquid(650, 360);

    fun frame(source: Rect, target: Rect, progress: Float, closing: Boolean, density: Float,
              targetCorner: Float): HomeDropletFrame {
        if (this == Glow) return homeDropletFrame(source, target, progress, closing, density, targetCorner)
        val p = progress.coerceIn(0f, 1f)
        val ms = if (closing) (1f - p) * closeMillis else p * openMillis
        val track = if (closing) Closing else Opening
        val segment = track.segment(ms)
        fun sample(channel: Int) = track.sample(ms, segment, channel)
        val sourceMix = if (closing) dropletReveal(0f, 300f, ms) else 1f - dropletReveal(0f, 40f, ms)
        val w = sample(1) * lerp(target.width / 250f, source.width / 100f, sourceMix)
        val h = sample(2) * lerp(target.height / 146f, source.height / 36f, sourceMix)
        val x = lerp(source.center.x, target.center.x, sample(3))
        val y = lerp(source.center.y, target.center.y, sample(4))
        val bounds = when (p) {
            0f -> source
            1f -> target
            else -> Rect(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
        }
        val round = if (closing) dropletReveal(160f, 300f, ms) else 1f - dropletReveal(0f, 80f, ms)
        fun radius(channel: Int) = lerp(sample(channel) / 40f * targetCorner, source.height / 2, round)
        val glass = GlassDropletGeometry(bounds, radius(6), radiusX = radius(5),
            exponent = lerp(sample(7), 2f, round))
        // Critically damped defocus response, sampled on the geometry clock.
        val t = ms * (if (closing) .030f else .012f)
        val residual = (1f + t) * exp(-t)
        val defocus = if (closing) 1f - residual else if (p == 1f) 0f else residual * (1f - .82f * dropletReveal(180f, 300f, ms))
        val blur = if (closing) defocus else residual.pow(1.6f) * (1f - dropletReveal(220f, 340f, ms))
        return HomeDropletFrame(
            glass = glass,
            contentAlpha = if (closing) 1f - dropletReveal(0f, 160f, ms) else (ms / 80f).coerceAtMost(1f),
            sourceAlpha = if (closing) dropletReveal(80f, 200f, ms) else (1f - ms / 60f).coerceAtLeast(0f),
            motionBlur = 8f * density * blur,
            menuBlend = if (closing) 1f - dropletReveal(140f, 320f, ms) else dropletReveal(0f, 100f, ms),
            contentScale = if (closing) 1f + .08f * defocus else 1f + minOf(.18f, .6f * defocus),
            contentOffset = if (!closing) 0f else (if (target.center.y >= source.center.y) 45f else -45f) * density * defocus,
        )
    }
}

// MeowDesign MenuMorph calibration. Time, width, height, x/y travel, x/y radii, exponent.
// The 100×36 source and 250×146 panel are reference dimensions only.
private val Opening = ContourTrack(
    floatArrayOf(0f, 100f, 36f, 0f, 0f, 18f, 18f, 2f),
    floatArrayOf(30f, 82f, 35f, .04f, .09f, 26f, 17f, 2f),
    floatArrayOf(50f, 88f, 48f, .18f, .30f, 29f, 24f, 2f),
    floatArrayOf(70f, 114f, 78f, .38f, .58f, 42f, 39f, 2f),
    floatArrayOf(95f, 148f, 104f, .56f, .82f, 56f, 52f, 2f),
    floatArrayOf(125f, 188f, 126f, .75f, 1.02f, 68f, 60f, 2f),
    floatArrayOf(150f, 212f, 136f, .86f, 1.08f, 72f, 66f, 2f),
    floatArrayOf(175f, 229f, 142f, .93f, 1.10f, 74f, 68f, 2f),
    floatArrayOf(200f, 241f, 144f, .98f, 1.08f, 72f, 68f, 2f),
    floatArrayOf(225f, 249f, 146.2f, 1.01f, 1.05f, 68f, 64f, 2.2f),
    floatArrayOf(275f, 254f, 146.8f, 1.01f, 1.02f, 56f, 58f, 2.8f),
    floatArrayOf(325f, 252f, 146.2f, 1.005f, 1f, 46f, 48f, 2.7f),
    floatArrayOf(425f, 250.5f, 146f, 1f, .995f, 40f, 40f, 2.5f),
    floatArrayOf(650f, 250f, 146f, 1f, 1f, 40f, 40f, 2.5f),
)
private val Closing = ContourTrack(
    floatArrayOf(0f, 250f, 146f, 1f, 1f, 40f, 40f, 2.5f),
    floatArrayOf(25f, 244f, 144f, .97f, 1.05f, 50f, 50f, 2.4f),
    floatArrayOf(60f, 225f, 140f, .89f, 1.08f, 66f, 64f, 2f),
    floatArrayOf(85f, 200f, 134f, .79f, 1.05f, 68f, 63f, 2f),
    floatArrayOf(110f, 174f, 124f, .67f, .94f, 62f, 58f, 2f),
    floatArrayOf(140f, 136f, 104f, .49f, .74f, 52f, 50f, 2f),
    floatArrayOf(175f, 106f, 86f, .32f, .48f, 42f, 42f, 2f),
    floatArrayOf(210f, 92f, 68f, .17f, .26f, 36f, 33f, 2f),
    floatArrayOf(245f, 90f, 50f, .05f, .10f, 28f, 25f, 2f),
    floatArrayOf(300f, 98f, 37f, 0f, -.02f, 20f, 18.5f, 2f),
    floatArrayOf(360f, 100f, 36f, 0f, 0f, 18f, 18f, 2f),
)

/** Monotone cubic Hermite interpolation. Zero slopes at extrema prevent extra rebounds. */
private class ContourTrack(private vararg val keys: FloatArray) {
    private val slopes = Array(keys.size) { i ->
        FloatArray(keys[i].size) { c ->
            if (i == 0 || i == keys.lastIndex) return@FloatArray 0f
            val before = keys[i][0] - keys[i - 1][0]
            val after = keys[i + 1][0] - keys[i][0]
            val a = (keys[i][c] - keys[i - 1][c]) / before
            val b = (keys[i + 1][c] - keys[i][c]) / after
            if (a * b <= 0f) 0f else 3f * (before + after) / ((2f * after + before) / a + (after + 2f * before) / b)
        }
    }

    fun segment(ms: Float): Int {
        var i = 0
        while (i < keys.lastIndex - 1 && keys[i + 1][0] < ms) i++
        return i
    }

    fun sample(ms: Float, i: Int, channel: Int): Float {
        val span = keys[i + 1][0] - keys[i][0]
        val t = ((ms - keys[i][0]) / span).coerceIn(0f, 1f)
        val value = lerp(keys[i][channel], keys[i + 1][channel], t * t * (3f - 2f * t))
        return value + span * t * (1f - t) * ((1f - t) * slopes[i][channel] - t * slopes[i + 1][channel])
    }
}
