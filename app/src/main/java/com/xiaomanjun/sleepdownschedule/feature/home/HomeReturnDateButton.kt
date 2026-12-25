package com.xiaomanjun.sleepdownschedule.feature.home

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiFloatingPair
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.floatingactionbutton.Fab
import com.itos.coui.floatingactionbutton.CouiFabContent
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiDockDefaults
import com.itos.coui.navigation.CouiDockStyle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.excludeParentPullGesture
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeDockAccent
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import kotlin.math.roundToInt

// Calendar 17.3.70, phone with gesture navigation: 100dp - (8dp + (88dp + 56dp) / 2).
private val HomeReturnDateGap = 20.dp

/** Position the return button from the layout slot, but mask its shadow against the live FAB. */
internal data class HomeDockPlusAnchor(
    val bounds: Rect,
    val surface: (Rect) -> CouiFloatingSurface = { CouiFloatingSurface(it, cornerWeight = 2f) },
)

@Composable
internal fun HomeReturnDateButton(
    visible: Boolean,
    contentLabel: String,
    plusAnchor: () -> HomeDockPlusAnchor,
    hasPhoneDock: Boolean,
    safeBottom: Dp,
    backdrop: Backdrop,
    blurRadius: Dp = LiquidChrome.blur,
    onReturn: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    val mounted by remember { derivedStateOf { progress.isRunning || progress.value > 0.001f } }
    val settled by remember { derivedStateOf { progress.value >= 0.999f && !progress.isRunning } }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalAdaptiveGlass.current
    val dark = LocalHomeMaterialStyle.current?.dark ?: !palette.lightGlass
    val dockAccent = LocalHomeDockAccent.current?.let(::Color)
    val glowDock = Build.VERSION.SDK_INT >= 34 && LocalVisualEffects.current.usesCouiDock
    val dockSpring = remember { CouiDockDefaults.attachmentSpring<Float>() }
    val buttonRenderer = if (Build.VERSION.SDK_INT >= 34 && glowDock) remember {
        lazy {
            try {
                CouiFloatingRenderer.standalone()
            } catch (failure: IllegalArgumentException) {
                Log.w("SleepDownCOUI", "Cannot compile return-date FAB", failure)
                null
            }
        }
    } else null
    val pairRenderer = if (Build.VERSION.SDK_INT >= 34 && glowDock && hasPhoneDock) remember {
        lazy {
            try {
                CouiFloatingRenderer.pair()
            } catch (failure: IllegalArgumentException) {
                Log.w("SleepDownCOUI", "Cannot compile return-date fusion", failure)
                null
            }
        }
    } else null
    val ink = dockAccent ?: MaterialTheme.colorScheme.primary
    val neutral = if (dark) Color(0xFF1E1E1E) else Color(0xFFFAFAFA)
    var root by remember { mutableStateOf(Rect.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { root = it.boundsInRoot() }) {
        val anchor = if (hasPhoneDock && (visible || mounted)) {
            plusAnchor().takeUnless { it.bounds.isEmpty }
        } else null
        val source = anchor?.bounds?.translate(-root.topLeft)
        val ready = !root.isEmpty && (!hasPhoneDock || source != null)
        val animation = if (glowDock && source != null) dockSpring else HomeDockSplitSpec
        LaunchedEffect(visible, ready, animation) {
            val target = if (visible && ready) 1f else 0f
            if (progress.value != target) {
                progress.animateTo(target, animation)
            }
        }
        if (!ready || (!visible && !mounted)) return@BoxWithConstraints
        val diameter = source?.width ?: with(density) { 44.dp.toPx() }
        val radius = diameter / 2f
        val buttonSize = with(density) { diameter.toDp() }
        val target = with(density) {
            val centerX = source?.center?.x ?: (maxWidth - 16.dp).toPx() - radius
            val bottom = source?.top?.minus(HomeReturnDateGap.toPx())
                ?: (maxHeight - safeBottom - 14.dp).toPx()
            Rect(centerX - radius, bottom - diameter, centerX + radius, bottom)
        }
        fun positionProgress() = progress.value.coerceIn(0f, 1.08f)
        val hiddenOffset = Offset(0f, source?.center?.y?.minus(target.center.y) ?: 0f)
        fun offset() = hiddenOffset * (1f - positionProgress())

        val enabled = visible && settled
        val returnToDate = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onReturn()
        }
        // Keep the same sampled surface and shadow through the final spring frame.
        if (Build.VERSION.SDK_INT >= 34 && source != null) {
            val pair = pairRenderer?.value
            if (pair != null) {
                ReturnDateFusion(
                    source, anchor.surface, target, buttonSize, backdrop, pair, dark,
                    dockAccent ?: homeDockImportButtonGlassColor(palette.lightGlass),
                    ink, ::positionProgress, ::offset, enabled, contentLabel, returnToDate
                )
                return@BoxWithConstraints
            }
        }
        val button = Modifier.absoluteOffset {
            IntOffset(target.left.roundToInt(), target.top.roundToInt())
        }.size(buttonSize).then(
            when {
                source == null -> Modifier.graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                !settled -> Modifier.clipBehindDockPlus { anchor.surface(source.translate(-target.topLeft)) }
                else -> Modifier
            }
        ).then(if (enabled) Modifier.excludeParentPullGesture() else Modifier)

        if (!glowDock && Build.VERSION.SDK_INT >= 31) {
            LiquidButton(
                modifier = button.graphicsLayer { translationY = offset().y }
                    .then(if (enabled) Modifier.semantics { contentDescription = contentLabel }
                        else Modifier.clearAndSetSemantics {}),
                onClick = returnToDate, enabled = enabled, clickTargetEnabled = enabled,
                backdrop = backdrop, height = buttonSize, contentPadding = PaddingValues(0.dp),
                surfaceColor = LiquidChrome.fill(!dark), shadowEnabled = !dark, shadowStyle = LiquidChrome.buttonShadow,
                darkOverride = dark,
                blurRadius = blurRadius, lensHeight = LiquidChrome.lensHeight, lensAmount = LiquidChrome.lensAmount,
                spotlightPreset = SpotlightPreset.OpaqueMedium2,
                spotlightColor = if (dark) Color.White else Color.Black,
            ) { ReturnDateGlyph(ink) }
            return@BoxWithConstraints
        }
        ReturnDateFab(
            button, backdrop, buttonRenderer?.value, dark, neutral, ink, enabled, contentLabel, ::offset,
            onClick = returnToDate
        ) { ReturnDateGlyph(ink) }
    }
}

