package com.xiaomanjun.sleepdownschedule.ui.material

import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadSampledBitmap
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val themeAccentCache = android.util.LruCache<String, Int>(6)
private val themeAccentMutex = Mutex()
internal const val DefaultThemeAccent = 0xFF007AFF.toInt()

// Google Monet (Material Color Utilities) Score & Vibrant HCT parameters.
// Tuned with stronger chroma weighting so vivid foreground accents win over large muted backgrounds.
private const val MonetTargetChroma = 48.0
private const val MonetWeightProportion = 0.45
private const val MonetWeightChromaAbove = 0.55
private const val MonetWeightChromaBelow = 0.45
private const val MonetCutoffChroma = 15f
private const val MonetCutoffExcitedProportion = 0.01

/** One small source decode per wallpaper; all Activities and native dialogs share the result. */
@Composable
internal fun rememberWallpaperThemeAccent(config: ScheduleConfigEntity): Int =
    rememberWallpaperThemeAccent(config.wallpaperUri)

@Composable
internal fun rememberWallpaperThemeAccent(wallpaperUri: String?): Int {
    if (!LocalPersonalizedAccentEnabled.current) return DefaultThemeAccent
    val host = LocalContext.current.applicationContext
    val uri = wallpaperUri?.takeIf { it.isNotBlank() } ?: return DefaultThemeAccent
    val seed by produceState(themeAccentCache.get(uri) ?: DefaultThemeAccent, uri) {
        value = withContext(Dispatchers.IO) {
            themeAccentMutex.withLock {
                themeAccentCache.get(uri) ?: run {
                    val bitmap = loadSampledBitmap(host, uri.toUri(), maxDimension = 256)
                    val extracted = try { wallpaperThemeAccent(bitmap) ?: DefaultThemeAccent }
                        finally { bitmap?.recycle() }
                    themeAccentCache.put(uri, extracted)
                    extracted
                }
            }
        }
    }
    return seed
}

@Immutable
internal data class GlowHomeAccents(val button: Int, val dock: Int)

@Composable
internal fun rememberGlowHomeAccents(
    config: ScheduleConfigEntity,
    dockDark: Boolean
): GlowHomeAccents? {
    val usesCoui = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val personalizedEnabled = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled.current
    if (!usesCoui && !personalizedEnabled) return null
    val wallpaperAccent = rememberWallpaperThemeAccent(config)
    if (!usesCoui && wallpaperAccent == DefaultThemeAccent) return null
    return remember(wallpaperAccent, dockDark) {
        glowHomeAccents(wallpaperAccent, dockDark)
    }
}

/** The Dock has its own tinted material. Raw wallpaper luminance is not its surface tone. */
internal fun glowHomeAccents(seed: Int, dockDark: Boolean): GlowHomeAccents =
    GlowHomeAccents(seed, contrastingAccent(seed, if (dockDark) Color.BLACK else Color.WHITE))

/** 跨品牌 COUI Dock 也沿用墙纸强调色；不要求私有 ColorOS 资源可用。 */
@Composable
internal fun rememberGlowDockAccent(config: ScheduleConfigEntity, dockDark: Boolean): Int {
    val wallpaperAccent = rememberWallpaperThemeAccent(config)
    return remember(wallpaperAccent, dockDark) {
        contrastingAccent(wallpaperAccent, if (dockDark) Color.BLACK else Color.WHITE)
    }
}

private class QuantizedBucket {
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var count = 0
}

private data class ScoredSwatch(
    val hue: Float,
    val chroma: Float,
    val tone: Float,
    val population: Int,
)

/**
 * Extracts a vivid control accent seed from [bitmap] using a Google Monet-inspired pipeline:
 * 5-bit RGB bucket quantization -> M3 HCT (CAM16 + CIE L*) conversion -> Monet hue-neighborhood
 * excited proportion & chroma scoring -> Vibrant HCT tonal mapping near the sRGB chroma peak.
 */
