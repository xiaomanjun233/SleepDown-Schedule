package com.xiaomanjun.sleepdownschedule.feature.widget

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidSlider
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidControlSlider
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidMenuButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCardLightRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCardLightRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.rememberCardLightAnimation
import com.xiaomanjun.sleepdownschedule.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceOwner
import com.xiaomanjun.sleepdownschedule.feature.course.editor.ProjectPagerIndicator
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.widgetProviderComponent
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetDefaultAppearanceId
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiPopupAlign
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiPopupDefaults
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidCascadingPopup
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidMenuItem
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun widgetAppearanceForType(
    appearances: List<WidgetAppearanceEntity>,
    type: WidgetAppearanceVariant,
    appWidgetId: Int = WidgetDefaultAppearanceId
): WidgetAppearanceEntity = appearances.firstOrNull {
    it.variant == type.key && it.appWidgetId == appWidgetId
} ?: WidgetAppearanceEntity.defaults(type, appWidgetId)

internal fun updateWidgetDefaultAppearance(
    current: WidgetAppearanceEntity,
    type: WidgetAppearanceVariant,
    transform: (WidgetAppearanceEntity) -> WidgetAppearanceEntity
): WidgetAppearanceEntity = transform(current).copy(
    variant = type.key,
    appWidgetId = WidgetDefaultAppearanceId
)

