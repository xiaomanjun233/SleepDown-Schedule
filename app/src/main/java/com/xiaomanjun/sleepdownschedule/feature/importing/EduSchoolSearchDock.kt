package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidSearchBar
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialControls
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground

@Composable
internal fun EduSchoolDockViewport(content: @Composable (Dp) -> Unit) {
    val insets = com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets()
    Box(Modifier.fillMaxSize().then(insets.viewportModifier)) {
        content(insets.bottom)
    }
}

internal val EduSearchDockBottomPadding = 12.dp
internal val EduSearchDockHeight = com.itos.coui.search.CouiSearchBarDefaults.height

@Composable
internal fun EduSchoolSearchDock(
    value: String,
    onValueChange: (String) -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    imeLift: Dp,
    bottomInset: Dp,
    controlsModifier: Modifier = Modifier
) {
    val entranceProgress = remember { Animatable(0f) }
    val navigationInset = with(LocalDensity.current) {
        WindowInsets.navigationBars.getBottom(this).toDp().coerceAtMost(bottomInset)
    }
    val dockTint = settingsPageBackground(config)

    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = 260f,
                visibilityThreshold = 0.001f
            )
        )
    }

    Box(Modifier.fillMaxSize().then(controlsModifier)) {
        // Match Settings top-bar search blur tightness: search bar + bottom gap + 12dp extension.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = navigationInset - bottomInset)
                .fillMaxWidth()
                .height(EduSearchDockHeight + EduSearchDockBottomPadding + com.itos.coui.topappbar.CouiTopAppBarDefaults.bottomExtension + navigationInset)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = entranceProgress.value.coerceIn(0f, 1f)
                }
                .progressiveBackdropBlur(
                    backdrop = backdrop,
                    tintColor = dockTint,
                    blurRadius = com.itos.coui.topappbar.CouiTopAppBarDefaults.referenceBlurRadius,
                    tintIntensity = 0.12f,
                    domain = GlassBackdropDomain.ChromeCombined,
                    direction = ProgressiveBlurDirection.BottomToTop,
                    fallbackTintStops = listOf(
                        0f to dockTint.copy(alpha = 0.18f),
                        0.45f to dockTint.copy(alpha = 0.07f),
                        1f to ComposeColor.Transparent
                    )
                )
        )
        SchoolSearchField(
            value = value,
            onValueChange = onValueChange,
            backdrop = backdrop,
            config = config,
            keyboardLift = imeLift,
            bottomOffset = EduSearchDockBottomPadding + bottomInset,
            entranceProgress = entranceProgress.value,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun SchoolSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    keyboardLift: Dp = 0.dp,
    bottomOffset: Dp = 0.dp,
    entranceProgress: Float = 1f,
    modifier: Modifier = Modifier
) {
    val isLargeScreen = rememberHomeAdaptiveMetrics().isLargeScreen
    if (LocalHomeMaterialControls.current.SearchField(
            value, onValueChange, appUsesDarkTheme(config), bottomOffset,
            entranceProgress, isLargeScreen, modifier, backdrop
        )) return
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val dockWidth = if (isLargeScreen) (maxWidth * .5f).coerceAtLeast(260.dp)
            else (maxWidth - 32.dp).coerceAtLeast(120.dp)
        LiquidSearchBar(
            query = value, onQueryChange = onValueChange,
            expanded = keyboardLift > 20.dp,
            placeholder = stringResource(R.string.guide_search_hint),
            actionLabel = stringResource(if (value.isBlank()) R.string.action_cancel else R.string.guide_search),
            dark = appUsesDarkTheme(config), backdrop = backdrop,
            modifier = Modifier.width(dockWidth)
                .offset(y = -bottomOffset + 52.dp * (1f - entranceProgress.coerceIn(0f, 1f)))
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = entranceProgress.coerceIn(0f, 1f)
                },
        )
    }
}
