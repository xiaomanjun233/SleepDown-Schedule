package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberHapticOverscrollFactory
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.ProvideCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiGradientDirection
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.drawCouiGradientBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LocalCouiToolbarBackdrop
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.rememberGlassWindowBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberFloatingInputInsets
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewHost
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsContentPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownPopupHost

// True when hosted inside SettingsDetailActivity (normal Settings background/cards, no duplicate TopAppBar).
internal val LocalCampusEmbeddedSettings = staticCompositionLocalOf { false }

// Non-recursive underlay backdrop for floating buttons/chips inside Campus secondary pages.
internal val LocalCampusButtonBackdrop = staticCompositionLocalOf<Backdrop?> { null }

// True when the card backdrop already supplies a pre-baked mirrored 1/3-res blur texture.
internal val LocalCampusCardPreblurred = staticCompositionLocalOf { false }

// Native COUI backdrop for sibling chrome bars (TopAppBar, ChipTabRow, SearchBar) sampling scrolling content.
internal val LocalCampusChromeCouiBackdrop = staticCompositionLocalOf<CouiBackdrop?> { null }

// Active keyboard lift above navigation bars when a floating search dock owns IME positioning.
internal val LocalCampusImeLift = staticCompositionLocalOf { 0.dp }

// True while CampusCardMorphContainer is animating expand/collapse; suppresses redundant
// live scrolling-body backdrop captures while the static page is composited as one Offscreen layer.
internal val LocalCampusMorphing = staticCompositionLocalOf { false }

// Horizontal inset trimming ~1/4 on each edge on large-screen pull-down secondary pages.
internal val LocalCampusSecondaryHorizontalInset = staticCompositionLocalOf { 0.dp }

/**
 * On large-screen Campus Life pull-down secondary pages, trim ~1/4 from each horizontal side so
 * content sits centered in the middle ~50% band (with a 360dp usable floor for narrower tablets).
 */
internal fun campusSecondaryHorizontalInset(
    windowWidth: Dp,
    isLargeScreen: Boolean,
    embeddedInSettings: Boolean,
): Dp {
    if (embeddedInSettings || !isLargeScreen) return 0.dp
    val centerWidth = maxOf(windowWidth * 0.5f, minOf(windowWidth, 360.dp))
    return ((windowWidth - centerWidth) / 2f).coerceAtLeast(0.dp)
}

// Light/dark-invariant neutral Control Center color scheme for pull-down Campus Life inner pages.
private val CampusNeutralScheme = CouiPresets.Dark.copy(
    background = Color.Transparent,
    surface = Color.Transparent,
    card = Color.Transparent,
    container = Color.Transparent,
    onSurface = CampusControlTokens.TextPrimary,
    onSurfaceVariant = CampusControlTokens.TextSecondary,
    outlineVariant = CampusControlTokens.Divider,
    accent = Color(0xFFEAEAEA),
    onAccent = CampusControlTokens.HighlightTextPrimary,
    accentOnSurface = CampusControlTokens.TextPrimary,
)

/**
 * Standard COUI-Kit secondary page layout keeping the exact Campus Life home background & card
 * material with zero extra color tinting on background or cards, and live scrolling progressive blur.
 */
@Composable
internal fun CampusPageScaffold(
    title: String,
    onBack: () -> Unit,
    backdrop: Backdrop? = null,
    panelBackdrop: Backdrop? = null,
    embeddedInSettings: Boolean = false,
    settingsDark: Boolean = false,
    actions: @Composable RowScope.(Backdrop) -> Unit = {},
    topBarExtra: (@Composable (Backdrop, CouiBackdrop) -> Unit)? = null,
    floatingBottom: (@Composable (Backdrop) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CampusRawPageScaffold(
        title = title,
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        embeddedInSettings = embeddedInSettings,
        settingsDark = settingsDark,
        actions = actions,
        topBarExtra = topBarExtra,
        floatingBottom = floatingBottom,
    ) { padding, dockClearance ->
        val sideInset = LocalCampusSecondaryHorizontalInset.current
        val columnModifier = if (!embeddedInSettings && sideInset > 0.dp) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
        }
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = columnModifier
                    .pageVerticalScroll(rememberScrollState())
                    .padding(
                        start = sideInset,
                        end = sideInset,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = padding.calculateBottomPadding() + 24.dp + dockClearance,
                    ),
                content = content,
            )
        }
    }
}

