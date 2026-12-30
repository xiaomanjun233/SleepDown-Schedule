package com.xiaomanjun.sleepdownschedule.feature.agent.background

import android.content.Context
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.data.ai.isFreeAiQuotaExceeded
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentFacts
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.core.ai.AgentGenerating
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.settledAgentTrace
import com.xiaomanjun.sleepdownschedule.core.ai.withAgentStatus
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentRepository
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class DayAgentBackgroundRunState(
    val running: Boolean = false,
    val streamingText: String = "",
    val statuses: List<AgentRunStatus> = emptyList(),
    val error: String? = null,
    val stopped: Boolean = false,
    val quotaExceeded: Boolean = false
)

/**
 * Owns an agent turn independently from the conversation Dialog. The Dialog is only a
 * subscriber, so dismissing it, navigating away, or backgrounding the Activity no longer
 * cancels the HTTP stream. Completed assistant messages are still persisted by
 * [DayAgentRepository], which also makes a reopened conversation resume the same session.
 */
internal object DayAgentRunCoordinator {
    private data class Entry(
        val state: MutableStateFlow<DayAgentBackgroundRunState> =
            MutableStateFlow(DayAgentBackgroundRunState()),
        val readonlyState: StateFlow<DayAgentBackgroundRunState> = state.asStateFlow(),
        var job: Job? = null,
        val mailbox: AgentMailbox<AgentTaskInput> = AgentMailbox(),
        var interaction: AiImportInteraction? = null,
        var observerCount: Int = 0,
        var activeRunToken: String? = null,
        @Volatile
        var conversationVisible: Boolean = false,
        @Volatile
        var generation: Long = 0L
    )

