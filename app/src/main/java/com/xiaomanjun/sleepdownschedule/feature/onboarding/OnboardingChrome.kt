package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.CouiButton
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.button.CouiCapsuleButton
import com.itos.coui.dialog.couiDialogMaterialBackground
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.shape.CouiShape
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton
import kotlin.math.abs
import kotlinx.coroutines.flow.first

internal enum class OnboardingStep {
    Welcome,
    Language,
    Agreement,
    Features,
    StyleSetup,
    PreferencesSetup,
    ServiceSetup,
    AiSetup,
    PermissionSetup,
    ImportSetup,
    ImportContent,
    Ready,
}

internal object OnboardingTokens {
    val PageBackground = Color(0xFFF2F3F5)
    val BottomBarSurface = Color(0xFFF3F2F1)
    val CardSurface = Color.White
    val PrimaryText = Color(0xFF171719)
    val SecondaryText = Color(0x8F000000)
    val DividerColor = Color(0x14000000)
    val ProgressTrack = Color(0xFFE1E0E0)
    val AccentBlue = Color(0xFF3399FF)
    val CardShape = CouiShape(24.dp, 2.5f)
    val FeatureCardShape = CouiShape(24.dp, 2.5f)

    /** ColorOS BootReg `TransitionConstants.TRANSITION_ANIM_INTERPOLATOR` (`PathInterpolator(0.3, 0, 0.1, 1)`). */
    val TransitionEasing = CubicBezierEasing(0.30f, 0f, 0.10f, 1f)
    const val ContentAnimMillis = 340
    const val TitleFadeMillis = 200
    const val TitleFadeDelayMillis = 120
    const val ContentStartScale = 0.94f
}

