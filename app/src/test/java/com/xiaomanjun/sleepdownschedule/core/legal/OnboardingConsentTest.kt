package com.xiaomanjun.sleepdownschedule.core.legal

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.core.analytics.InstallationAnalytics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OnboardingConsentTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("version_welcome", Context.MODE_PRIVATE).edit(commit = true) { clear() }
        context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE).edit(commit = true) { clear() }
    }

    @Test
    fun freshInstallHasNoConsentAndSendsNoInstallationReport() {
        assertFalse(OnboardingConsentStore.hasPrivacyConsent(context))
        InstallationAnalytics(context).sync()
        val prefs = context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun agreementTapGrantsConsentImmediatelyAndCompletionKeepsIt() {
        assertFalse(OnboardingConsentStore.hasPrivacyConsent(context))
        OnboardingConsentStore.grantPrivacyConsent(context)
        assertTrue(OnboardingConsentStore.hasPrivacyConsent(context))
        assertFalse(OnboardingConsentStore.hasSeen(context))
        OnboardingConsentStore.markSeen(context)
        assertTrue(OnboardingConsentStore.hasSeen(context))
        assertTrue(OnboardingConsentStore.hasPrivacyConsent(context))
    }

    @Test
    fun withdrawingRevokesConsentAndStopsInstallationReport() {
        OnboardingConsentStore.grantPrivacyConsent(context)
        OnboardingConsentStore.markSeen(context)
        OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
        assertFalse(OnboardingConsentStore.hasPrivacyConsent(context))
        assertFalse(OnboardingConsentStore.hasSeen(context))
        assertTrue(OnboardingConsentStore.hasPreviouslyCompleted(context))
        InstallationAnalytics(context).sync()
        val prefs = context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun withdrawalDuringRegistrationDiscardsTheResponseAndStopsTheQueuedPing() {
        OnboardingConsentStore.grantPrivacyConsent(context)
        val calls = mutableListOf<String>()
        InstallationAnalytics(context).sync { path, _ ->
            calls += path
            OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
            OnboardingConsentStore.grantPrivacyConsent(context)
            true
        }
        assertEquals(listOf("/api/v1/installations/register"), calls)
        val prefs = context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE)
        assertFalse(prefs.contains(InstallationAnalytics.KeyRegistered))
        assertFalse(prefs.contains(InstallationAnalytics.KeyLastPingDate))
    }

    @Test
    fun onboardingCompletedBeforeConsentFlagStillCountsAsConsent() {
        context.getSharedPreferences("version_welcome", Context.MODE_PRIVATE).edit(commit = true) {
            putBoolean("version_2_0_4_onboarding_seen", true)
        }
        assertTrue(OnboardingConsentStore.hasPrivacyConsent(context))
    }
}
