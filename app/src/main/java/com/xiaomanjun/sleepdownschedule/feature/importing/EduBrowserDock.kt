package com.xiaomanjun.sleepdownschedule.feature.importing

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.Capsule
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.itos.coui.icons.CouiIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.itos.coui.menu.CouiMenuPanelMetrics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidInputSurface
import com.xiaomanjun.sleepdownschedule.ui.controls.liquidInputForeground
import com.xiaomanjun.sleepdownschedule.glass.components.InteractiveHighlight
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRole
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidCascadingPopup
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidMenuItem
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.ui.platformMotionBlurRenderEffect
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.legacy.detailMotionBlurRadiusDp

private val BrowserDockImeEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val BrowserDockCompactOpenEasing = CubicBezierEasing(0.18f, 0.78f, 0.18f, 1f)
private val BrowserDockCompactCloseEasing = CubicBezierEasing(0.30f, 0.06f, 0.20f, 1f)
private val BrowserDockLeftControlsWidth = 93.dp
private val BrowserDockRightControlsWidth = 82.dp
private val BrowserDockExpandedHeight = 56.dp
private val BrowserDockCompactHeight = 44.dp
private val BrowserDockExpandedHorizontalInset = 14.dp
private val BrowserDockCompactHorizontalInset = 36.dp
private val BrowserDockMotionOverscan = 18.dp
private val BrowserDockKeyboardAttachOffset = 12.dp

