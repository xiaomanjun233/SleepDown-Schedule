package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalHomeBackgroundFrozen
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Use the current device time zone at each read. Previews may supply a fixed timetable time. */
internal val LocalHomeScheduleTime = staticCompositionLocalOf<() -> LocalDateTime> { { LocalDateTime.now() } }

/** Read the freeze signal inside the pager page. Adjacent pages have independent visibility. */
@Composable
internal fun rememberDayPageTime(page: Int): State<LocalDateTime> {
    val backgroundFrozen = LocalHomeBackgroundFrozen.current
    val dayLifecycleOwner = LocalLifecycleOwner.current
    val now = LocalHomeScheduleTime.current
    return produceState(now().truncatedTo(ChronoUnit.MINUTES), page, backgroundFrozen, dayLifecycleOwner, now) {
        // Observe freeze in the clock coroutine, not the entire lazy page. Resuming
        // within the same minute must not rebuild all day cards with new nanoseconds.
        snapshotFlow { backgroundFrozen.value }.collectLatest { frozen ->
            if (!frozen) dayLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                value = now().truncatedTo(ChronoUnit.MINUTES)
                while (true) {
                    val nowMillis = System.currentTimeMillis()
                    delay((60_000L - nowMillis % 60_000L + 100L).coerceAtLeast(1_000L))
                    value = now().truncatedTo(ChronoUnit.MINUTES)
                }
            }
        }
    }
}

@Composable
internal fun rememberWeekTime(): State<LocalDateTime> {
    val now = LocalHomeScheduleTime.current
    return produceState(now(), now) {
        while (true) {
            delay(30_000)
            value = now()
        }
    }
}
