package com.xiaomanjun.sleepdownschedule.feature.course.editor

import android.graphics.Matrix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.os.trace
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.performance.LocalGlassQuality
import com.xiaomanjun.sleepdownschedule.ui.interaction.quantizeHomeProgressiveBackdropBlurProgress
import com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.model.courseCardBlurMaximum
import com.xiaomanjun.sleepdownschedule.feature.course.card.DayCourseCardContent
import com.xiaomanjun.sleepdownschedule.feature.course.card.WeekCourseCardTextContent
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseAdjustmentBadgeHeight
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeContentInset
import com.xiaomanjun.sleepdownschedule.glass.DeferredGlassCornerSize
import com.xiaomanjun.sleepdownschedule.glass.GlassMorphAllocation
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphFrame
import com.xiaomanjun.sleepdownschedule.glass.UniformMaterialCornerShape
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.MorphDialogSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.MutedCourseLightColor
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.glass.ui.courseGlassTintAlpha
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.platformBlurRenderEffect
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Keep the same continuous rounded outline at every progress, including the settled endpoints.
 * CornerBasedShape also supplies density-aware radii to the downsampled liquid lens shader.
 */
internal class CourseEditorMorphCornerShape(
    private val radiusX: Float,
    private val radiusY: Float,
    private val taper: Float = 0f,
    private val sourceDensity: Float = 1f,
    private val radiusProvider: (() -> Float)? = null,
    private val taperProvider: (() -> Float)? = null,
    topStart: CornerSize = radiusProvider?.let { DeferredGlassCornerSize(sourceDensity, it) }
        ?: CornerSize((minOf(radiusX, radiusY) / sourceDensity).dp),
    topEnd: CornerSize = topStart,
    bottomEnd: CornerSize = topStart,
    bottomStart: CornerSize = topStart
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart), UniformMaterialCornerShape {
    override fun uniformMaterialCornerRadiusPx(
        size: androidx.compose.ui.geometry.Size,
        density: Density
    ): Float? {
        val currentTaper = taperProvider?.invoke() ?: taper
        if (abs(currentTaper) >= 0.001f) return null
        val radius = topStart.toPx(size, density)
        if (
            radius != topEnd.toPx(size, density) ||
            radius != bottomStart.toPx(size, density) ||
            radius != bottomEnd.toPx(size, density)
        ) {
            return null
        }
        return radius
    }
    private var cachedSize = androidx.compose.ui.geometry.Size.Unspecified
    private var cachedTopStart = Float.NaN
    private var cachedTaper = Float.NaN
    private var cachedLayoutDirection: LayoutDirection? = null
    private var cachedOutline: Outline? = null
    private val scratchMatrix = Matrix()

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection
    ): Outline {
        val currentTaper = taperProvider?.invoke() ?: taper
        val effectiveTaper = if (abs(currentTaper) < 0.001f) 0f else currentTaper
        cachedOutline?.let { outline ->
            if (cachedSize == size && cachedTopStart == topStart &&
                cachedTaper == effectiveTaper && cachedLayoutDirection == layoutDirection
            ) {
                return outline
            }
        }
        val base = RoundedRectangle(topStart.dp)
            .createOutline(size, layoutDirection, Density(1f))
        val result = if (effectiveTaper == 0f) {
            base
        } else {
            val path = Path().apply { addOutline(base) }.asAndroidPath()
            if (size.width > 0f && size.height > 0f) {
                scratchMatrix.setValues(courseEditorTaperTransform(size.width, size.height, effectiveTaper))
                path.transform(scratchMatrix)
            }
            Outline.Generic(path.asComposePath())
        }
        cachedSize = size
        cachedTopStart = topStart
        cachedTaper = effectiveTaper
        cachedLayoutDirection = layoutDirection
        cachedOutline = result
        return result
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize
    ): CornerBasedShape = CourseEditorMorphCornerShape(
        radiusX = radiusX,
        radiusY = radiusY,
        taper = taper,
        sourceDensity = sourceDensity,
        radiusProvider = radiusProvider,
        taperProvider = taperProvider,
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart
    )
}

