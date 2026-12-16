package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.liquidButtonVisualTransform
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.effects.blur
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialControls
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.platformMotionBlurRenderEffect
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.transition.legacy.detailMotionBlurRadiusDp
import com.xiaomanjun.sleepdownschedule.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground

@Composable
internal fun EduSchoolDockViewport(content: @Composable (Dp) -> Unit) {
    val insets = com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets()
    Box(Modifier.fillMaxSize().then(insets.viewportModifier)) {
        content(insets.bottom)
    }
}

private val EduSearchVerticalOverscan = 18.dp
private val EduSearchHorizontalOverscan = 16.dp
internal val EduSearchDockBottomPadding = 12.dp
internal val EduSearchDockHeight = com.itos.coui.search.CouiSearchBarDefaults.height
private val LightEduSearchDockShadow = com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidSearchStyle.shadow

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
        // Blur the rows beneath the floating field, as the ColorOS notification shade does.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = navigationInset - bottomInset)
                .fillMaxWidth()
                .height(104.dp + navigationInset)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = entranceProgress.value.coerceIn(0f, 1f)
                }
                .progressiveBackdropBlur(
                    backdrop = backdrop,
                    tintColor = dockTint,
                    blurRadius = 12.dp,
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val foreground = sleepDownPanelForegroundColor(config)
    val lightSearchGlass = !appUsesDarkTheme(config)
    var focused by remember { mutableStateOf(false) }
    val fieldInteractionScope = rememberCoroutineScope()
    val fieldInteractiveHighlight = remember(fieldInteractionScope) {
        InteractiveHighlight(animationScope = fieldInteractionScope)
    }
    var editableValue by remember {
        mutableStateOf(TextFieldValue(value, selection = TextRange(value.length)))
    }
    LaunchedEffect(value) {
        if (editableValue.text != value) {
            editableValue = TextFieldValue(value, selection = TextRange(value.length))
        }
    }
    LaunchedEffect(focused) {
        if (focused) {
            editableValue = editableValue.copy(
                selection = TextRange(editableValue.text.length)
            )
        }
    }
    val density = LocalDensity.current
    // The IME inset remains the only trigger. Keep the eased transition fast enough to follow the
    // keyboard, while still letting the cancel/search capsule finish separating after the lift.
    val keyboardSplitTarget = keyboardLift > 20.dp
    val splitTransition = updateTransition(
        targetState = keyboardSplitTarget,
        label = "edu-search-split"
    )
    val splitProgress by splitTransition.animateFloat(
        transitionSpec = {
                if (targetState) {
                    tween(
                    durationMillis = 400,
                    easing = CubicBezierEasing(0.20f, 0.82f, 0.18f, 1.0f)
                )
            } else {
                tween(
                    durationMillis = 300,
                    easing = CubicBezierEasing(0.32f, 0.0f, 0.18f, 1.0f)
                )
            }
        },
        label = "edu-search-split-progress"
    ) { opened -> if (opened) 1f else 0f }
    val splitMotionBlurModifier = if (splitProgress > 0.001f && splitProgress < 0.999f) {
        Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            renderEffect = platformMotionBlurRenderEffect(
                detailMotionBlurRadiusDp(splitProgress) * density.density
            )
        }
    } else {
        // A zero-radius RenderEffect still keeps an offscreen texture alive on some devices and
        // exposes its rectangular allocation boundary. Stable open/closed states stay layer-free.
        Modifier
    }
    val searchStyle = com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidSearchStyle
    val searchBlurRadius = searchStyle.blur
    val searchLensHeight = searchStyle.lensHeight
    val searchLensAmount = searchStyle.lensAmount
    val searchButtonHeight = searchStyle.height
    val searchSurfaceColor = searchStyle.surface(appUsesDarkTheme(config))
    val closeSearch: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    BackHandler(enabled = focused) { closeSearch() }
    val field: @Composable () -> Unit = {
        BasicTextField(
            value = editableValue,
            onValueChange = { next ->
                editableValue = next
                if (next.text != value) onValueChange(next.text)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = foreground),
            cursorBrush = SolidColor(ComposeColor(0xFF9E9E9E)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { closeSearch() }),
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = CouiIcons.Outlined.Search,
                        contentDescription = null,
                        tint = foreground.copy(alpha = 0.58f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (editableValue.text.isBlank()) {
                            Text(
                                "搜索学校或教务工具…",
                                color = foreground.copy(alpha = 0.50f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { clip = false }
    ) {
        val horizontalInset = 16.dp
        val pressExpansion = 1.5.dp
        val pressTranslationAllowance = 2.5.dp
        val maxPressOverscan = (horizontalInset - 1.dp).coerceAtLeast(0.dp)
        val showAction = focused || splitProgress > 0.001f
        val actionWidth = 82.dp * splitProgress
        val actionGap = 8.dp * splitProgress
        val visualDockWidth = if (isLargeScreen) {
            (maxWidth * 0.5f).coerceAtLeast(260.dp)
        } else {
            (maxWidth - horizontalInset * 2f).coerceAtLeast(120.dp)
        }
        val fieldWidth = (visualDockWidth - actionWidth - actionGap).coerceAtLeast(120.dp)
        // LiquidButton's press value is a vertical expansion, so a wide capsule grows farther
        // horizontally than 1.5dp. Reserve that real scale range plus the pointer translation.
        val pressScaleFactor = pressExpansion.value / 44f
        val fieldPressOverscan = (
            fieldWidth * pressScaleFactor + pressTranslationAllowance
        ).coerceAtMost(maxPressOverscan)
        val actionPressOverscan = (
            actionWidth * pressScaleFactor + pressTranslationAllowance
        ).coerceAtMost(maxPressOverscan)
        val fieldRenderOverscan = maxOf(fieldPressOverscan, EduSearchHorizontalOverscan)
        val actionRenderOverscan = maxOf(actionPressOverscan, EduSearchHorizontalOverscan)
        val fieldSlotWidth = fieldWidth + fieldRenderOverscan * 2f
        val actionSlotWidth = if (showAction) {
            actionWidth + actionRenderOverscan * 2f
        } else {
            0.dp
        }
        val renderEnvelopeHeight = searchButtonHeight + EduSearchVerticalOverscan * 2f
        val entranceTranslation = 52.dp * (1f - entranceProgress.coerceIn(0f, 1f))
        // The visible 44dp capsule keeps the established bottom position. The additional envelope
        // extends equally above and below it without participating in page/card measurement.
        val renderEnvelopeBottomOffset =
            (bottomOffset - EduSearchVerticalOverscan).coerceAtLeast(0.dp)
        val actionLabel = if (value.isBlank()) "取消" else "搜索"
        // 大屏下整个底部 dock 居中，action slot 相对居中后的 field slot 定位。
        val dockStart = if (isLargeScreen) (maxWidth - visualDockWidth) / 2 else horizontalInset
        val actionSlotOffsetX = dockStart + fieldWidth + actionGap - actionRenderOverscan
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(fieldSlotWidth)
                    .height(renderEnvelopeHeight)
                    .offset(
                        x = dockStart - fieldRenderOverscan,
                        y = -renderEnvelopeBottomOffset + entranceTranslation
                    )
                    .graphicsLayer {
                        alpha = entranceProgress.coerceIn(0f, 1f)
                        clip = false
                    }
                    // RenderEffect necessarily allocates an offscreen texture. Applying it to the
                    // oversized slot instead of the 44dp LiquidButton keeps the real glass shadow,
                    // refraction and press expansion inside that texture rather than clipping them.
                    .then(splitMotionBlurModifier),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(fieldWidth)
                        .height(searchButtonHeight)
                ) {
                    if (backdrop != null) {
                        // The glass shell and editable foreground are siblings. Compose's blinking
                        // caret can now redraw without invalidating the backdrop consumer beneath it.
                        LiquidButton(
                            onClick = {},
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxSize(),
                            height = searchButtonHeight,
                            contentPadding = PaddingValues(0.dp),
                            blurRadius = searchBlurRadius,
                            lensHeight = searchLensHeight,
                            lensAmount = searchLensAmount,
                            chromaticAberration = false,
                            surfaceColor = searchSurfaceColor,
                            // Light mode keeps the soft depth shadow; dark mode relies on the dock
                            // tint alone so it does not gain a heavy black perimeter.
                            shadowEnabled = lightSearchGlass,
                            shadowStyle = LightEduSearchDockShadow,
                            highlightEnabled = true,
                            isInteractive = true,
                            clickTargetEnabled = false,
                            clipToBounds = false,
                            pressExpansion = pressExpansion,
                            sharedInteractiveHighlight = fieldInteractiveHighlight
                        ) {}
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(Capsule())
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidButtonVisualTransform(
                                interactiveHighlight = fieldInteractiveHighlight,
                                pressExpansion = pressExpansion
                            )
                            .then(fieldInteractiveHighlight.gestureModifier)
                            .padding(horizontal = 15.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        field()
                    }
                }
            }
            if (showAction) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(actionSlotWidth)
                    .height(renderEnvelopeHeight)
                    .offset(
                            x = actionSlotOffsetX,
                            y = -renderEnvelopeBottomOffset + entranceTranslation
                        )
                        .graphicsLayer {
                            alpha = entranceProgress.coerceIn(0f, 1f)
                            clip = false
                        }
                        .then(splitMotionBlurModifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (backdrop != null) {
                        LiquidButton(
                            onClick = closeSearch,
                            backdrop = backdrop,
                            modifier = Modifier
                                .width(actionWidth)
                                .graphicsLayer { alpha = splitProgress },
                            height = searchButtonHeight,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            blurRadius = searchBlurRadius,
                            lensHeight = searchLensHeight,
                            lensAmount = searchLensAmount,
                            chromaticAberration = false,
                            surfaceColor = searchSurfaceColor,
                            shadowEnabled = lightSearchGlass,
                            shadowStyle = LightEduSearchDockShadow,
                            highlightEnabled = true,
                            clipToBounds = false,
                            pressExpansion = pressExpansion
                        ) {
                            Text(
                                actionLabel,
                                color = foreground,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .width(actionWidth)
                                .height(searchButtonHeight)
                                .graphicsLayer { alpha = splitProgress }
                                .clip(Capsule())
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(onClick = closeSearch),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(actionLabel, color = foreground, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
