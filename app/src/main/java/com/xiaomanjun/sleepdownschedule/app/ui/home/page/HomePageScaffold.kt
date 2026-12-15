package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.kyant.backdrop.BackdropViewport
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomePaneNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeSchedulePicker
import com.xiaomanjun.sleepdownschedule.core.performance.ContentEntranceContainer
import com.xiaomanjun.sleepdownschedule.core.performance.StartupPhase
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchClip
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchPane
import com.xiaomanjun.sleepdownschedule.feature.home.homeSidebarContentInset
import com.xiaomanjun.sleepdownschedule.backdrop.dockUnderlaySource
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.ui.settings.DetailActivityFloatingOverlayHost

/** The dock sees both layers. Glass consumers can sample wallpaper independently of page content. */
@Composable
internal fun HomePageScaffold(
    panes: HomePaneNavigation,
    pageMotion: HomePageMotion,
    scene: HomeSceneSources,
    courseBackdropViewport: BackdropViewport,
    importFloatingOverlayHost: DetailActivityFloatingOverlayHost,
    dockUnderlay: CouiBackdrop?,
    importAlpha: () -> Float,
    startupPhase: StartupPhase,
    picker: HomeSchedulePicker,
    message: () -> String?,
    topBar: @Composable () -> Unit,
    wallpaper: @Composable () -> Unit,
    secondary: @Composable BoxScope.() -> Unit,
    home: @Composable BoxScope.() -> Unit
) {
    val homeSidebarState = pageMotion.sidebar
    val rootPageMotion = pageMotion.root
    Scaffold(
        containerColor = ComposeColor.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = topBar
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (dockUnderlay != null) Modifier.dockUnderlaySource(dockUnderlay) else Modifier
            )
        ) {
            wallpaper()
            Box(Modifier.fillMaxSize()
                .onGloballyPositioned { courseBackdropViewport.update(it.boundsInWindow()) }
                .glassBackdropProducer(scene.content)) {
                val contentModifier = Modifier.fillMaxSize().homeSidebarContentInset(homeSidebarState)
                Column(modifier = contentModifier) {
                    if (panes.screen !is Screen.Home) {
                        message()?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                    }
                    ContentEntranceContainer(phase = startupPhase, modifier = Modifier.weight(1f)) {
                        HomeSwitchPane(rootPageMotion, secondary = false, modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                alpha = importAlpha()
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            },
                            pageClip = HomeSwitchClip.Page, retainContent = true) {
                            home()
                        }
                        HomeSwitchPane(
                            rootPageMotion, secondary = true, modifier = Modifier.fillMaxSize(),
                            pageClip = HomeSwitchClip.Page, retainContent = true, content = secondary
                        )
                    }
                }
                // The full-window decoration is recorded below the global sidebar. Interactive
                // controls retain their right-pane coordinates through the inherited host.
                if (panes.activeDestination == HomeSidebarDestination.EduImport) {
                    importFloatingOverlayHost.content?.invoke()
                }
            }
            if (panes.screen !is Screen.Home) picker.dismissEntry()
        }
    }
}
