package com.xiaomanjun.sleepdownschedule.core.ui.text

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

/** Preserve an accent's hue while making ordinary-sized text readable on a known surface. */
internal fun readableAccentColor(accent: Color, background: Color, minimumContrast: Float = 4.5f): Color {
    val opaque = accent.copy(alpha = 1f)
    fun contrast(color: Color): Float {
        val first = color.luminance()
        val second = background.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }
    if (contrast(opaque) >= minimumContrast) return opaque
    val target = if (contrast(Color.Black) >= contrast(Color.White)) Color.Black else Color.White
    var low = 0f
    var high = 1f
    repeat(14) {
        val middle = (low + high) / 2f
        if (contrast(androidx.compose.ui.graphics.lerp(opaque, target, middle)) >= minimumContrast) high = middle else low = middle
    }
    return androidx.compose.ui.graphics.lerp(opaque, target, high)
}

private val HomeNotFrozen = object : State<Boolean> { override val value = false }
internal val LocalHomeBackgroundFrozen = compositionLocalOf<State<Boolean>> { HomeNotFrozen }

/** Pause CPU wallpaper/foreground decisions during page motion without freezing live glass. */
internal val LocalHomeTextContrastFrozen = compositionLocalOf<State<Boolean>> { HomeNotFrozen }

internal class CourseTextBackground(
    private val isFrozen: () -> Boolean,
    val flatLuminance: Float? = null,
    val flatAccentInk: Color? = null,
    val sample: (Rect) -> FloatArray?
) {
    val frozen: Boolean get() = isFrozen()
}

internal val LocalCourseTextBackground = compositionLocalOf<CourseTextBackground?> { null }

/** The page keeps its current text contrast while cards move under the wallpaper. */
private val CourseTextAtRest = object : State<Boolean> { override val value = false }
internal val LocalCourseTextMotionFrozen = compositionLocalOf<State<Boolean>> { CourseTextAtRest }

/** Keep the supplied text color fixed; add a soft opposite-color shadow only where needed. */
internal fun softTextShadowStrength(
    luminances: FloatArray,
    textLuminance: Float,
    textAlpha: Float = 1f,
    currentStrength: Float = 0f
): Float {
    if (!textLuminance.isFinite()) return 0f
    val foreground = textLuminance.coerceIn(0f, 1f)
    val ratios = luminances.filter { it.isFinite() }.map { value ->
        val background = value.coerceIn(0f, 1f)
        val opaqueContrast = (maxOf(foreground, background) + 0.05f) / (minOf(foreground, background) + 0.05f)
        1f + (opaqueContrast - 1f) * textAlpha.coerceIn(0f, 1f)
    }.sorted()
    if (ratios.isEmpty()) return 0f
    val difficultContrast = ratios[((ratios.size - 1) * 0.10f).toInt()]
    val exitThreshold = if (currentStrength > 0f) 6.0f else 5.2f
    if (difficultContrast >= exitThreshold) return 0f
    val strength = ((5.2f - difficultContrast) / 4.2f).coerceIn(0.125f, 1f)
    return (strength * 8f).roundToInt() / 8f
}

private fun courseHue(seed: Color): Float {
    val high = maxOf(seed.red, seed.green, seed.blue)
    val low = minOf(seed.red, seed.green, seed.blue)
    val delta = high - low
    return if (delta < 0.0001f) 0f else {
        val sector = when (high) {
            seed.red -> (seed.green - seed.blue) / delta
            seed.green -> (seed.blue - seed.red) / delta + 2f
            else -> (seed.red - seed.green) / delta + 4f
        }
        (sector * 60f + 360f) % 360f
    }
}

/**
 * Resolve vivid, legible course ink using Google Material 3's HCT color space (CAM16 + CIE L*).
 * Keeps perceptual hue locked and chroma near the sRGB peak at the tone closest to mid-tone
 * that still clears [minimumContrast], avoiding the muddy desaturation of linear RGB lerping.
 */
