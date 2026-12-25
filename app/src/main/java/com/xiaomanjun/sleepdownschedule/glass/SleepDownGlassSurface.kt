package com.xiaomanjun.sleepdownschedule.glass

import android.os.Build
import com.xiaomanjun.sleepdownschedule.backdrop.CourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.backdrop.BackdropDemand
import com.xiaomanjun.sleepdownschedule.backdrop.LocalBackdropRecordKey
import com.xiaomanjun.sleepdownschedule.backdrop.MaterialSamplingDiagnostics
import com.xiaomanjun.sleepdownschedule.backdrop.retainBackdropSources
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.core.performance.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.isSpecified
import com.sleepdown.backdrop.isRuntimeShaderSupported
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import com.itos.coui.backdrop.CouiSamplingCoordinates
import androidx.compose.ui.unit.IntSize
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.BackdropEffectScope
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.backdrops.layerBackdrop
import com.sleepdown.backdrop.backdrops.rememberCombinedBackdrop
import com.sleepdown.backdrop.backdrops.rememberLayerBackdrop
import com.sleepdown.backdrop.backdrops.withTransformCompensation
import com.sleepdown.backdrop.drawBackdrop
import com.sleepdown.backdrop.drawPlainBackdrop
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.effects.lens
import com.sleepdown.backdrop.effects.vibrancy
import com.sleepdown.backdrop.highlight.Highlight
import com.sleepdown.backdrop.shadow.InnerShadow
import com.sleepdown.backdrop.shadow.Shadow
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

private val GlassSurfaceId = AtomicLong(0)
private val LiveGlassCoordinates: () -> Boolean = { false }

/** Only a retained underlay supplies this predicate; foreground glass keeps sampling its motion. */
internal val LocalGlassCoordinatesFrozen = compositionLocalOf { LiveGlassCoordinates }
private val DefaultLayerBackdropDraw: ContentDrawScope.() -> Unit = { drawContent() }
private val NoGlassEffects: BackdropEffectScope.() -> Unit = {}
private val DefaultGlassBackdropDraw: DrawScope.(DrawScope.() -> Unit) -> Unit = { drawBackdrop ->
    drawBackdrop()
}

/** Observe animated outlines in drawing, without a retained offscreen/material layer. */
internal fun flatControlColor(dark: Boolean): Color = if (dark) Color(0xFF2C2C2C) else Color(0xFFF3F3F3)
internal fun flatControlBorder(dark: Boolean): Color =
    if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f)

internal const val FlatControlOpacity = 1.0f

internal fun flatMaterialOpacity(role: GlassMaterialRole, blur: Float, override: Float? = null): Float =
    if (role != GlassMaterialRole.CourseCard && role != GlassMaterialRole.Dialog &&
        role != GlassMaterialRole.MorphShell) FlatControlOpacity
    else override?.coerceIn(0f, 1f) ?: 1.0f

private fun Modifier.flatMaterial(shape: () -> Shape, color: Color, enabled: () -> Boolean = { true }) =
    drawWithCache {
        val outline = shape().createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is Outline.Generic -> outline.path
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        }
        onDrawWithContent {
            clipPath(path) {
                if (enabled()) drawRect(color)
                this@onDrawWithContent.drawContent()
            }
        }
    }

private fun DrawScope.drawFallbackTier(tier: GlassMaterialTier, dark: Boolean) {
    val alpha = when (tier) {
        GlassMaterialTier.None -> 0f
        GlassMaterialTier.Control -> if (dark) 0.055f else 0.065f
        GlassMaterialTier.Container -> if (dark) 0.085f else 0.105f
        GlassMaterialTier.Dock -> if (dark) 0.075f else 0.095f
    }
    if (alpha <= 0f) return
    drawRect((if (dark) Color.Black else Color.White).copy(alpha = alpha))
}

/**
 * MeowDesign's rim is a directional contour, rather than Kyant's uniform
 * Highlight.Default stroke. The vertical brush is the Compose fallback for
 * the same top/bottom contour windows used by the current MeowDesign shader.
 */
