package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusServiceFilters
import com.xiaomanjun.sleepdownschedule.transition.legacy.SharedViewFallbackMotion

internal data class ClassroomDestination(
    val title: String,
    val source: Rect,
    val values: Map<String, String>,
    val filters: CampusServiceFilters,
    val loaded: Map<String, List<String?>>,
)

/** The selector remains mounted, including its list position and any unsubmitted fields. */
@Composable
internal fun ClassroomPages(
    selector: @Composable ((ClassroomDestination) -> Unit) -> Unit,
    results: @Composable (ClassroomDestination, () -> Unit) -> Unit,
) {
    var destination by remember { mutableStateOf<ClassroomDestination?>(null) }
    var closing by remember { mutableStateOf(false) }
    val fraction = remember { Animatable(0f) }
    val settled by remember { derivedStateOf { !closing && fraction.value >= 1f } }
    val origin = remember { mutableStateOf(Offset.Zero) }
    val target = destination
    val close: () -> Unit = { closing = true }
    BackHandler(enabled = target != null, onBack = close)
    LaunchedEffect(target, closing) {
        if (target == null) return@LaunchedEffect
        if (closing) {
            fraction.animateTo(0f, SharedViewFallbackMotion.close)
            destination = null
            closing = false
        } else fraction.animateTo(1f, SharedViewFallbackMotion.open)
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin.value = it.boundsInRoot().topLeft }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val progress = fraction.value.coerceIn(0f, 1f)
            scaleX = lerp(1f, CampusControlMotion.BackgroundRestScale, progress)
            scaleY = scaleX
            alpha = (1f - progress * 1.45f).coerceIn(0f, 1f)
        }.then(if (target == null) Modifier else Modifier.clearAndSetSemantics {})) {
            selector { next -> if (destination == null) destination = next.copy(source = next.source.translate(-origin.value)) }
        }
        if (target != null) {
            // Do not dispatch touches through the transparent area of the results page.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            })
            CampusPageMorph(
                sourceBounds = target.source, cardSize = CampusCardSize.Row,
                progress = { fraction.value.coerceIn(0f, 1f) }, settled = settled,
                surface = { frame ->
                    Canvas(Modifier.fillMaxSize()) {
                        val shape = frame()
                        drawRoundRect(
                            color = CampusControlTokens.TranslucentHighlightedFill,
                            topLeft = shape.rect.topLeft, size = shape.rect.size,
                            cornerRadius = CornerRadius(shape.cornerRadiusPx),
                            alpha = campusSurfaceAlpha(fraction.value),
                        )
                    }
                },
            ) { results(target, close) }
        }
    }
}

@Composable
internal fun ClassroomQueryButton(
    text: String,
    enabled: Boolean,
    loading: Boolean,
    backdrop: Backdrop,
    onClick: (Rect) -> Unit,
) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.fillMaxWidth().padding(horizontal = LocalCampusSecondaryHorizontalInset.current + 20.dp),
        contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
            .onGloballyPositioned { bounds.value = it.boundsInRoot() }) {
            CampusCouiButton(text, onClick = { onClick(bounds.value) }, enabled = enabled, loading = loading, backdrop = backdrop)
        }
    }
}
