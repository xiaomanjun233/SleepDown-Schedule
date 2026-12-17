package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.util.Log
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
        historySource: String = "常规导入",
        onFailure: ((Throwable) -> Unit)? = null,
        onDone: (Int) -> Unit,
    ) = scope.launch {
        try {
            val scheduleId = repository.importDraft(draft, createNewSchedule, expectedScheduleId)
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
                    !historySaved -> "课表已导入，历史记录保存失败"
                    createNewSchedule -> "已导入到新课表"
                    else -> "课程表已导入"
                }
            )
            onDone(scheduleId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onMessage(error.message ?: "保存课表失败，请重试")
            onFailure?.invoke(error)
        }
    }
}