private fun Modifier.glassDirectionalRim(
    shape: () -> Shape,
    rim: () -> GlassRimSpec?,
    dark: Boolean,
    samplesBackdrop: Boolean,
    enabled: () -> Boolean = { true }
): Modifier = drawWithCache {
    val outline = shape().createOutline(size, layoutDirection, this)
    val path = when (outline) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }
    onDrawWithContent {
        drawContent()
        if (!enabled()) return@onDrawWithContent
        val resolved = rim()?.resolve(samplesBackdrop = samplesBackdrop, dark = dark)
            ?: return@onDrawWithContent
        if (!resolved.enabled) return@onDrawWithContent
        val alpha = (resolved.alpha * resolved.opacity).coerceIn(0f, 1f)
        val top = Color.White.copy(alpha = alpha * resolved.topRatio)
        val bottom = Color.White.copy(alpha = alpha * 0.70f)
        val contour = Brush.verticalGradient(
            0f to top,
            0.16f to top.copy(alpha = top.alpha * 0.72f),
            0.34f to Color.Transparent,
            0.70f to Color.Transparent,
            0.92f to bottom.copy(alpha = alpha * 0.72f),
            1f to bottom
        )
        if (resolved.innerGlow > 0f) {
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = resolved.innerGlow * resolved.opacity),
                    0.28f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1f to Color.White.copy(alpha = resolved.innerGlow * 0.70f * resolved.opacity)
                ),
                style = Stroke((resolved.width * 2.4f).toPx())
            )
        }
        drawPath(path, contour, style = Stroke(resolved.width.toPx()))
    }
}

/** Equal output suppresses invalidation, while the derived state tracks the latest callback's reads. */
internal fun derivedGlassShape(shape: State<() -> Shape>): State<Shape> =
    derivedStateOf(structuralEqualityPolicy()) { shape.value.invoke() }

private data class GlassEffectStructure(
    val usesOverride: Boolean,
    val hasHighlight: Boolean,
    val hasShadow: Boolean,
    val hasInnerShadow: Boolean,
    val hasLayerBlock: Boolean
)

@Composable
fun rememberGlassSurfaceDescriptor(
    debugLabel: String,
    domain: GlassBackdropDomain,
    materialRole: GlassMaterialRole,
    requestedRenderer: GlassRendererKind = GlassRendererKind.Standard,
    sceneKey: String = debugLabel
): GlassSurfaceDescriptor = remember(
    debugLabel,
    domain,
    materialRole,
    requestedRenderer,
    sceneKey
) {
    GlassSurfaceDescriptor(
        id = "$debugLabel#${GlassSurfaceId.incrementAndGet()}",
        domain = domain,
        materialRole = materialRole,
        requestedRenderer = requestedRenderer,
        sceneKey = sceneKey
    )
}

/**
 * Creates one stable provider object and keeps its draw callback identity stable. Dynamic source
 * state is read through rememberUpdatedState, so unrelated recompositions do not recreate the
 * provider or invalidate every consumer.
 */
@Composable
fun rememberGlassLayerBackdrop(
    domain: GlassBackdropDomain,
    providerId: String,
    sceneState: GlassSceneState? = LocalGlassSceneState.current,
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
    onDraw: ContentDrawScope.() -> Unit = DefaultLayerBackdropDraw
): LayerBackdrop {
    val diagnosticSceneState = sceneState?.takeIf { it.diagnosticsEnabled }
    val usesDefaultDraw = onDraw === DefaultLayerBackdropDraw
    val instanceId = remember(providerId) {
        "$providerId#${GlassSurfaceId.incrementAndGet()}"
    }
    val currentOnDraw = rememberUpdatedState(onDraw)
    val stableOnDraw: ContentDrawScope.() -> Unit = remember(
        diagnosticSceneState,
        domain,
        instanceId,
        usesDefaultDraw
    ) {
        if (diagnosticSceneState == null && usesDefaultDraw) {
            DefaultLayerBackdropDraw
        } else if (diagnosticSceneState == null) {
            ({ currentOnDraw.value.invoke(this) })
        } else {
            ({
                diagnosticSceneState.recordProvider(domain, instanceId)
                currentOnDraw.value.invoke(this)
            })
        }
    }
    return if (diagnosticSceneState == null && usesDefaultDraw) {
        rememberLayerBackdrop(graphicsLayer = graphicsLayer)
    } else {
        rememberLayerBackdrop(graphicsLayer = graphicsLayer, onDraw = stableOnDraw)
    }
}

