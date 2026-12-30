package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.content.Context
import android.util.Log
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.cleanupOrphanedAgentAttachments
import com.xiaomanjun.sleepdownschedule.core.wallpaper.cleanupUnreferencedScheduleWallpapers
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Schedule commands shared by home and the schedule screens, in their owner's existing scope. */
internal class ScheduleActions(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val scope: CoroutineScope,
    private val requestRefresh: () -> Unit,
    private val onMessage: (String) -> Unit = {}
) {
    fun renameSchedule(scheduleId: Int, name: String) = scope.launch {
        try {
            repository.renameSchedule(scheduleId, name)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onMessage(failure.message ?: context.getString(R.string.schedule_rename_failed))
        }
    }
    internal suspend fun createScheduleProfile(
        name: String,
        activate: Boolean,
        verify: suspend (Int) -> Unit = {},
    ): Int {
        val scheduleId = repository.createSchedule(name)
        if (activate) repository.activateSchedule(scheduleId)
        verify(scheduleId)
        requestRefresh()
        return scheduleId
    }

    internal suspend fun activateScheduleProfile(
        scheduleId: Int,
        verify: suspend () -> Unit = {},
    ) {
        repository.activateSchedule(scheduleId)
        verify()
        requestRefresh()
    }

    internal suspend fun deleteScheduleProfile(
        scheduleId: Int,
        verify: suspend () -> Unit = {},
    ) {
        repository.deleteSchedule(scheduleId)
        requestRefresh()
        verify()
        ScheduleSnapshotStore.delete(context, scheduleId)
        withContext(Dispatchers.IO) {
            cleanupUnreferencedScheduleWallpapers(context, repository.referencedWallpaperUris())
            cleanupOrphanedAgentAttachments(context, repository.referencedAgentMessageContents())
        }
    }

    suspend fun commitScheduleAdjustments(scheduleId: Int, original: String, updated: String) {
        repository.saveScheduleAdjustments(scheduleId, original, updated)
        requestRefresh()
    }

    fun saveScheduleAdjustments(scheduleId: Int, original: String, updated: String,
        onSuccess: (() -> Unit)? = null, onFailure: (() -> Unit)? = null) = scope.launch {
        try {
            commitScheduleAdjustments(scheduleId, original, updated)
            onMessage(context.getString(R.string.schedule_adjustments_saved))
            onSuccess?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w("ScheduleActions", "Schedule adjustments rejected", error)
            onMessage(error.message ?: context.getString(R.string.schedule_course_op_failed))
            onFailure?.invoke()
        }
    }
}
