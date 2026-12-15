package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.zIndex
import com.itos.coui.backdrop.CouiBackdrop
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.core.ui.material.DockImportSource
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockTab
import com.xiaomanjun.sleepdownschedule.feature.home.NativeHomeDockChrome
import com.xiaomanjun.sleepdownschedule.feature.home.ParallelHomeDock
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode

/** Leave the capture source on the page and the native host outside the course locals. */
@Composable
internal fun BoxScope.HomeDock(
    screen: Screen,
    homeMode: HomeMode,
    visualState: AppState,
    state: AppState,
    appearance: HomeAppearance,
    backdrop: Backdrop,
    dockVisible: Boolean,
    dockUnderlay: CouiBackdrop?,
    dockSelect: (Int) -> Unit,
    dockOpenImport: (DockImportSource) -> Unit,
    reportDockPlusBounds: (Rect) -> Unit,
    startupPhase: StartupPhase
) {
    val dockSelectedIndex = when {
        screen is Screen.Config -> HomeDockTab.Settings
        homeMode == HomeMode.Day -> HomeDockTab.Day
        else -> HomeDockTab.Week
    }.ordinal
    val dockConfig = if (screen is Screen.Home) visualState.config else state.config
    val dockDark = if (screen is Screen.Home) appearance.chromeDark else appUsesDarkTheme(state.config)
    val dockForeground = if (screen is Screen.Home) appearance.foreground else null
    val dockSampleBrightness =
        if (screen is Screen.Home && appearance.hasWallpaper && !appearance.chromeDark) 0.94f else 1f

    // Capture the complete page, including its native Dock, at full size before the outer
    // shortcut blur downsamples it. Native material corners must not first render into the
    // reduced blur pass. Keep inputs outside course-only locals to avoid native recomposition.
    // The Compose fallback captures backdrop/config state that the native Dock never uses.
    // Keep that changing closure behind State, so it cannot invalidate the native host.
    val nativeDockFallback = rememberUpdatedState<@Composable () -> Unit> {
        // The route host already applies DockEntranceContainer; keep only the shared liquid dock.
        ParallelHomeDock(dockSelectedIndex, dockConfig, backdrop, dockSelect, dockOpenImport,
            onPlusPositioned = reportDockPlusBounds)
    }
    NativeHomeDockChrome(
        visible = dockVisible,
        selectedIndex = dockSelectedIndex,
        dark = if (screen is Screen.Home) appearance.darkTheme else appUsesDarkTheme(state.config),
        dockDark = dockDark,
        dockForeground = dockForeground,
        dockSampleBrightness = dockSampleBrightness,
        buttonHidden = false,
        config = dockConfig,
        couiBackdrop = dockUnderlay,
        onSelect = dockSelect,
        onOpenMenu = dockOpenImport,
        onPlusPositioned = reportDockPlusBounds,
        phase = startupPhase,
        fallback = nativeDockFallback,
        modifier = Modifier.align(Alignment.BottomStart).zIndex(100f)
    )
}
