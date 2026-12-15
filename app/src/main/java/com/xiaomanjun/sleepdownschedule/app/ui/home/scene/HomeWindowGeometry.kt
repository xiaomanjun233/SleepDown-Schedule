package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.IntSize

/** One live origin for the page recorder, menu anchors and cross-window popup sampling. */
internal class HomeWindowGeometry {
    var size by mutableStateOf(IntSize.Zero)
        private set
    var onScreen by mutableStateOf(Offset.Zero)
        private set
    var inWindow by mutableStateOf(Offset.Zero)
        private set

    fun update(coordinates: LayoutCoordinates) {
        size = coordinates.size
        onScreen = coordinates.positionOnScreen()
        inWindow = coordinates.positionInWindow()
    }
}
