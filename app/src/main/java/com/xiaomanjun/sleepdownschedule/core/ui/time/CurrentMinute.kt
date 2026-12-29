package com.xiaomanjun.sleepdownschedule.core.ui.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

/** Foreground wall clock for visible time-sensitive labels, including overlays above a frozen home. */
@Composable
internal fun rememberCurrentMinute(): State<LocalDateTime> {
    val owner = LocalLifecycleOwner.current
    return produceState(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES), owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = LocalDateTime.now()
                value = now.truncatedTo(ChronoUnit.MINUTES)
                delay(60_000L - now.second * 1_000L - now.nano / 1_000_000L)
            }
        }
    }
}
