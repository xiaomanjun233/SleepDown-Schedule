package com.xiaomanjun.sleepdownschedule.feature.backup.webdav

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

class WebDavAutomationTest {
    private val old = WebDavEntry("old.sleepdown", 10, "Wed, 07 Oct 2026 10:00:00 GMT", "\"1\"")
    private val newest = WebDavEntry("new.sleepdown", 10, "Thu, 08 Oct 2026 10:00:00 GMT", "\"2\"")
    @Test fun onlyNewerForeignBackupsWithValidServerTimesAreSuggested() {
        val state = WebDavAutomationState(lastUploadAt = Instant.parse("2026-10-07T12:00:00Z").toEpochMilli(),
            lastUploadedName = "own.sleepdown", lastUploadedEtag = newest.etag)
        val own = newest.copy(name = "own.sleepdown")
        val unknown = newest.copy(name = "unknown.sleepdown", modified = "not a date")
        assertEquals(newest, newestRestoreCandidate(listOf(old, newest, own, unknown), state))
        assertNull(newestRestoreCandidate(listOf(old, own, unknown), state))
        val changed = own.copy(etag = "\"replacement\"")
        assertEquals(changed, newestRestoreCandidate(listOf(changed), state))
        assertEquals(changed, newestRestoreCandidate(listOf(changed), state.copy(lastUploadedEtag = null)))
    }
    @Test fun acknowledgedBackupDoesNotPromptAgainButANewerReplacementDoes() {
        val state = WebDavAutomationState(acknowledged = newest.changeKey(), lastReviewedAt = newest.modifiedMillis()!!)
        assertNull(newestRestoreCandidate(listOf(old, newest), state))
        val replacement = newest.copy(modified = "Thu, 08 Oct 2026 11:00:00 GMT", etag = "\"3\"")
        assertEquals(replacement, newestRestoreCandidate(listOf(old, replacement), state))
    }

    @Test fun n21_localUploadDoesNotEvictUnreviewedRemoteBackupAndSameSecondDistinctFileIsDetected() {
        val remoteAt080000 = WebDavEntry("other-device.sleepdown", 100, "Thu, 08 Oct 2026 08:00:00 GMT", "\"r1\"")
        val localAt080002 = WebDavEntry("SleepDown-auto-1.sleepdown", 120, "Thu, 08 Oct 2026 08:00:02 GMT", "\"l1\"")
        val baseline = Instant.parse("2026-10-08T07:59:00Z").toEpochMilli()

        // 1. Check discovers remoteAt080000, then local upload completes 2 seconds later.
        val afterCheck = WebDavAutomationState(
            backup = true,
            restoreCheck = true,
            remoteBaselineAt = baseline,
            pending = remoteAt080000,
        )
        val afterLocalUpload = afterCheck.copy(
            lastUploadAt = Instant.parse("2026-10-08T08:00:02Z").toEpochMilli(),
            lastUploadedName = localAt080002.name,
            lastUploadedEtag = localAt080002.etag,
            ownUploadKeys = listOf("${localAt080002.name}\n${localAt080002.etag}"),
        )
        // Next check must retain remoteAt080000 instead of evicting it with lastUploadAt.
        assertEquals(
            remoteAt080000,
            newestRestoreCandidate(listOf(remoteAt080000, localAt080002), afterLocalUpload)
        )
        // Even if remoteAt080000 was NOT in pending yet when local upload finished, remoteBaselineAt preserves discovery.
        assertEquals(
            remoteAt080000,
            newestRestoreCandidate(listOf(remoteAt080000, localAt080002), afterLocalUpload.copy(pending = null))
        )
        // Once remoteAt080000 is deleted on remote, pending clears automatically.
        assertNull(newestRestoreCandidate(listOf(localAt080002), afterLocalUpload))

        // 2. Same-second distinct file must not be dropped by strict > comparison.
        val siblingSameSecond = WebDavEntry("tablet.sleepdown", 150, "Thu, 08 Oct 2026 08:00:00 GMT", "\"r2\"")
        val afterAckFirst = afterLocalUpload.copy(
            acknowledged = remoteAt080000.changeKey(),
            acknowledgedKeys = listOf(remoteAt080000.changeKey()),
            lastReviewedAt = remoteAt080000.modifiedMillis()!!,
            pending = null,
        )
        assertEquals(
            siblingSameSecond,
            newestRestoreCandidate(listOf(remoteAt080000, siblingSameSecond, localAt080002), afterAckFirst)
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], manifest = Config.NONE)
class WebDavAutomationSessionTest {
    @Test fun lateResultCannotReplaceStateAfterSavingNewCredentials() {
        val app = RuntimeEnvironment.getApplication()
        val oldSession = WebDavAutomation.currentConnection()
        WebDavAutomation.connectionSaved(app, WebDavConnection("https://example.org/dav/", "local", ""))
        WebDavAutomation.update(app, WebDavAutomation.currentConnection()) { it.copy(status = "current") }
        WebDavAutomation.update(app, oldSession) { it.copy(status = "stale", lastUploadedName = "old") }
        val state = WebDavAutomation.load(app)
        assertEquals("current", state.status)
        assertEquals("", state.lastUploadedName)
    }

    @Test fun n20_accountSwitchRevokesAutomationBeforeWriteAndWorkerPausesOnMismatch() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("webdav_automation", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val accountA = WebDavConnection("https://dav.example.org/userA/", "alice", "passA")
        val accountB = WebDavConnection("https://dav.example.org/userB/", "bob", "passB")

        // User connects Account A and enables auto-backup + restore-check.
        WebDavAutomation.connectionSaved(app, accountA)
        WebDavAutomation.configure(app, backup = true, restore = true, hours = 12, connection = accountA)
        val authorizedA = WebDavAutomation.load(app)
        assertTrue(authorizedA.backup)
        assertTrue(authorizedA.restoreCheck)
        assertEquals(WebDavAutomation.profileFingerprint(accountA), authorizedA.authorizedProfile)
        assertTrue(WebDavAutomation.verifyAuthorization(app, accountA))

        // Simulate crash/interrupted switch where Account B credentials are on disk while prefs still point to A:
        // verifyAuthorization must reject and pause automation instead of uploading to Account B.
        assertFalse(WebDavAutomation.verifyAuthorization(app, accountB))
        val paused = WebDavAutomation.load(app)
        assertFalse(paused.backup)
        assertFalse(paused.restoreCheck)
        assertEquals("", paused.authorizedProfile)
        assertNull(paused.pending)
        assertTrue(paused.status.contains("暂停"))

        // Also verify pre-write preparation clears opt-ins synchronously before credentials are written.
        WebDavAutomation.connectionSaved(app, accountA)
        WebDavAutomation.configure(app, backup = true, restore = true, hours = 24, connection = accountA)
        WebDavAutomation.prepareConnectionChange(app, accountB)
        val prepared = WebDavAutomation.load(app)
        assertFalse(prepared.backup)
        assertFalse(prepared.restoreCheck)
        assertEquals("", prepared.authorizedProfile)
    }
}