@Composable
fun rememberGlassCombinedBackdrop(
    first: Backdrop,
    second: Backdrop
): Backdrop = rememberCombinedBackdrop(first, second).also { BackdropDemand.link(it, first, second) }

@Composable
fun rememberGlassTransformBackdrop(
    source: LayerBackdrop
): Backdrop = remember(source) { source.withTransformCompensation() }.also { BackdropDemand.link(it, source) }

fun Modifier.glassBackdropProducer(backdrop: LayerBackdrop, recordKey: (() -> Any?)? = null,
    enabled: Boolean = true): Modifier = composed {
    val record = enabled && (AppMaterialPreferences.effectivePolicy.denseMaterials || BackdropDemand.required(backdrop))
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    androidx.compose.runtime.DisposableEffect(backdrop, record) {
        if (!record) {
            // Drop the old display list and effect buffer while retaining the cheap provider handle.
            backdrop.graphicsLayer.renderEffect = null
            backdrop.graphicsLayer.record(density, direction, IntSize(1, 1)) { }
        }
        onDispose { }
    }
    if (record) Modifier.drawWithContent {
        if (MaterialSamplingDiagnostics.enabled) MaterialSamplingDiagnostics.producerDraws++
        drawContent()
    }.layerBackdrop(backdrop, recordKey) else Modifier
}

/**
 * The single Standard consumption path. It preserves the optical effect order while
 * keeping callback identities stable; dynamic values are observed inside the existing node.
 */
