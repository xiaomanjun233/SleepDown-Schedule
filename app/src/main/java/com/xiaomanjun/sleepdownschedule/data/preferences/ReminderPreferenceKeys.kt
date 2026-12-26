package com.xiaomanjun.sleepdownschedule.data.preferences

import android.content.Context

/** Shared preference identifiers read by both reminder scheduling and vendor bridges. */
internal object ReminderPreferenceKeys {
    const val LIVE_UPDATE_PREFS_NAME = "live_update_preferences"
    const val EXAM_REMINDER_ENABLED = "exam_reminder_enabled"

    fun isExamReminderEnabled(context: Context): Boolean = context.applicationContext
        .getSharedPreferences(LIVE_UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(EXAM_REMINDER_ENABLED, true)
}
