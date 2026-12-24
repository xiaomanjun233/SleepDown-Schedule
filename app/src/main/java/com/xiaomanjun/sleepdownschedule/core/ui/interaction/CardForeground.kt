package com.xiaomanjun.sleepdownschedule.core.ui.interaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

/** The clicked card owns its text display list. Never record glass, touch feedback or wallpaper. */
@Stable
internal class CardForeground {
    var requested by mutableStateOf(false)
    var layer by mutableStateOf<GraphicsLayer?>(null)
        private set

    @Composable
    fun record(modifier: Modifier, enabled: Boolean = requested): Modifier {
        if (!enabled) return modifier
        val recording = rememberGraphicsLayer()
        DisposableEffect(recording, this) {
            onDispose { layer = null }
        }
        return modifier.drawWithContent {
            recording.record { this@drawWithContent.drawContent() }
            if (layer !== recording) layer = recording
            drawLayer(recording)
        }
    }
}