// Keep the live dock button beneath the attachment, including its own glyph and press feedback.
private fun Modifier.clipBehindDockPlus(plus: () -> CouiFloatingSurface): Modifier = drawWithCache {
    val mask = Path().apply { addOval(plus().transformedBounds) }
    onDrawWithContent { clipPath(mask, ClipOp.Difference) { this@onDrawWithContent.drawContent() } }
}

@RequiresApi(34)
@Composable
private fun ReturnDateFusion(
    source: Rect,
    plusSurface: (Rect) -> CouiFloatingSurface,
    target: Rect,
    buttonSize: Dp,
    backdrop: Backdrop,
    renderer: CouiFloatingRenderer,
    dark: Boolean,
    accent: Color,
    ink: Color,
    progress: () -> Float,
    offset: () -> Offset,
    enabled: Boolean,
    contentLabel: String,
    onClick: () -> Unit,
) {
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val density = LocalDensity.current
    val extension = with(density) { 4.dp.roundToPx() }
    val style = rememberReturnDateStyle(dark, ink)
    val materials = remember(accent, dark, extension, style) {
        listOf(
            CouiFabDefaults.translucentMaterial(accent, dark, extension).copy(index = 1),
            style.material.copy(index = 2, extension = extension),
        )
    }
    val shadows = remember(style) {
        val shadow = style.shadow.copy(causticColor = Color.Transparent, fadeInColor = true)
        listOf(shadow.copy(color = Color.Transparent), shadow)
    }
    val shape = CouiFabDefaults.circleShape
    val sourceLayer = rememberGraphicsLayer()
    val glyphLayer = rememberGraphicsLayer()
    val envelope = Rect(target.left, target.top, source.right, source.bottom)
    val origin = Offset(envelope.left.roundToInt().toFloat(), envelope.top.roundToInt().toFloat())
    val localSource = source.translate(-origin)
    val localTarget = target.translate(-origin)
    // Rebuild the bridge only during split/merge. Once settled the two controls drag independently.
    val detached = CouiFloatingSurface(localSource, visible = false)
    fun targetSurface(): CouiFloatingSurface {
        val p = progress()
        val scale = lerp(0.5f, 1f, p)
        return CouiFloatingSurface(
            localTarget.translate(offset() + Offset(motion.translationX.value, motion.translationY.value)),
            scaleX = scale * (motion.scaleX.value + press.scale.value - 1f),
            scaleY = scale * (motion.scaleY.value + press.scale.value - 1f),
            cornerWeight = 2f, alpha = p.coerceAtMost(1f), visible = p > 0f,
        )
    }
    Box(
        Modifier.absoluteOffset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
            .size(with(density) { envelope.width.toDp() }, with(density) { envelope.height.toDp() })
            .clipBehindDockPlus { plusSurface(localSource) },
    ) {
        Box(
            Modifier.matchParentSize().couiFloatingPair(
                backdrop = rememberCouiGlassBackdrop(backdrop),
                renderer = renderer,
                materials = materials,
                shadows = shadows,
                shapes = listOf(shape, shape),
                contentLayers = listOf(sourceLayer, glyphLayer),
                contourGlowEnabled = LocalCouiContourGlowEnabled.current,
                foregroundComposition = true,
                verticalFusion = true,
                firstSurfaceDrawnByHost = true,
            ) {
                listOf(
                    if (enabled) detached else plusSurface(localSource),
                    targetSurface(),
                )
            },
        ) {
            CouiFabContent(
                modifier = Modifier.size(buttonSize).then(if (enabled) Modifier.excludeParentPullGesture() else Modifier),
                contentLayer = glyphLayer, motion = motion, press = press, shape = shape,
                dark = dark, enabled = enabled, spotlightPreset = SpotlightPreset.OpaqueMedium2,
                spotlightColor = if (dark) Color.White else Color.Black,
                appearanceOffset = offset, contentLabel = contentLabel, contentColor = ink,
                onClick = onClick,
            ) { ReturnDateGlyph(ink) }
        }
    }
}