internal fun wallpaperThemeAccent(bitmap: Bitmap?): Int? {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    val width = bitmap.width
    val height = bitmap.height
    val stepX = (width / 64).coerceAtLeast(1)
    val stepY = (height / 64).coerceAtLeast(1)
    val row = IntArray(width)
    val buckets = HashMap<Int, QuantizedBucket>(256)
    var y = 0
    while (y < height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        var x = 0
        while (x < width) {
            val pixel = row[x]
            if (Color.alpha(pixel) >= 128) {
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
                val bucket = buckets.getOrPut(key) { QuantizedBucket() }
                bucket.sumR += r
                bucket.sumG += g
                bucket.sumB += b
                bucket.count++
            }
            x += stepX
        }
        y += stepY
    }
    if (buckets.isEmpty()) return null

    val hct = FloatArray(3)
    val hsv = FloatArray(3)
    val huePopulation = IntArray(360)
    val candidates = ArrayList<ScoredSwatch>(buckets.size)
    var totalChromaticPopulation = 0

    for (bucket in buckets.values) {
        val rgb = Color.rgb(
            (bucket.sumR / bucket.count).toInt(),
            (bucket.sumG / bucket.count).toInt(),
            (bucket.sumB / bucket.count).toInt(),
        )
        ColorUtils.colorToM3HCT(rgb, hct)
        val hue = ((hct[0] % 360f) + 360f) % 360f
        val chroma = hct[1]
        val tone = hct[2]
        val isChromatic = if (chroma >= MonetCutoffChroma) {
            true
        } else if (tone < 16f && chroma >= 5f) {
            // Very dark chromatic wallpapers compress CAM16 chroma near black; preserve their hue.
            Color.colorToHSV(rgb, hsv)
            hsv[1] >= 0.22f
        } else {
            false
        }
        if (!isChromatic) continue
        val hueBin = floor(hue).toInt().coerceIn(0, 359)
        huePopulation[hueBin] += bucket.count
        totalChromaticPopulation += bucket.count
        candidates.add(ScoredSwatch(hue = hue, chroma = chroma, tone = tone, population = bucket.count))
    }
    if (candidates.isEmpty() || totalChromaticPopulation <= 0) return null

    var bestSwatch: ScoredSwatch? = null
    var bestScore = Double.NEGATIVE_INFINITY
    var fallbackSwatch: ScoredSwatch? = null
    var fallbackScore = Double.NEGATIVE_INFINITY

    for (swatch in candidates) {
        val center = floor(swatch.hue).toInt().coerceIn(0, 359)
        var excitedCount = 0
        for (offset in -15..15) {
            excitedCount += huePopulation[(center + offset + 360) % 360]
        }
        val excitedProportion = excitedCount.toDouble() / totalChromaticPopulation.toDouble()
        val proportionScore = excitedProportion * 100.0 * MonetWeightProportion
        val chromaWeight = if (swatch.chroma < MonetTargetChroma) MonetWeightChromaBelow else MonetWeightChromaAbove
        val chromaScore = (swatch.chroma - MonetTargetChroma) * chromaWeight
        val score = proportionScore + chromaScore

        if (score > fallbackScore) {
            fallbackScore = score
            fallbackSwatch = swatch
        }
        if (excitedProportion >= MonetCutoffExcitedProportion && score > bestScore) {
            bestScore = score
            bestSwatch = swatch
        }
    }

    val chosen = bestSwatch ?: fallbackSwatch ?: return null
    return monetVibrantSeed(chosen.hue, chosen.chroma)
}

/**
 * Maps a Monet hue/chroma into a balanced, clean control accent shared across light and dark modes:
 * vivid enough to stay lively on dark surfaces while avoiding oversaturated neon tones on light cards.
 */
private fun monetVibrantSeed(hue: Float, sourceChroma: Float): Int {
    val targetChroma = (sourceChroma * 1.12f).coerceIn(48f, 64f)
    val baseTone = when {
        hue in 80f..125f -> 64f
        hue in 45f..80f -> 60f
        hue in 125f..210f -> 58f
        hue in 210f..325f -> 55f
        else -> 55f
    }
    var color = ColorUtils.M3HCTToColor(hue, targetChroma, baseTone)
    val hsv = FloatArray(3)
    Color.colorToHSV(color, hsv)
    if (hsv[2] < 0.68f) {
        color = ColorUtils.M3HCTToColor(hue, targetChroma, (baseTone + 5f).coerceAtMost(68f))
    }
    return color
}

/** Preserve perceptual CAM16 hue and balanced chroma while adjusting HCT tone against a resolved surface. */
internal fun contrastingAccent(seed: Int, background: Int): Int {
    val brighten = ColorUtils.calculateLuminance(background) < 0.18
    if (seed == DefaultThemeAccent) {
        // Keep the built-in system blue pure and crisp when no wallpaper accent is active;
        // CAM16 chroma clamping otherwise desaturates #007AFF into a dull slate blue.
        val presets = if (brighten) {
            intArrayOf(0xFF1A8CFF.toInt(), 0xFF3399FF.toInt())
        } else {
            intArrayOf(0xFF006FD6.toInt(), 0xFF0066CC.toInt())
        }
        for (preset in presets) {
            if (ColorUtils.calculateContrast(preset, background) >= 4.5) return preset
        }
    }
    val hct = FloatArray(3)
    ColorUtils.colorToM3HCT(seed, hct)
    val hue = hct[0]
    val targetChroma = hct[1].coerceIn(48f, 68f)
    val preferredTone = if (brighten) maxOf(hct[2], 66f).coerceAtMost(74f)
    else minOf(hct[2], 48f).coerceAtLeast(38f)
    val candidate = ColorUtils.M3HCTToColor(hue, targetChroma, preferredTone)
    if (ColorUtils.calculateContrast(candidate, background) >= 4.5) return candidate

    var low = 0f
    var high = 1f
    val boundTone = if (brighten) 100f else 0f
    repeat(18) {
        val amount = (low + high) / 2f
        val tone = preferredTone + (boundTone - preferredTone) * amount
        if (ColorUtils.calculateContrast(ColorUtils.M3HCTToColor(hue, targetChroma, tone), background) >= 4.5) {
            high = amount
        } else {
            low = amount
        }
    }
    val resolvedTone = preferredTone + (boundTone - preferredTone) * high
    return ColorUtils.M3HCTToColor(hue, targetChroma, resolvedTone)
}
