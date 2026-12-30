package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.util.Log
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Commits a confirmed ImportDraft into the repository and records standard import history. */
internal class ScheduleImportActions(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val scope: CoroutineScope,
    private val requestRefresh: () -> Unit,
    private val onMessage: (String) -> Unit,
) {
    fun importDraft(
        draft: ImportDraft,
        createNewSchedule: Boolean = false,
        expectedScheduleId: Int,
        expectedTargetVersion: String? = null,
        replaceNonCourseItems: Boolean = false,
        historySource: String = context.getString(R.string.import_tab_regular),
        onFailure: ((Throwable) -> Unit)? = null,
        onDone: (Int) -> Unit,
    ) = scope.launch {
        try {
            val scheduleId = repository.importDraft(
                draft = draft,
                createNewSchedule = createNewSchedule,
                expectedScheduleId = expectedScheduleId,
                expectedTargetVersion = expectedTargetVersion,
                replaceNonCourseItems = replaceNonCourseItems,
            )
            val historySaved = draft.source != ImportDraftSource.STANDARD || withContext(Dispatchers.IO) {
                runCatching {
                    AiImportHistoryStore.record(context, draft, progress = null, sourceSummary = historySource)
                }.onFailure { error ->
                    Log.w("ScheduleImportActions", "Import history save failed: ${error.javaClass.simpleName}")
                }.isSuccess
            }
            requestRefresh()
            onMessage(
                when {
                    !historySaved -> context.getString(R.string.import_committed_history_failed)
                    createNewSchedule -> context.getString(R.string.import_committed_new_schedule)
                    else -> context.getString(R.string.import_committed_current_schedule)
                }
            )
            onDone(scheduleId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onMessage(error.message ?: context.getString(R.string.import_commit_failed))
            onFailure?.invoke(error)
        }
    }
}
