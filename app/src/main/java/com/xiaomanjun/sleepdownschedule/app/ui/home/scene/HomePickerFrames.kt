package com.xiaomanjun.sleepdownschedule.app.ui.home.scene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Shared between the home drawing pass and the picker. Publish a frame only after record succeeds. */
internal class HomePickerFrames {
    var previewScheduleId by mutableStateOf<Int?>(null)
    var captureRenderToken by mutableIntStateOf(0)
    val recordedScheduleId = AtomicInteger(-1)
    val recordedHomeGeneration = AtomicLong(0L)
}
