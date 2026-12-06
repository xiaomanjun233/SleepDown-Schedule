package com.xiaomanjun.sleepdownschedule.core.ui.settings

import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.GlassSourceDemand
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalCenteredDialogRenderInRootScaffold
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import com.kyant.shapes.RoundedRectangle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.shadow.ShadowContext
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.zIndex
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.icons.CouiIcons
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.withTransformCompensation
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownColors
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.ListPopupVisualStyle
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.overlay.OverlayCascadingListPopup
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.popup.OverlayDropdownPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Business model only; Miuix owns popup layout, input and cascading motion. */
@Immutable
internal data class SleepDownLiquidMenuItem(
    val key: String,
    val text: String,
    val iconRes: Int? = null,
    val summary: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val accent: Boolean = false,
    val children: List<SleepDownLiquidMenuItem> = emptyList(),
    val onClick: () -> Unit = {}
)

private class UpwardDropdownPositionProvider(
    horizontalSafeInset: Dp,
    private val overlapAnchor: Boolean = false,
    private val morphHorizontalInset: Int = 0,
    private val morphVerticalInset: Int = 0
) : PopupPositionProvider {
    private val margins = PaddingValues(horizontal = horizontalSafeInset, vertical = 8.dp)

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowBounds: IntRect,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
        popupMargin: IntRect,
        alignment: PopupPositionProvider.Align
    ): IntOffset {
        val endAligned = when (alignment) {
            PopupPositionProvider.Align.End,
            PopupPositionProvider.Align.TopEnd,
            PopupPositionProvider.Align.BottomEnd -> layoutDirection == LayoutDirection.Ltr

            else -> layoutDirection == LayoutDirection.Rtl
        }
        val preferredX = if (endAligned) {
            anchorBounds.right - popupContentSize.width - popupMargin.right + morphHorizontalInset
        } else {
            anchorBounds.left + popupMargin.left - morphHorizontalInset
        }
        val minX = windowBounds.left
        val maxX = (windowBounds.right - popupContentSize.width - popupMargin.right)
            .coerceAtLeast(minX)
        val minY = windowBounds.top + popupMargin.top
        val maxY = (windowBounds.bottom - popupContentSize.height - popupMargin.bottom)
            .coerceAtLeast(minY)
        return IntOffset(
            x = preferredX.coerceIn(minX, maxX),
            y = (if (overlapAnchor) anchorBounds.bottom - popupContentSize.height + morphVerticalInset
                else anchorBounds.top - popupContentSize.height - popupMargin.top)
                .coerceIn(minY, maxY)
        )
    }

    override fun getMargins(): PaddingValues = margins
}

@Composable
private fun rememberTransformCompensatedBackdrop(backdrop: Backdrop): Backdrop =
    if (backdrop is LayerBackdrop) {
        remember(backdrop) { backdrop.withTransformCompensation() }
            .also { GlassSourceDemand.link(it, backdrop) }
    } else backdrop