    private fun preparing() = DayAgentBackgroundRunState(
        running = true,
        statuses = listOf(AgentRunStatus(AgentRunStatusIcon.THINKING, "正在准备", phase = AgentItemPhase.WORKING))
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    private fun key(scheduleId: Int, date: LocalDate): String = "$scheduleId:$date"

    private fun runToken(scheduleId: Int, date: LocalDate, generation: Long): String =
        "$scheduleId:$date:$generation"

    internal fun resetForTest() {
        entries.clear()
    }

    private fun entry(scheduleId: Int, date: LocalDate): Entry {
        val entryKey = key(scheduleId, date)
        entries[entryKey]?.let { return it }
        val candidate = Entry()
        return entries.putIfAbsent(entryKey, candidate) ?: candidate
    }

    /**
     * Retains a live observer subscription independently from foreground visibility so backgrounding
     * (`ON_STOP`) never evicts a Flow that a still-composed page is actively collecting.
     */
    fun retainObserver(scheduleId: Int, date: LocalDate): () -> Unit {
        val entryKey = key(scheduleId, date)
        val entry = entry(scheduleId, date)
        synchronized(entry) {
            entry.observerCount += 1
        }
        val released = AtomicBoolean(false)
        return {
            if (released.compareAndSet(false, true)) {
                synchronized(entry) {
                    entry.observerCount = (entry.observerCount - 1).coerceAtLeast(0)
                }
                evictIfIdle(entryKey, entry)
            }
        }
    }

    fun observe(scheduleId: Int, date: LocalDate): StateFlow<DayAgentBackgroundRunState> =
        entry(scheduleId, date).readonlyState

    fun observeInputs(scheduleId: Int, date: LocalDate) = entry(scheduleId, date).mailbox.inputs
    fun submitInput(scheduleId: Int, date: LocalDate, input: AgentTaskInput, mode: AgentMailbox.Mode): Boolean {
        val entry = entry(scheduleId, date)
        return synchronized(entry) {
            if (!entry.state.value.running) return@synchronized false
            if ((input.text.isBlank() && input.allImages.isEmpty()) || input.text.length > 6_000) return@synchronized false
            entry.mailbox.trySubmit(input, mode) != null
        }
    }
    fun replaceInput(scheduleId: Int, date: LocalDate, id: String, input: AgentTaskInput) = entry(scheduleId, date).mailbox.replace(id, input)
    fun removeInput(scheduleId: Int, date: LocalDate, id: String) { entry(scheduleId, date).mailbox.remove(id) }
    fun guideInput(context: Context, scheduleId: Int, facts: DayAgentFacts, id: String): Boolean {
        val entry = entry(scheduleId, facts.date)
        return synchronized(entry) {
            if (entry.state.value.running) return@synchronized entry.mailbox.steer(id)
            val input = entry.mailbox.inputs.value.firstOrNull { it.id == id } ?: return@synchronized false
            start(context, scheduleId, facts, input.value.text, imageAttachments = input.value.allImages).also { accepted ->
                if (accepted) entry.mailbox.remove(id)
            }
        }
    }

    fun setConversationVisible(scheduleId: Int, date: LocalDate, visible: Boolean) {
        val entryKey = key(scheduleId, date)
        val entry = entry(scheduleId, date)
        entry.conversationVisible = visible
        if (!visible) evictIfIdle(entryKey, entry)
    }

    fun start(
        context: Context,
        scheduleId: Int,
        facts: DayAgentFacts,
        question: String,
        imageAttachment: AgentImageAttachment? = null,
        imageAttachments: List<AgentImageAttachment> = emptyList()
    ): Boolean {
        val appContext = context.applicationContext
        val app = appContext as ApplicationScopeOwner
        val entry = entry(scheduleId, facts.date)
        synchronized(entry) {
            if (entry.job?.isActive == true || entry.state.value.running) return false
            val generation = ++entry.generation
            val token = runToken(scheduleId, facts.date, generation)
            entry.mailbox.resume()
            entry.state.value = preparing()
            val foregroundError = runCatching {
                DayAgentForegroundServiceHost.startThinking(appContext, runToken = token)
            }.exceptionOrNull()
            if (foregroundError != null) {
                entry.state.value = DayAgentBackgroundRunState(
                    error = foregroundError.message ?: appContext.getString(R.string.assistant_fgs_start_failed)
                )
                evictIfIdle(key(scheduleId, facts.date), entry)
                return false
            }
            entry.activeRunToken = token
            entry.job = app.applicationScope.launch(Dispatchers.IO) {
                var input = AgentTaskInput(question, imageAttachment, imageAttachments)
                while (true) {
                    val interaction = AiImportInteraction(input.text).also { it.mailbox = entry.mailbox }
                    synchronized(entry) {
                        if (entry.generation != generation) return@launch
                        entry.interaction = interaction
                    }
                    val failure = try {
                        runCatching {
                            runInput(appContext, scheduleId, facts, input, interaction, entry, generation)
                        }.exceptionOrNull()
                    } finally {
                        interaction.close()
                    }
                    val next = synchronized(entry) {
                        if (entry.generation != generation) return@launch
                        entry.interaction = null
                        if (failure != null) entry.mailbox.pause()
                        val pending = entry.mailbox.nextQueued()
                        entry.state.value = when {
                            failure != null -> DayAgentBackgroundRunState(
                                statuses = entry.state.value.statuses.settledAgentTrace(),
                                error = failure.message ?: appContext.getString(R.string.assistant_reply_failed),
                                quotaExceeded = failure.isFreeAiQuotaExceeded()
                            )
                            pending != null -> preparing()
                            else -> DayAgentBackgroundRunState()
                        }
                        if (pending == null) {
                            entry.job = null
                            val finishedToken = entry.activeRunToken
                            entry.activeRunToken = null
                            runCatching {
                                if (failure == null) DayAgentForegroundServiceHost.finishThinking(
                                    appContext,
                                    alertUser = !entry.conversationVisible,
                                    runToken = finishedToken ?: token
                                ) else DayAgentForegroundServiceHost.failThinking(
                                    appContext,
                                    failure.message ?: appContext.getString(R.string.assistant_reply_failed),
                                    alertUser = !entry.conversationVisible,
                                    runToken = finishedToken ?: token
                                )
                            }
                        }
                        pending
                    }
                    input = next ?: break
                }
                evictIfIdle(key(scheduleId, facts.date), entry)
            }
        }
        return true
    }

    private suspend fun runInput(
        context: Context, scheduleId: Int, facts: DayAgentFacts, input: AgentTaskInput,
        interaction: AiImportInteraction, entry: Entry, generation: Long
    ) {
        // Generation alone does not distinguish queued turns. Reject late callbacks from either.
        fun update(transform: (DayAgentBackgroundRunState) -> DayAgentBackgroundRunState) {
            synchronized(entry) {
                if (entry.generation == generation && entry.interaction === interaction) {
                    entry.state.value = transform(entry.state.value)
                }
            }
        }
        fun record(status: AgentRunStatus) = update { it.copy(statuses = it.statuses.withAgentStatus(status)) }
        // A request can yield more tool calls. Only actual answer output starts the final phase.
        val buffer = StringBuilder()
        var lastPublish = 0L
        DayAgentRepository(context).sendMessage(
            scheduleId = scheduleId, facts = facts, question = input.text, imageAttachments = input.allImages,
            interaction = interaction, onStatus = ::record,
            onDelta = { delta ->
                update { state ->
                    buffer.append(delta)
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastPublish < 48L) state else {
                        lastPublish = now
                        state.copy(
                            streamingText = buffer.toString(),
                            statuses = if (state.streamingText.isEmpty()) state.statuses.withAgentStatus(AgentGenerating)
                                else state.statuses
                        )
                    }
                }
            },
            onStreamReset = {
                update {
                    buffer.setLength(0)
                    lastPublish = 0L
                    it.copy(streamingText = "")
                }
            }
        ).getOrThrow()
    }

    fun cancel(context: Context, scheduleId: Int, date: LocalDate, recalling: Boolean = false) {
        val entry = entry(scheduleId, date)
        val cancelledToken = synchronized(entry) {
            entry.generation++
            entry.mailbox.pause()
            entry.interaction?.markCancelled()
            val connection = entry.interaction
            (context.applicationContext as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) { connection?.disconnect() }
            entry.job?.cancel()
            entry.job = null
            entry.interaction = null
            val token = entry.activeRunToken
            entry.activeRunToken = null
            val current = entry.state.value
            entry.state.value = if (!recalling && current.running) DayAgentBackgroundRunState(
                stopped = true, statuses = current.statuses.settledAgentTrace(stopped = true)
            ) else DayAgentBackgroundRunState()
            token
        }
        if (cancelledToken != null) {
            DayAgentForegroundServiceHost.cancelThinking(context.applicationContext, runToken = cancelledToken)
        }
        evictIfIdle(key(scheduleId, date), entry)
    }

    private fun evictIfIdle(entryKey: String, entry: Entry) {
        synchronized(entry) {
            if (entry.job?.isActive != true &&
                !entry.state.value.running &&
                entry.observerCount == 0 &&
                !entry.conversationVisible &&
                entry.mailbox.inputs.value.isEmpty()
            ) {
                entries.remove(entryKey, entry)
            }
        }
    }
}
