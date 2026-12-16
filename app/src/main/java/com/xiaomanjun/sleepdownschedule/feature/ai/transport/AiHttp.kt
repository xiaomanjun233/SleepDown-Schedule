package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import android.os.SystemClock
import android.util.Log
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptInferenceSessions
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.chatGptResponsesBody
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiAuthType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val AiImportRequestSequence = AtomicInteger()

private class AiImportHttpTrace(
    url: String,
    private val providerId: String?,
    private val endpointStyle: AiEndpointStyle,
    private val requestContext: AiImportNetworkContext,
    private val requestBodyBytes: Int
) {
    private val endpoint = URL(url)
    private val startedAt = SystemClock.elapsedRealtime()
    private val requestId = AiImportRequestSequence.incrementAndGet()
        .toString(36)
        .padStart(6, '0')
    private var currentPhase = AiImportHttpPhase.REQUEST_CREATED
    private var eventCount = 0
    private var firstEventElapsedMs: Long? = null
    private var lastEventElapsedMs: Long? = null

    init {
        logPhase(AiImportHttpPhase.REQUEST_CREATED)
        requestContext.interaction?.onTransportPhase?.invoke(AiImportHttpPhase.REQUEST_CREATED)
    }

    /** Counts a received SSE data payload without logging each event. */
    fun onEvent() {
        eventCount++
        if (firstEventElapsedMs == null) firstEventElapsedMs = elapsedMs()
        lastEventElapsedMs = elapsedMs()
    }

    fun mark(phase: AiImportHttpPhase) {
        requestContext.interaction?.checkActive()
        currentPhase = phase
        logPhase(phase)
        requestContext.onPhase(phase)
        requestContext.interaction?.onTransportPhase?.invoke(phase)
        // Header/first-event callbacks are still recorded, but must not replace a summary arriving
        // in the same burst. The stream decoder publishes the actual event's activity instead.
        if (phase == AiImportHttpPhase.HEADERS_RECEIVED || phase == AiImportHttpPhase.FIRST_EVENT) return
        requestContext.interaction?.publishActivity(when (phase) {
            AiImportHttpPhase.REQUEST_CREATED -> "正在连接 AI 服务"
            AiImportHttpPhase.BODY_WRITE_START -> "正在发送导入材料"
            AiImportHttpPhase.BODY_WRITE_END -> "材料已发送，等待模型响应"
            AiImportHttpPhase.HEADERS_RECEIVED -> "已连接，等待模型输出"
            AiImportHttpPhase.FIRST_EVENT -> "正在接收模型响应"
            AiImportHttpPhase.BODY_READ_START -> "正在读取模型结果"
            AiImportHttpPhase.STREAM_END -> "模型输出已接收，正在校验"
        })
    }

    fun fail(error: Throwable) {
        val cause = error.cause
        Log.e(
            AiImportLogTag,
            commonFields() +
                " phase=REQUEST_FAILED failedAt=${currentPhase.name}" +
                " elapsedMs=${elapsedMs()}" +
                eventStats() +
                processImportanceField() +
                // Provider exceptions may contain echoed prompts, credentials or response bodies.
                " failure=${error.javaClass.name}" +
                " cause=${cause?.javaClass?.name.orEmpty()}"
        )
    }

    private fun logPhase(phase: AiImportHttpPhase) {
        val withStats = phase == AiImportHttpPhase.FIRST_EVENT || phase == AiImportHttpPhase.STREAM_END
        Log.d(
            AiImportLogTag,
            commonFields() + " phase=${phase.name} elapsedMs=${elapsedMs()}" +
                if (withStats) eventStats() else ""
        )
    }

    private fun eventStats(): String {
        val first = firstEventElapsedMs?.let { " firstEventElapsedMs=$it" }.orEmpty()
        val last = lastEventElapsedMs?.let { " lastEventElapsedMs=$it" }.orEmpty()
        val sinceLast = if (lastEventElapsedMs != null) {
            " msSinceLastEvent=${elapsedMs() - lastEventElapsedMs!!}"
        } else {
            " msSinceLastEvent=no-event"
        }
        return " eventCount=$eventCount$first$last$sinceLast"
    }

    private fun processImportanceField(): String =
        " processImportance=${requestContext.processImportanceProvider()?.let { "IMPORTANCE_$it" } ?: "unavailable"}"

    private fun commonFields(): String =
        "request=$requestId" +
            " provider=${providerId.orEmpty()}" +
            " endpoint=${endpointStyle.name}" +
            " host=${endpoint.host}" +
            " input=${requestContext.inputType}" +
            " bodyBytes=$requestBodyBytes" +
            " images=${requestContext.imageCount}" +
            " screenshots=${requestContext.screenshotCount}"

    private fun elapsedMs(): Long = SystemClock.elapsedRealtime() - startedAt
}

