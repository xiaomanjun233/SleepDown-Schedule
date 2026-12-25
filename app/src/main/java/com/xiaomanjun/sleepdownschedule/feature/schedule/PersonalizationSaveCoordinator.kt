package com.xiaomanjun.sleepdownschedule.feature.schedule

import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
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

interface PersonalizationSaveOwner {
    val personalizationSaver: PersonalizationSaveCoordinator
}

/**
 * Serializes per-schedule personalization snapshots without losing edits when a write fails.
 * Each schedule retains its newest pending snapshot; failed writes are restored only if no newer
 * edit for that schedule superseded them in the meantime.
 */
class PersonalizationSaveCoordinator(
    scope: CoroutineScope,
    private val persistSnapshot: suspend (ScheduleConfigEntity) -> Boolean,
    private val onWallpaperChanged: suspend () -> Unit = {},
    private val onFailure: (Throwable) -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val retryDelaysMillis: List<Long> = GlobalSettingsSaveCoordinator.DEFAULT_RETRY_DELAYS_MILLIS,
    private val waitMillis: suspend (Long) -> Unit = { delay(it) },
) {
    private data class QueuedSnapshot(
        val scheduleId: Int,
        val config: ScheduleConfigEntity,
        val generation: Long,
    )

    private val saveSignal = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private val writeMutex = Mutex()
    private val pendingSnapshots = linkedMapOf<Int, ScheduleConfigEntity>()
    private val scheduleGenerations = hashMapOf<Int, Long>()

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

    fun enqueue(config: ScheduleConfigEntity) {
        synchronized(lock) {
            pendingSnapshots[config.id] = config
            scheduleGenerations[config.id] = (scheduleGenerations[config.id] ?: 0L) + 1L
            _hasPendingChanges.value = true
        }
        saveSignal.trySend(Unit)
    }

    fun flushPending() {
        val shouldSignal = synchronized(lock) { pendingSnapshots.isNotEmpty() }
        if (shouldSignal) {
            saveSignal.trySend(Unit)
        }
    }

    /**
     * Persists the latest exit snapshot serialized against queued background saves so an older
     * slider write can never race with or overwrite the final exit state.
     */
    suspend fun saveAndFlush(config: ScheduleConfigEntity) {
        writeMutex.withLock {
            val capturedGeneration = synchronized(lock) {
                scheduleGenerations[config.id] ?: 0L
            }
            val wallpaperChanged = try {
                val changed = persistSnapshot(config)
                val shouldDrainRemaining = synchronized(lock) {
                    if ((scheduleGenerations[config.id] ?: 0L) == capturedGeneration) {
                        pendingSnapshots.remove(config.id)
                    }
                    _hasPendingChanges.value = pendingSnapshots.isNotEmpty()
                    pendingSnapshots.isNotEmpty()
                }
                if (shouldDrainRemaining) {
                    saveSignal.trySend(Unit)
                }
                changed
            } catch (cancelled: CancellationException) {
                restoreIfUnchanged(config.id, config, capturedGeneration)
                throw cancelled
            } catch (error: Throwable) {
                restoreIfUnchanged(config.id, config, capturedGeneration)
                throw error
            }
            if (wallpaperChanged) {
                runCatching { onWallpaperChanged() }.onFailure { error ->
                    if (error is CancellationException) throw error
                }
            }
        }
    }

    private suspend fun drainPending() {
        var consecutiveFailures = 0
        while (true) {
            val attemptFailure = writeMutex.withLock {
                val next = synchronized(lock) {
                    val iterator = pendingSnapshots.entries.iterator()
                    if (!iterator.hasNext()) {
                        _hasPendingChanges.value = false
                        null
                    } else {
                        val entry = iterator.next()
                        iterator.remove()
                        QueuedSnapshot(
                            scheduleId = entry.key,
                            config = entry.value,
                            generation = scheduleGenerations[entry.key] ?: 0L,
                        )
                    }
                } ?: return

                val wallpaperChanged = try {
                    val changed = persistSnapshot(next.config)
                    synchronized(lock) {
                        _hasPendingChanges.value = pendingSnapshots.isNotEmpty()
                    }
                    changed
                } catch (cancelled: CancellationException) {
                    restoreIfUnchanged(next.scheduleId, next.config, next.generation)
                    throw cancelled
                } catch (error: Throwable) {
                    restoreIfUnchanged(next.scheduleId, next.config, next.generation)
                    return@withLock error
                }
                if (wallpaperChanged) {
                    runCatching { onWallpaperChanged() }.onFailure { error ->
                        if (error is CancellationException) throw error
                    }
                }
                null
            }

            if (attemptFailure == null) {
                consecutiveFailures = 0
                val morePending = synchronized(lock) { pendingSnapshots.isNotEmpty() }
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

    private fun restoreIfUnchanged(
        scheduleId: Int,
        config: ScheduleConfigEntity,
        capturedGeneration: Long,
    ) {
        synchronized(lock) {
            if ((scheduleGenerations[scheduleId] ?: 0L) == capturedGeneration) {
                pendingSnapshots[scheduleId] = config
            }
            _hasPendingChanges.value = pendingSnapshots.isNotEmpty()
        }
    }
}