@Composable
private fun EduBrowserDockSurface(
    config: ScheduleConfigEntity,
    backdrop: Backdrop,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val renderer = LocalNativeMaterialSurfaceRenderer.current
    if (renderer?.invoke(NativeMaterialSurfaceRequest(
            modifier = modifier,
            shape = shape,
            dark = appUsesDarkTheme(config),
            role = NativeMaterialSurfaceRole.HomeDock,
            elasticTouchFeedback = true,
            backdrop = backdrop
        )) { Box(Modifier.fillMaxSize(), content = content) } == true) return
    Box(modifier, content = content)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EduBrowserDock(
    config: ScheduleConfigEntity,
    backdrop: Backdrop,
    address: String,
    onAddressChange: (String) -> Unit,
    onGo: () -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    originalImportAvailable: Boolean,
    aiImportRunning: Boolean,
    originalImportRunning: Boolean,
    onOriginalImport: () -> Unit,
    onAiImport: () -> Unit,
    desktopMode: Boolean,
    onRefresh: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    historyEntries: List<EduLoginHistoryEntry> = emptyList(),
    historyExpanded: Boolean = false,
    onHistoryExpandedChange: (Boolean) -> Unit = {},
    onHistorySelected: (EduLoginHistoryEntry) -> Unit = {},
    primaryActionLabel: String? = null,
    primaryActionEnabled: Boolean = true,
    onPrimaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val foreground = sleepDownPanelForegroundColor(config)
    val isLargeScreen = rememberHomeAdaptiveMetrics().isLargeScreen
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dockInteractionScope = rememberCoroutineScope()
    val dockInteractiveHighlight = remember(dockInteractionScope) {
        InteractiveHighlight(animationScope = dockInteractionScope)
    }
    var addressFocused by remember { mutableStateOf(false) }
    var addressFieldValue by remember {
        mutableStateOf(TextFieldValue(address, selection = TextRange(address.length)))
    }
    LaunchedEffect(address) {
        if (addressFieldValue.text != address) {
            addressFieldValue = TextFieldValue(address, selection = TextRange(address.length))
        }
    }
    LaunchedEffect(addressFocused) {
        if (addressFocused) {
            addressFieldValue = addressFieldValue.copy(
                selection = TextRange(addressFieldValue.text.length)
            )
        }
    }
    var moreMenuVisible by remember { mutableStateOf(false) }
    val navigationBottom = WindowInsets.navigationBars.getBottom(density)
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeSourceBottom = WindowInsets.imeAnimationSource.getBottom(density)
    val imeTargetBottom = WindowInsets.imeAnimationTarget.getBottom(density)
    val imeTravel = (maxOf(imeBottom, imeSourceBottom, imeTargetBottom) - navigationBottom)
        .coerceAtLeast(0)
    val rawImeProgress = if (imeTravel == 0) {
        0f
    } else {
        ((imeBottom - navigationBottom).coerceAtLeast(0).toFloat() / imeTravel).coerceIn(0f, 1f)
    }
    val addressExpansionProgress = if (addressFocused) {
        BrowserDockImeEasing.transform(rawImeProgress)
    } else {
        0f
    }
    val imeOpenTarget = (imeTargetBottom - navigationBottom) >
        with(density) { 20.dp.roundToPx() }
    val visibleHistoryEntries = remember(historyEntries) { historyEntries.take(3) }
    val historyOpenTarget = historyExpanded &&
        visibleHistoryEntries.isNotEmpty() &&
        !addressFocused &&
        !imeOpenTarget
    val historyExpansionProgress by animateFloatAsState(
        targetValue = if (historyOpenTarget) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = 390f,
            visibilityThreshold = 0.001f
        ),
        label = "edu-browser-history-expand"
    )
    val historyPanelHeight = 44.dp + 48.dp * visibleHistoryEntries.size
    // A field inside the WebView can open the IME as soon as the page loads. Preserve the
    // requested history state and suppress only its current layout through historyOpenTarget;
    // it can then finish expanding when that page keyboard closes. Focusing the Dock's own
    // address field still closes history explicitly in onFocusChanged below.
    val compactForPageInput by animateFloatAsState(
        targetValue = if (imeOpenTarget && !addressFocused) 1f else 0f,
        animationSpec = if (imeOpenTarget && !addressFocused) {
            tween(durationMillis = 360, easing = BrowserDockCompactOpenEasing)
        } else {
            tween(durationMillis = 280, easing = BrowserDockCompactCloseEasing)
        },
        label = "edu-browser-page-input-compact"
    )
    val controlsCollapseProgress = maxOf(addressExpansionProgress, compactForPageInput)
    val sideControlsAlpha = (1f - controlsCollapseProgress).coerceIn(0f, 1f)
    val sideControlsBlurPx = detailMotionBlurRadiusDp(controlsCollapseProgress) * density.density
    val sideControlsEnabled = controlsCollapseProgress < 0.02f
    val rightControlsWidth = if (onPrimaryAction != null) 40.dp else BrowserDockRightControlsWidth
    val sideControlsTravelPx = with(density) { 18.dp.toPx() } * controlsCollapseProgress
    val eduSystemDefault = stringResource(R.string.import_dock_edu_system)
    val compactAddressLabel = remember(addressFieldValue.text, eduSystemDefault) {
        runCatching { Uri.parse(addressFieldValue.text).host }
            .getOrNull()
            ?.removePrefix("www.")
            ?.takeIf(String::isNotBlank)
            ?: eduSystemDefault
    }
    val dockMotionBlurPx = detailMotionBlurRadiusDp(compactForPageInput) * density.density
    val dockMotionModifier = if (
        compactForPageInput > 0.001f &&
        compactForPageInput < 0.999f
    ) {
        Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            renderEffect = platformMotionBlurRenderEffect(dockMotionBlurPx)
            clip = false
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            // 大屏下操作网址 dock 居中并缩短到屏幕一半宽度
            .fillMaxWidth(if (isLargeScreen) 0.5f else 1f)
            .height(BrowserDockExpandedHeight + historyPanelHeight * historyExpansionProgress),
        contentAlignment = Alignment.Center
    ) {
        val dockHorizontalInset = lerp(
            BrowserDockExpandedHorizontalInset,
            BrowserDockCompactHorizontalInset,
            compactForPageInput
        )
        val dockWidth = (maxWidth - dockHorizontalInset * 2f).coerceAtLeast(0.dp)
        val dockHeight = lerp(
            BrowserDockExpandedHeight,
            BrowserDockCompactHeight,
            compactForPageInput
        )
        val dockTotalHeight = dockHeight + historyPanelHeight * historyExpansionProgress
        val dockCorner = dockHeight / 2f

        Box(
            modifier = Modifier
                .requiredWidth(dockWidth + BrowserDockMotionOverscan * 2f)
                .requiredHeight(dockTotalHeight + BrowserDockMotionOverscan * 2f)
                .offset(y = BrowserDockKeyboardAttachOffset * compactForPageInput)
                .then(dockMotionModifier),
            contentAlignment = Alignment.Center
        ) {
            EduBrowserDockSurface(
                config = config,
                backdrop = backdrop,
                shape = RoundedRectangle(dockCorner),
                modifier = Modifier
                    .width(dockWidth)
                    .height(dockTotalHeight)
            ) {
                val dockDark = appUsesDarkTheme(config)
                if (!LocalNativeMaterialSurfaceActive.current) LiquidInputSurface(
                    backdrop, dockInteractiveHighlight, dark = dockDark,
                    shape = RoundedRectangle(dockCorner), focused = addressFocused,
                )
            Box(
                modifier = Modifier.fillMaxSize().then(
                    if (LocalNativeMaterialSurfaceActive.current) Modifier
                    else Modifier.liquidInputForeground(
                        dockInteractiveHighlight,
                        dark = dockDark,
                        shape = RoundedRectangle(dockCorner),
                    )
                )
            ) {
                if (visibleHistoryEntries.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(historyPanelHeight * historyExpansionProgress)
                            .clipToBounds()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(historyPanelHeight)
                                .graphicsLayer {
                                    alpha = historyExpansionProgress.coerceIn(0f, 1f)
                                    translationY = (1f - historyExpansionProgress) * 12.dp.toPx()
                                }
                                .padding(start = 16.dp, end = 12.dp, top = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.import_dock_recent_urls),
                                    modifier = Modifier.weight(1f),
                                    color = foreground,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = stringResource(R.string.import_dock_collapse),
                                    color = foreground.copy(alpha = 0.62f),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onHistoryExpandedChange(false) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            visibleHistoryEntries.forEach { entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedRectangle(14.dp))
                                        .clickable(
                                            interactionSource = remember(entry.id) { MutableInteractionSource() },
                                            indication = null
                                        ) { onHistorySelected(entry) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = entry.title,
                                        color = foreground,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.url,
                                        color = foreground.copy(alpha = 0.58f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(dockHeight)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                Box(
                    modifier = Modifier
                        .width(BrowserDockLeftControlsWidth * sideControlsAlpha)
                        .height(40.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .width(BrowserDockLeftControlsWidth)
                            .height(40.dp)
                            .graphicsLayer {
                                translationX = -sideControlsTravelPx
                                alpha = sideControlsAlpha
                                compositingStrategy = if (sideControlsBlurPx > 0.01f) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                                renderEffect = platformMotionBlurRenderEffect(sideControlsBlurPx)
                                clip = false
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        EduBrowserDockIcon(
                            iconRes = R.drawable.ic_arrow_back,
                            contentDescription = stringResource(R.string.import_dock_back),
                            foreground = foreground,
                            enabled = canGoBack && sideControlsEnabled,
                            onClick = onBack
                        )
                        EduBrowserDockIcon(
                            iconRes = R.drawable.ic_arrow_back,
                            contentDescription = stringResource(R.string.import_dock_forward),
                            foreground = foreground,
                            enabled = canGoForward && sideControlsEnabled,
                            flipHorizontal = true,
                            onClick = onForward
                        )
                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .width(1.dp)
                                .height(24.dp)
                                .background(foreground.copy(alpha = 0.16f))
                        )
                    }
                }
                if (onPrimaryAction != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .graphicsLayer { alpha = sideControlsAlpha }
                            .clip(Capsule())
                            .background(foreground.copy(alpha = 0.08f))
                            .clickable(
                                enabled = primaryActionEnabled && sideControlsEnabled,
                                role = Role.Button
                            ) {
                                moreMenuVisible = false
                                keyboard?.hide()
                                onPrimaryAction()
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = primaryActionLabel.orEmpty(),
                            color = foreground.copy(alpha = if (primaryActionEnabled) 1f else 0.55f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else BasicTextField(
                    value = addressFieldValue,
                    onValueChange = { next ->
                        addressFieldValue = next
                        if (next.text != address) onAddressChange(next.text)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .graphicsLayer {
                            alpha = (1f - compactForPageInput).coerceIn(0f, 1f)
                        }
                        .onFocusChanged {
                            addressFocused = it.isFocused
                            if (it.isFocused) {
                                onHistoryExpandedChange(false)
                                moreMenuVisible = false
                            }
                        },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = if (addressFocused) foreground else Color.Transparent
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            onGo()
                            focusManager.clearFocus()
                            keyboard?.hide()
                        }
                    ),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            when {
                                addressFieldValue.text.isBlank() || addressFieldValue.text == "https://" -> Text(
                                    stringResource(R.string.import_dock_url_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = foreground.copy(alpha = 0.5f),
                                    maxLines = 1
                                )
                                !addressFocused -> Text(
                                    addressFieldValue.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .width(rightControlsWidth * sideControlsAlpha)
                        .height(40.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .width(rightControlsWidth)
                            .height(40.dp)
                            .graphicsLayer {
                                translationX = sideControlsTravelPx
                                alpha = sideControlsAlpha
                                compositingStrategy = if (sideControlsBlurPx > 0.01f) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                                renderEffect = platformMotionBlurRenderEffect(sideControlsBlurPx)
                                clip = false
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (onPrimaryAction == null) EduBrowserDockIcon(
                            iconRes = R.drawable.ic_school_import,
                            contentDescription = stringResource(R.string.import_dock_import),
                            foreground = foreground,
                            enabled = sideControlsEnabled && primaryActionEnabled && !aiImportRunning && (!originalImportAvailable || !originalImportRunning),
                            onClick = {
                                moreMenuVisible = false
                                if (originalImportAvailable) {
                                    keyboard?.hide()
                                    onOriginalImport()
                                } else {
                                    keyboard?.hide()
                                    onAiImport()
                                }
                            }
                        )
                        EduBrowserDockIcon(
                            iconRes = R.drawable.ic_more_horizontal,
                            contentDescription = stringResource(R.string.import_dock_more),
                            foreground = foreground,
                            enabled = sideControlsEnabled,
                            modifier = Modifier,
                            onClick = {
                                moreMenuVisible = !moreMenuVisible
                            }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .graphicsLayer { alpha = compactForPageInput.coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = CouiIcons.Filled.Lock,
                    contentDescription = if (onPrimaryAction != null) stringResource(R.string.import_dock_school_login) else stringResource(R.string.import_dock_secure),
                    tint = foreground.copy(alpha = 0.72f),
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (onPrimaryAction != null) stringResource(R.string.import_dock_read_after_login) else compactAddressLabel,
                    color = foreground,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        }
        }

        val aiImportText = stringResource(R.string.import_dock_ai_import)
        val recentUrlsText = stringResource(R.string.import_dock_recent_urls)
        val refreshText = stringResource(R.string.import_refresh)
        val webModeText = stringResource(if (desktopMode) R.string.import_dock_mobile_mode else R.string.import_dock_desktop_mode)
        SleepDownLiquidCascadingPopup(
            show = moreMenuVisible,
            items = buildList {
                if (originalImportAvailable) add(SleepDownLiquidMenuItem(
                    key = "edu-ai-import",
                    text = aiImportText,
                    iconRes = R.drawable.ic_ai_import,
                    enabled = !aiImportRunning && !originalImportRunning,
                    onClick = { moreMenuVisible = false; onAiImport() }
                ))
                if (visibleHistoryEntries.isNotEmpty()) {
                    add(SleepDownLiquidMenuItem(
                        key = "edu-history",
                        text = recentUrlsText,
                        iconRes = R.drawable.ic_history,
                        onClick = {
                            moreMenuVisible = false
                            onHistoryExpandedChange(true)
                        }
                    ))
                }
                add(SleepDownLiquidMenuItem(
                    key = "edu-refresh",
                    text = refreshText,
                    iconRes = R.drawable.ic_refresh,
                    onClick = {
                        moreMenuVisible = false
                        onRefresh()
                    }
                ))
                add(SleepDownLiquidMenuItem(
                    key = "edu-web-mode",
                    text = webModeText,
                    iconRes = R.drawable.ic_web_mode,
                    onClick = {
                        moreMenuVisible = false
                        onToggleDesktopMode()
                    }
                ))
            },
            onDismissRequest = { moreMenuVisible = false },
            backdrop = backdrop,
            config = config,
            // Icon rows get the wider COUI panel so the glyph and label have comfortable spacing.
            panelMinWidth = CouiMenuPanelMetrics.MinWidthWithSubMenu,
            horizontalSafeInset = BrowserDockExpandedHorizontalInset
        )
    }
}

@Composable
private fun EduBrowserDockIcon(
    iconRes: Int,
    contentDescription: String,
    foreground: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    flipHorizontal: Boolean = false
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = homeActionIconPainter(iconRes),
            contentDescription = contentDescription,
            tint = foreground.copy(alpha = if (enabled) 1f else 0.36f),
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer(scaleX = if (flipHorizontal) -1f else 1f)
        )
    }
}