@Composable
private fun Modifier.miuixCascadingPopupSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    blurRadius: Dp,
    touchMotion: CouiTouchMotion? = null,
): Modifier {
    val dark = appUsesDarkTheme(config)
    val glowBlurDisabled = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesGlowMaterials &&
        !com.itos.coui.theme.LocalCouiMaterialEnabled.current
    if (glowBlurDisabled) {
        return background(if (dark) Color(0xFF262628) else Color(0xFFF5F5F7))
    }
    if (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance) {
        // The popup host owns its rounded outline and border on every Android version.
        return background(com.xiaomanjun.sleepdownschedule.glass.flatControlColor(dark).copy(alpha = 0.90f))
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || backdrop == null) {
        return background(if (dark) Color(0xFF242424) else Color.White)
    }
    val effectiveBlur = blurRadius.coerceAtMost(24.dp)
    // Keep the lens gentle: an overlarge lens/refraction band refracts content against the
    // rounded popup corners and reads as torn glass lines at the bottom corners.
    val lensHeight = 12.dp
    val lensAmount = 24.dp
    // Match the Home menu's translucent material while keeping light popups crisp on white cards.
    val surfaceAlpha = if (dark) 0.40f else 0.36f
    val surfaceColor = if (dark) Color(0xFF050505) else Color(0xFFF6F8FC)
    val material = GlassMaterialSpec.popup(effectiveBlur).copy(
        lensHeight = lensHeight,
        lensAmount = lensAmount,
        surfaceAlpha = surfaceAlpha,
        borderAlpha = 0f,
        highlightAlpha = 0f,
        shadowAlpha = 0f,
        innerShadowAlpha = 0f,
        depthEffect = false,
        useVibrancy = true
    )
    val descriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "MiuixCascadingPopup",
        domain = GlassBackdropDomain.DialogBridge,
        materialRole = GlassMaterialRole.Popup
    )
    val sampleBackdrop = rememberTransformCompensatedBackdrop(backdrop)
    return sleepDownGlassSurface(
        backdrop = sampleBackdrop,
        descriptor = descriptor,
        material = material,
        // Backdrop's lens shader requires a CornerBasedShape. A zero-radius rounded rect is
        // pixel-identical to RectangleShape while satisfying that runtime contract; Miuix still
        // owns the animated primary/secondary clip paths outside this material layer.
        shape = { RoundedRectangle(0.dp) },
        effectFrame = GlassEffectFrame(
            blur = effectiveBlur,
            lensHeight = lensHeight,
            lensAmount = lensAmount,
            useVibrancy = true,
            chromaticAberration = false,
            highlight = null,
            shadowAlpha = null,
            innerShadow = null,
            depthEffect = false
        ),
        // Keep the Nexio/Miuix effect order and let the surface tint stay light enough for the
        // stronger lens to remain visible through both primary and cascading popup layers.
        effectInputKey = material,
        effectsOverride = remember(effectiveBlur, lensHeight, lensAmount) { {
            vibrancy()
            blur(effectiveBlur.toPx())
            lens(
                lensHeight.toPx(),
                lensAmount.toPx(),
                depthEffect = false,
                chromaticAberration = false
            )
        } },
        onDrawBehind = if (touchMotion != null) {
            {
                // Subscribe the glass sample layer to ancestor graphicsLayer touch deformation.
                touchMotion.scaleX.value
                touchMotion.scaleY.value
                touchMotion.translationX.value
                touchMotion.translationY.value
            }
        } else null,
        onDrawSurface = {
            drawRect(surfaceColor.copy(alpha = surfaceAlpha))
        }
    )
}