internal fun Modifier.courseEditorContentTaper(taperProvider: () -> Float): Modifier = drawWithCache {
    val taper = taperProvider()
    val transform = if (taper == 0f) null else Matrix().apply {
        setValues(courseEditorTaperTransform(size.width, size.height, taper))
    }
    onDrawWithContent {
        if (transform == null) {
            drawContent()
        } else {
            // Apply the shell's projection to existing draw layers, without remeasuring fields
            // or allocating another full-form snapshot/offscreen texture.
            val canvas = drawContext.canvas.nativeCanvas
            val saveCount = canvas.save()
            try {
                canvas.concat(transform)
                drawContent()
            } finally {
                canvas.restoreToCount(saveCount)
            }
        }
    }
}

@Composable
internal fun CourseEditorFormLayer(
    targetRect: Rect,
    cornerProvider: () -> androidx.compose.ui.unit.Dp,
    textColor: Color,
    formData: CourseEditorFormData,
    course: CourseEntity,
    copyDraft: CourseEntity?,
    newCourseDraft: CourseEntity?,
    contextMessage: String?,
    backdrop: Backdrop?,
    onDismissRequest: () -> Unit,
    onDismissHandlerChange: ((() -> Unit)?) -> Unit,
    onSave: (List<CourseEntity>, List<CourseEntity>) -> Unit,
    onDelete: (List<CourseEntity>) -> Unit,
    modifier: Modifier = Modifier,
    liveFrame: (() -> LiquidMorphFrame)? = null,
    interactive: Boolean = true,
    pageSync: CourseEditorPageSync? = null,
    onContentLaidOut: () -> Unit = {}
) {
    if (targetRect.width <= 1f || targetRect.height <= 1f) {
        return
    }
    val density = LocalDensity.current
    var pagerPresentation by remember(formData, course) {
        mutableStateOf<CourseEditorPagerPresentation?>(null)
    }
    val formStagger = remember { Animatable(if (liveFrame != null) 1f else 0f) }
    var contentLaidOut by remember { mutableStateOf(false) }
    LaunchedEffect(contentLaidOut) {
        if (contentLaidOut && liveFrame == null) {
            withFrameNanos { }
            formStagger.animateTo(
                1f,
                tween(CourseEditorMotion.FormRevealDurationMillis, easing = LinearEasing)
            )
        }
    }
    // Top-to-bottom order, with overlapping, independently eased upward entrances.
    val courseEditorFormRowEntrance: (Int) -> Float = { rowIndex ->
        CourseEditorMotion.formRowEntrance(rowIndex, formStagger.value)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (interactive) Modifier else Modifier.clearAndSetSemantics { })
            .graphicsLayer {
                shape = RoundedRectangle(cornerProvider())
                clip = true
            }
    ) {
        Box(
            modifier = Modifier
                // The layout is now created at its final size, outside all shell motion.
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .requiredSize(
                    width = with(density) { targetRect.width.toDp() },
                    height = with(density) { targetRect.height.toDp() }
                )
                .onSizeChanged {
                    if (it.width > 0 && it.height > 0) {
                        if (!contentLaidOut) trace("SleepDown Editor.formFirstLayout") { contentLaidOut = true }
                        onContentLaidOut()
                    }
                }
                .graphicsLayer {
                    liveFrame?.invoke()?.let { frame ->
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = frame.rect.width / targetRect.width
                        scaleY = frame.rect.height / targetRect.height
                        alpha = frame.content.destinationContentAlpha
                        // Synced with Glow mode: fade/scale directly with ModulateAlpha instead of
                        // allocating a full-screen Offscreen RenderEffect blur layer during flight.
                        renderEffect = null
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                },
            contentAlignment = Alignment.TopStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                run {
                    CompositionLocalProvider(
                        LocalContentColor provides textColor,
                        LocalCourseEditorHeaderBlurEnabled provides interactive
                    ) {
                        NormalizedCourseEditorScreen(
                            formData = formData,
                            initialCourse = course.takeIf { copyDraft == null && newCourseDraft == null },
                            copyDraft = copyDraft,
                            newCourseDraft = newCourseDraft,
                            contextMessage = contextMessage,
                            pageSync = pageSync,
                            onCancel = onDismissRequest,
                            onDismissHandlerChange = onDismissHandlerChange,
                            onSave = {},
                            onSaveCourses = { onSave(emptyList(), it) },
                            onSaveGroup = onSave,
                            onDelete = {},
                            onDeleteGroup = onDelete,
                            backdrop = backdrop,
                            renderPagerIndicator = false,
                            rowEntrance = courseEditorFormRowEntrance,
                            onPagerPresentationChange = { presentation ->
                                if (pagerPresentation != presentation) {
                                    pagerPresentation = presentation
                                }
                            }
                        )
                    }
                }
            }

            pagerPresentation?.takeIf { it.visible && it.pageCount > 1 }?.let { presentation ->
                ProjectPagerIndicator(
                    pagerState = presentation.pagerState,
                    pageCount = presentation.pageCount,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(20f)
                        .graphicsLayer { alpha = formStagger.value }
                        .padding(bottom = 10.dp),
                    backdrop = backdrop
                )
            }
        }
    }
}

