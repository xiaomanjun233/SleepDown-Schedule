package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import java.net.HttpURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

internal const val ScheduleImportToolName = "IMPORT_SCHEDULE"

/** One attempt's cancellation and user instructions. Original attachments stay in the task owner. */
class AiImportInteraction(val instruction: String) {
    internal var mailbox = AgentMailbox<AgentTaskInput>()
    internal var onAcceptedInput: ((AgentTaskInput) -> Unit)? = null
    internal var onAcceptedInputSuspend: (suspend (AgentTaskInput) -> Unit)? = null
    @Volatile internal var supplementalFiles: List<AiImportFile> = emptyList()
    // Progress callbacks can enter the session from publishActivity. Never take its
    // monitor in the reverse direction while the session is accepting an attachment.
    private val attachmentLock = Any()
    private var closedToAttachments = false

    internal fun submitFiles(input: AgentTaskInput, replaceId: String? = null): Boolean = synchronized(attachmentLock) {
        if (cancelled || closedToAttachments) return@synchronized false
        if (replaceId != null) mailbox.replace(replaceId, input, AgentMailbox.Mode.STEER)
        else mailbox.trySubmit(input, AgentMailbox.Mode.STEER) != null
    }

    internal fun acceptCandidate(): Boolean = synchronized(attachmentLock) {
        if (hasSteering()) return@synchronized false
        closedToAttachments = true
        true
    }

    internal fun acceptSteering(beforeAccept: (AgentTaskInput) -> Boolean = { true }): List<AgentTaskInput> {
        checkActive()
        return mailbox.acceptSteering take@ { input ->
            checkActive()
            if (!beforeAccept(input)) return@take false
            onAcceptedInput?.invoke(input)
            supplementalFiles = supplementalFiles + input.files
            true
        }
    }

    internal suspend fun acceptSteeringSuspend(
        beforeAccept: suspend (AgentTaskInput) -> Boolean = { true }
    ): List<AgentTaskInput> {
        checkActive()
        return mailbox.acceptSteeringSuspend take@ { input ->
            checkActive()
            if (!beforeAccept(input)) return@take false
            onAcceptedInputSuspend?.invoke(input)
            onAcceptedInput?.invoke(input)
            supplementalFiles = supplementalFiles + input.files
            true
        }
    }
    internal fun hasSteering(): Boolean = !mailbox.paused && mailbox.inputs.value.any { it.mode == AgentMailbox.Mode.STEER }
    internal var onHttpPhase: (AiImportHttpPhase) -> Unit = {}
    internal var onTransportPhase: ((AiImportHttpPhase) -> Unit)? = null
    internal var onStream: ((Boolean, String) -> Unit)? = null
    internal var onActivity: ((AiImportActivity) -> Unit)? = null
    internal var onExecutionStep: ((AiImportReport) -> Unit)? = null
    internal var onProgressReport: ((String) -> Unit)? = null
    internal var onUsage: ((com.xiaomanjun.sleepdownschedule.core.ai.AiRequestUsage) -> Unit)? = null
    private val emittedProgressReports = linkedSetOf<String>()
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activityPublisher = AiImportActivityPublisher(schedule = { delayMs, flush ->
        if (!closed) {
            activityScope.launch {
                delay(delayMs)
                if (closed) return@launch
                checkActive()
                flush()
            }
        }
    }) { activity ->
        checkActive()
        if (closed) return@AiImportActivityPublisher
        onActivity?.invoke(activity)
    }

    /** Public provider summaries and real execution events only; never tool arguments or prompts. */
    internal fun publishActivity(text: CharSequence, source: AiImportActivitySource = AiImportActivitySource.STATUS) {
        publishActivity(AiImportActivity(text.toString(), source))
    }

    @Synchronized
    internal fun publishActivity(activity: AiImportActivity?) {
        checkActive()
        if (closed) return
        if (activity == null || (onActivity == null && onProgressReport == null)) return
        val visible = if (activity.source != AiImportActivitySource.STATUS) {
            activity.copy(text = importPublicProgressText(activity.text) ?: return)
        } else activity
        val bounded = if (visible.source == AiImportActivitySource.MODEL_PROGRESS) {
            val text = visible.text
            // Final provider messages can replay every report already delivered by the stream.
            if (text in emittedProgressReports) return
            onProgressReport?.invoke(text)
            emittedProgressReports += text
            if (emittedProgressReports.size > 128) emittedProgressReports.remove(emittedProgressReports.first())
            visible
        } else visible
        checkActive()
        if (onActivity != null) activityPublisher.publish(bounded)
    }

