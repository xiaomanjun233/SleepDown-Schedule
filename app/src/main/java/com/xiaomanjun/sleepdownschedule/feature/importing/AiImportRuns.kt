package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A single task can be pending, running, or paused with its mailbox available for resumption. */
internal class AiImportRuns {
    private class Attempt(
        val id: String,
        val mailbox: AgentMailbox<AgentTaskInput>?,
        var pending: (suspend () -> Unit)?,
        var running: Job? = null
    )

    private var current: Attempt? = null

    @Synchronized
    fun mailbox(taskId: String): AgentMailbox<AgentTaskInput>? =
        current?.takeIf { it.id == taskId }?.mailbox

    fun prepare(taskId: String, mailbox: AgentMailbox<AgentTaskInput>?, task: suspend () -> Unit) {
        val prior = synchronized(this) {
            val old = current
            current = Attempt(taskId, mailbox, task)
            old?.running
        }
        prior?.cancel()
    }

    fun clear() {
        val job = synchronized(this) { current?.running.also { current = null } }
        job?.cancel()
    }

    fun cancel(taskId: String) {
        val job = synchronized(this) {
            val owner = current?.takeIf { it.id == taskId } ?: return
            owner.pending = null
            val running = owner.running
            owner.running = null
            running
        }
        job?.cancel()
    }

    fun retractUnlaunched(taskId: String) {
        val job = synchronized(this) {
            val owner = current?.takeIf { it.id == taskId } ?: return
            owner.pending = null
            val running = owner.running
            owner.running = null
            current = null
            running
        }
        job?.cancel()
    }

    fun launchPending(taskId: String, scope: CoroutineScope): Job? {
        val job = synchronized(this) {
            val owner = current?.takeIf { it.id == taskId } ?: return null
            // Re-delivery of the same service intent attaches to the active job only.
            val existing = owner.running
            if (existing != null) {
                if (!existing.isCompleted) return existing
                owner.running = null
            }
            val work = owner.pending ?: return null
            owner.pending = null
            scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) { work() }.also { started ->
                owner.running = started
                started.invokeOnCompletion {
                    synchronized(this@AiImportRuns) {
                        if (owner.running === started) owner.running = null
                    }
                }
            }
        }
        job.start()
        return job
    }
}
