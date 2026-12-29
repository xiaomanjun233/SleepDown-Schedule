package com.xiaomanjun.sleepdownschedule.glass.ui

import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.performance.LocalGlassQuality
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeGlassSurfaceAlpha
import com.xiaomanjun.sleepdownschedule.core.wallpaper.LocalHomeReadability
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassHighlightFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassHighlightStyle
import com.xiaomanjun.sleepdownschedule.glass.GlassInnerShadowFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialTier
import com.xiaomanjun.sleepdownschedule.glass.GlassRimSpec
import com.xiaomanjun.sleepdownschedule.glass.glassMorphContent
import com.xiaomanjun.sleepdownschedule.glass.insetShapeFor
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface

typealias GlassTokens = GlassMaterialSpec

@Composable
fun glassUsesLightStyle(config: ScheduleConfigEntity): Boolean {
    val homeLightStyle = LocalHomeWallpaperLightStyle.current
    if (homeLightStyle != null && config.hasAnyWallpaper()) {
        val home = LocalHomeReadability.current.config
        if (home?.id == config.id && home.wallpaperUri == config.wallpaperUri) return homeLightStyle
    }
    if (config.wallpaperUri.isNullOrBlank()) return !appUsesDarkTheme(config)
    return when {
        config.wallpaperBrightness < 0.72f -> false
        config.homeTextLight -> false
        else -> true
    }
}