// A group is one material surface. Keeping its rows together preserves the continuous
// outline, while the list only builds the groups near the viewport.
@Composable
internal fun CampusRecordsScaffold(
    title: String,
    onBack: () -> Unit,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    actions: @Composable RowScope.(Backdrop) -> Unit,
    floatingBottom: (@Composable (Backdrop) -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    CampusRawPageScaffold(
        title = title,
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        actions = actions,
        floatingBottom = floatingBottom,
    ) { padding, dockClearance ->
        val sideInset = LocalCampusSecondaryHorizontalInset.current
        val listModifier = if (sideInset > 0.dp) {
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxSize()
        } else {
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = CampusControlTokens.MaxContentWidth)
                .fillMaxSize()
        }
        SleepDownLazyColumn(
            modifier = listModifier,
            contentPadding = PaddingValues(
                start = sideInset,
                end = sideInset,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp + dockClearance,
            ),
            content = content,
        )
    }
}

@Composable
internal fun CampusRawPageScaffold(
    title: String,
    onBack: () -> Unit,
    backdrop: Backdrop? = null,
    panelBackdrop: Backdrop? = null,
    actions: @Composable RowScope.(Backdrop) -> Unit = {},
    topBarExtra: (@Composable (Backdrop, CouiBackdrop) -> Unit)? = null,
    floatingBottom: (@Composable (Backdrop) -> Unit)? = null,
    embeddedInSettings: Boolean = false,
    settingsDark: Boolean = isSystemInDarkTheme(),
    overlay: (@Composable BoxScope.(Backdrop) -> Unit)? = null,
    content: @Composable BoxScope.(PaddingValues, Dp) -> Unit,
) {
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val materialEnabled = Build.VERSION.SDK_INT >= 31 && !superPerformance &&
        (!usesGlow || couiMaterialEnabled)
    val density = LocalDensity.current
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val hasFloatingBottom = floatingBottom != null
    val window = LocalActivity.current?.window
    DisposableEffect(window, hasFloatingBottom) {
        val originalSoftInputMode = if (hasFloatingBottom) window?.attributes?.softInputMode else null
        if (window != null && originalSoftInputMode != null) {
            // Match EduSchoolSelectionUi: the floating search dock owns IME displacement so
            // MainActivity and SettingsDetailActivity never pan or double-resize the page.
            window.setSoftInputMode(
                (originalSoftInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            )
        }
        onDispose {
            if (window != null && originalSoftInputMode != null) {
                window.setSoftInputMode(originalSoftInputMode)
            }
        }
    }
    val floatingInsets = rememberFloatingInputInsets()
    val bottomInset = if (hasFloatingBottom) floatingInsets.bottom else navBottom
    val navInset = navBottom.coerceAtMost(bottomInset)
    val imeLift = if (hasFloatingBottom) (bottomInset - navInset).coerceAtLeast(0.dp) else 0.dp
    val dockClearance = if (hasFloatingBottom) imeLift + 12.dp + CouiSearchBarDefaults.height else 0.dp

    val overscrollFactory = rememberHapticOverscrollFactory()
    val adaptiveMetrics = rememberHomeAdaptiveMetrics()

    if (embeddedInSettings) {
        val colors = CouiTheme.colorScheme
        val parentCoui = backdrop?.let { rememberCouiGlassBackdrop(it) }
        val bodyCouiBackdrop = rememberCouiBackdrop(
            parent = parentCoui,
            diagnosticName = "campus-settings-body",
            isolateContent = true,
        )
        val overlayBackdrop = rememberGlassWindowBackdrop(bodyCouiBackdrop)
        val extraBlurBackdrop = rememberCouiBackdrop(
            diagnosticName = "campus-settings-extra-blur",
            isolateContent = true,
        )
        val extraBlurGlassBackdrop = rememberGlassWindowBackdrop(extraBlurBackdrop)
        val bottomBlurBackdrop = rememberCouiBackdrop(
            diagnosticName = "campus-settings-bottom-blur",
            isolateContent = true,
        )
        val bottomBlurGlassBackdrop = rememberGlassWindowBackdrop(bottomBlurBackdrop)
        val settingsTopPad = LocalCouiSettingsContentPadding.current?.calculateTopPadding() ?: detailContentTopPadding()
        var extraHeaderHeightPx by remember { mutableIntStateOf(0) }
        val extraHeaderDp = if (topBarExtra != null) with(density) { extraHeaderHeightPx.toDp() } else 0.dp
        val settingsPadding = remember(settingsTopPad, extraHeaderDp, navBottom) {
            PaddingValues(top = settingsTopPad + extraHeaderDp, bottom = navBottom)
        }
        @OptIn(ExperimentalFoundationApi::class)
        CompositionLocalProvider(
            LocalOverscrollFactory provides overscrollFactory,
            LocalCampusEmbeddedSettings provides true,
            LocalCampusButtonBackdrop provides backdrop,
            LocalCampusChromeCouiBackdrop provides bodyCouiBackdrop,
            LocalCampusImeLift provides imeLift,
        ) {
            Box(Modifier.fillMaxSize().then(if (hasFloatingBottom) floatingInsets.viewportModifier else Modifier)) {
                // Full-bleed producer so scrolling items physically pass beneath both top chrome and bottom search bar.
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (materialEnabled) Modifier.couiBackdrop(bodyCouiBackdrop) else Modifier),
                ) {
                    content(settingsPadding, dockClearance)
                }

                if (topBarExtra != null) {
                    val useUnifiedBlur = materialEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = settingsTopPad)
                            .onSizeChanged { extraHeaderHeightPx = it.height },
                    ) {
                        if (materialEnabled && extraHeaderHeightPx > 0) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .then(if (useUnifiedBlur && !usesGlow) Modifier.couiBackdrop(extraBlurBackdrop) else Modifier)
                                    .then(
                                        if (useUnifiedBlur) {
                                            Modifier.drawCouiGradientBackdrop(
                                                backdrop = bodyCouiBackdrop,
                                                fadeHeightPx = 0f,
                                                referenceBlurRadiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
                                                gradientSpeed = 3f,
                                                direction = CouiGradientDirection.TopToBottom,
                                            )
                                        } else {
                                            Modifier.progressiveBackdropBlur(
                                                backdrop = overlayBackdrop,
                                                tintColor = colors.background,
                                                blurRadius = CouiTopAppBarDefaults.referenceBlurRadius,
                                                tintIntensity = 0.12f,
                                                domain = GlassBackdropDomain.ChromeCombined,
                                                direction = ProgressiveBlurDirection.TopToBottom,
                                                fallbackTintStops = listOf(
                                                    0f to colors.background.copy(alpha = 0.85f),
                                                    1f to Color.Transparent,
                                                ),
                                            )
                                        }
                                    ),
                            )
                        }
                        topBarExtra(
                            if (useUnifiedBlur && extraHeaderHeightPx > 0) extraBlurGlassBackdrop else overlayBackdrop,
                            if (useUnifiedBlur && extraHeaderHeightPx > 0) extraBlurBackdrop else bodyCouiBackdrop,
                        )
                    }
                }

                if (floatingBottom != null) {
                    val useUnifiedBlur = materialEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = navInset - bottomInset)
                            .fillMaxWidth()
                            .height(CouiSearchBarDefaults.height + 12.dp + 28.dp + navInset)
                            .then(if (useUnifiedBlur && !usesGlow) Modifier.couiBackdrop(bottomBlurBackdrop) else Modifier)
                            .then(
                                if (!materialEnabled) Modifier else if (useUnifiedBlur) {
                                    Modifier.drawCouiGradientBackdrop(
                                        backdrop = bodyCouiBackdrop,
                                        fadeHeightPx = 0f,
                                        referenceBlurRadiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
                                        gradientSpeed = 1.6f,
                                        direction = CouiGradientDirection.BottomToTop,
                                    )
                                } else {
                                    Modifier.progressiveBackdropBlur(
                                        backdrop = overlayBackdrop,
                                        tintColor = colors.background,
                                        blurRadius = 12.dp,
                                        tintIntensity = 0.12f,
                                        domain = GlassBackdropDomain.ChromeCombined,
                                        direction = ProgressiveBlurDirection.BottomToTop,
                                        fallbackTintStops = listOf(
                                            0f to colors.background.copy(alpha = 0.85f),
                                            1f to Color.Transparent,
                                        ),
                                    )
                                }
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .offset(y = -(bottomInset + 12.dp)),
                    ) {
                        CompositionLocalProvider(
                            LocalCampusChromeCouiBackdrop provides if (useUnifiedBlur) bottomBlurBackdrop else bodyCouiBackdrop,
                        ) {
                            floatingBottom(if (useUnifiedBlur) bottomBlurGlassBackdrop else overlayBackdrop)
                        }
                    }
                }
                overlay?.invoke(this, overlayBackdrop)
            }
        }
        return
    }

    // Native COUI-Kit backdrop chain: parent = already blurred+smoked Home panel, child = full-bleed
    // scrolling page content. Isolating bodyCouiBackdrop rasterizes the LazyColumn ONCE per scroll
    // frame instead of replaying all card shaders for every top/bottom chrome consumer.
    val pageUnderlay = panelBackdrop ?: backdrop
    val panelCouiBackdrop = pageUnderlay?.let { rememberCouiGlassBackdrop(it) }
    val bodyCouiBackdrop = rememberCouiBackdrop(
        parent = panelCouiBackdrop,
        diagnosticName = "campus-page-body",
        isolateContent = true,
    )
    val bottomBlurBackdrop = rememberCouiBackdrop(
        diagnosticName = "campus-bottom-blur",
        isolateContent = true,
    )
    val bottomBlurGlassBackdrop = rememberGlassWindowBackdrop(bottomBlurBackdrop)
    val isMorphing = LocalCampusMorphing.current
    // During card-to-page morph flight, the page is static at scroll 0 and already cached in
    // CampusCardMorphContainer's single Offscreen layer. Feeding TopAppBar/floatingBottom directly
    // from the already-baked panel backdrop avoids a Frame-1 full-screen capture + 3 blur passes.
    val activeChromeBackdrop = if (isMorphing && panelCouiBackdrop != null) panelCouiBackdrop else bodyCouiBackdrop
    val controlChromeBackdrop = activeChromeBackdrop
    val overlayBackdrop = rememberGlassWindowBackdrop(controlChromeBackdrop)
    val topBarInsets = CouiTopAppBarDefaults.windowInsets
    val defaultTopBarHeightPx = with(density) {
        topBarInsets.getTop(this) + CouiTopAppBarDefaults.height.roundToPx()
    }
    var measuredTopBarHeightPx by remember { mutableIntStateOf(0) }
    val resolvedTopPad = with(density) {
        (if (measuredTopBarHeightPx > 0) measuredTopBarHeightPx else defaultTopBarHeightPx).toDp()
    }
    val contentPadding = remember(resolvedTopPad, navBottom) {
        PaddingValues(top = resolvedTopPad, bottom = navBottom)
    }

    CouiTheme(
        darkTheme = true,
        colorScheme = CampusNeutralScheme,
        materialTint = Color.Transparent,
    ) {
        @OptIn(ExperimentalFoundationApi::class)
        CompositionLocalProvider(
            LocalOverscrollFactory provides overscrollFactory,
            LocalCouiMaterialEnabled provides materialEnabled,
            LocalCampusEmbeddedSettings provides false,
            LocalCampusButtonBackdrop provides pageUnderlay,
            LocalCampusChromeCouiBackdrop provides controlChromeBackdrop,
            LocalCampusImeLift provides imeLift,
            LocalSettingsPopupBackdrop provides overlayBackdrop,
        ) {
            SleepDownPopupHost(parent = panelCouiBackdrop) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .then(if (hasFloatingBottom) floatingInsets.viewportModifier else Modifier),
                ) {
                val sideInset = campusSecondaryHorizontalInset(
                    windowWidth = maxWidth,
                    isLargeScreen = adaptiveMetrics.isLargeScreen,
                    embeddedInSettings = false,
                )
                CompositionLocalProvider(LocalCampusSecondaryHorizontalInset provides sideInset) {
                // Producer: full-bleed scrolling page content recorded into native CouiBackdrop.
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (materialEnabled && !isMorphing) Modifier.couiBackdrop(bodyCouiBackdrop) else Modifier),
                ) {
                    content(contentPadding, dockClearance)
                }

                // Sibling consumer: TopAppBar (+ optional topBarExtra) with native COUI progressive blur.
                ProvideCouiBackdrop(controlChromeBackdrop) {
                    TopAppBar(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .onSizeChanged { measuredTopBarHeightPx = it.height },
                        contentModifier = Modifier.padding(horizontal = sideInset),
                        dark = true,
                        useCouiBlur = materialEnabled,
                        blurEnabled = materialEnabled && !isMorphing,
                        backdrop = activeChromeBackdrop,
                        colors = CouiTopAppBarDefaults.colors(
                            backgroundColor = Color.Transparent,
                            titleColor = CampusNeutralScheme.onSurface,
                            navigationIconColor = CampusNeutralScheme.onSurface,
                            actionIconColor = CampusNeutralScheme.onSurface,
                            dark = true,
                        ),
                        navigationIcon = {
                            val toolbarCoui = LocalCouiToolbarBackdrop.current ?: controlChromeBackdrop
                            val toolbarGlass = rememberGlassWindowBackdrop(toolbarCoui)
                            when {
                                materialEnabled && usesGlow && Build.VERSION.SDK_INT >= 34 -> {
                                    CampusGlowCircleButton(
                                        onClick = onBack,
                                        dark = true,
                                    ) {
                                        Icon(
                                            imageVector = CouiIcons.Back,
                                            contentDescription = stringResource(R.string.campus_back),
                                            modifier = Modifier.size(24.dp),
                                            tint = CampusNeutralScheme.onSurface,
                                        )
                                    }
                                }
                                materialEnabled && !usesGlow -> {
                                    LiquidButton(
                                        onClick = onBack,
                                        backdrop = toolbarGlass,
                                        modifier = Modifier.size(40.dp),
                                        height = 40.dp,
                                        shape = Capsule(),
                                        surfaceColor = Color(0x45494C54),
                                        contentPadding = PaddingValues(0.dp),
                                        darkOverride = true,
                                    ) {
                                        Icon(
                                            imageVector = CouiIcons.Back,
                                            contentDescription = stringResource(R.string.campus_back),
                                            modifier = Modifier.size(24.dp),
                                            tint = CampusNeutralScheme.onSurface,
                                        )
                                    }
                                }
                                else -> {
                                    val source = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .couiButtonFeedback(dark = true, interactionSource = source, enabled = true)
                                            .clickable(source, null, role = Role.Button, onClick = onBack),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = CouiIcons.Back,
                                            contentDescription = stringResource(R.string.campus_back),
                                            modifier = Modifier.size(24.dp),
                                            tint = CampusNeutralScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            val toolbarCoui = LocalCouiToolbarBackdrop.current ?: controlChromeBackdrop
                            val toolbarGlass = rememberGlassWindowBackdrop(toolbarCoui)
                            CompositionLocalProvider(LocalCampusChromeCouiBackdrop provides toolbarCoui) {
                                actions(toolbarGlass)
                            }
                        },
                        title = {
                            CouiText(
                                text = title,
                                kind = CouiTextKind.TopBar,
                                color = CampusNeutralScheme.onSurface,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        contentBelowTitle = topBarExtra?.let { extra ->
                            { barBackdrop ->
                                val barGlass = rememberGlassWindowBackdrop(barBackdrop)
                                Box(Modifier.fillMaxWidth().padding(horizontal = sideInset)) {
                                    extra(barGlass, barBackdrop)
                                }
                            }
                        },
                    )
                }

                // Unified progressive blur scaffold beneath floating search bar across both Glow & LiquidGlass.
                if (floatingBottom != null) {
                    val useUnifiedBlur = materialEnabled && !isMorphing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = navInset - bottomInset)
                            .fillMaxWidth()
                            .height(CouiSearchBarDefaults.height + 12.dp + 28.dp + navInset)
                            .then(if (useUnifiedBlur && !usesGlow) Modifier.couiBackdrop(bottomBlurBackdrop) else Modifier)
                            .then(
                                if (!materialEnabled || isMorphing) Modifier else if (useUnifiedBlur) {
                                    Modifier.drawCouiGradientBackdrop(
                                        backdrop = activeChromeBackdrop,
                                        fadeHeightPx = 0f,
                                        referenceBlurRadiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
                                        gradientSpeed = 1.6f,
                                        direction = CouiGradientDirection.BottomToTop,
                                    )
                                } else {
                                    Modifier.progressiveBackdropBlur(
                                        backdrop = overlayBackdrop,
                                        tintColor = Color.Transparent,
                                        blurRadius = 12.dp,
                                        tintIntensity = 0f,
                                        domain = GlassBackdropDomain.ChromeCombined,
                                        direction = ProgressiveBlurDirection.BottomToTop,
                                        fallbackTintStops = listOf(
                                            0f to Color.Transparent,
                                            1f to Color.Transparent,
                                        ),
                                    )
                                }
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .offset(y = -(bottomInset + 12.dp)),
                    ) {
                        CompositionLocalProvider(
                            LocalCampusChromeCouiBackdrop provides if (useUnifiedBlur) bottomBlurBackdrop else controlChromeBackdrop,
                        ) {
                            floatingBottom(if (useUnifiedBlur) bottomBlurGlassBackdrop else overlayBackdrop)
                        }
                    }
                }

                overlay?.invoke(this, overlayBackdrop)
                }
            }
            }
        }
    }
}

