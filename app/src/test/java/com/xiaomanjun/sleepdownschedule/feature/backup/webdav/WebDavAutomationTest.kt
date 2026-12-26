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
}
