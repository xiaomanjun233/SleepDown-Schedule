package com.itos.coui.sheet

import android.graphics.Typeface
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.itos.coui.text.couiTextStyle
import com.itos.coui.text.couiWeightedTypeface
import com.itos.coui.theme.CouiTheme
import kotlin.math.roundToInt

internal enum class SheetTextKind { Title, Button }

/** Panel 操作文字沿 COUIMenuItemStyle，保留 dp 字号。 */
@Composable
internal fun rememberSheetButtonTextStyle(): TextStyle {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val weight = 500
    val family = CouiTheme.typography.dialogButtonFontFamily
    val typeface = if (family != null) {
        LocalFontFamilyResolver.current.resolve(family, FontWeight(weight), fontSynthesis = FontSynthesis.None).value as Typeface
    } else remember(weight) { couiWeightedTypeface("sans-serif-medium", weight) }
    return remember(configuration, density, typeface) {
        val pixels = 14f * density.density
        val spacing = if (Build.VERSION.SDK_INT >= 35) 1.143f else 1f
        couiTextStyle(typeface, weight, pixels.roundToInt().toFloat(), spacing,
            includeFontPadding = true, density = density).copy(letterSpacing = 0.sp)
    }
}

/** 兼容 SleepDown SheetToolbar(title, ...) 的标题样式；Panel 标题沿 HeadlineS。 */
@Composable
internal fun rememberSheetTextStyle(kind: SheetTextKind): TextStyle {
    if (kind == SheetTextKind.Button) return rememberSheetButtonTextStyle()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    return remember(kind, configuration, density) {
        val weight = 550
        val typeface = couiWeightedTypeface("sans-serif-medium", weight)
        val pixels = with(density) { 18.sp.toPx() }
        val spacing = if (Build.VERSION.SDK_INT >= 35) 1.1429f else 1.15f
        couiTextStyle(typeface, weight, pixels.roundToInt().toFloat(), spacing,
            includeFontPadding = true, density = density).copy(letterSpacing = 0.sp)
    }
}