@Composable
private fun rememberMiuixListPopupStyle(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    cornerRadius: Dp = 25.dp,
    expanded: Boolean = true,
): ListPopupVisualStyle {
    val dark = appUsesDarkTheme(config)
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance
    val touchEnabled = !superPerformance && expanded
    val touchMotion = rememberCouiTouchMotion(touchEnabled)
    val touchTransform = if (superPerformance) Modifier else Modifier.graphicsLayer {
        scaleX = touchMotion.scaleX.value
        scaleY = touchMotion.scaleY.value
        translationX = touchMotion.translationX.value
        translationY = touchMotion.translationY.value
        transformOrigin = TransformOrigin.Center
    }
    val touchInput = if (superPerformance) Modifier else Modifier.couiTouchMotion(touchMotion, touchEnabled)
    var surfaceCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    val (spotlightInput, drawSpotlight) = rememberCouiSpotlight(
        interactive = !superPerformance,
        preset = SpotlightPreset.TranslucentLarge1,
        dark = dark,
        intensity = if (dark) 0.22f else 0.85f,
        blendMode = if (dark) BlendMode.Plus else BlendMode.Overlay,
        diffuse = CouiMenuDefaults.spotlightDiffuse,
        inputTarget = { _, _ -> surfaceCoordinates },
    )
    val rim = remember(dark) {
        if (dark) {
            BorderStroke(1.dp, Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.38f),
                0.07f to Color.White.copy(alpha = 0.10f),
                0.18f to Color.Transparent,
                0.82f to Color.Transparent,
                0.93f to Color.White.copy(alpha = 0.10f),
                1f to Color.White.copy(alpha = 0.38f)
            ))
        } else {
            // Subtle cool-neutral contour so light glass popups clearly separate from white cards.
            BorderStroke(1.dp, Brush.verticalGradient(
                0f to Color(0x180E1726),
                0.18f to Color(0x120E1726),
                0.82f to Color(0x140E1726),
                1f to Color(0x1E0E1726)
            ))
        }
    }
    val lightShadowAlpha = animateFloatAsState(
        targetValue = if (!dark && expanded) 1f else 0f,
        animationSpec = tween(durationMillis = if (expanded) 180 else 90),
        label = "popup-light-soft-shadow"
    )
    // Draw a two-layer exterior soft drop shadow clipped with ClipOp.Difference so light popups
    // lift comfortably off pure white surfaces without muddying the translucent glass interior.
    val lightSoftShadow = if (!dark) {
        val shadowShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
        remember(shadowShape, lightShadowAlpha) {
            val ambientShadow = Shadow(
                radius = 28.dp,
                color = Color(0xFF0E1726).copy(alpha = 0.15f),
                offset = DpOffset(0.dp, 8.dp),
            )
            val contactShadow = Shadow(
                radius = 8.dp,
                color = Color(0xFF0E1726).copy(alpha = 0.08f),
                offset = DpOffset(0.dp, 2.dp),
            )
            Modifier.drawWithCache {
                val context = ShadowContext()
                val ambientPainter = context.createDropShadowPainter(shadowShape, ambientShadow)
                val contactPainter = context.createDropShadowPainter(shadowShape, contactShadow)
                val outline = Path().apply {
                    addOutline(shadowShape.createOutline(size, layoutDirection, this@drawWithCache))
                }
                onDrawBehind {
                    val a = lightShadowAlpha.value
                    if (a > 0.005f) {
                        clipPath(outline, ClipOp.Difference) {
                            with(ambientPainter) { draw(size, alpha = a) }
                            with(contactPainter) { draw(size, alpha = a) }
                        }
                    }
                }
            }
        }
    } else Modifier
    return ListPopupVisualStyle(
    // Independent size/origin tracks follow Nexio's current popup motion. Sampling remains
    // in the stationary canvas, with our own material and neutral interaction feedback.
    surfaceModifier = Modifier.miuixCascadingPopupSurface(
        backdrop = backdrop,
        config = config,
        blurRadius = 10.dp,
        touchMotion = touchMotion.takeUnless { superPerformance },
    )
        .onGloballyPositioned { surfaceCoordinates = it }
        .drawWithContent {
            drawSpotlight?.invoke(this)
            drawContent()
        },
    backgroundColor = Color.Transparent,
    cornerRadius = cornerRadius,
    itemTextStyle = MiuixTheme.textStyles.main.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    itemVerticalPadding = 7.dp,
    itemMinHeight = 40.dp,
    border = if (superPerformance)
        BorderStroke(1.dp, com.xiaomanjun.sleepdownschedule.glass.flatControlBorder(dark)) else rim,
    morphAnimation = true,
    slideSelection = true,
    dimBackground = false,
    holdAnchor = true,
    // Light mode uses the exterior ClipOp.Difference soft drop shadow above so HWUI's elevation
    // shadow never darkens the translucent glass interior.
    shadowElevation = if (dark) 16.dp else 0.dp,
    ambientShadowColor = Color.Black.copy(alpha = if (dark) 0.125f else 0f),
    spotShadowColor = Color.Black.copy(alpha = if (dark) 0.125f else 0f),
    interactionModifier = touchTransform.then(lightSoftShadow).then(touchInput).then(spotlightInput),
    suspendedInteractionModifier = touchTransform.then(lightSoftShadow),
    expandHintIcon = CouiIcons.Popup,
    expandHintIconSize = DpSize(14.dp, 24.dp),
    expandHintIconColor = Color(if (dark) 0x4DFFFFFF else 0x42000000),
    )
}

@Composable
private fun rememberSleepDownPopupRowColors(contentColor: Color? = null): DropdownColors {
    val defaults = DropdownDefaults.dropdownColors()
    val indicatorColor = MiuixTheme.colorScheme.onSurfaceVariantActions
    return remember(defaults, contentColor, indicatorColor) {
        defaults.copy(
            contentColor = contentColor ?: defaults.contentColor,
            summaryColor = contentColor?.copy(alpha = 0.62f) ?: defaults.summaryColor,
            containerColor = Color.Transparent,
            selectedContentColor = contentColor ?: defaults.selectedContentColor,
            selectedSummaryColor = contentColor?.copy(alpha = 0.72f)
                ?: defaults.selectedSummaryColor,
            selectedContainerColor = Color.Transparent,
            selectedIndicatorColor = indicatorColor
        )
    }
}

