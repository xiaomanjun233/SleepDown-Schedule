package com.itos.coui.text

import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private data class CouiTypefaceKey(val family: String, val weight: Int)

private val couiTypefaceCache = ConcurrentHashMap<CouiTypefaceKey, Typeface>()
private val couiFontFamilyCache = ConcurrentHashMap<CouiTypefaceKey, FontFamily>()

internal fun couiWeightedTypeface(family: String, weight: Int): Typeface {
    val key = CouiTypefaceKey(family, weight)
    return couiTypefaceCache.getOrPut(key) {
        val base = Typeface.create(family, Typeface.NORMAL)
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> Typeface.create(base, weight, false)
            weight >= 600 -> Typeface.create(base, Typeface.BOLD)
            else -> base
        }
    }
}

private fun cachedFontFamily(family: String, weight: Int, typeface: Typeface): FontFamily =
    couiFontFamilyCache.getOrPut(CouiTypefaceKey(family, weight)) { FontFamily(typeface) }

internal fun warmCouiTypefaces() {
    listOf(
        "sans-serif" to 400,
        "sans-serif-medium" to 500,
        "sans-serif-medium" to 550,
        "sans-serif-semibold" to 700,
    ).forEach { (family, weight) ->
        val typeface = couiWeightedTypeface(family, weight)
        cachedFontFamily(family, weight, typeface)
    }
}

/** 共用 TextView 字体度量和行距算法，角色、字体来源及预设仍由组件持有。 */
internal fun couiTextStyle(typeface: Typeface, weight: Int, pixels: Float, lineSpacing: Float,
    includeFontPadding: Boolean, density: Density): TextStyle {
    val metrics = Paint().apply { this.typeface = typeface; textSize = pixels }.fontMetricsInt
    val base = metrics.descent - metrics.ascent
    // lineSpacingMultiplier 作用于 ascent/descent；额外间距在行下方，末行不加。
    val height = base + (base * (lineSpacing - 1f)).roundToInt()
    val resolvedFamily = couiTypefaceCache.entries.firstOrNull { it.value === typeface }?.key?.let {
        cachedFontFamily(it.family, it.weight, typeface)
    } ?: FontFamily(typeface)
    return TextStyle(fontFamily = resolvedFamily, fontWeight = FontWeight(weight), fontSynthesis = FontSynthesis.None,
        fontSize = with(density) { pixels.toSp() }, lineHeight = with(density) { height.toFloat().toSp() },
        platformStyle = PlatformTextStyle(includeFontPadding = includeFontPadding),
        lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Top,
            trim = LineHeightStyle.Trim.LastLineBottom, mode = LineHeightStyle.Mode.Minimum))
}

/** COUIChangeTextUtil.adaptFontSize；pixels 已完成 SP 转换取整，保留除缩放后的再次取整。 */
internal fun couiAdaptFontSize(pixels: Float, configuration: Configuration, maxScale: Float): Float {
    val scale = if (configuration.densityDpi == 300 || configuration.densityDpi == 296 ||
        configuration.smallestScreenWidthDp <= 210) 1f else configuration.fontScale
    return (pixels / scale).roundToInt() * scale.coerceAtMost(maxScale)
}
