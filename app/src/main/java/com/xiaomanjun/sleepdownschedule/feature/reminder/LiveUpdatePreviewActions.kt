package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dispatches a live-update preview notification and maps the result to user-facing feedback. */
internal class LiveUpdatePreviewActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onMessage: (String) -> Unit,
    private val showPreview: (Context, ScheduleConfigEntity) -> NotificationScheduler.LiveUpdatePreviewResult =
        NotificationScheduler::showLiveUpdatePreview,
) {
    fun preview(config: ScheduleConfigEntity) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            showPreview(context, config)
        }
        onMessage(previewMessage(result, config.notificationLeadMinutes))
    }

    companion object {
        internal fun previewMessage(
            result: NotificationScheduler.LiveUpdatePreviewResult,
            leadMinutes: Int,
        ): String {
            val minutes = leadMinutes.coerceIn(1, 30)
            return when (result) {
                NotificationScheduler.LiveUpdatePreviewResult.POSTED ->
                    "已启动测试实时活动（${minutes}分钟倒计时）"
                NotificationScheduler.LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE ->
                    "测试通知未发送，请检查应用通知权限和通知渠道"
                NotificationScheduler.LiveUpdatePreviewResult.VENDOR_HANDLES_PREVIEW ->
                    "当前通知由厂商课程组件处理，请使用流体云测试入口"
                NotificationScheduler.LiveUpdatePreviewResult.DELIVERY_FAILED ->
                    "测试通知发送失败，请稍后重试"
                NotificationScheduler.LiveUpdatePreviewResult.ISLAND_PRIVILEGE_REQUIRED ->
                    "请先为超级岛授权 Shizuku 或 Root"
                NotificationScheduler.LiveUpdatePreviewResult.ISLAND_FOCUS_REQUIRED ->
                    "请在系统通知设置中允许本应用的焦点通知／超级岛"
            }
        }
    }
}
