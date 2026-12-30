package com.xiaomanjun.sleepdownschedule.core.ui.chrome

import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.shadow.Shadow
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.normalizedHomeChromeBlurScale

internal val DayDockScrollPadding = 104.dp
internal val WeekDockScrollPadding = 132.dp
internal val DockScrollPadding = 132.dp
internal val LiquidHomeDockHeight = 56.dp

/** SleepDown Liquid Glass toolbar, dock, menu, overlay and sheet optics. Each host owns its layout and hit area. */
internal object LiquidChrome {
    val blur = 2.2.dp
    val lensHeight = 10.dp
    val lensAmount = 40.dp
    val pressExpansion = 4.dp
    val popupBlur = 6.dp
    val popupLensHeight = 12.dp
    val popupLensAmount = 24.dp
    val overlayBlur = 10.dp
    val overlayLensHeight = 14.dp
    val overlayLensAmount = 10.dp
    val overlayRimTopRatio = 0.60f
    val sheetBlur = 11.dp
    val sheetLensHeight = 12.dp
    val sheetLensAmount = 8.dp
    val sheetRimTopRatio = 0.65f
    val frostedBlur = 18.dp
    val frostedLensHeight = 13.dp
    val frostedLensAmount = 7.dp
    val dockIndicatorLensHeight = 12.dp
    val dockIndicatorLensAmount = 17.dp
    fun dockIndicatorTintAlpha(light: Boolean) = if (light) 0.06f else 0.36f
    // Align popup, dialog and sheet neutrals with Glow (CouiMaterialSurface / CouiDialogDefaults).
    fun popupTint(dark: Boolean) = (if (dark) ComposeColor(0xFF262628) else ComposeColor(0xFFF5F5F7))
        .copy(alpha = if (dark) 0.56f else 0.62f)
    fun overlayTint(dark: Boolean) = (if (dark) ComposeColor(0xFF292929) else ComposeColor(0xFFF7F7F9))
        .copy(alpha = if (dark) 0.70f else 0.72f)
    fun sheetTint(dark: Boolean) = (if (dark) ComposeColor(0xFF262628) else ComposeColor(0xFFF5F5F7))
        .copy(alpha = if (dark) 0.74f else 0.74f)
    val lightTint = ComposeColor(0xFFF5F5F5)
    val darkTint = ComposeColor(0xFF1E1E1E)
    fun fill(light: Boolean) = (if (light) lightTint else darkTint)
        .copy(alpha = homeChromeGlassSurfaceAlpha(light))
    private val lightActionShadow = Shadow(9.2.dp, DpOffset(0.dp, 4.5.dp), ComposeColor(0x1E000000))
    private val darkActionShadow = Shadow(8.dp, DpOffset(0.dp, 3.dp), ComposeColor(0x42000000))
    fun actionShadow(dark: Boolean) = if (dark) darkActionShadow else lightActionShadow
    private val lightOverlayShadow = Shadow(24.dp, DpOffset(0.dp, 8.dp), ComposeColor.Black.copy(alpha = 0.14f))
    private val darkOverlayShadow = Shadow(24.dp, DpOffset(0.dp, 8.dp), ComposeColor.Black.copy(alpha = 0.36f))
    fun overlayShadow(dark: Boolean) = if (dark) darkOverlayShadow else lightOverlayShadow
    val menuShadow = Shadow(10.dp, DpOffset(0.dp, 6.dp), ComposeColor.Black.copy(alpha = 0.08f))

    val buttonShadow = Shadow(
        radius = 7.dp,
        offset = DpOffset(0.dp, 1.dp),
        color = ComposeColor(0x1A000000)
    )
}

internal const val HomeDockLightFollowIntensity = 2f
internal const val HomeDockDarkFollowIntensity = 0.3f
internal val HomeLightGlassSurfaceColor = ComposeColor(0xFFF2F4F8)
internal val HomeLightGlassGradientColor = ComposeColor(0xFFF7F8FB)
internal val HomeLightGlassAccentColor = ComposeColor(0xFF0A84FF)
internal val HomeLightGlassSelectedAccentColor = ComposeColor(0xFF006FD6)
internal const val HomeLightGlassChromeTintAlpha = 0.54f
internal const val HomeLightGlassAccentTintAlpha = 0.24f
internal const val HomeLightGlassPanelTintAlpha = 0.15f
internal const val HomeLightGlassMenuTintAlpha = 0.14f
internal fun homeChromeGlassSurfaceAlpha(lightGlass: Boolean): Float =
    if (lightGlass) HomeLightGlassChromeTintAlpha else 0.45f
internal const val HomeHeaderGlassHighlightAlpha = 0.09f
internal const val HomeHeaderGlassShadowAlpha = 0.05f
internal const val HomeHeaderGlassOuterShadowAlpha = 0.018f
internal const val HomeHeaderGlassInnerShadowAlpha = 0.08f
internal fun homeChromeBlur(base: Dp, config: ScheduleConfigEntity): Dp =
    base * normalizedHomeChromeBlurScale(config.homeChromeBlurScale)

internal val HomeTopOverlayHeight = 178.dp
internal val HomeInitialTopInset = 122.dp
