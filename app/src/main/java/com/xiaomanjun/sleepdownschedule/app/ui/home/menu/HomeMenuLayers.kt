package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.RetainedMorphLayer
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphOverlayHost
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.chrome.HomeIconButtonVisual
import kotlin.math.roundToInt

@Composable
internal fun HomeMenuLayers(
    menu: HomeMenuState,
    screen: Screen,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    legacyOverflowActions: List<AddMenuAction>,
    parallelPhoneNavigation: Boolean,
    homeMode: HomeMode,
    onHomeModeChange: (HomeMode) -> Unit,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    awaitHomeBackgroundFrame: suspend () -> Unit,
    personalizationPreviewProgress: Float,
    personalizeContent: @Composable (Modifier) -> Unit,
    jumpWeek: @Composable () -> Unit
) {
    val sourceButtonFollowProgress = remember { Animatable(0f) }
    LaunchedEffect(menu.followThrough) {
        if (menu.followThrough == null) return@LaunchedEffect
        sourceButtonFollowProgress.snapTo(0f)
        sourceButtonFollowProgress.animateTo(
            1f,
            spring(dampingRatio = 0.86f, stiffness = 460f)
        )
        menu.followThrough = null
    }

    RetainedMorphLayer(
        returning = menu.motion.phase == HomeAnchoredOverlayPhase.Closing,
        zIndex = 24f,
        moving = menu.motion.phase != HomeAnchoredOverlayPhase.Open
    ) { anchoredFlightModifier ->
        HomeAnchoredMorphOverlayHost(
            request = if (screen is Screen.Home) menu.request else null,
            motionState = menu.motion,
            backdrop = backdrop,
            config = config,
            addActions = legacyOverflowActions,
            showModeSwitch = !parallelPhoneNavigation,
            homeMode = homeMode,
            onHomeModeChange = onHomeModeChange,
            adaptiveMetrics = homeAdaptiveMetrics,
            modifier = anchoredFlightModifier
                .graphicsLayer { alpha = if (menu.sourceHidden) 0f else 1f },
            awaitOpeningGate = awaitHomeBackgroundFrame,
            onDismissRequest = {
                menu.request = null
            },
            onAddMenuBoundsChanged = { menu.menuBoundsInRoot = it },
            onSourceFollowThrough = menu::follow,
            suppressClose = menu.destinationOwnsButtonReturn,
            personalizePreviewProgress = personalizationPreviewProgress,
            sourceContent = { kind, sourceModifier ->
                val personalize = kind == HomeAnchoredOverlayKind.Personalize
                HomeIconButtonVisual(
                    backdrop = backdrop,
                    config = config,
                    iconRes = if (personalize) R.drawable.ic_edit else R.drawable.ic_more_horizontal,
                    contentDescription = if (personalize) "benchmark_personalize_button" else "更多菜单",
                    modifier = sourceModifier,
                    isInteractive = false
                )
            },
            personalizeContent = personalizeContent
        )

        // The first-level menu alone owns this final button follow-through. Destinations restore the
        // real button directly at their legacy pinch handoff and never enter this spring choreography.
        menu.followThrough?.let { follow ->
            val rest = menu.addButtonBounds ?: return@let
            val density = LocalDensity.current
            val buttonSizePx = with(density) { 42.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset {
                        val progress = sourceButtonFollowProgress.value
                        val center = Offset(
                            x = follow.startCenter.x + (rest.center.x - follow.startCenter.x) * progress,
                            y = follow.startCenter.y + (rest.center.y - follow.startCenter.y) * progress
                        )
                        IntOffset(
                            (center.x - buttonSizePx / 2f).roundToInt(),
                            (center.y - buttonSizePx / 2f).roundToInt()
                        )
                    }
                    .requiredSize(42.dp)
                    .zIndex(300f)
            ) {
                HomeIconButtonVisual(
                    backdrop = backdrop,
                    config = config,
                    iconRes = R.drawable.ic_more_horizontal,
                    contentDescription = "更多菜单",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = follow.startScale + (1f - follow.startScale) * sourceButtonFollowProgress.value
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }
        }

        jumpWeek()
    }
}
