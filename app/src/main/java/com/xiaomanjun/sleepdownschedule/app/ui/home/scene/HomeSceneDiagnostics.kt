package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.core.performance.PerformanceAnimationState
import com.xiaomanjun.sleepdownschedule.core.performance.RefreshCadenceDiagnostics
import com.xiaomanjun.sleepdownschedule.core.performance.StartupJankStats
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardAlphaSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardFontSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeCardRefractionSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBlurSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWallpaperBrightnessSlider
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekHeightSlider
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.glass.GlassPerformanceDiagnostics
import com.xiaomanjun.sleepdownschedule.glass.GlassRenderPhase
import com.xiaomanjun.sleepdownschedule.glass.GlassSceneState
import com.xiaomanjun.sleepdownschedule.model.HomeMode

/** Keep animation labels, the render phase and frame diagnostics in sync. */
@Composable
internal fun trackHomeScene(
    glassSceneState: GlassSceneState,
    startupPhase: StartupPhase,
    screen: Screen,
    homeMode: HomeMode,
    activeHomeAnchoredOverlay: HomeAnchoredOverlayKind?,
    homeAnchoredMorphState: HomeAnchoredMorphState,
    sliderKey: String?,
    courseEditorOverlayPhase: CourseEditorOverlayPhase,
    homeDialogVisible: Boolean
): String {
    val homeAnchoredKindLabel = when (homeAnchoredMorphState.renderedKind) {
        HomeAnchoredOverlayKind.Add -> "AddMenu"
        HomeAnchoredOverlayKind.Personalize -> "Personalize"
        null -> "Unknown"
    }
    val startupAnimation = when {
        sliderKey != null -> "PersonalizeSliderDrag"
        homeAnchoredMorphState.phase != HomeAnchoredOverlayPhase.Idle -> when (homeAnchoredMorphState.phase) {
            HomeAnchoredOverlayPhase.Preparing -> if (homeAnchoredKindLabel == "Personalize") {
                "PersonalizePrepare"
            } else "HomeAnchoredPrepare:$homeAnchoredKindLabel"
            HomeAnchoredOverlayPhase.Opening -> if (homeAnchoredKindLabel == "Personalize") {
                "PersonalizeOpen"
            } else "HomeAnchoredOpen:$homeAnchoredKindLabel"
            HomeAnchoredOverlayPhase.Closing,
            HomeAnchoredOverlayPhase.Disposing -> if (homeAnchoredKindLabel == "Personalize") {
                "PersonalizeClose"
            } else "HomeAnchoredClose:$homeAnchoredKindLabel"
            HomeAnchoredOverlayPhase.Open -> "Idle"
            HomeAnchoredOverlayPhase.Idle -> "Idle"
        }
        courseEditorOverlayPhase == CourseEditorOverlayPhase.Preparing -> "CourseEditorPrepare"
        courseEditorOverlayPhase == CourseEditorOverlayPhase.Opening -> "CourseEditorOpen"
        courseEditorOverlayPhase == CourseEditorOverlayPhase.Closing ||
            courseEditorOverlayPhase == CourseEditorOverlayPhase.Disposing -> "CourseEditorClose"
        homeDialogVisible -> "DialogOpen"
        else -> "Idle"
    }
    val glassRenderPhase = when {
        startupAnimation.contains("Prepare", ignoreCase = true) -> GlassRenderPhase.Preparing
        startupAnimation.contains("Close", ignoreCase = true) -> GlassRenderPhase.Closing
        startupAnimation != "Idle" -> GlassRenderPhase.Moving
        else -> GlassRenderPhase.Live
    }
    LaunchedEffect(glassRenderPhase) {
        glassSceneState.synchronizePhase(glassRenderPhase)
    }
    PerformanceAnimationState(startupAnimation, startupAnimation != "Idle")
    GlassPerformanceDiagnostics(glassSceneState, startupAnimation)
    RefreshCadenceDiagnostics(
        enabled = BuildConfig.SLEEPDOWN_LARGE_GLASS_EXPERIMENT && startupAnimation != "Idle"
    )
    StartupJankStats(
        phase = startupPhase,
        screen = if (screen is Screen.Home) "Home" else if (screen is Screen.Config) "Settings" else "Other",
        animation = startupAnimation,
        personalizeMode = if (activeHomeAnchoredOverlay == HomeAnchoredOverlayKind.Personalize) {
            homeMode.name
        } else {
            "Idle"
        },
        personalizeSlider = when (sliderKey) {
            PersonalizeWallpaperBlurSlider -> "WallpaperBlur"
            PersonalizeWallpaperBrightnessSlider -> "WallpaperBrightness"
            PersonalizeWeekHeightSlider -> "WeekHeight"
            PersonalizeCardAlphaSlider -> "CardAlpha"
            PersonalizeCardBlurSlider -> "CardBlur"
            PersonalizeCardRefractionSlider -> "CardRefraction"
            PersonalizeCardFontSlider -> "CardFont"
            else -> "Idle"
        }
    )
    return startupAnimation
}
