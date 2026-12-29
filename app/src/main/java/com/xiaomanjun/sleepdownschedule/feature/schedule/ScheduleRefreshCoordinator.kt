package com.xiaomanjun.sleepdownschedule.feature.schedule
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates

import android.content.Context
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface ScheduleRefreshOwner {
    val scheduleRefresh: ScheduleRefreshCoordinator
}

/** One process-owned collector serializes saves, including requests made before it starts. */
class ScheduleRefreshCoordinator(
    scope: CoroutineScope,
    refresh: suspend () -> Unit,
    onFailure: (Throwable) -> Unit = {},
    debounceMillis: Long = 120L
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val errors = MutableSharedFlow<Throwable>()
    val failures = errors.asSharedFlow()

    init {
        @OptIn(FlowPreview::class)
        scope.launch {
            requests.receiveAsFlow().debounce(debounceMillis).collect {
                try {
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    onFailure(error)
                    errors.emit(error)
                }
            }
        }
    }

    fun request() {
        requests.trySend(Unit)
    }
}

internal suspend fun refreshScheduleSurfaces(context: Context, repository: ScheduleRepository) = withContext(Dispatchers.IO) {
    if (context.applicationContext is com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner) {
        NotificationScheduler.refreshLatest(context)
    } else {
        NotificationScheduler.refreshToday(context, repository.activeSnapshot())
    }
    WidgetUpdates.refreshAllAsync(context)
}
