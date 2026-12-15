package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.performance.homeWallpaperRenderKey
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.setStatusBarDarkIcons
import com.xiaomanjun.sleepdownschedule.core.ui.material.HomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.HomeReadabilityContext
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeWallpaperTextAreas
import com.xiaomanjun.sleepdownschedule.feature.home.day.homeStatusBarWallpaperLuminance
import com.xiaomanjun.sleepdownschedule.feature.home.day.rememberHomeWallpaperLightStyle
import com.xiaomanjun.sleepdownschedule.glass.ui.AdaptiveGlassState
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberFallbackAdaptiveGlassState
import com.xiaomanjun.sleepdownschedule.model.AppState

/** Contrast and material choices all use the same wallpaper crop and displayed configuration. */
internal class HomeAppearance(
    val readability: HomeReadabilityContext,
    val textAreas: HomeWallpaperTextAreas?,
    val lightStyle: Boolean?,
    val adaptiveGlass: AdaptiveGlassState,
    val darkTheme: Boolean,
    val hasWallpaper: Boolean,
    val chromeDark: Boolean,
    val foreground: Int?,
    val style: HomeMaterialStyle?,
    val buttonAccent: Int?,
    val dockAccent: Int?,
    val wallpaperReady: Boolean,
    val noWallpaper: Boolean
)

@Composable
internal fun rememberHomeAppearance(
    state: AppState,
    visualState: AppState,
    wallpaperImages: HomeWallpaperImages,
    homeWindow: HomeWindowGeometry,
    screen: Screen,
    motion: HomePageMotion,
    homeBackgroundFreezeActive: Boolean,
    personalizationPreviewState: PersonalizationPreviewState,
    assistantVisible: Boolean,
    versionWelcomeVisible: Boolean
): HomeAppearance {
    val homeReadabilityContext = remember(
        wallpaperImages.readabilityBitmap,
        visualState.config,
        homeWindow.size,
        homeWindow.inWindow
    ) {
        HomeReadabilityContext(
            bitmap = wallpaperImages.readabilityBitmap,
            config = visualState.config,
            rootSize = homeWindow.size,
            rootOffsetInWindow = homeWindow.inWindow
        )
    }
    val appDarkTheme = appUsesDarkTheme(visualState.config)
    val expectedWallpaperRenderKey = homeWallpaperRenderKey(visualState.config, appDarkTheme)
    val homeWallpaperTextAreas = remember(visualState.config.id) { HomeWallpaperTextAreas() }
    val homeWallpaperLightStyle = rememberHomeWallpaperLightStyle(
        homeReadabilityContext,
        homeWallpaperTextAreas,
        savedConfig = state.config,
        darkDefaultWallpaper = appDarkTheme,
        frozen = !state.loaded || screen !is Screen.Home || motion.moving || homeBackgroundFreezeActive ||
            wallpaperImages.renderKey != expectedWallpaperRenderKey
    )
    val glowVisuals = LocalVisualEffects.current.usesCouiControls
    val adaptiveGlassState = rememberFallbackAdaptiveGlassState(visualState.config, homeWallpaperLightStyle)
    val homeChromeHasWallpaper = visualState.config.hasAnyWallpaper()
    val homeChromeForeground = adaptiveGlassState.contentColor.toArgb().takeIf { homeChromeHasWallpaper }
    val homeChromeDark = if (homeChromeHasWallpaper) !adaptiveGlassState.lightGlass else appDarkTheme
    val colorOsHomeAccents = com.xiaomanjun.sleepdownschedule.core.ui.material
        .rememberGlowHomeAccents(visualState.config, wallpaperDark = appDarkTheme, dockDark = homeChromeDark)
    val colorOsActiveDockAccent = if (screen is Screen.Home) colorOsHomeAccents?.dock
        else colorOsHomeAccents?.button?.let {
            com.xiaomanjun.sleepdownschedule.core.ui.material.contrastingAccent(
                it, MaterialTheme.colorScheme.background.toArgb())
        }
    val homeChromeStyle = remember(glowVisuals, homeChromeDark, homeChromeHasWallpaper, homeChromeForeground) {
        if (!glowVisuals) null else HomeMaterialStyle(
            homeChromeDark, weatherMaterial = false, foreground = homeChromeForeground,
            sampleBrightness = if (homeChromeHasWallpaper && !homeChromeDark) 0.94f else 1f)
    }
    HomeStatusBar(homeReadabilityContext, appDarkTheme, screen, assistantVisible, versionWelcomeVisible)
    val wallpaperLoadFinished = !visualState.config.hasAnyWallpaper() ||
        wallpaperImages.renderKey == expectedWallpaperRenderKey
    val noWallpaperResolved =
        visualState.config.wallpaperUri.isNullOrBlank() &&
            wallpaperImages.renderKey == expectedWallpaperRenderKey &&
            wallpaperImages.source == null
    LaunchedEffect(wallpaperImages.renderKey, expectedWallpaperRenderKey) {
        if (wallpaperImages.renderKey == expectedWallpaperRenderKey) {
            // Keep the cheap GPU blur preview visible until the one final CPU-cached bitmap is
            // ready, then hand over without exposing the previously committed blur for a frame.
            personalizationPreviewState.clear(PersonalizeWallpaperBlurSlider)
        }
    }
    return HomeAppearance(
        homeReadabilityContext, homeWallpaperTextAreas.takeIf { homeChromeHasWallpaper },
        homeWallpaperLightStyle, adaptiveGlassState, appDarkTheme, homeChromeHasWallpaper,
        homeChromeDark, homeChromeForeground, homeChromeStyle, colorOsHomeAccents?.button,
        colorOsActiveDockAccent, wallpaperLoadFinished, noWallpaperResolved
    )
}

@Composable
private fun HomeStatusBar(
    homeReadabilityContext: HomeReadabilityContext,
    appDarkTheme: Boolean,
    screen: Screen,
    assistantVisible: Boolean,
    versionWelcomeVisible: Boolean
) {
    val context = LocalContext.current
    val statusBarWallpaperLuminance = remember(homeReadabilityContext) {
        homeStatusBarWallpaperLuminance(homeReadabilityContext)
    }
    var homeStatusBarDarkIcons by remember { mutableStateOf(!appDarkTheme) }
    LaunchedEffect(statusBarWallpaperLuminance, appDarkTheme) {
        homeStatusBarDarkIcons = homeStatusBarIconPolarity(
            statusBarWallpaperLuminance, homeStatusBarDarkIcons, appDarkTheme
        )
    }
    LaunchedEffect(screen, homeStatusBarDarkIcons, appDarkTheme, context, assistantVisible, versionWelcomeVisible) {
        if (versionWelcomeVisible) return@LaunchedEffect
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        window.setStatusBarDarkIcons(
            darkIcons = if (screen is Screen.Home && assistantVisible) false
                else if (screen is Screen.Home) homeStatusBarDarkIcons else !appDarkTheme
        )
    }
}

// Retain the previous polarity in the dead band while dragging the brightness slider.
internal fun homeStatusBarIconPolarity(luminance: Float?, darkIcons: Boolean, darkTheme: Boolean): Boolean =
    if (luminance == null) !darkTheme else if (darkIcons) luminance >= 0.46f else luminance >= 0.56f