internal fun vividAccentInkColor(
    seed: Color,
    background: Color,
    minimumContrast: Float = 4.5f,
): Color {
    val bgArgb = background.copy(alpha = 1f).toArgb()
    val hct = FloatArray(3)
    ColorUtils.colorToM3HCT(seed.copy(alpha = 1f).toArgb(), hct)
    val hue = hct[0]
    val sourceChroma = hct[1]
    if (sourceChroma < 8f) {
        return readableAccentColor(seed, background, minimumContrast)
    }
    val brighten = ColorUtils.calculateLuminance(bgArgb) < 0.18
    // Material 3 Expressive keeps vibrant on-container chroma high rather than halving saturation.
    val targetChroma = maxOf(sourceChroma * 1.15f, 58f).coerceAtMost(84f)
    val lowBound = if (brighten) 52f else 0f
    val highBound = if (brighten) 100f else 68f
    val seedTone = hct[2].coerceIn(lowBound, highBound)
    val preferred = ColorUtils.M3HCTToColor(hue, targetChroma, seedTone)
    if (ColorUtils.calculateContrast(preferred, bgArgb) >= minimumContrast) {
        // Choose the most vibrant achievable tone closer to mid-tone if already well past target.
        val edge = if (brighten) lowBound else highBound
        val edgeCandidate = ColorUtils.M3HCTToColor(hue, targetChroma, edge)
        if (ColorUtils.calculateContrast(edgeCandidate, bgArgb) >= minimumContrast) {
            return Color(edgeCandidate)
        }
        var lo = if (brighten) lowBound else seedTone
        var hi = if (brighten) seedTone else highBound
        repeat(16) {
            val mid = (lo + hi) * 0.5f
            val ok = ColorUtils.calculateContrast(ColorUtils.M3HCTToColor(hue, targetChroma, mid), bgArgb) >= minimumContrast
            if (brighten) {
                if (ok) hi = mid else lo = mid
            } else {
                if (ok) lo = mid else hi = mid
            }
        }
        return Color(ColorUtils.M3HCTToColor(hue, targetChroma, if (brighten) hi else lo))
    }
    val limit = if (brighten) highBound else lowBound
    var lo = if (brighten) seedTone else limit
    var hi = if (brighten) limit else seedTone
    repeat(16) {
        val mid = (lo + hi) * 0.5f
        val ok = ColorUtils.calculateContrast(ColorUtils.M3HCTToColor(hue, targetChroma, mid), bgArgb) >= minimumContrast
        if (brighten) {
            if (ok) hi = mid else lo = mid
        } else {
            if (ok) lo = mid else hi = mid
        }
    }
    return Color(ColorUtils.M3HCTToColor(hue, targetChroma, if (brighten) hi else lo))
}

/** Wallpaper lettering keeps the course hue and vivid M3 HCT chroma at WCAG AA contrast. */
internal fun courseTextColorForPage(seed: Color, hasWallpaper: Boolean, lightText: Boolean): Color {
    if (!hasWallpaper) {
        val hct = FloatArray(3)
        ColorUtils.colorToM3HCT(seed.copy(alpha = 1f).toArgb(), hct)
        val chroma = if (hct[1] < 8f) 0f else maxOf(hct[1] * 1.1f, 54f).coerceAtMost(78f)
        val tone = maxOf(hct[2], 78f).coerceAtMost(84f)
        return Color(ColorUtils.M3HCTToColor(hct[0], chroma, tone))
    }
    // Real dark glass cards sit slightly above #121212 (lum ~ 0.02); resolving against #272729
    // keeps dark-mode colored text brighter, electric-vivid, and >= 4.5:1 on frosted cards.
    val referenceSurface = if (lightText) Color(0xFF272729) else Color.White
    return vividAccentInkColor(seed, referenceSurface, minimumContrast = 4.5f)
}

/** Choose the higher-contrast shadow for the actual colored glyph, not the page foreground. */
internal fun courseTextNeedsDarkShadow(color: Color): Boolean = color.luminance() > 0.17912878f

/** Colored course ink uses a white diffuse halo on bright surfaces, per the visual policy. */
internal fun coloredCourseShadowIsWhite(luminances: FloatArray): Boolean {
    var sum = 0f
    var count = 0
    for (value in luminances) if (value.isFinite()) { sum += value; count++ }
    return count > 0 && sum / count >= 0.5f
}
