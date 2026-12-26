package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.content.Context
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.data.preferences.ReminderPreferenceKeys
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseBridge
import java.time.LocalTime

internal data class LiveUpdatePreferencesSnapshot(
    val duringClassEnabled: Boolean,
    val breakStatusEnabled: Boolean,
    val tomorrowReminderEnabled: Boolean,
    val tomorrowReminderTime: LocalTime,
    val examReminderEnabled: Boolean = true,
    val examLeadMinutes: Int = 30
)

/** Global realtime-activity preferences that do not belong to one schedule profile. */
internal object LiveUpdatePreferences {
    private const val PreferencesName = ReminderPreferenceKeys.LIVE_UPDATE_PREFS_NAME
    private const val DuringClassKey = "during_class_enabled"
    private const val BreakStatusKey = "break_status_enabled"
    private const val TomorrowReminderKey = "tomorrow_reminder_enabled"
    private const val TomorrowReminderTimeKey = "tomorrow_reminder_time"
    private const val ExamReminderKey = ReminderPreferenceKeys.EXAM_REMINDER_ENABLED
    private const val ExamLeadMinutesKey = "exam_lead_minutes"
    private val DefaultTomorrowReminderTime = LocalTime.of(22, 0)
    private const val DefaultExamLeadMinutes = 30

    fun read(context: Context): LiveUpdatePreferencesSnapshot {
        val preferences = preferences(context)
        return LiveUpdatePreferencesSnapshot(
            duringClassEnabled = preferences.getBoolean(DuringClassKey, true),
            breakStatusEnabled = preferences.getBoolean(BreakStatusKey, true),
            tomorrowReminderEnabled = preferences.getBoolean(TomorrowReminderKey, true),
            tomorrowReminderTime = preferences.getString(
                TomorrowReminderTimeKey,
                DefaultTomorrowReminderTime.toString()
            )?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                ?: DefaultTomorrowReminderTime,
            examReminderEnabled = preferences.getBoolean(ExamReminderKey, true),
            examLeadMinutes = preferences.getInt(ExamLeadMinutesKey, DefaultExamLeadMinutes).coerceIn(0, 180)
        )
    }

    fun setDuringClassEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(DuringClassKey, enabled).apply()
    }

    fun setBreakStatusEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(BreakStatusKey, enabled).apply()
    }

    fun setTomorrowReminderEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(TomorrowReminderKey, enabled).apply()
    }

    fun setTomorrowReminderTime(context: Context, time: LocalTime) {
        preferences(context).edit().putString(TomorrowReminderTimeKey, time.toString()).apply()
    }

    fun setExamReminderEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(ExamReminderKey, enabled).apply()
        if (BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES) {
            ColorOSCourseBridge.notifyScheduleChanged(context, "exam_reminder_changed")
        }
    }

    fun setExamLeadMinutes(context: Context, minutes: Int) {
        preferences(context).edit().putInt(ExamLeadMinutesKey, minutes.coerceIn(0, 180)).apply()
    }

    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(
        PreferencesName,
        Context.MODE_PRIVATE
    )
}
