package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.rootTopBarLayoutHeight
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.performance.TopBarEntranceContainer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalToolbarBackdropBlurred
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.feature.agent.homeCountdownShockwave
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchClip
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchPane
import com.xiaomanjun.sleepdownschedule.feature.home.HomeTopGradientBlur
import com.xiaomanjun.sleepdownschedule.feature.home.boundlessHomeTopGradientHeight
import com.xiaomanjun.sleepdownschedule.feature.home.day.WallpaperToneOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.dayHomeFullBlurHeight
import com.xiaomanjun.sleepdownschedule.feature.home.dayHomeTopGradientHeight
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarContentInset
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchLayer
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekGridEndPadding
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekHeaderRowHeight
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekRowHeaderWidth
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekdayHeaderRow
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewStyle
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import java.time.LocalDate

/** Draw the glass strip, controls, then the boundless header above both. */
@Composable
internal fun HomeTopBarLayers(
    motion: HomePageMotion,
    scene: HomeSceneSources,
    startupPhase: StartupPhase,
    visualState: AppState,
    homeMode: HomeMode,
    weekViewStyle: WeekViewStyle,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    wallpaperImages: HomeWallpaperImages,
    personalizationPreviewState: PersonalizationPreviewState,
    todayDate: LocalDate,
    displayWeek: () -> Int,
    contentUnderBar: () -> Boolean,
    bar: @Composable () -> Unit
) {
    val rootPageMotion = motion.root
    val homeModeMotion = motion.mode
    val homeSidebarState = motion.sidebar
    HomeSwitchPane(rootPageMotion, secondary = false,
        modifier = Modifier.fillMaxWidth().homeSidebarContentInset(homeSidebarState),
        pageClip = HomeSwitchClip.TopBar, retainContent = true) {
        TopBarEntranceContainer(
            phase = startupPhase,
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    rootTopBarLayoutHeight(
                        Screen.Home,
                        homeMode == HomeMode.Week && weekViewStyle == WeekViewStyle.BOUNDLESS
                    )
                )
        ) {
            // The pane suppresses hidden drawing and input. Keep the chrome's text
            // layouts and glass nodes alive, just like the retained course pages.
            val showTopGradient = contentUnderBar() ||
                (homeMode == HomeMode.Day && !visualState.config.hasAnyWallpaper())
            run {
                val gradientHeight = if (
                    homeMode == HomeMode.Week && weekViewStyle == WeekViewStyle.BOUNDLESS
                ) {
                    boundlessHomeTopGradientHeight(homeAdaptiveMetrics)
                } else if (homeMode == HomeMode.Week) {
                    (homeAdaptiveMetrics.topOverlayHeight - BoundlessWeekHeaderRowHeight)
                        .coerceAtLeast(110.dp)
                } else dayHomeTopGradientHeight(homeAdaptiveMetrics)
                val gradientContent: @Composable () -> Unit = {
                    AnimatedVisibility(
                        visible = showTopGradient,
                        enter = fadeIn(animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f)),
                        exit = fadeOut(animationSpec = spring(dampingRatio = 0.95f, stiffness = 560f))
                    ) {
                        HomeTopGradientBlur(
                            config = visualState.config,
                            backdrop = scene.chrome,
                            height = gradientHeight,
                            fullBlurHeight = when {
                                homeMode == HomeMode.Day -> dayHomeFullBlurHeight(homeAdaptiveMetrics)
                                weekViewStyle == WeekViewStyle.BOUNDLESS ->
                                    homeAdaptiveMetrics.safeTop + 66.dp + BoundlessWeekHeaderRowHeight - 8.dp
                                else -> 0.dp
                            },
                            modifier = Modifier
                        )
                    }
                }
                val backgroundModifier = Modifier.align(Alignment.TopCenter).zIndex(10f)
                if (LocalVisualEffects.current.usesCouiControls) {
                    com.xiaomanjun.sleepdownschedule.backdrop.HomeToolbarBackdrop(
                        source = scene.toolbar,
                        background = scene.background,
                        foreground = scene.content,
                        modifier = backgroundModifier.fillMaxWidth().height(gradientHeight),
                        wallpaperOverlay = {
                            if (rootPageMotion.retains(false) && visualState.loaded &&
                                visualState.config.hasAnyWallpaper() && wallpaperImages.source != null) {
                                Box(Modifier.matchParentSize().homeSwitchLayer(rootPageMotion,
                                    secondary = false, pageClip = HomeSwitchClip.Page)) {
                                    WallpaperToneOverlay(visualState.config, personalizationPreviewState)
                                }
                            }
                        },
                    ) { gradientContent() }
                } else {
                    Box(backgroundModifier) { gradientContent() }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(11f)
                    .homeCountdownShockwave(0.75f)
            ) {
                val topBarContent: @Composable () -> Unit = {
                    CompositionLocalProvider(LocalToolbarBackdropBlurred provides showTopGradient) {
                        bar()
                    }
                }
                if (LocalVisualEffects.current.usesCouiControls) {
                    CompositionLocalProvider(
                        com.xiaomanjun.sleepdownschedule.platform.coloros.LocalCouiHomeTopBarActive provides true,
                        com.xiaomanjun.sleepdownschedule.backdrop.LocalHomeToolbarBackdrop provides scene.toolbar
                    ) { topBarContent() }
                } else {
                    topBarContent()
                }
            }
            if (weekViewStyle == WeekViewStyle.BOUNDLESS) {
                // Boundless week header lives on the top bar layer (above the gradient
                // blur) so weekday labels are never covered; geometry mirrors the course
                // grid (rowHeaderWidth slot + equal columns + weekGridEndPadding).
                HomeSwitchPane(
                    motion = homeModeMotion,
                    secondary = true,
                    retainContent = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(12f)
                        .fillMaxWidth()
                        .padding(top = homeAdaptiveMetrics.safeTop + 66.dp)
                        .padding(
                            start = if (homeAdaptiveMetrics.isLargeScreen) homeAdaptiveMetrics.tabletContentMargin else 0.dp,
                            end = if (homeAdaptiveMetrics.isLargeScreen) homeAdaptiveMetrics.tabletContentMargin else 0.dp
                        )
                        .homeCountdownShockwave(0.70f)
                ) {
                    BoundlessWeekdayHeaderRow(
                        displayWeek = displayWeek(),
                        courses = visualState.courses,
                        config = visualState.config,
                        today = todayDate,
                        textColor = homeForegroundColor(visualState.config),
                        backdrop = scene.chrome,
                        rowHeaderWidth = BoundlessWeekRowHeaderWidth,
                        weekGridEndPadding = if (homeAdaptiveMetrics.isLargeScreen) {
                            0.dp
                        } else {
                            BoundlessWeekGridEndPadding
                        },
                        modifier = Modifier.fillMaxWidth().homeSwitchGroup(0f)
                    )
                }
            }
        }
    }
}