@Composable
internal fun CourseEditorAnimatedContainer(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    course: CourseEntity,
    muted: Boolean,
    expandedOutlineLight: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    progressProvider: () -> Float,
    alpha: Float,
    surfaceAlpha: () -> Float,
    surfaceBackdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    morphAllocation: GlassMorphAllocation? = null,
    content: @Composable () -> Unit
) {
    if (!com.xiaomanjun.sleepdownschedule.core.ui.designsystem.usesNativeMaterialMotion()) {
        val base = if (muted) MutedCourseLightColor else courseCardBaseColor(config, course)
        val tintAlpha = courseGlassTintAlpha(config.cardAlpha, LocalGlassQuality.current, config.hasAnyWallpaper())
        MorphDialogSurface(
            surfaceColor = base.copy(alpha = tintAlpha), shape = shape,
            modifier = modifier.graphicsLayer { this.alpha = alpha },
            surfaceBackdrop = surfaceBackdrop,
            surfaceAlpha = surfaceAlpha,
            bottomLitTint = true,
            // Keep a plain local blur through motion and Open, on the existing crossfaded scene.
            backdrop = backdrop,
            blurRadius = config.courseCardBlur.coerceIn(20f, 30f).dp * LocalGlassQuality.current
        ) {
            CompositionLocalProvider(
                com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground provides glassForegroundColor(config)
            ) { content() }
        }
        return
    }
    val finalDialogBlur = 22f
    val currentProgress = rememberUpdatedState(progressProvider)
    val density = LocalDensity.current
    val nativeCardMaterial = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardRenderer.current != null &&
        com.xiaomanjun.sleepdownschedule.core.performance.effectiveAppMaterialPolicy().denseMaterials
    val courseBlurPx = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardMode.current?.blurRadiusPx
    val nativeEditorBlur by remember(courseBlurPx, density) {
        derivedStateOf {
            with(density) {
                // Match the lifted card through the handoff, then hold the expanded form at 22 dp.
                // Four blur values bound the number of GPU kernels needed on a cold opening.
                val blend = (courseEditorSmoothStep(0.62f, 1f, currentProgress.value.invoke()) * 3f)
                    .roundToInt() / 3f
                courseEditorInterpolate(courseBlurPx?.toDp()?.value ?: finalDialogBlur, finalDialogBlur,
                    blend).dp
            }
        }
    }
    val editorSampleScale by remember(expandedOutlineLight) {
        derivedStateOf { if (expandedOutlineLight && currentProgress.value.invoke() <= 0.12f) 1f else 0.5f }
    }
    val editorBlur by remember(config.courseCardBlur) {
        derivedStateOf {
            courseEditorInterpolate(config.courseCardBlur, finalDialogBlur,
                quantizeHomeProgressiveBackdropBlurProgress(
                    courseEditorSmoothStep(0.62f, 1f, currentProgress.value.invoke())
                ))
        }
    }
    val flatEditorOpacity by remember(config.courseCardBlur, config.courseCardGlassEnabled) {
        derivedStateOf {
            courseEditorInterpolate(
                com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectivePolicy.opacity(
                    config.courseCardBlur, com.xiaomanjun.sleepdownschedule.model.courseCardBlurMaximum(config.courseCardGlassEnabled)),
                com.xiaomanjun.sleepdownschedule.glass.FlatControlOpacity,
                courseEditorSmoothStep(0.12f, 0.62f, currentProgress.value.invoke())
            )
        }
    }
    val envelopeClip = if (morphAllocation == null) Modifier else Modifier.drawWithCache {
        val bounds = morphAllocation.localBounds()
        val outline = Path().apply {
            addOutline(shape.createOutline(bounds.size, layoutDirection, this@drawWithCache))
            translate(bounds.topLeft)
        }
        onDrawWithContent { clipPath(outline) { this@onDrawWithContent.drawContent() } }
    }
    // The backdrop and form already clip to the live shell. Only the fixed envelope needs a
    // parent-space clip because it may be larger than either child's visible bounds.
    Box(modifier = modifier.then(if (alpha == 1f) Modifier else Modifier.graphicsLayer { this.alpha = alpha })
        .then(envelopeClip)) {
    CourseGlassCard(
        backdrop = backdrop,
        config = config,
        course = course,
        muted = muted,
        flatOpacityOverride = if (nativeCardMaterial) null else flatEditorOpacity,
        expandedOutlineLight = expandedOutlineLight,
        followTouch = false,
        nativeEdgeEffects = false,
        modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = surfaceAlpha() }.drawWithContent {
            trace("SleepDown Editor.drawMaterial") { drawContent() }
        }.glassBackdropProducer(surfaceBackdrop),
        shape = shape,
        blurOverride = if (nativeCardMaterial) null else editorBlur,
        nativeBlurRadius = if (nativeCardMaterial) nativeEditorBlur else null,
        editorSampleScale = editorSampleScale,
        morphAllocation = morphAllocation
    ) { }
    // Export only the native shell. The scrolling body is combined later, without recording
    // its own fixed-header consumer into the same producer.
    Box(Modifier.fillMaxSize()) { content() }
    }
}

