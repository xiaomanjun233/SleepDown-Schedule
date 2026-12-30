package com.xiaomanjun.sleepdownschedule.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.renderWidget
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.widgetWeather
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import androidx.compose.ui.draw.clip
import com.itos.coui.shape.CouiShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class WidgetLightCaptureState { var active = false }

@Composable
internal fun WidgetRemoteViewsPreview(
    type: WidgetAppearanceVariant,
    appearance: WidgetAppearanceEntity,
    state: AppState,
    modifier: Modifier = Modifier,
    fillFraction: Float = if (type == WidgetAppearanceVariant.COURSES_SQUARE) 0.50f else 1f,
    preserveCanonicalSize: Boolean = false,
    useParentSize: Boolean = false,
    transparentBackground: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onReady: () -> Unit = {},
    onRemoteViewsReady: (RemoteViews) -> Unit = {},
    captureForLight: Boolean = false,
    onLightBitmap: (Bitmap) -> Unit = {}
) {
    val context = LocalContext.current
    val renderSize = remember(type) { canonicalWidgetPreviewSize(type) }
    val systemUiMode = androidx.compose.ui.platform.LocalConfiguration.current.uiMode
    var remoteViews by remember(type) { mutableStateOf<RemoteViews?>(null) }
    val latestOnReady = rememberUpdatedState(onReady)
    val latestOnRemoteViewsReady = rememberUpdatedState(onRemoteViewsReady)
    val latestCaptureForLight = rememberUpdatedState(captureForLight)
    val latestOnLightBitmap = rememberUpdatedState(onLightBitmap)
    val lightCapture = remember(type) { WidgetLightCaptureState() }
    val vendorSoftGlass = remember(context) {
        context.vendorWidgetBridgeOrNull()?.softGlassEnabled == true
    }
    LaunchedEffect(type, appearance, state, transparentBackground, systemUiMode, vendorSoftGlass) {
        // Slider/crop gestures can emit dozens of appearance snapshots per second. Keep the
        // last valid preview on screen and collapse that burst into one expensive bitmap pass.
        if (remoteViews != null) delay(90)
        val rendered = runCatching {
            withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                val views = renderWidget(
                    appContext, type, state, appearance, renderSize,
                    widgetWeather(appContext, type), transparentBackground,
                    softGlass = vendorSoftGlass,
                    useSystemBackgroundId = vendorSoftGlass
                )
                if (type == WidgetAppearanceVariant.WEEK_SCHEDULE) return@withContext views to null
                if (transparentBackground) {
                    val root = when (type) {
                        WidgetAppearanceVariant.TODAY_ASSISTANT -> R.id.widget_agent_root
                        WidgetAppearanceVariant.TODAY_TOMORROW -> R.id.widget_tt_root
                        else -> R.id.widget_root
                    }
                    val background = when (type) {
                        WidgetAppearanceVariant.TODAY_ASSISTANT -> R.id.widget_agent_background_image
                        WidgetAppearanceVariant.TODAY_TOMORROW -> R.id.widget_tt_background_image
                        else -> R.id.widget_background_image
                    }
                    if (vendorSoftGlass) {
                        views.setInt(android.R.id.background, "setBackgroundColor", android.graphics.Color.TRANSPARENT)
                    }
                    views.setInt(root, "setBackgroundColor", android.graphics.Color.TRANSPARENT)
                    views.setViewVisibility(background, android.view.View.GONE)
                }
                // Keep the wallpaper and foreground in the same RemoteViews hierarchy. Course
                // surfaces belong to the real rows/cells, while the bitmap owns only the wallpaper.
                views to null
            }
        }
        rendered.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        rendered.onSuccess { (views, _) ->
            remoteViews = views
            latestOnRemoteViewsReady.value(views)
            latestOnReady.value()
        }.onFailure {
            android.util.Log.e("WidgetPreview", "Failed to render ${type.key} preview", it)
        }
    }
    val density = LocalDensity.current
    val logicalCornerRadius = if (type == WidgetAppearanceVariant.COURSES_SQUARE) 16.dp else 18.dp
    val previewFrame = if (useParentSize) {
        Modifier.fillMaxSize()
    } else if (preserveCanonicalSize) {
        Modifier.requiredSize(renderSize.widthDp.dp, renderSize.heightDp.dp)
    } else {
        Modifier
            .fillMaxWidth(fillFraction)
            .aspectRatio(type.canonicalAspect)
    }
    BoxWithConstraints(
        modifier = modifier
            .then(previewFrame)
            .onGloballyPositioned { onBoundsChanged(it.boundsInWindow(clipBounds = false)) }
            .clip(CouiShape(logicalCornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        val scale = with(density) {
            (maxWidth.toPx() / renderSize.widthDp.dp.toPx()).coerceAtLeast(0.1f)
        }
        key(type) { AndroidView(
            factory = { viewContext ->
                FrameLayout(viewContext).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    clipToOutline = false
                    clipChildren = true
                }
            },
            update = { host ->
                val remote = remoteViews ?: return@AndroidView
                val remoteChanged = host.tag !== remote
                val becameLightSource = captureForLight && !lightCapture.active
                lightCapture.active = captureForLight
                if (remoteChanged) {
                    runCatching {
                        if (host.childCount == 1 && (host.tag as? RemoteViews)?.layoutId == remote.layoutId) {
                            remote.reapply(host.context, host.getChildAt(0))
                        } else {
                            val view = remote.apply(host.context, host)
                            host.removeAllViews()
                            host.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                        host.tag = remote
                    }.onFailure {
                        android.util.Log.e("WidgetPreview", "Failed to apply ${type.key} preview", it)
                    }
                }
                if (captureForLight && (remoteChanged || becameLightSource)) {
                    host.doOnLayout {
                        if (latestCaptureForLight.value && host.tag === remote && host.width > 0 && host.height > 0) {
                            runCatching {
                                val pixels = Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888)
                                host.draw(AndroidCanvas(pixels))
                                latestOnLightBitmap.value(pixels)
                            }.onFailure { android.util.Log.w("WidgetPreview", "Cannot capture widget card light", it) }
                        }
                    }
                }
            },
            modifier = Modifier
                .requiredSize(renderSize.widthDp.dp, renderSize.heightDp.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) }
    }
}