@Composable
fun Modifier.sleepDownGlassSurface(
    backdrop: Backdrop,
    descriptor: GlassSurfaceDescriptor,
    material: GlassMaterialSpec,
    shape: () -> Shape,
    effectFrame: GlassEffectFrame,
    sceneState: GlassSceneState? = LocalGlassSceneState.current,
    exportedBackdrop: LayerBackdrop? = null,
    effectsOverride: (BackdropEffectScope.() -> Unit)? = null,
    opticsModulation: (() -> GlassOpticsModulation)? = null,
    highlightOverride: (() -> Highlight?)? = null,
    rimOverride: (() -> GlassRimSpec?)? = null,
    shadowOverride: (() -> Shadow?)? = null,
    innerShadowOverride: (() -> InnerShadow?)? = null,
    additionalLayerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: (DrawScope.(DrawScope.() -> Unit) -> Unit)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
    clipToBounds: Boolean = false,
    sampleBackdrop: Boolean = true,
    renderEnabled: () -> Boolean = { true },
    renderBounds: () -> androidx.compose.ui.geometry.Rect? = { null },
    allocationPaddingPx: Float? = null,
    effectInputKey: Any? = null,
    cacheDecorations: Boolean = false,
    clipGenericOutlineInDraw: Boolean = true,
    placementLayer: Boolean = true,
    backdropSampleScale: Float = 1f,
    backdropViewport: com.sleepdown.backdrop.BackdropViewport? = null,
    usage: MaterialUsage = MaterialUsage.CONTROL,
    fallbackColor: Color? = null,
    fallbackOpacity: Float? = null,
    darkOverride: Boolean? = null
): Modifier {
    val darkTheme = darkOverride ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val policy = effectiveAppMaterialPolicy()
    if (!policy.samples(usage)) {
        val color = fallbackColor ?: flatControlColor(darkTheme)
        val opacity = flatMaterialOpacity(material.role, material.blur.value, fallbackOpacity)
        val flat = flatMaterial(shape, color.copy(alpha = opacity), renderEnabled)
        if (!policy.glassRimEnabled || (material.rim == null && rimOverride == null)) return flat
        return flat.glassDirectionalRim(shape, { rimOverride?.invoke() ?: material.rim }, darkTheme,
            samplesBackdrop = false, renderEnabled)
    }
    if (sampleBackdrop) retainBackdropSources(backdrop)
    if (sceneState?.diagnosticsEnabled == true) {
        check(descriptor.materialRole == material.role) {
            "Glass descriptor ${descriptor.id} uses ${descriptor.materialRole}, but material is ${material.role}."
        }
    }

    val frostedMaterial = policy.usesFrostedBackdrop
    val resolvedFrame = if (!policy.glassRefractionEnabled) {
        effectFrame.copy(
            blur = effectFrame.blur?.let { policy.resolveFrostedBlurDp(it.value).dp },
            lensHeight = null,
            lensAmount = null
        )
    } else effectFrame
    // Wallpaper-only controls use the scene's existing texture renderer too. Live page/sheet
    // sources and custom effect chains keep their original renderer and decorations.
    val textureSource = (backdrop as? CourseMaterialSampling)?.takeIf {
        sampleBackdrop && it.textureReady && effectsOverride == null && onDrawBackdrop == null &&
            exportedBackdrop == null && allocationPaddingPx == null
    }
    val textureCoordinates = remember(textureSource) { textureSource?.let { CouiSamplingCoordinates() } }
    val samplesLayer = sampleBackdrop && textureSource == null
    val liveOptics = samplesLayer && !policy.solidSurfacesOnly && isRuntimeShaderSupported() &&
        (material.materialTier != GlassMaterialTier.None || (material.rim != null && material.tint.isSpecified))
    val currentMaterial = rememberUpdatedState(material)
    val currentShape = rememberUpdatedState(shape)
    val resolvedShape = remember { derivedGlassShape(currentShape) }
    val currentFrame = rememberUpdatedState(resolvedFrame)
    val currentMaterialFrame = rememberUpdatedState(resolvedFrame.materialEffectsOnly())
    val currentEffectsOverride = rememberUpdatedState(effectsOverride)
    val currentOpticsModulation = rememberUpdatedState(opticsModulation)
    val currentHighlightOverride = rememberUpdatedState(highlightOverride)
    val currentRimOverride = rememberUpdatedState(rimOverride)
    val currentShadowOverride = rememberUpdatedState(shadowOverride)
    val currentInnerShadowOverride = rememberUpdatedState(innerShadowOverride)
    val currentAdditionalLayerBlock = rememberUpdatedState(additionalLayerBlock)
    val currentOnDrawBehind = rememberUpdatedState(onDrawBehind)
    val currentOnDrawBackdrop = rememberUpdatedState(onDrawBackdrop)
    val currentOnDrawSurface = rememberUpdatedState(onDrawSurface)
    val currentOnDrawFront = rememberUpdatedState(onDrawFront)
    val currentClipToBounds = rememberUpdatedState(clipToBounds)
    val currentRenderEnabled = rememberUpdatedState(renderEnabled)
    val currentRenderBounds = rememberUpdatedState(renderBounds)
    // Only an explicit complete key may bypass evaluation; custom shapes/effects can read state.
    val currentEffectInputKey = rememberUpdatedState(effectInputKey?.let { it to frostedMaterial to darkTheme })
    // Read the flag in the draw node, not composition. Freeze/resume must retain existing
    // materials, effects and node identities rather than rebuild every course surface.
    val currentCoordinatesFrozen = rememberUpdatedState(LocalGlassCoordinatesFrozen.current)
    val currentSampleRecordKey = rememberUpdatedState(LocalBackdropRecordKey.current)
    val renderOptions = remember(
        samplesLayer, allocationPaddingPx, cacheDecorations,
        clipGenericOutlineInDraw, placementLayer, backdropSampleScale, backdropViewport
    ) {
        com.sleepdown.backdrop.BackdropRenderOptions(
            enabled = { currentRenderEnabled.value.invoke() },
            sampleBackdrop = samplesLayer,
            bounds = { currentRenderBounds.value.invoke() },
            allocationPadding = allocationPaddingPx,
            effectKey = { currentEffectInputKey.value },
            cacheDecorations = cacheDecorations,
            clipGenericOutlineInDraw = clipGenericOutlineInDraw,
            placementLayer = placementLayer,
            sampleScale = backdropSampleScale,
            coordinatesFrozen = { currentCoordinatesFrozen.value.invoke() },
            sampleRecordKey = { currentSampleRecordKey.value.invoke() },
            viewport = backdropViewport
        )
    }
    val diagnosticSceneState = sceneState?.takeIf { it.diagnosticsEnabled }

    val stableShape: () -> Shape = remember { { resolvedShape.value } }
    val stableEffects: BackdropEffectScope.() -> Unit = remember(diagnosticSceneState, descriptor, liveOptics, darkTheme) {
        val applyEffects: BackdropEffectScope.() -> Unit = {
            val override = currentEffectsOverride.value
            val frame = currentMaterialFrame.value
            val fusedLens = liveOptics && override == null && !frame.chromaticAberration && !frame.depthEffect
            if (override != null) {
                override.invoke(this)
            } else {
                if (frame.useVibrancy) vibrancy()
                frame.blur?.let { blur(it.toPx()) }
                val lensHeight = frame.lensHeight
                val lensAmount = frame.lensAmount
                if (!fusedLens && lensHeight != null && lensAmount != null) {
                    lens(
                        lensHeight.toPx(),
                        lensAmount.toPx(),
                        depthEffect = frame.depthEffect,
                        chromaticAberration = frame.chromaticAberration
                    )
                }
            }
            if (liveOptics) {
                val spec = currentMaterial.value
                val modulation = currentOpticsModulation.value?.invoke()
                val lensScale = modulation?.lensScale ?: 1f
                glassOptics(
                    spec, currentRimOverride.value?.invoke() ?: spec.rim, darkTheme,
                    lensHeight = if (fusedLens) (frame.lensHeight?.toPx() ?: 0f) * lensScale else 0f,
                    lensAmount = if (fusedLens) (frame.lensAmount?.toPx() ?: 0f) * lensScale else 0f,
                    zoomX = modulation?.zoomX ?: 1f,
                    zoomY = modulation?.zoomY ?: 1f,
                )
            }
        }
        if (diagnosticSceneState == null) {
            applyEffects
        } else {
            ({
                diagnosticSceneState.recordEffectChainEvaluation(descriptor)
                applyEffects()
            })
        }
    }

    val hasHighlight = effectFrame.highlight != null || highlightOverride != null
    val stableHighlight: (() -> Highlight?)? = remember(hasHighlight) {
        if (!hasHighlight) {
            null
        } else {
            {
                val override = currentHighlightOverride.value
                if (override != null) {
                    override.invoke()
                } else {
                    val highlight = currentFrame.value.highlight
                    when (highlight?.style) {
                        GlassHighlightStyle.Plain -> Highlight.Plain
                        GlassHighlightStyle.Default -> Highlight.Default.copy(alpha = highlight.alpha)
                        null -> null
                    }
                }
            }
        }
    }
    val hasShadow = effectFrame.shadowAlpha != null || shadowOverride != null
    val stableShadow: (() -> Shadow?)? = remember(hasShadow) {
        if (!hasShadow) {
            null
        } else {
            ({
                currentShadowOverride.value?.invoke()
                    ?: currentFrame.value.shadowAlpha?.let { Shadow(alpha = it) }
            })
        }
    }
    val hasInnerShadow = effectFrame.innerShadow != null || innerShadowOverride != null
    val stableInnerShadow: (() -> InnerShadow?)? = remember(hasInnerShadow) {
        if (!hasInnerShadow) {
            null
        } else {
            {
                val override = currentInnerShadowOverride.value
                if (override != null) {
                    override.invoke()
                } else {
                    currentFrame.value.innerShadow?.let {
                        InnerShadow(radius = it.radius, alpha = it.alpha)
                    }
                }
            }
        }
    }
    val hasLayerBlock = effectFrame.layerScale != null ||
        additionalLayerBlock != null ||
        clipToBounds
    val stableLayerBlock: (GraphicsLayerScope.() -> Unit)? = remember(hasLayerBlock) {
        if (!hasLayerBlock) {
            null
        } else {
            {
                clip = currentClipToBounds.value
                currentFrame.value.layerScale?.let { scale ->
                    scaleX = scale
                    scaleY = scale
                }
                currentAdditionalLayerBlock.value?.invoke(this)
            }
        }
    }
    val stableOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit =
        remember(diagnosticSceneState, descriptor, onDrawBackdrop != null) {
            if (diagnosticSceneState == null && onDrawBackdrop == null) {
                DefaultGlassBackdropDraw
            } else if (diagnosticSceneState == null) {
                ({ drawBackdrop ->
                    currentOnDrawBackdrop.value?.invoke(this, drawBackdrop) ?: drawBackdrop()
                })
            } else {
                ({ drawBackdrop ->
                    diagnosticSceneState.recordConsumerDraw(
                        descriptor = descriptor,
                        size = IntSize(
                            width = ceil(size.width).toInt().coerceAtLeast(0),
                            height = ceil(size.height).toInt().coerceAtLeast(0)
                        )
                    )
                    currentOnDrawBackdrop.value?.invoke(this, drawBackdrop) ?: drawBackdrop()
                })
            }
        }
    val stableOnDrawBehind: (DrawScope.() -> Unit)? = remember(onDrawBehind != null) {
        if (onDrawBehind == null) null else ({ currentOnDrawBehind.value?.invoke(this) })
    }
    val fallbackSurface = !liveOptics && (material.materialTier != GlassMaterialTier.None || material.tint.isSpecified)
    val stableOnDrawSurface: (DrawScope.() -> Unit)? = remember(
        onDrawSurface != null, sampleBackdrop, diagnosticSceneState, descriptor, textureSource, fallbackSurface, darkTheme
    ) {
        if (!fallbackSurface && textureSource == null && onDrawSurface == null && (sampleBackdrop || diagnosticSceneState == null)) null else ({
            if (Build.VERSION.SDK_INT >= 33 && textureSource != null) {
                currentSampleRecordKey.value.invoke()
                textureCoordinates?.coordinates?.takeIf { it.isAttached }?.let { target ->
                    textureSource.textureRenderer?.run {
                        draw(textureSource, target, resolvedShape.value, currentMaterialFrame.value, null,
                            currentMaterialFrame.value.blur?.toPx() ?: 0f)
                    }
                }
            }
            if (!sampleBackdrop) diagnosticSceneState?.recordConsumerDraw(
                descriptor, IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
            )
            if (fallbackSurface) {
                val spec = currentMaterial.value
                drawFallbackTier(spec.materialTier, darkTheme)
                if (spec.tint.isSpecified) drawRect(spec.tint)
            }
            currentOnDrawSurface.value?.invoke(this)
        })
    }
    val stableOnDrawFront: (DrawScope.() -> Unit)? = remember(onDrawFront != null) {
        if (onDrawFront == null) null else ({ currentOnDrawFront.value?.invoke(this) })
    }
    val effectStructure = GlassEffectStructure(
        usesOverride = effectsOverride != null,
        hasHighlight = hasHighlight,
        hasShadow = hasShadow,
        hasInnerShadow = hasInnerShadow,
        hasLayerBlock = hasLayerBlock
    )
    if (diagnosticSceneState != null) {
        DisposableEffect(
            diagnosticSceneState,
            descriptor,
            backdrop,
            exportedBackdrop,
            effectStructure
        ) {
            diagnosticSceneState.recordEffectChainRebuild(descriptor)
            onDispose { }
        }
    }

    // Experimental renderers are guarded by empty-by-default allowlists. Until a scene-specific
    // implementation is selected, every path deliberately resolves to the reference backend.
    sceneState?.rendererFor(descriptor)
    val useShadowMasks = textureSource != null && shadowOverride == null && innerShadowOverride == null &&
        (hasShadow || hasInnerShadow)
    val shadows = if (useShadowMasks) {
        val innerRadius = remember { derivedStateOf { currentFrame.value.innerShadow?.radius } }
        Modifier.wallpaperGlassShadows(
            shape = stableShape,
            outerAlpha = { currentFrame.value.shadowAlpha ?: 0f },
            innerRadius = { innerRadius.value },
            innerAlpha = { currentFrame.value.innerShadow?.alpha ?: 0f },
            enabled = { currentRenderEnabled.value.invoke() },
        )
    } else Modifier
    return drawWithContent {
        if (MaterialSamplingDiagnostics.enabled && sampleBackdrop) {
            if (usage == MaterialUsage.SCENE_BLUR) MaterialSamplingDiagnostics.sceneDraws++
            else MaterialSamplingDiagnostics.denseDraws++
        }
        drawContent()
    }
        // Keep coordinates inside the existing press transform, so the texture stays aligned
        // with the wallpaper while the control scales. There is still only one press layer.
        .then(if (textureSource != null && stableLayerBlock != null) Modifier.graphicsLayer(stableLayerBlock) else Modifier)
        .then(if (textureCoordinates != null) Modifier.onGloballyPositioned(textureCoordinates::update) else Modifier)
        .then(shadows)
        .drawBackdrop(
        backdrop = backdrop,
        shape = stableShape,
        effects = if (textureSource == null) stableEffects else NoGlassEffects,
        highlight = stableHighlight,
        shadow = stableShadow.takeUnless { useShadowMasks },
        innerShadow = stableInnerShadow.takeUnless { useShadowMasks },
        layerBlock = stableLayerBlock.takeIf { textureSource == null },
        exportedBackdrop = exportedBackdrop,
        onDrawBehind = stableOnDrawBehind,
        onDrawBackdrop = stableOnDrawBackdrop,
        onDrawSurface = stableOnDrawSurface,
        onDrawFront = stableOnDrawFront,
        renderOptions = renderOptions
    ).then(if (liveOptics || (material.rim == null && rimOverride == null)) Modifier else Modifier.glassDirectionalRim(
        shape = stableShape,
        rim = { currentRimOverride.value?.invoke() ?: currentMaterial.value.rim },
        dark = darkTheme,
        samplesBackdrop = sampleBackdrop,
        enabled = { currentRenderEnabled.value.invoke() }
    ))
}

