package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.os.Build
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.button.rememberCouiCapsuleMaterial
import com.itos.coui.dialog.CouiLoadingIndicator
import com.itos.coui.shape.CouiShape
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberMotionBlur
import com.xiaomanjun.sleepdownschedule.feature.home.HomeHeaderText
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glow.couiIlluminatedCapsuleMaterial
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.retainBackdropSources
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import java.text.BreakIterator
import kotlin.math.roundToInt

internal const val WelcomeFirstLineMillis = WelcomePanelSettleMillis + 80f
internal const val WelcomeSecondLineMillis = WelcomeFirstLineMillis + 445f
internal const val WelcomeContinueMillis = WelcomeSecondLineMillis + 485f
internal const val OnboardingEntranceStartMillis = 0f
internal const val OnboardingMorphStartMillis = 0f
internal const val OnboardingMorphDurationMillis = 1_340f
internal const val OnboardingMorphEndMillis = OnboardingMorphStartMillis + OnboardingMorphDurationMillis
private const val LineRevealMillis = 440f

internal val WelcomeContinueColors = CouiButtonDefaults.secondaryColors(dark = false, material = true)
    .copy(surface = Color.White.copy(alpha = 0.47f))

private val WelcomeTextEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private val WelcomeClockSaver = Saver<Animatable<Float, AnimationVector1D>, Float>(
    save = { it.value },
    restore = { Animatable(it) },
)

internal enum class OnboardingOpeningMessage(@androidx.annotation.StringRes val text: Int) {
    Greeting(R.string.guide_hello),
    Preparing(R.string.guide_optimizing),
    StillPreparing(R.string.guide_still_preparing),
}

@Composable
internal fun OnboardingOpeningStage(
    opening: Boolean,
    message: OnboardingOpeningMessage,
    continueBlocked: Boolean,
    reducedMotion: Boolean,
    elapsedMillis: () -> Float,
    sharedBackdrop: LayerBackdrop?,
    onIconCenterPositioned: (Offset) -> Unit = {},
    onBackgroundRipple: (Offset) -> Unit = {},
    onAdvanceToSteps: () -> Unit,
) {
    val strings = LocalContext.current.resources
    val showContent by remember(elapsedMillis) {
        derivedStateOf { elapsedMillis() >= OnboardingEntranceStartMillis }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(reducedMotion, opening, continueBlocked) {
                if (continueBlocked) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                } else if (!reducedMotion && !opening) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                        val up = waitForUpOrCancellation(PointerEventPass.Final)
                        if (up != null && !up.isConsumed) onBackgroundRipple(up.position)
                    }
                }
            },
    ) {
        if (showContent) {
            // Read elapsedMillis strictly inside graphicsLayer/Canvas draw blocks so the 120Hz clock
            // never triggers Compose recomposition across the hero reveal.
            val auraBrush = remember {
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.85f),
                    0.38f to Color(0xFF93C5FD).copy(alpha = 0.48f),
                    0.68f to Color(0xFFE9D5FF).copy(alpha = 0.24f),
                    1f to Color.Transparent,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(0.32f))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BasicText(
                        text = strings.getString(R.string.onboarding_welcome_headline),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            // Surfaces just ahead of the primary wave crest so the liquid swell & wake visibly refract it.
                            val badgeReveal = if (reducedMotion) 1f else WelcomeTextEasing.transform(
                                segment(elapsedMillis(), 200f, 620f),
                            )
                            alpha = badgeReveal
                            val s = lerp(0.94f, 1f, badgeReveal)
                            scaleX = s
                            scaleY = s
                            translationY = lerp(10.dp.toPx(), 0f, badgeReveal)
                        },
                        style = TextStyle(
                            color = OnboardingTokens.PrimaryText.copy(alpha = 0.72f),
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                    val context = LocalContext.current
                    val appIconRes = remember(context) { currentIconResId(context, darkTheme = false) }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                onIconCenterPositioned(
                                    Offset(pos.x + coords.size.width * 0.5f, pos.y + coords.size.height * 0.5f),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(124.dp)) {
                            val t = elapsedMillis()
                            val iconAuraAlpha = if (reducedMotion) 0f else (
                                smoothSegment(t, 45f, 220f) *
                                    (1f - smoothSegment(t, 760f, 1_760f))
                                )
                            if (iconAuraAlpha <= 0.01f) return@Canvas
                            val iconReveal = WelcomeTextEasing.transform(segment(t, 110f, 520f))
                            val s = lerp(0.58f, 1.18f, iconReveal)
                            scale(scaleX = s, scaleY = s) {
                                drawCircle(
                                    brush = auraBrush,
                                    alpha = iconAuraAlpha,
                                )
                            }
                        }
                        Image(
                            painter = painterResource(appIconRes),
                            contentDescription = null,
                            modifier = Modifier
                                .size(68.dp)
                                .graphicsLayer {
                                    // Emerges out of pure black right as the water ripple launches outward.
                                    val iconReveal = if (reducedMotion) 1f else WelcomeTextEasing.transform(
                                        segment(elapsedMillis(), 110f, 520f),
                                    )
                                    alpha = iconReveal
                                    val s = lerp(0.78f, 1f, iconReveal)
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CouiShape(17.dp, 2f)),
                        )
                    }
                    BasicText(
                        text = strings.getString(R.string.app_product_name),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            // Materializes right as the primary crest & wake roll across the headline.
                            val titleReveal = if (reducedMotion) 1f else WelcomeTextEasing.transform(
                                segment(elapsedMillis(), 260f, 720f),
                            )
                            alpha = titleReveal
                            val s = lerp(0.93f, 1f, titleReveal)
                            scaleX = s
                            scaleY = s
                            translationY = lerp(12.dp.toPx(), 0f, titleReveal)
                        },
                        style = TextStyle(
                            color = OnboardingTokens.PrimaryText,
                            fontSize = 31.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = (-0.5).sp,
                        ),
                    )
                }

                Spacer(Modifier.weight(0.46f))

                OnboardingOpeningStatusText(
                    message = message,
                    elapsedMillis = { (elapsedMillis() - 540f).coerceAtLeast(0f) },
                    reducedMotion = reducedMotion,
                )
                Spacer(Modifier.height(26.dp))

                Box(
                    modifier = Modifier
                        .padding(bottom = 52.dp)
                        .height(74.dp)
                        .graphicsLayer {
                            // Enters gracefully as the slower tail wave washes across the bottom area.
                            val ctaReveal = if (reducedMotion) 1f else WelcomeTextEasing.transform(
                                segment(elapsedMillis(), 800f, 1_340f),
                            )
                            alpha = ctaReveal
                            val s = lerp(0.94f, 1f, ctaReveal)
                            scaleX = s
                            scaleY = s
                            translationY = lerp(12.dp.toPx(), 0f, ctaReveal)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val lightMaterial = if (sharedBackdrop != null && Build.VERSION.SDK_INT >= 31) {
                        retainBackdropSources(sharedBackdrop)
                        couiIlluminatedCapsuleMaterial(sharedBackdrop, CouiButtonDefaults.shape)
                    } else Modifier
                    WelcomeNextArrowButton(
                        backgroundModifier = lightMaterial,
                        enabled = !opening && !continueBlocked,
                        reducedMotion = reducedMotion,
                        onClick = { if (!opening && !continueBlocked) onAdvanceToSteps() },
                    )
                }
            }
        }
    }
}

