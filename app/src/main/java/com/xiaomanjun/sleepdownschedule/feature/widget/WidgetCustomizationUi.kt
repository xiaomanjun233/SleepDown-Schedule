package com.xiaomanjun.sleepdownschedule.feature.widget

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidControlSlider
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidMenuButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCardLightRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCardLightRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.rememberCardLightAnimation
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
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
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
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
    var showManualWidgetHelp by remember { mutableStateOf(false) }
    if (showManualWidgetHelp) {
        LiquidAlertDialog(
            title = "手动添加方法",
            message = "返回桌面并长按空白处，进入「小组件」或「添加小部件」，在「安卓小部件」中找到 SleepDown，选择「今日课程 2×2」等组件即可添加。不同桌面版本的入口名称可能略有差异。",
            actions = listOf(LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary, onClick = { showManualWidgetHelp = false })), config = state.config,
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

    suspend fun reload() {
        appearances = repository.all()
    }

    fun refresh(type: WidgetAppearanceVariant) {
        WidgetUpdates.refreshAsync(context, manager, type, installedIds(type))
    }

    fun latestAppearance(type: WidgetAppearanceVariant, appWidgetId: Int): WidgetAppearanceEntity =
        appearances.firstOrNull {
            it.variant == type.key && it.appWidgetId == appWidgetId
        } ?: WidgetAppearanceEntity.defaults(type, appWidgetId)

    fun saveDefault(
        type: WidgetAppearanceVariant,
        transform: (WidgetAppearanceEntity) -> WidgetAppearanceEntity
    ) {
        val next = updateWidgetDefaultAppearance(
            current = latestAppearance(type, WidgetDefaultAppearanceId),
            type = type,
            transform = transform
        )
        appearances = appearances.filterNot {
            it.variant == next.variant && it.appWidgetId == next.appWidgetId
        } + next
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
        val next = updateWidgetDefaultAppearance(
            current = latestAppearance(type, WidgetDefaultAppearanceId),
            type = type,
            transform = transform
        )
        appearances = appearances.filterNot {
            it.variant == next.variant && it.appWidgetId == next.appWidgetId
        } + next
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
    val hasBackgroundImage = appearances.any { it.variant == selectedType.key && it.wallpaperUri != null }
    val backgroundEnabled = current.enabled || appearances.any {
        it.variant == selectedType.key && it.enabled && it.wallpaperUri != null
    }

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
            sectionSpacing = if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_COUI_SETTINGS) null else 14.dp,
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top =
                        if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_COUI_SETTINGS) 16.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                        onBoundsChanged = {
                                            previewBounds[type] = it
                                        },
                                        onRemoteViewsReady = { widgetPreviews[type] = it },
                                        captureForLight = lightRenderer != null && page == pagerState.currentPage,
                                        onLightBitmap = { lightSnapshot = type.key to it }
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(type.displayName, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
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
                    LiquidMenuButton(
                        backdrop = backdrop,
                        label = "添加到桌面",
                        onClick = {
                            if (requiresManualWidgetPin(android.os.Build.BRAND, android.os.Build.MANUFACTURER)) {
                                showManualWidgetHelp = true
                            } else {
                                try {
                                    val preview = widgetPinPreview(context, selectedType, widgetPreviews[selectedType])
                                    val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
                                    requestWidgetPin(context, widgetProviderComponent(context, selectedType), extras)
                                } catch (error: Exception) {
                                    android.util.Log.e("WidgetPreview", "Unable to prepare pin preview for ${selectedType.key}", error)
                                    Toast.makeText(context, "小组件预览生成失败，请稍后重试", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        textColorOverride = Color.White,
                        surfaceColorOverride = controlAccentColor(Color(0xFF0A84FF)).copy(alpha = 0.72f)
                    )
                    LiquidMenuButton(
                        backdrop = backdrop,
                        label = "自定义背景",
                        onClick = {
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
                GlassPreferenceSection("当前组件") {
                key(selectedType.key) {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = "使用自定义背景",
                        subtitle = if (!hasBackgroundImage) "请先选择一张背景图片" else "同步控制桌面同类小组件；关闭后保留各自图片与取景",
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
                        title = "壁纸模糊度",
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
                        title = "壁纸亮度",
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
                        title = "恢复默认",
                        subtitle = "清除当前组件类型的背景",
                        buttonText = "恢复",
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
        }

        editRequest?.let { request ->
            WidgetWallpaperEditor(
                request = request,
                state = state,
                config = state.config,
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
                            Toast.makeText(context, "图片处理失败，请重新选择", Toast.LENGTH_SHORT).show()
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
            Text(title, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.Medium)
            Text(valueText, style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body2,
                color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary)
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
