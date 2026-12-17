package com.xiaomanjun.sleepdownschedule.feature.schedule

import com.xiaomanjun.sleepdownschedule.model.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.model.DockAlignment
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.normalizedHomeChromeBlurScale
import java.util.EnumMap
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

private enum class GlobalSettingsField {
    FOLLOW_SYSTEM_DARK_MODE,
    DARK_MODE,
    DOCK_ALIGNMENT,
    DEFAULT_WALLPAPER_STYLE,
    DEFAULT_HOME_MODE,
    HIDE_FROM_RECENTS,
    AUTO_CHECK_UPDATES,
    NOTIFICATIONS_ENABLED,
    NOTIFICATION_MODE,
    NOTIFICATION_LEAD_MINUTES,
    LIVE_UPDATE_CHIP_TEXT_MODE,
    LIVE_UPDATE_ACTIONS_ENABLED,
    HOME_CHROME_BLUR_SCALE,
}

/**
 * Serializes process-scoped global settings persistence at field granularity so transient write
 * failures never drop edits and retries never overwrite newer edits to sibling fields (including
 * Today Agent setting commits or concurrent full-snapshot saves).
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
    private data class PendingField(
        val value: Any,
        val generation: Long,
    )

    private val saveSignal = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private val writeMutex = Mutex()
    private val pendingFields = EnumMap<GlobalSettingsField, PendingField>(GlobalSettingsField::class.java)
    private var nextGeneration = 0L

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

    fun enqueueGeneral(config: ScheduleConfigEntity, baseline: ScheduleConfigEntity? = null) {
        val patch = synchronized(lock) {
            if (baseline != null) {
                GlobalSettingsPatch.diffGeneral(baseline.applying(currentPatchLocked()), config)
            } else {
                GlobalSettingsPatch.fromGeneral(config)
            }
        }
        enqueuePatch(patch)
    }

    fun enqueueNotification(config: ScheduleConfigEntity, baseline: ScheduleConfigEntity? = null) {
        val patch = synchronized(lock) {
            if (baseline != null) {
                GlobalSettingsPatch.diffNotification(baseline.applying(currentPatchLocked()), config)
            } else {
                GlobalSettingsPatch.fromNotification(config)
            }
        }
        enqueuePatch(patch)
    }

    fun enqueueHomeChromeBlurScale(value: Float) {
        enqueuePatch(GlobalSettingsPatch(homeChromeBlurScale = normalizedHomeChromeBlurScale(value)))
    }

    fun enqueuePatch(patch: GlobalSettingsPatch) {
        if (patch.isEmpty) return
        synchronized(lock) {
            putFieldsLocked(patch)
            _hasPendingChanges.value = pendingFields.isNotEmpty()
        }
        saveSignal.trySend(Unit)
    }

    /**
     * Drops any stale pending fields that were explicitly overwritten by an external committed
     * write (such as Today Agent setting execution) so a later retry cannot revert them.
     */
    fun clearOverriddenFields(committed: GlobalSettingsPatch) {
        if (committed.isEmpty) return
        synchronized(lock) {
            forEachField(committed) { field, _ ->
                pendingFields.remove(field)
            }
            _hasPendingChanges.value = pendingFields.isNotEmpty()
        }
    }

    /** Re-triggers persistence if earlier writes retained unpersisted changes after retry exhaustion. */
    fun flushPending() {
        val shouldSignal = synchronized(lock) { pendingFields.isNotEmpty() }
        if (shouldSignal) {
            saveSignal.trySend(Unit)
        }
    }

    /**
     * Persists a complete global settings snapshot serialized against background patch writes.
     * Only pending fields whose generation existed before this full save are cleared on success;
     * fields modified concurrently during the write remain queued without reviving superseded fields.
     */
    suspend fun saveGlobalSettingsAndFlush(config: ScheduleConfigEntity) {
        writeMutex.withLock {
            val capturedGenerations = synchronized(lock) {
                pendingFields.mapValuesTo(EnumMap(GlobalSettingsField::class.java)) { it.value.generation }
            }
            persistFullGlobal(config)
            val shouldDrainRemaining = synchronized(lock) {
                val iterator = pendingFields.entries.iterator()
                while (iterator.hasNext()) {
                    val (field, pendingEntry) = iterator.next()
                    if (capturedGenerations[field] == pendingEntry.generation) {
                        iterator.remove()
                    }
                }
                _hasPendingChanges.value = pendingFields.isNotEmpty()
                pendingFields.isNotEmpty()
            }
            onSaved()
            if (shouldDrainRemaining) {
                saveSignal.trySend(Unit)
            }
        }
    }

    private suspend fun drainPending() {
        var consecutiveFailures = 0
        while (true) {
            val attemptFailure = writeMutex.withLock {
                val batch = synchronized(lock) {
                    if (pendingFields.isEmpty()) {
                        _hasPendingChanges.value = false
                        null
                    } else {
                        val snapshot = EnumMap(pendingFields)
                        pendingFields.clear()
                        snapshot
                    }
                } ?: return

                val patch = toPatch(batch)
                if (patch.isEmpty) {
                    synchronized(lock) {
                        _hasPendingChanges.value = pendingFields.isNotEmpty()
                    }
                    return
                }

                try {
                    persistPatch(patch)
                    synchronized(lock) {
                        _hasPendingChanges.value = pendingFields.isNotEmpty()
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
                val morePending = synchronized(lock) { pendingFields.isNotEmpty() }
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

    private fun restoreFailedBatch(batch: EnumMap<GlobalSettingsField, PendingField>) {
        synchronized(lock) {
            batch.forEach { (field, failedEntry) ->
                // Keep any newer edit that arrived for this field while the failed write was in flight.
                if (!pendingFields.containsKey(field)) {
                    pendingFields[field] = failedEntry
                }
            }
            _hasPendingChanges.value = pendingFields.isNotEmpty()
        }
    }

    private fun putFieldsLocked(patch: GlobalSettingsPatch) {
        forEachField(patch) { field, value ->
            pendingFields[field] = PendingField(value = value, generation = ++nextGeneration)
        }
    }

    private fun currentPatchLocked(): GlobalSettingsPatch = toPatch(pendingFields)

    private fun toPatch(fields: Map<GlobalSettingsField, PendingField>): GlobalSettingsPatch = GlobalSettingsPatch(
        followSystemDarkMode = fields[GlobalSettingsField.FOLLOW_SYSTEM_DARK_MODE]?.value as? Boolean,
        darkMode = fields[GlobalSettingsField.DARK_MODE]?.value as? Boolean,
        dockAlignment = fields[GlobalSettingsField.DOCK_ALIGNMENT]?.value as? DockAlignment,
        defaultWallpaperStyle = fields[GlobalSettingsField.DEFAULT_WALLPAPER_STYLE]?.value as? DefaultWallpaperStyle,
        defaultHomeMode = fields[GlobalSettingsField.DEFAULT_HOME_MODE]?.value as? HomeStartMode,
        hideFromRecents = fields[GlobalSettingsField.HIDE_FROM_RECENTS]?.value as? Boolean,
        autoCheckUpdates = fields[GlobalSettingsField.AUTO_CHECK_UPDATES]?.value as? Boolean,
        notificationsEnabled = fields[GlobalSettingsField.NOTIFICATIONS_ENABLED]?.value as? Boolean,
        notificationMode = fields[GlobalSettingsField.NOTIFICATION_MODE]?.value as? NotificationMode,
        notificationLeadMinutes = fields[GlobalSettingsField.NOTIFICATION_LEAD_MINUTES]?.value as? Int,
        liveUpdateChipTextMode = fields[GlobalSettingsField.LIVE_UPDATE_CHIP_TEXT_MODE]?.value as? LiveUpdateChipTextMode,
        liveUpdateActionsEnabled = fields[GlobalSettingsField.LIVE_UPDATE_ACTIONS_ENABLED]?.value as? Boolean,
        homeChromeBlurScale = fields[GlobalSettingsField.HOME_CHROME_BLUR_SCALE]?.value as? Float,
    )

    private inline fun forEachField(patch: GlobalSettingsPatch, action: (GlobalSettingsField, Any) -> Unit) {
        patch.followSystemDarkMode?.let { action(GlobalSettingsField.FOLLOW_SYSTEM_DARK_MODE, it) }
        patch.darkMode?.let { action(GlobalSettingsField.DARK_MODE, it) }
        patch.dockAlignment?.let { action(GlobalSettingsField.DOCK_ALIGNMENT, it) }
        patch.defaultWallpaperStyle?.let { action(GlobalSettingsField.DEFAULT_WALLPAPER_STYLE, it) }
        patch.defaultHomeMode?.let { action(GlobalSettingsField.DEFAULT_HOME_MODE, it) }
        patch.hideFromRecents?.let { action(GlobalSettingsField.HIDE_FROM_RECENTS, it) }
        patch.autoCheckUpdates?.let { action(GlobalSettingsField.AUTO_CHECK_UPDATES, it) }
        patch.notificationsEnabled?.let { action(GlobalSettingsField.NOTIFICATIONS_ENABLED, it) }
        patch.notificationMode?.let { action(GlobalSettingsField.NOTIFICATION_MODE, it) }
        patch.notificationLeadMinutes?.let { action(GlobalSettingsField.NOTIFICATION_LEAD_MINUTES, it) }
        patch.liveUpdateChipTextMode?.let { action(GlobalSettingsField.LIVE_UPDATE_CHIP_TEXT_MODE, it) }
        patch.liveUpdateActionsEnabled?.let { action(GlobalSettingsField.LIVE_UPDATE_ACTIONS_ENABLED, it) }
        patch.homeChromeBlurScale?.let { action(GlobalSettingsField.HOME_CHROME_BLUR_SCALE, it) }
    }

    companion object {
        val DEFAULT_RETRY_DELAYS_MILLIS = listOf(150L, 500L, 1_500L)
    }
}
