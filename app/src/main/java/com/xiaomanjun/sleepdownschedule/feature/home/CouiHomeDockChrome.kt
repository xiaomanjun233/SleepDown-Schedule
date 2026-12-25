package com.xiaomanjun.sleepdownschedule.feature.home

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.trace
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.navigation.CouiDockBar
import com.itos.coui.navigation.CouiDockDefaults
import com.itos.coui.navigation.CouiDockItem
import com.itos.coui.navigation.CouiDockPlusStyle
import com.itos.coui.navigation.CouiDockStyle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeDockDarkFollowIntensity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeDockLightFollowIntensity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIcon
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.dockImeCompensationPx
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeDockAccent
import com.xiaomanjun.sleepdownschedule.core.ui.material.DockImportSource
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.glass.withRecordingDensity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionSourceView
import com.xiaomanjun.sleepdownschedule.transition.captureTransitionPress
import com.xiaomanjun.sleepdownschedule.core.ui.material.rememberGlowDockAccent
import com.xiaomanjun.sleepdownschedule.ui.festive.FestiveDockCapsuleTrim
import com.xiaomanjun.sleepdownschedule.ui.festive.FestiveDockPlusTrim

private class DockSourceCrop {
    var width = 0
    fun left(direction: LayoutDirection, initialWidth: Int, buttonWidth: Int): Float =
        if (direction == LayoutDirection.Rtl) 0f
        else ((width.takeIf { it > 0 } ?: initialWidth) - buttonWidth).coerceAtLeast(0).toFloat()
}

