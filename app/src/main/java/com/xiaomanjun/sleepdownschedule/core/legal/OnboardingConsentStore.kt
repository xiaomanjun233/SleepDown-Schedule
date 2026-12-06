package com.xiaomanjun.sleepdownschedule.core.legal

import android.content.Context
import android.content.Intent
import androidx.core.content.edit

internal object OnboardingConsentStore {
    private const val PreferencesName = "version_welcome"
    private const val Version20Seen = "version_2_0_4_onboarding_seen"
    private const val PreviouslyCompleted = "previously_completed_onboarding"
    private const val MainActivityClassName = "com.xiaomanjun.sleepdownschedule.MainActivity"

    fun hasSeen(context: Context): Boolean =
        preferences(context).getBoolean(Version20Seen, false)

    fun markSeen(context: Context) {
        preferences(context).edit {
            putBoolean(Version20Seen, true)
            putBoolean(PreviouslyCompleted, true)
        }
    }

    fun hasPreviouslyCompleted(context: Context): Boolean =
        hasSeen(context) || preferences(context).getBoolean(PreviouslyCompleted, false)

    /** Preserves all user schedules and settings, revokes onboarding consent, and restarts at onboarding. */
    fun withdrawConsentAndRestartOnboarding(context: Context) {
        val completed = hasPreviouslyCompleted(context)
        preferences(context).edit(commit = true) {
            putBoolean(PreviouslyCompleted, completed)
            putBoolean(Version20Seen, false)
        }
        val restartIntent = Intent()
            .setClassName(context.packageName, MainActivityClassName)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        context.startActivity(restartIntent)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)
}