/** Public-facing Settings entry reusing the exact same Campus Life account & directory layout. */
@Composable
internal fun CampusLifeSettingsContent(
    navigation: CampusSettingsNavigation?,
    state: AppState,
    backdrop: Backdrop?,
    warehouseRefreshRequest: Int = 0,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val schedulesFlow = remember(context) { context.scheduleDataOrNull?.repository?.scheduleProfiles }
    val schedules by (schedulesFlow ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var reviewOpenRequest by remember { mutableIntStateOf(0) }
    CampusSchoolAccountPage(
        backdrop = backdrop,
        panelBackdrop = backdrop,
        appState = state,
        scheduleId = state.config.id,
        onDataChanged = {},
        onReviewStaged = { reviewOpenRequest++ },
        embeddedInSettings = true,
        settingsDark = appUsesDarkTheme(state.config),
        warehouseRefreshRequest = warehouseRefreshRequest,
        settingsNavigation = navigation,
        onBack = {},
    )
    // Preserve the exact AutoRefreshReviewHost confirmation flow inside Settings too.
    AutoRefreshReviewHost(
        config = state.config,
        schedules = schedules,
        openRequest = reviewOpenRequest,
    )
}

/** Routes each Control Center card to its standard-layout page over the shared home background. */
@Composable
internal fun CampusSecondaryShell(
    service: CampusServiceId,
    records: CampusRecordsSnapshot?,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop? = null,
    panelBackdrop: Backdrop? = null,
    appState: AppState? = null,
    onDataChanged: () -> Unit = {},
    onOpenService: (CampusServiceId) -> Unit = {},
    onReviewStaged: () -> Unit = {},
    onImportDraft: ((ImportDraft) -> Unit)? = null,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val resolvedCardBackdrop = cardBackdrop ?: backdrop
    CompositionLocalProvider(LocalCampusCardPreblurred provides (cardBackdrop != null)) {
        when (service) {
            CampusServiceId.Login -> CampusSchoolAccountPage(
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                scheduleId = appState?.config?.id ?: 1,
                onDataChanged = onDataChanged,
                onOpenUpdate = { onOpenService(CampusServiceId.Update) },
                onReviewStaged = onReviewStaged,
                onBack = onBack,
            )
            CampusServiceId.Exams -> CampusExamsPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Grades -> CampusGradesPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Credits -> CampusCreditsPage(
                records = records ?: return@CompositionLocalProvider,
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onBack = onBack,
            )
            CampusServiceId.Update -> CampusTimetableUpdatePage(
                backdrop = resolvedCardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                onDataChanged = onDataChanged,
                onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                onReviewStaged = onReviewStaged,
                onImportDraft = onImportDraft,
                onBack = onBack,
            )
            CampusServiceId.Classrooms, CampusServiceId.Utilities -> androidx.compose.runtime.key(records, service) {
                if (records != null) CampusExtensionPage(
                    section = service,
                    records = records,
                    backdrop = resolvedCardBackdrop,
                    panelBackdrop = panelBackdrop,
                    onOpenSchoolAccount = { onOpenService(CampusServiceId.Login) },
                    onBack = onBack,
                )
            }
            CampusServiceId.Assistant -> aiAssistantPage?.invoke(resolvedCardBackdrop, panelBackdrop, onBack)
        }
    }
}
