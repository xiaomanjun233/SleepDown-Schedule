package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AiImportRunsTest {
    private val runs = AiImportRuns()

    @Test fun oldServiceStartsAndCancellationCannotTakeOverNewWork() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        runs.prepare("old", null) { error("replaced before launch") }
        runs.prepare("new", null) {
            calls.incrementAndGet()
            started.complete(Unit)
            awaitCancellation()
        }
        assertNull(runs.launchPending("old", this))
        val job = requireNotNull(runs.launchPending("new", this))
        try {
            withTimeout(5_000) { started.await() }
            assertSame(job, runs.launchPending("new", this))
            runs.cancel("old")
            assertTrue(job.isActive)
            assertEquals(1, calls.get())
        } finally {
            job.cancelAndJoin()
        }
        assertNull(runs.launchPending("new", this))
    }

    @Test fun resumptionTransfersTheMailboxWithoutLeavingAnOldHandle() = runBlocking {
        val inbox = AgentMailbox<AgentTaskInput>()
        inbox.submit(AgentTaskInput("保留的修改"), AgentMailbox.Mode.QUEUE)
        runs.prepare("first", inbox) { error("paused before launch") }
        inbox.pause()
        runs.cancel("first")
        assertNull(runs.launchPending("first", this))
        val inherited = requireNotNull(runs.mailbox("first"))
        runs.clear()
        inherited.resume()
        runs.prepare("resumed", inherited) {}
        assertNull(runs.mailbox("first"))
        assertEquals("保留的修改", runs.mailbox("resumed")?.nextQueued()?.text)
        assertNull(inbox.nextQueued())
        runs.prepare("unrelated", AgentMailbox()) {}
        assertNull(runs.mailbox("resumed"))
        runs.clear()
        assertNull(runs.mailbox("unrelated"))
    }

    @Test fun replacementCancelsOnlyThePriorJobAndLateCompletionLeavesTheNewAttemptAlone() = runBlocking {
        runs.prepare("old", null) { awaitCancellation() }
        val old = requireNotNull(runs.launchPending("old", this))
        val second = AgentMailbox<AgentTaskInput>()
        runs.prepare("new", second) { awaitCancellation() }
        val current = requireNotNull(runs.launchPending("new", this))
        try {
            withTimeout(5_000) { old.join() }
            assertTrue(old.isCancelled)
            assertFalse(current.isCancelled)
            assertSame(current, runs.launchPending("new", this))
            assertSame(second, runs.mailbox("new"))
            runs.clear()
            assertTrue(current.isCancelled)
            assertNull(runs.mailbox("new"))
        } finally {
            old.cancelAndJoin()
            current.cancelAndJoin()
        }
    }
}