internal data class OnboardingButtonSpec(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

internal val LocalOnboardingBottomBarHeightPx = compositionLocalOf { 0 }

@Composable
internal fun OnboardingStepScaffold(
    step: OnboardingStep,
    title: String,
    progressFraction: Float,
    reducedMotion: Boolean,
    topBarBackdrop: CouiBackdrop?,
    primaryButton: OnboardingButtonSpec,
    secondaryButton: OnboardingButtonSpec? = null,
    onBack: (() -> Unit)? = null,
    manageWindowInsets: Boolean = true,
    onStepSettled: ((OnboardingStep) -> Unit)? = null,
    content: @Composable (OnboardingStep, (Float) -> Unit) -> Unit,
) {
    val contentDuration = if (reducedMotion) 0 else OnboardingTokens.ContentAnimMillis
    val stepTransition = updateTransition(step, label = "onboarding-step-content")
    if (onStepSettled != null) {
        val reportSettled by rememberUpdatedState(onStepSettled)
        LaunchedEffect(stepTransition, step) {
            snapshotFlow { stepTransition.currentState == step && !stepTransition.isRunning }.first { it }
            reportSettled(step)
        }
    }
    val headerCollapseByStep = remember { mutableStateMapOf<OnboardingStep, Float>() }
    val activeCollapse = (headerCollapseByStep[step] ?: 0f).coerceIn(0f, 1f)
    val compactTitleAlpha = ((activeCollapse - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val window = if (manageWindowInsets) LocalActivity.current?.window else null
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarBackdrop = rememberCouiBackdrop(
        parent = topBarBackdrop,
        diagnosticName = "onboarding-bottom-bar",
    )

    DisposableEffect(window) {
        val originalSoftInputMode = window?.attributes?.softInputMode
        if (window != null && originalSoftInputMode != null) {
            // Keep the bottom bar stationary while scrolled content accounts cleanly for IME overlap.
            window.setSoftInputMode(
                (originalSoftInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
            )
        }
        onDispose {
            if (window != null && originalSoftInputMode != null) {
                window.setSoftInputMode(originalSoftInputMode)
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Content scrolls naturally underneath both floating top bar and blurred dialog-material bottom bar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (topBarBackdrop != null) Modifier.couiBackdrop(bottomBarBackdrop) else Modifier)
                .clipToBounds(),
        ) {
            CompositionLocalProvider(LocalOnboardingBottomBarHeightPx provides bottomBarHeightPx) {
                stepTransition.AnimatedContent(
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = slideInHorizontally(
                        animationSpec = tween(contentDuration, easing = OnboardingTokens.TransitionEasing),
                        initialOffsetX = { width -> if (forward) width / 2 else -width / 2 },
                    ) + scaleIn(
                        animationSpec = tween(contentDuration, easing = OnboardingTokens.TransitionEasing),
                        initialScale = OnboardingTokens.ContentStartScale,
                    ) + fadeIn(
                        animationSpec = tween((contentDuration * 0.72f).toInt(), delayMillis = contentDuration / 6),
                    )
                    val exit = slideOutHorizontally(
                        animationSpec = tween(contentDuration, easing = OnboardingTokens.TransitionEasing),
                        targetOffsetX = { width -> if (forward) -width / 3 else width / 3 },
                    ) + scaleOut(
                        animationSpec = tween(contentDuration, easing = OnboardingTokens.TransitionEasing),
                        targetScale = OnboardingTokens.ContentStartScale,
                    ) + fadeOut(
                        animationSpec = tween((contentDuration * 0.55f).toInt()),
                    )
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
            ) { currentStep ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    ) {
                        content(currentStep) { fraction ->
                            headerCollapseByStep[currentStep] = fraction
                        }
                    }
                }
            }
            }
        }

            // Soft progressive top veil appears as content scrolls behind the floating navigation bar
            if (activeCollapse > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusBarTop + CouiPageDefaults.toolbarHeight + 16.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to OnboardingTokens.PageBackground.copy(alpha = 0.94f * activeCollapse),
                                0.72f to OnboardingTokens.PageBackground.copy(alpha = 0.80f * activeCollapse),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }

            // Floating top bar (52.dp): COUI TopAppBarButton ONLY for Back; plain minimal text for Skip; compact title on scroll
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .height(CouiPageDefaults.toolbarHeight)
                    .padding(horizontal = 12.dp),
            ) {
                if (onBack != null) {
                    OnboardingBackButton(
                        topBarBackdrop = topBarBackdrop,
                        onClick = onBack,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                }
                if (compactTitleAlpha > 0.01f) {
                    BasicText(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = rememberCouiTextStyle(CouiTextKind.TopBar).copy(
                            color = CouiTheme.colorSchemeFor(false).onSurface,
                        ),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 64.dp)
                            .graphicsLayer { alpha = compactTitleAlpha },
                    )
                }
            }

        // Bottom 2.dp ColorOS progress bar (`progress_bar_view.xml`) + dialog-material Kawase blurred capsule bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { bottomBarHeightPx = it.height },
        ) {
            OnboardingProgressTrack(
                fraction = progressFraction,
                reducedMotion = reducedMotion,
                modifier = Modifier.fillMaxWidth(),
            )

            // Bottom capsule navigation bar with steady equal-width buttons (no AnimatedVisibility width jitter)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .couiDialogMaterialBackground(
                        backdrop = if (topBarBackdrop != null) bottomBarBackdrop else null,
                        dark = false,
                        fallbackColor = OnboardingTokens.BottomBarSurface.copy(alpha = 0.96f),
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (secondaryButton != null) {
                        CouiButton(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            text = secondaryButton.label,
                            dark = false,
                            enabled = secondaryButton.enabled,
                            style = CouiButtonStyle.Secondary,
                            colors = CouiButtonDefaults.secondaryColors(dark = false).copy(
                                surface = Color.White,
                                content = OnboardingTokens.PrimaryText.copy(alpha = 0.90f),
                            ),
                            onClick = secondaryButton.onClick,
                        )
                    }
                    CouiButton(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        text = primaryButton.label,
                        dark = false,
                        enabled = primaryButton.enabled,
                        style = CouiButtonStyle.Primary,
                        colors = CouiButtonDefaults.primaryColors(OnboardingTokens.AccentBlue),
                        onClick = primaryButton.onClick,
                    )
                }
            }
        }
    }
}

@Composable
internal fun onboardingCouiPageColors() =
    CouiPageDefaults.themeColors(dark = false).copy(card = Color.White)

