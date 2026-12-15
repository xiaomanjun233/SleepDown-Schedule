package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.adaptiveWeekRowHeightDp
import com.xiaomanjun.sleepdownschedule.core.ui.layout.minimumWeekCardHeightScale
import com.xiaomanjun.sleepdownschedule.core.ui.layout.normalizedWeekCardHeightScale
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizeWeekHeightSlider
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizePanel
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

/** Row height is previewed locally until the panel commits the normalized scale. */
internal class HomeWeekRowHeight(
    private val adaptive: Float,
    val floor: Float,
    scaleState: MutableFloatState
) {
    var scale by scaleState
        private set
    val height get() = adaptive * scale

    fun preview(value: Float) {
        scale = normalizedWeekCardHeightScale(value, floor)
    }

    fun commit(value: Float, config: ScheduleConfigEntity, session: PersonalizationSession): ScheduleConfigEntity {
        val safeScale = normalizedWeekCardHeightScale(value, floor)
        val committed = session.commit(
            current = config,
            candidate = config.copy(weekCardHeightDp = null, weekCardHeightScale = safeScale),
            changeKey = PersonalizeWeekHeightSlider,
            clearPreview = false
        )
        scale = safeScale
        return committed
    }
}

@Composable
internal fun rememberHomeWeekRowHeight(
    visualState: AppState,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    windowContainerSize: IntSize
): HomeWeekRowHeight {
    val density = LocalDensity.current
    val adaptiveWeekCardHeight = remember(
        windowContainerSize.height,
        density.density,
        density.fontScale,
        homeAdaptiveMetrics.weekTopSpacerHeight,
        homeAdaptiveMetrics.safeBottom,
        visualState.periods.size
    ) {
        adaptiveWeekRowHeightDp(
            viewportHeightDp = windowContainerSize.height / density.density.coerceAtLeast(0.001f),
            topSpacerDp = homeAdaptiveMetrics.weekTopSpacerHeight.value,
            periodCount = visualState.periods.size,
            bottomInsetDp = homeAdaptiveMetrics.safeBottom.value + 8f,
            fontScale = density.fontScale
        )
    }
    val weekCardHeightScaleFloor = remember(adaptiveWeekCardHeight, density.fontScale) {
        minimumWeekCardHeightScale(
            adaptiveRowHeightDp = adaptiveWeekCardHeight,
            fontScale = density.fontScale
        )
    }
    val scale = remember(
        visualState.config.id,
        visualState.config.weekCardHeightScale,
        weekCardHeightScaleFloor
    ) {
        mutableFloatStateOf(
            normalizedWeekCardHeightScale(
                visualState.config.weekCardHeightScale,
                weekCardHeightScaleFloor
            )
        )
    }
    return remember(adaptiveWeekCardHeight, weekCardHeightScaleFloor, scale) {
        HomeWeekRowHeight(adaptiveWeekCardHeight, weekCardHeightScaleFloor, scale)
    }
}

@Composable
internal fun HomePersonalization(
    panelModifier: Modifier,
    phase: HomeAnchoredOverlayPhase,
    pendingVisualState: AppState,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    homeMode: HomeMode,
    rowHeight: HomeWeekRowHeight,
    session: PersonalizationSession,
    progress: Float,
    onPickWallpaper: () -> Unit,
    onSave: (ScheduleConfigEntity) -> Unit
) {
    PersonalizePanel(
        modifier = panelModifier.semantics { testTag = "benchmark_personalize_panel" },
        drawSurface = false,
        rowEntranceActive = phase == HomeAnchoredOverlayPhase.Opening || phase == HomeAnchoredOverlayPhase.Open,
        state = pendingVisualState,
        backdrop = backdrop,
        mode = homeMode,
        weekCardHeightScale = rowHeight.scale,
        weekCardHeightScaleFloor = rowHeight.floor,
        onWeekCardHeightScale = { onSave(rowHeight.commit(it, config, session)) },
        onWeekCardHeightScalePreview = rowHeight::preview,
        onPickWallpaper = onPickWallpaper,
        onUpdateConfig = { changeKey, candidate ->
            onSave(session.commit(current = config, candidate = candidate, changeKey = changeKey))
        },
        onPreviewConfig = { sliderKey, candidate -> session.preview.update(sliderKey, candidate) },
        previewSliderKey = session.sliderKey,
        previewProgress = progress,
        onSliderPreviewActiveChange = { key, active -> session.setSliderActive(key, active) }
    )
}