@Composable
fun GlassSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    shape: Shape = Capsule(),
    tokens: GlassTokens = GlassTokens.pill(),
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    baseSurfaceColorOverride: Color? = null,
    domain: GlassBackdropDomain = GlassBackdropDomain.ChromeCombined,
    debugLabel: String = "GlassSurface",
    bottomLitTint: Boolean = false,
    bottomLitTintFloor: Float = 0.20f,
    shapeProvider: (() -> Shape)? = null,
    morphAllocation: com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation? = null,
    placementLayer: Boolean = true,
    surfaceColorOverride: Color? = null,
    restShadowAlpha: Float = 0f,
    nativeMaterial: Boolean = false,
    nativeDark: Boolean? = null,
    nativeBlurRadiusScale: Float = 1f,
    nativeBlurRadius: androidx.compose.ui.unit.Dp? = null,
    nativeTintAlphaScale: Float = 1f,
    nativeDockMaterial: Boolean = false,
    nativeFollowLightIntensityScale: Float = 1f,
    nativeMaterialVisible: Boolean = true,
    nativeElasticTouchFeedback: Boolean = false,
    backdropSampleScale: Float = 1f,
    content: @Composable () -> Unit
) {
    if (nativeMaterial) {
        val renderer = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer.current
        val nativeDensity = LocalDensity.current
        if (renderer?.invoke(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest(
            // A native RenderNode material occupies the View's bounds. An inset generic path
            // only clips its default capsule; it cannot relocate the stroke inside an envelope.
            modifier = if (morphAllocation != null) modifier.glassMorphContent(morphAllocation) else modifier,
            shape = shape, dark = nativeDark ?: !glassUsesLightStyle(config),
            materialVisible = nativeMaterialVisible,
            blurRadiusScale = nativeBlurRadiusScale,
            blurRadius = nativeBlurRadius,
            tintAlphaScale = nativeTintAlphaScale,
            followLightIntensityScale = nativeFollowLightIntensityScale,
            role = if (nativeDockMaterial) com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRole.HomeDock
                else com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRole.Content,
            onClick = onClick,
            backdrop = backdrop,
            backdropSampleScale = backdropSampleScale,
            elasticTouchFeedback = nativeElasticTouchFeedback,
            shapeProvider = if (morphAllocation != null) {
                { RoundedRectangle(with(nativeDensity) { morphAllocation.geometry().cornerRadiusPx.toDp() }) }
            } else shapeProvider,
            edgeEffects = tokens.highlightAlpha > 0f || tokens.borderAlpha > 0f
        ), content) == true) return
    }
    val glassBackdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) backdrop else null
    val glowOpaque = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesGlowMaterials &&
        !com.itos.coui.theme.LocalCouiMaterialEnabled.current
    val useGlass = glassBackdrop != null && !glowOpaque
    val quality = LocalGlassQuality.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(if (pressed) 1f else 0f, label = "glass-press")
    val lightGlass = glassUsesLightStyle(config)
    val hasWallpaper = config.hasAnyWallpaper()
    val usesControlDefaults = tokens.role != GlassMaterialRole.SimpleBlur && tokens.materialTier == GlassMaterialTier.None
    val base = baseSurfaceColorOverride ?: if (lightGlass) Color(0xFFF5F5F7) else Color(0xFF262628)
    val selectedColor = if (useGlass) {
        if (lightGlass) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val clearAlpha = if (baseSurfaceColorOverride == null &&
        (tokens.role == GlassMaterialRole.Pill || tokens.role == GlassMaterialRole.Control)
    ) homeChromeGlassSurfaceAlpha(lightGlass) * quality else tokens.surfaceAlpha * quality
    val surfaceColor = when {
        glowOpaque -> Color(if (lightGlass) 0xFFF5F5F7 else 0xFF262628)
        surfaceColorOverride != null -> surfaceColorOverride
        selected -> selectedColor
        else -> base.copy(alpha = clearAlpha)
    }
    val liveOptics = useGlass &&
        !com.xiaomanjun.sleepdownschedule.core.performance.effectiveAppMaterialPolicy().solidSurfacesOnly &&
        com.sleepdown.backdrop.isRuntimeShaderSupported()
    val resolvedMaterial = remember(tokens, usesControlDefaults, lightGlass, surfaceColor, bottomLitTint, liveOptics) {
        val baseMaterial = if (usesControlDefaults) {
            tokens.copy(
                materialTier = GlassMaterialTier.Control,
                rim = tokens.rim ?: GlassRimSpec.control(!lightGlass),
                highlightAlpha = 0f,
            )
        } else tokens
        if (liveOptics && baseMaterial.materialTier != GlassMaterialTier.None && !bottomLitTint) {
            baseMaterial.copy(tint = surfaceColor)
        } else baseMaterial
    }
    val restHighlightAlpha = if (hasWallpaper) 0f else tokens.highlightAlpha * 0.72f
    val highlightAlpha = if (selected) {
        tokens.highlightAlpha + 0.10f * pressProgress
    } else {
        restHighlightAlpha + tokens.highlightAlpha * 0.65f * pressProgress
    }
    val descriptor = rememberGlassSurfaceDescriptor(
        debugLabel = debugLabel,
        domain = domain,
        materialRole = tokens.role
    )
    val effectFrame = GlassEffectFrame(
        blur = tokens.blur * quality,
        lensHeight = tokens.lensHeight * quality * (0.7f + 0.3f * pressProgress),
        lensAmount = tokens.lensAmount * quality * (0.85f + 0.35f * pressProgress),
        useVibrancy = tokens.useVibrancy,
        depthEffect = tokens.depthEffect,
        chromaticAberration = tokens.chromaticAberration,
        // Highlight.Plain has its own visible stroke. An unlit blur needs no highlight layer.
        highlight = if (resolvedMaterial.rim != null ||
            (tokens.role == GlassMaterialRole.SimpleBlur && tokens.highlightAlpha == 0f)
        ) null else GlassHighlightFrame(
            style = if (highlightAlpha <= 0.001f) {
                GlassHighlightStyle.Plain
            } else {
                GlassHighlightStyle.Default
            },
            alpha = highlightAlpha
        ),
        shadowAlpha = if (selected) {
            tokens.shadowAlpha + 0.12f * pressProgress
        } else {
            maxOf(restShadowAlpha, tokens.shadowAlpha * pressProgress)
        },
        innerShadow = GlassInnerShadowFrame(
            radius = if (selected) 6.dp else 3.dp * pressProgress,
            alpha = if (selected) {
                tokens.innerShadowAlpha + 0.10f * pressProgress
            } else {
                tokens.innerShadowAlpha * pressProgress
            }
        ),
        // Passive glass never receives press events. An identity graphics layer here can
        // retain the previous pixels of a badge while its parent pager layer moves.
        layerScale = if (onClick == null && !nativeElasticTouchFeedback) null else 1f + 0.055f * pressProgress
    )
    val contentModifier = if (useGlass) {
        modifier.sleepDownGlassSurface(
            backdrop = glassBackdrop,
            descriptor = descriptor,
            material = resolvedMaterial,
            fallbackColor = com.xiaomanjun.sleepdownschedule.glass.flatControlColor(!lightGlass),
            shape = shapeProvider ?: { shape },
            effectFrame = effectFrame,
            placementLayer = placementLayer,
            renderBounds = { morphAllocation?.localBounds() },
            allocationPaddingPx = morphAllocation?.paddingPx,
            backdropSampleScale = backdropSampleScale,
            darkOverride = !lightGlass,
            onDrawSurface = if (liveOptics && resolvedMaterial.materialTier != GlassMaterialTier.None && !bottomLitTint) null else ({
                if (bottomLitTint) {
                    drawBottomLitGlassTint(surfaceColor, topTintFloor = bottomLitTintFloor)
                } else {
                    drawRect(surfaceColor)
                }
                // An explicit finished tint (such as the Dock material) already owns its color.
                if (surfaceColorOverride == null) {
                    if (lightGlass) {
                        // White Screen and white SrcOver produce the same lift.
                        drawRect(Color.White.copy(alpha = 0.014f + 0.018f * pressProgress))
                    } else {
                        drawRect(Color.Black.copy(alpha = 0.014f + 0.018f * pressProgress))
                        drawRect(Color.White.copy(alpha = 0.006f + 0.010f * pressProgress))
                    }
                }
            })
        )
    } else {
        modifier
            .then(if (morphAllocation == null) Modifier.clip(shape) else Modifier.graphicsLayer {
                this.shape = morphAllocation.envelope.insetShapeFor(morphAllocation.geometry())
                clip = true
            })
            .background(if (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance)
                com.xiaomanjun.sleepdownschedule.glass.flatControlColor(!lightGlass).copy(alpha =
                    com.xiaomanjun.sleepdownschedule.glass.flatMaterialOpacity(tokens.role, tokens.blur.value))
                else surfaceColor.copy(alpha = surfaceColor.alpha.coerceAtLeast(0.86f)))
            .graphicsLayer {
                val scale = 1f + 0.04f * pressProgress
                scaleX = scale
                scaleY = scale
            }
    }
        .then(
            if (onClick == null && !nativeElasticTouchFeedback) Modifier else Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                role = if (onClick != null) Role.Button else null,
                onClick = onClick ?: {}
            )
        )

    Box(modifier = contentModifier) {
        content()
    }
}

