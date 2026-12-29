package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames

/**
 * Decouples feature.importing from the root Android Service entrypoint while keeping
 * task start, progress updates, completion notifications, and cleanup coordinated by task ID.
 */
interface AiImportForegroundController {
    fun start(context: Context, taskId: String, status: String)
    fun update(context: Context, taskId: String, status: String)
    fun complete(context: Context, taskId: String, courseCount: Int)
    fun fail(context: Context, taskId: String, message: String)
    fun finishRouting(context: Context, taskId: String)
    fun clearCompletion(context: Context, taskId: String?)
}

object AiImportForegroundBridge {
    internal val ActionStart = "${BuildConfig.APPLICATION_ID}.action.AI_IMPORT_START"
    internal val ActionComplete = "${BuildConfig.APPLICATION_ID}.action.AI_IMPORT_COMPLETE"
    internal val ActionFailed = "${BuildConfig.APPLICATION_ID}.action.AI_IMPORT_FAILED"
    internal const val ExtraTaskId = "ai_import_task_id"
    internal const val ExtraStatus = "ai_import_status"
    internal const val ExtraMessage = "ai_import_message"

    @Volatile
    var controller: AiImportForegroundController = DefaultController

    internal fun resetDefaultForTest() {
        controller = DefaultController
    }

    private object DefaultController : AiImportForegroundController {
        private const val Tag = "SleepDownAiImport"

        override fun start(context: Context, taskId: String, status: String) {
            ContextCompat.startForegroundService(
                context,
                AppComponentNames.intentFor(context, AppComponentNames.AiImportForegroundService)
                    .setAction(ActionStart)
                    .putExtra(ExtraTaskId, taskId)
                    .putExtra(ExtraStatus, status)
            )
        }

        override fun update(context: Context, taskId: String, status: String) = Unit

        override fun complete(context: Context, taskId: String, courseCount: Int) {
            dispatchStop(context, ActionComplete, taskId)
        }

        override fun fail(context: Context, taskId: String, message: String) {
            dispatchStop(context, ActionFailed, taskId, message)
        }

        override fun finishRouting(context: Context, taskId: String) {
            dispatchStop(context, ActionComplete, taskId)
        }

        override fun clearCompletion(context: Context, taskId: String?) = Unit

        private fun dispatchStop(context: Context, action: String, taskId: String, message: String? = null) {
            try {
                val intent = AppComponentNames.intentFor(context, AppComponentNames.AiImportForegroundService)
                    .setAction(action)
                    .putExtra(ExtraTaskId, taskId)
                if (message != null) intent.putExtra(ExtraMessage, message)
                context.startService(intent)
            } catch (error: IllegalStateException) {
                Log.w(Tag, "Unable to dispatch AI import service stop", error)
            }
        }
    }
}