/**
 * Standard COUI switch list row matching `SettingsToggleRow`:
 * single row-level `toggleable(Role.Switch)` + `couiButtonFeedback` + `CouiHapticFeedback.Switch`,
 * while `Switch` keeps drag-toggle support (`onCheckedChange = null, onDragCheckedChange = onCheckedChange`).
 */
@Composable
internal fun OnboardingCouiSwitchItem(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    val pageColors = onboardingCouiPageColors()
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    CouiItem(
        modifier = modifier
            .fillMaxWidth()
            .couiButtonFeedback(dark = false, interactionSource = interaction, enabled = enabled, list = true)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
            ) { target ->
                view.performCouiHapticFeedback(CouiHapticFeedback.Switch)
                onCheckedChange(target)
            },
        icon = icon,
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = if (enabled) pageColors.title else pageColors.disabled,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = if (enabled) pageColors.summary else pageColors.disabled,
            )
        },
        trailing = {
            Switch(
                modifier = Modifier.padding(start = 16.dp),
                checked = checked,
                onCheckedChange = null,
                onDragCheckedChange = onCheckedChange,
                enabled = enabled,
                dark = false,
                interactionSource = interaction,
                colors = CouiSwitchDefaults.colors(OnboardingTokens.AccentBlue, dark = false),
            )
        },
        onClick = null,
        enabled = enabled,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}

/**
 * Scrollable ColorOS onboarding header (62.dp flat vector icon + 24.sp title) that travels naturally
 * with page scrolling and softly scales/fades out as it approaches the floating top bar.
 */
@Composable
internal fun OnboardingStepHeader(
    step: OnboardingStep,
    title: String,
    reducedMotion: Boolean,
    collapseFraction: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp)
            .graphicsLayer {
                val p = collapseFraction().coerceIn(0f, 1f)
                alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
                val s = 1f - 0.10f * p
                scaleX = s
                scaleY = s
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnboardingStepHeroIcon(
            step = step,
            reducedMotion = reducedMotion,
            modifier = Modifier.size(62.dp),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = title,
            style = TextStyle(
                color = OnboardingTokens.PrimaryText,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .semantics { heading() },
        )
    }
}

/**
 * Standard COUI scrollable onboarding step container:
 * - Uses `couiVerticalScroll` so both long and short pages have authentic COUI spring bounce overscroll.
 * - Places `OnboardingStepHeader` inside the scroll flow so the top icon and title move smoothly with user drags.
 * - Reports header collapse progress so the floating top bar can gently veil & show its compact COUI title.
 */
@Composable
internal fun OnboardingScrollableStepPage(
    step: OnboardingStep,
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 88.dp.toPx() }
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val reportHeaderCollapse by rememberUpdatedState(onHeaderCollapseChanged)

    LaunchedEffect(scrollState, collapseThresholdPx) {
        snapshotFlow {
            if (collapseThresholdPx <= 0f) 0f else (scrollState.value / collapseThresholdPx).coerceIn(0f, 1f)
        }.collect { reportHeaderCollapse(it) }
    }

    val bottomBarHeightDp = with(density) { LocalOnboardingBottomBarHeightPx.current.toDp() }
    val imeBottomDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val innerBottomPadding = 24.dp + (bottomBarHeightDp - imeBottomDp).coerceAtLeast(0.dp)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = imeBottomDp)
            .couiVerticalScroll(scrollState)
            .padding(top = statusBarTop + CouiPageDefaults.toolbarHeight, bottom = innerBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnboardingStepHeader(
            step = step,
            title = title,
            reducedMotion = reducedMotion,
            collapseFraction = {
                if (collapseThresholdPx <= 0f) 0f else (scrollState.value / collapseThresholdPx).coerceIn(0f, 1f)
            },
        )
        content()
    }
}

/**
 * Properly invoked COUI-Kit floating `TopAppBarButton` on API 34+ (using `CouiTopAppBarButtonDefaults.style`,
 * `systemMaterial`, `shadow`, and the sibling `CouiBackdrop`), with a clean COUI fallback on older APIs.
 */
