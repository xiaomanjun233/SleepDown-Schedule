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
    fun consentEventsReflectTheCommittedStateAndIgnoreRepeatedDecisions() {
        val previous = OnboardingConsentStore.onChange
        val events = mutableListOf<OnboardingConsentStore.Change>()
        try {
            OnboardingConsentStore.onChange = { app, event ->
                events += event
                assertEquals(event != OnboardingConsentStore.Change.Revoked,
                    OnboardingConsentStore.hasPrivacyConsent(app))
                assertEquals(event == OnboardingConsentStore.Change.Granted,
                    OnboardingConsentStore.reportsInstallation(app))
            }
            repeat(2) { OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation = true) }
            repeat(2) { OnboardingConsentStore.setInstallationReporting(context, false) }
            repeat(2) { OnboardingConsentStore.revokePrivacyConsent(context) }
            assertEquals(listOf(OnboardingConsentStore.Change.Granted,
                OnboardingConsentStore.Change.ReportingDisabled, OnboardingConsentStore.Change.Revoked), events)
        } finally {
            OnboardingConsentStore.onChange = previous
        }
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
    fun decliningAfterGoingBackInvalidatesWorkFromTheFirstAgreement() {
        OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation = true)
        val previouslyAllowed = OnboardingConsentStore.currentReportingConsent(context)
        assertTrue(previouslyAllowed())
        OnboardingConsentStore.revokePrivacyConsent(context)
        assertFalse(OnboardingConsentStore.hasPrivacyConsent(context))
        assertFalse(OnboardingConsentStore.reportsInstallation(context))
        assertFalse(OnboardingConsentStore.hasPreviouslyCompleted(context))
        OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation = true)
        assertFalse(previouslyAllowed())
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
    fun reportsAreOptionalAndDoNotCreateAnIdentifierWhenOff() {
        OnboardingConsentStore.grantPrivacyConsent(context)
        InstallationAnalytics(context).sync { _, _ -> error("No statistics expected") }
        assertTrue(context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE).all.isEmpty())
        OnboardingConsentStore.setInstallationReporting(context, true)
        val calls = mutableListOf<String>()
        InstallationAnalytics(context).sync { path, _ ->
            calls += path
            OnboardingConsentStore.setInstallationReporting(context, false)
            OnboardingConsentStore.setInstallationReporting(context, true)
            true
        }
        assertEquals(listOf("/api/v1/installations/register"), calls)
        assertTrue(OnboardingConsentStore.hasPrivacyConsent(context))
        OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
        assertFalse(OnboardingConsentStore.reportsInstallation(context))
    }

    @Test
    fun withdrawalDuringRegistrationDiscardsTheResponseAndStopsTheQueuedPing() {
        OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation = true)
        val calls = mutableListOf<String>()
        InstallationAnalytics(context).sync { path, _ ->
            calls += path
            OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
            OnboardingConsentStore.grantPrivacyConsent(context, reportInstallation = true)
            true
        }
        assertEquals(listOf("/api/v1/installations/register"), calls)
        val prefs = context.getSharedPreferences(InstallationAnalytics.PrefName, Context.MODE_PRIVATE)
        assertFalse(prefs.contains(InstallationAnalytics.KeyRegistered))
        assertFalse(prefs.contains(InstallationAnalytics.KeyLastPingDate))
    }

    @Test
    fun olderPolicyAndTutorialCompletionCannotGrantConsentForCurrentPolicy() {
        context.getSharedPreferences("version_welcome", Context.MODE_PRIVATE).edit(commit = true) {
            putBoolean("version_2_0_4_onboarding_seen", true)
            putBoolean("privacy_consent_granted_v1", true)
            putString("accepted_privacy_policy", "2.1")
        }
        OnboardingConsentStore.markSeen(context)
        assertFalse(OnboardingConsentStore.hasPrivacyConsent(context))
        assertFalse(OnboardingConsentStore.hasSeen(context))
        assertTrue(OnboardingConsentStore.hasPreviouslyCompleted(context))
        OnboardingConsentStore.grantPrivacyConsent(context)
        assertTrue(OnboardingConsentStore.hasSeen(context))
        assertFalse(OnboardingConsentStore.reportsInstallation(context))
    }
}