@Composable
fun GlassPill(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    GlassSurface(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        shape = Capsule(),
        tokens = GlassTokens.pill(),
        selected = selected,
        onClick = onClick,
        debugLabel = "GlassPill",
        content = content
    )
}

private val TimeSlotSurfaceTokens = GlassTokens.pill(intensity = 0.9f).copy(blur = 10.dp, useVibrancy = false)

@Composable
internal fun TimeSlotGlassSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    shape: Shape = Capsule(),
    debugLabel: String,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        shape = shape,
        tokens = TimeSlotSurfaceTokens,
        domain = GlassBackdropDomain.Content,
        debugLabel = debugLabel,
        nativeMaterial = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion(),
        nativeBlurRadiusScale = 1.4f,
        content = content,
    )
}

@Composable
fun GlassLens(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    pressProgress: Float = 1f,
    content: @Composable () -> Unit = {}
) {
    val glassBackdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) backdrop else null
    val useGlass = glassBackdrop != null
    val quality = LocalGlassQuality.current
    val lightGlass = glassUsesLightStyle(config)
    val surfaceColor = if (lightGlass) Color.Black.copy(alpha = 0.07f * quality) else Color.White.copy(alpha = 0.08f * quality)
    val shape = Capsule()
    val material = remember { GlassMaterialSpec.lens() }
    val descriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "GlassLens",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Lens
    )
    val effectFrame = GlassEffectFrame(
        blur = 3.dp * quality,
        lensHeight = 8.dp * quality + 16.dp * quality * pressProgress,
        lensAmount = 14.dp * quality + 20.dp * quality * pressProgress,
        useVibrancy = true,
        chromaticAberration = false,
        highlight = GlassHighlightFrame(
            style = GlassHighlightStyle.Default,
            alpha = 0.08f + 0.10f * pressProgress
        ),
        shadowAlpha = 0.18f + 0.16f * pressProgress,
        innerShadow = GlassInnerShadowFrame(
            radius = 6.dp,
            alpha = 0.18f + 0.16f * pressProgress
        ),
        layerScale = 1f + 0.04f * pressProgress
    )
    val contentModifier = if (useGlass) {
        modifier.sleepDownGlassSurface(
            backdrop = glassBackdrop,
            descriptor = descriptor,
            material = material,
            shape = { shape },
            effectFrame = effectFrame,
            onDrawSurface = {
                drawRect(surfaceColor)
                if (lightGlass) {
                    drawRect(Color.White.copy(alpha = 0.014f))
                } else {
                    drawRect(Color.Black.copy(alpha = 0.014f))
                    drawRect(Color.White.copy(alpha = 0.006f))
                }
            }
        )
    } else {
        modifier.clip(shape).background(MaterialTheme.colorScheme.primaryContainer)
    }
    Box(modifier = contentModifier) {
        content()
    }
}