    /** Semantic execution events must survive bursts; only the independent live ticker coalesces. */
    internal fun reportExecutionStep(text: CharSequence, phase: AgentItemPhase = AgentItemPhase.DONE) {
        checkActive()
        importActivityText(text).takeIf(String::isNotBlank)?.let {
            onExecutionStep?.invoke(AiImportReport(it, AiImportReportKind.EXECUTION, phase))
        }
    }

    private var lastStreamAt: Long? = null

    /** Build a snapshot only when a preview actually consumes it, including the final flush. */
    internal inline fun publishStream(nativeReasoning: Boolean, force: Boolean = false, output: () -> String) {
        checkActive()
        val receive = onStream ?: return
        val now = System.nanoTime()
        if (!force && lastStreamAt?.let { now - it < 100_000_000L } == true) return
        lastStreamAt = now
        receive(nativeReasoning, output())
    }

    @Volatile private var cancelled = false
    @Volatile private var closed = false
    @Volatile private var connection: HttpURLConnection? = null

    internal fun attach(connection: HttpURLConnection) {
        this.connection = connection
        if (cancelled) {
            connection.disconnect()
            checkActive()
        }
    }

    /** Release delayed activity timers after a turn finishes normally or fails. */
    internal fun close() {
        closed = true
        activityScope.cancel()
    }

    internal fun markCancelled() {
        cancelled = true
        close()
    }
    internal fun disconnect() { connection?.disconnect() }
    internal fun checkActive() {
        if (cancelled) throw CancellationException("AI 导入已暂停")
    }
}

/** No force bypass: even end-of-stream and rapid phase changes share the ten-Hz limit. */
internal class AiImportActivityPublisher(
    private val nanoTime: () -> Long = System::nanoTime,
    private val schedule: ((Long, () -> Unit) -> Unit)? = null,
    private val onUpdate: (AiImportActivity) -> Unit
) {
    private var lastPublishedAt: Long? = null
    private var lastActivity: AiImportActivity? = null
    private var pending: AiImportActivity? = null
    private var flushScheduled = false

    @Synchronized
    fun publish(activity: AiImportActivity) {
        val bounded = activity.copy(text = if (activity.source == AiImportActivitySource.MODEL_PROGRESS)
            importPublicProgressText(activity.text).orEmpty() else importActivityText(activity.text))
        if (bounded.text.isBlank()) return
        if (bounded == lastActivity) {
            pending = null
            return
        }
        val now = nanoTime()
        val remaining = lastPublishedAt?.let { 100_000_000L - (now - it) } ?: 0L
        if (remaining > 0L) {
            pending = bounded
            if (!flushScheduled && schedule != null) {
                flushScheduled = true
                schedule.invoke((remaining + 999_999L) / 1_000_000L, ::flush)
            }
            return
        }
        pending = null
        lastPublishedAt = now
        lastActivity = bounded
        onUpdate(bounded)
    }

    @Synchronized
    private fun flush() {
        flushScheduled = false
        pending?.let(::publish)
    }
}

internal fun askImportDetailsTool(responses: Boolean): JsonObject {
    val definition = buildJsonObject {
        put("name", JsonPrimitive(AskImportDetailsToolName))
        put("description", JsonPrimitive("材料缺少排课必需信息时向用户提问并等待回答，禁止猜测星期、节次或周次。最多三个简短问题。"))
        put("strict", JsonPrimitive(true))
        put("parameters", buildJsonObject {
            put("type", JsonPrimitive("object"))
            put("additionalProperties", JsonPrimitive(false))
            put("properties", buildJsonObject {
                put("questions", buildJsonObject {
                    put("type", JsonPrimitive("array"))
                    put("items", buildJsonObject { put("type", JsonPrimitive("string")) })
                    put("minItems", JsonPrimitive(1))
                    put("maxItems", JsonPrimitive(3))
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("questions"))))
        })
    }
    return if (responses) JsonObject(definition + ("type" to JsonPrimitive("function"))) else {
        buildJsonObject {
            put("type", JsonPrimitive("function"))
            put("function", definition)
        }
    }
}
