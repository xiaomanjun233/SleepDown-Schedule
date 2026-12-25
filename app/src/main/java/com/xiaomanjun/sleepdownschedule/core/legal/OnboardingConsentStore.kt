package com.xiaomanjun.sleepdownschedule.core.legal

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig

internal object OnboardingConsentStore {
    private const val PreferencesName = "version_welcome"
    private const val Version20Seen = "version_2_0_4_onboarding_seen"
    private const val PreviouslyCompleted = "previously_completed_onboarding"
    private const val PrivacyConsentGranted = "privacy_consent_granted_v1"
    private const val MainActivityClassName = "com.xiaomanjun.sleepdownschedule.MainActivity"
    @Volatile private var consentSession = Any()

    /** Work queued before withdrawal must stay cancelled even after a new agreement. */
    fun currentConsent(context: Context): () -> Boolean {
        val app = context.applicationContext
        val session = consentSession
        val granted = hasPrivacyConsent(app)
        return { granted && session === consentSession && hasPrivacyConsent(app) }
    }

    fun hasSeen(context: Context): Boolean =
        preferences(context).getBoolean(Version20Seen, false)

    /**
     * Whether the user currently consents to the privacy policy. Automatic network work (remote
     * config, installation statistics, background refresh/backup, weather, festive themes) must
     * check this before sending anything. Finishing onboarding implies consent; withdrawing clears
     * both flags so collection stops until the user explicitly agrees again.
     */
    fun hasPrivacyConsent(context: Context): Boolean {
        val prefs = preferences(context)
        return prefs.getBoolean(PrivacyConsentGranted, false) || prefs.getBoolean(Version20Seen, false)
    }

    /** Records the explicit tap on the agreement page's agree button; effective immediately. */
    fun grantPrivacyConsent(context: Context) {
        val appContext = context.applicationContext
        if (hasPrivacyConsent(appContext)) return
        preferences(appContext).edit(commit = true) { putBoolean(PrivacyConsentGranted, true) }
        SleepDownRemoteConfig.onConsentGranted(appContext)
    }

    fun markSeen(context: Context) {
        val appContext = context.applicationContext
        val alreadyConsented = hasPrivacyConsent(appContext)
        preferences(appContext).edit(commit = true) {
            putBoolean(Version20Seen, true)
            putBoolean(PreviouslyCompleted, true)
        }
        if (!alreadyConsented) SleepDownRemoteConfig.onConsentGranted(appContext)
    }

    fun hasPreviouslyCompleted(context: Context): Boolean =
        hasSeen(context) || preferences(context).getBoolean(PreviouslyCompleted, false)

    /** Preserves all user schedules and settings, revokes onboarding consent, and restarts at onboarding. */
    fun withdrawConsentAndRestartOnboarding(context: Context) {
        val appContext = context.applicationContext
        val completed = hasPreviouslyCompleted(appContext)
        preferences(appContext).edit(commit = true) {
            putBoolean(PreviouslyCompleted, completed)
            putBoolean(Version20Seen, false)
            putBoolean(PrivacyConsentGranted, false)
        }
        consentSession = Any()
        SleepDownRemoteConfig.onConsentRevoked()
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