@Composable
internal fun CourseEditorSourceContent(
    course: CourseEntity,
    config: ScheduleConfigEntity,
    sourceIsWide: Boolean,
    adaptiveMetrics: HomeAdaptiveMetrics,
    adjustmentLabel: String?,
    dayAppearance: CourseEditorDayAppearance?,
    weekAppearance: CourseEditorWeekAppearance?,
    foreground: GraphicsLayer?,
    muted: Boolean,
    sourceCorner: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    if (foreground != null) {
        Box(modifier.drawBehind { drawLayer(foreground) })
        return
    }
    // Shortcuts, detached rows and copy landings have no matching live card.
    Box(modifier) {
        val badgeInset = if (adjustmentLabel != null) com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeContentInset(
            with(LocalDensity.current) { courseAdjustmentBadgeHeight() }, sourceCorner
        ) else 0.dp
        if (sourceIsWide) {
            DayCourseCardContent(
                course = course,
                periods = dayAppearance?.periods.orEmpty(),
                showTime = dayAppearance?.showTime ?: false,
                showWeeks = dayAppearance?.showWeeks ?: false,
                config = config,
                tabletFontScale = dayAppearance?.tabletFontScale ?: if (adaptiveMetrics.isTabletLandscape) 1.10f else 1f,
                muted = muted,
                adjustmentLabel = adjustmentLabel
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = badgeInset)) {
                WeekCourseCardTextContent(
                    course, config, weekAppearance?.layoutWidth ?: maxWidth,
                    weekAppearance?.textHeight ?: maxHeight, weekAppearance?.columnWidth ?: maxWidth, muted
                )
            }
        }
    }
}