@Composable
private fun ReturnDateGlyph(ink: Color) {
    val label = stringResource(R.string.home_return_date_short)
    Text(
        label, color = ink, fontSize = with(LocalDensity.current) { (if (label.length == 1) 22.dp else 15.dp).toSp() },
        fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.clearAndSetSemantics {}
    )
}

@RequiresApi(34)
@Composable
private fun rememberReturnDateStyle(dark: Boolean, ink: Color): CouiDockStyle {
    val density = LocalDensity.current.density
    // Calendar NaviSearchView uses FRAMEWORK_BOTTOM_BAR, CAPSULE_3 and level-3b elevation.
    return remember(dark, density, ink) {
        CouiDockStyle.reference(dark, ink, ink, density, contourGlowEnabled = false)
    }
}

@Composable
private fun ReturnDateFab(
    modifier: Modifier,
    backdrop: Backdrop,
    renderer: CouiFloatingRenderer?,
    dark: Boolean,
    neutral: Color,
    ink: Color,
    enabled: Boolean,
    contentLabel: String,
    offset: () -> Offset,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (Build.VERSION.SDK_INT >= 34 && renderer != null) {
        val style = rememberReturnDateStyle(dark, ink)
        Fab(
            modifier = modifier, backdrop = rememberCouiGlassBackdrop(backdrop), renderer = renderer,
            onClick = onClick, dark = dark, material = style.material,
            shadow = style.shadow.copy(causticColor = Color.Transparent),
            foregroundComposition = true, contentColor = ink, enabled = enabled,
            spotlightPreset = SpotlightPreset.OpaqueMedium2,
            spotlightColor = if (dark) Color.White else Color.Black,
            appearanceOffset = offset, contentLabel = contentLabel, content = content
        )
        return
    }
    Box(
        modifier.graphicsLayer {
            val movement = offset()
            translationX = movement.x
            translationY = movement.y
        }.clip(CircleShape).background(neutral)
            .then(if (enabled) Modifier.semantics { contentDescription = contentLabel }
                .clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) { content() }
}
