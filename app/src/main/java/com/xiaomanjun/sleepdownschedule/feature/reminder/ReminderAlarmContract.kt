package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import com.xiaomanjun.sleepdownschedule.BuildConfig

internal const val COURSE_ALARM_PREFS = "course_alarm_prefs"

/**
 * Shared leaf contract for reminder actions, alarm capability checks, and WorkManager
 * recovery hooks so CourseQuietScheduler, LiveUpdateNotificationRenderer, and
 * LiveUpdateRecoveryWorker never cycle back into NotificationScheduler.
 */
internal object ReminderAlarmContract {
    val ACTION_CANCEL_LIVE_UPDATE = "${BuildConfig.APPLICATION_ID}.action.CANCEL_LIVE_UPDATE"
    val ACTION_TOGGLE_DND = "${BuildConfig.APPLICATION_ID}.action.TOGGLE_DND"
    val ACTION_START_LIVE_UPDATE_SERVICE = "${BuildConfig.APPLICATION_ID}.action.START_LIVE_UPDATE_SERVICE"
    val ACTION_STOP_LIVE_UPDATE_SERVICE = "${BuildConfig.APPLICATION_ID}.action.STOP_LIVE_UPDATE_SERVICE"
    val ACTION_COURSE_REMINDER = "${BuildConfig.APPLICATION_ID}.action.COURSE_REMINDER"
    val ACTION_REFRESH_COURSE_ALARMS = "${BuildConfig.APPLICATION_ID}.action.REFRESH_COURSE_ALARMS"
    const val EXTRA_REMINDER_EVENT = "reminder_event"
    const val EXTRA_SCHEDULE_ID = "reminder_schedule_id"

    fun canScheduleExactCourseAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }
}

/** App-wired WorkManager bridge breaking NotificationScheduler <-> LiveUpdateRecoveryWorker. */
internal object ReminderRecoveryBridge {
    @Volatile
    var updateSchedule: (Context, Boolean) -> Unit = { _, _ -> }

    @Volatile
    var scheduleIslandCheckpoint: (Context, Long?) -> Unit = { _, _ -> }
}
