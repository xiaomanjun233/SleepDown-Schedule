package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.core.wallpaper.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.wallpaper.homeWallpaperRenderKey
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.ui.interaction.setStatusBarDarkIcons
import com.xiaomanjun.sleepdownschedule.ui.material.rememberGlowHomeAccents
import com.xiaomanjun.sleepdownschedule.core.ui.material.HomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.HomeReadabilityContext
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.feature.home.HomeWallpaperTextAreas
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeWallpaperLightStyle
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
    darkOverlayVisible: Boolean,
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
    val glowHomeAccents = rememberGlowHomeAccents(visualState.config, dockDark = homeChromeDark)
    val glowActiveDockAccent = if (screen is Screen.Home) glowHomeAccents?.dock
        else glowHomeAccents?.button?.let {
            com.xiaomanjun.sleepdownschedule.ui.material.contrastingAccent(
                it, MaterialTheme.colorScheme.background.toArgb())
        }
    val homeChromeStyle = remember(glowVisuals, homeChromeDark, homeChromeHasWallpaper, homeChromeForeground) {
        if (!glowVisuals) null else HomeMaterialStyle(
            homeChromeDark, weatherMaterial = false, foreground = homeChromeForeground,
            sampleBrightness = if (homeChromeHasWallpaper && !homeChromeDark) 0.94f else 1f)
    }
    HomeStatusBar(
        darkIcons = !homeChromeDark,
        appDarkTheme = appDarkTheme,
        screen = screen,
        assistantVisible = darkOverlayVisible,
        versionWelcomeVisible = versionWelcomeVisible
    )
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
        homeChromeDark, homeChromeForeground, homeChromeStyle, glowHomeAccents?.button,
        glowActiveDockAccent, wallpaperLoadFinished, noWallpaperResolved
    )
}

@Composable
private fun HomeStatusBar(
    darkIcons: Boolean,
    appDarkTheme: Boolean,
    screen: Screen,
    assistantVisible: Boolean,
    versionWelcomeVisible: Boolean
) {
    val context = LocalContext.current
    LaunchedEffect(screen, darkIcons, appDarkTheme, context, assistantVisible, versionWelcomeVisible) {
        if (versionWelcomeVisible) return@LaunchedEffect
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        window.setStatusBarDarkIcons(
            darkIcons = resolveHomeStatusBarDarkIcons(
                isHome = screen is Screen.Home,
                assistantVisible = assistantVisible,
                pageDarkIcons = darkIcons,
                darkTheme = appDarkTheme
            )
        )
    }
}

internal fun resolveHomeStatusBarDarkIcons(
    isHome: Boolean,
    assistantVisible: Boolean,
    pageDarkIcons: Boolean,
    darkTheme: Boolean
): Boolean = when {
    isHome && assistantVisible -> false
    isHome -> pageDarkIcons
    else -> !darkTheme
}