private fun safeRequest(
    url: String,
    apiKey: String,
    method: String,
    body: ByteArray,
    contentType: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    endpointStyle: AiEndpointStyle,
    requestContext: AiImportNetworkContext
): String {
    val trace = AiImportHttpTrace(url, providerId, endpointStyle, requestContext, body.size)
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = contentType,
        accept = "application/json",
        method = method
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        trace.mark(AiImportHttpPhase.BODY_READ_START)
        val text = connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
        trace.mark(AiImportHttpPhase.STREAM_END)
        text
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        ChatGptInferenceSessions.release(connection)
        connection.disconnect()
    }
}

internal fun postJson(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    requestContext: AiImportNetworkContext = AiImportNetworkContext("TEXT")
): String {
    requestContext.interaction?.checkActive()
    val started = System.nanoTime()
    val response = when (aiRequestEndpointStyle(url, body)) {
        AiEndpointStyle.CHAT_COMPLETIONS ->
            postChatCompletionStreaming(url, apiKey, body, authType, providerId, requestContext)
        AiEndpointStyle.RESPONSES ->
            postResponsesStreaming(url, apiKey, body, authType, providerId, requestContext)
        else -> safeRequest(
            url,
            apiKey,
            "POST",
            body.toByteArray(Charsets.UTF_8),
            "application/json; charset=utf-8",
            authType,
            providerId,
            AiEndpointStyle.KIMI_FILE_EXTRACT,
            requestContext
        )
    }
    com.xiaomanjun.sleepdownschedule.core.ai.parseAiRequestUsage(response, System.nanoTime() - started)
        ?.let { requestContext.interaction?.onUsage?.invoke(it) }
    return response
}

/** Custom gateways may intentionally use a root URL; request shape still identifies the wire API. */
internal fun aiRequestEndpointStyle(url: String, body: String): AiEndpointStyle {
    val path = runCatching { URL(url).path }.getOrDefault("")
    if (path.contains("/chat/completions")) return AiEndpointStyle.CHAT_COMPLETIONS
    if (path.contains("/responses")) return AiEndpointStyle.RESPONSES
    val request = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()
    return when {
        request?.containsKey("messages") == true -> AiEndpointStyle.CHAT_COMPLETIONS
        request?.containsKey("input") == true -> AiEndpointStyle.RESPONSES
        else -> AiEndpointStyle.KIMI_FILE_EXTRACT
    }
}

private fun ensureStreamEnabled(body: String): String {
    val header = body.take(512)
    if (header.contains("\"stream\":true") && !header.contains("\"stream\":false")) return body
    return runCatching {
        val jsonObject = Json.parseToJsonElement(body).jsonObject
        val mutable = jsonObject.toMutableMap()
        mutable["stream"] = JsonPrimitive(true)
        JsonObject(mutable).toString()
    }.getOrDefault(body)
}

private fun postChatCompletionStreaming(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    requestContext: AiImportNetworkContext
): String {
    val streamedBody = ensureStreamEnabled(body)
    val bodyBytes = streamedBody.toByteArray(Charsets.UTF_8)
    val trace = AiImportHttpTrace(
        url,
        providerId,
        AiEndpointStyle.CHAT_COMPLETIONS,
        requestContext,
        bodyBytes.size
    )
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = "application/json; charset=utf-8",
        accept = "text/event-stream"
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(bodyBytes.size)
        connection.outputStream.use { it.write(bodyBytes) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
            trace.mark(AiImportHttpPhase.BODY_READ_START)
            connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
                .also {
                    publishNonStreamingImportActivity(it, AiEndpointStyle.CHAT_COMPLETIONS, requestContext)
                    trace.mark(AiImportHttpPhase.STREAM_END)
                }
        } else {
            val accumulator = ChatCompletionSseAccumulator()
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            connection.forEachSseDataLine(checkActive = { requestContext.interaction?.checkActive() }) { payload ->
                trace.onEvent()
                if (firstEvent) {
                    firstEvent = false
                    trace.mark(AiImportHttpPhase.FIRST_EVENT)
                }
                accumulator.consume(payload)
                accumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(accumulator.displayReasoning)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput)
            }
            finishAiImportStream(accumulator.toCompletionJson(), publishFinal = {
                reasoningPublisher.publish(accumulator.displayReasoning, force = true)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput, force = true)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        }
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        connection.disconnect()
    }
}