/** 挂在触发值所在 Row 内，让原 Miuix Morph 取得实际控件的窗口坐标。 */
@Composable
internal fun SettingsMiuixDropdownPopup(
    items: List<String>, selectedIndex: Int, show: Boolean,
    backdrop: Backdrop?, config: ScheduleConfigEntity, maxHeight: Dp,
    onDismiss: () -> Unit, onDismissFinished: () -> Unit, onSelected: (Int) -> Unit,
    collapseContent: @Composable () -> Unit,
) {
    val entry = DropdownEntry(items.mapIndexed { index, label ->
        DropdownItem(text = label, selected = index == selectedIndex, onClick = { onSelected(index) })
    })
    OverlayDropdownPopup(entry = entry, show = show,
        onDismiss = onDismiss, onDismissFinished = onDismissFinished,
        maxHeight = maxHeight,
        dropdownColors = rememberSleepDownPopupRowColors(sleepDownPanelForegroundColor(config)),
        renderInRootScaffold = false, excludeFromBackdropCapture = true,
        popupVisualStyle = rememberMiuixListPopupStyle(LocalSettingsPopupBackdrop.current ?: backdrop, config, expanded = show),
        revealLimitHeight = if (items.size > 2) 112.dp else 0.dp,
        collapseContent = collapseContent)
}

@Composable
internal fun SleepDownLiquidDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    summary: String? = null,
    selectedBadgeText: String? = null,
    insideMargin: PaddingValues = settingsPreferencePadding(),
    maxHeight: Dp = 318.dp,
    compactTextStyle: TextStyle? = null,
    @Suppress("UNUSED_PARAMETER") expanded: Boolean? = null,
    enabled: Boolean = true,
    showAnchorPressFeedback: Boolean = true,
    onExpandedChange: (Boolean) -> Unit = {},
    onSelectedIndexChange: (Int) -> Unit
) {
    if (LocalCouiSettingsEnabled.current) {
        CouiSettingsDropdownPreference(items, selectedIndex, title, modifier, summary, selectedBadgeText,
            insideMargin, maxHeight, enabled, backdrop, config, onExpandedChange, onSelectedIndexChange)
        return
    }
    // The dropdown host is rendered by the root Miuix host as a sibling after the page's
    // underlay producer, so it may sample the complete Scaffold underlay (TopBar, large title,
    // content and low-level overlays) instead of only the flat background passed by the caller.
    val completeUnderlayBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    val renderInRootScaffold = LocalCenteredDialogRenderInRootScaffold.current
    var popupExpanded by remember { mutableStateOf(false) }
    val popupVisualStyle = rememberMiuixListPopupStyle(
        backdrop = completeUnderlayBackdrop,
        config = config,
        expanded = popupExpanded,
    ).copy(holdAnchor = showAnchorPressFeedback).let { style ->
        if (compactTextStyle == null) style else style.copy(
            itemTextStyle = compactTextStyle,
            itemVerticalPadding = 6.dp,
            itemMinHeight = 44.dp
        )
    }
    val popupRowColors = rememberSleepDownPopupRowColors(sleepDownPanelForegroundColor(config))
    val preferenceContent: @Composable () -> Unit = { OverlayDropdownPreference(
        items = items,
        selectedIndex = selectedIndex,
        title = if (selectedBadgeText == null && compactTextStyle == null) title else "",
        modifier = modifier,
        summary = summary,
        startAction = if (selectedBadgeText != null || compactTextStyle != null) {
            {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val colors = BasicComponentDefaults.titleColor()
                    MiuixText(
                        text = title,
                        style = compactTextStyle ?: MiuixTheme.textStyles.main,
                        fontSize = compactTextStyle?.fontSize ?: MiuixTheme.textStyles.headline1.fontSize,
                        fontWeight = if (compactTextStyle == null) FontWeight.Medium
                            else compactTextStyle.fontWeight,
                        color = if (enabled) colors.color else colors.disabledColor
                    )
                    selectedBadgeText?.let { PreferenceBadge(it) }
                }
            }
        } else null,
        insideMargin = insideMargin,
        maxHeight = maxHeight,
        enabled = enabled,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = true,
        popupVisualStyle = popupVisualStyle,
        dropdownColors = popupRowColors,
        onExpandedChange = {
            popupExpanded = it
            onExpandedChange(it)
        },
        onSelectedIndexChange = onSelectedIndexChange
    ) }
    if (compactTextStyle == null) {
        preferenceContent()
    } else {
        MiuixTheme(textStyles = MiuixTheme.textStyles.copy(
            main = compactTextStyle,
            body2 = compactTextStyle
        )) { preferenceContent() }
    }
}

private fun SleepDownLiquidMenuItem.asMiuixDropdownItem(iconColor: Color): DropdownItem = DropdownItem(
    text = text,
    enabled = enabled,
    selected = selected || accent,
    onClick = onClick,
    icon = iconRes?.let { resourceId ->
        { modifier ->
            Icon(
                painter = painterResource(resourceId),
                contentDescription = null,
                tint = iconColor,
                modifier = modifier.size(20.dp)
            )
        }
    },
    summary = summary,
    children = children.takeIf { it.isNotEmpty() }?.map { it.asMiuixDropdownItem(iconColor) }
)

