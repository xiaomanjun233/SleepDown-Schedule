// Based on Kyant0/AndroidLiquidGlass catalog components, Apache-2.0.
// Modified for SleepDown-Schedule.
package com.kyant.backdrop.catalog.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.itos.coui.effect.CouiSpotlightTouch
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalButtonMaterial
import com.itos.coui.button.CapsuleButtonLayout
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ButtonMaterialRequest
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

class LiquidButtonPressSnapshot {
    @Volatile
    var progress: Float = 0f
        internal set
}

private val AcceptAllButtonGestures: (Size, Offset) -> Boolean = { _, _ -> true }

@Composable
fun LiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    height: Dp = 48f.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16f.dp),
    blurRadius: Dp = LiquidChrome.blur,
    lensHeight: Dp = LiquidChrome.lensHeight,
    lensAmount: Dp = LiquidChrome.lensAmount,
    chromaticAberration: Boolean = false,
    shadowEnabled: Boolean = true,
    shadowStyle: Shadow? = null,
    highlightEnabled: Boolean = true,
    clickTargetEnabled: Boolean = true,
    pressExpansion: Dp = LiquidChrome.pressExpansion,
    highlightRadiusMultiplier: Float = 1.5f,
    staticPressDimAlpha: Float = 0f,
    shape: Shape = Capsule(),
    clipToBounds: Boolean = false,
    surfaceEnabled: Boolean = true,
    pressSnapshot: LiquidButtonPressSnapshot? = null,
    sharedInteractiveHighlight: InteractiveHighlight? = null,
    interactionEnabledAt: (size: Size, offset: Offset) -> Boolean = AcceptAllButtonGestures,
    flatOpacity: Float? = null,
    enabled: Boolean = true,
    nativeDarkOverride: Boolean? = null,
    darkOverride: Boolean? = nativeDarkOverride,
    preserveMaterialWhenDisabled: Boolean = false,
    nativeLightBackdrop: Boolean = false,
    nativeLightShadow: Boolean = false,
    /**
     * Wash over the material, under the content. The ColorOS personalisation page stacks this
     * white gradient on the background-sampled light under its card, so a surface that is lit by
     * something behind it reads as glass instead of as a blurred copy of that something.
     * Evaluated in the draw phase; null leaves the existing material untouched.
     */
    surfaceSheen: (() -> Brush?)? = null,
    /** 显式按钮角色的主题色；Unspecified 表示中性，null 保留旧调用推断。 */
    nativePrimaryColor: Color? = null,
    nativeTranslucentAccent: Boolean = false,
    spotlightEnabled: Boolean = true,
    spotlightPreset: SpotlightPreset? = null,
    spotlightColor: Color = Color.White,
    spotlightIntensity: Float? = null,
    spotlightBlendMode: BlendMode? = null,
    spotlightExternalTouch: (() -> CouiSpotlightTouch)? = null,
    content: @Composable RowScope.() -> Unit
) {
    // Compatibility entry for existing feature buttons. Surface-only hosts (menus, fields,
    // shared gesture shells) retain their own geometry and do not become native click targets.
    val clickInteractionSource = remember { MutableInteractionSource() }
    val nativeRenderer = LocalButtonMaterial.current
    var nativeMaterial: Modifier? = null
    if (surfaceEnabled && (clickTargetEnabled || !enabled) && nativeRenderer != null) {
        val inferredAccent = listOf(tint, surfaceColor).firstOrNull { color ->
            color.isSpecified && color.alpha > 0f &&
                maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue) > 0.12f
        }?.copy(alpha = 1f) ?: Color.Unspecified
        val accent = nativePrimaryColor?.let { if (it.isSpecified) it.copy(alpha = 1f) else it } ?: inferredAccent
        val dark = nativeDarkOverride ?: if (!accent.isSpecified && surfaceColor.isSpecified && surfaceColor.alpha > 0f)
            surfaceColor.luminance() < 0.5f else MaterialTheme.colorScheme.background.luminance() < 0.5f
        nativeMaterial = nativeRenderer(ButtonMaterialRequest(dark,
                enabled = enabled, primaryColor = accent, acceptsGesture = interactionEnabledAt,
                preserveMaterialWhenDisabled = preserveMaterialWhenDisabled,
                lightBackdrop = nativeLightBackdrop,
                cardLightShadow = nativeLightShadow,
                surfaceSheen = surfaceSheen, backdrop = backdrop, shape = shape,
                customGestureRegion = interactionEnabledAt !== AcceptAllButtonGestures,
                translucentAccent = nativeTranslucentAccent), clickInteractionSource)
        if (nativeMaterial != null) pressSnapshot?.progress = 0f
    }
    var dragGuardHighlight: InteractiveHighlight? = null
    val skin = nativeMaterial ?: run {
        val interactive = isInteractive && enabled
        val animationScope = rememberCoroutineScope()
        val pressed by clickInteractionSource.collectIsPressedAsState()
        val latestInteractionEnabledAt = rememberUpdatedState(interactionEnabledAt)
        val darkTheme = darkOverride ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
        val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance

        val interactiveHighlight = remember(
            animationScope,
            sharedInteractiveHighlight
        ) {
            sharedInteractiveHighlight ?: InteractiveHighlight(
                animationScope = animationScope,
                acceptsGesture = { size, offset ->
                    latestInteractionEnabledAt.value(size, offset)
                }
            )
        }
        if (interactive) dragGuardHighlight = interactiveHighlight
        val isSmallCircular = height != Dp.Unspecified && height <= 56.dp &&
            contentPadding.calculateStartPadding(LayoutDirection.Ltr) == 0.dp
        val hasAccent = tint.isSpecified || (nativePrimaryColor != null && nativePrimaryColor.isSpecified)
        val resolvedSpotlightPreset = spotlightPreset ?: when {
            hasAccent && isSmallCircular -> SpotlightPreset.OpaqueSmall1
            hasAccent -> SpotlightPreset.OpaqueMedium1
            isSmallCircular -> SpotlightPreset.OpaqueSmall2
            else -> SpotlightPreset.OpaqueMedium2
        }
        val (spotlightInput, drawSpotlight) = rememberCouiSpotlight(
            interactive = interactive && spotlightEnabled && !superPerformance,
            preset = resolvedSpotlightPreset,
            dark = darkTheme,
            intensity = spotlightIntensity,
            blendMode = spotlightBlendMode,
            color = spotlightColor,
            externalTouch = spotlightExternalTouch,
            acceptsGesture = if (interactionEnabledAt === AcceptAllButtonGestures) null else ({ size, offset ->
                latestInteractionEnabledAt.value(Size(size.width.toFloat(), size.height.toFloat()), offset)
            }),
        )
        val material = remember(
            blurRadius,
            lensHeight,
            lensAmount,
            chromaticAberration,
            tint,
            surfaceColor,
            shadowEnabled,
            highlightEnabled,
            darkTheme,
            enabled
        ) {
            val tier = if (surfaceColor.isSpecified) {
                GlassMaterialTier.None
            } else {
                GlassMaterialTier.Control
            }
            GlassMaterialSpec(
                role = GlassMaterialRole.Control,
                blur = blurRadius,
                lensHeight = lensHeight,
                lensAmount = lensAmount,
                surfaceAlpha = when {
                    surfaceColor.isSpecified -> surfaceColor.alpha
                    tint.isSpecified -> 0.22f
                    else -> 0f
                },
                borderAlpha = 0f,
                highlightAlpha = if (highlightEnabled) 1f else 0f,
                shadowAlpha = if (shadowEnabled) 1f else 0f,
                innerShadowAlpha = 0f,
                chromaticAberration = chromaticAberration,
                depthEffect = false,
                materialTier = tier,
                // Always pass a specified tint so liveOptics stays enabled and tinted buttons
                // render the real AGSL rim instead of falling back to the bright white canvas stroke.
                tint = if (tint.isSpecified) Color.Transparent else surfaceColor,
                rim = if (highlightEnabled) {
                    GlassRimSpec.control(darkTheme).resolve(samplesBackdrop = true, dark = darkTheme, enabled = enabled)
                } else {
                    null
                }
            )
        }
        val descriptor = rememberGlassSurfaceDescriptor(
            debugLabel = "LiquidButton",
            domain = GlassBackdropDomain.ChromeCombined,
            materialRole = GlassMaterialRole.Control,
            sceneKey = "liquid-button"
        )

        val buttonShapeBlock: () -> Shape = remember(shape) { { shape } }
        val buttonOnDrawSurface: DrawScope.() -> Unit = remember(tint, surfaceColor, surfaceSheen) {
            {
                if (tint.isSpecified) {
                    drawRect(tint.copy(alpha = 0.18f), blendMode = BlendMode.Hue)
                    drawRect(tint.copy(alpha = 0.22f))
                }
                if (tint.isSpecified && surfaceColor.isSpecified) drawRect(surfaceColor)
                surfaceSheen?.invoke()?.let { drawRect(it) }
            }
        }
        // Never let a capsule inside a separate dialog window sample through its own backdrop.
        val effectiveBackdrop = if (com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface.current) {
            null
        } else {
            backdrop
        }
        val surface = if (effectiveBackdrop == null) Modifier.clip(shape).background(
            surfaceColor.takeIf { it.isSpecified } ?: Color.Transparent
        ) else Modifier.sleepDownGlassSurface(
                    backdrop = effectiveBackdrop,
                    descriptor = descriptor,
                    material = material,
                    shape = buttonShapeBlock,
                    effectFrame = GlassEffectFrame(
                        blur = blurRadius, lensHeight = lensHeight, lensAmount = lensAmount,
                        useVibrancy = false, chromaticAberration = chromaticAberration
                    ),
                    shadowOverride = if (shadowEnabled) ({ shadowStyle ?: LiquidChrome.actionShadow(darkTheme) }) else null,
                    additionalLayerBlock = if (interactive) {
                        {
                            pressSnapshot?.progress = interactiveHighlight.pressProgress
                            applyLiquidButtonMotion(interactiveHighlight, pressExpansion, pressExpansion)
                        }
                    } else {
                        null
                    },
                    onDrawSurface = buttonOnDrawSurface,
                    fallbackColor = surfaceColor.takeIf { it.isSpecified } ?: tint.takeIf { it.isSpecified },
                    fallbackOpacity = flatOpacity,
                    darkOverride = darkTheme,
                    clipToBounds = clipToBounds,
                    renderEnabled = { surfaceEnabled }
                )
        surface
                .then(
                    if (!interactive && staticPressDimAlpha > 0f) {
                        Modifier.drawWithContent {
                            drawContent()
                            if (pressed) {
                                drawRect(Color.Black.copy(alpha = staticPressDimAlpha.coerceIn(0f, 1f)))
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactive) {
                        Modifier
                            .then(
                                if (drawSpotlight != null) {
                                    Modifier.drawWithCache {
                                        val lightClip = Path().apply {
                                            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
                                        }
                                        onDrawWithContent {
                                            drawContent()
                                            clipPath(lightClip) { drawSpotlight.invoke(this) }
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .then(if (spotlightEnabled && spotlightExternalTouch == null) spotlightInput else Modifier)
                            .then(
                                if (sharedInteractiveHighlight == null) {
                                    interactiveHighlight.gestureModifier
                                } else {
                                    Modifier
                                }
                            )
                    } else {
                        Modifier
                    }
                )
    }
    val effectiveOnClick: () -> Unit = if (dragGuardHighlight != null) {
        val guard = dragGuardHighlight
        {
            if (guard?.wasDraggedBeyondSlop != true) onClick()
        }
    } else {
        onClick
    }
    CapsuleButtonLayout(
        modifier = modifier, material = skin, height = height, contentPadding = contentPadding,
        interactionSource = clickInteractionSource, enabled = enabled, clickTargetEnabled = clickTargetEnabled,
        indication = if (nativeMaterial != null || isInteractive || staticPressDimAlpha > 0f) null else LocalIndication.current,
        onClick = effectiveOnClick, content = content,
    )
}

/**
 * Applies the exact same press expansion and pointer-following stretch as [LiquidButton] to a
 * sibling foreground layer. Editable fields can use this while remaining outside the backdrop
 * consumer, so their blinking caret does not invalidate the glass surface beneath them.
 */
fun Modifier.liquidButtonVisualTransform(
    interactiveHighlight: InteractiveHighlight,
    pressExpansion: Dp = LiquidChrome.pressExpansion,
    dragExpansion: Dp = pressExpansion
): Modifier = graphicsLayer {
    applyLiquidButtonMotion(interactiveHighlight, pressExpansion, dragExpansion)
}

// The sampled surface and any separate foreground must track the same pointer deformation.
private fun GraphicsLayerScope.applyLiquidButtonMotion(
    interactiveHighlight: InteractiveHighlight,
    pressExpansion: Dp,
    dragExpansion: Dp
) {
    val progress = interactiveHighlight.pressProgress
    val safeHeight = size.height.coerceAtLeast(1f)
    val safeWidth = size.width.coerceAtLeast(1f)
    val expansionPx = pressExpansion.toPx()
    val scale = lerp(1f, 1f + expansionPx / safeHeight, progress)
    val maxOffset = size.minDimension.coerceAtLeast(1f)
    val offset = interactiveHighlight.offset
    translationX = maxOffset * tanh(0.05f * offset.x / maxOffset)
    translationY = maxOffset * tanh(0.05f * offset.y / maxOffset)
    val maxDragScale = abs(dragExpansion.toPx()) / safeHeight
    val offsetAngle = atan2(offset.y, offset.x)
    scaleX = scale + maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension.coerceAtLeast(1f)) *
        (safeWidth / safeHeight).fastCoerceAtMost(1f)
    scaleY = scale + maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension.coerceAtLeast(1f)) *
        (safeHeight / safeWidth).fastCoerceAtMost(1f)
}

@Composable
fun Modifier.liquidButtonInteraction(
    onClick: () -> Unit,
    isInteractive: Boolean = true,
    showHighlight: Boolean = true,
    darkTheme: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    shape: Shape = Capsule(),
): Modifier {
    if (!isInteractive) {
        return clickable(role = Role.Button, onClick = onClick)
    }
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = showHighlight && !superPerformance,
        preset = SpotlightPreset.OpaqueMedium2,
        dark = darkTheme,
    )
    return liquidButtonVisualTransform(interactiveHighlight)
        .clickable(interactionSource = null, indication = null, role = Role.Button) {
            if (!interactiveHighlight.wasDraggedBeyondSlop) onClick()
        }
        .then(if (drawLight != null) Modifier.drawWithCache {
            val lightClip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            onDrawWithContent {
                drawContent()
                clipPath(lightClip) { drawLight.invoke(this) }
            }
        } else Modifier)
        .then(lightInput)
        .then(interactiveHighlight.gestureModifier)
}