/**
 * Legacy single-page version update welcome ("SleepDown课程表 / 已焕然一新" -> "继续").
 * Kept strictly separated from first-launch ColorOS 17 onboarding.
 */
@Composable
internal fun ClassicVersionWelcomeStage(
    opening: Boolean,
    reducedMotion: Boolean,
    onLightBackground: (Boolean) -> Unit,
    onContinue: (View?) -> Unit,
    onPrepareHome: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val name = stringResource(R.string.app_product_name)
    val headline = stringResource(R.string.version_welcome_headline)
    val continueText = stringResource(R.string.version_welcome_continue)
    val endMillis = WelcomeContinueMillis + 600f
    val clock = rememberSaveable(saver = WelcomeClockSaver) {
        Animatable(if (reducedMotion) endMillis else 0f)
    }
    val elapsedMillis = remember(clock) { { clock.value } }

    LaunchedEffect(lifecycle, clock, endMillis, reducedMotion, opening) {
        if (opening) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val remaining = (endMillis - clock.value).roundToInt()
            if (remaining > 0) {
                if (reducedMotion) clock.snapTo(endMillis)
                else clock.animateTo(endMillis, tween(remaining, easing = LinearEasing))
            }
        }
    }

    val showTitle by remember(clock) { derivedStateOf { clock.value >= WelcomeFirstLineMillis } }
    val showContinue by remember(clock) { derivedStateOf { clock.value >= WelcomeContinueMillis } }
    val lightVisible by remember(clock) { derivedStateOf { clock.value >= WelcomePanelSettleMillis } }
    val latestPrepareHome by rememberUpdatedState(onPrepareHome)
    LaunchedEffect(lightVisible) { if (lightVisible) latestPrepareHome() }
    val lightNavigation by remember(clock) { derivedStateOf { clock.value >= WelcomeWhiteFrameMillis } }
    LaunchedEffect(lightNavigation) { onLightBackground(lightNavigation) }

    var lightPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycle, lightVisible, reducedMotion, opening) {
        if (!lightVisible || reducedMotion || opening) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = withFrameNanos { it }
            while (true) {
                withFrameNanos { time ->
                    val deltaNanos = (time - previous).coerceAtLeast(0L)
                    lightPhase = (lightPhase + deltaNanos / (WelcomeLightBreathMillis * 1_000_000f)) % 1f
                    previous = time
                }
            }
        }
    }

    val lightBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Background, "classic-welcome")
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val maxDrop = if (maxWidth >= 600.dp) 96.dp else 72.dp
        val density = LocalDensity.current
        val statusTop = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }
        val panelDrop = maxOf(statusTop, (maxHeight * 0.15f).coerceAtMost(maxDrop))
        val margin = (maxWidth * 0.085f).coerceIn(12.dp, 64.dp)
        val titleTop = panelDrop + (maxHeight * 0.16f).coerceAtMost(72.dp)
        val rail = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = margin)

        Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier
                    .matchParentSize()
                    .glassBackdropProducer(lightBackdrop, enabled = showContinue && Build.VERSION.SDK_INT >= 31)
                    .versionWelcomeBackdrop(panelDrop, elapsedMillis, { lightPhase }),
            )
            if (showTitle) {
                WelcomeHeading(
                    name,
                    headline,
                    elapsedMillis,
                    modifier = rail
                        .fillMaxHeight()
                        .padding(top = titleTop)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 120.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
            if (showContinue) {
                val continueReveal = smoothSegment(elapsedMillis(), WelcomeContinueMillis, WelcomeContinueMillis + 360f)
                val lightMaterial = if (Build.VERSION.SDK_INT >= 31) {
                    retainBackdropSources(lightBackdrop)
                    couiIlluminatedCapsuleMaterial(lightBackdrop, CouiButtonDefaults.shape)
                } else Modifier
                val interactionSource = remember { MutableInteractionSource() }
                val capsuleSurface = rememberCouiCapsuleMaterial(
                    dark = false,
                    enabled = !opening,
                    style = CouiButtonStyle.Secondary,
                    colors = WelcomeContinueColors,
                    shape = CouiButtonDefaults.shape,
                    backgroundModifier = lightMaterial,
                    source = interactionSource,
                )
                LiveTransitionButton(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 52.dp)
                        .graphicsLayer { alpha = continueReveal },
                ) { source ->
                    Box(
                        modifier = Modifier
                            .size(width = 160.dp, height = 80.dp)
                            .then(capsuleSurface)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Button,
                                enabled = !opening,
                                onClick = { onContinue(source.takeUnless { reducedMotion }) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = continueText,
                            style = TextStyle(
                                color = OnboardingTokens.PrimaryText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingOpeningStatusText(
    message: OnboardingOpeningMessage,
    elapsedMillis: () -> Float,
    reducedMotion: Boolean,
) {
    val preparing = message != OnboardingOpeningMessage.Greeting
    val text: @Composable (OnboardingOpeningMessage) -> Unit = { frame ->
        val isGreeting = frame == OnboardingOpeningMessage.Greeting
        BasicText(
            text = stringResource(frame.text),
            modifier = if (isGreeting) Modifier.semantics { heading() } else Modifier,
            style = TextStyle(
                color = OnboardingTokens.PrimaryText,
                fontSize = if (isGreeting) 24.sp else 18.sp,
                lineHeight = 32.sp,
                fontWeight = if (isGreeting) FontWeight.SemiBold else FontWeight.Normal,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center,
            ),
        )
    }
    Box(
        modifier = Modifier.heightIn(min = 40.dp).graphicsLayer {
            val t = elapsedMillis()
            val titleProgress = if (reducedMotion) 1f else WelcomeTextEasing.transform((t / 500f).coerceIn(0f, 1f))
            alpha = titleProgress
            val s = lerp(0.94f, 1f, titleProgress)
            scaleX = s
            scaleY = s
            translationY = lerp(12.dp.toPx(), 0f, titleProgress)
        },
        contentAlignment = Alignment.Center,
    ) {
        if (preparing) {
            Row(
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (reducedMotion) Box(Modifier.weight(1f, fill = false)) { text(message) }
                else updateTransition(message, label = "onboarding-opening-status").HomeHeaderText(
                    contentKey = { it },
                    blur = rememberMotionBlur(TileMode.Decal),
                    peakBlur = 5.dp,
                    modifier = Modifier.weight(1f, fill = false),
                    content = text,
                )
                CouiLoadingIndicator(modifier = Modifier.size(18.dp), dark = false)
            }
        } else text(message)
    }
}

/**
 * Settled COUI capsule `→` button (matches `OnboardingReadyStage` without pop-up/morph resize).
 */
@Composable
private fun WelcomeNextArrowButton(
    backgroundModifier: Modifier,
    enabled: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val illumination = animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 300, easing = WelcomeTextEasing),
        label = "welcome-continue-illumination",
    )
    val capsuleSurface = rememberCouiCapsuleMaterial(
        dark = false,
        enabled = enabled,
        style = CouiButtonStyle.Secondary,
        colors = CouiButtonDefaults.secondaryColors(dark = false, material = true).copy(
            surface = Color.White.copy(alpha = 0.80f),
        ),
        shape = CouiButtonDefaults.shape,
        preserveMaterialWhenDisabled = true,
        backgroundModifier = backgroundModifier,
        source = interactionSource,
    )

    Box(
        modifier = Modifier
            .size(width = 156.dp, height = 74.dp)
            .shadow(10.dp, CouiButtonDefaults.shape, clip = false, ambientColor = Color(0x16000000), spotColor = Color(0x16000000))
            .then(capsuleSurface)
            .drawBehind {
                val cover = 1f - illumination.value
                if (cover > 0f) drawRect(Color(0xFFE1E2E5), alpha = cover)
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val tint = lerpColor(Color(0xFF777980), OnboardingTokens.PrimaryText, illumination.value)
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = stringResource(R.string.onboarding_start),
            tint = tint,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
internal fun WelcomeHeading(name: String, headline: String, elapsedMillis: () -> Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val availableWidth = Constraints(maxWidth = (constraints.maxWidth * 0.95f).toInt())
        val preferred = (maxWidth.value * 0.125f).coerceIn(26f, 40f)
        val style = remember(name, headline, availableWidth, density, measurer) {
            val base = TextStyle(
                color = Color(0xFF171719),
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
            )
            fun fits(size: Float): Boolean {
                val font = base.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp)
                return listOf(name, headline).all { line ->
                    val layout = measurer.measure(AnnotatedString(line), font, softWrap = false, maxLines = 1,
                        constraints = availableWidth, density = density)
                    !layout.hasVisualOverflow && layout.getLineEnd(0) == line.length
                }
            }
            val fontSize = if (fits(preferred)) preferred else {
                var lower = 1f
                var upper = preferred
                repeat(9) {
                    val mid = (lower + upper) / 2f
                    if (fits(mid)) lower = mid else upper = mid
                }
                lower
            }
            base.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.2f).sp)
        }
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            WelcomeRevealLine(name, style, WelcomeFirstLineMillis, elapsedMillis)
            WelcomeRevealLine(headline, style, WelcomeSecondLineMillis, elapsedMillis)
        }
    }
}

@Composable
private fun WelcomeRevealLine(
    text: String,
    style: TextStyle,
    startMillis: Float,
    elapsedMillis: () -> Float,
) {
    val elapsed by remember(startMillis, elapsedMillis) {
        derivedStateOf { (elapsedMillis() - startMillis).coerceIn(-1f, LineRevealMillis) }
    }
    if (elapsed < 0f) return
    if (elapsed >= LineRevealMillis) {
        BasicText(AnnotatedString(text), style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        return
    }
    val ends = remember(text) {
        val boundaries = BreakIterator.getCharacterInstance().apply { setText(text) }
        generateSequence { boundaries.next().takeUnless { it == BreakIterator.DONE } }.toList()
    }
    val blurRadius = with(LocalDensity.current) { 5.dp.toPx() }
    val visibleText = buildAnnotatedString {
        append(text)
        var start = 0
        for ((index, end) in ends.withIndex()) {
            val delay = 150f * index / (ends.size - 1).coerceAtLeast(1)
            val sharp = smoothSegment(elapsed, delay, delay + 255f)
            addStyle(
                SpanStyle(
                    color = style.color.copy(alpha = 0.10f + sharp * 0.90f),
                    shadow = if (sharp < 1f) Shadow(
                        color = style.color.copy(alpha = 0.70f * (1f - sharp)),
                        offset = Offset.Zero, blurRadius = blurRadius * (1f - sharp),
                    ) else Shadow.None,
                ),
                start, end,
            )
            start = end
        }
    }
    BasicText(
        visibleText,
        modifier = Modifier.graphicsLayer { alpha = WelcomeTextEasing.transform(segment(elapsed, 0f, 270f)) },
        style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
    )
}
