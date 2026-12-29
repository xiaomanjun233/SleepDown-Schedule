package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.effect.drawCouiGradientBackdrop
import com.itos.coui.menu.rememberCouiPopupUnderlay
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.rememberGlassWindowBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberHapticOverscrollFactory
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur

internal fun Modifier.campusChain(pull: CampusPullState, row: Int) = graphicsLayer {
    alpha = pull.rowRevealProgress(row)
    scaleX = pull.rowScale(row)
    scaleY = scaleX
    translationY = pull.rowOffsetPx(row)
}

/** The grid records its own underlay. The sticky header and the sheet consume it as siblings. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CampusBoardScaffold(
    modifier: Modifier,
    pull: CampusPullState,
    editor: CampusCardEditor,
    items: List<CampusItem>,
    grid: CampusGridMetrics,
    scroll: ScrollState,
    panel: Backdrop?,
    material: Boolean,
    preblurred: Boolean,
    top: Dp,
    bottom: Dp,
    onEdit: () -> Unit,
    header: @Composable RowScope.(Boolean) -> Unit,
    content: @Composable (footerRow: Int) -> Unit,
) {
    val density = LocalDensity.current
    val footerRow = remember(items) { campusSlots(items).maxOf { it.endRow } + 1 }
    SideEffect { pull.updateLastRow(footerRow) }
    val parent = panel?.let { rememberCouiGlassBackdrop(it) }
    // Pass through at rest, including during edits. Only a visible header blur
    // or gallery retains this source, without an extra full-screen offscreen pass.
    val body = rememberCouiPopupUnderlay(parent = parent)
    val scrolling by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    val editing = editor.editing
    val capture = material && !pull.detailSettled
    var measured by remember { mutableIntStateOf(0) }
    val barHeight = if (measured == 0) 46.dp else with(density) { measured.toDp() }
    val overscroll = rememberHapticOverscrollFactory()
    // Removing an ancestor pointer node during a hold cancels the grid's hit path.
    val blank = Modifier.combinedClickable(
        enabled = pull.phase == CampusControlPhase.Expanded && !editing,
        interactionSource = null, indication = null,
        onLongClickLabel = stringResource(R.string.campus_layout_edit),
        onLongClick = onEdit, onClick = pull::collapse,
    )
    Box(modifier.then(blank), contentAlignment = Alignment.TopCenter) {
        CompositionLocalProvider(LocalOverscrollFactory provides overscroll) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .then(if (capture) Modifier.couiBackdrop(body) else Modifier)
                    .verticalScroll(scroll)
                    .padding(top = top + barHeight + grid.gap, bottom = bottom + 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(grid.gap),
            ) { content(footerRow) }
        }
        if (scrolling) {
            val tint = Color(0xFF282B33)
            val gradient = when {
                capture && Build.VERSION.SDK_INT >= 33 -> Modifier.drawCouiGradientBackdrop(
                    backdrop = body, fadeHeightPx = 0f, referenceBlurRadiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
                    gradientSpeed = 3f, fullBlurFraction = 0.55f, isolateOutput = false,
                )
                capture -> Modifier.progressiveBackdropBlur(
                    backdrop = rememberGlassWindowBackdrop(body), tintColor = tint,
                    domain = GlassBackdropDomain.ChromeCombined,
                    fallbackTintStops = listOf(0f to tint, 1f to Color.Transparent),
                )
                else -> Modifier
            }
            // Fade the *whole* sample, not just its tint. At the last pixel the
            // live list must show through even when a card crosses the seam.
            Box(
                Modifier.fillMaxWidth().height(top + barHeight + 36.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = (scroll.value / grid.gap.toPx().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    }
                    .drawWithCache {
                        val fade = Brush.verticalGradient(
                            0f to Color.Black, 0.62f to Color.Black, 0.76f to Color.Black.copy(alpha = 0.78f),
                            0.91f to Color.Black.copy(alpha = 0.14f), 1f to Color.Transparent,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(fade, blendMode = BlendMode.DstIn)
                        }
                    }
                    .then(gradient)
                    .background(tint.copy(alpha = if (capture) 0.32f else 0.94f)),
            )
        }
        CompositionLocalProvider(
            LocalCampusCardPreblurred provides preblurred,
            LocalCampusSampleMotion provides { pull.observeSampleMotion(0) },
        ) {
            AnimatedContent(
                targetState = editing,
                modifier = Modifier.padding(top = top).widthIn(max = grid.width).fillMaxWidth()
                    .onSizeChanged { measured = it.height; pull.updateHeaderHeight(it.height.toFloat()) }
                    .campusChain(pull, 0),
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    (fadeIn(tween(145, delayMillis = 60)) + scaleIn(
                        spring(dampingRatio = 0.75f, stiffness = 430f), initialScale = 0.88f,
                    )) togetherWith (fadeOut(tween(100)) + scaleOut(tween(125), targetScale = 0.93f))
                },
                label = "campusEditToolbar",
            ) { edit ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) { header(edit) }
            }
        }
    }
}
