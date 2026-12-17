package com.xiaomanjun.sleepdownschedule.feature.schedule

import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.normalizedHomeChromeBlurScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface GlobalSettingsSaveOwner {
    val globalSettingsSaver: GlobalSettingsSaveCoordinator
}

data class GlobalSettingsPatch(
    val generalSettings: ScheduleConfigEntity? = null,
    val notificationSettings: ScheduleConfigEntity? = null,
    val homeChromeBlurScale: Float? = null,
) {
    val isEmpty: Boolean
        get() = generalSettings == null &&
            notificationSettings == null &&
            homeChromeBlurScale == null

    /** Overlay [newer] on top of this patch without discarding earlier untouched sections. */
    fun overlay(newer: GlobalSettingsPatch): GlobalSettingsPatch = GlobalSettingsPatch(
        generalSettings = newer.generalSettings ?: generalSettings,
        notificationSettings = newer.notificationSettings ?: notificationSettings,
        homeChromeBlurScale = newer.homeChromeBlurScale ?: homeChromeBlurScale,
    )
}

/**
 * Serializes process-scoped global settings persistence without dropping unpersisted patches on
 * transient failures. Newer edits always supersede older ones for the same section, while failed
 * writes are merged back underneath newer pending edits and retried with bounded backoff.
 */
class GlobalSettingsSaveCoordinator(
    scope: CoroutineScope,
    private val persistPatch: suspend (GlobalSettingsPatch) -> Unit,
    private val persistFullGlobal: suspend (ScheduleConfigEntity) -> Unit,
    private val onSaved: () -> Unit = {},
    private val onFailure: (Throwable) -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val retryDelaysMillis: List<Long> = DEFAULT_RETRY_DELAYS_MILLIS,
    private val waitMillis: suspend (Long) -> Unit = { delay(it) },
) {
    private val saveSignal = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private val writeMutex = Mutex()
    private var pending = GlobalSettingsPatch()
    private var pendingGeneration = 0L

    private val _hasPendingChanges = MutableStateFlow(false)
    val hasPendingChanges: StateFlow<Boolean> = _hasPendingChanges.asStateFlow()

    private val _failures = MutableSharedFlow<Throwable>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val failures: SharedFlow<Throwable> = _failures.asSharedFlow()

    init {
        scope.launch(dispatcher) {
            for (ignored in saveSignal) {
                drainPending()
            }
        }
    }

    fun enqueueGeneral(config: ScheduleConfigEntity) {
        enqueuePatch(GlobalSettingsPatch(generalSettings = config))
    }

    fun enqueueNotification(config: ScheduleConfigEntity) {
        enqueuePatch(GlobalSettingsPatch(notificationSettings = config))
    }

    fun enqueueHomeChromeBlurScale(value: Float) {
        enqueuePatch(GlobalSettingsPatch(homeChromeBlurScale = normalizedHomeChromeBlurScale(value)))
    }

    /** Re-triggers persistence if earlier writes retained unpersisted changes after retry exhaustion. */
    fun flushPending() {
        val shouldSignal = synchronized(lock) { !pending.isEmpty }
        if (shouldSignal) {
            saveSignal.trySend(Unit)
        }
    }

    /**
     * Persists a complete global settings snapshot serialized against background patch writes.
     * Any pending patch captured before this call is subsumed on success; newer concurrent edits
     * remain queued for the background drain loop.
     */
    suspend fun saveGlobalSettingsAndFlush(config: ScheduleConfigEntity) {
        writeMutex.withLock {
            val capturedGeneration = synchronized(lock) { pendingGeneration }
            persistFullGlobal(config)
            val shouldDrainRemaining = synchronized(lock) {
                if (pendingGeneration == capturedGeneration) {
                    pending = GlobalSettingsPatch()
                }
                _hasPendingChanges.value = !pending.isEmpty
                !pending.isEmpty
            }
            onSaved()
            if (shouldDrainRemaining) {
                saveSignal.trySend(Unit)
            }
        }
    }

    private fun enqueuePatch(patch: GlobalSettingsPatch) {
        if (patch.isEmpty) return
        synchronized(lock) {
            pending = pending.overlay(patch)
            pendingGeneration++
            _hasPendingChanges.value = true
        }
        saveSignal.trySend(Unit)
    }

    private suspend fun drainPending() {
        var consecutiveFailures = 0
        while (true) {
            val attemptFailure = writeMutex.withLock {
                val batch = synchronized(lock) {
                    val current = pending
                    if (current.isEmpty) {
                        _hasPendingChanges.value = false
                        null
                    } else {
                        pending = GlobalSettingsPatch()
                        current
                    }
                } ?: return

                try {
                    persistPatch(batch)
                    synchronized(lock) {
                        _hasPendingChanges.value = !pending.isEmpty
                    }
                    onSaved()
                    null
                } catch (cancelled: CancellationException) {
                    restoreFailedBatch(batch)
                    throw cancelled
                } catch (error: Throwable) {
                    restoreFailedBatch(batch)
                    error
                }
            }

            if (attemptFailure == null) {
                consecutiveFailures = 0
                val morePending = synchronized(lock) { !pending.isEmpty }
                if (!morePending) return
                continue
            }

            consecutiveFailures++
            if (consecutiveFailures <= retryDelaysMillis.size) {
                waitMillis(retryDelaysMillis[consecutiveFailures - 1])
            } else {
                onFailure(attemptFailure)
                _failures.tryEmit(attemptFailure)
                return
            }
        }
    }

    private fun restoreFailedBatch(batch: GlobalSettingsPatch) {
        synchronized(lock) {
            pending = batch.overlay(pending)
            pendingGeneration++
            _hasPendingChanges.value = !pending.isEmpty
        }
    }

    companion object {
        val DEFAULT_RETRY_DELAYS_MILLIS = listOf(150L, 500L, 1_500L)
    }
}
