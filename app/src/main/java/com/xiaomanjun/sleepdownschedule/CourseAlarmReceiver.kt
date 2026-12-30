package com.xiaomanjun.sleepdownschedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.feature.reminder.CourseQuietScheduler
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

class CourseAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == NotificationScheduler.ACTION_REFRESH_COURSE_ALARMS ||
            intent.action == CourseQuietScheduler.RefreshAction ||
            intent.action == Intent.ACTION_SCREEN_ON || intent.action == Intent.ACTION_USER_PRESENT
        ) {
            val pending = goAsync()
            NotificationScheduler.requestRefresh(
                context,
                forceReschedule = intent.action == NotificationScheduler.ACTION_REFRESH_COURSE_ALARMS ||
                    intent.action == CourseQuietScheduler.RefreshAction
            ) {
                pending.finish()
            }
            return
        }
        val mode = runCatching {
            NotificationMode.valueOf(intent.getStringExtra("notificationMode") ?: NotificationMode.STANDARD.name)
        }.getOrDefault(NotificationMode.STANDARD)
        if (mode == NotificationMode.LIVE_UPDATE) {
            // Alarm delivery order is not guaranteed. Always re-select from current data so an
            // older session's end/retry cannot replace or cancel the course that is now in class.
            val pending = goAsync()
            NotificationScheduler.requestRefresh(context) {
                pending.finish()
            }
            return
        }
        val payload = NotificationScheduler.payloadFromIntent(intent)
        val expectedScheduleId = intent.getIntExtra(NotificationScheduler.EXTRA_SCHEDULE_ID, -1)
        val app = context.applicationContext
        if (app is ApplicationScopeOwner && app is ScheduleDataOwner && payload != null) {
            val pending = goAsync()
            app.applicationScope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    NotificationScheduler.withShortWakeLock(app, "course_alarm") {
                        val verified = NotificationScheduler.resolveVerifiedStandardPayload(
                            app, payload, expectedScheduleId
                        )
                        if (verified != null) {
                            deliverStandardNotification(app, verified, intent)
                        } else {
                            Log.d("SleepDownLiveUpdate", "skip stale standard alarm: schedule changed or deleted")
                        }
                    }
                } finally {
                    pending.finish()
                }
            }
            return
        }
        NotificationScheduler.withShortWakeLock(context, "course_alarm") {
            deliverStandardNotification(context, payload, intent)
        }
    }

    private fun deliverStandardNotification(context: Context, payload: LiveUpdatePayload?, intent: Intent) {
        NotificationScheduler.createChannel(context)
        if (!NotificationScheduler.canPostNotifications(context)) {
            Log.w("SleepDownLiveUpdate", "skip alarm: notification delivery unavailable")
            return
        }
        val name = payload?.name ?: intent.getStringExtra("courseName")
            ?: context.getString(R.string.notification_course_default)
        val location = payload?.location ?: intent.getStringExtra("location").orEmpty()
        val timeText = payload?.timeText ?: intent.getStringExtra("timeText").orEmpty()
        val (contentTitle, contentText) = when (payload?.kind) {
            LiveUpdateKind.EXAM -> context.getString(R.string.notification_exam_soon, name) to
                if (location.isBlank()) context.getString(R.string.notification_prepare_exam)
                else context.getString(R.string.notification_exam_location, location)
            LiveUpdateKind.TODO -> context.getString(R.string.notification_todo_soon, name) to when {
                location.isNotBlank() -> context.getString(R.string.notification_location, location)
                timeText.isNotBlank() -> context.getString(R.string.notification_todo_time, timeText)
                else -> context.getString(R.string.notification_prepare_todo)
            }
            else -> context.getString(R.string.notification_course_soon, name) to
                if (location.isBlank()) context.getString(R.string.notification_prepare_class)
                else context.getString(R.string.notification_location, location)
        }
        val notification = NotificationCompat.Builder(context, NotificationScheduler.channelId())
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setAutoCancel(true)
            .build()
        val notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (securityException: SecurityException) {
            Log.w("SleepDownLiveUpdate", "skip course notification: permission revoked", securityException)
        }
    }
}