@Composable
fun GlassDialogSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(26.dp),
    content: @Composable () -> Unit
) {
    val dark = !glassUsesLightStyle(config)
    if (!com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion()) {
        MorphDialogSurface(
            surfaceColor = com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome.overlayTint(dark),
            shape = shape, modifier = modifier,
            backdrop = backdrop,
            blurRadius = com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome.overlayBlur,
            lensHeight = com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome.overlayLensHeight,
            lensAmount = com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome.overlayLensAmount,
            darkOverride = dark,
            containerOptics = true
        ) { content() }
        return
    }
    GlassSurface(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        shape = shape,
        tokens = GlassTokens.dialog(),
        domain = GlassBackdropDomain.DialogBridge,
        debugLabel = "GlassDialogSurface",
        content = content
    )
}

private val StatusCapsuleBlue = Color(0xFF0A84FF)

/** Shared blue status material for the day and week headers. */
@Composable
fun BlueStatusGlassPill(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    accentColor: Color = StatusCapsuleBlue,
    content: @Composable () -> Unit
) {
    val shape = Capsule()
    val nativeTint: DrawScope.() -> Unit = remember(accentColor) {
        var height = Float.NaN
        var brush: Brush? = null
        val paint: DrawScope.() -> Unit = {
            if (height != size.height) {
                height = size.height
                // Keep the former 30% upper tint, then deepen it toward the lower rim.
                brush = bottomLitGlassTintBrush(accentColor.copy(alpha = 0.5f), height,
                    topTintFloor = 0.6f, expanded = true)
            }
            drawRect(requireNotNull(brush))
        }
        paint
    }
    val nativeSurface = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer.current
    if (nativeSurface?.invoke(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest(
        modifier = modifier, shape = shape, dark = !glassUsesLightStyle(config),
        onDrawTint = nativeTint, blurRadiusScale = 0.6f, backdrop = backdrop
    ), content) == true) return
    val lightGlass = glassUsesLightStyle(config)
    Box(modifier = modifier) {
        GlassSurface(
            backdrop = backdrop,
            config = config,
            shape = shape,
            tokens = GlassTokens.pill().copy(
                blur = 4.dp,
                // Light mode lifts sampled pixels near white; match the chrome accent tint so
                // white status text stays crisp on solid light and bright wallpapers alike.
                surfaceAlpha = if (lightGlass) com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassChromeTintAlpha else 0.30f,
                highlightAlpha = 0.10f,
                innerShadowAlpha = 0.10f
            ),
            baseSurfaceColorOverride = accentColor,
            modifier = Modifier.matchParentSize()
        ) {}
        Box(
            Modifier.matchParentSize().statusPillContourLight(
                accentColor = accentColor,
                shape = shape,
                lightGlass = lightGlass
            )
        )
        content()
    }
}