@Composable
private fun OnboardingBackButton(
    topBarBackdrop: CouiBackdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val scheme = CouiTheme.colorSchemeFor(false)
    if (Build.VERSION.SDK_INT >= 34 && topBarBackdrop != null) {
        val density = LocalDensity.current.density
        val contour = LocalCouiContourGlowEnabled.current
        val style = CouiTopAppBarButtonDefaults.style(dark = false).copy(
            contentColor = scheme.onSurface,
            textStyle = rememberCouiTextStyle(CouiTextKind.TopBar),
            cursorColor = scheme.accent,
            material = { CouiTopAppBarButtonDefaults.systemMaterial(dark = false, capsule = it) },
            shadow = { CouiTopAppBarButtonDefaults.shadow(dark = false, capsule = it, density = density, contour = contour) },
        )
        TopAppBarButton(
            modifier = modifier,
            onClick = onClick,
            style = style,
            backdrop = topBarBackdrop,
        ) {
            Icon(
                imageVector = CouiIcons.Back,
                contentDescription = strings.getString(R.string.guide_back),
                tint = scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        return
    }
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        CouiCapsuleButton(
            modifier = Modifier.size(40.dp),
            onClick = onClick,
            dark = false,
            style = CouiButtonStyle.Secondary,
            colors = CouiButtonDefaults.secondaryColors(dark = false).copy(
                surface = Color.White,
                content = scheme.onSurface,
            ),
            height = 40.dp,
            contentPadding = PaddingValues(0.dp),
        ) {
            Icon(
                imageVector = CouiIcons.Back,
                contentDescription = strings.getString(R.string.guide_back),
                tint = scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun OnboardingProgressTrack(
    fraction: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) tween(0) else tween(
            durationMillis = OnboardingTokens.ContentAnimMillis,
            easing = OnboardingTokens.TransitionEasing,
        ),
        label = "onboarding-progress",
    )
    Canvas(modifier = modifier.height(2.dp)) {
        drawRect(OnboardingTokens.ProgressTrack)
        val fillWidth = (size.width * animatedFraction).coerceAtLeast(if (animatedFraction > 0f) 4.dp.toPx() else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                color = OnboardingTokens.AccentBlue,
                topLeft = Offset.Zero,
                size = Size(fillWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f),
            )
        }
    }
}

/**
 * Flat, frameless ColorOS-style 60.dp hero icons (no outer box, frame, halo, or glossy bevel):
 * - Agreement: Flat solid ColorOS blue Privacy Shield with crisp white checkmark
 * - Features: Flat 4-point star with two clean companion sparkles
 * - StyleSetup: Flat two-tone overlapping rounded layers
 */
@Composable
private fun OnboardingStepHeroIcon(
    step: OnboardingStep,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = step,
        modifier = modifier,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (scaleIn(
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.72f,
                ) + fadeIn(tween(240))) togetherWith (scaleOut(
                    animationSpec = tween(160),
                    targetScale = 1.10f,
                ) + fadeOut(tween(150)))
            }
        },
        label = "onboarding-hero-icon",
    ) { current ->
        val couiHeroIcon = when (current) {
            OnboardingStep.Language -> ImageVector.vectorResource(R.drawable.ic_onboarding_language)
            OnboardingStep.ServiceSetup -> CouiIcons.Filled.Bell
            OnboardingStep.AiSetup -> CouiIcons.Filled.AI
            OnboardingStep.PermissionSetup -> CouiIcons.Filled.Lock
            OnboardingStep.ImportContent -> ImageVector.vectorResource(R.drawable.ic_onboarding_import_content)
            else -> null
        }
        if (couiHeroIcon != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = couiHeroIcon,
                    contentDescription = null,
                    tint = if (current == OnboardingStep.Language) Color.Unspecified else OnboardingTokens.AccentBlue,
                    modifier = Modifier.size(48.dp),
                )
            }
            return@AnimatedContent
        }
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension
            val cx = size.width / 2f
            val cy = size.height / 2f

            when (current) {
                OnboardingStep.Agreement -> {
                    // Flat frameless ColorOS Privacy Shield
                    val shieldTop = cy - s * 0.39f
                    val shieldBottom = cy + s * 0.41f
                    val halfW = s * 0.33f
                    val shoulderY = cy - s * 0.27f
                    val waistY = cy + s * 0.06f
                    val shieldPath = Path().apply {
                        moveTo(cx, shieldTop)
                        cubicTo(cx + halfW * 0.42f, shieldTop + s * 0.04f, cx + halfW * 0.86f, shoulderY - s * 0.03f, cx + halfW, shoulderY)
                        lineTo(cx + halfW, waistY)
                        cubicTo(cx + halfW, cy + s * 0.25f, cx + halfW * 0.54f, cy + s * 0.35f, cx, shieldBottom)
                        cubicTo(cx - halfW * 0.54f, cy + s * 0.35f, cx - halfW, cy + s * 0.25f, cx - halfW, waistY)
                        lineTo(cx - halfW, shoulderY)
                        cubicTo(cx - halfW * 0.86f, shoulderY - s * 0.03f, cx - halfW * 0.42f, shieldTop + s * 0.04f, cx, shieldTop)
                        close()
                    }
                    drawPath(path = shieldPath, color = OnboardingTokens.AccentBlue)
                    val checkPath = Path().apply {
                        moveTo(cx - s * 0.135f, cy + s * 0.005f)
                        lineTo(cx - s * 0.03f, cy + s * 0.11f)
                        lineTo(cx + s * 0.155f, cy - s * 0.09f)
                    }
                    drawPath(
                        path = checkPath,
                        color = Color.White,
                        style = Stroke(width = s * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                OnboardingStep.Features -> {
                    // Flat frameless 4-point star + companion mini-sparkles
                    drawFourPointSparkle(
                        center = Offset(cx - s * 0.06f, cy + s * 0.03f),
                        outer = s * 0.33f,
                        inner = s * 0.10f,
                        color = OnboardingTokens.AccentBlue,
                    )
                    drawFourPointSparkle(
                        center = Offset(cx + s * 0.24f, cy - s * 0.21f),
                        outer = s * 0.13f,
                        inner = s * 0.04f,
                        color = Color(0xFF7C4DFF),
                    )
                    drawFourPointSparkle(
                        center = Offset(cx + s * 0.23f, cy + s * 0.22f),
                        outer = s * 0.085f,
                        inner = s * 0.028f,
                        color = Color(0xFFFF8A3D),
                    )
                }

                OnboardingStep.StyleSetup -> {
                    // Flat frameless two-tone overlapping layers
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue.copy(alpha = 0.24f),
                        topLeft = Offset(cx - s * 0.34f, cy - s * 0.28f),
                        size = Size(s * 0.46f, s * 0.50f),
                        cornerRadius = CornerRadius(s * 0.13f),
                    )
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue,
                        topLeft = Offset(cx - s * 0.12f, cy - s * 0.16f),
                        size = Size(s * 0.46f, s * 0.50f),
                        cornerRadius = CornerRadius(s * 0.13f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.90f),
                        topLeft = Offset(cx - s * 0.02f, cy - s * 0.01f),
                        size = Size(s * 0.26f, s * 0.055f),
                        cornerRadius = CornerRadius(s * 0.028f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.52f),
                        topLeft = Offset(cx - s * 0.02f, cy + s * 0.10f),
                        size = Size(s * 0.17f, s * 0.048f),
                        cornerRadius = CornerRadius(s * 0.024f),
                    )
                }

                OnboardingStep.PreferencesSetup -> {
                    // Flat frameless 2x2 rounded grid (icon & layout preferences)
                    val tile = s * 0.28f
                    val gap = s * 0.08f
                    val startX = cx - tile - gap / 2f
                    val startY = cy - tile - gap / 2f
                    val r = CornerRadius(s * 0.09f)
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue,
                        topLeft = Offset(startX, startY),
                        size = Size(tile, tile),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue.copy(alpha = 0.32f),
                        topLeft = Offset(startX + tile + gap, startY),
                        size = Size(tile, tile),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue.copy(alpha = 0.32f),
                        topLeft = Offset(startX, startY + tile + gap),
                        size = Size(tile, tile),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue,
                        topLeft = Offset(startX + tile + gap, startY + tile + gap),
                        size = Size(tile, tile),
                        cornerRadius = r,
                    )
                }

                OnboardingStep.ServiceSetup,
                OnboardingStep.AiSetup,
                OnboardingStep.PermissionSetup,
                OnboardingStep.ImportContent, -> Unit

                OnboardingStep.ImportSetup -> {
                    // Flat frameless calendar schedule card + bottom-right import arrow badge
                    drawRoundRect(
                        color = OnboardingTokens.AccentBlue,
                        topLeft = Offset(cx - s * 0.34f, cy - s * 0.30f),
                        size = Size(s * 0.64f, s * 0.62f),
                        cornerRadius = CornerRadius(s * 0.14f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.28f),
                        topLeft = Offset(cx - s * 0.25f, cy - s * 0.18f),
                        size = Size(s * 0.46f, s * 0.08f),
                        cornerRadius = CornerRadius(s * 0.04f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.88f),
                        topLeft = Offset(cx - s * 0.25f, cy - s * 0.02f),
                        size = Size(s * 0.20f, s * 0.22f),
                        cornerRadius = CornerRadius(s * 0.05f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.56f),
                        topLeft = Offset(cx + s * 0.01f, cy - s * 0.02f),
                        size = Size(s * 0.20f, s * 0.12f),
                        cornerRadius = CornerRadius(s * 0.05f),
                    )
                    val badgeCenter = Offset(cx + s * 0.21f, cy + s * 0.21f)
                    val badgeR = s * 0.18f
                    drawCircle(color = Color.White, radius = badgeR + s * 0.03f, center = badgeCenter)
                    drawCircle(color = Color(0xFF7C4DFF), radius = badgeR, center = badgeCenter)
                    val plusArm = s * 0.085f
                    drawLine(
                        color = Color.White,
                        start = Offset(badgeCenter.x - plusArm, badgeCenter.y),
                        end = Offset(badgeCenter.x + plusArm, badgeCenter.y),
                        strokeWidth = s * 0.052f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(badgeCenter.x, badgeCenter.y - plusArm),
                        end = Offset(badgeCenter.x, badgeCenter.y + plusArm),
                        strokeWidth = s * 0.052f,
                        cap = StrokeCap.Round,
                    )
                }

                OnboardingStep.Welcome, OnboardingStep.Language, OnboardingStep.Ready -> Unit
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFourPointSparkle(
    center: Offset,
    outer: Float,
    inner: Float,
    color: Color,
) {
    val path = Path().apply {
        moveTo(center.x, center.y - outer)
        quadraticTo(center.x + inner * 0.45f, center.y - inner * 0.45f, center.x + outer, center.y)
        quadraticTo(center.x + inner * 0.45f, center.y + inner * 0.45f, center.x, center.y + outer)
        quadraticTo(center.x - inner * 0.45f, center.y + inner * 0.45f, center.x - outer, center.y)
        quadraticTo(center.x - inner * 0.45f, center.y - inner * 0.45f, center.x, center.y - outer)
        close()
    }
    drawPath(path, color = color)
}

@Composable
internal fun ColorOsPagerIndicator(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
    dotSize: Dp = 6.dp,
    activeWidth: Dp = 18.dp,
    spacing: Dp = 6.dp,
    activeColor: Color = OnboardingTokens.AccentBlue,
    inactiveColor: Color = Color(0x2E000000),
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val current = pagerState.currentPage
        val fraction = pagerState.currentPageOffsetFraction
        for (index in 0 until pageCount) {
            val distance = abs((current + fraction) - index).coerceIn(0f, 1f)
            val progress = 1f - distance
            val width by animateDpAsState(
                targetValue = dotSize + (activeWidth - dotSize) * progress,
                animationSpec = tween(120),
                label = "indicator-width-$index",
            )
            val color by animateColorAsState(
                targetValue = lerp(inactiveColor, activeColor, progress),
                animationSpec = tween(120),
                label = "indicator-color-$index",
            )
            Box(
                Modifier
                    .size(width = width, height = dotSize)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
