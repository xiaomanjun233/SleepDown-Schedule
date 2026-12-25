package com.xiaomanjun.sleepdownschedule.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xiaomanjun.sleepdownschedule.core.ui.overlay.AppOverlayEntry
import com.xiaomanjun.sleepdownschedule.core.ui.overlay.AppOverlayHost

/**
 * Lightweight sibling overlay host for COUI-Kit popups backed by [AppOverlayHost].
 * Renders popups AFTER the page underlay producer in the same window so popups sample the
 * complete page without self-sampling.
 */
@Composable
internal fun CouiPopupOverlayHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AppOverlayHost(modifier = modifier, content = content)
}

/**
 * Mounts popup content in the nearest or root [AppOverlayHost] and marks underlay backdrop capture
 * as active while visible.
 */
@Composable
internal fun CouiPopupOverlayEntry(
    visible: Boolean,
    renderInRootScaffold: Boolean,
    excludeFromBackdropCapture: Boolean = true,
    content: @Composable () -> Unit,
) {
    AppOverlayEntry(
        visible = visible,
        renderInRootScaffold = renderInRootScaffold,
        excludeFromBackdropCapture = excludeFromBackdropCapture,
        content = content,
    )
}