private fun postResponsesStreaming(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType,
    providerId: String?,
    requestContext: AiImportNetworkContext
): String {
    val streamedBody = if (authType == AiAuthType.ChatGptOAuth) {
        chatGptResponsesBody(Json.parseToJsonElement(body).jsonObject).toString()
    } else ensureStreamEnabled(body)
    val bodyBytes = streamedBody.toByteArray(Charsets.UTF_8)
    val trace = AiImportHttpTrace(
        url,
        providerId,
        AiEndpointStyle.RESPONSES,
        requestContext,
        bodyBytes.size
    )
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = "application/json; charset=utf-8",
        accept = "text/event-stream",
        model = if (authType == AiAuthType.ChatGptOAuth) {
            Json.parseToJsonElement(streamedBody).jsonObject["model"]?.jsonPrimitive?.contentOrNull
        } else null
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(bodyBytes.size)
        connection.outputStream.use { it.write(bodyBytes) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        if (authType == AiAuthType.ChatGptOAuth) {
            val activityAccumulator = ResponsesSseAccumulator(requireCompleted = true)
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            val response = connection.readChatGptResponse(
                checkActive = { requestContext.interaction?.checkActive() }
            ) { payload ->
                trace.onEvent()
                if (firstEvent) { firstEvent = false; trace.mark(AiImportHttpPhase.FIRST_EVENT) }
                activityAccumulator.consume(payload)
                activityAccumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(activityAccumulator.displayReasoning)
                requestContext.interaction?.publishStream(activityAccumulator.reasoning.isNotEmpty(), activityAccumulator.courseOutput)
            }
            finishAiImportStream(response, publishFinal = {
                publishNonStreamingImportActivity(response, AiEndpointStyle.RESPONSES, requestContext)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        } else if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
            trace.mark(AiImportHttpPhase.BODY_READ_START)
            connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
                .also {
                    publishNonStreamingImportActivity(it, AiEndpointStyle.RESPONSES, requestContext)
                    trace.mark(AiImportHttpPhase.STREAM_END)
                }
        } else {
            val accumulator = ResponsesSseAccumulator(requireCompleted = authType == AiAuthType.ChatGptOAuth)
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            connection.forEachSseDataLine(checkActive = { requestContext.interaction?.checkActive() }) { payload ->
                trace.onEvent()
                if (firstEvent) {
                    firstEvent = false
                    trace.mark(AiImportHttpPhase.FIRST_EVENT)
                }
                accumulator.consume(payload)
                accumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(accumulator.displayReasoning)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput)
            }
            if (authType == AiAuthType.ChatGptOAuth) ChatGptInferenceSessions.checkActive(connection)
            finishAiImportStream(accumulator.toResponseJson(), publishFinal = {
                reasoningPublisher.publish(accumulator.displayReasoning, force = true)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput, force = true)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        }
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        ChatGptInferenceSessions.release(connection)
        connection.disconnect()
    }
}

/** Terminal local processing must be the last semantic event, after every forced receipt callback. */
internal inline fun <T> finishAiImportStream(result: T, publishFinal: () -> Unit, onEnd: () -> Unit): T {
    publishFinal()
    onEnd()
    return result
}

private fun publishNonStreamingImportActivity(
    response: String,
    style: AiEndpointStyle,
    context: AiImportNetworkContext
) {
    context.interaction?.checkActive()
    val root = parseSseJsonObject(response) ?: return
    if (style == AiEndpointStyle.CHAT_COMPLETIONS) {
        requireUsableChatCompletionStatus(root, response)
        val message = root.optionalArray("choices").firstOrNull()?.jsonObject?.get("message") as? JsonObject ?: return
        val reports = completedImportAssistantReports(chatProviderReasoning(message)) +
            completedImportAssistantReports((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        orderedImportActivities(reports, chatMessageActivity(message)).forEach { context.interaction?.publishActivity(it) }
        val summary = chatProviderReasoning(message).ifBlank {
            importProgressSummary((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        }
        AiReasoningStreamPublisher(context.onReasoningUpdate).publish(summary, force = true)
    } else {
        requireCompletedResponsesStatus(root, response)
        val summary = collectResponsesSummaries(root).lastOrNull().orEmpty()
        val reports = (collectResponsesSummaries(root) + responsesAssistantTexts(root)).flatMap { completedImportAssistantReports(it) }
        val progress = reports.lastOrNull().orEmpty()
        orderedImportActivities(reports, summary.takeIf(String::isNotBlank)?.let {
            AiImportActivity(it, AiImportActivitySource.PROVIDER_SUMMARY)
        }).forEach { context.interaction?.publishActivity(it) }
        AiReasoningStreamPublisher(context.onReasoningUpdate).publish(summary.ifBlank { progress }, force = true)
    }
}

/** Publish a bounded reading window at most ten times per second; parsing retains the full result. */
internal class AiReasoningStreamPublisher(
    private val onUpdate: ((String) -> Unit)?,
    private val nanoTime: () -> Long = System::nanoTime
) {
    private var lastPublishedAt: Long? = null
    private var lastText = ""

    fun publish(reasoning: CharSequence, force: Boolean = false) {
        if (onUpdate == null || reasoning.isEmpty()) return
        val text = reasoning.takeLast(4_000).toString()
        if (text == lastText) return
        val now = nanoTime()
        if (!force && lastPublishedAt?.let { now - it < 100_000_000L } == true) return
        lastPublishedAt = now
        lastText = text
        onUpdate(text)
    }
}
