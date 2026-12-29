package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.model.NotificationMode

import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.feature.reminder.CourseQuietScheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalTime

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
        NotificationScheduler.withShortWakeLock(context, "course_alarm") {
            NotificationScheduler.createChannel(context)
            val payload = NotificationScheduler.payloadFromIntent(intent)
            val name = payload?.name ?: intent.getStringExtra("courseName") ?: context.getString(R.string.notification_course_default)
            val location = payload?.location ?: intent.getStringExtra("location").orEmpty()
            val timeText = payload?.timeText ?: intent.getStringExtra("timeText").orEmpty()
            val mode = runCatching { NotificationMode.valueOf(intent.getStringExtra("notificationMode") ?: NotificationMode.STANDARD.name) }.getOrDefault(NotificationMode.STANDARD)
            if (mode == NotificationMode.LIVE_UPDATE && payload != null) {
                // Alarm delivery order is not guaranteed. Re-select from current data so an older
                // session's end/retry cannot replace or cancel the course that is now in class.
                val pending = goAsync()
                NotificationScheduler.requestRefresh(context) {
                    pending.finish()
                }
                return@withShortWakeLock
            }
            val startTime = runCatching { LocalTime.parse(timeText.substringBefore("-").trim()) }.getOrNull()
            if (
                mode == NotificationMode.LIVE_UPDATE &&
                payload?.segments.isNullOrEmpty() &&
                startTime != null &&
                !LocalTime.now().isBefore(startTime)
            ) {
                Log.d("SleepDownLiveUpdate", "skip alarm live update: course already started")
                return@withShortWakeLock
            }
            if (!NotificationScheduler.canPostNotifications(context)) {
                Log.w("SleepDownLiveUpdate", "skip alarm: notification delivery unavailable")
                return@withShortWakeLock
            }
            val notification = if (mode == NotificationMode.LIVE_UPDATE) {
                null
            } else {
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
                NotificationCompat.Builder(context, NotificationScheduler.channelId())
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(contentTitle)
                    .setContentText(contentText)
                    .setAutoCancel(true)
                    .build()
            }
            if (mode == NotificationMode.LIVE_UPDATE) {
                val livePayload = payload ?: return@withShortWakeLock
                if (livePayload.shouldStop()) {
                    Log.d("SleepDownLiveUpdate", "alarm boundary reached payload expiry")
                    NotificationScheduler.cancelLiveUpdateNotifications(context)
                    NotificationScheduler.stopLiveUpdateService(context)
                    return@withShortWakeLock
                }
                if (NotificationScheduler.isPayloadMuted(context, livePayload)) {
                    Log.d("SleepDownLiveUpdate", "skip muted alarm payload")
                    return@withShortWakeLock
                }
                Log.d("SleepDownLiveUpdate", "alarm receiver live update: kind=${livePayload.kind}")
                NotificationScheduler.startLiveUpdateService(context, livePayload)
            } else {
                val notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
                try {
                    NotificationManagerCompat.from(context).notify(notificationId, requireNotNull(notification))
                } catch (securityException: SecurityException) {
                    Log.w("SleepDownLiveUpdate", "skip course notification: permission revoked", securityException)
                }
            }
        }
    }
}