@Composable
internal fun SleepDownLiquidCascadingPopup(
    show: Boolean,
    @Suppress("UNUSED_PARAMETER") anchorBounds: Rect,
    items: List<SleepDownLiquidMenuItem>,
    onDismissRequest: () -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    panelMinWidth: Dp = 168.dp,
    menuMaxHeight: Dp? = null,
    horizontalSafeInset: Dp = 0.dp,
    contentColor: Color? = null,
    collapseOnSelection: Boolean = true,
    morphFromAnchor: Boolean = false,
    collapseContent: (@Composable () -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.End,
    morphHorizontalInset: Dp = 7.dp,
    itemTextStyle: TextStyle? = null
) {
    val completeUnderlayBackdrop = LocalSettingsPopupBackdrop.current ?: backdrop
    val renderInRootScaffold = LocalCenteredDialogRenderInRootScaffold.current
    val primaryPopupBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "miuix-cascade-primary"
    )
    val secondaryUnderlayBackdrop: Backdrop = if (completeUnderlayBackdrop != null) {
        rememberGlassCombinedBackdrop(
            rememberTransformCompensatedBackdrop(completeUnderlayBackdrop),
            rememberTransformCompensatedBackdrop(primaryPopupBackdrop),
        )
    } else {
        rememberTransformCompensatedBackdrop(primaryPopupBackdrop)
    }
    val popupContentColor = contentColor ?: sleepDownPanelForegroundColor(config)
    val entry = remember(items, popupContentColor) {
        DropdownEntry(items.map { it.asMiuixDropdownItem(popupContentColor) })
    }
    val basePrimaryVisualStyle = rememberMiuixListPopupStyle(
        backdrop = completeUnderlayBackdrop,
        config = config,
        cornerRadius = 25.dp,
        expanded = show,
    )
    val popupVisualStyle = basePrimaryVisualStyle.copy(
        itemTextStyle = itemTextStyle ?: basePrimaryVisualStyle.itemTextStyle,
        // Capture the complete parent (including labels) for the child glass. The settings
        // morph renderer draws its material and labels as siblings inside this container.
        interactionModifier = Modifier
            .glassBackdropProducer(primaryPopupBackdrop)
            .then(basePrimaryVisualStyle.interactionModifier),
        suspendedInteractionModifier = Modifier
            .glassBackdropProducer(primaryPopupBackdrop)
            .then(basePrimaryVisualStyle.suspendedInteractionModifier)
    )
    val secondaryPopupVisualStyle = rememberMiuixListPopupStyle(
        backdrop = secondaryUnderlayBackdrop,
        config = config,
        cornerRadius = 25.dp,
        expanded = show,
    ).let { style -> style.copy(itemTextStyle = itemTextStyle ?: style.itemTextStyle) }
    val popupRowColors = rememberSleepDownPopupRowColors(
        contentColor ?: sleepDownPanelForegroundColor(config)
    )
    val density = LocalDensity.current
    val popupPositionProvider = remember(horizontalSafeInset, morphFromAnchor, morphHorizontalInset, density) {
        UpwardDropdownPositionProvider(horizontalSafeInset, overlapAnchor = morphFromAnchor,
            morphHorizontalInset = if (morphFromAnchor) with(density) { morphHorizontalInset.roundToPx() } else 0,
            morphVerticalInset = if (morphFromAnchor) with(density) { 5.dp.roundToPx() } else 0)
    }
    OverlayCascadingListPopup(
        show = show,
        entries = listOf(entry),
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        popupPositionProvider = popupPositionProvider,
        alignment = alignment,
        enableWindowDim = false,
        minWidth = panelMinWidth,
        maxHeight = menuMaxHeight,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = true,
        visualStyle = popupVisualStyle,
        secondaryVisualStyle = secondaryPopupVisualStyle,
        dropdownColors = popupRowColors,
        // Miuix renders the animated entry in the root scaffold, but the composer/field can still
        // be a later sibling during the first reveal frame. Keep the popup entry above that input
        // layer for the entire enter/exit handoff.
        popupModifier = Modifier.zIndex(1000f),
        collapseOnSelection = collapseOnSelection,
        morphFromAnchor = morphFromAnchor,
        collapseContent = collapseContent
    )
}