@Composable
fun WidgetCustomizationScreen(
    state: AppState,
    backdrop: Backdrop?,
    onEditorVisibilityChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val strings = context.resources
    val vendorBridge = remember(context) { context.vendorWidgetBridgeOrNull()?.takeIf { it.isAvailable } }
    val vendorSoftGlass = vendorBridge?.softGlassEnabled == true
    var showManualWidgetHelp by remember { mutableStateOf(false) }
    var showVendorWidgetPopup by remember { mutableStateOf(false) }
    var pendingPermissionVariant by remember { mutableStateOf<WidgetAppearanceVariant?>(null) }
    if (showManualWidgetHelp) {
        LiquidAlertDialog(
            title = stringResource(R.string.widget_manual_add_title),
            message = stringResource(R.string.widget_manual_add_message),
            actions = listOf(LiquidAlertAction(stringResource(R.string.widget_got_it), LiquidAlertActionStyle.Primary, onClick = { showManualWidgetHelp = false })), config = state.config,
            onDismissRequest = { showManualWidgetHelp = false }
        )
    }
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as WidgetAppearanceOwner
    val repository = app.widgetAppearanceRepository
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val latestEditorVisibilityChange = rememberUpdatedState(onEditorVisibilityChange)
    var appearances by remember { mutableStateOf<List<WidgetAppearanceEntity>>(emptyList()) }
    var editRequest by remember { mutableStateOf<WidgetEditRequest?>(null) }
    var editorSourceHandedOff by remember { mutableStateOf(false) }
    val previewBounds = remember { mutableStateMapOf<WidgetAppearanceVariant, Rect>() }
    var lightReceiverBounds by remember { mutableStateOf(Rect.Zero) }
    var lightOrigin by remember { mutableStateOf(Offset.Zero) }
    var lightSnapshot by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }
    val lightRenderer = LocalNativeCardLightRenderer.current
    val adaptiveMetrics = rememberHomeAdaptiveMetrics()
    val topPadding = detailContentTopPadding() +
        if (adaptiveMetrics.isLargeScreen) 18.dp else 0.dp

    fun installedIds(type: WidgetAppearanceVariant): IntArray = manager.getAppWidgetIds(widgetProviderComponent(context, type))
    val widgetTypes = ActiveWidgetAppearanceVariants
    val pagerState = rememberPagerState { widgetTypes.size }
    val listState = rememberLazyListState()
    val selectedPage by remember(pagerState) {
        derivedStateOf { pagerState.settledPage.coerceIn(widgetTypes.indices) }
    }
    val selectedType = widgetTypes[selectedPage]
    val currentPreviewBounds = previewBounds[selectedType] ?: Rect.Zero
    val lightReady = lightRenderer != null && lightSnapshot?.first == selectedType.key &&
        !pagerState.isScrollInProgress && editRequest == null && listState.firstVisibleItemIndex == 0 &&
        !currentPreviewBounds.isEmpty && !lightReceiverBounds.isEmpty
    val lightAnimation = rememberCardLightAnimation(lightReady, selectedType.key)
    val lightSheen: () -> Brush? = remember {
        val wash = Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x1AFFFFFF)))
        val draw: () -> Brush? = { wash }
        draw
    }
    // Reuse the exact rendered previews already displayed by the pager. A pin request without
    // EXTRA_APPWIDGET_PREVIEW can produce an empty confirmation sheet on the current launcher.
    val widgetPreviews = remember { mutableStateMapOf<WidgetAppearanceVariant, RemoteViews>() }

    fun pinStandardWidget(type: WidgetAppearanceVariant) {
        try {
            val preview = widgetPinPreview(context, type, widgetPreviews[type])
            val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
            requestWidgetPin(context, widgetProviderComponent(context, type), extras)
        } catch (error: Exception) {
            android.util.Log.e("WidgetPreview", "Unable to prepare pin preview for ${type.key}", error)
            Toast.makeText(context, strings.getString(R.string.widget_preview_generate_failed), Toast.LENGTH_LONG).show()
        }
    }

    lateinit var launchVendorWidgetPin: (WidgetAppearanceVariant, Boolean) -> Unit
    val vendorPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val retryVariant = pendingPermissionVariant
        pendingPermissionVariant = null
        if (retryVariant != null) {
            launchVendorWidgetPin(retryVariant, false)
        }
    }
    launchVendorWidgetPin = { type, allowPermissionPrompt ->
        val bridge = vendorBridge
        if (bridge == null) {
            pinStandardWidget(type)
        } else {
            val labels = bridge.labels
            when (bridge.requestPin(context, type)) {
                VendorWidgetPinResult.REQUESTED -> Unit
                VendorWidgetPinResult.PERMISSION_REQUIRED -> {
                    Toast.makeText(
                        context,
                        strings.getString(labels.permissionRequiredRes),
                        Toast.LENGTH_LONG
                    ).show()
                    if (allowPermissionPrompt) {
                        val launched = bridge.permissionIntents(context).any { intent ->
                            try {
                                pendingPermissionVariant = type
                                vendorPermissionLauncher.launch(intent)
                                true
                            } catch (_: ActivityNotFoundException) {
                                pendingPermissionVariant = null
                                false
                            } catch (_: SecurityException) {
                                pendingPermissionVariant = null
                                false
                            }
                        }
                        if (!launched) {
                            showManualWidgetHelp = true
                        }
                    }
                }
                VendorWidgetPinResult.UNAVAILABLE -> {
                    if (manager.isRequestPinAppWidgetSupported) {
                        Toast.makeText(
                            context,
                            strings.getString(labels.fallbackStandardRes),
                            Toast.LENGTH_SHORT
                        ).show()
                        pinStandardWidget(type)
                    } else {
                        Toast.makeText(
                            context,
                            strings.getString(labels.unavailableRes),
                            Toast.LENGTH_LONG
                        ).show()
                        showManualWidgetHelp = true
                    }
                }
            }
        }
    }

    suspend fun reload() {
        appearances = repository.all()
    }

    fun refresh(type: WidgetAppearanceVariant) {
        WidgetUpdates.refreshAsync(context, manager, type, installedIds(type))
    }

    fun applyLocalDefaultAppearance(
        type: WidgetAppearanceVariant,
        transform: (WidgetAppearanceEntity) -> WidgetAppearanceEntity
    ): WidgetAppearanceEntity {
        val next = updateWidgetDefaultAppearance(
            current = widgetAppearanceForType(appearances, type, WidgetDefaultAppearanceId),
            type = type,
            transform = transform
        )
        appearances = appearances.filterNot {
            it.variant == next.variant && it.appWidgetId == next.appWidgetId
        } + next
        return next
    }

    fun saveDefault(
        type: WidgetAppearanceVariant,
        transform: (WidgetAppearanceEntity) -> WidgetAppearanceEntity
    ) {
        val next = applyLocalDefaultAppearance(type, transform)
        scope.launch {
            repository.save(next)
            reload()
            refresh(next.type)
        }
    }

    fun previewDefault(
        type: WidgetAppearanceVariant,
        transform: (WidgetAppearanceEntity) -> WidgetAppearanceEntity
    ) {
        applyLocalDefaultAppearance(type, transform)
    }

    LaunchedEffect(Unit) {
        widgetTypes.forEach { repository.reconcile(it, installedIds(it)) }
        reload()
    }
    LaunchedEffect(editRequest != null) {
        latestEditorVisibilityChange.value(editRequest != null)
    }
    DisposableEffect(Unit) {
        onDispose { latestEditorVisibilityChange.value(false) }
    }
    val currentId = WidgetDefaultAppearanceId
    val current = widgetAppearanceForType(appearances, selectedType, currentId)
    val darkPage = appUsesDarkTheme(state.config)
    val hasWallpaper = current.enabled && current.wallpaperUri != null
    val hasBackgroundImage = current.wallpaperUri != null
    val backgroundEnabled = current.enabled && hasBackgroundImage

    Box(Modifier.fillMaxSize().onGloballyPositioned { lightOrigin = it.positionInWindow() }) {
        lightRenderer?.invoke(NativeCardLightRequest(
            bitmap = lightSnapshot?.takeIf { it.first == selectedType.key }?.second,
            cardBounds = { currentPreviewBounds.translate(-lightOrigin.x, -lightOrigin.y) },
            strength = { lightAnimation.opacity.value },
            modifier = Modifier.matchParentSize(),
            cornerRadius = if (selectedType == WidgetAppearanceVariant.COURSES_SQUARE) 16.dp else 18.dp,
            receiverBounds = { lightReceiverBounds.translate(-lightOrigin.x, -lightOrigin.y) },
            revealProgress = { lightAnimation.reveal.value },
            projectionDepth = with(LocalDensity.current) {
                widgetLightProjectionDepth(currentPreviewBounds, lightReceiverBounds, 16.dp.toPx()).toDp()
            },
            fitToCardWidth = true
        ))
        SleepDownSecondaryPageList(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentTopPadding = topPadding,
            contentBottomPadding = detailContentBottomPadding(),
            horizontalPadding = 0.dp,
            sectionSpacing = null,
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WidgetPreviewCarousel(
                        widgetTypes = widgetTypes,
                        pagerState = pagerState,
                        appearances = appearances,
                        state = state,
                        adaptiveMetrics = adaptiveMetrics,
                        editorSourceHandedOff = editorSourceHandedOff,
                        captureForLight = lightRenderer != null,
                        onPreviewBoundsChanged = { type, bounds -> previewBounds[type] = bounds },
                        onRemoteViewsReady = { type, views -> widgetPreviews[type] = views },
                        onLightBitmap = { type, bitmap -> lightSnapshot = type.key to bitmap },
                    )
                    ProjectPagerIndicator(
                        pagerState = pagerState,
                        pageCount = widgetTypes.size,
                        backdrop = backdrop
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                            .onGloballyPositioned { lightReceiverBounds = it.boundsInWindow() },
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    Box(Modifier.weight(1f)) {
                        LiquidMenuButton(
                            backdrop = backdrop,
                            label = stringResource(R.string.widget_add_to_home),
                            onClick = {
                                if (pagerState.isScrollInProgress || pagerState.currentPage != selectedPage) return@LiquidMenuButton
                                if (vendorBridge != null) {
                                    showVendorWidgetPopup = !showVendorWidgetPopup
                                } else if (requiresManualWidgetPin(android.os.Build.BRAND, android.os.Build.MANUFACTURER)) {
                                    showManualWidgetHelp = true
                                } else {
                                    pinStandardWidget(selectedType)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textColorOverride = Color.White,
                            surfaceColorOverride = controlAccentColor(Color(0xFF0A84FF)).copy(alpha = 0.72f)
                        )
                        if (vendorBridge != null) {
                            val labels = vendorBridge.labels
                            val popupSummary = stringResource(
                                if (vendorSoftGlass) labels.itemSummaryGlassRes
                                else labels.itemSummaryRes
                            )
                            val manualLabel = stringResource(R.string.widget_manual_add_title)
                            val vendorMenuItems = remember(vendorBridge, selectedType, vendorSoftGlass, popupSummary, manualLabel) {
                                vendorBridge.supportedVariants.map { variant ->
                                    SleepDownLiquidMenuItem(
                                        key = "vendor_${variant.key}",
                                        text = strings.getString(labels.variantLabelRes(variant)),
                                        summary = popupSummary,
                                        accent = variant == selectedType,
                                        onClick = { launchVendorWidgetPin(variant, true) }
                                    )
                                } + SleepDownLiquidMenuItem(
                                    key = "vendor_manual_guide",
                                    text = manualLabel,
                                    onClick = { showManualWidgetHelp = true }
                                )
                            }
                            SleepDownLiquidCascadingPopup(
                                show = showVendorWidgetPopup,
                                items = vendorMenuItems,
                                onDismissRequest = { showVendorWidgetPopup = false },
                                backdrop = backdrop,
                                config = state.config,
                                horizontalSafeInset = 16.dp,
                                morphFromAnchor = true,
                                alignment = CouiPopupAlign.Start,
                                positionProvider = CouiPopupDefaults.DropdownPositionProvider
                            )
                        }
                    }
                    LiquidMenuButton(
                        backdrop = backdrop,
                        label = stringResource(R.string.widget_custom_background),
                    onClick = {
                        if (pagerState.isScrollInProgress || pagerState.currentPage != selectedPage) return@LiquidMenuButton
                            editorSourceHandedOff = false
                            editRequest = WidgetEditRequest(
                                current,
                                current.wallpaperUri?.let(Uri::parse),
                                currentPreviewBounds
                            )
                        },
                        modifier = Modifier.weight(1f),
                        textColorOverride = if (darkPage) Color.White else Color.Black,
                        surfaceColorOverride = if (darkPage) {
                            Color(0xFF4A4A4F).copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.74f)
                        },
                        lightBackdrop = lightRenderer != null,
                        surfaceSheen = lightSheen.takeIf { lightRenderer != null }
                    )
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                GlassPreferenceSection(stringResource(R.string.widget_current_section)) {
                key(selectedType.key) {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = stringResource(R.string.widget_use_custom_bg),
                        subtitle = if (!hasBackgroundImage) stringResource(R.string.widget_use_custom_bg_empty) else stringResource(R.string.widget_use_custom_bg_desc),
                        checked = backgroundEnabled,
                        backdrop = backdrop,
                        enabled = hasBackgroundImage,
                        onCheckedChange = { enabled ->
                            val targetType = selectedType
                            appearances = appearances.map { if (it.variant == targetType.key) it.copy(enabled = enabled) else it }
                            scope.launch {
                                repository.setBackgroundEnabled(targetType, enabled)
                                reload()
                                refresh(targetType)
                            }
                        }
                    )
                    SettingsDivider()
                    WidgetSliderRow(
                        title = stringResource(R.string.widget_wallpaper_blur),
                        valueText = "${(current.blurDp * 10f).toInt()}%",
                        value = current.blurDp / 10f,
                        range = 0f..1f,
                        backdrop = backdrop,
                        enabled = hasWallpaper,
                        onLive = { value ->
                            previewDefault(selectedType) { it.copy(blurDp = value * 10f) }
                        },
                        onCommit = {
                            val value = it
                            saveDefault(selectedType) { appearance ->
                                appearance.copy(blurDp = value * 10f)
                            }
                        }
                    )
                    WidgetSliderRow(
                        title = stringResource(R.string.widget_wallpaper_brightness),
                        valueText = "${(current.brightness * 100).toInt()}%",
                        value = current.brightness,
                        range = 0.35f..1f,
                        backdrop = backdrop,
                        enabled = hasWallpaper,
                        onLive = { value ->
                            previewDefault(selectedType) { it.copy(brightness = value) }
                        },
                        onCommit = {
                            val value = it
                            saveDefault(selectedType) { appearance ->
                                appearance.copy(brightness = value)
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = stringResource(R.string.widget_reset_default),
                        subtitle = stringResource(R.string.widget_reset_default_desc),
                        buttonText = stringResource(R.string.widget_reset_button),
                        iconRes = R.drawable.ic_refresh,
                        backdrop = backdrop,
                        onClick = {
                            val targetType = selectedType
                            scope.launch {
                                repository.reset(targetType, currentId)
                                reload()
                                refresh(targetType)
                            }
                        }
                    )
                }
                }
                }
                }
            }
            if (vendorBridge != null) {
                val labels = vendorBridge.labels
                item {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GlassPreferenceSection(stringResource(labels.sectionTitleRes)) {
                            SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                                SettingsInfoRow(
                                    title = stringResource(
                                        if (vendorSoftGlass) labels.infoTitleGlassRes
                                        else labels.infoTitleRes
                                    ),
                                    body = stringResource(
                                        if (vendorSoftGlass) labels.infoBodyGlassRes
                                        else labels.infoBodyRes
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        editRequest?.let { request ->
            WidgetWallpaperEditor(
                request = request,
                state = state,
                backdrop = backdrop,
                onSourceHandoff = { editorSourceHandedOff = true },
                onCancel = {
                    editorSourceHandedOff = false
                    editRequest = null
                },
                onSave = { draft, pickedUri, pickedBitmap, cleared ->
                    scope.launch {
                        if (cleared) {
                            repository.save(
                                draft.copy(
                                    enabled = false,
                                    wallpaperUri = null,
                                    sourceWidth = null,
                                    sourceHeight = null,
                                    centerX = 0.5f,
                                    centerY = 0.5f,
                                    scale = 1f
                                )
                            )
                            reload()
                            refresh(draft.type)
                            editorSourceHandedOff = false
                            editRequest = null
                            return@launch
                        }
                        val savedUri = withContext(Dispatchers.IO) {
                            if (pickedUri != null && pickedUri.toString() != request.appearance.wallpaperUri) {
                                pickedBitmap?.let { repository.persistSelectedBitmap(it) }
                                    ?: repository.persistSelectedImage(pickedUri)
                            } else pickedUri
                        }
                        val source = savedUri ?: run {
                            Toast.makeText(context, strings.getString(R.string.widget_image_process_failed), Toast.LENGTH_SHORT).show()
                            editorSourceHandedOff = false
                            editRequest = null
                            return@launch
                        }
                        repository.save(draft.copy(wallpaperUri = source.toString(), enabled = true))
                        reload()
                        refresh(draft.type)
                        editorSourceHandedOff = false
                        editRequest = null
                    }
                }
            )
        }
    }
}

@Composable
private fun WidgetPreviewCarousel(
    widgetTypes: List<WidgetAppearanceVariant>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    appearances: List<WidgetAppearanceEntity>,
    state: AppState,
    adaptiveMetrics: com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics,
    editorSourceHandedOff: Boolean,
    captureForLight: Boolean,
    onPreviewBoundsChanged: (WidgetAppearanceVariant, Rect) -> Unit,
    onRemoteViewsReady: (WidgetAppearanceVariant, RemoteViews) -> Unit,
    onLightBitmap: (WidgetAppearanceVariant, Bitmap) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = if (adaptiveMetrics.isLargeScreen) {
            minOf(maxWidth, 392.dp)
        } else {
            maxWidth * 0.84f
        }
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardWidth),
            contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
            pageSpacing = 4.dp,
            beyondViewportPageCount = (widgetTypes.size - 1).coerceAtLeast(0),
            key = { page -> widgetTypes[page].key },
            modifier = Modifier.fillMaxWidth().height(252.dp)
        ) { page ->
            val type = widgetTypes[page]
            val appearance = widgetAppearanceForType(appearances, type)
            val relative = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
            val offset = abs(relative).coerceAtMost(1f)
            val scale = 1f - offset * 0.07f
            Column(
                Modifier
                    .width(cardWidth)
                    .height(252.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - offset * 0.08f
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val placeholderSize = canonicalWidgetPreviewSize(type)
                val previewSlot = if (adaptiveMetrics.isLargeScreen) {
                    if (type == WidgetAppearanceVariant.WEEK_SCHEDULE) {
                        Modifier.requiredSize(280.dp, 210.dp)
                    } else {
                        Modifier.requiredSize(
                            placeholderSize.widthDp.dp,
                            placeholderSize.heightDp.dp
                        )
                    }
                } else {
                    Modifier
                        .fillMaxWidth(
                            when (type) {
                                WidgetAppearanceVariant.COURSES_SQUARE -> 0.50f
                                WidgetAppearanceVariant.WEEK_SCHEDULE -> 0.83f
                                else -> 1f
                            }
                        )
                        .aspectRatio(type.canonicalAspect)
                }
                Box(previewSlot) {
                    WidgetRemoteViewsPreview(
                        type,
                        appearance,
                        state,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                if (!editorSourceHandedOff || page != pagerState.currentPage) {
                                    drawContent()
                                }
                            },
                        useParentSize = true,
                        onBoundsChanged = { onPreviewBoundsChanged(type, it) },
                        onRemoteViewsReady = { onRemoteViewsReady(type, it) },
                        captureForLight = captureForLight && page == pagerState.currentPage,
                        onLightBitmap = { onLightBitmap(type, it) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(widgetVariantTitleRes(type)), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun widgetVariantTitleRes(type: WidgetAppearanceVariant): Int = when (type) {
    WidgetAppearanceVariant.COURSES_LARGE -> R.string.widget_today_courses_name
    WidgetAppearanceVariant.COURSES_SQUARE -> R.string.widget_variant_courses_square
    WidgetAppearanceVariant.TODAY_TOMORROW -> R.string.widget_today_tomorrow_name
    WidgetAppearanceVariant.WEEK_SCHEDULE -> R.string.widget_week_schedule_name
    WidgetAppearanceVariant.TODAY_ASSISTANT -> R.string.widget_today_assistant_name
}

@Composable
private fun WidgetSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    backdrop: Backdrop?,
    enabled: Boolean = true,
    onLive: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.36f }
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium)
            Text(valueText, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (backdrop != null) {
            Box(Modifier.fillMaxWidth()) {
                LiquidSlider(
                    value = { value },
                    onPreviewValueChange = onLive,
                    onPreviewModeChange = {},
                    onCommit = onCommit,
                    valueRange = range,
                    visibilityThreshold = 0.005f,
                    backdrop = backdrop,
                    accentTint = com.xiaomanjun.sleepdownschedule.ui.material.personalizedAccentColorOrNull(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!enabled) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .zIndex(2f)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent().changes.forEach { it.consume() }
                                    }
                                }
                            }
                    )
                }
            }
        } else {
            LiquidControlSlider(
                value = value,
                onValueChange = onCommit,
                onLiveValueChange = onLive,
                valueRange = range,
                backdrop = null,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
