package com.xiaomanjun.sleepdownschedule.feature.widget

import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperCropState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperSourceSize
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.feature.home.WallpaperGestureCanvas
import com.xiaomanjun.sleepdownschedule.feature.home.WallpaperHeaderButton
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WidgetEditRequest(
    val appearance: WidgetAppearanceEntity,
    val sourceUri: Uri?,
    val sourceBounds: Rect
)

@Composable
internal fun WidgetWallpaperEditor(
    request: WidgetEditRequest,
    state: AppState,
    backdrop: Backdrop?,
    onSourceHandoff: () -> Unit,
    onCancel: () -> Unit,
    onSave: (WidgetAppearanceEntity, Uri?, Bitmap?, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember(request) { mutableStateOf(request.sourceUri) }
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var sourceSize by remember(uri) { mutableStateOf<WallpaperSourceSize?>(null) }
    var sourceLoading by remember(uri) { mutableStateOf(uri != null) }
    var cleared by remember(request) { mutableStateOf(request.sourceUri == null) }
    var crop by remember(request) {
        mutableStateOf(WallpaperCropState(request.appearance.centerX, request.appearance.centerY, request.appearance.scale))
    }
    val progress = remember { Animatable(0f) }
    val adaptiveMetrics = rememberHomeAdaptiveMetrics()
    var editorHostOrigin by remember { mutableStateOf(Offset.Zero) }
    var closing by remember { mutableStateOf(false) }
    var sourceReplicaReady by remember { mutableStateOf(false) }
    var returnToEditedAppearance by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { selected ->
        if (selected != null) {
            uri = selected
            cleared = false
            crop = WallpaperCropState()
        }
    }
    val morphEasing = remember { androidx.compose.animation.core.CubicBezierEasing(0.22f, 0.72f, 0.18f, 1f) }
    LaunchedEffect(sourceReplicaReady) {
        if (sourceReplicaReady) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            onSourceHandoff()
            androidx.compose.runtime.withFrameNanos { }
            progress.animateTo(1f, tween(460, easing = morphEasing))
        }
    }
    fun closeThen(commitEditedAppearance: Boolean = false, action: () -> Unit) {
        if (closing) return
        closing = true
        returnToEditedAppearance = commitEditedAppearance
        scope.launch {
            progress.animateTo(0f, tween(400, easing = morphEasing))
            action()
        }
    }
    LaunchedEffect(uri) {
        val source = uri
        sourceLoading = source != null
        val loaded = if (source == null) null else withContext(Dispatchers.IO) {
            loadWallpaperSource(context.applicationContext, source, 1800)
        }
        bitmap = loaded?.bitmap
        sourceSize = loaded?.sourceSize
        sourceLoading = false
    }
    val loadedBitmap = bitmap
    DisposableEffect(loadedBitmap) {
        onDispose { loadedBitmap?.recycle() }
    }
    androidx.activity.compose.BackHandler(enabled = !closing) { closeThen(action = onCancel) }
    val p = progress.value.coerceIn(0f, 1f)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .zIndex(300f)
            .onGloballyPositioned { editorHostOrigin = it.positionInWindow() }
            .background(Color.Black.copy(alpha = 0.92f * p))
    ) {
        val density = LocalDensity.current
        val ratio = request.appearance.type.canonicalAspect
        val availableHeight = (maxHeight - if (adaptiveMetrics.isLargeScreen) 284.dp else 240.dp)
            .coerceAtLeast(260.dp)
        val widthFraction = when {
            !adaptiveMetrics.isLargeScreen ->
                if (request.appearance.type == WidgetAppearanceVariant.COURSES_SQUARE) 0.68f else 0.88f
            request.appearance.type == WidgetAppearanceVariant.COURSES_SQUARE -> 0.56f
            else -> 0.78f
        }
        val largeScreenWidthCap = when (request.appearance.type) {
            // Preview at the exact RemoteViews design size on large screens. It may scale down
            // when space is tight, but must never be enlarged to fill a tablet pane.
            WidgetAppearanceVariant.COURSES_SQUARE -> 168.dp
            WidgetAppearanceVariant.COURSES_LARGE,
            WidgetAppearanceVariant.TODAY_TOMORROW,
            WidgetAppearanceVariant.WEEK_SCHEDULE,
            WidgetAppearanceVariant.TODAY_ASSISTANT -> 336.dp
        }
        val desiredWidth = minOf(
            maxWidth * widthFraction,
            availableHeight * ratio,
            if (adaptiveMetrics.isLargeScreen) largeScreenWidthCap else maxWidth
        ).coerceAtLeast(
            if (request.appearance.type == WidgetAppearanceVariant.COURSES_SQUARE) 140.dp else 210.dp
        )
        val desiredHeight = desiredWidth / ratio
        val validSourceBounds = request.sourceBounds.width > 8f && request.sourceBounds.height > 8f
        val startLeft = if (validSourceBounds) {
            with(density) { (request.sourceBounds.left - editorHostOrigin.x).toDp() }
        } else {
            (maxWidth - desiredWidth) / 2
        }
        val startTop = if (validSourceBounds) {
            with(density) { (request.sourceBounds.top - editorHostOrigin.y).toDp() }
        } else {
            (maxHeight - desiredHeight) / 2
        }
        val startWidth = if (validSourceBounds) with(density) { request.sourceBounds.width.toDp() } else desiredWidth
        val startHeight = if (validSourceBounds) with(density) { request.sourceBounds.height.toDp() } else desiredHeight
        val targetLeft = (maxWidth - desiredWidth) / 2
        val targetTop = (maxHeight - desiredHeight) / 2
        val cardLeft = startLeft + (targetLeft - startLeft) * p
        val cardTop = startTop + (targetTop - startTop) * p
        val cardWidth = startWidth + (desiredWidth - startWidth) * p
        val cardHeight = startHeight + (desiredHeight - startHeight) * p
        val sourceCorner = if (request.appearance.type == WidgetAppearanceVariant.COURSES_SQUARE) 16.dp else 18.dp
        val cardCorner = sourceCorner + (24.dp - sourceCorner) * p
        val editorAppearance = request.appearance.copy(
            enabled = uri != null,
            wallpaperUri = uri?.toString(),
            centerX = crop.centerX,
            centerY = crop.centerY,
            scale = crop.scale,
            sourceWidth = sourceSize?.width ?: bitmap?.width,
            sourceHeight = sourceSize?.height ?: bitmap?.height
        )
        Box(
            modifier = Modifier
                .offset(cardLeft, cardTop)
                .size(cardWidth, cardHeight)
                .graphicsLayer {
                    shadowElevation = 30.dp.toPx() * p
                    shape = RoundedRectangle(cardCorner)
                    clip = true
                }
                .background(Color(0xFF1C1C1E).copy(alpha = p)),
            contentAlignment = Alignment.Center
        ) {
            val source = bitmap
            val editorAlpha = if (source != null) {
                ((p - 0.16f) / 0.36f).coerceIn(0f, 1f)
            } else {
                ((p - 0.34f) / 0.30f).coerceIn(0f, 1f)
            }
            WidgetRemoteViewsPreview(
                type = request.appearance.type,
                appearance = if (returnToEditedAppearance) editorAppearance else request.appearance,
                state = state,
                fillFraction = 1f,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = 1f - editorAlpha
                },
                onReady = { sourceReplicaReady = true }
            )
            if (source != null) {
                WallpaperGestureCanvas(
                    bitmap = source,
                    cropState = crop,
                    enabled = false,
                    onCropChange = { crop = it },
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = editorAlpha }
                )
                WidgetRemoteViewsPreview(
                    type = request.appearance.type,
                    // Keep the background transparent, but render the foreground with
                    // the same sampled colors that the actual widget will use.
                    appearance = editorAppearance,
                    state = state,
                    fillFraction = 1f,
                    transparentBackground = true,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = 0.72f * editorAlpha
                    }
                )
                WallpaperGestureCanvas(
                    bitmap = source,
                    cropState = crop,
                    enabled = p > 0.97f && !closing,
                    onCropChange = { crop = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.001f * editorAlpha }
                )
            } else {
                WidgetRemoteViewsPreview(
                    type = request.appearance.type,
                    appearance = request.appearance.copy(enabled = false, wallpaperUri = null),
                    state = state,
                    fillFraction = 1f,
                    transparentBackground = true,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = 0.72f * editorAlpha
                    }
                )
                Text(
                    stringResource(R.string.widget_editor_pick_prompt),
                    color = Color.White.copy(alpha = 0.66f * editorAlpha)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
                .height(92.dp)
                .graphicsLayer { alpha = ((p - 0.5f) / 0.34f).coerceIn(0f, 1f) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            WallpaperHeaderButton(stringResource(R.string.action_cancel), backdrop, Color(0xFF4A4A4F).copy(alpha = 0.78f), !closing) {
                closeThen(action = onCancel)
            }
            Text(
                text = stringResource(R.string.widget_editor_title),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            WallpaperHeaderButton(
                stringResource(R.string.action_done),
                backdrop,
                controlAccentColor(Color(0xFF0A84FF)).copy(alpha = 0.84f),
                !closing && !sourceLoading && (uri == null || bitmap != null)
            ) {
                val source = uri
                val sourceBitmap = bitmap
                closeThen(commitEditedAppearance = true) {
                    onSave(
                        request.appearance.copy(
                            centerX = crop.centerX,
                            centerY = crop.centerY,
                            scale = crop.scale,
                            sourceWidth = sourceSize?.width ?: bitmap?.width,
                            sourceHeight = sourceSize?.height ?: bitmap?.height
                        ),
                        source,
                        sourceBitmap,
                        cleared
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
                .graphicsLayer { alpha = ((p - 0.64f) / 0.28f).coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                WidgetWallpaperRoundAction(stringResource(R.string.widget_editor_choose_image), R.drawable.ic_image_attachment, false, backdrop) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                WidgetWallpaperRoundAction(stringResource(R.string.widget_editor_clear_wallpaper), R.drawable.ic_trash, true, backdrop) {
                    uri = null
                    bitmap = null
                    sourceSize = null
                    crop = WallpaperCropState()
                    cleared = true
                }
            }
            Text(stringResource(R.string.widget_editor_gesture_hint), color = Color.White.copy(alpha = 0.62f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun WidgetWallpaperRoundAction(
    label: String,
    iconRes: Int,
    destructive: Boolean,
    backdrop: Backdrop?,
    onClick: () -> Unit
) {
    val surface = if (destructive) Color(0xFFFF453A).copy(alpha = 0.82f) else controlAccentColor(Color(0xFF0A84FF)).copy(alpha = 0.86f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (backdrop != null) {
            LiquidButton(
                onClick = onClick,
                backdrop = backdrop,
                modifier = Modifier.size(56.dp),
                height = 56.dp,
                contentPadding = PaddingValues(0.dp),
                surfaceColor = surface,
                blurRadius = 10.dp,
                lensHeight = 32.dp,
                lensAmount = 46.dp
            ) {
                Icon(painterResource(iconRes), contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        } else {
            Surface(
                onClick = onClick,
                modifier = Modifier.size(56.dp),
                shape = Capsule(),
                color = surface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(iconRes), contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
        Text(label, color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
    }
}
