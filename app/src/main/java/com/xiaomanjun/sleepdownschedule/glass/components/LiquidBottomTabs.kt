// Based on Kyant0/AndroidLiquidGlass catalog components, Apache-2.0.
// Modified for SleepDown-Schedule.
package com.xiaomanjun.sleepdownschedule.glass.components

import com.xiaomanjun.sleepdownschedule.glass.ui.*

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.effects.lens
import com.sleepdown.backdrop.effects.vibrancy
import com.sleepdown.backdrop.isRuntimeShaderSupported
import com.sleepdown.backdrop.shadow.InnerShadow
import com.sleepdown.backdrop.shadow.Shadow
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassOpticsModulation
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassTransformBackdrop
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sign

private const val DockPillPressedScaleX = 66f / 56f
private const val DockPillPressedScaleY = 71f / 55f
private const val DockPillZoomPullX = 0.088f
private const val DockPillZoomPullY = 0.111f

private fun applyDockOverscroll(raw: Float, maxIndex: Float): Float {
    val edge = raw.fastCoerceIn(0f, maxIndex)
    val excess = raw - edge
    if (excess == 0f) return edge
    val limit = 0.11f
    val resistance = 0.20f
    return edge + excess * limit / (abs(excess) + limit / resistance)
}


internal fun liquidBottomTabsContainerMaterial(
    blur: Dp,
    lensHeight: Dp,
    lensAmount: Dp,
    chromaticAberration: Boolean,
    shadowEnabled: Boolean,
): GlassMaterialSpec = GlassMaterialSpec(
    role = GlassMaterialRole.Control,
    blur = blur,
    lensHeight = lensHeight,
    lensAmount = lensAmount,
    surfaceAlpha = 1f,
    borderAlpha = 0f,
    highlightAlpha = 1f,
    shadowAlpha = if (shadowEnabled) 1f else 0f,
    innerShadowAlpha = 0f,
    chromaticAberration = chromaticAberration,
    depthEffect = false,
    materialTier = GlassMaterialTier.Dock
)

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    containerHeight: Dp = 64f.dp,
    indicatorHeight: Dp = 56f.dp,
    horizontalPadding: Dp = 4f.dp,
    blurRadius: Dp = 8f.dp,
    containerAlpha: Float = 0.4f,
    lensHeight: Dp = 34f.dp,
    lensAmount: Dp = 40f.dp,
    indicatorWidthOverflow: Dp = 0.dp,
    indicatorHeightOverflow: Dp = 0.dp,
    indicatorLensHeight: Dp? = null,
    indicatorLensAmount: Dp? = null,
    officialHighlightAlpha: Float = 1f,
    officialShadowAlpha: Float = 1f,
    officialInnerShadowAlpha: Float = 1f,
    containerShadowEnabled: Boolean = true,
    indicatorShadowEnabled: Boolean = true,
    indicatorInnerShadowEnabled: Boolean = true,
    pressedContentScale: Float = 1.2f,
    movingAccentContent: Boolean = true,
    chromaticAberrationEnabled: Boolean = false,
    isLightThemeOverride: Boolean? = null,
    lightContainerColor: Color = Color(0xFFFAFAFA),
    lightAccentColor: Color = Color(0xFF0088FF),
    darkAccentColor: Color = Color(0xFF0091FF),
    useOfficialGlassParameters: Boolean = false,
    containerSurfaceEnabled: Boolean = true,
    swipeFromAnyTab: Boolean = false,
    tabInteractionEnabled: Boolean = true,
    leadingWidth: Dp = 0.dp,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    topOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val policy = AppMaterialPreferences.effectivePolicy
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val isLightTheme = isLightThemeOverride ?: !isSystemInDarkTheme()
    val refracts = policy.glassRefractionEnabled
    val liveDockShader = useOfficialGlassParameters && !superPerformance &&
        !policy.solidSurfacesOnly &&
        isRuntimeShaderSupported()
    // Theme ownership can change when a dock moves between wallpaper-adaptive Home and the app
    // themed settings page. Keep one Kyant surface alive and crossfade its material after the tab
    // settles; recreating light/dark surfaces at release produces a visible one-frame flash.
    val themeBlend by animateFloatAsState(
        targetValue = if (isLightTheme) 1f else 0f,
        animationSpec = tween(220),
        label = "LiquidBottomTabsThemeBlend"
    )
    val animatedContainerAlpha by animateFloatAsState(
        targetValue = containerAlpha,
        animationSpec = tween(220),
        label = "LiquidBottomTabsContainerAlpha"
    )
    val accentColor by animateColorAsState(
        targetValue = if (isLightTheme) lightAccentColor else darkAccentColor,
        animationSpec = tween(220),
        label = "LiquidBottomTabsAccentColor"
    )
    val lightContainerSurface = lightContainerColor.copy(alpha = animatedContainerAlpha)
    val darkContainerSurface = LiquidChrome.darkTint.copy(alpha = animatedContainerAlpha)

    val containerMaterial = remember(
        blurRadius,
        lensHeight,
        lensAmount,
        chromaticAberrationEnabled,
        containerShadowEnabled,
        isLightTheme
    ) {
        liquidBottomTabsContainerMaterial(blurRadius, lensHeight, lensAmount,
            chromaticAberrationEnabled, containerShadowEnabled).copy(
                rim = GlassRimSpec.container(!isLightTheme)
            )
    }
    val selectedLensHeight = indicatorLensHeight ?: if (useOfficialGlassParameters) LiquidChrome.dockIndicatorLensHeight else 22f.dp
    val selectedLensAmount = indicatorLensAmount ?: if (useOfficialGlassParameters) LiquidChrome.dockIndicatorLensAmount else 31f.dp
    val indicatorMaterial = remember(
        selectedLensHeight,
        selectedLensAmount,
        useOfficialGlassParameters,
        officialHighlightAlpha,
        officialShadowAlpha,
        officialInnerShadowAlpha,
        indicatorShadowEnabled,
        indicatorInnerShadowEnabled,
        chromaticAberrationEnabled,
        isLightTheme
    ) {
        GlassMaterialSpec(
            role = GlassMaterialRole.Control,
            blur = 0.dp,
            lensHeight = selectedLensHeight,
            lensAmount = selectedLensAmount,
            surfaceAlpha = if (useOfficialGlassParameters) LiquidChrome.dockIndicatorTintAlpha(isLightTheme) else 0.07f,
            borderAlpha = 0f,
            highlightAlpha = if (useOfficialGlassParameters) officialHighlightAlpha else 0.45f,
            shadowAlpha = if (indicatorShadowEnabled) {
                if (useOfficialGlassParameters) officialShadowAlpha else 1f
            } else {
                0f
            },
            innerShadowAlpha = if (indicatorInnerShadowEnabled) {
                if (useOfficialGlassParameters) officialInnerShadowAlpha else 1f
            } else {
                0f
            },
            chromaticAberration = if (useOfficialGlassParameters) false else chromaticAberrationEnabled,
            depthEffect = false,
            useVibrancy = false,
            materialTier = if (useOfficialGlassParameters) GlassMaterialTier.None else GlassMaterialTier.Control,
            tint = if (useOfficialGlassParameters) Color.Transparent else Color.Unspecified,
            rim = GlassRimSpec.control(!isLightTheme).copy(opacity = 0.07f)
        )
    }
    val containerDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidBottomTabsContainer",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Control,
        sceneKey = "liquid-bottom-tabs-container"
    )
    val indicatorDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidBottomTabsIndicator",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Control,
        sceneKey = "liquid-bottom-tabs-indicator"
    )

    val dockSurfaceBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.ChromeCombined,
        providerId = "liquid-bottom-tabs-surface"
    )
    val dockSurfaceTransformed = rememberGlassTransformBackdrop(dockSurfaceBackdrop)
    val combinedIndicatorBackdrop = rememberGlassCombinedBackdrop(backdrop, dockSurfaceTransformed)
    val usesCompositeIndicatorBackdrop = liveDockShader && containerSurfaceEnabled
    val indicatorBackdrop = if (usesCompositeIndicatorBackdrop) combinedIndicatorBackdrop else backdrop
    val fusedIndicatorOptics = useOfficialGlassParameters && !chromaticAberrationEnabled

    val (dockSpotlightInput, drawDockSpotlight) = rememberCouiSpotlight(
        interactive = tabInteractionEnabled && !superPerformance,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = !isLightTheme,
        intensity = if (isLightTheme) 2f else 0.3f,
        color = Color.White,
    )

    BoxWithConstraints(
        modifier.then(dockSpotlightInput),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val barWidthPx = constraints.maxWidth.toFloat()
        val insetPx = with(density) { (horizontalPadding + leadingWidth).toPx() }
        val indicatorHeightPx = with(density) { indicatorHeight.toPx() }
        val pressExpansionPx = with(density) { 14.dp.toPx() }
        val tabWidth = with(density) {
            (barWidthPx - horizontalPadding.toPx() * 2f - leadingWidth.toPx()) / tabsCount
        }
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, constraints.maxWidth) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val selectedIndex = selectedTabIndex().fastCoerceIn(0, tabsCount - 1)
        val currentSelectedIndex by rememberUpdatedState(selectedIndex)
        val currentOnTabSelected by rememberUpdatedState(onTabSelected)
        val currentTabWidth by rememberUpdatedState(tabWidth)
        val currentIsLtr by rememberUpdatedState(isLtr)
        val currentLeadingInset by rememberUpdatedState(insetPx)
        var dragging by remember(tabsCount) { mutableStateOf(false) }
        var dragRawValue by remember(tabsCount) { mutableStateOf(selectedIndex.toFloat()) }
        var dragMoved by remember(tabsCount) { mutableStateOf(false) }
        fun settleDrag(animation: DampedDragAnimation, targetIndex: Int, commit: Boolean, releaseAfter: Boolean = false) {
            dragging = false
            animation.settleToValue(targetIndex.toFloat())
            if (releaseAfter) animation.release()
            if (commit) currentOnTabSelected(targetIndex)
            animationScope.launch {
                offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
            }
        }
        val pressedScaleX = if (indicatorWidthOverflow > 0.dp && tabWidth > 0f) {
            (tabWidth + with(density) { indicatorWidthOverflow.toPx() }) / tabWidth
        } else {
            DockPillPressedScaleX
        }
        val pressedScaleY = if (indicatorHeightOverflow > 0.dp && indicatorHeightPx > 0f) {
            (indicatorHeightPx + with(density) { indicatorHeightOverflow.toPx() }) / indicatorHeightPx
        } else {
            DockPillPressedScaleY
        }
        val dampedDragAnimation = remember(animationScope, tabsCount, pressedScaleX, pressedScaleY) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = pressedScaleX,
                pressedScaleY = pressedScaleY,
                clampDragValue = false,
                onDragStarted = {
                    dragging = true
                    dragMoved = false
                    dragRawValue = value
                },
                onDragStopped = {
                    val targetIndex = if (dragMoved) {
                        targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    } else {
                        currentSelectedIndex
                    }
                    // DampedDragAnimation.modifier already calls release() immediately after onDragStopped.
                    settleDrag(this, targetIndex, commit = dragMoved && targetIndex != currentSelectedIndex)
                },
                onDrag = { _, dragAmount ->
                    if (abs(dragAmount.x) > 0.5f) dragMoved = true
                    val direction = if (currentIsLtr) 1f else -1f
                    dragRawValue += dragAmount.x / currentTabWidth.coerceAtLeast(1f) * direction
                    updateValue(applyDockOverscroll(dragRawValue, (tabsCount - 1).toFloat()))
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        LaunchedEffect(selectedIndex, dragging) {
            if (!dragging && abs(dampedDragAnimation.targetValue - selectedIndex.toFloat()) > 0.01f) {
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        val railInput = if (swipeFromAnyTab && tabInteractionEnabled) {
            // The rail stays in place while the selection capsule moves under the pointer.
            Modifier.pointerInput(dampedDragAnimation) {
                var active = false
                var preview = currentSelectedIndex
                try {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            active = true
                            dragging = true
                            dampedDragAnimation.press()
                        },
                        onDragEnd = {
                            active = false
                            settleDrag(dampedDragAnimation, preview, commit = preview != currentSelectedIndex, releaseAfter = true)
                        },
                        onDragCancel = {
                            active = false
                            settleDrag(dampedDragAnimation, currentSelectedIndex, commit = false, releaseAfter = true)
                        }
                    ) { change, delta ->
                        val x = if (currentIsLtr) change.position.x else size.width - change.position.x
                        val index = (x * tabsCount / size.width.coerceAtLeast(1) - 0.5f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                        preview = index.fastRoundToInt()
                        dampedDragAnimation.updateValue(index)
                        animationScope.launch { offsetAnimation.snapTo(offsetAnimation.value + delta) }
                    }
                } finally {
                    if (active) settleDrag(dampedDragAnimation, currentSelectedIndex, commit = false, releaseAfter = true)
                }
            }
        } else Modifier

        fun panelPressScale(widthPx: Float): Float =
            lerp(1f, 1f + pressExpansionPx / widthPx.coerceAtLeast(1f), dampedDragAnimation.pressProgress)

        fun thumbScaleX(): Float {
            val velocity = dampedDragAnimation.velocity / 10f
            return dampedDragAnimation.scaleX / (1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f))
        }

        fun thumbScaleY(): Float {
            val velocity = dampedDragAnimation.velocity / 10f
            return dampedDragAnimation.scaleY * (1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f))
        }

        fun pillLocalCenterX(widthPx: Float, inset: Float): Float {
            val logical = inset + (dampedDragAnimation.value + 0.5f) * tabWidth
            return if (isLtr) logical else widthPx - logical
        }

        fun restPillColor(progress: Float): Color = if (useOfficialGlassParameters) {
            val restAlpha = lerp(
                LiquidChrome.dockIndicatorTintAlpha(false),
                LiquidChrome.dockIndicatorTintAlpha(true),
                themeBlend
            )
            // Exact MeowDesign cm_liquid_nav.frag: restAlpha * (1 - press)
            Color.Black.copy(alpha = restAlpha * (1f - progress))
        } else if (themeBlend >= 0.5f) {
            Color.Black.copy(alpha = 0.07f * themeBlend * (1f - progress))
        } else {
            Color.White.copy(alpha = 0.07f * (1f - themeBlend) * (1f - progress))
        }

        val cutoutClipPath = remember { Path() }
        val accentClipPath = remember { Path() }
        fun updateSelectionPillPath(target: Path, width: Float, height: Float, inset: Float, pillHeight: Float): Path {
            val sx = thumbScaleX()
            val sy = thumbScaleY()
            val pillW = tabWidth * sx
            val pillH = pillHeight * sy
            val centerX = pillLocalCenterX(width, inset)
            val left = centerX - pillW / 2f
            val top = (height - pillH) / 2f
            val rx = (pillHeight / 2f) * sx
            val ry = (pillHeight / 2f) * sy
            target.reset()
            target.addRoundRect(RoundRect(left, top, left + pillW, top + pillH, CornerRadius(rx, ry)))
            return target
        }

        // Layer 1: Dock glass bar surface. Exports its finished capsule-clipped surface so the
        // lifted selection pill refracts the exact (page + dock bar) composite, never the raw page.
        Box(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .sleepDownGlassSurface(
                    backdrop = backdrop,
                    descriptor = containerDescriptor,
                    material = containerMaterial,
                    fallbackColor = com.xiaomanjun.sleepdownschedule.glass.flatControlColor(!isLightTheme),
                    darkOverride = !isLightTheme,
                    exportedBackdrop = if (usesCompositeIndicatorBackdrop) dockSurfaceBackdrop else null,
                    renderEnabled = { containerSurfaceEnabled },
                    shape = { Capsule() },
                    effectFrame = GlassEffectFrame(
                        blur = policy.resolveFrostedBlurDp(blurRadius.value).dp,
                        lensHeight = if (refracts) lensHeight else 0.dp,
                        lensAmount = if (refracts) lensAmount else 0.dp,
                        useVibrancy = !liveDockShader,
                        chromaticAberration = chromaticAberrationEnabled
                    ),
                    effectsOverride = if (liveDockShader && !chromaticAberrationEnabled) null else ({
                        vibrancy()
                        blur(policy.resolveFrostedBlurDp(blurRadius.value).dp.toPx())
                        if (refracts) {
                            lens(
                                lensHeight.toPx(),
                                lensAmount.toPx(),
                                chromaticAberration = chromaticAberrationEnabled
                            )
                        }
                    }),
                    highlightOverride = null,
                    additionalLayerBlock = {
                        val scale = panelPressScale(size.width)
                        scaleX = scale
                        scaleY = scale
                    },
                    shadowOverride = if (containerShadowEnabled) ({ Shadow.Default }) else null,
                    onDrawSurface = if (liveDockShader) null else ({
                        drawRect(darkContainerSurface, alpha = 1f - themeBlend)
                        drawRect(lightContainerSurface, alpha = themeBlend)
                    })
                )
                .then(
                    if (drawDockSpotlight != null) {
                        Modifier.drawWithCache {
                            val lightClip = Path().apply {
                                addOutline(Capsule().createOutline(size, layoutDirection, this@drawWithCache))
                            }
                            onDrawWithContent {
                                drawContent()
                                val scale = panelPressScale(size.width)
                                withTransform({ scale(scale, scale, center) }) {
                                    clipPath(lightClip) { drawDockSpotlight.invoke(this) }
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .height(containerHeight)
                .fillMaxWidth()
        )

        // Layer 2: Selected pill / lifted glass lens, strictly BELOW unselected and accent glyphs
        // (matching MeowDesign cm_liquid_glass_nav_surface.dart). Fixed layout size + graphicsLayer
        // transform avoids per-frame RenderTarget reallocations.
        val indicatorAllocationPaddingPx = remember(tabWidth, indicatorHeightPx, fusedIndicatorOptics) {
            if (fusedIndicatorOptics) ceil(maxOf(tabWidth * 0.055f, indicatorHeightPx * 0.07f)) else null
        }
        Box(
            Modifier
                .graphicsLayer {
                    val panelScale = panelPressScale(barWidthPx)
                    val barCenterX = barWidthPx / 2f
                    val localCenterX = pillLocalCenterX(barWidthPx, insetPx)
                    translationX = barCenterX + panelOffset + (localCenterX - barCenterX) * panelScale - tabWidth / 2f
                }
                .sleepDownGlassSurface(
                    backdrop = indicatorBackdrop,
                    descriptor = indicatorDescriptor,
                    material = indicatorMaterial,
                    darkOverride = !isLightTheme,
                    renderEnabled = { !superPerformance && dampedDragAnimation.pressProgress > 0.001f },
                    shape = { Capsule() },
                    effectFrame = GlassEffectFrame(
                        blur = null,
                        lensHeight = selectedLensHeight,
                        lensAmount = selectedLensAmount,
                        useVibrancy = false,
                        chromaticAberration = if (useOfficialGlassParameters) false else chromaticAberrationEnabled
                    ),
                    effectsOverride = if (fusedIndicatorOptics) null else ({
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            selectedLensHeight.toPx() * progress,
                            selectedLensAmount.toPx() * progress,
                            chromaticAberration = if (useOfficialGlassParameters) false else chromaticAberrationEnabled
                        )
                    }),
                    opticsModulation = if (fusedIndicatorOptics) ({
                        val progress = dampedDragAnimation.pressProgress
                        val meanScale = ((thumbScaleX() + thumbScaleY()) * 0.5f * panelPressScale(barWidthPx))
                            .coerceAtLeast(0.5f)
                        GlassOpticsModulation(
                            lensScale = if (refracts) progress / meanScale else 0f,
                            zoomX = if (refracts) 1f - DockPillZoomPullX * progress else 1f,
                            zoomY = if (refracts) 1f - DockPillZoomPullY * progress else 1f
                        )
                    }) else null,
                    allocationPaddingPx = indicatorAllocationPaddingPx,
                    highlightOverride = null,
                    rimOverride = {
                        val progress = dampedDragAnimation.pressProgress
                        val base = GlassRimSpec.control(!isLightTheme)
                        val meanScale = ((thumbScaleX() + thumbScaleY()) * 0.5f * panelPressScale(barWidthPx))
                            .coerceAtLeast(0.5f)
                        // Match MeowDesign cm_liquid_glass_nav_effects: rim alpha * 0.07 * progress,
                        // full innerGlow * progress for the lifted top-edge glass sheen.
                        base.copy(
                            alpha = base.alpha * officialHighlightAlpha,
                            width = base.width / meanScale,
                            opacity = progress
                        )
                    },
                    shadowOverride = if (indicatorShadowEnabled) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            Shadow(
                                radius = 14.dp,
                                offset = DpOffset(0.dp, 4.dp),
                                color = Color.Black.copy(
                                    alpha = progress * if (useOfficialGlassParameters) officialShadowAlpha else 0.16f
                                )
                            )
                        }
                    } else null,
                    innerShadowOverride = if (indicatorInnerShadowEnabled && officialInnerShadowAlpha > 0f) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            InnerShadow(
                                radius = 8f.dp * progress,
                                alpha = progress * if (useOfficialGlassParameters) officialInnerShadowAlpha else 1f
                            )
                        }
                    } else null,
                    additionalLayerBlock = {
                        val panelScale = panelPressScale(barWidthPx)
                        scaleX = thumbScaleX() * panelScale
                        scaleY = thumbScaleY() * panelScale
                    },
                    onDrawSurface = {
                        // Exact MeowDesign cm_liquid_nav.frag pass 0: resting tint fading out under
                        // the 3% press darkening.
                        val progress = dampedDragAnimation.pressProgress
                        val rest = restPillColor(progress)
                        if (rest.alpha > 0.0001f) drawRect(rest)
                        if (progress > 0.0001f) drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .drawBehind {
                    if (superPerformance) {
                        val radius = CornerRadius(size.height / 2f)
                        drawRoundRect(
                            (if (isLightTheme) Color.Black else Color.White).copy(alpha = if (isLightTheme) 0.08f else 0.14f),
                            cornerRadius = radius
                        )
                    } else if (dampedDragAnimation.pressProgress <= 0.001f) {
                        val rest = restPillColor(0f)
                        if (rest.alpha > 0.0001f) {
                            drawRoundRect(rest, cornerRadius = CornerRadius(size.height / 2f))
                        }
                    }
                }
                .height(indicatorHeight)
                .width(with(density) { tabWidth.toDp() })
        )

        // Layer 3: Unselected icons and labels, cut out by the live animated pill geometry.
        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                    val scale = panelPressScale(size.width)
                    scaleX = scale
                    scaleY = scale
                }
                .height(containerHeight)
                .fillMaxWidth()
                .padding(horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingContent?.invoke(this)
            val cutoutModifier = if (movingAccentContent && !superPerformance) {
                Modifier.drawWithContent {
                    val path = updateSelectionPillPath(cutoutClipPath, size.width, size.height, 0f, indicatorHeight.toPx())
                    clipPath(path, ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
            } else Modifier
            if (swipeFromAnyTab) {
                Row(Modifier.weight(1f).fillMaxHeight().then(railInput).then(cutoutModifier), verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalLiquidBottomTabInputEnabled provides tabInteractionEnabled) { content() }
                }
            } else {
                Row(Modifier.weight(1f).fillMaxHeight().then(cutoutModifier), verticalAlignment = Alignment.CenterVertically) {
                    content()
                }
            }
        }

        // Layer 4: Selected accent icons and labels drawn ABOVE the lens, scaled 1.2x on press
        // and clipped to the exact live pill geometry (never clipped at resting 48dp height).
        if (movingAccentContent && !superPerformance) {
            CompositionLocalProvider(
                LocalLiquidBottomTabInputEnabled provides false,
                LocalLiquidBottomTabScale provides {
                    lerp(1f, pressedContentScale, dampedDragAnimation.pressProgress)
                }
            ) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .graphicsLayer {
                            translationX = panelOffset
                            val scale = panelPressScale(size.width)
                            scaleX = scale
                            scaleY = scale
                        }
                        .graphicsLayer(colorFilter = ColorFilter.tint(accentColor))
                        .height(containerHeight)
                        .fillMaxWidth()
                        .drawWithContent {
                            val path = updateSelectionPillPath(
                                accentClipPath,
                                size.width,
                                size.height,
                                insetPx,
                                indicatorHeight.toPx()
                            )
                            clipPath(path) { this@drawWithContent.drawContent() }
                        }
                        .padding(horizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leadingWidth > 0.dp) androidx.compose.foundation.layout.Spacer(Modifier.width(leadingWidth))
                    content()
                }
            }
        }

        // Layer 5: Transparent drag hit target over the active pill so drags lift the lens while
        // taps on unselected tabs continue to hit Layer 3 directly.
        if (!swipeFromAnyTab && tabInteractionEnabled) {
            Box(
                Modifier
                    .graphicsLayer {
                        val panelScale = panelPressScale(barWidthPx)
                        val barCenterX = barWidthPx / 2f
                        val localCenterX = pillLocalCenterX(barWidthPx, insetPx)
                        translationX = barCenterX + panelOffset + (localCenterX - barCenterX) * panelScale - tabWidth / 2f
                    }
                    .then(dampedDragAnimation.modifier)
                    .height(indicatorHeight)
                    .width(with(density) { tabWidth.toDp() })
            )
        }

        // Layer 6: Optional passive top ornament overlay (e.g. festive snow rim & accents),
        // locked to the bar's live drag offset and press scale without entering dockSurfaceBackdrop.
        if (topOverlay != null) {
            Box(
                Modifier
                    .graphicsLayer {
                        clip = false
                        translationX = panelOffset
                        val scale = panelPressScale(size.width)
                        scaleX = scale
                        scaleY = scale
                    }
                    .height(containerHeight)
                    .fillMaxWidth(),
                content = topOverlay,
            )
        }
    }
}
