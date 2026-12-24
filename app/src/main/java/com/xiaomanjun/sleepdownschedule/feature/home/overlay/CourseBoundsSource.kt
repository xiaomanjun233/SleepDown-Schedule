package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

@Composable
internal fun CourseBoundsSource(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    content(modifier.then(if (visible) Modifier else Modifier.graphicsLayer { alpha = 0f }))
}
