package com.xiaomanjun.sleepdownschedule.core.legal

import android.content.Context
import android.content.Intent
import androidx.core.content.edit

internal object OnboardingConsentStore {
    enum class Change { Granted, Revoked, ReportingDisabled }

    // The network owner registers once at startup. Revoke synchronously so a later grant cannot
    // accidentally disconnect requests from the new session.
    @Volatile var onChange: ((Context, Change) -> Unit)? = null
    private val extraListeners = java.util.concurrent.CopyOnWriteArrayList<(Context, Change) -> Unit>()

    fun addChangeListener(listener: (Context, Change) -> Unit) {
        extraListeners.add(listener)
    }

    private fun notifyChange(context: Context, change: Change) {
        onChange?.invoke(context, change)
        extraListeners.forEach { runCatching { it(context, change) } }
    }

    private const val PreferencesName = "version_welcome"
    private const val Version20Seen = "version_2_0_4_onboarding_seen"
    private const val PreviouslyCompleted = "previously_completed_onboarding"
    private const val AcceptedPolicy = "accepted_privacy_policy"
    private const val PolicyVersion = "2.2"
    private const val InstallationReporting = "installation_reporting"
    private const val MainActivityClassName = "com.xiaomanjun.sleepdownschedule.MainActivity"
    @Volatile private var consentSession = Any()
    @Volatile private var reportingSession = Any()

    /** Work queued before withdrawal must stay cancelled even after a new agreement. */
    fun currentConsent(context: Context): () -> Boolean {
        val app = context.applicationContext
        val session = consentSession
        val granted = hasPrivacyConsent(app)
        return { granted && session === consentSession && hasPrivacyConsent(app) }
    }

    fun hasSeen(context: Context): Boolean =
        hasPrivacyConsent(context) && preferences(context).getBoolean(Version20Seen, false)

    /** A completed tutorial is not evidence of agreement to the current policy. */
    fun hasPrivacyConsent(context: Context): Boolean =
        preferences(context).getString(AcceptedPolicy, null) == PolicyVersion

    fun reportsInstallation(context: Context): Boolean =
        hasPrivacyConsent(context) && preferences(context).getBoolean(InstallationReporting, false)

    fun currentReportingConsent(context: Context): () -> Boolean {
        val app = context.applicationContext
        val consent = currentConsent(app)
        val session = reportingSession
        val enabled = reportsInstallation(app)
        return { enabled && session === reportingSession && consent() && reportsInstallation(app) }
    }

    fun setInstallationReporting(context: Context, enabled: Boolean) {
        if (!hasPrivacyConsent(context) || reportsInstallation(context) == enabled) return
        preferences(context).edit(commit = true) { putBoolean(InstallationReporting, enabled) }
        reportingSession = Any()
        if (!enabled) notifyChange(context.applicationContext, Change.ReportingDisabled)
    }

    /** Records the explicit tap on the agreement page's agree button; effective immediately. */
    fun grantPrivacyConsent(context: Context, reportInstallation: Boolean = false) {
        val appContext = context.applicationContext
        if (hasPrivacyConsent(appContext)) {
            setInstallationReporting(appContext, reportInstallation)
            return
        }
        preferences(appContext).edit(commit = true) {
            putString(AcceptedPolicy, PolicyVersion)
            putBoolean(InstallationReporting, reportInstallation)
            remove("privacy_consent_granted_v1")
        }
        notifyChange(appContext, Change.Granted)
    }

    fun markSeen(context: Context) {
        val appContext = context.applicationContext
        if (!hasPrivacyConsent(appContext)) return
        preferences(appContext).edit(commit = true) {
            putBoolean(Version20Seen, true)
            putBoolean(PreviouslyCompleted, true)
        }
    }

    fun hasPreviouslyCompleted(context: Context): Boolean =
        preferences(context).run { getBoolean(Version20Seen, false) || getBoolean(PreviouslyCompleted, false) }

    /** Explicit refusal also cancels work queued after an earlier tap on Agree. */
    fun revokePrivacyConsent(context: Context) {
        val appContext = context.applicationContext
        if (!hasPrivacyConsent(appContext)) return
        val completed = hasPreviouslyCompleted(appContext)
        preferences(appContext).edit(commit = true) {
            putBoolean(PreviouslyCompleted, completed)
            putBoolean(Version20Seen, false)
            remove(AcceptedPolicy)
            remove(InstallationReporting)
            remove("privacy_consent_granted_v1")
        }
        consentSession = Any()
        notifyChange(appContext, Change.Revoked)
    }

    fun withdrawConsentAndRestartOnboarding(context: Context) {
        revokePrivacyConsent(context)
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
