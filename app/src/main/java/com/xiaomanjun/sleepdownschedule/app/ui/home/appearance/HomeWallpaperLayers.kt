package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchClip
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeBackdropFallback
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeWallpaper
import com.xiaomanjun.sleepdownschedule.feature.home.day.WallpaperGlassSamplingToneOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.day.WallpaperToneOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.day.wallpaperGlassSamplingDim
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchLayer
import com.xiaomanjun.sleepdownschedule.glass.CourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberCourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.settingsCouiPageBackground

/** The course texture and visible wallpaper are recorded at different points in the draw order. */
internal class HomeWallpaperSampling(
    val material: CourseMaterialSampling,
    val enabled: Boolean,
    val recordKey: () -> Pair<WallpaperPixels, Float>?
)

@Composable
internal fun rememberHomeWallpaperSampling(
    scene: HomeSceneSources,
    visualState: AppState,
    glassQuality: Float,
    homeWallpaperRecordKey: State<WallpaperPixels?>,
    appDarkTheme: Boolean,
    personalizationPreviewState: PersonalizationPreviewState
): HomeWallpaperSampling {
    val courseMaterialsEnabled = AppMaterialPreferences.effectivePolicy.courseSamples(
        visualState.config.courseCardGlassEnabled, visualState.config.courseCardGaussianBlurEnabled,
        visualState.config.hasAnyWallpaper())
    val kitCourseMaterials = LocalVisualEffects.current.usesCouiControls &&
        AppMaterialPreferences.effectivePolicy.denseMaterials
    val wallpaperBrightness = rememberUpdatedState(visualState.config.wallpaperBrightness)
    val courseWallpaperSampling = rememberCourseMaterialSampling(
        source = scene.courseWallpaper, config = visualState.config, quality = glassQuality,
        pixels = homeWallpaperRecordKey, dark = appDarkTheme, preview = personalizationPreviewState,
    ) {
        wallpaperGlassSamplingDim(personalizationPreviewState.wallpaperBrightness ?: wallpaperBrightness.value)
    }
    val courseWallpaperRecordKey = remember(personalizationPreviewState) {
        {
            homeWallpaperRecordKey.value?.let { pixels ->
                pixels to (personalizationPreviewState.wallpaperBrightness ?: wallpaperBrightness.value)
            }
        }
    }
    return remember(courseWallpaperSampling, courseMaterialsEnabled, kitCourseMaterials, courseWallpaperRecordKey) {
        HomeWallpaperSampling(courseWallpaperSampling, courseMaterialsEnabled || kitCourseMaterials, courseWallpaperRecordKey)
    }
}

@Composable
internal fun HomeWallpaperLayers(
    scene: HomeSceneSources,
    rootPageMotion: HomeSwitchMotion,
    visualState: AppState,
    savedConfig: ScheduleConfigEntity,
    wallpaperImages: HomeWallpaperImages,
    homeWallpaperRecordKey: MutableState<WallpaperPixels?>,
    sampling: HomeWallpaperSampling,
    noWallpaperResolved: Boolean,
    personalizationPreviewState: PersonalizationPreviewState,
    startupPhase: StartupPhase
) {
    val updateHomeWallpaperRecordKey: (WallpaperPixels?) -> Unit = remember {
        { homeWallpaperRecordKey.value = it }
    }
    val transitionBackground = settingsPageBackground(settingsVisualConfig(savedConfig))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassBackdropProducer(scene.background, recordKey = {
                if (rootPageMotion.retains(false) && visualState.loaded && wallpaperImages.source != null) {
                    homeWallpaperRecordKey.value?.let { imageKey ->
                        listOf(imageKey, personalizationPreviewState.wallpaperBrightness
                            ?: visualState.config.wallpaperBrightness, rootPageMotion.pageSampleKey,
                            transitionBackground)
                    }
                } else null
            })
            .background(transitionBackground)
    ) {
        Box(Modifier.fillMaxSize()
            .drawWithContent { if (rootPageMotion.retains(false)) drawContent() }
            .homeSwitchLayer(rootPageMotion, secondary = false, pageClip = HomeSwitchClip.Page)
            .then(if (sampling.enabled)
                sampling.material.filtered.sourceModifier(sampling.recordKey) else Modifier)) {
            if (!visualState.loaded) {
                HomeBackdropFallback(
                    noWallpaper = !visualState.config.hasAnyWallpaper()
                )
            } else {
                if (wallpaperImages.source != null) {
                    HomeWallpaper(
                        visualState.config,
                        wallpaperImages,
                        startupPhase,
                        previewState = personalizationPreviewState,
                        onRecordKeyChanged = updateHomeWallpaperRecordKey
                    )
                    WallpaperGlassSamplingToneOverlay(
                        visualState.config,
                        personalizationPreviewState
                    )
                } else {
                    HomeBackdropFallback(noWallpaper = noWallpaperResolved)
                }
            }
        }
        if (rootPageMotion.retains(true)) {
            val pageBackground = settingsCouiPageBackground(appUsesDarkTheme(savedConfig))
            Box(Modifier.fillMaxSize()
                .homeSwitchLayer(rootPageMotion, secondary = true, pageClip = HomeSwitchClip.Page)
                .background(pageBackground))
        }
    }
    /*
     * Wallpaper brightness is a visual treatment for the wallpaper only. Keep it
     * outside scene.background's provider node: liquid course cards should sample
     * the original wallpaper, otherwise lowering wallpaper brightness also darkens
     * every glass surface that consumes this backdrop.
     */
    if (
        rootPageMotion.retains(false) &&
        visualState.loaded &&
        visualState.config.hasAnyWallpaper() &&
        wallpaperImages.source != null
    ) {
        Box(Modifier.fillMaxSize().homeSwitchLayer(rootPageMotion, secondary = false,
            pageClip = HomeSwitchClip.Page)) {
            WallpaperToneOverlay(visualState.config, personalizationPreviewState)
        }
    }
}