/**
 * Unified path for effects that intentionally use Kyant's plain renderer (for example a
 * progressive blur shader). It keeps the Shape/effect callbacks stable without upgrading the
 * material to the heavier liquid renderer.
 */
@Composable
fun Modifier.sleepDownPlainGlassSurface(
    backdrop: Backdrop,
    descriptor: GlassSurfaceDescriptor,
    material: GlassMaterialSpec,
    shape: () -> Shape,
    sceneState: GlassSceneState? = LocalGlassSceneState.current,
    usage: MaterialUsage = MaterialUsage.CONTROL,
    effects: BackdropEffectScope.() -> Unit
): Modifier {
    if (!AppMaterialPreferences.effectivePolicy.samples(usage)) {
        val color = flatControlColor(MaterialTheme.colorScheme.background.luminance() < 0.5f)
            .copy(alpha = flatMaterialOpacity(material.role, material.blur.value))
        return flatMaterial(shape, color)
    }
    retainBackdropSources(backdrop)
    if (sceneState?.diagnosticsEnabled == true) {
        check(descriptor.materialRole == material.role) {
            "Glass descriptor ${descriptor.id} uses ${descriptor.materialRole}, but material is ${material.role}."
        }
    }
    val currentShape = rememberUpdatedState(shape)
    val currentEffects = rememberUpdatedState(effects)
    val currentCoordinatesFrozen = rememberUpdatedState(LocalGlassCoordinatesFrozen.current)
    val currentSampleRecordKey = rememberUpdatedState(LocalBackdropRecordKey.current)
    val renderOptions = remember {
        com.sleepdown.backdrop.BackdropRenderOptions(
            coordinatesFrozen = { currentCoordinatesFrozen.value.invoke() },
            sampleRecordKey = { currentSampleRecordKey.value.invoke() }
        )
    }
    val diagnosticSceneState = sceneState?.takeIf { it.diagnosticsEnabled }
    val stableShape: () -> Shape = remember { { currentShape.value.invoke() } }
    val stableEffects: BackdropEffectScope.() -> Unit = remember(diagnosticSceneState, descriptor) {
        if (diagnosticSceneState == null) {
            ({ currentEffects.value.invoke(this) })
        } else {
            ({
                diagnosticSceneState.recordEffectChainEvaluation(descriptor)
                currentEffects.value.invoke(this)
            })
        }
    }
    if (diagnosticSceneState != null) {
        DisposableEffect(diagnosticSceneState, descriptor, backdrop) {
            diagnosticSceneState.recordEffectChainRebuild(descriptor)
            onDispose { }
        }
    }
    sceneState?.rendererFor(descriptor)
    return drawWithContent {
        if (MaterialSamplingDiagnostics.enabled) {
            if (usage == MaterialUsage.SCENE_BLUR) MaterialSamplingDiagnostics.sceneDraws++
            else MaterialSamplingDiagnostics.denseDraws++
        }
        drawContent()
    }.drawPlainBackdrop(
        backdrop = backdrop,
        shape = stableShape,
        effects = stableEffects,
        renderOptions = renderOptions
    )
}