/**
 * 独立的 COUI 导航胶囊 + FAB。两个主体共享采样、材质、阴影和融球链路；
 * 加号仍复用现有菜单、返回层和位置联动，宿主负责安全区与收放时机。
 * 返回 false 表示 Android 14 以下或 renderer 创建失败，由调用方继续既有路由。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CouiHomeDock(
    selectedIndex: Int,
    dark: Boolean,
    dockDark: Boolean,
    dockForeground: Int?,
    dockSampleBrightness: Float,
    buttonHidden: Boolean,
    config: ScheduleConfigEntity,
    backdrop: CouiBackdrop,
    onSelect: (Int) -> Unit,
    onOpenMenu: (DockImportSource) -> Unit,
    onPlusPositioned: (HomeDockPlusAnchor) -> Unit = {},
    onAttachmentSettled: ((Boolean) -> Unit)? = null,
): Boolean {
    if (Build.VERSION.SDK_INT < 34) {
        android.util.Log.i("SleepDownCOUI",
            "COUI dock skipped: API ${Build.VERSION.SDK_INT} < 34; keeping the existing dock")
        return false
    }
    val renderer = remember {
        try {
            trace("SleepDown Dock.createRenderer") { CouiFloatingRenderer.pair() }
        } catch (failure: IllegalArgumentException) {
            android.util.Log.w("SleepDownCOUI", "Cannot compile the COUI Dock shader", failure)
            null
        }
    } ?: run {
        android.util.Log.w("SleepDownCOUI",
            "COUI dock skipped: renderer creation failed; keeping the existing dock")
        return false
    }
    val style = LocalHomeMaterialStyle.current
    val effectiveDark = style?.dark ?: dockDark
    val density = LocalDensity.current
    val contour = LocalCouiContourGlowEnabled.current
    val accent = LocalHomeDockAccent.current ?: rememberGlowDockAccent(config, effectiveDark)
    val foreground = (style?.foreground ?: dockForeground)?.let(::Color)
        ?: if (effectiveDark) Color.White else Color.Black
    val selectedColor = Color(accent)
    val unselectedColor = foreground.copy(alpha = 184f / 255f)
    val sampleBrightness = style?.sampleBrightness ?: dockSampleBrightness
    val dockStyle = remember(
        effectiveDark, accent, foreground, sampleBrightness, contour, density.density
    ) {
        CouiDockStyle.reference(
            dark = effectiveDark,
            selectedColor = selectedColor,
            unselectedColor = unselectedColor,
            density = density.density,
            sampleBrightness = sampleBrightness,
            contourGlowEnabled = contour,
            lightFollowLightIntensity = HomeDockLightFollowIntensity,
            // Native menu dark preset is 0.15; its 2× range is 0.3, not the light 2.0.
            darkFollowLightIntensity = HomeDockDarkFollowIntensity,
            spotLightColor = selectedColor,
        )
    }
    val plusIcon = requireNotNull(homeActionIcon(R.drawable.ic_add_course))
    val plusLabel = stringResource(R.string.home_import)
    val plusStyle = remember(effectiveDark, selectedColor, density, contour, plusIcon, plusLabel) {
        CouiDockPlusStyle.reference(
            accent = selectedColor,
            dark = effectiveDark,
            density = density.density,
            contourGlowEnabled = contour,
            icon = plusIcon,
            iconDescription = plusLabel,
            // OpaqueSmall1 preset light end is 0.6; native 2× is 1.2.
            lightFollowLightIntensity = 1.2f,
            // Colored FAB keeps its own dark preset (0.5); don't force the 2× dark range.
            darkFollowLightIntensity = 0.5f,
            spotLightColor = if (effectiveDark) selectedColor else Color.White,
        ).let { base -> base.copy(material = com.itos.coui.floatingactionbutton.CouiFabDefaults.translucentMaterial(
            selectedColor, effectiveDark, base.material.extension)) }
    }
    val items = HomeDockTab.entries.map { tab ->
        val label = stringResource(tab.labelRes)
        val icon = requireNotNull(homeActionIcon(tab.icon, selected = false))
        val selectedIcon = requireNotNull(homeActionIcon(tab.icon, selected = true))
        remember(label, icon, selectedIcon) { CouiDockItem(label, icon, selectedIcon = selectedIcon) }
    }
    val selection = selectedIndex.coerceIn(items.indices)
    val plusVisible = HomeDockTab.entries[selection].showsImport
    val plusEnabled = plusVisible && !buttonHidden
    val systemBottom = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density)
    val bottomInset = with(density) { systemBottom.toDp() }
    val imeCompensation = dockImeCompensationPx(WindowInsets.ime.getBottom(density), systemBottom)

    val activity = LocalContext.current.findActivity()
    val layoutDirection = LocalLayoutDirection.current
    val haptic = LocalHapticFeedback.current
    val liveLayer = rememberGraphicsLayer()
    val plusView = remember(activity, liveLayer) {
        activity?.let {
            LiveTransitionSourceView(it, liveLayer, density, layoutDirection,
                presentInComposeUntilSharedTransition = true)
        }
    }
    // The source View is laid out in the resting right-hand slot. During the COUI
    // attachment spring the actual plus surface moves into the capsule, so letting
    // that fixed View clip the live layer creates a straight seam through the
    // spotlight. Keep the complete Compose layer visible until the spring settles.
    var attachmentSettled by remember { mutableStateOf(false) }
    LaunchedEffect(plusVisible, plusEnabled) {
        attachmentSettled = false
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val available = (maxWidth - 36.dp).coerceAtLeast(0.dp)
        val dockWidth = minOf(
            CouiDockDefaults.menuWidth,
            (available - CouiDockDefaults.plusSlot).coerceAtLeast(120.dp),
        )
        // Width belongs to layout. Feeding each spring sample back into composition also
        // makes AndroidView.update overwrite the crop already measured for that frame.
        val crop = remember(plusView) { DockSourceCrop() }
        val plusWidthPx = with(density) { CouiDockDefaults.plusSize.roundToPx() }
        val initialWidthPx = with(density) { (dockWidth + CouiDockDefaults.plusSlot).roundToPx() }
        Box(Modifier.align(Alignment.BottomCenter)
            .padding(bottom = bottomInset + 8.dp)
            .graphicsLayer { translationY = imeCompensation.toFloat() }) {
            if (plusView != null) {
                // Keep the SharedViewKit source View attached across tab switches so Dock metaball
                // animations never incur AndroidView detach/reattach layout passes mid-spring.
                AndroidView(
                    factory = { plusView },
                    modifier = Modifier.align(Alignment.CenterEnd).size(CouiDockDefaults.plusSize),
                    update = {
                        it.updatePresentation(
                            density,
                            layoutDirection,
                            render = plusVisible && !buttonHidden && attachmentSettled,
                        )
                        it.updateCrop(crop.left(layoutDirection, initialWidthPx, plusWidthPx))
                    },
                )
            }
            CouiDockBar(
                barModifier = Modifier
                    .onSizeChanged { barSize ->
                        crop.width = barSize.width
                        if (plusVisible && plusView != null) {
                            plusView.updateCrop(crop.left(layoutDirection, initialWidthPx,
                                plusView.width.takeIf { it > 0 } ?: plusWidthPx))
                        }
                    }
                    .drawWithContent {
                        val button = plusView?.takeIf {
                            plusVisible && attachmentSettled && it.isAttachedToWindow && it.width > 0
                        }
                        if (button == null && !buttonHidden) {
                            drawContent()
                            return@drawWithContent
                        }
                        val width = button?.width?.toFloat() ?: CouiDockDefaults.plusSize.toPx()
                        val left = if (layoutDirection == LayoutDirection.Ltr) size.width - width else 0f
                        if (button != null) {
                            // Draw the complete animated surface in Compose until SharedViewKit
                            // takes the source slot. The spring can move beyond that slot.
                            liveLayer.record {
                                withRecordingDensity(density) { this@drawWithContent.drawContent() }
                            }
                            button.updateCrop(left)
                            if (button.presentsHardwareFrame) {
                                clipRect(left, 0f, left + width, size.height, ClipOp.Difference) {
                                    drawLayer(liveLayer)
                                }
                            } else {
                                drawLayer(liveLayer)
                            }
                        } else {
                            clipRect(left, 0f, left + width, size.height, ClipOp.Difference) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    },
                backdrop = backdrop,
                renderer = renderer,
                items = items,
                selectedIndex = selection,
                style = dockStyle,
                plusStyle = plusStyle,
                plusVisible = plusVisible,
                plusEnabled = plusEnabled,
                menuWidth = dockWidth,
                showPlusSurface = { plusView?.showsOverflow != false },
                showPlusOverlay = { plusView?.showsOverflow != false && plusView?.presentsHardwareFrame != true },
                onSelection = { trace("SleepDown Dock.select") { onSelect(it) } },
                onAttachmentSettled = { visible ->
                    attachmentSettled = true
                    onAttachmentSettled?.invoke(visible)
                },
                onPlusPositioned = { bounds, surface -> onPlusPositioned(HomeDockPlusAnchor(bounds, surface)) },
                plusInputModifier = if (plusEnabled) Modifier.captureTransitionPress(plusView, activity?.window) else Modifier,
                onPlusClick = { bounds ->
                    if (plusEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenMenu(DockImportSource(bounds, view = plusView))
                    }
                },
                menuTopOverlay = {
                    FestiveDockCapsuleTrim(dockWidth = dockWidth, dark = effectiveDark)
                },
                plusTopOverlay = {
                    FestiveDockPlusTrim(buttonSize = CouiDockDefaults.plusSize, dark = effectiveDark)
                },
            )
        }
    }
    return true
}
