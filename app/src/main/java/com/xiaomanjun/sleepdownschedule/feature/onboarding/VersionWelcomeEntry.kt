package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.content.Context
import android.content.Intent
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore

internal enum class VersionWelcomeMode {
    /** Full 5-stage ColorOS 17 style guided onboarding flow. */
    ColorOsOnboarding,

    /** Legacy single-page version update welcome ("已焕然一新"). */
    ClassicUpdateWelcome,
}

internal object VersionWelcomeEntry {
    private const val ReplayExtra = "com.xiaomanjun.sleepdownschedule.extra.REPLAY_VERSION_WELCOME"
    private const val ModeExtra = "com.xiaomanjun.sleepdownschedule.extra.VERSION_WELCOME_MODE"
    private const val FirstLaunchExtra = "com.xiaomanjun.sleepdownschedule.extra.PREPARE_FIRST_LAUNCH"

    fun shouldShow(context: Context, intent: Intent): Boolean {
        if (intent.getBooleanExtra(ReplayExtra, false)) return true
        if (BuildConfig.APPLICATION_ID.endsWith(".benchmark")) return false
        if (!OnboardingConsentStore.hasPrivacyConsent(context)) return true
        return intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER) && !hasSeen(context)
    }

    fun modeForIntent(context: Context, intent: Intent?): VersionWelcomeMode {
        if (!OnboardingConsentStore.hasPrivacyConsent(context)) return VersionWelcomeMode.ColorOsOnboarding
        val raw = intent?.getStringExtra(ModeExtra)
        return VersionWelcomeMode.entries.firstOrNull { it.name == raw } ?: VersionWelcomeMode.ColorOsOnboarding
    }

    fun shouldPrepareFirstLaunch(context: Context, intent: Intent): Boolean =
        !intent.getBooleanExtra(ReplayExtra, false) &&
            modeForIntent(context, intent) == VersionWelcomeMode.ColorOsOnboarding &&
            shouldShow(context, intent) &&
            !OnboardingConsentStore.hasPreviouslyCompleted(context)

    fun writeFirstLaunchExtra(intent: Intent, prepare: Boolean) {
        intent.putExtra(FirstLaunchExtra, prepare)
    }

    fun preparesFirstLaunch(intent: Intent): Boolean = intent.getBooleanExtra(FirstLaunchExtra, false)

    fun replay(context: Context, mode: VersionWelcomeMode = VersionWelcomeMode.ColorOsOnboarding) {
        context.startActivity(
            writeModeExtra(
                AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
                    .putExtra(ReplayExtra, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                mode,
            ),
        )
    }

    fun writeModeExtra(intent: Intent, mode: VersionWelcomeMode): Intent =
        intent.putExtra(ModeExtra, mode.name)

    fun consumeReplay(intent: Intent) {
        intent.removeExtra(ReplayExtra)
    }

    fun hasSeen(context: Context): Boolean = OnboardingConsentStore.hasSeen(context)

    fun markSeen(context: Context) {
        OnboardingConsentStore.markSeen(context)
    }

    /** Preserves all user schedules and settings, revokes onboarding consent, and restarts at onboarding. */
    fun withdrawConsentAndRestartOnboarding(context: Context) {
        OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
    }
}
